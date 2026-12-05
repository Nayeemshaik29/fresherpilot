package in.fresherpilot.interview;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.billing.BillingService;
import in.fresherpilot.common.BadRequestException;
import in.fresherpilot.common.NotFoundException;
import in.fresherpilot.interview.AnswerChecker.Checked;
import in.fresherpilot.interview.InterviewBank.Point;
import in.fresherpilot.interview.InterviewPlanner.Kind;
import in.fresherpilot.interview.InterviewPlanner.Planned;
import in.fresherpilot.learn.ContentCatalog;
import in.fresherpilot.learn.ContentCatalog.LearnRef;
import in.fresherpilot.profile.ProfileData;
import in.fresherpilot.profile.ProfileService;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
class InterviewService {

	private static final int KEEP = 30;

	/** Points and sample are sent only after the user has answered. */
	record Feedback(List<Checked> points, int words, String sample) {
	}

	record Question(int position, Kind kind, String topic, String question, String tip, String answer, Feedback feedback) {
	}

	record Revise(String topic, LearnRef learn) {
	}

	record Review(int answered, int covered, int total, List<Revise> revise, InterviewAi.Review ai) {
	}

	record Interview(long id, String role, String company, Instant createdAt, boolean finished, List<Question> questions, Review review) {
	}

	record Summary(long id, String role, String company, Instant createdAt, boolean finished, int answered, int questions, int covered, int total) {
	}

	private record Head(long id, String role, String company, Instant createdAt, boolean finished, InterviewAi.Review ai) {
	}

	private final JdbcClient jdbc;

	private final ProfileService profiles;

	private final InterviewBank bank;

	private final InterviewAi ai;

	private final ContentCatalog content;

	private final AuditService audit;

	private final JsonMapper json;

	private final TransactionTemplate tx;

	private final BillingService billing;

	InterviewService(JdbcClient jdbc, ProfileService profiles, InterviewBank bank, InterviewAi ai, ContentCatalog content, AuditService audit,
			JsonMapper json, TransactionTemplate tx, BillingService billing) {
		this.jdbc = jdbc;
		this.profiles = profiles;
		this.bank = bank;
		this.ai = ai;
		this.content = content;
		this.audit = audit;
		this.json = json;
		this.tx = tx;
		this.billing = billing;
	}

	Interview start(UUID userId, Long jobId) {
		billing.require(userId, BillingService.Feature.INTERVIEWS);
		ProfileData profile = profiles.findConfirmed(userId)
			.orElseThrow(() -> new BadRequestException("profile_needed", "Save your profile first, so we can ask about your own projects and skills."));
		record Job(String title, String company, List<String> skills) {
		}
		Job job = jobId == null ? new Job(null, null, List.of()) : jdbc.sql("SELECT title, company, skills FROM jobs WHERE id = ?").param(jobId)
			.query((rs, n) -> new Job(rs.getString(1), rs.getString(2), List.of((String[]) rs.getArray(3).getArray()))).optional()
			.orElseThrow(() -> new NotFoundException("Job not found."));
		var recent = new HashSet<>(jdbc.sql("""
				SELECT question_id FROM interview_questions WHERE interview_id IN
				  (SELECT id FROM interviews WHERE user_id = ? ORDER BY created_at DESC, id DESC LIMIT 3)
				""").param(userId).query(String.class).list());
		List<Planned> plan = new ArrayList<>(InterviewPlanner.plan(profile, job.skills(), recent, bank, new Random()));

		long round = jdbc.sql("SELECT count(*) FROM interviews WHERE user_id = ?").param(userId).query(Long.class).single();
		// Outside the transaction: an AI call can take seconds.
		List<String> own = ai.projectQuestions(userId, profile.projects(), round);
		for (int i = 0, used = 0; i < plan.size() && used < own.size(); i++) {
			Planned p = plan.get(i);
			if (p.kind() == Kind.PROJECT) {
				plan.set(i, new Planned(p.id() + "-ai", p.kind(), null, own.get(used++), p.tip(), p.points(), null));
			}
		}
		long id = tx.execute(s -> {
			long created = jdbc.sql("INSERT INTO interviews (user_id, role, company) VALUES (?, ?, ?) RETURNING id")
				.params(userId, job.title(), job.company()).query(Long.class).single();
			for (int i = 0; i < plan.size(); i++) {
				Planned p = plan.get(i);
				jdbc.sql("""
						INSERT INTO interview_questions (interview_id, position, question_id, kind, topic, question, tip, points, sample)
						VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)
						""").params(created, i, p.id(), p.kind().name(), cut(p.topic(), 80), cut(p.question(), 500), p.tip(), json.writeValueAsString(p.points()), cut(p.sample(), 2000))
					.update();
			}
			jdbc.sql("DELETE FROM interviews WHERE user_id = ? AND id NOT IN (SELECT id FROM interviews WHERE user_id = ? ORDER BY created_at DESC, id DESC LIMIT ?)")
				.params(userId, userId, KEEP).update();
			audit.record(userId, "INTERVIEW_START", "interview " + created);
			return created;
		});
		return get(userId, id);
	}

	List<Summary> list(UUID userId) {
		return jdbc.sql("SELECT id FROM interviews WHERE user_id = ? ORDER BY created_at DESC, id DESC").param(userId).query(Long.class).list().stream()
			.map(id -> get(userId, id)).map(i -> {
				Review r = review(i.questions(), null);
				return new Summary(i.id(), i.role(), i.company(), i.createdAt(), i.finished(), r.answered(), i.questions().size(), r.covered(), r.total());
			}).toList();
	}

	Interview get(UUID userId, long id) {
		Head h = head(userId, id);
		List<Question> questions = jdbc.sql("SELECT position, kind, topic, question, tip, points, sample, answer FROM interview_questions WHERE interview_id = ? ORDER BY position")
			.param(id).query((rs, n) -> question(rs)).list();
		return new Interview(h.id(), h.role(), h.company(), h.createdAt(), h.finished(), questions, h.finished() ? review(questions, h.ai()) : null);
	}

	/** Can be repeated until the interview is finished: trying again is the point of practice. */
	Question answer(UUID userId, long id, int position, String answer) {
		requireOpen(userId, id);
		int n = jdbc.sql("UPDATE interview_questions SET answer = ?, answered_at = now() WHERE interview_id = ? AND position = ?")
			.params(answer.strip(), id, position).update();
		if (n == 0) {
			throw new NotFoundException("Question not found.");
		}
		return get(userId, id).questions().get(position);
	}

	Interview finish(UUID userId, long id) {
		requireOpen(userId, id);
		List<InterviewAi.QA> answers = get(userId, id).questions().stream().filter(q -> q.answer() != null)
			.map(q -> new InterviewAi.QA(q.question(), q.answer())).toList();
		if (answers.isEmpty()) {
			throw new BadRequestException("no_answers", "Answer at least one question first.");
		}
		String review = ai.review(userId, answers).map(json::writeValueAsString).orElse(null);
		jdbc.sql("UPDATE interviews SET finished_at = now(), ai_review = ?::jsonb WHERE id = ?").params(review, id).update();
		audit.record(userId, "INTERVIEW_FINISH", "interview " + id + " answers=" + answers.size());
		return get(userId, id);
	}

	void delete(UUID userId, long id) {
		head(userId, id);
		jdbc.sql("DELETE FROM interviews WHERE id = ?").param(id).update();
		audit.record(userId, "INTERVIEW_DELETE", "interview " + id);
	}

	private void requireOpen(UUID userId, long id) {
		if (head(userId, id).finished()) {
			throw new BadRequestException("interview_finished", "This interview is finished. Start a new one to practise again.");
		}
	}

	/** Also the ownership check: someone else's interview is simply not found. */
	private Head head(UUID userId, long id) {
		return jdbc.sql("SELECT id, role, company, created_at, finished_at, ai_review FROM interviews WHERE id = ? AND user_id = ?").params(id, userId)
			.query((rs, n) -> new Head(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getTimestamp(4).toInstant(), rs.getTimestamp(5) != null,
					rs.getString(6) == null ? null : json.readValue(rs.getString(6), InterviewAi.Review.class)))
			.optional().orElseThrow(() -> new NotFoundException("Interview not found."));
	}

	private Question question(ResultSet rs) throws SQLException {
		String answer = rs.getString("answer");
		List<Point> points = json.readValue(rs.getString("points"), new TypeReference<List<Point>>() {
		});
		Feedback feedback = answer == null ? null : new Feedback(AnswerChecker.check(points, answer), AnswerChecker.words(answer), rs.getString("sample"));
		return new Question(rs.getInt("position"), Kind.valueOf(rs.getString("kind")), rs.getString("topic"), rs.getString("question"), rs.getString("tip"), answer, feedback);
	}

	/** Topics to revise: technical answers that missed half or more of the key points. */
	private Review review(List<Question> questions, InterviewAi.Review aiReview) {
		int answered = 0;
		int covered = 0;
		int total = 0;
		Map<String, Revise> revise = new LinkedHashMap<>();
		for (Question q : questions) {
			if (q.feedback() == null) {
				continue;
			}
			int hits = (int) q.feedback().points().stream().filter(Checked::hit).count();
			answered++;
			covered += hits;
			total += q.feedback().points().size();
			if (q.kind() == Kind.TECHNICAL && hits * 2 <= q.feedback().points().size()) {
				revise.put(q.topic(), new Revise(q.topic(), content.learnFor(q.topic())));
			}
		}
		return new Review(answered, covered, total, List.copyOf(revise.values()), aiReview);
	}

	private static String cut(String s, int max) {
		return s == null || s.length() <= max ? s : s.substring(0, max);
	}

}
