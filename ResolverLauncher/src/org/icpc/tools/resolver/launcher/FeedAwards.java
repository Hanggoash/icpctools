package org.icpc.tools.resolver.launcher;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.icpc.tools.contest.model.IProblem;
import org.icpc.tools.contest.model.IResult;
import org.icpc.tools.contest.model.IStanding;
import org.icpc.tools.contest.model.ITeam;
import org.icpc.tools.contest.model.Status;
import org.icpc.tools.contest.model.feed.NDJSONFeedParser;
import org.icpc.tools.contest.model.internal.Contest;
import org.icpc.tools.contest.model.internal.Standing;
import org.icpc.tools.resolver.launcher.AwardGenerator.Award;

/**
 * For an existing event feed: replace its awards with the ones configured in the launcher. The
 * ranking comes from the contest model itself; every visible, ranked team can receive awards.
 */
public class FeedAwards {
	private static final Pattern AWARD_LINE = Pattern.compile("\"type\"\\s*:\\s*\"awards?\"");

	public static class Output {
		public Contest contest;
		public List<Award> awards;
		public File dir;
	}

	public static Output write(File feedFile, Settings s, File outDir) throws Exception {
		byte[] bytes = Files.readAllBytes(feedFile.toPath());
		Contest contest = new Contest();
		new NDJSONFeedParser().parse(contest, new ByteArrayInputStream(bytes));

		IProblem[] problems = contest.getProblems();
		List<String> problemIds = new ArrayList<>();
		for (IProblem p : problems)
			problemIds.add(p.getId());

		List<AwardGenerator.Entry> entries = new ArrayList<>();
		for (ITeam t : contest.getOrderedTeams()) {
			IStanding st = contest.getStanding(t);
			long rankPenalty = st instanceof Standing ? ((Standing) st).getRankTime() : st.getTime();
			AwardGenerator.Entry e = new AwardGenerator.Entry(t.getId(), !t.isUnranked(), st.getNumSolved(), rankPenalty);
			for (int i = 0; i < problems.length; i++) {
				IResult r = contest.getResult(t, i);
				if (r != null && r.getStatus() == Status.SOLVED) {
					long time = r instanceof org.icpc.tools.contest.model.internal.Result
							? ((org.icpc.tools.contest.model.internal.Result) r).getExactContestTime()
							: r.getContestTime();
					e.solveTimes.put(problems[i].getId(), time);
				}
			}
			entries.add(e);
		}

		Output res = new Output();
		res.contest = contest;
		res.awards = AwardGenerator.generate(s, entries, problemIds);
		res.dir = outDir;

		// copy the feed without its old awards, then add ours
		outDir.mkdirs();
		String text = new String(bytes, StandardCharsets.UTF_8);
		try (Writer w = Files.newBufferedWriter(new File(outDir, "event-feed.ndjson").toPath(), StandardCharsets.UTF_8)) {
			int n = 0;
			for (String line : text.split("\r?\n")) {
				if (line.isBlank() || AWARD_LINE.matcher(line).find())
					continue;
				w.write(line);
				w.write("\n");
				n++;
			}
			for (Award a : res.awards) {
				StringBuilder ids = new StringBuilder();
				for (String id : a.teamIds)
					ids.append(ids.length() == 0 ? "" : ",").append(PackageWriter.quote(id));
				w.write("{\"type\":\"awards\",\"id\":" + PackageWriter.quote(a.id) + ",\"op\":\"create\",\"data\":{\"id\":"
						+ PackageWriter.quote(a.id) + ",\"citation\":" + PackageWriter.quote(a.citation) + ",\"team_ids\":[" + ids
						+ "]},\"token\":\"launcher" + (++n) + "\"}\n");
			}
		}
		return res;
	}
}
