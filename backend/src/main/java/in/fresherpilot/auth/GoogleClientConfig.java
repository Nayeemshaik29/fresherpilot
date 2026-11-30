package in.fresherpilot.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;

/**
 * Registers Google sign-in only when GOOGLE_CLIENT_ID/SECRET are set, so the app (and tests) start without them.
 * Phase 1 asks only for openid/email/profile; Gmail scopes are requested incrementally in Phase 4.
 */
@Configuration(proxyBeanMethods = false)
@Conditional(GoogleConfiguredCondition.class)
class GoogleClientConfig {

	@Bean
	ClientRegistrationRepository clientRegistrationRepository(AuthProperties props) {
		return new InMemoryClientRegistrationRepository(CommonOAuth2Provider.GOOGLE.getBuilder("google")
			.clientId(props.google().clientId())
			.clientSecret(props.google().clientSecret())
			.scope("openid", "email", "profile")
			.build());
	}

}
