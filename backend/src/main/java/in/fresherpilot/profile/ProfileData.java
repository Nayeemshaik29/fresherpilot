package in.fresherpilot.profile;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The editable profile. Same shape for AI output, API request and API response. */
public record ProfileData(
		@Size(max = 200) String fullName,
		@Size(max = 300) String headline,
		@Pattern(regexp = "FRESHER|INTERN|EXPERIENCED") String experienceLevel,
		@Size(max = 60) List<@NotBlank @Size(max = 60) String> skills,
		@Size(max = 10) List<@NotBlank @Size(max = 100) String> targetRoles,
		@Size(max = 10) List<@NotBlank @Size(max = 60) String> preferredCities,
		@Size(max = 15) List<@Valid Project> projects,
		@Size(max = 8) List<@Valid Education> education,
		@Size(max = 10) List<@Valid Experience> experience) {

	public record Project(@NotBlank @Size(max = 150) String name, @Size(max = 600) String description,
			@Size(max = 20) List<@NotBlank @Size(max = 60) String> techStack,
			@Size(max = 300) @Pattern(regexp = "^(https?://.*)?$", message = "must start with http:// or https://") String url) {
	}

	public record Education(@Size(max = 150) String degree, @Size(max = 150) String field,
			@Size(max = 200) String institution, @Min(1980) @Max(2040) Integer startYear,
			@Min(1980) @Max(2040) Integer endYear, @Size(max = 40) String score) {
	}

	public record Experience(@Size(max = 150) String title, @Size(max = 150) String company,
			@Size(max = 40) String duration, @Size(max = 600) String summary) {
	}

}
