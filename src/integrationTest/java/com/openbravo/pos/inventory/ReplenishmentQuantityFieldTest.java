package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.openbravo.basic.BasicException;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.Component;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.Test;

class ReplenishmentQuantityFieldTest {
	@Test
	void keyboardTouchAndTranslatedLayoutsUseWholeUnitsWithoutCoercion() throws Exception {
		Locale originalLocale = Locale.getDefault();
		var originalTheme = UIManager.getLookAndFeel();
		String originalScale = System.getProperty("flatlaf.uiScale");
		var resetScale = com.formdev.flatlaf.util.UIScale.class.getDeclaredMethod("tests_uninitialize");
		resetScale.setAccessible(true);
		try {
			RetailPOSTheme.registerDefaultsSource();
			for (String scale : new String[]{"1.0", "1.25", "1.5", "2.0"}) {
				System.setProperty("flatlaf.uiScale", scale);
				resetScale.invoke(null);
				for (var theme : new javax.swing.LookAndFeel[]{new FlatLightLaf(), new FlatDarkLaf()}) {
					UIManager.setLookAndFeel(theme);
					RetailPOSTheme.applyFonts();
					for (Locale locale : new Locale[]{Locale.ENGLISH, new Locale("es"), new Locale("ca")}) {
						AppLocal.setLocale(locale);
						SwingUtilities.invokeAndWait(() -> {
							try {
								int[] changes = {0};
								var field = new ReplenishmentQuantityField(() -> changes[0]++);
								JTextField value = (JTextField) field.getComponent(1);
								JButton minus = (JButton) field.getComponent(0);
								JButton plus = (JButton) field.getComponent(2);
								assertEquals(1, field.quantity());
								minus.doClick();
								assertEquals(1, field.quantity());
								plus.doClick();
								assertEquals(2, field.quantity());
								value.setText("12");
								assertEquals(12, field.quantity());
								assertTrue(field.differsFrom(1));
								for (String invalid : new String[]{"", "0", "-1", "1.5", "1,5", "a", "2147483648"}) {
									value.setText(invalid);
									assertThrows(BasicException.class, field::quantity);
									assertEquals(invalid, value.getText(), "Never silently turn invalid input into 1");
								}
								field.setQuantity(Integer.MAX_VALUE);
								plus.doClick();
								assertEquals(Integer.MAX_VALUE, field.quantity());
								field.setQuantity(6);
								assertTrue(changes[0] > 0);
								assertEquals(AppLocal.getIntString("Replenishment.Quantity"),
										value.getAccessibleContext().getAccessibleName());
								assertTrue(field.getMinimumSize().height >= com.formdev.flatlaf.util.UIScale.scale(48),
										"Form layouts must scroll rather than compress touch controls");
								for (int width : new int[]{300, 360}) {
									field.setSize(width, field.getPreferredSize().height);
									field.doLayout();
									for (Component child : field.getComponents()) {
										assertTrue(child.getHeight() >= com.formdev.flatlaf.util.UIScale.scale(48));
										if (child instanceof JButton)
											assertTrue(child.getWidth() >= com.formdev.flatlaf.util.UIScale.scale(48),
													scale + " " + theme.getName() + ": " + child.getClass() + " width="
															+ child.getWidth() + " preferred="
															+ child.getPreferredSize());
										assertTrue(field.contains(child.getX(), child.getY()));
										assertTrue(child.getX() + child.getWidth() <= width);
									}
									var image = new BufferedImage(width, field.getHeight(), BufferedImage.TYPE_INT_RGB);
									var graphics = image.createGraphics();
									field.printAll(graphics);
									graphics.dispose();
									Path directory = Path.of("build/reports/replenishment-quantities");
									Files.createDirectories(directory);
									ImageIO.write(image, "png",
											directory.resolve(
													locale + "-" + theme.getName() + "-" + scale + "-" + width + ".png")
													.toFile());
								}
							} catch (Exception failure) {
								throw new AssertionError(failure);
							}
						});
					}
				}
			}
		} finally {
			AppLocal.setLocale(originalLocale);
			if (originalScale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", originalScale);
			resetScale.invoke(null);
			UIManager.setLookAndFeel(originalTheme);
			RetailPOSTheme.applyFonts();
		}
	}
}
