package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.extras.FlatSVGIcon;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.pos.theme.RetailPOSColors;
import com.openbravo.pos.theme.RetailPOSTheme;
import com.openbravo.pos.util.PosIcons;
import com.openbravo.pos.util.XmlParserFactory;
import java.awt.Component;
import java.awt.ComponentOrientation;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class SidebarIconsTest {
	private static final List<String> TASKS = List.of("com.openbravo.pos.forms.JPanelWelcome",
			"com.openbravo.pos.sales.JPanelTicketSales", "com.openbravo.pos.sales.JPanelTicketEdits",
			"com.openbravo.pos.inventory.ReplenishmentPanel", "com.openbravo.pos.customers.CustomersPanel",
			"com.openbravo.pos.panels.JPanelPayments", "com.openbravo.pos.panels.JPanelCloseMoney",
			"com.openbravo.pos.panels.JPanelClosedCash", "com.openbravo.pos.forms.MenuStockManagement",
			"com.openbravo.pos.forms.MenuSalesManagement", "com.openbravo.pos.forms.MenuMaintenance",
			"com.openbravo.pos.forms.JPanelReleaseNotes", "Menu.ChangePassword",
			"com.openbravo.pos.config.JPanelConfiguration", "com.openbravo.pos.panels.JPanelPrinter", "Menu.Exit");
	private static final List<String> ASSETS = List.of("house", "cash-register", "receipt-text", "file-pen-line",
			"circle-user-round", "cash-drawer", "safe-key", "file-text", "package", "chart-line", "wrench", "history",
			"password", "settings", "printer", "log-out");

	@Test
	void sourceGeometryAndStrokeFollowTheDesignSystemIncludingPosSpecificExceptions() throws Exception {
		List<String> assets = new ArrayList<>(ASSETS);
		assets.addAll(List.of("panel-left-open", "panel-left-close"));
		for (String asset : assets) {
			try (var stream = SidebarIconsTest.class
					.getResourceAsStream("/com/openbravo/images/icons/" + asset + ".svg")) {
				assertNotNull(stream, asset);
				XmlParserFactory.newSecureSAXParser().parse(stream, new org.xml.sax.helpers.DefaultHandler() {
					@Override
					public void startElement(String uri, String localName, String name,
							org.xml.sax.Attributes attributes) {
						if (!name.equals("svg"))
							return;
						assertEquals("0 0 24 24", attributes.getValue("viewBox"), asset);
						assertEquals("2", attributes.getValue("stroke-width"), asset);
						assertEquals("currentColor", attributes.getValue("stroke"), asset);
						assertEquals("none", attributes.getValue("fill"), asset);
						assertEquals("round", attributes.getValue("stroke-linecap"), asset);
						assertEquals("round", attributes.getValue("stroke-linejoin"), asset);
					}
				});
			}
		}
	}

	@Test
	void realSidebarUsesLucideForEveryActionAtAllScalesThemesAndLanguages() throws Exception {
		Locale originalLocale = Locale.getDefault();
		LookAndFeel originalTheme = UIManager.getLookAndFeel();
		String originalScale = System.getProperty("flatlaf.uiScale");
		Map<String, int[]> baselinePixels = new HashMap<>();
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					RetailPOSTheme.registerDefaultsSource();
					for (String scale : new String[]{"1", "1.25", "1.5", "2"}) {
						System.setProperty("flatlaf.uiScale", scale);
						resetScale();
						for (boolean dark : new boolean[]{false, true}) {
							UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
							RetailPOSTheme.applyFonts();
							for (String language : new String[]{"en", "es", "ca"}) {
								AppLocal.setLocale(Locale.forLanguageTag(language));
								checkSidebar(language, dark, scale, false, baselinePixels);
								checkSidebar(language, dark, scale, true, baselinePixels);
							}
						}
					}
				} catch (Exception exception) {
					throw new AssertionError(exception);
				}
			});
		} finally {
			AppLocal.setLocale(originalLocale);
			UIManager.setLookAndFeel(originalTheme);
			if (originalScale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", originalScale);
			resetScale();
		}
	}

	private static void checkSidebar(String language, boolean dark, String scale, boolean rtl,
			Map<String, int[]> baselinePixels) throws Exception {
		assertEquals(24, PosIcons.printer().getIconWidth(),
				"All glyphs must use explicit logical sizes without icon-only user scaling");
		List<String> opened = new ArrayList<>();
		JPrincipalApp workspace = workspace(opened, false, rtl);
		JScrollPane scroll = children(workspace, JScrollPane.class).stream()
				.filter(pane -> pane.getViewport().getView() instanceof JPanel).findFirst().orElseThrow();
		JPanel rail = (JPanel) scroll.getViewport().getView();
		List<JButton> compact = children(rail, JButton.class);
		assertEquals(TASKS, compact.stream().filter(button -> button.getAction() != null)
				.map(button -> (String) button.getAction().getValue(AppUserView.ACTION_TASKNAME)).toList());
		assertEquals(TASKS.size() + 1, compact.size());
		for (int index = 0; index < compact.size(); index++) {
			JButton button = compact.get(index);
			checkIcon(button, dark + "-" + rtl + "-" + index + "-compact", baselinePixels);
			assertFalse(button.isFocusable(), "Sidebar must not steal scanner focus");
			assertEquals(56, button.getPreferredSize().height);
			assertEquals(56, button.getPreferredSize().width);
			assertNotNull(button.getToolTipText());
			assertTrue(button.getText() == null || button.getText().isEmpty());
			if (index > 0) {
				var source = SidebarIconsTest.class
						.getResource("/com/openbravo/images/icons/" + ASSETS.get(index - 1) + ".svg");
				assertNotNull(source);
				FlatSVGIcon expected = new FlatSVGIcon(source).derive(24, 24);
				expected.setColorFilter(new FlatSVGIcon.ColorFilter(color -> RetailPOSColors.ink()));
				assertArrayEquals(pixels(PosIcons.sidebar(expected), 1), pixels(button.getIcon(), 1),
						"The familiar sidebar symbol must not change: " + ASSETS.get(index - 1));
			}
		}
		render(rail, language, dark, scale, rtl, "compact");
		compact.getFirst().doClick(0);
		assertInstanceOf(MenuSidebar.class, scroll.getViewport().getView());
		MenuSidebar sidebar = (MenuSidebar) scroll.getViewport().getView();
		List<JButton> expanded = children(sidebar, JButton.class);
		assertEquals(compact.size(), expanded.size());
		for (int index = 0; index < expanded.size(); index++) {
			JButton button = expanded.get(index);
			checkIcon(button, dark + "-" + rtl + "-" + index + "-expanded", baselinePixels);
			assertFalse(button.isFocusable());
			if (index > 0) {
				assertSame(compact.get(index).getAction(), button.getAction());
				assertSame(compact.get(index).getIcon(), button.getIcon());
				assertEquals(compact.get(index).getToolTipText(), button.getText());
				assertEquals(48, button.getPreferredSize().height);
			}
		}
		// Resize and render the actual sidebar, not a reconstruction of its buttons.
		for (int width : new int[]{800, 1280}) {
			workspace.setSize(UIScale.scale(width), UIScale.scale(768));
			layout(workspace);
			for (JButton button : expanded) {
				var insets = button.getInsets();
				var view = new java.awt.Rectangle(insets.left, insets.top,
						button.getWidth() - insets.left - insets.right,
						button.getHeight() - insets.top - insets.bottom);
				String displayed = SwingUtilities.layoutCompoundLabel(button, button.getFontMetrics(button.getFont()),
						button.getText(), button.getIcon(), button.getVerticalAlignment(),
						button.getHorizontalAlignment(), button.getVerticalTextPosition(),
						button.getHorizontalTextPosition(), view, new java.awt.Rectangle(), new java.awt.Rectangle(),
						button.getIconTextGap());
				assertEquals(button.getText(), displayed,
						language + " label clipped: " + button.getText() + " at " + width + " / " + scale);
				assertTrue(button.getHeight() >= button.getIcon().getIconHeight());
			}
		}
		String selected = TASKS.get(3);
		sidebar.setSelectedTask(selected);
		assertEquals(RetailPOSColors.brandSubtle(), expanded.get(4).getBackground());
		render(sidebar, language, dark, scale, rtl, "expanded");
		// Exercise both menu modes without opening hardware/database-backed screens.
		expanded.get(4).doClick(0);
		expanded.getFirst().doClick(0);
		assertSame(rail, scroll.getViewport().getView());
		compact.get(4).doClick(0);
		assertEquals(List.of(selected, selected), opened);
	}

	@Test
	void selectedSymbolsMatchLatestReviewWithoutScreenshots() throws Exception {
		Locale originalLocale = Locale.getDefault();
		LookAndFeel originalTheme = UIManager.getLookAndFeel();
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					RetailPOSTheme.registerDefaultsSource();
					for (boolean dark : new boolean[]{false, true}) {
						UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
						for (String language : new String[]{"en", "es", "ca"}) {
							AppLocal.setLocale(Locale.forLanguageTag(language));
							JPrincipalApp workspace = workspace(new ArrayList<>(), false, false);
							Map<String, String> expected = Map.of("com.openbravo.pos.sales.JPanelTicketEdits",
									"receipt-text", "com.openbravo.pos.inventory.ReplenishmentPanel", "file-pen-line",
									"com.openbravo.pos.panels.JPanelPayments", "cash-drawer");
							for (var entry : expected.entrySet()) {
								JButton button = children(workspace, JButton.class).stream()
										.filter(candidate -> candidate.getAction() != null && entry.getKey()
												.equals(candidate.getAction().getValue(AppUserView.ACTION_TASKNAME)))
										.findFirst().orElseThrow();
								assertArrayEquals(pixels(PosIcons.glyph(entry.getValue(), 24), 1),
										pixels(button.getIcon(), 1), language + "/" + dark + "/" + entry.getKey());
							}
						}
					}
				} catch (Exception exception) {
					throw new AssertionError(exception);
				}
			});
		} finally {
			AppLocal.setLocale(originalLocale);
			UIManager.setLookAndFeel(originalTheme);
		}
	}

	@Test
	void restrictedPermissionsStillHideTheSameSidebarActions() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			JPrincipalApp workspace = workspace(new ArrayList<>(), true, false);
			List<JButton> buttons = children(workspace, JButton.class).stream()
					.filter(button -> button.getAction() != null).toList();
			assertEquals(List.of("com.openbravo.pos.forms.JPanelWelcome", "Menu.Exit"),
					buttons.stream().map(button -> button.getAction().getValue(AppUserView.ACTION_TASKNAME)).toList());
		});
	}

	private static JPrincipalApp workspace(List<String> opened, boolean restricted, boolean rtl) {
		AppProperties properties = new AppProperties() {
			public String getHost() {
				return "test";
			}
			public String getProperty(String key) {
				return "ui.menu.state".equals(key) ? "rail" : null;
			}
		};
		DataLogicSystem system = new DataLogicSystem();
		var principal = new java.util.concurrent.atomic.AtomicReference<JPrincipalApp>();
		JRootApp app = new JRootApp() {
			@Override
			public <T> T getBean(Class<T> type) {
				return type == DataLogicSystem.class ? type.cast(system) : super.getBean(type);
			}
			@Override
			public AppProperties getProperties() {
				return properties;
			}
			@Override
			public AppUserView getAppUserView() {
				return principal.get();
			}
		};
		app.applyComponentOrientation(rtl ? ComponentOrientation.RIGHT_TO_LEFT : ComponentOrientation.LEFT_TO_RIGHT);
		AppUser user = new AppUser("test", "test", null, null, AppUser.ROLE_ADMINISTRATOR, null) {
			@Override
			public void fillPermissions(DataLogicSystem logic) {
			}
			@Override
			public boolean hasPermission(String task) {
				return !restricted || TASKS.getFirst().equals(task) || "Menu.Exit".equals(task);
			}
		};
		var workspace = new JPrincipalApp(app, user) {
			@Override
			public void showTask(String task, Class<? extends JPanelView> viewClass) {
				opened.add(task);
			}
		};
		principal.set(workspace);
		return workspace;
	}

	private static void checkIcon(JButton button, String key, Map<String, int[]> baselinePixels) {
		FlatSVGIcon icon = assertInstanceOf(FlatSVGIcon.class, unwrap(button.getIcon()));
		assertTrue(icon.hasFound());
		assertEquals(24, button.getIcon().getIconWidth());
		assertEquals(24, button.getIcon().getIconHeight());
		// 24px in 56px gives 16px of margin on each side, even at 200% user scale.
		assertEquals(16, (56 - button.getIcon().getIconWidth()) / 2);
		assertSame(button.getIcon(), PosIcons.sidebar(button.getIcon()), "Sizing must be idempotent");
		for (int deviceScale : new int[]{1, 2}) {
			int[] actual = pixels(button.getIcon(), deviceScale);
			int[] baseline = baselinePixels.computeIfAbsent(key + "-" + deviceScale, ignored -> actual);
			assertArrayEquals(baseline, actual, "User scale must not change icon occupancy or stroke weight");
			int painted = 0;
			for (int pixel : actual) {
				if ((pixel >>> 24) > 128) {
					painted++;
					if ((pixel >>> 24) == 255)
						assertEquals(RetailPOSColors.ink().getRGB() & 0xffffff, pixel & 0xffffff);
				}
			}
			assertTrue(painted > 20 * deviceScale * deviceScale, "Icon must not be blank");
		}
	}

	private static int[] pixels(Icon icon, int deviceScale) {
		int size = 24 * deviceScale;
		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		var graphics = image.createGraphics();
		graphics.scale(deviceScale, deviceScale);
		icon.paintIcon(null, graphics, 0, 0);
		graphics.dispose();
		return image.getRGB(0, 0, size, size, null, 0, size);
	}

	private static Icon unwrap(Icon icon) {
		// Sidebar sizing and RTL mirroring both intentionally wrap the source SVG.
		if (icon instanceof FlatSVGIcon)
			return icon;
		try {
			var delegate = icon.getClass().getDeclaredField("delegate");
			delegate.setAccessible(true);
			return unwrap((Icon) delegate.get(icon));
		} catch (ReflectiveOperationException exception) {
			throw new AssertionError(exception);
		}
	}

	private static void render(JPanel panel, String language, boolean dark, String scale, boolean rtl, String mode)
			throws Exception {
		panel.setSize(panel.getPreferredSize());
		layout(panel);
		if (!language.equals("ca") || rtl || !(scale.equals("1") || scale.equals("2")))
			return;
		Path directory = Path.of(System.getProperty("pos.test.outputDir", "build"), "reports/sidebar-icons");
		Files.createDirectories(directory);
		for (int deviceScale : new int[]{1, 2}) {
			BufferedImage image = new BufferedImage(panel.getWidth() * deviceScale, panel.getHeight() * deviceScale,
					BufferedImage.TYPE_INT_RGB);
			var graphics = image.createGraphics();
			graphics.scale(deviceScale, deviceScale);
			panel.printAll(graphics);
			graphics.dispose();
			String name = mode + "-" + (dark ? "dark" : "light") + "-" + scale;
			ImageIO.write(image, "png",
					directory.resolve(name + (deviceScale == 1 ? "" : "-retina") + ".png").toFile());
		}
	}

	private static <T> List<T> children(Component component, Class<T> type) {
		List<T> result = new ArrayList<>();
		if (type.isInstance(component))
			result.add(type.cast(component));
		if (component instanceof Container container)
			for (Component child : container.getComponents())
				result.addAll(children(child, type));
		return result;
	}

	private static void layout(Component component) {
		if (component instanceof Container container) {
			container.doLayout();
			for (Component child : container.getComponents())
				layout(child);
		}
	}

	private static void resetScale() throws Exception {
		var reset = UIScale.class.getDeclaredMethod("tests_uninitialize");
		reset.setAccessible(true);
		reset.invoke(null);
	}
}
