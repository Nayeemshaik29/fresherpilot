package in.fresherpilot.user;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class AppUser {

	@Id
	private UUID id;

	@Column(name = "google_sub", nullable = false, unique = true)
	private String googleSub;

	@Column(nullable = false, unique = true)
	private String email;

	private String name;

	@Column(name = "avatar_url")
	private String avatarUrl;

	@Column(name = "ai_consent_at")
	private Instant aiConsentAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "last_login_at", nullable = false)
	private Instant lastLoginAt;

	protected AppUser() {
	}

	AppUser(String googleSub, String email) {
		this.id = UUID.randomUUID();
		this.googleSub = googleSub;
		this.email = email;
		this.createdAt = Instant.now();
		this.lastLoginAt = this.createdAt;
	}

	void refreshFromLogin(String email, String name, String avatarUrl) {
		this.email = email;
		this.name = name;
		this.avatarUrl = avatarUrl;
		this.lastLoginAt = Instant.now();
	}

	public void recordAiConsent() {
		if (aiConsentAt == null) {
			aiConsentAt = Instant.now();
		}
	}

	public UUID getId() {
		return id;
	}

	public String getEmail() {
		return email;
	}

	public String getName() {
		return name;
	}

	public String getAvatarUrl() {
		return avatarUrl;
	}

	public Instant getAiConsentAt() {
		return aiConsentAt;
	}

}
