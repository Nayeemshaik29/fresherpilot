package in.fresherpilot.profile;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import in.fresherpilot.common.BadRequestException;
import in.fresherpilot.profile.ContactService.Contact;
import in.fresherpilot.profile.ProfileService.ProfileView;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/profile")
class ProfileController {

	private static final Set<String> PDF_TYPES = Set.of("application/pdf", "application/x-pdf");

	private final ProfileService service;

	private final ContactService contacts;

	ProfileController(ProfileService service, ContactService contacts) {
		this.service = service;
		this.contacts = contacts;
	}

	@GetMapping
	ProfileView get(@AuthenticationPrincipal Jwt jwt) {
		return service.get(userId(jwt));
	}

	/** Upload a resume PDF (≤2 MB). Returns an AI-parsed DRAFT for the user to review. */
	@PostMapping(path = "/resume", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ProfileView uploadResume(@AuthenticationPrincipal Jwt jwt, @RequestPart("file") MultipartFile file,
			@RequestParam(defaultValue = "false") boolean consent) throws IOException {
		if (file.getContentType() == null || !PDF_TYPES.contains(file.getContentType())) {
			throw new BadRequestException("not_pdf", "This file is not a PDF. Please upload your resume as a PDF.");
		}
		if (file.getSize() > PdfTextExtractor.MAX_BYTES) {
			throw new BadRequestException("file_too_large", "File is larger than 2 MB.");
		}
		return service.uploadResume(userId(jwt), file.getBytes(), consent);
	}

	/** Save the reviewed profile and mark it CONFIRMED. */
	@PutMapping
	ProfileView confirm(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ProfileData data) {
		return service.confirm(userId(jwt), data);
	}

	record SkillRequest(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 60) String skill) {
	}

	/** Add one skill (e.g. "I know this" on a skill gap). */
	@PostMapping("/skills")
	ProfileView addSkill(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SkillRequest req) {
		return service.addSkill(userId(jwt), req.skill());
	}

	/** Contact details for filling job applications (empty fields when not set). */
	@GetMapping("/contact")
	Contact contact(@AuthenticationPrincipal Jwt jwt) {
		return contacts.get(userId(jwt));
	}

	@PutMapping("/contact")
	Contact saveContact(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Contact contact) {
		return contacts.save(userId(jwt), contact);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
