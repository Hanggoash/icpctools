package org.icpc.tools.resolver.launcher;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Everything the launcher can configure. Saved as a UTF-8 properties file: automatically as the
 * "last used" settings, and on request as a named configuration (e.g. 新生赛 / 校赛).
 */
public class Settings {
	public enum InputMode {
		CSV, FEED
	}

	/** What to do with the participants of one category (the standings "note" column). */
	public enum Handling {
		AWARD("评奖"), STAR("打星"), HIDDEN("不显示");

		public final String label;

		Handling(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	public enum AwardStyle {
		MEDAL("金银铜牌", "金牌", "银牌", "铜牌"), PRIZE("一二三等奖", "一等奖", "二等奖", "三等奖");

		public final String label;
		public final String[] defaultNames;

		AwardStyle(String label, String... names) {
			this.label = label;
			this.defaultNames = names;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	public enum QuotaMode {
		COUNT("按人数"), PERCENT("按比例 (%)");

		public final String label;

		QuotaMode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	// input
	public InputMode inputMode = InputMode.CSV;
	public String submissionsCsv = "";
	public String standingsCsv = "";
	public String feedFile = "";
	public String outputDir = ""; // blank: <csv folder>/resolver-output

	// contest
	public String contestName = "程序设计竞赛";
	public String startTime = ""; // yyyy-MM-dd HH:mm:ss, blank: guess from the data
	public int durationMin = 0; // 0: guess from the data
	public int freezeMin = 60;
	public int penaltyMin = 20;
	public String timeZone = ZoneId.systemDefault().getId();
	/** The CSV pair the start time and length were set for; other data gets a fresh estimate. */
	public String timesForCsv = "";

	// categories (note column value -> handling); unknown categories use the derived default
	public Map<String, Handling> categories = new LinkedHashMap<>();

	// awards
	public AwardStyle awardStyle = AwardStyle.MEDAL;
	public String[] tierNames = AwardStyle.MEDAL.defaultNames.clone();
	public QuotaMode quotaMode = QuotaMode.PERCENT;
	public double[] quotas = new double[] { 10, 20, 30 };
	public boolean firstToSolve = true;
	public boolean champion = true;
	public String championCitation = "冠军";

	// images (blank: built-in BJTU emblem / gold star)
	public String awardLogo = "";
	public String starLogo = "";

	// resolver
	public String resolverDir = "";
	public String font = "Helvetica";
	public int singleStep = 10; // 0: off
	public double speed = 1.0;
	public int advanceLine = 0; // 0: off
	public boolean awardLines = true; // gold/silver/bronze line below each award tier
	public int display = 1;
	public int rowDisplayOffset = 4;
	public String displayName = "{team.name}（{org.name}）";
	public boolean light;
	public boolean test;
	public boolean info;
	public int pause = 0; // 0: from the start

	public static File getDefaultFile() {
		return new File(new File(System.getProperty("user.home"), ".icpc-resolver-launcher"), "last.properties");
	}

	public void save(File file) throws IOException {
		Properties p = new Properties();
		p.setProperty("inputMode", inputMode.name());
		p.setProperty("submissionsCsv", submissionsCsv);
		p.setProperty("standingsCsv", standingsCsv);
		p.setProperty("feedFile", feedFile);
		p.setProperty("outputDir", outputDir);
		p.setProperty("contestName", contestName);
		p.setProperty("startTime", startTime);
		p.setProperty("durationMin", durationMin + "");
		p.setProperty("freezeMin", freezeMin + "");
		p.setProperty("penaltyMin", penaltyMin + "");
		p.setProperty("timeZone", timeZone);
		p.setProperty("timesForCsv", timesForCsv);
		for (Map.Entry<String, Handling> e : categories.entrySet())
			p.setProperty("category." + e.getKey(), e.getValue().name());
		p.setProperty("awardStyle", awardStyle.name());
		for (int i = 0; i < 3; i++) {
			p.setProperty("tierName." + i, tierNames[i]);
			p.setProperty("quota." + i, quotas[i] + "");
		}
		p.setProperty("quotaMode", quotaMode.name());
		p.setProperty("firstToSolve", firstToSolve + "");
		p.setProperty("champion", champion + "");
		p.setProperty("championCitation", championCitation);
		p.setProperty("awardLogo", awardLogo);
		p.setProperty("starLogo", starLogo);
		p.setProperty("resolverDir", resolverDir);
		p.setProperty("font", font);
		p.setProperty("singleStep", singleStep + "");
		p.setProperty("speed", speed + "");
		p.setProperty("advanceLine", advanceLine + "");
		p.setProperty("awardLines", awardLines + "");
		p.setProperty("display", display + "");
		p.setProperty("rowDisplayOffset", rowDisplayOffset + "");
		p.setProperty("displayName", displayName);
		p.setProperty("light", light + "");
		p.setProperty("test", test + "");
		p.setProperty("info", info + "");
		p.setProperty("pause", pause + "");

		File parent = file.getAbsoluteFile().getParentFile();
		if (parent != null)
			parent.mkdirs();
		try (Writer w = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
			p.store(w, "ICPC Resolver Launcher");
		}
	}

	public static Settings load(File file) throws IOException {
		Properties p = new Properties();
		try (Reader r = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
			p.load(r);
		}
		Settings s = new Settings();
		s.inputMode = parseEnum(InputMode.class, p.getProperty("inputMode"), s.inputMode);
		s.submissionsCsv = p.getProperty("submissionsCsv", s.submissionsCsv);
		s.standingsCsv = p.getProperty("standingsCsv", s.standingsCsv);
		s.feedFile = p.getProperty("feedFile", s.feedFile);
		s.outputDir = p.getProperty("outputDir", s.outputDir);
		s.contestName = p.getProperty("contestName", s.contestName);
		s.startTime = p.getProperty("startTime", s.startTime);
		s.durationMin = parseInt(p.getProperty("durationMin"), s.durationMin);
		s.freezeMin = parseInt(p.getProperty("freezeMin"), s.freezeMin);
		s.penaltyMin = parseInt(p.getProperty("penaltyMin"), s.penaltyMin);
		s.timeZone = p.getProperty("timeZone", s.timeZone);
		s.timesForCsv = p.getProperty("timesForCsv", s.timesForCsv);
		for (String key : p.stringPropertyNames()) {
			if (key.startsWith("category."))
				s.categories.put(key.substring("category.".length()),
						parseEnum(Handling.class, p.getProperty(key), Handling.AWARD));
		}
		s.awardStyle = parseEnum(AwardStyle.class, p.getProperty("awardStyle"), s.awardStyle);
		for (int i = 0; i < 3; i++) {
			s.tierNames[i] = p.getProperty("tierName." + i, s.awardStyle.defaultNames[i]);
			s.quotas[i] = parseDouble(p.getProperty("quota." + i), s.quotas[i]);
		}
		s.quotaMode = parseEnum(QuotaMode.class, p.getProperty("quotaMode"), s.quotaMode);
		s.firstToSolve = Boolean.parseBoolean(p.getProperty("firstToSolve", s.firstToSolve + ""));
		s.champion = Boolean.parseBoolean(p.getProperty("champion", s.champion + ""));
		s.championCitation = p.getProperty("championCitation", s.championCitation);
		s.awardLogo = p.getProperty("awardLogo", s.awardLogo);
		s.starLogo = p.getProperty("starLogo", s.starLogo);
		s.resolverDir = p.getProperty("resolverDir", s.resolverDir);
		s.font = p.getProperty("font", s.font);
		s.singleStep = parseInt(p.getProperty("singleStep"), s.singleStep);
		s.speed = parseDouble(p.getProperty("speed"), s.speed);
		s.advanceLine = parseInt(p.getProperty("advanceLine"), s.advanceLine);
		s.awardLines = Boolean.parseBoolean(p.getProperty("awardLines", s.awardLines + ""));
		s.display = parseInt(p.getProperty("display"), s.display);
		s.rowDisplayOffset = parseInt(p.getProperty("rowDisplayOffset"), s.rowDisplayOffset);
		s.displayName = p.getProperty("displayName", s.displayName);
		s.light = Boolean.parseBoolean(p.getProperty("light", s.light + ""));
		s.test = Boolean.parseBoolean(p.getProperty("test", s.test + ""));
		s.info = Boolean.parseBoolean(p.getProperty("info", s.info + ""));
		s.pause = parseInt(p.getProperty("pause"), s.pause);
		return s;
	}

	private static int parseInt(String s, int def) {
		try {
			return Integer.parseInt(s.trim());
		} catch (Exception e) {
			return def;
		}
	}

	private static double parseDouble(String s, double def) {
		try {
			return Double.parseDouble(s.trim());
		} catch (Exception e) {
			return def;
		}
	}

	private static <T extends Enum<T>> T parseEnum(Class<T> c, String s, T def) {
		try {
			return Enum.valueOf(c, s);
		} catch (Exception e) {
			return def;
		}
	}
}
