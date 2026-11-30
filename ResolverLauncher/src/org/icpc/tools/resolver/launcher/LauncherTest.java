package org.icpc.tools.resolver.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.icpc.tools.contest.model.ITeam;
import org.icpc.tools.contest.model.internal.Contest;
import org.icpc.tools.resolver.launcher.AwardGenerator.Award;
import org.icpc.tools.resolver.launcher.Settings.QuotaMode;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/**
 * End-to-end test of the CSV converter with a small made-up contest (no real data).
 *
 * <pre>
 * 星星 (Orz, unranked)  A 1:00, B 3:00                    2 solved,  4 min
 * 乙                    A 10:00, B 20:00                  2 solved, 30 min
 * 甲                    CE 1:00, A 5:30 -> 1530 s exact   1 solved, 26 min
 * 丙                    A 25:30         -> 1530 s exact   1 solved, 26 min (exact tie with 甲)
 * 丁                    WA; A accepted at 1:30:00, after the end (practice) -> still 0 solved
 * </pre>
 *
 * The contest runs 13:00-14:00; nothing in the export says so, it has to be estimated.
 */
@RunWith(JUnit4.class)
public class LauncherTest {
	private static final String STANDINGS = "#,BJTU#,email,name,note,学号,姓名,学校,学院,solved,penalty,A,B\n"
			+ "1,*,s@x,s,Orz,,星星,外校大学,外校学院,2,4,\"\n01:00\",\"\n03:00\"\n"
			+ "2,1,b@x,b,新生赛,1,乙,本校大学,计算机学院,2,30,\"\n10:00\",\"\n20:00\"\n"
			+ "3,2,a@x,a,新生赛,2,甲,本校大学,软件学院,1,26,\"-1\n05:30\",\n"
			+ "4,3,c@x,c,新生赛,3,丙,本校大学,软件学院,1,26,\"\n25:30\",\n"
			+ "5,4,d@x,d,新生赛,4,丁,本校大学,软件学院,0,0,+1,\n";

	private static final String SUBMISSIONS = "﻿#,提交时间,用户名,邮箱,姓名,题目编号,题目名称,语言,判决结果\n"
			+ "1,\"2025-01-01 13:01:00\",a,a@x,甲,A(1),Alpha,C++,Compilation error\n"
			+ "2,\"2025-01-01 13:01:00\",s,s@x,星星,A(1),Alpha,C++,Accepted\n"
			+ "3,\"2025-01-01 13:02:00\",d,d@x,丁,A(1),Alpha,C++,Wrong answer\n"
			+ "4,\"2025-01-01 13:03:00\",s,s@x,星星,B(2),Beta,C++,Accepted\n"
			+ "5,\"2025-01-01 13:05:30\",a,a@x,甲,A(1),Alpha,C++,Accepted\n"
			+ "6,\"2025-01-01 13:10:00\",b,b@x,乙,A(1),Alpha,C++,Accepted\n"
			+ "7,\"2025-01-01 13:20:00\",b,b@x,乙,B(2),Beta,C++,Accepted\n"
			+ "8,\"2025-01-01 13:25:30\",c,c@x,丙,A(1),Alpha,C++,Accepted\n"
			+ "9,\"2025-01-01 14:30:00\",d,d@x,丁,A(1),Alpha,C++,Accepted\n";

	private static OjData load() throws Exception {
		File dir = Files.createTempDirectory("launcher-test").toFile();
		return OjData.load(write(dir, "submissions.csv", SUBMISSIONS), write(dir, "standings.csv", STANDINGS));
	}

	@Test
	public void testEstimateContestTimes() throws Exception {
		ContestTimes t = ContestTimes.estimate(load());
		// the start comes from the official solve times, not from the first submission (13:01)
		assertTrue(t.startFromStandings);
		assertEquals("2025-01-01 13:00:00", t.start.format(OjData.TIME_FORMAT));
		assertEquals(6, t.solves);
		assertEquals(6, t.agreeing);
		// last official solve 25:30 -> rounded up to the half hour; the lone 14:30 submission is ignored
		assertEquals(30, t.durationMin);
	}

	@Test
	public void testEstimatedTimesVerify() throws Exception {
		OjData data = load();
		Settings s = new Settings(); // blank start and length: use the estimate
		File out = Files.createTempDirectory("launcher-test-out").toFile();
		PackageWriter.Result res = PackageWriter.write(data, s, out);
		Verifier.Report rep = Verifier.verify(data, s, out);
		assertTrue(rep.errors.toString(), rep.isOk());
		assertTrue(res.warnings.toString(), res.warnings.toString().contains("1 次提交在比赛结束后"));
	}

	@Test
	public void testWrongStartTimeIsExplained() throws Exception {
		OjData data = load();
		Settings s = new Settings();
		s.startTime = "2025-04-13 13:00:00"; // a different contest's date
		s.durationMin = 300;
		File out = Files.createTempDirectory("launcher-test-out").toFile();
		PackageWriter.write(data, s, out);
		Verifier.Report rep = Verifier.verify(data, s, out);
		assertTrue(!rep.isOk());
		assertEquals(1, rep.hints.size());
		assertTrue(rep.hints.get(0), rep.hints.get(0).contains("开始时间可能不对"));
		assertTrue(rep.hints.get(0), rep.hints.get(0).contains("2025-01-01 13:00:00"));
	}

	@Test
	public void testTooLongDurationIsExplained() throws Exception {
		OjData data = load();
		Settings s = new Settings();
		s.startTime = "2025-01-01 13:00:00";
		s.durationMin = 120; // swallows 丁's practice submission at 14:30
		File out = Files.createTempDirectory("launcher-test-out").toFile();
		PackageWriter.write(data, s, out);
		Verifier.Report rep = Verifier.verify(data, s, out);
		assertTrue(!rep.isOk());
		assertTrue(rep.hints.toString(), rep.hints.toString().contains("时长可能偏长"));
	}

	private static File write(File dir, String name, String text) throws Exception {
		File f = new File(dir, name);
		Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
		return f;
	}

	private static List<String> names(OjData d, Award a) {
		List<String> list = new ArrayList<>();
		for (String id : a.teamIds)
			for (OjData.Participant p : d.participants)
				if (p.id.equals(id))
					list.add(p.name);
		return list;
	}

	@Test
	public void testCsvQuotedLineBreaks() {
		Csv csv = Csv.parse("a,b\n1,\"x\ny\"\n2,\"say \"\"hi\"\"\"\n");
		assertEquals(2, csv.getRows().size());
		assertEquals("x\ny", csv.getRows().get(0).get("b"));
		assertEquals("say \"hi\"", csv.getRows().get(1).get("b"));
	}

	@Test
	public void testConvertVerifyAndAwards() throws Exception {
		File dir = Files.createTempDirectory("launcher-test").toFile();
		OjData data = OjData.load(write(dir, "submissions.csv", SUBMISSIONS), write(dir, "standings.csv", STANDINGS));
		assertEquals("BJTU#", data.homeRankColumn);
		assertEquals(Settings.Handling.STAR, data.defaultHandling.get("Orz"));
		assertEquals(Settings.Handling.AWARD, data.defaultHandling.get("新生赛"));

		Settings s = new Settings();
		s.startTime = "2025-01-01 13:00:00";
		s.durationMin = 60;
		s.freezeMin = 15;
		s.quotaMode = QuotaMode.COUNT;
		s.quotas = new double[] { 1, 1, 1 };
		File out = new File(dir, "out");
		PackageWriter.Result res = PackageWriter.write(data, s, out);

		Verifier.Report rep = Verifier.verify(data, s, out);
		assertTrue(rep.errors.toString(), rep.isOk());
		assertEquals(5, rep.checked);

		// the star is shown first but takes no rank number
		Contest contest = Verifier.load(out);
		ITeam[] ordered = contest.getOrderedTeams();
		assertEquals("t1", ordered[0].getId());
		assertEquals(0, contest.getStanding(ordered[0]).getRank());
		assertEquals(1, contest.getStanding(ordered[1]).getRank());

		// 乙 gold; 甲 and 丙 tie exactly across the silver cutoff, so both get silver and no bronze is left
		Award gold = null, silver = null, bronze = null, winner = null, ftsA = null;
		for (Award a : res.awards) {
			if (a.id.equals("gold-medal"))
				gold = a;
			if (a.id.equals("silver-medal"))
				silver = a;
			if (a.id.equals("bronze-medal"))
				bronze = a;
			if (a.id.equals("winner"))
				winner = a;
			if (a.id.equals("first-to-solve-A"))
				ftsA = a;
		}
		assertEquals(List.of("乙"), names(data, gold));
		assertEquals(List.of("甲", "丙"), names(data, silver));
		assertEquals(null, bronze);
		assertEquals(List.of("乙"), names(data, winner));
		// the star solved A first, but first-to-solve only goes to award-eligible participants
		assertEquals(List.of("甲"), names(data, ftsA));

		// the logo folders exist: emblem for eligible rows, star for the unranked one
		assertTrue(new File(out, "organizations").list().length >= 2);
	}

	@Test
	public void testPercentQuotaRoundsUp() {
		Settings s = new Settings();
		s.quotaMode = QuotaMode.PERCENT;
		s.quotas = new double[] { 10, 20, 30 };
		int[] n = AwardGenerator.tierSizes(s, 190);
		assertEquals(19, n[0]);
		assertEquals(38, n[1]);
		assertEquals(57, n[2]);
		n = AwardGenerator.tierSizes(s, 31);
		assertEquals(4, n[0]); // 3.1 -> 4
		assertEquals(7, n[1]); // 6.2 -> 7
		assertEquals(10, n[2]); // 9.3 -> 10
	}
}
