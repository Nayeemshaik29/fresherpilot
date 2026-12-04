package in.fresherpilot.auth;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import in.fresherpilot.user.AppUser;

/** Issues and verifies the HS256 access tokens the PWA and extension send as `Authorization: Bearer`. */
@Component
public class JwtService {

	static final String ISSUER = "fresherpilot";

	/** Scope of Chrome extension tokens: valid only on /api/extension/** (see SecurityConfig). */
	static final String EXTENSION_SCOPE = "extension";

	private static final Duration EXTENSION_TTL = Duration.ofDays(30);

	private static final Logger log = LoggerFactory.getLogger(JwtService.class);

	private final JwtEncoder encoder;

	private final JwtDecoder decoder;

	private final AuthProperties props;

	JwtService(AuthProperties props, UserGate gate) {
		this.props = props;
		SecretKey key = new SecretKeySpec(secretBytes(props.jwtSecret()), "HmacSHA256");
		this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
		NimbusJwtDecoder dec = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
		dec.setJwtValidator(new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(
				JwtValidators.createDefaultWithIssuer(ISSUER), gate.validator()));
		this.decoder = dec;
	}

	public String issue(AppUser user) {
		return issue(user, props.tokenTtl(), null);
	}

	/** Least privilege: can read the autofill fields and add jobs to the board, nothing else. */
	public String issueForExtension(AppUser user) {
		return issue(user, EXTENSION_TTL, EXTENSION_SCOPE);
	}

	private String issue(AppUser user, Duration ttl, String scope) {
		Instant now = Instant.now();
		JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
			.issuer(ISSUER)
			.subject(user.getId().toString())
			.issuedAt(now)
			.expiresAt(now.plus(ttl))
			.id(UUID.randomUUID().toString());
		if (scope != null) {
			claims.claim("scope", scope);
		}
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
	}

	JwtDecoder decoder() {
		return decoder;
	}

	private static byte[] secretBytes(String configured) {
		if (configured == null || configured.isBlank()) {
			log.warn("JWT_SECRET is not set: using a random key. Tokens stop working on restart. Never run prod like this.");
			byte[] random = new byte[32];
			new SecureRandom().nextBytes(random);
			return random;
		}
		byte[] bytes = Base64.getDecoder().decode(configured.trim());
		if (bytes.length < 32) {
			throw new IllegalStateException("JWT_SECRET must be at least 32 bytes (base64). Use: openssl rand -base64 32");
		}
		return bytes;
	}

}
