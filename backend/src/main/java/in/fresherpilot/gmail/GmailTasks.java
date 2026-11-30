package in.fresherpilot.gmail;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import in.fresherpilot.auth.AuthProperties;
import in.fresherpilot.queue.TaskHandler;
import in.fresherpilot.queue.TaskQueue;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

/** Beans for Gmail + the GMAIL_SYNC background task (on connect, on demand, and daily). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(GmailProperties.class)
public class GmailTasks {

	public static final String SYNC = "GMAIL_SYNC";

	static String syncKey(UUID userId) {
		return "gmail-sync:" + userId;
	}

	private static RestClient.Builder http(RestClient.Builder builder) {
		HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
		JdkClientHttpRequestFactory f = new JdkClientHttpRequestFactory(client);
		f.setReadTimeout(Duration.ofSeconds(20));
		return builder.clone().requestFactory(f);
	}

	@Bean
	GmailApi gmailApi(RestClient.Builder builder, GmailProperties props, AuthProperties auth) {
		return new GoogleGmailApi(http(builder).build(), props, auth.google().clientId(), auth.google().clientSecret());
	}

	@Bean
	DomainAgeLookup domainAgeLookup(RestClient.Builder builder, JdbcClient jdbc) {
		return new DomainAgeLookup.Rdap(http(builder).build(), jdbc);
	}

	@Bean
	TaskHandler gmailSyncHandler(InboxService inbox) {
		return new TaskHandler() {
			@Override
			public String type() {
				return SYNC;
			}

			@Override
			public void handle(String payload) {
				inbox.sync(UUID.fromString(payload));
			}
		};
	}

	@Component
	static class DailySync {

		private final JdbcClient jdbc;

		private final TaskQueue queue;

		DailySync(JdbcClient jdbc, TaskQueue queue) {
			this.jdbc = jdbc;
			this.queue = queue;
		}

		@Scheduled(cron = "${app.gmail.sync-cron}", zone = "Asia/Kolkata")
		@SchedulerLock(name = "gmail-daily-sync", lockAtMostFor = "PT30M")
		void daily() {
			for (UUID userId : jdbc.sql("SELECT user_id FROM gmail_accounts").query(UUID.class).list()) {
				queue.enqueue(SYNC, userId.toString(), syncKey(userId), Duration.ZERO);
			}
		}

	}

}
