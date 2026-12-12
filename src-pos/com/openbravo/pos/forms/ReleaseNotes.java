package com.openbravo.pos.forms;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Offline release catalogue and the deliberately small Markdown subset used by
 * docs.
 */
final class ReleaseNotes {
	static final String LAST_SEEN_KEY = "whatsnew.lastSeenVersion";
	private static final Pattern LINK = Pattern.compile("\\[([^]]+)\\]\\([^)]+\\)");
	private final Map<String, List<String>> languages = new LinkedHashMap<>();
	private final ResourceReader resources;

	ReleaseNotes() throws IOException {
		this(ReleaseNotes::resource);
	}

	ReleaseNotes(ResourceReader resources) throws IOException {
		this.resources = resources;
		for (String line : resources.read("index.txt").lines().toList()) {
			String[] entry = line.split(" ");
			if (entry.length == 2) {
				languages.computeIfAbsent(entry[0], ignored -> new ArrayList<>()).add(entry[1]);
			}
		}
	}

	List<String> versions() {
		return languages.keySet().stream()
				.sorted((a, b) -> UpdateChecker.isNewer(a, b) ? -1 : UpdateChecker.isNewer(b, a) ? 1 : 0).toList();
	}

	Note note(String version, Locale locale) throws IOException {
		List<String> available = languages.get(version);
		if (available == null) {
			throw new IOException("No bundled notes for version " + version);
		}
		String language = available.contains(locale.getLanguage()) ? locale.getLanguage() : "en";
		return new Note(version, language, resources.read("release-notes-" + version + "-" + language + ".md"));
	}

	@FunctionalInterface
	interface ResourceReader {
		String read(String name) throws IOException;
	}

	static boolean shouldShow(String running, String seen) {
		try {
			return seen == null || seen.isBlank() || UpdateChecker.isNewer(running, seen);
		} catch (IllegalArgumentException e) {
			// An invalid legacy value is equivalent to having no recorded version.
			return true;
		}
	}

	private static String resource(String name) throws IOException {
		try (InputStream input = ReleaseNotes.class.getResourceAsStream("/release-notes/" + name)) {
			if (input == null) {
				throw new IOException("Missing bundled release notes resource: " + name);
			}
			return new String(input.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	record Note(String version, String language, String markdown) {
		String summary() {
			StringBuilder result = new StringBuilder();
			List<Block> blocks = blocks(markdown);
			blocks.stream().filter(block -> block.kind.equals("p")).findFirst()
					.ifPresent(block -> result.append(block.text).append("\n\n"));
			for (int i = 0; i < blocks.size(); i++) {
				Block block = blocks.get(i);
				if (!block.kind.equals("h2")) {
					continue;
				}
				result.append("## ").append(block.text).append("\n\n");
				for (int j = i + 1; j < blocks.size(); j++) {
					Block next = blocks.get(j);
					if (next.kind.equals("h2")) {
						break;
					}
					if (next.kind.equals("p")) {
						BreakIterator sentences = BreakIterator.getSentenceInstance(Locale.forLanguageTag(language));
						sentences.setText(next.text);
						sentences.first();
						int end = sentences.next();
						result.append(end == BreakIterator.DONE ? next.text : next.text.substring(0, end).trim())
								.append("\n\n");
						break;
					}
				}
			}
			return result.toString();
		}
	}

	private record Block(String kind, String text) {
	}

	private static List<Block> blocks(String markdown) {
		List<Block> result = new ArrayList<>();
		StringBuilder paragraph = new StringBuilder();
		for (String line : (markdown + "\n\n").split("\\R", -1)) {
			String value = line.trim();
			boolean special = value.isEmpty() || value.startsWith("#") || value.startsWith("|") || value.equals("---")
					|| value.matches("(?:[-*]|\\d+\\.) .*");
			if (special && !paragraph.isEmpty()) {
				result.add(new Block("p", paragraph.toString()));
				paragraph.setLength(0);
			}
			if (value.isEmpty()) {
				continue;
			}
			if (value.startsWith("#")) {
				int level = 0;
				while (level < value.length() && value.charAt(level) == '#') {
					level++;
				}
				result.add(new Block("h" + Math.min(level, 6), value.substring(level).trim()));
			} else if (value.equals("---")) {
				result.add(new Block("hr", ""));
			} else if (value.startsWith("|")) {
				if (!value.matches("[| :\\-]+")) {
					result.add(new Block("tr", value));
				}
			} else if (value.matches("(?:[-*]|\\d+\\.) .*")) {
				result.add(new Block("li", value.replaceFirst("^(?:[-*]|\\d+\\.) ", "")));
			} else {
				if (!paragraph.isEmpty()) {
					paragraph.append(' ');
				}
				paragraph.append(value);
			}
		}
		return result;
	}

	static String html(String markdown) {
		StringBuilder result = new StringBuilder();
		String group = "";
		for (Block block : blocks(markdown)) {
			String required = block.kind.equals("tr") ? "table" : block.kind.equals("li") ? "ul" : "";
			if (!required.equals(group)) {
				if (!group.isEmpty()) {
					result.append("</").append(group).append('>');
				}
				if (!required.isEmpty()) {
					result.append(
							required.equals("table") ? "<table border='1' cellspacing='0' cellpadding='6'>" : "<ul>");
				}
				group = required;
			}
			if (block.kind.equals("tr")) {
				result.append("<tr>");
				String row = block.text.substring(1);
				if (row.endsWith("|")) {
					row = row.substring(0, row.length() - 1);
				}
				for (String cell : row.split("\\|", -1)) {
					result.append("<td>").append(inline(cell.trim())).append("</td>");
				}
				result.append("</tr>");
			} else if (block.kind.equals("hr")) {
				result.append("<hr>");
			} else {
				result.append('<').append(block.kind).append('>').append(inline(block.text)).append("</")
						.append(block.kind).append('>');
			}
		}
		if (!group.isEmpty()) {
			result.append("</").append(group).append('>');
		}
		return result.toString();
	}

	private static String inline(String text) {
		// Link labels remain readable, but links and raw HTML cannot fetch external
		// content.
		String escaped = escape(LINK.matcher(text).replaceAll("$1"));
		return escaped.replaceAll("\\*\\*(.+?)\\*\\*", "<b>$1</b>").replaceAll("`([^`]+)`", "<code>$1</code>")
				.replaceAll("(?<!\\*)\\*([^*]+)\\*(?!\\*)", "<i>$1</i>");
	}

	static String escape(String text) {
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
	}
}
