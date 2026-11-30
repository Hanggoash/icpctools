package org.icpc.tools.resolver.launcher;

import java.io.File;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.icpc.tools.resolver.launcher.Settings.Handling;

/**
 * The school OJ's export: submissions.csv (one row per submission) and standings.csv (the
 * official final standings, one row per participant). Columns are found by header name.
 */
public class OjData {
	public static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	private static final Pattern PROBLEM_COLUMN = Pattern.compile("[A-Z]{1,2}");
	private static final Pattern PROBLEM_CODE = Pattern.compile("\\s*([A-Za-z]{1,2}\\d*)\\s*(\\(.*)?");
	// solve time at the end of a standings cell: minutes:seconds, or hours:minutes:seconds
	private static final Pattern SOLVE_TIME = Pattern.compile("(\\d+):(\\d{2})(?::(\\d{2}))?\\s*$");

	public static class Participant {
		public String key; // join key (email, or user name if there is no email column)
		public String id; // team id in the generated contest
		public String name;
		public String school = "";
		public String college = "";
		public String category = "";
		public int officialIndex; // 0-based row in standings.csv
		public int officialSolved;
		public int officialPenalty;
		public String officialRank = ""; // "#" column
		public String officialHomeRank; // e.g. "BJTU#" column, or null if there is none
		/** Contest-relative solve time per problem as shown in standings.csv (e.g. "+1\n54:08"). */
		public final Map<String, Long> officialSolveMs = new LinkedHashMap<>();
	}

	public static class Submission {
		public String id;
		public String key;
		public String problem; // label, e.g. "A"
		public String verdict;
		public LocalDateTime time;
	}

	public final List<Participant> participants = new ArrayList<>();
	public final List<Submission> submissions = new ArrayList<>();
	public final List<String> problems = new ArrayList<>(); // labels in order
	public final Map<String, String> problemNames = new HashMap<>();
	public final Map<String, Handling> defaultHandling = new LinkedHashMap<>(); // per category
	public final List<String> warnings = new ArrayList<>();
	public String homeSchool = "";
	public String homeRankColumn; // e.g. "BJTU#"

	public List<String> getCategories() {
		return new ArrayList<>(defaultHandling.keySet());
	}

	public Participant getParticipant(String key) {
		for (Participant p : participants)
			if (p.key.equals(key))
				return p;
		return null;
	}

	public static OjData load(File submissionsCsv, File standingsCsv) throws Exception {
		Csv subs = Csv.read(submissionsCsv);
		Csv st = Csv.read(standingsCsv);
		OjData d = new OjData();
		d.readStandings(st);
		d.readSubmissions(subs, st);
		return d;
	}

	private static String require(Csv csv, String file, String... names) throws Exception {
		for (String n : names)
			if (csv.hasColumn(n))
				return n;
		throw new Exception(file + " 缺少必需的列: " + String.join(" 或 ", names) + "（现有列: "
				+ String.join(", ", csv.getHeader()) + "）");
	}

	private static String optional(Csv csv, String... names) {
		for (String n : names)
			if (csv.hasColumn(n))
				return n;
		return null;
	}

	private static String get(Map<String, String> row, String col) {
		if (col == null)
			return "";
		String s = row.get(col);
		return s == null ? "" : s.trim();
	}

	private void readStandings(Csv st) throws Exception {
		String keyCol = require(st, "standings.csv", "email", "name");
		String solvedCol = require(st, "standings.csv", "solved");
		String penaltyCol = require(st, "standings.csv", "penalty");
		String nameCol = optional(st, "姓名", "name");
		String nickCol = optional(st, "name");
		String schoolCol = optional(st, "学校");
		String collegeCol = optional(st, "学院");
		String noteCol = optional(st, "note");
		String rankCol = optional(st, "#");
		for (String h : st.getHeader()) {
			if (h.length() > 1 && h.endsWith("#")) {
				homeRankColumn = h;
				break;
			}
		}
		for (String h : st.getHeader())
			if (PROBLEM_COLUMN.matcher(h).matches())
				problems.add(h);
		if (problems.isEmpty())
			throw new Exception("standings.csv 中没有找到题目列（A、B、C…）");

		Map<String, Integer> schoolCount = new HashMap<>();
		Set<String> keys = new LinkedHashSet<>();
		int i = 0;
		for (Map<String, String> row : st.getRows()) {
			Participant p = new Participant();
			p.key = get(row, keyCol);
			if (p.key.isEmpty())
				continue;
			if (!keys.add(p.key))
				throw new Exception("standings.csv 中有重复的选手: " + p.key);
			p.officialIndex = i;
			p.id = "t" + (i + 1);
			p.name = get(row, nameCol);
			if (p.name.isEmpty())
				p.name = get(row, nickCol);
			if (p.name.isEmpty())
				p.name = p.key;
			p.school = get(row, schoolCol);
			p.college = get(row, collegeCol);
			p.category = get(row, noteCol);
			p.officialRank = get(row, rankCol);
			if (homeRankColumn != null)
				p.officialHomeRank = get(row, homeRankColumn);
			try {
				p.officialSolved = Integer.parseInt(get(row, solvedCol));
				p.officialPenalty = Integer.parseInt(get(row, penaltyCol));
			} catch (NumberFormatException e) {
				throw new Exception("standings.csv 第 " + (i + 2) + " 行的 solved/penalty 不是数字");
			}
			for (String prob : problems) {
				Matcher m = SOLVE_TIME.matcher(get(row, prob));
				if (m.find()) {
					long sec = m.group(3) == null ? Long.parseLong(m.group(1)) * 60 + Long.parseLong(m.group(2))
							: Long.parseLong(m.group(1)) * 3600 + Long.parseLong(m.group(2)) * 60 + Long.parseLong(m.group(3));
					p.officialSolveMs.put(prob, sec * 1000L);
				}
			}
			participants.add(p);
			if (!p.school.isEmpty())
				schoolCount.merge(p.school, 1, Integer::sum);
			i++;
		}

		homeSchool = schoolCount.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey)
				.orElse("");

		// default handling per category: if there is a "XXX#" home-rank column, a category whose
		// members are all ranked "*" there is unofficial (打星); everything else gets awards
		Map<String, Boolean> allStar = new LinkedHashMap<>();
		for (Participant p : participants) {
			boolean star = "*".equals(p.officialHomeRank);
			allStar.merge(p.category, star, (a, b) -> a && b);
		}
		for (Map.Entry<String, Boolean> e : allStar.entrySet())
			defaultHandling.put(e.getKey(), e.getValue() && homeRankColumn != null ? Handling.STAR : Handling.AWARD);
	}

	private void readSubmissions(Csv subs, Csv st) throws Exception {
		String timeCol = require(subs, "submissions.csv", "提交时间");
		String problemCol = require(subs, "submissions.csv", "题目编号");
		String verdictCol = require(subs, "submissions.csv", "判决结果");
		boolean byEmail = subs.hasColumn("邮箱") && st.hasColumn("email");
		String keyCol = byEmail ? "邮箱" : require(subs, "submissions.csv", "用户名");
		String nameCol = optional(subs, "题目名称");
		String idCol = optional(subs, "#");

		Set<String> known = new LinkedHashSet<>();
		for (Participant p : participants)
			known.add(p.key);

		int line = 1;
		Set<String> unknown = new LinkedHashSet<>();
		for (Map<String, String> row : subs.getRows()) {
			line++;
			Submission s = new Submission();
			s.key = get(row, keyCol);
			if (!known.contains(s.key)) {
				unknown.add(s.key);
				continue;
			}
			s.id = idCol != null && !get(row, idCol).isEmpty() ? get(row, idCol) : ("s" + line);
			Matcher m = PROBLEM_CODE.matcher(get(row, problemCol));
			s.problem = m.matches() ? m.group(1).toUpperCase() : get(row, problemCol);
			if (!problems.contains(s.problem)) {
				warnings.add("submissions.csv 第 " + line + " 行的题目 " + s.problem + " 不在 standings.csv 的题目列中，已忽略");
				continue;
			}
			if (nameCol != null && !problemNames.containsKey(s.problem))
				problemNames.put(s.problem, get(row, nameCol));
			s.verdict = get(row, verdictCol);
			try {
				s.time = LocalDateTime.parse(get(row, timeCol), TIME_FORMAT);
			} catch (Exception e) {
				throw new Exception("submissions.csv 第 " + line + " 行的提交时间格式不对: " + get(row, timeCol));
			}
			submissions.add(s);
		}
		if (!unknown.isEmpty())
			warnings.add(unknown.size() + " 个提交者不在 standings.csv 中，其提交已忽略");
		if (submissions.isEmpty())
			throw new Exception("submissions.csv 中没有可用的提交");

		// keep the OJ's order for submissions at the same second (by submission id when numeric)
		submissions.sort((a, b) -> {
			int c = a.time.compareTo(b.time);
			if (c != 0)
				return c;
			try {
				return Long.compare(Long.parseLong(a.id), Long.parseLong(b.id));
			} catch (NumberFormatException e) {
				return a.id.compareTo(b.id);
			}
		});
	}

	/** The label shown in brackets: college for the home school, school for everyone else. */
	public String getOrgLabel(Participant p) {
		if (p.school.isEmpty() || p.school.equals(homeSchool))
			return p.college.isEmpty() ? (p.school.isEmpty() ? "—" : p.school) : p.college;
		return p.school;
	}
}
