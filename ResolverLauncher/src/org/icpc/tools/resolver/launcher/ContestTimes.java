package org.icpc.tools.resolver.launcher;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.icpc.tools.resolver.launcher.OjData.Participant;
import org.icpc.tools.resolver.launcher.OjData.Submission;

/**
 * Estimates the contest start and length from the OJ export. The export has no contest times,
 * and the first/last submission are not reliable: some users may keep submitting after the end.
 *
 * <ul>
 * <li>Start: standings.csv shows each solve as a contest-relative time; the matching first accepted
 * submission in submissions.csv has the wall-clock time. Their difference is the start time (the
 * most common value wins).</li>
 * <li>End: the last solve in the official standings, rounded up to a half hour, extended half an hour
 * at a time while submissions are still busy (a few late submissions do not count).</li>
 * </ul>
 */
public class ContestTimes {
	private static final long HALF_HOUR_MS = 30 * 60000L;

	public LocalDateTime start;
	public int durationMin;
	/** True if the start was derived from the official solve times (otherwise: hour of the first submission). */
	public boolean startFromStandings;
	public int agreeing; // solves that agree with the start
	public int solves; // solves that could be matched
	public long lastOfficialSolveMs = -1;

	public static ContestTimes estimate(OjData data) {
		ContestTimes ct = new ContestTimes();
		ct.start = deriveStart(data, ct);
		if (ct.start == null)
			ct.start = data.submissions.get(0).time.withMinute(0).withSecond(0).withNano(0);
		ct.durationMin = estimateDurationMin(data, ct.start, ct.lastOfficialSolveMs);
		return ct;
	}

	/** The start time implied by the official solve times, or null if there are none. */
	private static LocalDateTime deriveStart(OjData data, ContestTimes ct) {
		Map<String, LocalDateTime> firstAc = new HashMap<>();
		for (Submission s : data.submissions) // sorted by time
			if ("AC".equals(Scoring.judgementType(s.verdict)))
				firstAc.putIfAbsent(s.key + "\u0000" + s.problem, s.time);

		Map<LocalDateTime, Integer> votes = new HashMap<>();
		for (Participant p : data.participants) {
			for (Map.Entry<String, Long> e : p.officialSolveMs.entrySet()) {
				ct.lastOfficialSolveMs = Math.max(ct.lastOfficialSolveMs, e.getValue());
				LocalDateTime t = firstAc.get(p.key + "\u0000" + e.getKey());
				if (t != null) {
					votes.merge(t.minusNanos(e.getValue() * 1_000_000L), 1, Integer::sum);
					ct.solves++;
				}
			}
		}
		LocalDateTime best = null;
		for (Map.Entry<LocalDateTime, Integer> e : votes.entrySet())
			if (best == null || e.getValue() > votes.get(best))
				best = e.getKey();
		if (best != null) {
			ct.startFromStandings = true;
			ct.agreeing = votes.get(best);
		}
		return best;
	}

	private static int estimateDurationMin(OjData data, LocalDateTime start, long lastOfficialSolveMs) {
		long end;
		if (lastOfficialSolveMs >= 0)
			end = Math.max(HALF_HOUR_MS, (lastOfficialSolveMs + HALF_HOUR_MS - 1) / HALF_HOUR_MS * HALF_HOUR_MS);
		else {
			// no solve times in the standings: fall back to the last submission
			long last = Scoring.contestTimeMs(start, data.submissions.get(data.submissions.size() - 1).time);
			end = Math.max(HALF_HOUR_MS, (last + HALF_HOUR_MS - 1) / HALF_HOUR_MS * HALF_HOUR_MS);
			return (int) (end / 60000L);
		}

		// keep going while the next half hour is still at least 20% as busy as the one before it
		while (end < 24 * 60 * 60000L) {
			int before = count(data, start, end - HALF_HOUR_MS, end);
			int after = count(data, start, end, end + HALF_HOUR_MS);
			if (after == 0 || after < before * 0.2)
				break;
			end += HALF_HOUR_MS;
		}
		return (int) (end / 60000L);
	}

	/** Submissions with from &lt; contest time &lt;= to. */
	private static int count(OjData data, LocalDateTime start, long from, long to) {
		int n = 0;
		for (Submission s : data.submissions) {
			long t = Scoring.contestTimeMs(start, s.time);
			if (t > from && t <= to)
				n++;
		}
		return n;
	}

	/** Submissions before the start and after the end of the given contest window. */
	public static int[] outside(OjData data, LocalDateTime start, long durationMs) {
		int before = 0, after = 0;
		for (Submission s : data.submissions) {
			long t = Scoring.contestTimeMs(start, s.time);
			if (t < 0)
				before++;
			else if (t > durationMs)
				after++;
		}
		return new int[] { before, after };
	}
}
