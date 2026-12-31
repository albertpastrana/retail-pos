package com.openbravo.pos.util;

import com.formdev.flatlaf.extras.FlatSVGIcon;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.pos.theme.RetailPOSColors;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.net.URL;
import javax.swing.Icon;

/** Shared runtime loading and sizing convention for design-system SVG icons. */
public final class PosIcons {

	private static final String ROOT = "/com/openbravo/images/icons/";

	private PosIcons() {
	}

	public static Icon sidebarOpen(boolean leftToRight) {
		return icon("panel-left-open.svg", leftToRight);
	}

	public static Icon sidebarClose(boolean leftToRight) {
		return icon("panel-left-close.svg", leftToRight);
	}

	public static SvgIcon printer() {
		return icon("printer.svg", 24);
	}

	public static SvgIcon home() {
		return icon("house.svg", 24);
	}

	public static SvgIcon sales() {
		return icon("cash-register.svg", 24);
	}

	public static SvgIcon editSales() {
		return icon("receipt-text.svg", 24);
	}

	public static SvgIcon replenishment() {
		return icon("file-pen-line.svg", 24);
	}

	public static SvgIcon customers() {
		return icon("circle-user-round.svg", 24);
	}

	public static SvgIcon payments() {
		return cashDrawer();
	}

	public static SvgIcon closeCash() {
		return icon("safe-key.svg", 24);
	}

	public static SvgIcon closedCash() {
		return icon("file-text.svg", 24);
	}

	public static SvgIcon catalogue() {
		return icon("package.svg", 24);
	}

	public static SvgIcon reports() {
		return icon("chart-line.svg", 24);
	}

	public static SvgIcon maintenance() {
		return icon("wrench.svg", 24);
	}

	public static SvgIcon settings() {
		return icon("settings.svg", 24);
	}

	public static SvgIcon password() {
		return icon("password.svg", 24);
	}

	public static SvgIcon logOut() {
		return icon("log-out.svg", 24);
	}

	public static SvgIcon edit() {
		return icon("pencil.svg", 20);
	}

	public static SvgIcon plus() {
		return icon("plus.svg", 20);
	}

	public static SvgIcon trash() {
		return icon("trash-2.svg", 20)
				.setColorFilter(new FlatSVGIcon.ColorFilter(color -> RetailPOSColors.dangerText()));
	}

	public static SvgIcon chevronDown() {
		return icon("chevron-down.svg", 16);
	}

	public static SvgIcon cardPayment() {
		return icon("credit-card.svg", 24);
	}

	public static SvgIcon discountTag() {
		return icon("tag.svg", 24);
	}

	public static SvgIcon ticketCheck() {
		return icon("ticket-check.svg", 24);
	}

	public static SvgIcon clipboardList() {
		return icon("clipboard-list.svg", 24);
	}

	public static SvgIcon bookmark() {
		return icon("bookmark.svg", 24);
	}

	public static SvgIcon search() {
		return icon("search.svg", 24);
	}

	public static SvgIcon whatsApp() {
		return icon("whatsapp.svg", 20);
	}

	public static SvgIcon history() {
		return icon("history.svg", 24);
	}

	public static SvgIcon barcodeScan() {
		return icon("barcode-scan.svg", 24);
	}

	public static SvgIcon cashDrawer() {
		return icon("cash-drawer.svg", 24);
	}

	public static SvgIcon openDrawer() {
		return icon("eject.svg", 24);
	}

	/**
	 * Sidebar convenience and compatibility adapter for its fixed 24px icon slot.
	 */
	public static Icon sidebar(Icon icon) {
		if (icon instanceof SvgIcon svg)
			return svg.derive(24, 24);
		return icon instanceof SidebarIcon ? icon : new SidebarIcon(icon);
	}

	/**
	 * Explicit logical size; Java2D device scaling is applied once at paint time.
	 */
	public static SvgIcon glyph(String name, int size) {
		if (name == null || !name.matches("[a-z0-9-]+") || size <= 0)
			throw new IllegalArgumentException("Invalid SVG glyph or size: " + name + " / " + size);
		return icon(name + ".svg", size);
	}

	/** Resolve a historical built-in resource key without loading its PNG. */
	public static SvgIcon resource(String resource) {
		UiIconResources.Binding binding = UiIconResources.get(resource);
		return glyph(binding.glyph(), binding.size());
	}

	public static SvgIcon resource(String resource, int size) {
		return glyph(UiIconResources.get(resource).glyph(), size);
	}

	private static SvgIcon icon(String name, int size) {
		URL resource = PosIcons.class.getResource(ROOT + name);
		if (resource == null) {
			throw new IllegalStateException("Missing critical SVG icon resource: " + ROOT + name);
		}
		FlatSVGIcon icon = new FlatSVGIcon(resource).derive(size, size);
		if (!icon.hasFound()) {
			throw new IllegalStateException("Unsupported SVG icon resource: " + resource);
		}
		icon.setColorFilter(new FlatSVGIcon.ColorFilter((component, color) -> "trash-2.svg".equals(name)
				? RetailPOSColors.dangerText()
				: component == null || component.getForeground() == null
						? RetailPOSColors.ink()
						: component.getForeground()));
		return new SvgIcon(icon, size, size);
	}

	private static Icon icon(String name, boolean leftToRight) {
		SvgIcon icon = icon(name, 24);
		return sidebar(leftToRight ? icon : new MirroredIcon(icon));
	}

	/**
	 * One SVG painting contract for all screens: explicit logical dimensions,
	 * device scaling once, and theme/control colours resolved at paint time. Each
	 * consumer owns its instance; colour customizations cannot leak into unrelated
	 * controls. FlatSVGIcon caches the parsed SVG document by URL.
	 */
	public static final class SvgIcon implements Icon, com.formdev.flatlaf.FlatLaf.DisabledIconProvider {
		private final FlatSVGIcon delegate;
		private final int width;
		private final int height;

		private SvgIcon(FlatSVGIcon delegate, int width, int height) {
			this.delegate = delegate;
			this.width = width;
			this.height = height;
		}

		public SvgIcon derive(int width, int height) {
			if (width <= 0 || height <= 0)
				throw new IllegalArgumentException("SVG dimensions must be positive");
			return this.width == width && this.height == height
					? this
					: new SvgIcon(delegate.derive(width, height), width, height);
		}

		public SvgIcon setColorFilter(FlatSVGIcon.ColorFilter filter) {
			delegate.setColorFilter(filter);
			return this;
		}

		public boolean hasFound() {
			return delegate.hasFound();
		}

		@Override
		public Icon getDisabledIcon() {
			return new SvgIcon((FlatSVGIcon) delegate.getDisabledIcon(), width, height);
		}

		@Override
		public int getIconWidth() {
			return width;
		}

		@Override
		public int getIconHeight() {
			return height;
		}

		@Override
		public void paintIcon(Component component, Graphics graphics, int x, int y) {
			Graphics2D sized = (Graphics2D) graphics.create();
			try {
				sized.translate(x, y);
				// FlatSVGIcon paints with the exact factor, while getIconWidth/Height
				// return rounded dimensions. Invert the factor to avoid fractional drift.
				double inverseUserScale = 1.0 / UIScale.getUserScaleFactor();
				sized.scale(inverseUserScale, inverseUserScale);
				delegate.paintIcon(component, sized, 0, 0);
			} finally {
				sized.dispose();
			}
		}
	}

	private static final class SidebarIcon implements Icon {
		private static final int SIZE = 24;
		private final Icon delegate;

		private SidebarIcon(Icon delegate) {
			this.delegate = delegate;
		}

		@Override
		public void paintIcon(Component component, Graphics graphics, int x, int y) {
			Graphics2D sized = (Graphics2D) graphics.create();
			try {
				sized.translate(x, y);
				sized.scale((double) SIZE / delegate.getIconWidth(), (double) SIZE / delegate.getIconHeight());
				delegate.paintIcon(component, sized, 0, 0);
			} finally {
				sized.dispose();
			}
		}

		@Override
		public int getIconWidth() {
			return SIZE;
		}

		@Override
		public int getIconHeight() {
			return SIZE;
		}
	}

	private static final class MirroredIcon implements Icon {
		private final Icon delegate;

		private MirroredIcon(Icon delegate) {
			this.delegate = delegate;
		}

		@Override
		public void paintIcon(Component component, Graphics graphics, int x, int y) {
			Graphics mirrored = graphics.create(x, y, getIconWidth(), getIconHeight());
			mirrored.translate(getIconWidth(), 0);
			((java.awt.Graphics2D) mirrored).scale(-1, 1);
			delegate.paintIcon(component, mirrored, 0, 0);
			mirrored.dispose();
		}

		@Override
		public int getIconWidth() {
			return delegate.getIconWidth();
		}

		@Override
		public int getIconHeight() {
			return delegate.getIconHeight();
		}
	}
}
