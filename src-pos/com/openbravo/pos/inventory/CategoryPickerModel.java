package com.openbravo.pos.inventory;

import com.openbravo.pos.ticket.CategoryInfo;
import com.openbravo.pos.ticket.CategoryPath;
import java.text.Normalizer;
import java.util.*;

/**
 * A safe forest over the existing path-labelled category list. No database
 * access.
 */
final class CategoryPickerModel {
	private final Map<String, CategoryInfo> categories = new LinkedHashMap<>();
	private final Map<String, String> parents = new HashMap<>();
	private final Map<String, List<CategoryInfo>> children = new HashMap<>();

	CategoryPickerModel(List<CategoryInfo> values) {
		for (CategoryInfo value : values)
			categories.put(value.getID(), value);
		for (CategoryInfo value : values) {
			String parent = value.getParentID();
			Set<String> visited = new HashSet<>();
			visited.add(value.getID());
			String current = parent;
			boolean cycle = false;
			while (current != null && categories.containsKey(current)) {
				if (!visited.add(current)) {
					cycle = true;
					break;
				}
				current = categories.get(current).getParentID();
			}
			parents.put(value.getID(), cycle || !categories.containsKey(parent) ? null : parent);
		}
		for (CategoryInfo value : categories.values())
			children.computeIfAbsent(parent(value.getID()), key -> new ArrayList<>()).add(value);
	}

	CategoryInfo get(String id) {
		return categories.get(id);
	}
	String parent(String id) {
		return parents.get(id);
	}
	String reopeningLevel(String selected) {
		return parent(selected);
	}
	List<CategoryInfo> children(String id) {
		return children.getOrDefault(id, List.of());
	}
	boolean isLeaf(String id) {
		return get(id) != null && children(id).isEmpty();
	}
	List<CategoryInfo> search(String text) {
		String query = normalize(text);
		return categories
				.values().stream().filter(c -> normalize(c.getName()).contains(query)).sorted(Comparator
						.comparing((CategoryInfo c) -> !isLeaf(c.getID())).thenComparing(c -> normalize(c.getName())))
				.toList();
	}
	List<CategoryInfo> ancestors(String id) {
		LinkedList<CategoryInfo> result = new LinkedList<>();
		while (get(id) != null) {
			result.addFirst(get(id));
			id = parent(id);
		}
		return result;
	}
	static String title(CategoryInfo c) {
		String path = c.getName();
		int separator = path.lastIndexOf(CategoryPath.SEPARATOR);
		return separator < 0 ? path : path.substring(separator + CategoryPath.SEPARATOR.length());
	}
	static String path(CategoryInfo c) {
		return c.getName().replace(CategoryPath.SEPARATOR, " › ");
	}
	static String parentPath(CategoryInfo c) {
		int separator = c.getName().lastIndexOf(CategoryPath.SEPARATOR);
		return separator < 0 ? "" : c.getName().substring(0, separator).replace(CategoryPath.SEPARATOR, " › ");
	}
	private static String normalize(String value) {
		return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
	}
}
