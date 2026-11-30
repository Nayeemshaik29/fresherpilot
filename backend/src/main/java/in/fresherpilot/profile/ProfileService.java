package in.fresherpilot.profile;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.common.BadRequestException;
import in.fresherpilot.common.NotFoundException;
import in.fresherpilot.user.UserService;

@Service
public class ProfileService {

	private final ProfileRepository profiles;

	private final PdfTextExtractor pdf;

	private final ResumeParser parser;

	private final UserService users;

	private final AuditService audit;

	ProfileService(ProfileRepository profiles, PdfTextExtractor pdf, ResumeParser parser, UserService users,
			AuditService audit) {
		this.profiles = profiles;
		this.pdf = pdf;
		this.parser = parser;
		this.users = users;
		this.audit = audit;
	}

	/** NONE, DRAFT or CONFIRMED. */
	@Transactional(readOnly = true)
	public String status(UUID userId) {
		return profiles.findById(userId).map(p -> p.getStatus().name()).orElse("NONE");
	}

	/** Not transactional on purpose: the LLM call must not hold a DB connection open. */
	ProfileView uploadResume(UUID userId, byte[] pdfBytes, boolean consent) {
		if (!consent && users.get(userId).getAiConsentAt() == null) {
			throw new BadRequestException("consent_required", "Please agree to let FresherPilot read your resume.");
		}
		users.recordAiConsent(userId);
		String text = pdf.extract(pdfBytes);
		ResumeParser.Parsed parsed = parser.parse(userId, text);
		Profile p = profiles.findById(userId).orElseGet(() -> new Profile(userId));
		p.applyParsed(parsed.data(), text, sha256(text), parsed.parsedBy());
		profiles.save(p);
		audit.record(userId, "RESUME_PARSED", "by " + parsed.parsedBy() + ", skills=" + parsed.data().skills().size());
		return view(p);
	}

	@Transactional(readOnly = true)
	ProfileView get(UUID userId) {
		return profiles.findById(userId).map(ProfileService::view)
			.orElseThrow(() -> new NotFoundException("No profile yet. Upload your resume first."));
	}

	@Transactional
	ProfileView confirm(UUID userId, ProfileData data) {
		Profile p = profiles.findById(userId).orElseGet(() -> new Profile(userId));
		p.confirm(ProfileNormalizer.normalize(data));
		profiles.save(p);
		audit.record(userId, "PROFILE_CONFIRMED", null);
		return view(p);
	}

	private static ProfileView view(Profile p) {
		return new ProfileView(p.toData(), p.getStatus().name(), p.getParsedBy(), p.getUpdatedAt());
	}

	private static String sha256(String s) {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(md.digest(s.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	/** parsedBy: gemini | groq | basic (keyword fallback) | null (typed by hand). */
	record ProfileView(ProfileData profile, String status, String parsedBy, Instant updatedAt) {
	}

}
