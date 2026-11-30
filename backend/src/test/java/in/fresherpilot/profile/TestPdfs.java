package in.fresherpilot.profile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** Builds real PDFs in memory for tests. */
public final class TestPdfs {

	public static final String SAMPLE_RESUME = """
			Ravi Kumar
			Hyderabad | ravi@example.com
			B.Tech Computer Science, JNTU Hyderabad 2021 - 2025 CGPA 8.1
			Skills: Core Java, Spring Boot, MySQL, REST APIs, Git, Docker basics, React.js, DSA
			Project: Library Management System - Spring Boot and MySQL app with JWT login
			Project: Weather App - React app using OpenWeather API
			Internship: Java Developer Intern at Acme Labs, 3 months
			Open to roles in Bengaluru, Pune or Remote
			""";

	private TestPdfs() {
	}

	public static byte[] withText(String text) {
		return build(text, 1, false);
	}

	public static byte[] blankPages(int pages) {
		return build("", pages, false);
	}

	public static byte[] encrypted(String text) {
		return build(text, 1, true);
	}

	private static byte[] build(String text, int pages, boolean encrypt) {
		try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
			for (int i = 0; i < pages; i++) {
				PDPage page = new PDPage();
				doc.addPage(page);
				if (i == 0 && !text.isEmpty()) {
					try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
						cs.beginText();
						cs.setFont(font, 10);
						cs.setLeading(14);
						cs.newLineAtOffset(40, 740);
						for (String line : text.split("\n")) {
							cs.showText(line);
							cs.newLine();
						}
						cs.endText();
					}
				}
			}
			if (encrypt) {
				StandardProtectionPolicy policy = new StandardProtectionPolicy("owner", "user", new AccessPermission());
				policy.setEncryptionKeyLength(128);
				doc.protect(policy);
			}
			doc.save(out);
			return out.toByteArray();
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

}
