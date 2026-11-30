package org.icpc.tools.contest.model.internal;

import static org.junit.Assert.assertEquals;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.icpc.tools.contest.model.ContestUtil;
import org.icpc.tools.contest.model.IStanding;
import org.icpc.tools.contest.model.ITeam;
import org.icpc.tools.contest.model.feed.NDJSONFeedParser;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/**
 * Tests for the two scoreboard extensions: "x_penalty_precision": "second" on the contest and
 * "x_unranked": true on teams.
 */
@RunWith(JUnit4.class)
public class RankingExtensionsTest {
	private static String line(String type, String id, String data) {
		return "{\"type\":\"" + type + "\",\"id\":\"" + id + "\",\"op\":\"create\",\"data\":" + data + "}\n";
	}

	private static String team(String id, String name, boolean unranked) {
		return line("teams", id, "{\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"group_ids\":[]"
				+ (unranked ? ",\"x_unranked\":true" : "") + "}");
	}

	private static String solve(String id, String teamId, String contestTime, String verdict) {
		return line("submissions", id, "{\"id\":\"" + id + "\",\"team_id\":\"" + teamId
				+ "\",\"problem_id\":\"A\",\"language_id\":\"cpp\",\"time\":\"2025-12-14T13:00:00.000+08:00\","
				+ "\"contest_time\":\"" + contestTime + "\"}")
				+ line("judgements", id, "{\"id\":\"" + id + "\",\"submission_id\":\"" + id
						+ "\",\"judgement_type_id\":\"" + verdict + "\",\"start_contest_time\":\"" + contestTime + "\"}");
	}

	/**
	 * t1 solves at 10:50 and t2 at 10:10, so both show 11 minutes when rounded up but t2 is faster.
	 * Optionally t3 (solving first, at 5:00) is unranked, and t1 has a compile error before solving.
	 */
	private static Contest load(boolean seconds, boolean withUnranked, boolean cePenalty) throws Exception {
		StringBuilder sb = new StringBuilder();
		sb.append(line("contests", "c", "{\"id\":\"c\",\"name\":\"test\",\"start_time\":\"2025-12-14T13:00:00.000+08:00\","
				+ "\"duration\":\"4:00:00.000\",\"penalty_time\":20,\"scoreboard_type\":\"pass-fail\""
				+ (seconds ? ",\"x_penalty_precision\":\"second\"" : "") + "}"));
		sb.append(line("judgement-types", "AC", "{\"id\":\"AC\",\"name\":\"Accepted\",\"penalty\":false,\"solved\":true}"));
		sb.append(line("judgement-types", "CE",
				"{\"id\":\"CE\",\"name\":\"Compile Error\",\"penalty\":" + cePenalty + ",\"solved\":false}"));
		sb.append(line("languages", "cpp", "{\"id\":\"cpp\",\"name\":\"C++\"}"));
		sb.append(line("problems", "A", "{\"id\":\"A\",\"label\":\"A\",\"name\":\"A\",\"ordinal\":0}"));
		sb.append(team("t1", "Alice", false));
		sb.append(team("t2", "Bob", false));
		if (withUnranked) {
			sb.append(team("t3", "Star", true));
			sb.append(solve("3", "t3", "0:05:00.000", "AC"));
		}
		if (cePenalty)
			sb.append(solve("0", "t1", "0:01:00.000", "CE"));
		sb.append(solve("2", "t2", "0:10:10.000", "AC"));
		sb.append(solve("1", "t1", "0:10:50.000", "AC"));

		Contest contest = new Contest();
		new NDJSONFeedParser().parse(contest, new ByteArrayInputStream(sb.toString().getBytes(StandardCharsets.UTF_8)));
		return contest;
	}

	private static IStanding standing(Contest c, String teamId) {
		return c.getStanding(c.getTeamById(teamId));
	}

	private static long minutes(IStanding s) {
		return s.getTime() / 60000L;
	}

	@Test
	public void testDefaultModeUnchanged() throws Exception {
		Contest c = load(false, false, false);
		// stock ICPC rules: both rounded down to 10 minutes and tied (same minute, same last solve)
		assertEquals(10, minutes(standing(c, "t1")));
		assertEquals(10, minutes(standing(c, "t2")));
		assertEquals(1, standing(c, "t1").getRank());
		assertEquals(1, standing(c, "t2").getRank());
	}

	@Test
	public void testSecondPrecision() throws Exception {
		Contest c = load(true, false, false);
		// shown rounded up to 11 minutes each, but ranked by the exact time
		assertEquals(11, minutes(standing(c, "t1")));
		assertEquals(11, minutes(standing(c, "t2")));
		assertEquals(1, standing(c, "t2").getRank());
		assertEquals(2, standing(c, "t1").getRank());
		ITeam[] ordered = c.getOrderedTeams();
		assertEquals("t2", ordered[0].getId());
		assertEquals("t1", ordered[1].getId());
	}

	@Test
	public void testCompileErrorPenaltyFollowsJudgementType() throws Exception {
		Contest c = load(true, false, true);
		// t1: 11 minutes (rounded up) + 20 for the compile error
		assertEquals(31, minutes(standing(c, "t1")));
		assertEquals(1, standing(c, "t2").getRank());
	}

	@Test
	public void testUnrankedTeam() throws Exception {
		Contest c = load(true, true, false);
		ITeam[] ordered = c.getOrderedTeams();
		// the unranked team keeps its place in the order but takes no rank number
		assertEquals("t3", ordered[0].getId());
		assertEquals(0, standing(c, "t3").getRank());
		assertEquals("*", ContestUtil.formatRank(standing(c, "t3")));
		assertEquals(1, standing(c, "t2").getRank());
		assertEquals(2, standing(c, "t1").getRank());
		assertEquals("2", ContestUtil.formatRank(standing(c, "t1")));
	}
}
