package org.icpc.tools.resolver.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.icpc.tools.resolver.launcher.Scoring.TeamResult;
import org.icpc.tools.resolver.launcher.Settings.QuotaMode;

/**
 * Builds the awards from the OJ-rule results. Only award-eligible participants who solved at
 * least one problem can win anything.
 */
public class AwardGenerator {
	/** Award ids the resolver recognises: medal tiers keep the medal colours whatever the citation. */
	private static final String[] TIER_IDS = { "gold-medal", "silver-medal", "bronze-medal" };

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
	 * @param ranked all visible results, best first
	 * @param eligible keys of participants that can receive awards
	 * @param problems problem labels in order
	 */
	public static List<Award> generate(Settings s, List<TeamResult> ranked, Set<String> eligible, List<String> problems,
			Map<String, String> teamIds) {
		List<TeamResult> candidates = new ArrayList<>();
		for (TeamResult r : ranked)
			if (eligible.contains(r.participant.key) && r.solved > 0)
				candidates.add(r);

		List<Award> awards = new ArrayList<>();
		int[] sizes = tierSizes(s, candidates.size());
		Award[] tiers = new Award[3];
		for (int i = 0; i < 3; i++)
			tiers[i] = new Award(TIER_IDS[i], s.tierNames[i]);

		// rank among candidates; ties share the better rank, so a tie across a cutoff gets the higher tier
		int rank = 0;
		for (int i = 0; i < candidates.size(); i++) {
			TeamResult r = candidates.get(i);
			if (i == 0 || !r.tiedWith(candidates.get(i - 1)))
				rank = i + 1;
			int cutoff = 0;
			for (int t = 0; t < 3; t++) {
				cutoff += sizes[t];
				if (rank <= cutoff) {
					tiers[t].teamIds.add(teamIds.get(r.participant.key));
					break;
				}
			}
		}

		if (s.champion && !candidates.isEmpty()) {
			Award winner = new Award("winner", s.championCitation);
			for (TeamResult r : candidates)
				if (r.tiedWith(candidates.get(0)))
					winner.teamIds.add(teamIds.get(r.participant.key));
			awards.add(winner);
		}
		for (Award a : tiers)
			if (!a.teamIds.isEmpty())
				awards.add(a);

		if (s.firstToSolve) {
			for (String p : problems) {
				TeamResult first = null;
				for (TeamResult r : candidates) {
					Long t = r.solveTimeMs.get(p);
					if (t != null && (first == null || t < first.solveTimeMs.get(p)))
						first = r;
				}
				if (first != null) {
					Award a = new Award("first-to-solve-" + p, p + " 题一血");
					a.teamIds.add(teamIds.get(first.participant.key));
					awards.add(a);
				}
			}
		}
		return awards;
	}
}
