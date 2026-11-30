package org.icpc.tools.resolver.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal RFC 4180 CSV reader: UTF-8 (optional BOM), quoted fields with embedded commas, quotes
 * and line breaks. Each row is returned as a header-name to value map (in header order).
 */
public class Csv {
	private final List<String> header;
	private final List<Map<String, String>> rows;

	private Csv(List<String> header, List<Map<String, String>> rows) {
		this.header = header;
		this.rows = rows;
	}

	public List<String> getHeader() {
		return header;
	}

	public List<Map<String, String>> getRows() {
		return rows;
	}

	public boolean hasColumn(String name) {
		return header.contains(name);
	}

	public static Csv read(File file) throws IOException {
		String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
		if (text.startsWith("﻿"))
			text = text.substring(1);
		return parse(text);
	}

	public static Csv parse(String text) {
		List<List<String>> records = new ArrayList<>();
		List<String> record = new ArrayList<>();
		StringBuilder field = new StringBuilder();
		boolean quoted = false;
		boolean fieldStarted = false;
		int n = text.length();
		for (int i = 0; i < n; i++) {
			char c = text.charAt(i);
			if (quoted) {
				if (c == '"') {
					if (i + 1 < n && text.charAt(i + 1) == '"') {
						field.append('"');
						i++;
					} else
						quoted = false;
				} else
					field.append(c);
			} else if (c == '"' && field.length() == 0) {
				quoted = true;
				fieldStarted = true;
			} else if (c == ',') {
				record.add(field.toString());
				field.setLength(0);
				fieldStarted = true;
			} else if (c == '\r' || c == '\n') {
				if (c == '\r' && i + 1 < n && text.charAt(i + 1) == '\n')
					i++;
				if (fieldStarted || field.length() > 0 || !record.isEmpty()) {
					record.add(field.toString());
					records.add(record);
				}
				record = new ArrayList<>();
				field.setLength(0);
				fieldStarted = false;
			} else {
				field.append(c);
				fieldStarted = true;
			}
		}
		if (fieldStarted || field.length() > 0 || !record.isEmpty()) {
			record.add(field.toString());
			records.add(record);
		}

		if (records.isEmpty())
			return new Csv(new ArrayList<>(), new ArrayList<>());

		List<String> header = new ArrayList<>();
		for (String h : records.get(0))
			header.add(h.trim());

		List<Map<String, String>> rows = new ArrayList<>();
		for (int r = 1; r < records.size(); r++) {
			List<String> rec = records.get(r);
			Map<String, String> row = new LinkedHashMap<>();
			for (int i = 0; i < header.size(); i++)
				row.put(header.get(i), i < rec.size() ? rec.get(i) : "");
			rows.add(row);
		}
		return new Csv(header, rows);
	}
}
