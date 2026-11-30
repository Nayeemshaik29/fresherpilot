package in.fresherpilot.notify;

import java.net.http.HttpClient;
import java.security.GeneralSecurityException;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(NotifyConfig.NotifyProperties.class)
class NotifyConfig {

	/**
	 * @param vapidPublicKey / vapidPrivateKey base64url, from {@code npx web-push generate-vapid-keys}
	 * @param vapidSubject contact for push services (mailto: or https URL); must not be a user's address
	 * @param emailProvider brevo | resend | none
	 */
	@ConfigurationProperties("app.notify")
	record NotifyProperties(String vapidPublicKey, String vapidPrivateKey, String vapidSubject, String emailProvider,
			String emailApiKey, String emailFrom, String digestCron) {

		boolean pushConfigured() {
			return notBlank(vapidPublicKey) && notBlank(vapidPrivateKey);
		}

		boolean emailConfigured() {
			return notBlank(emailApiKey) && notBlank(emailFrom) && !"none".equalsIgnoreCase(emailProvider);
		}

		private static boolean notBlank(String s) {
			return s != null && !s.isBlank();
		}

	}

	@Bean
	PushGateway pushGateway(NotifyProperties props) throws GeneralSecurityException {
		if (!props.pushConfigured()) {
			return new PushGateway.Disabled();
		}
		HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build();
		return new WebPushSender(http, props.vapidPublicKey().strip(), props.vapidPrivateKey().strip(), props.vapidSubject());
	}

	@Bean
	EmailSender emailSender(NotifyProperties props, RestClient.Builder builder) {
		if (!props.emailConfigured()) {
			return new EmailSender.Disabled();
		}
		return "resend".equalsIgnoreCase(props.emailProvider())
				? new EmailSender.Resend(builder.clone(), props.emailApiKey(), props.emailFrom())
				: new EmailSender.Brevo(builder.clone(), props.emailApiKey(), props.emailFrom());
	}

}
