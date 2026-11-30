package org.icpc.tools.resolver.launcher;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.icpc.tools.resolver.launcher.AwardGenerator.Award;
import org.icpc.tools.resolver.launcher.OjData.Participant;
import org.icpc.tools.resolver.launcher.OjData.Submission;
import org.icpc.tools.resolver.launcher.Scoring.TeamResult;
import org.icpc.tools.resolver.launcher.Settings.Handling;

/**
 * Converts the OJ export into a contest package folder the resolver can open: event-feed.ndjson
 * plus organizations/&lt;id&gt;/logo.* (BJTU emblem for award-eligible rows, a star for 打星).
 */
public class PackageWriter {
	private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX");
	private static final String[] COLORS = { "#e53935", "#fb8c00", "#fdd835", "#43a047", "#00acc1", "#1e88e5",
			"#3949ab", "#8e24aa", "#d81b60", "#6d4c41", "#546e7a", "#7cb342", "#f4511e", "#5e35b1", "#00897b",
			"#c0ca33" };

	public static class Result {
		public File dir;
		public LocalDateTime start;
		public long durationMs;
		public List<TeamResult> ranked; // visible participants, best first
		public Set<String> eligible; // participant keys that can receive awards
		public Map<String, String> teamIds; // participant key -> team id
		public List<Award> awards;
		public final List<String> warnings = new ArrayList<>();
	}

	private final StringBuilder feed = new StringBuilder();
	private int token;

	public static Handling handlingOf(Settings s, OjData data, Participant p) {
		Handling h = s.categories.get(p.category);
		if (h == null)
			h = data.defaultHandling.getOrDefault(p.category, Handling.AWARD);
		return h;
	}

	/** Contest start: the configured time, or the hour of the first submission. */
	public static LocalDateTime guessStart(OjData data) {
		return data.submissions.get(0).time.withMinute(0).withSecond(0).withNano(0);
	}

	/** Contest length: the configured length, or up to the hour after the last submission. */
	public static int guessDurationMin(OjData data, LocalDateTime start) {
		LocalDateTime last = data.submissions.get(data.submissions.size() - 1).time;
		long min = (Scoring.contestTimeMs(start, last) + 59999L) / 60000L;
		return (int) Math.max(60, (min + 59) / 60 * 60);
	}

	public static Result write(OjData data, Settings s, File dir) throws Exception {
		return new PackageWriter().writeImpl(data, s, dir);
	}

	private Result writeImpl(OjData data, Settings s, File dir) throws Exception {
		Result res = new Result();
		res.dir = dir;
		res.warnings.addAll(data.warnings);
		res.start = s.startTime.isBlank() ? guessStart(data)
				: LocalDateTime.parse(s.startTime.trim(), OjData.TIME_FORMAT);
		int durationMin = s.durationMin > 0 ? s.durationMin : guessDurationMin(data, res.start);
		res.durationMs = durationMin * 60000L;
		long freezeMs = Math.max(0, Math.min(s.freezeMin, durationMin)) * 60000L;
		long penaltyMs = s.penaltyMin * 60000L;
		ZoneId zone = ZoneId.of(s.timeZone);

		// participants, results and awards
		Map<String, TeamResult> all = Scoring.compute(data, res.start, res.durationMs, penaltyMs);
		List<TeamResult> visible = new ArrayList<>();
		res.eligible = new HashSet<>();
		res.teamIds = new LinkedHashMap<>();
		for (Participant p : data.participants) {
			res.teamIds.put(p.key, p.id);
			Handling h = handlingOf(s, data, p);
			if (h != Handling.HIDDEN)
				visible.add(all.get(p.key));
			if (h == Handling.AWARD)
				res.eligible.add(p.key);
		}
		res.ranked = Scoring.rank(visible);
		List<AwardGenerator.Entry> entries = new ArrayList<>();
		for (TeamResult r : res.ranked) {
			AwardGenerator.Entry e = new AwardGenerator.Entry(res.teamIds.get(r.participant.key),
					res.eligible.contains(r.participant.key), r.solved, r.exactPenaltyMs);
			e.solveTimes.putAll(r.solveTimeMs);
			entries.add(e);
		}
		res.awards = AwardGenerator.generate(s, entries, data.problems);

		// contest objects
		obj("contests", "contest", "{" + str("id", "contest") + "," + str("name", s.contestName) + ","
				+ str("formal_name", s.contestName) + "," + str("start_time", iso(res.start, zone)) + ","
				+ str("duration", rel(res.durationMs)) + "," + str("scoreboard_freeze_duration", rel(freezeMs))
				+ ",\"penalty_time\":" + s.penaltyMin + "," + str("scoreboard_type", "pass-fail") + ","
				+ str("x_penalty_precision", "second") + "}");
		for (String[] jt : Scoring.JUDGEMENT_TYPES)
			obj("judgement-types", jt[0], "{" + str("id", jt[0]) + "," + str("name", jt[1]) + ",\"penalty\":" + jt[2]
					+ ",\"solved\":" + jt[3] + "}");
		obj("languages", "code", "{" + str("id", "code") + "," + str("name", "Code") + "}");
		for (int i = 0; i < data.problems.size(); i++) {
			String p = data.problems.get(i);
			String name = data.problemNames.getOrDefault(p, p);
			obj("problems", p, "{" + str("id", p) + "," + str("label", p) + "," + str("name", name.isEmpty() ? p : name)
					+ ",\"ordinal\":" + i + "," + str("rgb", COLORS[i % COLORS.length]) + ",\"test_data_count\":1}");
		}

		// organizations: one per (label, eligible or not) so the two kinds can have different logos
		Map<String, String> orgIds = new LinkedHashMap<>();
		Map<String, Boolean> orgStar = new LinkedHashMap<>();
		Map<String, String> teamOrg = new LinkedHashMap<>();
		for (Participant p : data.participants) {
			boolean star = handlingOf(s, data, p) != Handling.AWARD;
			String label = data.getOrgLabel(p);
			String k = label + "\u0000" + star;
			String id = orgIds.get(k);
			if (id == null) {
				id = "org" + (orgIds.size() + 1);
				orgIds.put(k, id);
				orgStar.put(id, star);
				String formal = (p.school + " " + (p.school.equals(data.homeSchool) ? p.college : "")).trim();
				obj("organizations", id, "{" + str("id", id) + "," + str("name", label) + ","
						+ str("formal_name", formal.isEmpty() ? label : formal) + "}");
			}
			teamOrg.put(p.key, id);
		}
		for (Participant p : data.participants) {
			Handling h = handlingOf(s, data, p);
			obj("teams", p.id, "{" + str("id", p.id) + "," + str("label", (p.officialIndex + 1) + "") + ","
					+ str("name", p.name) + "," + str("display_name", p.name) + "," + str("organization_id", teamOrg.get(p.key))
					+ ",\"group_ids\":[]" + (h == Handling.STAR ? ",\"x_unranked\":true" : "")
					+ (h == Handling.HIDDEN ? ",\"hidden\":true" : "") + "}");
		}

		// timeline
		state(res.start, null, null, null, zone);
		boolean frozen = freezeMs <= 0;
		LocalDateTime freezeAt = res.start.plusNanos((res.durationMs - freezeMs) * 1_000_000L);
		int ignored = 0, pending = 0;
		for (Submission sub : data.submissions) {
			long t = Scoring.contestTimeMs(res.start, sub.time);
			if (t < 0 || t > res.durationMs) {
				ignored++;
				continue;
			}
			// the resolver only counts submissions strictly before the end; the OJ counts the last second
			if (t == res.durationMs)
				t = res.durationMs - 1;
			if (!frozen && t >= res.durationMs - freezeMs) {
				state(res.start, freezeAt, null, null, zone);
				frozen = true;
			}
			String time = iso(res.start.plusNanos(t * 1_000_000L), zone);
			obj("submissions", sub.id, "{" + str("id", sub.id) + "," + str("language_id", "code") + ","
					+ str("problem_id", sub.problem) + "," + str("team_id", res.teamIds.get(sub.key)) + ","
					+ str("time", time) + "," + str("contest_time", rel(t)) + ",\"files\":[]}");
			String jt = Scoring.judgementType(sub.verdict);
			if (jt == null) {
				pending++;
				continue;
			}
			obj("judgements", sub.id, "{" + str("id", sub.id) + "," + str("submission_id", sub.id) + ","
					+ str("judgement_type_id", jt) + "," + str("start_time", time) + "," + str("start_contest_time", rel(t))
					+ "," + str("end_time", time) + "," + str("end_contest_time", rel(t)) + "}");
		}
		if (ignored > 0)
			res.warnings.add(ignored + " 次提交在比赛时间之外，已忽略（请检查开始时间和时长）");
		if (pending > 0)
			res.warnings.add(pending + " 次提交还没有评测结果（判决为空或等待中）；正式滚榜前需要全部评测完，测试时可勾选“测试模式”");

		LocalDateTime end = res.start.plusNanos(res.durationMs * 1_000_000L);
		state(res.start, freezeMs > 0 ? freezeAt : null, end, null, zone);
		for (Award a : res.awards) {
			StringBuilder ids = new StringBuilder();
			for (String id : a.teamIds)
				ids.append(ids.length() == 0 ? "" : ",").append(quote(id));
			obj("awards", a.id, "{" + str("id", a.id) + "," + str("citation", a.citation) + ",\"team_ids\":[" + ids + "]}");
		}
		state(res.start, freezeMs > 0 ? freezeAt : null, end, end, zone);

		// write the package
		dir.mkdirs();
		File feedFile = new File(dir, "event-feed.ndjson");
		try (Writer w = Files.newBufferedWriter(feedFile.toPath(), StandardCharsets.UTF_8)) {
			w.write(feed.toString());
		}
		File orgDir = new File(dir, "organizations");
		deleteRecursively(orgDir);
		for (Map.Entry<String, Boolean> e : orgStar.entrySet())
			writeLogo(new File(orgDir, e.getKey()), e.getValue() ? s.starLogo : s.awardLogo,
					e.getValue() ? "logos/star.svg" : "logos/bjtu-logo.png");
		return res;
	}

	private static void writeLogo(File folder, String custom, String builtIn) throws IOException {
		folder.mkdirs();
		if (custom != null && !custom.isBlank()) {
			File f = new File(custom.trim());
			String name = f.getName().toLowerCase(Locale.ROOT);
			String ext = name.substring(name.lastIndexOf('.') + 1);
			if (!ext.matches("png|svg|jpg|jpeg"))
				throw new IOException("图标只支持 png、svg、jpg: " + f);
			Files.copy(f.toPath(), new File(folder, "logo." + ext).toPath(), StandardCopyOption.REPLACE_EXISTING);
			return;
		}
		String ext = builtIn.substring(builtIn.lastIndexOf('.') + 1);
		try (InputStream in = PackageWriter.class.getResourceAsStream(builtIn)) {
			if (in == null)
				throw new IOException("内置图标缺失: " + builtIn);
			Files.copy(in, new File(folder, "logo." + ext).toPath(), StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private static void deleteRecursively(File f) {
		File[] children = f.listFiles();
		if (children != null)
			for (File c : children)
				deleteRecursively(c);
		f.delete();
	}

	private void state(LocalDateTime started, LocalDateTime frozen, LocalDateTime ended, LocalDateTime finalized,
			ZoneId zone) {
		obj("state", null, "{" + tsOrNull("started", started, zone) + "," + tsOrNull("frozen", frozen, zone) + ","
				+ tsOrNull("ended", ended, zone) + "," + tsOrNull("thawed", finalized, zone) + ","
				+ tsOrNull("finalized", finalized, zone) + "," + tsOrNull("end_of_updates", finalized, zone) + "}");
	}

	private void obj(String type, String id, String data) {
		token++;
		feed.append("{\"type\":").append(quote(type));
		if (id != null)
			feed.append(",\"id\":").append(quote(id));
		feed.append(",\"op\":\"create\",\"data\":").append(data).append(",\"token\":").append(quote("t" + token))
				.append("}\n");
	}

	private static String tsOrNull(String key, LocalDateTime t, ZoneId zone) {
		return quote(key) + ":" + (t == null ? "null" : quote(iso(t, zone)));
	}

	private static String iso(LocalDateTime t, ZoneId zone) {
		return t.atZone(zone).format(ISO);
	}

	/** Contest-relative time as h:mm:ss.SSS. */
	static String rel(long ms) {
		long h = ms / 3600000L, m = ms / 60000L % 60, sec = ms / 1000L % 60, milli = ms % 1000;
		return String.format(Locale.ROOT, "%d:%02d:%02d.%03d", h, m, sec, milli);
	}

	private static String str(String key, String value) {
		return quote(key) + ":" + quote(value);
	}

	static String quote(String s) {
		StringBuilder sb = new StringBuilder("\"");
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			switch (c) {
				case '"':
					sb.append("\\\"");
					break;
				case '\\':
					sb.append("\\\\");
					break;
				case '\n':
					sb.append("\\n");
					break;
				case '\r':
					sb.append("\\r");
					break;
				case '\t':
					sb.append("\\t");
					break;
				default:
					if (c < 0x20)
						sb.append(String.format("\\u%04x", (int) c));
					else
						sb.append(c);
			}
		}
		return sb.append('"').toString();
	}
}
