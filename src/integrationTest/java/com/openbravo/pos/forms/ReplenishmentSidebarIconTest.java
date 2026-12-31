package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.openbravo.pos.inventory.ReplenishmentPanel;
import com.openbravo.pos.theme.RetailPOSColors;
import com.openbravo.pos.theme.RetailPOSTheme;
import com.openbravo.pos.util.HiDpiIcon;
import com.openbravo.pos.util.PosIcons;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class ReplenishmentSidebarIconTest {
	@Test
	void clipboardAndExistingCatalogueBoxRenderInBothMenuModesWithoutChangingNavigation() throws Exception {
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
								checkMenu(language, dark, scale);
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

	private static void checkMenu(String language, boolean dark, String scale) throws Exception {
		List<String> opened = new ArrayList<>();
		AppUserView userView = (AppUserView) Proxy.newProxyInstance(ReplenishmentSidebarIconTest.class.getClassLoader(),
				new Class<?>[]{AppUserView.class}, (proxy, method, args) -> {
					if (method.getName().equals("showTask")) {
						opened.add((String) args[0]);
						assertEquals(ReplenishmentPanel.class, args[1]);
					}
					return null;
				});
		AppView app = (AppView) Proxy.newProxyInstance(ReplenishmentSidebarIconTest.class.getClassLoader(),
				new Class<?>[]{AppView.class},
				(proxy, method, args) -> method.getName().equals("getAppUserView") ? userView : null);
		var icon = PosIcons.clipboardList();
		assertTrue(icon.hasFound());
		assertEquals(com.formdev.flatlaf.util.UIScale.scale(24), icon.getIconWidth());
		String task = ReplenishmentPanel.class.getName();
		var replenishment = new MenuPanelAction(app, icon, "Menu.Replenishment", task, ReplenishmentPanel.class);
		var catalogue = new MenuPanelAction(app, "/com/openbravo/images/menu-stock.png", "Menu.StockManagement",
				"com.openbravo.pos.forms.MenuStockManagement", null);
		MenuSidebar sidebar = new MenuSidebar();
		MenuSidebarGroup group = new MenuSidebarGroup();
		group.setTitle(AppLocal.getIntString("Menu.Main"));
		JButton expanded = (JButton) group.add(replenishment);
		JButton catalogueButton = (JButton) group.add(catalogue);
		sidebar.add(group);
		sidebar.setSelectedTask(task);
		assertSame(icon, expanded.getIcon());
		assertInstanceOf(HiDpiIcon.class, catalogueButton.getIcon());
		assertEquals(RetailPOSColors.brandSubtle(), expanded.getBackground());
		assertEquals(RetailPOSColors.surface0(), catalogueButton.getBackground());
		assertFalse(expanded.isFocusable(), "Menu appearance must not take scanner focus");
		JPanel rail = new JPanel();
		rail.setLayout(new BoxLayout(rail, BoxLayout.Y_AXIS));
		JButton compact = null;
		for (Action action : new Action[]{replenishment, catalogue}) {
			JButton button = new JButton(action);
			button.setText(null);
			button.setToolTipText((String) action.getValue(Action.NAME));
			button.setFocusable(false);
			Dimension target = new Dimension(56, 56);
			button.setPreferredSize(target);
			button.setMinimumSize(target);
			button.setMaximumSize(target);
			rail.add(button);
			if (action == replenishment)
				compact = button;
		}
		assertSame(icon, compact.getIcon());
		assertEquals(AppLocal.getIntString("Menu.Replenishment"), compact.getToolTipText());
		JPanel preview = new JPanel(new BorderLayout(8, 0));
		preview.add(rail, BorderLayout.WEST);
		preview.add(sidebar, BorderLayout.CENTER);
		preview.setSize(com.formdev.flatlaf.util.UIScale.scale(420), com.formdev.flatlaf.util.UIScale.scale(200));
		layout(preview);
		assertTrue(expanded.getHeight() >= 48);
		assertTrue(expanded.getWidth() >= expanded.getPreferredSize().width, language + " label clipped");
		assertTrue(compact.getWidth() >= icon.getIconWidth());
		assertTrue(compact.getHeight() >= icon.getIconHeight());
		expanded.doClick(0);
		compact.doClick(0);
		assertEquals(List.of(task, task), opened);
		if (language.equals("ca") && (scale.equals("1") || scale.equals("2"))) {
			Path directory = Path.of(System.getProperty("pos.test.outputDir", "build"),
					"reports/replenishment-sidebar");
			Files.createDirectories(directory);
			BufferedImage image = new BufferedImage(preview.getWidth(), preview.getHeight(),
					BufferedImage.TYPE_INT_RGB);
			var graphics = image.createGraphics();
			preview.printAll(graphics);
			graphics.dispose();
			ImageIO.write(image, "png", directory.resolve("ca-" + dark + "-" + scale + ".png").toFile());
		}
	}

	private static void layout(Component component) {
		if (component instanceof Container container) {
			container.doLayout();
			for (Component child : container.getComponents())
				layout(child);
		}
	}

	private static void resetScale() throws Exception {
		var reset = com.formdev.flatlaf.util.UIScale.class.getDeclaredMethod("tests_uninitialize");
		reset.setAccessible(true);
		reset.invoke(null);
	}
}
