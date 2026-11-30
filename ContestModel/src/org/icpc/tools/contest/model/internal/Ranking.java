package org.icpc.tools.contest.model.internal;

import java.text.Collator;
import java.text.ParseException;
import java.text.RuleBasedCollator;
import java.util.Locale;

import org.icpc.tools.contest.model.IContest;
import org.icpc.tools.contest.model.IContest.ScoreboardType;
import org.icpc.tools.contest.model.IStanding;
import org.icpc.tools.contest.model.ITeam;

public class Ranking {
	private static Collator collator;

	private Ranking() {
		// do not call
	}

	static {
		// Java ignores spaces by default in collation rules, so we need to add a rule for it
		RuleBasedCollator englishCollator = (RuleBasedCollator) Collator.getInstance(Locale.US);
		String rules = englishCollator.getRules();
		try {
			collator = new RuleBasedCollator(rules.replaceAll("<'_'", "<' '<'_'"));
		} catch (ParseException e) {
			collator = englishCollator;
		}
	}

	protected static void rankIt(IContest contest, ITeam[] teams, IStanding[] standings, int[] order) {
		sort(contest, teams, standings, order);
		rank(contest, standings, teams, order);
	}

	/**
	 * The penalty used for ranking: exact time in second-precision mode, otherwise the normal time.
	 */
	private static long rankTime(IStanding s) {
		if (s instanceof Standing)
			return ((Standing) s).getRankTime();
		return s.getTime();
	}

	/**
	 * Sort the teams based on their current standing.
	 */
	private static void sort(IContest contest, ITeam[] teams, IStanding[] standings, int[] order) {
		int numTeams = order.length;

		boolean passFail = contest.getScoreboardType() == ScoreboardType.PASS_FAIL;
		for (int i = 0; i < numTeams - 1; i++) {
			for (int j = i + 1; j < numTeams; j++) {
				boolean swap = false;
				IStanding si = standings[order[i]];
				IStanding sj = standings[order[j]];
				if (passFail) {
					if (si.getNumSolved() < sj.getNumSolved())
						swap = true;
					else if (si.getNumSolved() == sj.getNumSolved()) {
						if (rankTime(si) > rankTime(sj))
							swap = true;
						else if (rankTime(si) == rankTime(sj)) {
							if (si.getLastSolutionTime() > sj.getLastSolutionTime())
								swap = true;
							else if (si.getLastSolutionTime() == sj.getLastSolutionTime()) {
								String tin = teams[order[i]].getActualDisplayName();
								String tjn = teams[order[j]].getActualDisplayName();
								if (tin != null && tjn != null && collator.compare(tin, tjn) > 0)
									swap = true;
							}
						}
					}
				} else {
					if (si.getScore() < sj.getScore())
						swap = true;
					else if (si.getScore() == sj.getScore()) {
						if ((sj.getLastSolutionTime() >= 0 && si.getLastSolutionTime() < 0)
								|| (sj.getLastSolutionTime() >= 0 && si.getLastSolutionTime() > sj.getLastSolutionTime())) {
							swap = true;
						} else if (si.getLastSolutionTime() == sj.getLastSolutionTime()) {
							String tin = teams[order[i]].getActualDisplayName();
							String tjn = teams[order[j]].getActualDisplayName();
							if (tin != null && tjn != null && collator.compare(tin, tjn) > 0)
								swap = true;
						}
					}
					// Future: some contests also use penalty as a tiebreaker, but there's no way
					// to know this from the Contest API (yet)
				}

				if (swap)
					swapOrder(order, i, j);
			}
		}
	}

	/**
	 * Rank all teams using ICPC rules.
	 */
	private static void rank(IContest contest, IStanding[] standings, ITeam[] teams, int[] order) {
		int numTeams = order.length;
		if (numTeams == 0)
			return;

		boolean score = contest.getScoreboardType() == ScoreboardType.SCORE;

		// Unranked teams keep their place in the order but get rank 0 (shown as "*") and are not
		// counted when numbering the ranked teams. Ties share the rank of the first team in the group.
		int numRanked = 0;
		Standing lastStanding = null;
		for (int i = 0; i < numTeams; i++) {
			Standing standing = (Standing) standings[order[i]];
			if (teams[order[i]].isUnranked()) {
				standing.setRank(0);
				continue;
			}

			boolean tied;
			if (lastStanding == null)
				tied = false;
			else if (score)
				tied = standing.getScore() == lastStanding.getScore()
						&& standing.getLastSolutionTime() == lastStanding.getLastSolutionTime();
			else
				// round last solution time to minutes for ICPC rules?
				tied = standing.getNumSolved() == lastStanding.getNumSolved()
						&& rankTime(standing) == rankTime(lastStanding)
						&& standing.getLastSolutionTime() == lastStanding.getLastSolutionTime();

			if (tied)
				standing.setRank(lastStanding.getRank());
			else {
				standing.setRank(numRanked + 1);
				lastStanding = standing;
			}
			numRanked++;
		}
	}

	/**
	 * Swap two array elements.
	 *
	 * @param ob an int array
	 * @param i an index
	 * @param j an index
	 */
	private static void swapOrder(int[] order, int i, int j) {
		int t = order[i];
		order[i] = order[j];
		order[j] = t;
	}
}
