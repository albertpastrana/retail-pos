package com.openbravo.pos.inventory;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Legacy supplier conventions are applied only while ingesting source rows. */
public final class CatalogImportModel {

	private static final Map<String, Pattern> PROFILES = loadProfiles();

	private CatalogImportModel() {
	}

	public static String fromRow(String[] row) {
		String explicit = row.length > 8 ? clean(row[8]) : "";
		if (!explicit.isEmpty())
			return explicit;
		return fromLegacyReference(row[1], row.length > 7 ? row[7] : null);
	}

	public static String fromLegacyReference(String reference, String brand) {
		String value = clean(reference);
		Pattern profile = PROFILES.get(clean(brand));
		if (profile != null) {
			Matcher match = profile.matcher(value);
			if (match.find()) {
				for (int group = 1; group <= match.groupCount(); group++)
					if (match.group(group) != null)
						return clean(match.group(group));
			}
		}
		return value;
	}

	/**
	 * Python str.strip whitespace: Unicode whitespace/space separators plus NEL.
	 */
	private static String clean(String value) {
		if (value == null)
			return "";
		int start = 0;
		int end = value.length();
		while (start < end && whitespace(value.charAt(start)))
			start++;
		while (end > start && whitespace(value.charAt(end - 1)))
			end--;
		return value.substring(start, end);
	}

	private static boolean whitespace(char value) {
		return Character.isWhitespace(value) || Character.isSpaceChar(value) || value == '\u0085';
	}

	private static Map<String, Pattern> loadProfiles() {
		Map<String, Pattern> profiles = new HashMap<>();
		try (BufferedReader reader = new BufferedReader(
				new InputStreamReader(CatalogImportModel.class.getResourceAsStream("/catalog-reference-profiles.tsv"),
						StandardCharsets.UTF_8))) {
			String line;
			while ((line = reader.readLine()) != null) {
				if (line.isBlank() || line.startsWith("#"))
					continue;
				String[] fields = line.split("\t", -1);
				if (fields.length != 2 || profiles.put(fields[0], Pattern.compile(fields[1])) != null)
					throw new IllegalArgumentException("Invalid or duplicate catalogue reference profile");
			}
			return Map.copyOf(profiles);
		} catch (Exception error) {
			throw new ExceptionInInitializerError(error);
		}
	}
}
