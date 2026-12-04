package in.fresherpilot.interview;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Curated questions (content/interview.json). Works with no AI and no cost. */
@Component
class InterviewBank {

	/**
	 * @param any words or phrases (lower case); one of them in the answer covers the point. "#" means any digit.
	 */
	record Point(String label, List<String> any) {
	}

	record Entry(String id, String skill, String question, String tip, List<Point> points, String answer) {
	}

	record Bank(List<Entry> technical, List<Entry> hr) {
	}

	private final Bank bank;

	InterviewBank(JsonMapper json) throws IOException {
		try (InputStream in = new ClassPathResource("content/interview.json").getInputStream()) {
			bank = json.rebuild().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build().readValue(in, Bank.class);
		}
	}

	List<Entry> technical() {
		return bank.technical();
	}

	List<Entry> hr() {
		return bank.hr();
	}

}
