package in.fresherpilot.learn;

import java.time.LocalDate;
import java.util.Collection;
import java.util.TreeSet;

/** Pure streak maths over the set of days with learning activity. */
public final class Streaks {

	public record Streak(int current, int longest, boolean activeToday) {
	}

	private Streaks() {
	}

	/** A streak survives until the end of the day after the last activity (so yesterday still counts). */
	static Streak compute(Collection<LocalDate> activeDays, LocalDate today) {
		TreeSet<LocalDate> days = new TreeSet<>(activeDays);
		boolean activeToday = days.contains(today);
		int current = 0;
		LocalDate cursor = activeToday ? today : today.minusDays(1);
		while (days.contains(cursor)) {
			current++;
			cursor = cursor.minusDays(1);
		}
		int longest = 0;
		int run = 0;
		LocalDate prev = null;
		for (LocalDate d : days) {
			run = prev != null && prev.plusDays(1).equals(d) ? run + 1 : 1;
			longest = Math.max(longest, run);
			prev = d;
		}
		return new Streak(current, longest, activeToday);
	}

}
