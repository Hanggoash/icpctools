package org.icpc.tools.resolver.launcher;

import java.io.File;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.icpc.tools.resolver.launcher.AwardGenerator.Award;
import org.icpc.tools.resolver.launcher.OjData.Participant;

/**
 * Entry point. Without arguments it opens the launcher window; "convert" turns an OJ export into a
 * resolver contest package from the command line (useful for checking data before the ceremony).
 */
public class Main {
	public static void main(String[] args) throws Exception {
		if (args.length > 0 && "convert".equals(args[0])) {
			System.exit(convert(args));
			return;
		}
		if (args.length > 0) {
			usage();
			System.exit(1);
			return;
		}
		org.icpc.tools.resolver.launcher.ui.LauncherFrame.open();
	}

	private static void usage() {
		System.out.println("用法:");
		System.out.println("  （无参数）                 打开图形界面");
		System.out.println("  convert --submissions <submissions.csv> --standings <standings.csv>");
		System.out.println("          [--out <输出文件夹>] [--config <配置文件>]");
		System.out.println("          [--start \"yyyy-MM-dd HH:mm:ss\"] [--duration <分钟>] [--freeze <分钟>]");
	}

	private static int convert(String[] args) throws Exception {
		PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
		Settings s = new Settings();
		File outDir = null;
		for (int i = 1; i < args.length; i++) {
			String a = args[i];
			String v = i + 1 < args.length ? args[i + 1] : null;
			switch (a) {
				case "--config":
					s = Settings.load(new File(v));
					i++;
					break;
				case "--submissions":
					s.submissionsCsv = v;
					i++;
					break;
				case "--standings":
					s.standingsCsv = v;
					i++;
					break;
				case "--out":
					outDir = new File(v);
					i++;
					break;
				case "--start":
					s.startTime = v;
					i++;
					break;
				case "--duration":
					s.durationMin = Integer.parseInt(v);
					i++;
					break;
				case "--freeze":
					s.freezeMin = Integer.parseInt(v);
					i++;
					break;
				default:
					usage();
					return 1;
			}
		}
		if (s.submissionsCsv.isBlank() || s.standingsCsv.isBlank()) {
			usage();
			return 1;
		}

		OjData data = OjData.load(new File(s.submissionsCsv), new File(s.standingsCsv));
		if (outDir == null)
			outDir = Launcher.defaultOutputDir(s);
		PackageWriter.Result res = PackageWriter.write(data, s, outDir);
		Verifier.Report rep = Verifier.verify(data, s, outDir);

		out.println("比赛开始 " + res.start.format(OjData.TIME_FORMAT) + "，时长 " + res.durationMs / 60000 + " 分钟，"
				+ data.participants.size() + " 人，" + data.submissions.size() + " 次提交，题目 " + data.problems);
		ContestTimes est = ContestTimes.estimate(data);
		out.println("  根据数据估计: 开始 " + est.start.format(OjData.TIME_FORMAT)
				+ (est.startFromStandings ? "（" + est.agreeing + "/" + est.solves + " 条通过记录一致）" : "（按第一次提交估计）")
				+ "，时长 " + est.durationMin + " 分钟");
		for (Map.Entry<String, Settings.Handling> e : data.defaultHandling.entrySet())
			out.println("  类别 " + (e.getKey().isEmpty() ? "（空）" : e.getKey()) + " → "
					+ (s.categories.containsKey(e.getKey()) ? s.categories.get(e.getKey()) : e.getValue()));
		Map<String, Participant> byId = new java.util.HashMap<>();
		for (Participant p : data.participants)
			byId.put(p.id, p);
		for (Award a : res.awards) {
			StringBuilder names = new StringBuilder();
			for (String id : a.teamIds)
				names.append(names.length() == 0 ? "" : "、").append(byId.get(id).name);
			out.println("  " + a.citation + "（" + a.teamIds.size() + " 人）: " + names);
		}
		for (String w : res.warnings)
			out.println("注意: " + w);
		for (String note : rep.notes)
			out.println("说明: " + note);
		out.println("已生成: " + outDir.getAbsolutePath());
		if (rep.isOk()) {
			out.println("核对通过: 滚榜最终结果与 standings.csv 完全一致（" + rep.checked + " 人）");
			return 0;
		}
		out.println("核对失败，与 standings.csv 不一致:");
		for (String h : rep.hints)
			out.println("  可能的原因: " + h);
		List<String> errs = rep.errors;
		for (String e : errs)
			out.println("  " + e);
		return 2;
	}
}
