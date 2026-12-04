package in.fresherpilot.interview;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import in.fresherpilot.interview.InterviewBank.Entry;
import in.fresherpilot.interview.InterviewBank.Point;
import in.fresherpilot.profile.ProfileData;
import in.fresherpilot.profile.ProfileData.Education;
import in.fresherpilot.profile.ProfileData.Project;

/** Picks 7 questions the way a fresher interview usually runs: introduction, your projects, your skills, HR. */
final class InterviewPlanner {

	enum Kind {

		INTRO, PROJECT, TECHNICAL, HR

	}

	record Planned(String id, Kind kind, String topic, String question, String tip, List<Point> points, String sample) {
	}

	private static final int TECHNICAL = 3;

	private static final List<String> FUNDAMENTALS = List.of("Data Structures & Algorithms", "OOP", "DBMS", "Operating Systems", "Computer Networks", "Git");

	/** Skills we have no own questions for, and the closest topic that interviewers ask about. */
	private static final Map<String, String> CLOSEST = Map.ofEntries(Map.entry("MySQL", "SQL"), Map.entry("PostgreSQL", "SQL"),
			Map.entry("Oracle Database", "SQL"), Map.entry("SQLite", "SQL"), Map.entry("GitHub", "Git"), Map.entry("TypeScript", "JavaScript"),
			Map.entry("Node.js", "JavaScript"), Map.entry("Express.js", "REST APIs"), Map.entry("Next.js", "React"), Map.entry("Spring Framework", "Spring Boot"),
			Map.entry("Hibernate", "SQL"), Map.entry("Django", "Python"), Map.entry("Flask", "Python"), Map.entry("FastAPI", "REST APIs"),
			Map.entry("Pandas", "Python"), Map.entry("NumPy", "Python"), Map.entry("scikit-learn", "Machine Learning"), Map.entry("TensorFlow", "Machine Learning"),
			Map.entry("PyTorch", "Machine Learning"), Map.entry("Deep Learning", "Machine Learning"), Map.entry("LLMs", "RAG"), Map.entry("LangChain", "RAG"),
			Map.entry("Vector Databases", "RAG"), Map.entry("Power BI", "Excel"), Map.entry("Selenium", "Manual Testing"), Map.entry("Mockito", "JUnit"),
			Map.entry("Kubernetes", "Docker"), Map.entry("Postman", "REST APIs"));

	private InterviewPlanner() {
	}

	/**
	 * @param jobSkills skills of the job being practised for (asked first), or empty
	 * @param recent ids asked in the last few interviews, avoided while there are others
	 */
	static List<Planned> plan(ProfileData p, Collection<String> jobSkills, Set<String> recent, InterviewBank bank, Random random) {
		List<Planned> out = new ArrayList<>();
		out.add(intro(p));
		out.addAll(projects(p, random));
		Set<String> topics = new LinkedHashSet<>();
		for (List<String> group : List.of(List.copyOf(jobSkills), p.skills() == null ? List.<String>of() : p.skills(), FUNDAMENTALS)) {
			List<String> shuffled = new ArrayList<>(group);
			Collections.shuffle(shuffled, random);
			shuffled.forEach(s -> topics.add(CLOSEST.getOrDefault(s, s)));
		}
		out.addAll(technical(topics, recent, bank.technical(), random));
		Entry hr = pick(bank.hr(), recent, random);
		out.add(new Planned(hr.id(), Kind.HR, null, hr.question(), hr.tip(), hr.points(), hr.answer()));
		return out;
	}

	private static List<Planned> technical(Set<String> topics, Set<String> recent, List<Entry> bank, Random random) {
		List<Planned> out = new ArrayList<>();
		// First pass: fresh questions, one per topic. Second pass: repeats, only if a small bank left us short.
		for (boolean allowRecent : new boolean[] { false, true }) {
			for (String topic : topics) {
				List<Entry> options = bank.stream().filter(e -> e.skill().equals(topic) && (allowRecent || !recent.contains(e.id()))
						&& out.stream().noneMatch(o -> o.topic().equals(topic))).toList();
				if (out.size() < TECHNICAL && !options.isEmpty()) {
					Entry e = options.get(random.nextInt(options.size()));
					out.add(new Planned(e.id(), Kind.TECHNICAL, e.skill(), e.question(), null, e.points(), e.answer()));
				}
			}
		}
		return out;
	}

	private static Entry pick(List<Entry> all, Set<String> recent, Random random) {
		List<Entry> fresh = all.stream().filter(e -> !recent.contains(e.id())).toList();
		List<Entry> from = fresh.isEmpty() ? all : fresh;
		return from.get(random.nextInt(from.size()));
	}

	static Planned intro(ProfileData p) {
		List<String> skills = p.skills() == null ? List.of() : p.skills();
		Education edu = p.education() == null || p.education().isEmpty() ? null : p.education().getFirst();
		Project project = p.projects() == null || p.projects().isEmpty() ? null : p.projects().getFirst();
		String role = p.targetRoles() == null || p.targetRoles().isEmpty() ? "software developer" : p.targetRoles().getFirst();
		String study = edu == null ? "[your degree and college]"
				: String.join(" ", nonBlank(edu.degree(), edu.field())) + (blank(edu.institution()) ? "" : " from " + edu.institution());
		String sample = "I'm %s. I studied %s. I work mostly with %s. My favourite project is %s: [say in one sentence what it does and what you built yourself]. I'm looking for a %s role where I can learn from a good team and do useful work from the start."
			.formatted(blank(p.fullName()) ? "[your name]" : p.fullName().strip(), study,
					skills.isEmpty() ? "[your top skills]" : String.join(", ", skills.subList(0, Math.min(3, skills.size()))),
					project == null ? "[your project]" : project.name(), role);
		List<String> skillWords = new ArrayList<>(skills);
		skillWords.add("skill");
		return new Planned("intro", Kind.INTRO, null, "Tell me about yourself.", "Aim for about one minute: studies, skills, one project, what you want next.",
				List.of(new Point("Your studies", List.of("studied", "graduat", "degree", "b tech", "btech", "b e", "bsc", "b sc", "bca", "mca", "college", "university", "final year", "engineering")),
						new Point("Your main skills", skillWords), new Point("A project you built", List.of("project", "built", "developed", "created")),
						new Point("What you are looking for", List.of("looking for", "want", "interested", "goal", "hope", "would like"))),
				sample);
	}

	/** Two questions about the user's own projects (different projects when there are two). */
	static List<Planned> projects(ProfileData p, Random random) {
		List<Project> all = new ArrayList<>(p.projects() == null ? List.of() : p.projects());
		Collections.shuffle(all, random);
		Project first = all.isEmpty() ? null : all.getFirst();
		Project second = all.size() > 1 ? all.get(1) : first;
		List<Planned> out = new ArrayList<>();
		String name = first == null ? "a project or assignment you worked on" : "your project \"" + first.name() + "\"";
		List<String> tech = new ArrayList<>(first == null || first.techStack() == null ? List.of() : first.techStack());
		tech.addAll(List.of("used", "using", "written in"));
		out.add(new Planned("project-walk", Kind.PROJECT, first == null ? null : first.name(),
				"Walk me through " + name + ". What problem does it solve, and what did you build yourself?",
				"Order: the problem, what you built, the tools, the result.",
				List.of(new Point("The problem or who it helps", List.of("problem", "help", "users", "so that", "allow", "because", "needed")),
						new Point("What you did yourself", List.of("i built", "i wrote", "i designed", "i created", "i made", "i developed", "i implemented", "i worked", "my part", "i was responsible", "i added")),
						new Point("The tools you used", tech), new Point("A result or a number", List.of("#", "result", "deployed", "live", "faster", "finished", "won", "used by"))),
				null));
		String name2 = second == null ? "that project" : "\"" + second.name() + "\"";
		if (second != null && second.techStack() != null && !second.techStack().isEmpty() && random.nextBoolean()) {
			String t = second.techStack().get(random.nextInt(second.techStack().size()));
			out.add(new Planned("project-why", Kind.PROJECT, second.name(), "Why did you choose " + t + " for " + name2 + "? What else could you have used?",
					"\"Our college taught it\" is a fine start. Add one real advantage and one limit.",
					List.of(new Point("A reason", List.of("because", "since", "reason", "so that", "easy", "fast", "better")),
							new Point("An alternative", List.of("instead", "alternative", "could have", "compared", "other option", "another")),
							new Point("A limit or trade-off", List.of("but", "however", "downside", "limit", "slower", "trade", "disadvantage"))),
					null));
		}
		else {
			out.add(new Planned("project-hard", Kind.PROJECT, second == null ? null : second.name(),
					"What was the hardest problem you faced in " + name2 + ", and how did you solve it?", "Pick one real problem. Say what you tried, not only the final fix.",
					List.of(new Point("What was hard", List.of("hard", "difficult", "challeng", "issue", "bug", "error", "slow", "crash", "stuck", "did not work", "didn t work")),
							new Point("What you tried", List.of("tried", "first", "checked", "searched", "read", "debug", "looked", "asked", "tested")),
							new Point("What fixed it", List.of("fixed", "solved", "solution", "changed", "finally", "worked", "replaced")),
							new Point("What you learned", List.of("learn", "next time", "now i", "since then", "understood"))),
					null));
		}
		return out;
	}

	private static boolean blank(String s) {
		return s == null || s.isBlank();
	}

	private static List<String> nonBlank(String... s) {
		return java.util.Arrays.stream(s).filter(x -> !blank(x)).toList();
	}

}
