package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.util.UIScale;
import com.openbravo.pos.customers.DataLogicCustomers;
import com.openbravo.pos.inventory.DataLogicReplenishment;
import com.openbravo.pos.inventory.ReplenishmentPanel;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.Rectangle;
import java.lang.reflect.Proxy;
import java.util.Locale;
import javax.swing.*;
import org.junit.jupiter.api.Test;

class ReplenishmentStatusViewportTest {
	@Test
	void displayableStatusViewportValidatesWithoutRecursingAndKeepsSelectionVisible() throws Exception {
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
							assertEquals(Float.parseFloat(scale), UIScale.getUserScaleFactor());
							for (String language : new String[]{"en", "es", "ca"}) {
								AppLocal.setLocale(Locale.forLanguageTag(language));
								JPanel strip = statusStrip();
								JScrollPane scroll = new JScrollPane(strip, JScrollPane.VERTICAL_SCROLLBAR_NEVER,
										JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
								JFrame window = new JFrame("Status viewport regression");
								try {
									window.setContentPane(scroll);
									// Native peers make JViewport.validateView execute Container.validateTree.
									// Pure offscreen doLayout loops miss the production recursion.
									window.addNotify();
									assertTrue(strip.isDisplayable());
									for (int width : new int[]{640, 980, 1200, 980, 640}) {
										window.setSize(width, UIScale.scale(120));
										for (var child : strip.getComponents()) {
											if (!(child instanceof JToggleButton selected))
												continue;
											selected.setSelected(true);
											strip.invalidate();
											scroll.getViewport().invalidate();
											window.invalidate();
											assertDoesNotThrow(window::validate,
													language + " " + dark + " " + scale + " " + width);
											Rectangle visible = scroll.getViewport().getViewRect();
											assertTrue(visible.contains(selected.getBounds()), selected.getText()
													+ " selected=" + selected.getBounds() + " viewport=" + visible);
										}
									}
								} finally {
									window.dispose();
								}
							}
						}
					}
				} catch (Exception ex) {
					throw new RuntimeException(ex);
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
			RetailPOSTheme.applyFonts();
		}
	}

	private static JPanel statusStrip() throws Exception {
		AppUser user = new AppUser("2", "Test seller", null, null, AppUser.ROLE_SELLER, null);
		AppUserView view = (AppUserView) Proxy.newProxyInstance(ReplenishmentStatusViewportTest.class.getClassLoader(),
				new Class<?>[]{AppUserView.class},
				(proxy, method, args) -> "getUser".equals(method.getName()) ? user : null);
		AppView app = (AppView) Proxy.newProxyInstance(ReplenishmentStatusViewportTest.class.getClassLoader(),
				new Class<?>[]{AppView.class}, (proxy, method, args) -> {
					if ("getAppUserView".equals(method.getName()))
						return view;
					if ("getBean".equals(method.getName())) {
						if (args[0] == DataLogicReplenishment.class)
							return new DataLogicReplenishment();
						if (args[0] == DataLogicSales.class)
							return new DataLogicSales();
						if (args[0] == DataLogicCustomers.class)
							return new DataLogicCustomers();
						throw new BeanFactoryException();
					}
					return null;
				});
		ReplenishmentPanel panel = new ReplenishmentPanel();
		panel.init(app);
		var field = ReplenishmentPanel.class.getDeclaredField("statusToggles");
		field.setAccessible(true);
		return (JPanel) field.get(panel);
	}

	private static void resetScale() throws Exception {
		var reset = UIScale.class.getDeclaredMethod("tests_uninitialize");
		reset.setAccessible(true);
		reset.invoke(null);
	}
}
