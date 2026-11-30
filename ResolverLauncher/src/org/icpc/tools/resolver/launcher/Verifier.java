package org.icpc.tools.resolver.launcher;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.icpc.tools.contest.model.IStanding;
import org.icpc.tools.contest.model.ITeam;
import org.icpc.tools.contest.model.feed.NDJSONFeedParser;
import org.icpc.tools.contest.model.internal.Contest;
import org.icpc.tools.contest.model.internal.Standing;
import org.icpc.tools.resolver.launcher.OjData.Participant;
import org.icpc.tools.resolver.launcher.Settings.Handling;

/**
 * Loads the generated package with the same contest model the resolver uses and checks that its
 * final scoreboard matches the OJ's official standings.csv exactly.
 */
public class Verifier {
	public static class Report {
		/** Likely causes (wrong start time or length), shown before the per-person differences. */
		public final List<String> hints = new ArrayList<>();
		public final List<String> errors = new ArrayList<>();
		public final List<String> notes = new ArrayList<>();
		public int checked;

		public boolean isOk() {
			return errors.isEmpty();
		}
	}

	private static final int MAX_ERRORS = 30;

	public static Contest load(File packageDir) throws Exception {
		Contest contest = new Contest();
		try (InputStream in = new FileInputStream(new File(packageDir, "event-feed.ndjson"))) {
			new NDJSONFeedParser().parse(contest, in);
		}
		return contest;
	}

	public static Report verify(OjData data, Settings s, File packageDir) throws Exception {
		Report rep = new Report();
		Contest contest = load(packageDir);

		Map<String, Participant> byId = new HashMap<>();
		List<Participant> official = new ArrayList<>();
		for (Participant p : data.participants) {
			byId.put(p.id, p);
			if (PackageWriter.handlingOf(s, data, p) != Handling.HIDDEN)
				official.add(p);
		}

		ITeam[] ordered = contest.getOrderedTeams();
		if (ordered.length != official.size())
			error(rep, "滚榜显示 " + ordered.length + " 人，官方榜（去掉“不显示”的类别后）是 " + official.size() + " 人");

		// per participant: same problems solved and the same displayed penalty
		for (ITeam t : ordered) {
			Participant p = byId.get(t.getId());
			IStanding st = contest.getStanding(t);
			long pen = st.getTime() / 60000L;
			if (p == null)
				error(rep, "滚榜中出现了官方榜没有的选手 " + t.getId());
			else if (st.getNumSolved() != p.officialSolved || pen != p.officialPenalty)
				error(rep, p.name + "：滚榜 " + st.getNumSolved() + " 题 / 罚时 " + pen + "，官方 " + p.officialSolved
						+ " 题 / 罚时 " + p.officialPenalty);
		}

		// order: position by position, either the same person or an exact tie
		Map<String, ITeam> teamsById = new HashMap<>();
		for (ITeam t : ordered)
			teamsById.put(t.getId(), t);
		int n = Math.min(ordered.length, official.size());
		for (int i = 0; i < n; i++) {
			ITeam mine = ordered[i];
			ITeam theirs = teamsById.get(official.get(i).id);
			if (theirs == null || mine.getId().equals(theirs.getId()))
				continue;
			if (!exactTie(contest.getStanding(mine), contest.getStanding(theirs))) {
				Participant pm = byId.get(mine.getId());
				error(rep, "第 " + (i + 1) + " 位：滚榜是 " + (pm == null ? mine.getId() : pm.name) + "，官方是 "
						+ official.get(i).name);
			}
		}

		// rank numbers: compare with the OJ's home-school rank column (e.g. BJTU#) when the
		// unranked participants are exactly the ones it marks with "*"
		if (data.homeRankColumn != null) {
			boolean sameStars = true;
			for (Participant p : official) {
				boolean star = PackageWriter.handlingOf(s, data, p) == Handling.STAR;
				if (star != "*".equals(p.officialHomeRank))
					sameStars = false;
			}
			if (sameStars) {
				for (ITeam t : ordered) {
					Participant p = byId.get(t.getId());
					if (p == null || "*".equals(p.officialHomeRank))
						continue;
					String rank = contest.getStanding(t).getRank() + "";
					if (!rank.equals(p.officialHomeRank))
						error(rep, p.name + "：滚榜名次 " + rank + "，官方 " + data.homeRankColumn + " 是 " + p.officialHomeRank);
				}
				rep.notes.add("名次号已与官方 " + data.homeRankColumn + " 列对比");
			} else
				rep.notes.add("打星设置与官方 " + data.homeRankColumn + " 列的 * 不一致，名次号未与该列核对");
		}

		rep.checked = ordered.length;
		if (!rep.isOk())
			rep.hints.addAll(timeHints(data, s));
		return rep;
	}

	/**
	 * Compare the configured contest times with the estimate from the data and explain likely
	 * mistakes.
	 */
	public static List<String> timeHints(OjData data, Settings s) {
		List<String> hints = new ArrayList<>();
		ContestTimes est = ContestTimes.estimate(data);
		LocalDateTime start = s.startTime.isBlank() ? est.start : LocalDateTime.parse(s.startTime.trim(), OjData.TIME_FORMAT);
		int duration = s.durationMin > 0 ? s.durationMin : est.durationMin;

		if (est.startFromStandings && !start.equals(est.start))
			hints.add("开始时间可能不对：根据官方榜的通过时间推算，比赛开始于 " + est.start.format(OjData.TIME_FORMAT) + "（"
					+ est.agreeing + "/" + est.solves + " 条通过记录一致），当前设为 " + start.format(OjData.TIME_FORMAT));
		else {
			long lastMin = (est.lastOfficialSolveMs + 59999L) / 60000L;
			if (est.lastOfficialSolveMs > duration * 60000L)
				hints.add("时长可能偏短：官方榜最后一次通过在第 " + lastMin + " 分钟，当前时长只有 " + duration + " 分钟");
			else if (duration > est.durationMin) {
				int[] out = ContestTimes.outside(data, start, est.durationMin * 60000L);
				int[] outNow = ContestTimes.outside(data, start, duration * 60000L);
				int counted = out[1] - outNow[1];
				if (counted > 0)
					hints.add("时长可能偏长：建议 " + est.durationMin + " 分钟；当前的 " + duration + " 分钟会把之后的 " + counted
							+ " 次提交（可能是赛后补题）算进比赛");
			}
		}
		return hints;
	}

	private static boolean exactTie(IStanding a, IStanding b) {
		long ra = a instanceof Standing ? ((Standing) a).getRankTime() : a.getTime();
		long rb = b instanceof Standing ? ((Standing) b).getRankTime() : b.getTime();
		return a.getNumSolved() == b.getNumSolved() && ra == rb;
	}

	private static void error(Report rep, String msg) {
		if (rep.errors.size() < MAX_ERRORS)
			rep.errors.add(msg);
		else if (rep.errors.size() == MAX_ERRORS)
			rep.errors.add("……（更多差异已省略）");
	}
}
