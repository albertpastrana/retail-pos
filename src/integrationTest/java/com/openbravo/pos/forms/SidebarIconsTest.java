package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.extras.FlatSVGIcon;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.pos.theme.RetailPOSColors;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.Component;
import java.awt.ComponentOrientation;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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

	@Test
	void realSidebarUsesLucideForEveryActionAtAllScalesThemesAndLanguages() throws Exception {
		Locale originalLocale = Locale.getDefault();
		LookAndFeel originalTheme = UIManager.getLookAndFeel();
		String originalScale = System.getProperty("flatlaf.uiScale");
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
								checkSidebar(language, dark, scale, false);
								checkSidebar(language, dark, scale, true);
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

	private static void checkSidebar(String language, boolean dark, String scale, boolean rtl) throws Exception {
		List<String> opened = new ArrayList<>();
		JPrincipalApp workspace = workspace(opened, false, rtl);
		JScrollPane scroll = children(workspace, JScrollPane.class).stream()
				.filter(pane -> pane.getViewport().getView() instanceof JPanel).findFirst().orElseThrow();
		JPanel rail = (JPanel) scroll.getViewport().getView();
		List<JButton> compact = children(rail, JButton.class);
		assertEquals(TASKS, compact.stream().filter(button -> button.getAction() != null)
				.map(button -> (String) button.getAction().getValue(AppUserView.ACTION_TASKNAME)).toList());
		assertEquals(TASKS.size() + 1, compact.size());
		for (JButton button : compact) {
			checkIcon(button);
			assertFalse(button.isFocusable(), "Sidebar must not steal scanner focus");
			assertEquals(56, button.getPreferredSize().height);
			assertEquals(56, button.getPreferredSize().width);
			assertNotNull(button.getToolTipText());
			assertTrue(button.getText() == null || button.getText().isEmpty());
		}
		render(rail, language, dark, scale, rtl, "compact");
		compact.getFirst().doClick(0);
		assertInstanceOf(MenuSidebar.class, scroll.getViewport().getView());
		MenuSidebar sidebar = (MenuSidebar) scroll.getViewport().getView();
		List<JButton> expanded = children(sidebar, JButton.class);
		assertEquals(compact.size(), expanded.size());
		for (int index = 0; index < expanded.size(); index++) {
			JButton button = expanded.get(index);
			checkIcon(button);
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

	private static void checkIcon(JButton button) {
		FlatSVGIcon icon = assertInstanceOf(FlatSVGIcon.class, unwrap(button.getIcon()));
		assertTrue(icon.hasFound());
		assertEquals(UIScale.scale(24), button.getIcon().getIconWidth());
		assertEquals(UIScale.scale(24), button.getIcon().getIconHeight());
		BufferedImage image = new BufferedImage(icon.getIconWidth(), icon.getIconHeight(), BufferedImage.TYPE_INT_ARGB);
		var graphics = image.createGraphics();
		icon.paintIcon(button, graphics, 0, 0);
		graphics.dispose();
		int pixels = 0;
		for (int y = 0; y < image.getHeight(); y++)
			for (int x = 0; x < image.getWidth(); x++)
				if ((image.getRGB(x, y) >>> 24) > 128) {
					pixels++;
					if ((image.getRGB(x, y) >>> 24) == 255)
						assertEquals(RetailPOSColors.ink().getRGB() & 0xffffff, image.getRGB(x, y) & 0xffffff);
				}
		assertTrue(pixels > 20, "Icon must not be blank");
	}

	private static Icon unwrap(Icon icon) {
		// The RTL toggle intentionally wraps its SVG to mirror the panel direction.
		if (icon instanceof FlatSVGIcon)
			return icon;
		try {
			var delegate = icon.getClass().getDeclaredField("delegate");
			delegate.setAccessible(true);
			return (Icon) delegate.get(icon);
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
		BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
		var graphics = image.createGraphics();
		panel.printAll(graphics);
		graphics.dispose();
		ImageIO.write(image, "png",
				directory.resolve(mode + "-" + (dark ? "dark" : "light") + "-" + scale + ".png").toFile());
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
