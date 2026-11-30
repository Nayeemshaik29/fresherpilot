package in.fresherpilot.profile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import in.fresherpilot.common.BadRequestException;

/**
 * Validates an uploaded resume and pulls out its text. Checks: size, %PDF magic bytes (the browser-sent content type
 * is not trusted), not encrypted, page count, and that it actually contains text (not a scanned image).
 */
@Component
class PdfTextExtractor {

	static final int MAX_BYTES = 2 * 1024 * 1024;

	static final int MAX_PAGES = 10;

	static final int MAX_CHARS = 20_000;

	private static final byte[] MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);

	String extract(byte[] bytes) {
		if (bytes == null || bytes.length == 0) {
			throw new BadRequestException("empty_file", "The file is empty.");
		}
		if (bytes.length > MAX_BYTES) {
			throw new BadRequestException("file_too_large", "File is larger than 2 MB.");
		}
		if (!hasPdfMagic(bytes)) {
			throw new BadRequestException("not_pdf", "This file is not a PDF. Please upload your resume as a PDF.");
		}
		try (PDDocument doc = Loader.loadPDF(bytes)) {
			if (doc.isEncrypted()) {
				throw new BadRequestException("encrypted_pdf", "This PDF is password-protected. Please upload an unlocked copy.");
			}
			if (doc.getNumberOfPages() > MAX_PAGES) {
				throw new BadRequestException("too_many_pages", "Resume is longer than 10 pages.");
			}
			String text = new PDFTextStripper().getText(doc)
				.replace('\u0000', ' ')
				.replaceAll("[ \\t\\x0B\\f\\r]+", " ")
				.replaceAll("\\n\\s*\\n+", "\n")
				.strip();
			if (text.length() < 100) {
				throw new BadRequestException("no_text",
						"We couldn't read text from this PDF. It may be a scanned image. Export your resume from Word or Google Docs as PDF and try again.");
			}
			return text.length() > MAX_CHARS ? text.substring(0, MAX_CHARS) : text;
		}
		catch (IOException e) {
			throw new BadRequestException("invalid_pdf", "This PDF looks damaged. Please export it again and retry.");
		}
	}

	/** PDF spec allows junk before the header; readers accept it within the first 1024 bytes. */
	static boolean hasPdfMagic(byte[] bytes) {
		int limit = Math.min(bytes.length - MAGIC.length, 1024);
		outer: for (int i = 0; i <= limit; i++) {
			for (int j = 0; j < MAGIC.length; j++) {
				if (bytes[i + j] != MAGIC[j]) {
					continue outer;
				}
			}
			return true;
		}
		return false;
	}

}
