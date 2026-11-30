package in.fresherpilot.profile;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import in.fresherpilot.profile.ProfileData.Education;
import in.fresherpilot.profile.ProfileData.Experience;
import in.fresherpilot.profile.ProfileData.Project;

@Entity
@Table(name = "profiles")
class Profile {

	enum Status {

		DRAFT, CONFIRMED

	}

	@Id
	@Column(name = "user_id")
	private UUID userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Status status;

	@Column(name = "full_name")
	private String fullName;

	private String headline;

	@Column(name = "experience_level")
	private String experienceLevel;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(columnDefinition = "text[]", nullable = false)
	private List<String> skills;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(name = "target_roles", columnDefinition = "text[]", nullable = false)
	private List<String> targetRoles;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(name = "preferred_cities", columnDefinition = "text[]", nullable = false)
	private List<String> preferredCities;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb", nullable = false)
	private List<Project> projects;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb", nullable = false)
	private List<Education> education;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb", nullable = false)
	private List<Experience> experience;

	@Column(name = "resume_text")
	private String resumeText;

	@Column(name = "resume_sha256")
	private String resumeSha256;

	@Column(name = "parsed_by")
	private String parsedBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "confirmed_at")
	private Instant confirmedAt;

	protected Profile() {
	}

	Profile(UUID userId) {
		this.userId = userId;
		this.createdAt = Instant.now();
	}

	void applyParsed(ProfileData data, String resumeText, String sha256, String parsedBy) {
		apply(data);
		this.resumeText = resumeText;
		this.resumeSha256 = sha256;
		this.parsedBy = parsedBy;
		this.status = Status.DRAFT;
	}

	void confirm(ProfileData data) {
		apply(data);
		this.status = Status.CONFIRMED;
		this.confirmedAt = Instant.now();
	}

	private void apply(ProfileData d) {
		this.fullName = d.fullName();
		this.headline = d.headline();
		this.experienceLevel = d.experienceLevel();
		this.skills = d.skills();
		this.targetRoles = d.targetRoles();
		this.preferredCities = d.preferredCities();
		this.projects = d.projects();
		this.education = d.education();
		this.experience = d.experience();
		this.updatedAt = Instant.now();
	}

	ProfileData toData() {
		return new ProfileData(fullName, headline, experienceLevel, skills, targetRoles, preferredCities, projects,
				education, experience);
	}

	Status getStatus() {
		return status;
	}

	String getParsedBy() {
		return parsedBy;
	}

	Instant getUpdatedAt() {
		return updatedAt;
	}

}
