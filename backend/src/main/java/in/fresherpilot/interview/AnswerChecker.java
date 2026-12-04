package in.fresherpilot.interview;

import java.util.List;
import java.util.Locale;

import in.fresherpilot.interview.InterviewBank.Point;

/**
 * Which key points an answer mentions. Plain word matching: it can't tell a right statement from a wrong one, so the UI
 * calls it a check of what was mentioned, never a score of correctness.
 */
final class AnswerChecker {

	record Checked(String label, boolean hit) {
	}

	private AnswerChecker() {
	}

	static List<Checked> check(List<Point> points, String answer) {
		String text = " " + norm(answer) + " ";
		return points.stream().map(p -> new Checked(p.label(), p.any().stream().anyMatch(k -> mentions(text, k)))).toList();
	}

	static int words(String answer) {
		String t = answer == null ? "" : answer.strip();
		return t.isEmpty() ? 0 : t.split("\\s+").length;
	}

	/** Matches from the start of a word ("collision" covers "collisions"); very short words must match whole. */
	private static boolean mentions(String text, String keyword) {
		if (keyword.equals("#")) {
			return text.chars().anyMatch(Character::isDigit);
		}
		String k = norm(keyword);
		if (k.isEmpty()) {
			return false;
		}
		boolean whole = k.length() - k.lastIndexOf(' ') - 1 <= 3;
		return text.contains(" " + k + (whole ? " " : ""));
	}

	/** Keeps + and # so C++ and C# survive. */
	static String norm(String s) {
		return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}+#]+", " ").strip();
	}

}
