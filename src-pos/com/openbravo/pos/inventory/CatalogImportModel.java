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
		if (row.length > 8 && !row[8].isBlank())
			return row[8].strip();
		return fromLegacyReference(row[1], row.length > 7 ? row[7] : null);
	}

	public static String fromLegacyReference(String reference, String brand) {
		String value = reference == null ? "" : reference.trim();
		Pattern profile = PROFILES.get(brand == null ? "" : brand.trim());
		if (profile != null) {
			Matcher match = profile.matcher(value);
			if (match.find()) {
				for (int group = 1; group <= match.groupCount(); group++)
					if (match.group(group) != null)
						return match.group(group).trim();
			}
		}
		return value;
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
