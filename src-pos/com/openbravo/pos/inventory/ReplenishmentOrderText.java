package com.openbravo.pos.inventory;

import com.openbravo.pos.forms.AppLocal;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Supplier-facing text by default; internal details require explicit opt-in.
 */
final class ReplenishmentOrderText {
	private ReplenishmentOrderText() {
	}

	static String format(List<ReplenishmentEntry> entries) {
		return format(entries, false, false);
	}

	static String format(List<ReplenishmentEntry> entries, boolean includeNotes, boolean includeCustomer) {
		Map<String, Long> totals = new LinkedHashMap<>();
		List<ReplenishmentEntry> lines = new ArrayList<>();
		for (ReplenishmentEntry entry : entries) {
			// Only catalogue identity establishes the exact product/variant.
			// Internal-detail exports keep each request beside its private details.
			if (!includeNotes && !includeCustomer && entry.productId != null) {
				if (!totals.containsKey(entry.productId))
					lines.add(entry);
				totals.merge(entry.productId, (long) entry.quantity, Long::sum);
			} else {
				lines.add(entry);
			}
		}
		StringBuilder text = new StringBuilder();
		String brand = null;
		String family = null;
		for (ReplenishmentEntry entry : lines) {
			String nextBrand = clean(entry.brand);
			String nextFamily = clean(entry.family);
			if (nextFamily.matches("(?i)[A-Z]*\\d+[A-Z\\d_-]*"))
				nextFamily = "";
			if (!Objects.equals(brand, nextBrand) || !Objects.equals(family, nextFamily)) {
				if (text.length() > 0)
					text.append('\n');
				if (!nextBrand.isEmpty() || !nextFamily.isEmpty())
					text.append(nextBrand).append(nextBrand.isEmpty() || nextFamily.isEmpty() ? "" : " · ")
							.append(nextFamily).append('\n');
				brand = nextBrand;
				family = nextFamily;
			}
			String reference = clean(entry.productId == null
					? entry.manualEan
					: ReplenishmentPanel.displayReference(entry.name, entry.reference));
			if (entry.productId == null && reference.isEmpty())
				reference = AppLocal.getIntString("Replenishment.Manual");
			String name = clean(entry.productId == null
					? entry.manualDescription
					: ReplenishmentPanel.displayProductName(entry.name, entry.reference));
			long quantity = !includeNotes && !includeCustomer && entry.productId != null
					? totals.get(entry.productId)
					: entry.quantity;
			text.append(quantity).append(" × ").append(reference);
			if (!reference.isEmpty() && !name.isEmpty())
				text.append(" - ");
			text.append(name).append('\n');
			if (includeCustomer)
				appendDetail(text, "Replenishment.CustomerColumn", entry.customerName);
			if (includeNotes)
				appendDetail(text, "Replenishment.Note", entry.note);
		}
		return text.toString();
	}

	private static void appendDetail(StringBuilder text, String labelKey, String value) {
		String detail = clean(value);
		if (!detail.isEmpty())
			text.append("  ").append(AppLocal.getIntString(labelKey)).append(": ").append(detail).append('\n');
	}

	/** Keep catalogue order, but never include an entry that was not displayed. */
	static List<ReplenishmentEntry> scope(List<ReplenishmentEntry> ordered, List<ReplenishmentEntry> visible,
			Set<String> selectedIds, boolean onlySelected) {
		Set<String> visibleIds = visible.stream().map(entry -> entry.id).collect(Collectors.toSet());
		return ordered.stream()
				.filter(entry -> visibleIds.contains(entry.id) && (!onlySelected || selectedIds.contains(entry.id)))
				.toList();
	}

	static List<String> selectedPendingIds(List<ReplenishmentEntry> selection) {
		return selection.stream().filter(entry -> "PENDING".equals(entry.status)).map(entry -> entry.id).toList();
	}

	private static String clean(String value) {
		return value == null ? "" : value.replaceAll("[\\t\\r\\n]+", " ").trim();
	}
}
