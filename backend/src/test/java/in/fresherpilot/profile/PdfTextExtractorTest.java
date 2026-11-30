package in.fresherpilot.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import in.fresherpilot.common.BadRequestException;

class PdfTextExtractorTest {

	private final PdfTextExtractor extractor = new PdfTextExtractor();

	@Test
	void extractsTextFromRealPdf() {
		String text = extractor.extract(TestPdfs.withText(TestPdfs.SAMPLE_RESUME));
		assertThat(text).contains("Ravi Kumar").contains("Spring Boot").contains("Hyderabad");
	}

	@Test
	void rejectsNonPdfEvenIfRenamed() {
		byte[] png = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0 };
		assertCode(png, "not_pdf");
	}

	@Test
	void rejectsEmptyAndOversizedFiles() {
		assertCode(new byte[0], "empty_file");
		assertCode(new byte[PdfTextExtractor.MAX_BYTES + 1], "file_too_large");
	}

	@Test
	void rejectsScannedOrBlankPdf() {
		assertCode(TestPdfs.blankPages(1), "no_text");
	}

	@Test
	void rejectsTooManyPages() {
		assertCode(TestPdfs.blankPages(PdfTextExtractor.MAX_PAGES + 1), "too_many_pages");
	}

	@Test
	void rejectsCorruptPdf() {
		assertCode("%PDF-1.7 garbage that is not a pdf".getBytes(StandardCharsets.US_ASCII), "invalid_pdf");
	}

	@Test
	void rejectsPasswordProtectedPdf() {
		// Loader cannot open it without the password → reported as encrypted/invalid, never parsed.
		assertThatThrownBy(() -> extractor.extract(TestPdfs.encrypted(TestPdfs.SAMPLE_RESUME)))
			.isInstanceOf(BadRequestException.class)
			.extracting(e -> ((BadRequestException) e).getCode())
			.isIn("encrypted_pdf", "invalid_pdf");
	}

	@Test
	void findsMagicBytesAfterLeadingJunk() {
		byte[] withJunk = ("\n\n  %PDF-1.4").getBytes(StandardCharsets.US_ASCII);
		assertThat(PdfTextExtractor.hasPdfMagic(withJunk)).isTrue();
	}

	private void assertCode(byte[] bytes, String code) {
		assertThatThrownBy(() -> extractor.extract(bytes)).isInstanceOf(BadRequestException.class)
			.extracting(e -> ((BadRequestException) e).getCode())
			.isEqualTo(code);
	}

}
