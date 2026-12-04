package in.fresherpilot.common;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.parser.Parser;
import org.jsoup.safety.Safelist;

/** Third-party HTML (job posts, emails) → safe plain text with paragraph breaks. The UI never renders source HTML. */
public final class HtmlText {

	public static final int MAX_CHARS = 8000;

	private HtmlText() {
	}

	/** At most {@link #MAX_CHARS}: what we store and show. */
	public static String toPlain(String html) {
		String text = toFullPlain(html);
		return text.length() > MAX_CHARS ? text.substring(0, MAX_CHARS) + "…" : text;
	}

	public static String toFullPlain(String html) {
		if (html == null || html.isBlank()) {
			return "";
		}
		// Greenhouse double-escapes its HTML (&lt;div&gt;).
		String source = html.contains("&lt;") ? Parser.unescapeEntities(html, false) : html;
		Document doc = Jsoup.parse(source);
		doc.outputSettings(new Document.OutputSettings().prettyPrint(false));
		doc.select("br").after("\\n");
		doc.select("p, div, li, h1, h2, h3, h4, h5, tr, ul, ol").before("\\n");
		doc.select("li").prepend("• ");
		String withMarkers = doc.body() == null ? "" : doc.body().html().replace("\\n", "\n");
		return Parser.unescapeEntities(Jsoup.clean(withMarkers, "", Safelist.none(), new Document.OutputSettings().prettyPrint(false)), false)
			.replace(' ', ' ')
			.replaceAll("[ \\t]+", " ")
			.replaceAll(" *\\n *", "\n")
			.replaceAll("\\n{3,}", "\n\n")
			.strip();
	}

}
