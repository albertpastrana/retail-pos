package com.openbravo.pos.util;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Compatibility keys for built-in artwork referenced by forms, menus and
 * payment creators. A historical PNG key identifies an action, never a raster
 * fallback. User images, branding and currency denomination artwork do not
 * belong here.
 */
public final class UiIconResources {
	public record Binding(String glyph, int size) {
	}

	private static final Map<String, Binding> BINDINGS = bindings();

	private UiIconResources() {
	}

	public static Map<String, Binding> all() {
		return BINDINGS;
	}

	public static Binding get(String resource) {
		if (resource == null)
			throw new IllegalArgumentException("UI icon resource is required");
		String name = resource.substring(resource.lastIndexOf('/') + 1);
		Binding binding = BINDINGS.get(name);
		if (binding == null)
			throw new IllegalArgumentException("Unregistered built-in UI icon: " + resource);
		return binding;
	}

	private static Map<String, Binding> bindings() {
		Map<String, Binding> result = new LinkedHashMap<>();
		add(result, "cash-register", 24, "menu-sales.png");
		add(result, "receipt-text", 24, "menu-edit-sales.png");
		add(result, "file-pen-line", 24, "menu-package-plus.png");
		add(result, "circle-user-round", 24, "menu-customers-payment.png");
		add(result, "cash-drawer", 24, "menu-payments.png");
		add(result, "coins", 24, "cash.png");
		add(result, "safe-key", 24, "menu-close-cash.png");
		add(result, "file-text", 24, "menu-cash-closed.png", "menu-taxes-report.png", "menu-customers-report.png");
		add(result, "package", 24, "menu-stock.png", "menu-products.png", "package.png");
		add(result, "folder-open", 24, "menu-categories.png", "folder_yellow.png");
		add(result, "percent", 24, "menu-taxes.png");
		add(result, "list", 24, "menu-stock-diary.png", "menu-stock-movement.png");
		add(result, "chart-line", 24, "menu-sales-reports.png", "menu-product-sales.png", "menu-inventory-current.png");
		add(result, "wrench", 24, "menu-maintenance.png");
		add(result, "users-round", 24, "menu-users.png");
		add(result, "shield-check", 24, "menu-roles.png");
		add(result, "file-code", 24, "menu-resources.png");
		add(result, "database-backup", 24, "ark2.png");
		add(result, "settings", 24, "menu-configuration.png");
		add(result, "password", 24, "menu-change-password.png", "password.png");
		add(result, "printer", 24, "menu-printer.png", "fileprint.png", "yast_printer.png");
		add(result, "log-out", 24, "menu-exit.png");
		add(result, "chevron-up", 16, "1uparrow.png", "1uparrow22.png");
		add(result, "chevron-down", 16, "1downarrow.png", "1downarrow22.png");
		add(result, "chevron-left", 16, "1leftarrow.png");
		add(result, "chevron-right", 16, "1rightarrow.png");
		add(result, "chevrons-up", 16, "2uparrow.png");
		add(result, "chevrons-down", 16, "2downarrow.png");
		add(result, "chevrons-left", 16, "2leftarrow.png");
		add(result, "chevrons-right", 16, "2rightarrow.png");
		add(result, "check", 24, "button_ok.png");
		add(result, "check", 16, "apply.png");
		add(result, "x", 24, "button_cancel.png");
		add(result, "x", 16, "fileclose.png");
		add(result, "plus", 24, "btnplus.png");
		add(result, "minus", 24, "btnminus.png");
		add(result, "save", 16, "filesave.png");
		add(result, "folder-open", 16, "fileopen.png");
		add(result, "zoom-in", 16, "viewmag+.png");
		add(result, "zoom-out", 16, "viewmag-.png");
		add(result, "calendar-days", 16, "date.png");
		add(result, "refresh-cw", 16, "reload.png");
		add(result, "arrow-down-up", 16, "sort_incr.png");
		add(result, "search", 16, "search.png");
		add(result, "pencil", 16, "edit.png", "colorize16.png");
		add(result, "trash-2", 16, "editdelete.png");
		add(result, "plus", 16, "editnew.png");
		add(result, "undo-2", 16, "inbox.png");
		add(result, "circle-user-round", 16, "kuser.png");
		add(result, "circle-user-round", 24, "kdmconfig.png");
		add(result, "receipt-text", 24, "pay.png");
		add(result, "undo-2", 24, "refund.png");
		add(result, "credit-card", 24, "vcard.png");
		add(result, "credit-card", 48, "vcard96.png");
		add(result, "wallet", 24, "wallet.png");
		add(result, "receipt-text", 24, "knotes.png");
		add(result, "barcode-scan", 32, "barcode.png");
		add(result, "search", 32, "magnifying-glass.png");
		add(result, "pencil", 32, "pencil-simple.png");
		add(result, "percent", 32, "percent.png");
		add(result, "badge-percent", 32, "seal-percent.png");
		add(result, "stamp", 32, "stamp.png");
		add(result, "circle-plus", 32, "plus-circle.png");
		add(result, "circle-x", 32, "x-circle.png");
		add(result, "list", 32, "list-bullets.png");
		add(result, "trash-2", 32, "trash.png");
		add(result, "circle-user-round", 32, "user-circle.png");
		return Map.copyOf(result);
	}

	private static void add(Map<String, Binding> result, String glyph, int size, String... names) {
		for (String name : names)
			if (result.put(name, new Binding(glyph, size)) != null)
				throw new IllegalStateException("Duplicate UI icon key: " + name);
	}
}
