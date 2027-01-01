package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.beans.JNumberKeys;
import com.openbravo.data.gui.JImageEditor;
import com.openbravo.pos.theme.RetailPOSColors;
import com.openbravo.pos.theme.RetailPOSTheme;
import com.openbravo.pos.util.PosIcons;
import com.openbravo.pos.util.TillButtons;
import com.openbravo.pos.util.UiIconResources;
import com.openbravo.pos.util.XmlParserFactory;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class UiIconConsistencyTest {
	@Test
	void fractionalUserScalingPreservesSmallGlyphGeometryAndDisabledStates() throws Exception {
		LookAndFeel originalTheme = UIManager.getLookAndFeel();
		String originalScale = System.getProperty("flatlaf.uiScale");
		Map<String, int[]> baseline = new HashMap<>();
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					RetailPOSTheme.registerDefaultsSource();
					for (String scale : new String[]{"1", "1.25", "1.5", "2"}) {
						System.setProperty("flatlaf.uiScale", scale);
						resetScale();
						for (boolean dark : new boolean[]{false, true}) {
							UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
							for (int size : new int[]{17, 18}) {
								PosIcons.SvgIcon icon = PosIcons.glyph("ellipsis", size);
								assertEquals(size, icon.getIconWidth());
								for (boolean disabled : new boolean[]{false, true})
									for (int deviceScale : new int[]{1, 2}) {
										int[] actual = pixels(disabled ? icon.getDisabledIcon() : icon, null,
												deviceScale);
										String key = dark + "/" + size + "/" + disabled + "/" + deviceScale;
										assertArrayEquals(baseline.computeIfAbsent(key, ignored -> actual), actual,
												"Small glyph changed with user scale " + scale + ": " + key);
										assertTrue(Arrays.stream(actual).anyMatch(pixel -> (pixel >>> 24) > 0), key);
									}
							}
						}
					}
				} catch (Exception exception) {
					throw new AssertionError(exception);
				}
			});
		} finally {
			UIManager.setLookAndFeel(originalTheme);
			if (originalScale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", originalScale);
			resetScale();
		}
	}

	@Test
	void welcomeForegroundAssertionChecksWorkflowCardLabelsAndRejectsLightOnlyInk() throws Exception {
		LookAndFeel originalTheme = UIManager.getLookAndFeel();
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					RetailPOSTheme.registerDefaultsSource();
					UIManager.setLookAndFeel(new FlatDarkLaf());
					var card = new WorkflowCard(PosIcons.sales(), "Test", "Test", new AbstractAction("Test") {
						@Override
						public void actionPerformed(java.awt.event.ActionEvent event) {
						}
					});
					assertNull(card.getIcon(), "Card glyph lives in a JLabel, not the button icon");
					assertEquals(1, assertWelcomeForeground(card));
					for (Component child : card.getComponents())
						if (child instanceof JLabel label && label.getIcon() instanceof PosIcons.SvgIcon)
							label.setForeground(Color.BLACK);
					assertThrows(AssertionError.class, () -> assertWelcomeForeground(card));
				} catch (Exception exception) {
					throw new AssertionError(exception);
				}
			});
		} finally {
			UIManager.setLookAndFeel(originalTheme);
		}
	}

	@Test
	void catalogueRendersAtStableLogicalSizesInBothThemesAndAtRetinaResolution() throws Exception {
		Locale originalLocale = Locale.getDefault();
		LookAndFeel originalTheme = UIManager.getLookAndFeel();
		String originalScale = System.getProperty("flatlaf.uiScale");
		Map<String, int[]> baseline = new HashMap<>();
		List<String> glyphNames = glyphNames();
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
								for (var entry : UiIconResources.all().entrySet()) {
									PosIcons.SvgIcon icon = PosIcons.resource(entry.getKey());
									assertTrue(icon.hasFound(), entry.getKey());
									assertEquals(entry.getValue().size(), icon.getIconWidth(), entry.getKey());
									assertEquals(icon.getIconWidth(), icon.getIconHeight());
									for (int deviceScale : new int[]{1, 2}) {
										int[] actual = pixels(icon, null, deviceScale);
										String key = dark + "/" + entry.getKey() + "/" + deviceScale;
										assertArrayEquals(baseline.computeIfAbsent(key, ignored -> actual), actual,
												key);
										assertTrue(Arrays.stream(actual).anyMatch(pixel -> (pixel >>> 24) > 128), key);
									}
								}
								for (String name : glyphNames) {
									Icon icon = PosIcons.glyph(name, 24);
									int[] actual = pixels(icon, null, 2);
									String key = dark + "/named/" + name;
									assertArrayEquals(baseline.computeIfAbsent(key, ignored -> actual), actual, key);
									assertTrue(Arrays.stream(actual).anyMatch(pixel -> (pixel >>> 24) > 128), key);
								}
								if (language.equals("ca") && scale.equals("1"))
									renderCatalogue(dark);
								checkWelcome(language, dark, scale);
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

	@Test
	void sameActionsResolveToTheSelectedSymbolsAcrossMenusWelcomeTillAndCheckout() {
		for (String prefix : new String[]{"", "/com/openbravo/images/"}) {
			assertArrayEquals(pixels(PosIcons.editSales(), null, 1),
					pixels(PosIcons.resource(prefix + "menu-edit-sales.png"), null, 1));
			assertArrayEquals(pixels(PosIcons.replenishment(), null, 1),
					pixels(PosIcons.resource(prefix + "menu-package-plus.png"), null, 1));
			assertArrayEquals(pixels(PosIcons.payments(), null, 1),
					pixels(PosIcons.resource(prefix + "menu-payments.png"), null, 1));
			assertArrayEquals(pixels(PosIcons.glyph("coins", 24), null, 1),
					pixels(PosIcons.resource(prefix + "cash.png"), null, 1));
			assertArrayEquals(pixels(PosIcons.glyph("receipt-text", 24), null, 1),
					pixels(PosIcons.resource(prefix + "knotes.png"), null, 1));
			assertArrayEquals(pixels(PosIcons.customers(), null, 1),
					pixels(PosIcons.resource(prefix + "menu-customers-payment.png"), null, 1));
			assertArrayEquals(pixels(PosIcons.printer(), null, 1),
					pixels(PosIcons.resource(prefix + "fileprint.png"), null, 1));
			assertArrayEquals(pixels(PosIcons.cardPayment(), null, 1),
					pixels(PosIcons.resource(prefix + "vcard.png"), null, 1));
			assertArrayEquals(pixels(PosIcons.trash().derive(16, 16), null, 1),
					pixels(PosIcons.resource(prefix + "editdelete.png"), null, 1));
		}
		MenuPanelAction edit = new MenuPanelAction(null, "/com/openbravo/images/menu-edit-sales.png", "Menu.TicketEdit",
				"com.openbravo.pos.sales.JPanelTicketEdits", null);
		assertArrayEquals(pixels(PosIcons.editSales(), null, 1),
				pixels((Icon) edit.getValue(Action.SMALL_ICON), null, 1));
		assertArrayEquals(pixels(PosIcons.customers().derive(32, 32), null, 1),
				pixels(TillButtons.icon("/com/openbravo/images/till/user-circle.png"), null, 1));
	}

	@Test
	void standardTillButtonsUsePackagedSvgWithoutAccessToDatabaseImages() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			// A null ticket cannot supply database images. Construction must not ask for
			// any.
			var panel = new com.openbravo.pos.sales.JPanelButtons(null);
			assertEquals(2, panel.getComponentCount());
			for (Component child : panel.getComponents()) {
				JButton button = assertInstanceOf(JButton.class, child);
				assertInstanceOf(PosIcons.SvgIcon.class, button.getIcon());
				assertEquals(32, button.getIcon().getIconWidth());
				Icon expected = switch (button.getName()) {
					case "button.print" -> PosIcons.printer().derive(32, 32);
					case "button.opendrawer" -> PosIcons.glyph("eject", 32);
					default -> throw new AssertionError("Unexpected till action: " + button.getName());
				};
				assertArrayEquals(pixels(expected, null, 1), pixels(button.getIcon(), null, 1));
			}
		});
	}

	@Test
	void latestReviewSymbolsHaveDistinctActionsAtStableLogicalSizes() {
		assertArrayEquals(pixels(PosIcons.glyph("receipt-text", 24), null, 1), pixels(PosIcons.editSales(), null, 1));
		assertArrayEquals(pixels(PosIcons.glyph("file-pen-line", 24), null, 1),
				pixels(PosIcons.replenishment(), null, 1));
		assertArrayEquals(pixels(PosIcons.glyph("cash-drawer", 24), null, 1), pixels(PosIcons.payments(), null, 1));
		assertArrayEquals(pixels(PosIcons.glyph("eject", 24), null, 1), pixels(PosIcons.openDrawer(), null, 1));
	}

	@Test
	void glyphsInheritControlForegroundAndSupplyConsistentDisabledArtwork() {
		var icon = PosIcons.glyph("check", 24);
		JLabel label = new JLabel();
		label.setForeground(Color.BLUE);
		assertTrue(Arrays.stream(pixels(icon, label, 1))
				.anyMatch(pixel -> (pixel >>> 24) == 255 && (pixel & 0xffffff) == (Color.BLUE.getRGB() & 0xffffff)));
		assertInstanceOf(FlatLaf.DisabledIconProvider.class, icon);
		Icon disabled = icon.getDisabledIcon();
		assertEquals(icon.getIconWidth(), disabled.getIconWidth());
		assertEquals(icon.getIconHeight(), disabled.getIconHeight());
		assertTrue(Arrays.stream(pixels(disabled, label, 1)).anyMatch(pixel -> (pixel >>> 24) > 0));
		assertThrows(IllegalArgumentException.class, () -> PosIcons.glyph("../printer", 24));
		assertThrows(IllegalArgumentException.class, () -> PosIcons.glyph("printer", 0));
		assertThrows(IllegalStateException.class, () -> PosIcons.glyph("missing-test-glyph", 24));
		assertThrows(IllegalArgumentException.class, () -> PosIcons.resource("unknown-built-in.png"));
	}

	@Test
	void everyMappedSourceUsesTheSharedOutlineConvention() throws Exception {
		for (String name : glyphNames()) {
			if (name.equals("whatsapp"))
				continue; // Identifiable CC0 brand mark, not a Lucide outline.
			try (var stream = getClass().getResourceAsStream("/com/openbravo/images/icons/" + name + ".svg")) {
				assertNotNull(stream, name);
				XmlParserFactory.newSecureSAXParser().parse(stream, new org.xml.sax.helpers.DefaultHandler() {
					@Override
					public void startElement(String uri, String localName, String element,
							org.xml.sax.Attributes attributes) {
						if (element.equals("svg")) {
							assertEquals("0 0 24 24", attributes.getValue("viewBox"), name);
							assertEquals("2", attributes.getValue("stroke-width"), name);
							assertEquals("currentColor", attributes.getValue("stroke"), name);
							assertEquals("none", attributes.getValue("fill"), name);
							assertEquals("round", attributes.getValue("stroke-linecap"), name);
							assertEquals("round", attributes.getValue("stroke-linejoin"), name);
						}
					}
				});
			}
		}
	}

	@Test
	void builtInGlyphsCannotRegressToDirectClasspathRasterLoading() throws Exception {
		Path project = Path.of(System.getProperty("pos.projectDir", "."));
		Pattern loading = Pattern.compile(
				"new\\s+(?:javax\\.swing\\.)?(?:ImageIcon|HiDpiIcon)\\(\\s*[^;]*?getResource\\(\\s*\"/?com/openbravo/images/([^\"]+)\"",
				Pattern.DOTALL);
		for (String root : new String[]{"src-beans", "src-data", "src-pos"}) {
			try (var paths = Files.walk(project.resolve(root))) {
				for (Path path : paths.filter(p -> p.toString().endsWith(".java"))
						.filter(p -> !p.toString().contains("/db/migration/")).toList()) {
					var matches = loading.matcher(Files.readString(path));
					while (matches.find())
						assertEquals("logo.png", matches.group(1), "Route built-in UI glyph through PosIcons: " + path);
				}
			}
		}
	}

	private static int[] pixels(Icon icon, Component component, int scale) {
		int width = icon.getIconWidth() * scale;
		int height = icon.getIconHeight() * scale;
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		var graphics = image.createGraphics();
		graphics.scale(scale, scale);
		icon.paintIcon(component, graphics, 0, 0);
		graphics.dispose();
		return image.getRGB(0, 0, width, height, null, 0, width);
	}

	private static void renderCatalogue(boolean dark) throws Exception {
		JPanel panel = new JPanel(new GridLayout(0, 4, 12, 12));
		panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
		List<String> names = glyphNames();
		for (String name : names) {
			JPanel cell = new JPanel(new BorderLayout());
			cell.setBorder(BorderFactory.createTitledBorder(name));
			cell.setPreferredSize(new Dimension(210, 84));
			JPanel row = new JPanel(new FlowLayout());
			for (int size : new int[]{16, 24, 32})
				row.add(new JLabel(PosIcons.glyph(name, size)));
			cell.add(row);
			panel.add(cell);
		}
		write(panel, "catalogue-" + (dark ? "dark" : "light"));
		JPanel shared = new JPanel(new GridLayout(1, 2, 12, 0));
		shared.add(new JNumberKeys());
		shared.add(new JImageEditor());
		write(shared, "shared-" + (dark ? "dark" : "light"));
	}

	private static void checkWelcome(String language, boolean dark, String scale) throws Exception {
		var principal = new java.util.concurrent.atomic.AtomicReference<JPrincipalApp>();
		DataLogicSystem system = new DataLogicSystem();
		JRootApp app = new JRootApp() {
			@Override
			public <T> T getBean(Class<T> type) {
				return type == DataLogicSystem.class ? type.cast(system) : super.getBean(type);
			}
			@Override
			public AppUserView getAppUserView() {
				return principal.get();
			}
			@Override
			public AppProperties getProperties() {
				return new AppProperties() {
					public String getHost() {
						return "test";
					}
					public String getProperty(String key) {
						return "ui.menu.state".equals(key) ? "rail" : null;
					}
				};
			}
		};
		AppUser user = new AppUser("test", "Test User", null, null, AppUser.ROLE_ADMINISTRATOR, null) {
			@Override
			public void fillPermissions(DataLogicSystem logic) {
			}
			@Override
			public boolean hasPermission(String task) {
				return true;
			}
		};
		principal.set(new JPrincipalApp(app, user));
		JPanelWelcome welcome = new JPanelWelcome();
		welcome.init(app);
		assertEquals(RetailPOSColors.surface0(), welcome.getBackground());
		assertTrue(assertWelcomeForeground(welcome) > 0, "Must inspect at least one workflow-card glyph");
		if (scale.equals("1"))
			write(welcome, "welcome-" + (dark ? "dark" : "light") + "-" + language);
	}

	private static int assertWelcomeForeground(Component component) {
		Icon icon = component instanceof JButton button
				? button.getIcon()
				: component instanceof JLabel label ? label.getIcon() : null;
		int workflowGlyphs = 0;
		if (icon instanceof PosIcons.SvgIcon) {
			assertEquals(RetailPOSColors.ink(), component.getForeground(),
					"Welcome glyph must not inherit light-only ink");
			if (component instanceof JLabel && SwingUtilities.getAncestorOfClass(WorkflowCard.class, component) != null)
				workflowGlyphs++;
		}
		if (component instanceof Container container)
			for (Component child : container.getComponents())
				workflowGlyphs += assertWelcomeForeground(child);
		return workflowGlyphs;
	}

	private static void write(JPanel panel, String name) throws Exception {
		panel.setSize(panel.getPreferredSize());
		layout(panel);
		BufferedImage image = new BufferedImage(panel.getWidth() * 2, panel.getHeight() * 2,
				BufferedImage.TYPE_INT_RGB);
		var graphics = image.createGraphics();
		graphics.scale(2, 2);
		panel.printAll(graphics);
		graphics.dispose();
		Path directory = Path.of(System.getProperty("pos.test.outputDir", "build"), "reports/ui-icons");
		Files.createDirectories(directory);
		ImageIO.write(image, "png", directory.resolve(name + ".png").toFile());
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

	private static List<String> glyphNames() throws Exception {
		Path directory = Path.of(System.getProperty("pos.projectDir", "."), "src-pos/com/openbravo/images/icons");
		try (var paths = Files.list(directory)) {
			return paths.map(path -> path.getFileName().toString()).filter(name -> name.endsWith(".svg"))
					.map(name -> name.substring(0, name.length() - 4)).sorted().toList();
		}
	}
}
