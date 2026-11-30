package org.icpc.tools.resolver.launcher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.icpc.tools.resolver.launcher.Settings.QuotaMode;

/**
 * Builds the awards from a final ranking. Only award-eligible participants who solved at least
 * one problem can win anything.
 */
public class AwardGenerator {
	/** Award ids the resolver recognises: medal tiers keep the medal colours whatever the citation. */
	private static final String[] TIER_IDS = { "gold-medal", "silver-medal", "bronze-medal" };

	/** One row of the final ranking, as far as awards are concerned. */
	public static class Entry {
		public final String teamId;
		public final boolean eligible;
		public final int solved;
		public final long rankPenalty; // exact penalty used for ranking (ties compare this)
		public final Map<String, Long> solveTimes = new LinkedHashMap<>(); // problem -> exact solve time

		public Entry(String teamId, boolean eligible, int solved, long rankPenalty) {
			this.teamId = teamId;
			this.eligible = eligible;
			this.solved = solved;
			this.rankPenalty = rankPenalty;
		}

		boolean tiedWith(Entry o) {
			return solved == o.solved && rankPenalty == o.rankPenalty;
		}
	}

	public static class Award {
		public final String id;
		public final String citation;
		public final List<String> teamIds = new ArrayList<>();

		Award(String id, String citation) {
			this.id = id;
			this.citation = citation;
		}
	}

	/** How many places each tier gets, before ties at a cutoff are added. */
	public static int[] tierSizes(Settings s, int base) {
		int[] n = new int[3];
		for (int i = 0; i < 3; i++) {
			if (s.quotaMode == QuotaMode.COUNT)
				n[i] = (int) Math.max(0, Math.round(s.quotas[i]));
			else
				n[i] = (int) Math.ceil(Math.max(0, s.quotas[i]) * base / 100.0 - 1e-9);
		}
		return n;
	}

	/**
	 * @param ranked the final ranking, best first
	 * @param problems problem ids in order
	 */
	public static List<Award> generate(Settings s, List<Entry> ranked, List<String> problems) {
		List<Entry> candidates = new ArrayList<>();
		for (Entry e : ranked)
			if (e.eligible && e.solved > 0)
				candidates.add(e);

		List<Award> awards = new ArrayList<>();
		int[] sizes = tierSizes(s, candidates.size());
		Award[] tiers = new Award[3];
		for (int i = 0; i < 3; i++)
			tiers[i] = new Award(TIER_IDS[i], s.tierNames[i]);

		// rank among candidates; ties share the better rank, so a tie across a cutoff gets the higher tier
		int rank = 0;
		for (int i = 0; i < candidates.size(); i++) {
			Entry e = candidates.get(i);
			if (i == 0 || !e.tiedWith(candidates.get(i - 1)))
				rank = i + 1;
			int cutoff = 0;
			for (int t = 0; t < 3; t++) {
				cutoff += sizes[t];
				if (rank <= cutoff) {
					tiers[t].teamIds.add(e.teamId);
					break;
				}
			}
		}

		if (s.champion && !candidates.isEmpty()) {
			Award winner = new Award("winner", s.championCitation);
			for (Entry e : candidates)
				if (e.tiedWith(candidates.get(0)))
					winner.teamIds.add(e.teamId);
			awards.add(winner);
		}
		for (Award a : tiers)
			if (!a.teamIds.isEmpty())
				awards.add(a);

		if (s.firstToSolve) {
			for (String p : problems) {
				Entry first = null;
				for (Entry e : candidates) {
					Long t = e.solveTimes.get(p);
					if (t != null && (first == null || t < first.solveTimes.get(p)))
						first = e;
				}
				if (first != null) {
					Award a = new Award("first-to-solve-" + p, p + " 题一血");
					a.teamIds.add(first.teamId);
					awards.add(a);
				}
			}
		}
		return awards;
	}
}
