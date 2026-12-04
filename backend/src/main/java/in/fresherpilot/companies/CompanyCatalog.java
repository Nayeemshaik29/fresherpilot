package in.fresherpilot.companies;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Companies we follow (content/companies.json). Those with a source/board publish an official job-board feed that we
 * read once a day; the rest have no public feed, so we only link to their official careers page.
 */
@Component
public class CompanyCatalog {

	public enum Purpose {

		/** Send applications or hiring questions. */
		APPLY,
		/** Check whether a recruiter or offer is real. */
		VERIFY,
		/** Disability accommodation requests only. */
		ACCESSIBILITY

	}

	public record Contact(String email, Purpose purpose, String note, String sourceUrl) {
	}

	public record Company(String id, String name, String domain, String careersUrl, String source, String board, List<Contact> contacts) {

		public Company {
			contacts = contacts == null ? List.of() : List.copyOf(contacts);
		}

		public boolean live() {
			return board != null;
		}

	}

	private final List<Company> companies;

	CompanyCatalog(JsonMapper json) throws IOException {
		try (InputStream in = new ClassPathResource("content/companies.json").getInputStream()) {
			companies = List.copyOf(json.readValue(in, new TypeReference<List<Company>>() {
			}));
		}
	}

	public List<Company> all() {
		return companies;
	}

	public Optional<Company> byId(String id) {
		return companies.stream().filter(c -> c.id().equals(id)).findFirst();
	}

	public Optional<Company> byBoard(String source, String board) {
		return companies.stream().filter(c -> source.equals(c.source()) && board.equals(c.board())).findFirst();
	}

	public List<String> boards(String source) {
		return companies.stream().filter(c -> source.equals(c.source())).map(Company::board).toList();
	}

}
