package org.icpc.tools.resolver.launcher;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.icpc.tools.resolver.launcher.OjData.Participant;
import org.icpc.tools.resolver.launcher.OjData.Submission;

/**
 * The school OJ's scoring rule: rank by problems solved, then by the exact penalty in seconds
 * (solve time plus a fixed penalty for every rejected attempt before the first accept, compile
 * errors included). The displayed penalty rounds each solve time up to the minute.
 */
public class Scoring {
	/** Judgement type id, name, penalty, solved. Compile errors count as a penalty on this OJ. */
	public static final String[][] JUDGEMENT_TYPES = { { "AC", "Accepted", "false", "true" },
			{ "WA", "Wrong Answer", "true", "false" }, { "TLE", "Time Limit Exceeded", "true", "false" },
			{ "RTE", "Run-Time Error", "true", "false" }, { "MLE", "Memory Limit Exceeded", "true", "false" },
			{ "OLE", "Output Limit Exceeded", "true", "false" }, { "PE", "Presentation Error", "true", "false" },
			{ "CE", "Compile Error", "true", "false" }, { "RJ", "Rejected", "true", "false" } };

	/**
	 * Map an OJ verdict to a judgement type id, or null if the submission is still pending.
	 */
	public static String judgementType(String verdict) {
		String v = verdict.toLowerCase(Locale.ROOT);
		if (v.startsWith("accepted") || v.equals("ac"))
			return "AC";
		if (v.contains("compil"))
			return "CE";
		if (v.contains("wrong"))
			return "WA";
		if (v.contains("time limit"))
			return "TLE";
		if (v.contains("runtime") || v.contains("run-time"))
			return "RTE";
		if (v.contains("memory"))
			return "MLE";
		if (v.contains("output limit"))
			return "OLE";
		if (v.contains("presentation"))
			return "PE";
		if (v.isEmpty() || v.contains("pending") || v.contains("judging") || v.contains("waiting") || v.contains("queue")
				|| v.contains("running"))
			return null;
		return "RJ";
	}

	public static class TeamResult {
		public final Participant participant;
		public int solved;
		public long exactPenaltyMs;
		public long displayPenaltyMin;
		public long lastSolveMs = -1;
		public final Map<String, Long> solveTimeMs = new LinkedHashMap<>(); // problem -> exact time
		public final Map<String, Integer> rejected = new HashMap<>(); // problem -> attempts before AC

		TeamResult(Participant p) {
			participant = p;
		}

		/** Same problems solved and the same exact penalty: a tie under the OJ's rule. */
		public boolean tiedWith(TeamResult o) {
			return solved == o.solved && exactPenaltyMs == o.exactPenaltyMs;
		}
	}

	public static long contestTimeMs(LocalDateTime start, LocalDateTime t) {
		return Duration.between(start, t).toMillis();
	}

	/**
	 * Compute every participant's result. Submissions before the start or after the end are
	 * ignored (a submission at exactly the end still counts, as on the OJ).
	 */
	public static Map<String, TeamResult> compute(OjData data, LocalDateTime start, long durationMs, long penaltyMs) {
		Map<String, TeamResult> results = new LinkedHashMap<>();
		for (Participant p : data.participants)
			results.put(p.key, new TeamResult(p));

		for (Submission s : data.submissions) {
			long t = contestTimeMs(start, s.time);
			if (t < 0 || t > durationMs)
				continue;
			TeamResult r = results.get(s.key);
			if (r == null || r.solveTimeMs.containsKey(s.problem))
				continue;
			String jt = judgementType(s.verdict);
			if (jt == null)
				continue;
			if ("AC".equals(jt))
				r.solveTimeMs.put(s.problem, t);
			else
				r.rejected.merge(s.problem, 1, Integer::sum);
		}

		for (TeamResult r : results.values()) {
			for (Map.Entry<String, Long> e : r.solveTimeMs.entrySet()) {
				long t = e.getValue();
				int rej = r.rejected.getOrDefault(e.getKey(), 0);
				r.solved++;
				r.exactPenaltyMs += t + rej * penaltyMs;
				r.displayPenaltyMin += (t + 59999L) / 60000L + rej * (penaltyMs / 60000L);
				r.lastSolveMs = Math.max(r.lastSolveMs, t);
			}
		}
		return results;
	}

	/** Order results best first (ties broken by last solve time, then name, like the resolver). */
	public static List<TeamResult> rank(Iterable<TeamResult> results) {
		List<TeamResult> list = new ArrayList<>();
		for (TeamResult r : results)
			list.add(r);
		list.sort((a, b) -> {
			if (a.solved != b.solved)
				return Integer.compare(b.solved, a.solved);
			if (a.exactPenaltyMs != b.exactPenaltyMs)
				return Long.compare(a.exactPenaltyMs, b.exactPenaltyMs);
			if (a.lastSolveMs != b.lastSolveMs)
				return Long.compare(a.lastSolveMs, b.lastSolveMs);
			return a.participant.name.compareTo(b.participant.name);
		});
		return list;
	}
}
