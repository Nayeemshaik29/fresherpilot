package in.fresherpilot.auth;

import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Two chains:
 * <ol>
 * <li>{@code /oauth2/**, /login/**}: Google OAuth2 login dance (needs a short-lived session for `state`).</li>
 * <li>everything else: stateless API secured by our own JWT bearer tokens.</li>
 * </ol>
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AuthProperties.class)
class SecurityConfig {

	@Bean
	@Order(1)
	SecurityFilterChain loginChain(HttpSecurity http, ObjectProvider<ClientRegistrationRepository> registrations,
			OAuth2LoginSuccessHandler successHandler, AuthProperties props) throws Exception {
		http.securityMatcher("/oauth2/**", "/login/**");
		if (registrations.getIfAvailable() == null) {
			// Google not configured: these URLs simply don't exist.
			http.authorizeHttpRequests(a -> a.anyRequest().denyAll());
			return http.build();
		}
		http.authorizeHttpRequests(a -> a.anyRequest().permitAll())
			.oauth2Login(o -> o.successHandler(successHandler)
				.failureHandler((req, res, ex) -> res.sendRedirect(props.frontendUrl() + "/signin?error=google_failed")));
		// CSRF stays ON here: this chain uses a session for the OAuth round-trip (only GETs, so nothing to send a token for).
		return http.build();
	}

	@Bean
	@Order(2)
	SecurityFilterChain apiChain(HttpSecurity http, JwtService jwt, UserGate gate, in.fresherpilot.admin.UsageTracker usage,
			@org.springframework.beans.factory.annotation.Value("${app.rate-limit.per-user-per-minute:300}") int perUser,
			@org.springframework.beans.factory.annotation.Value("${app.rate-limit.per-ip-per-minute:120}") int perIp,
			@org.springframework.beans.factory.annotation.Value("${app.rate-limit.client-ip-header:}") String clientIpHeader,
			@org.springframework.beans.factory.annotation.Value("${app.rate-limit.debug-ip:false}") boolean debugIp) throws Exception {
		http.cors(Customizer.withDefaults())
			// CSRF off by design: this chain is STATELESS and authenticates only via the Authorization: Bearer header,
			// which browsers never attach automatically. No cookie or session authenticates any /api request, so a
			// cross-site request carries no credentials. (CodeQL java/spring-disabled-csrf-protection: reviewed.)
			.csrf(c -> c.disable())
			.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(a -> a
				.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
				.requestMatchers("/api/health", "/api/auth/providers", "/api/auth/dev-login", "/api/gmail/oauth/callback", "/api/notifications/unsubscribe", "/error").permitAll()
				.requestMatchers("/actuator/health/**", "/actuator/health", "/actuator/info", "/actuator/prometheus").permitAll()
				// The extension token and the app token are not interchangeable: each works only on its own endpoints.
				.requestMatchers("/api/extension/**").hasAuthority("SCOPE_" + JwtService.EXTENSION_SCOPE)
				.requestMatchers("/api/**").access((auth, ctx) -> new AuthorizationDecision(isAppUser(auth.get())))
				.anyRequest().denyAll())
			.oauth2ResourceServer(o -> o.jwt(j -> j.decoder(jwt.decoder())))
			// Rate limits + body cap + consent gate, after the JWT is authenticated so limits can be per user.
			.addFilterAfter(new RateLimitFilter(gate, usage, perUser, perIp, clientIpHeader, debugIp),
					org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter.class)
			.headers(h -> h
				.contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
				.referrerPolicy(r -> r.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
				.permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=(), payment=()"))
				// CORP only affects no-cors loads (e.g. <img>/<script> embedding); the PWA's CORS fetches still work.
				.crossOriginResourcePolicy(c -> c.policy(
						org.springframework.security.web.header.writers.CrossOriginResourcePolicyHeaderWriter.CrossOriginResourcePolicy.SAME_ORIGIN))
				.httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000)));
		return http.build();
	}

	private static boolean isAppUser(Authentication a) {
		return a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken)
				&& a.getAuthorities().stream().noneMatch(g -> ("SCOPE_" + JwtService.EXTENSION_SCOPE).equals(g.getAuthority()));
	}

	@Bean
	JwtDecoder jwtDecoder(JwtService jwt) {
		return jwt.decoder();
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(AuthProperties props) {
		CorsConfiguration cors = new CorsConfiguration();
		cors.setAllowedOrigins(props.allowedOrigins());
		cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
		cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
		cors.setMaxAge(3600L);
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		// Extension pages call with Origin chrome-extension://<id>. No cookies are involved, so the origin grants nothing:
		// the scoped bearer token is the only credential.
		CorsConfiguration extension = new CorsConfiguration();
		extension.setAllowedOriginPatterns(List.of("chrome-extension://*"));
		extension.setAllowedMethods(List.of("GET", "POST"));
		extension.setAllowedHeaders(List.of("Authorization", "Content-Type"));
		extension.setMaxAge(3600L);
		source.registerCorsConfiguration("/api/extension/**", extension);
		source.registerCorsConfiguration("/api/**", cors);
		return source;
	}

}
