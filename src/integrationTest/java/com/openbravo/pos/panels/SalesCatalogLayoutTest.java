package com.openbravo.pos.panels;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.openbravo.pos.catalog.JCatalog;
import com.openbravo.pos.catalog.JCatalogTab;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.DataLogicSales;
import com.openbravo.format.Formats;
import com.openbravo.pos.customers.CustomerInfoExt;
import com.openbravo.pos.sales.JPanelTicket;
import com.openbravo.pos.sales.JPanelTicketSales;
import com.openbravo.pos.sales.JPanelTicketEdits;
import com.openbravo.pos.theme.RetailPOSTheme;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.FlatDarkLaf;
import com.openbravo.pos.ticket.CategoryInfo;
import com.openbravo.pos.ticket.LoyaltyStamps;
import com.openbravo.pos.ticket.ProductInfoExt;
import com.openbravo.pos.ticket.TaxInfo;
import com.openbravo.pos.ticket.TicketInfo;
import com.openbravo.pos.ticket.TicketLineInfo;
import com.openbravo.data.loader.Session;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.awt.image.BufferedImage;
import java.lang.reflect.Method;
import java.lang.reflect.Field;
import java.sql.Statement;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Date;
import javax.swing.JButton;
import javax.swing.ImageIcon;
import javax.swing.JScrollPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JList;
import javax.swing.DefaultListModel;
import javax.swing.SwingUtilities;
import javax.swing.JTextField;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class SalesCatalogLayoutTest {
	@Test
	void unknownBarcodeNoticeStaysBelowCodeAndAboveKeypadWithoutMovingInput() throws Exception {
		Locale originalLocale = Locale.getDefault();
		String originalScale = System.getProperty("flatlaf.uiScale");
		javax.swing.LookAndFeel originalTheme = UIManager.getLookAndFeel();
		Method resetScale = com.formdev.flatlaf.util.UIScale.class.getDeclaredMethod("tests_uninitialize");
		resetScale.setAccessible(true);
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					RetailPOSTheme.registerDefaultsSource();
					for (String scale : new String[]{"1", "1.25", "1.5", "2"}) {
						System.setProperty("flatlaf.uiScale", scale);
						resetScale.invoke(null);
						for (boolean dark : new boolean[]{false, true}) {
							UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
							RetailPOSTheme.applyFonts();
							for (String language : new String[]{"en", "es", "ca"}) {
								AppLocal.setLocale(Locale.forLanguageTag(language));
								for (JPanelTicket panel : new JPanelTicket[]{new JPanelTicketSales(),
										new JPanelTicketEdits()}) {
									assertBarcodeNoticeLayout(panel, scale, dark, language);
								}
							}
						}
					}
				} catch (Exception ex) {
					throw new AssertionError(ex);
				}
			});
		} finally {
			if (originalScale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", originalScale);
			resetScale.invoke(null);
			AppLocal.setLocale(originalLocale);
			UIManager.setLookAndFeel(originalTheme);
		}
	}

	private void assertBarcodeNoticeLayout(JPanelTicket panel, String scale, boolean dark, String language)
			throws Exception {
		JPanel code = (JPanel) field(panel, "m_jPanCode");
		JPanel notice = (JPanel) field(panel, "m_jPanScanStatus");
		Container keys = (Container) field(panel, "m_jNumberKeys");
		JLabel status = (JLabel) field(panel, "m_jScanStatus");
		JTextField input = (JTextField) field(panel, "m_jKeyFactory");
		Field unknown = JPanelTicket.class.getDeclaredField("m_bProductImportUnknown");
		unknown.setAccessible(true);
		unknown.set(panel, true);
		Method missing = JPanelTicket.class.getDeclaredMethod("productNotFound", String.class);
		missing.setAccessible(true);
		Method clear = JPanelTicket.class.getDeclaredMethod("stateToZero");
		clear.setAccessible(true);
		for (int height : new int[]{650, 780}) {
			panel.setSize(1024, height);
			clear.invoke(panel);
			layoutTree(panel);
			Rectangle codeBounds = code.getBounds();
			Rectangle keyBounds = keys.getBounds();
			for (String barcode : new String[]{"344444", "1234567890123", "12345678901234"}) {
				missing.invoke(panel, barcode);
				layoutTree(panel);
				assertTrue(status.getText().contains(barcode));
				assertEquals(codeBounds, code.getBounds());
				assertEquals(keyBounds, keys.getBounds(), "Feedback must not move the keypad");
				assertTrue(notice.getY() >= code.getY() + code.getHeight());
				assertTrue(notice.getY() + notice.getHeight() <= keys.getY(),
						"Unknown barcode feedback must appear before the keypad");
				Rectangle visible = SwingUtilities.convertRectangle(status.getParent(), status.getBounds(), panel);
				assertTrue(panel.getBounds().contains(visible));
				for (Container parent = status.getParent(); parent != panel; parent = parent.getParent()) {
					Rectangle within = SwingUtilities.convertRectangle(status.getParent(), status.getBounds(), parent);
					assertTrue(parent.getWidth() > 0 && parent.getHeight() > 0);
					assertTrue(new Rectangle(0, 0, parent.getWidth(), parent.getHeight()).contains(within),
							"An ancestor must not clip the notice");
				}
				View html = (View) status.getClientProperty(BasicHTML.propertyKey);
				Rectangle textArea = new Rectangle(0, 0, status.getWidth(), status.getHeight());
				Rectangle textBounds = new Rectangle();
				SwingUtilities.layoutCompoundLabel(status, status.getFontMetrics(status.getFont()), status.getText(),
						null, status.getVerticalAlignment(), status.getHorizontalAlignment(),
						status.getVerticalTextPosition(), status.getHorizontalTextPosition(), textArea, new Rectangle(),
						textBounds, status.getIconTextGap());
				html.setSize(status.getWidth(), status.getHeight());
				assertTrue(textBounds.y + html.getPreferredSpan(View.Y_AXIS) <= status.getHeight(),
						() -> "The translated notice must fit without clipping: language=" + language + " scale="
								+ scale + " dark=" + dark + " code=" + barcode + " bounds=" + status.getBounds()
								+ " textY=" + textBounds.y + " htmlHeight=" + html.getPreferredSpan(View.Y_AXIS));
			}
			assertFalse(status.isRequestFocusEnabled());
			assertTrue(input.isFocusable());
			Rectangle noticeBounds = notice.getBounds();
			clear.invoke(panel);
			layoutTree(panel);
			assertEquals(" ", status.getText());
			assertEquals(noticeBounds, notice.getBounds());
			assertEquals(keyBounds, keys.getBounds());
			KeyEvent typed = new KeyEvent(input, KeyEvent.KEY_TYPED, System.currentTimeMillis(), 0,
					KeyEvent.VK_UNDEFINED, '7');
			for (java.awt.event.KeyListener listener : input.getKeyListeners())
				listener.keyTyped(typed);
			assertFalse(typed.isConsumed(), "Scanner and keyboard digits must still reach the code field");
			for (Component key : keys.getComponents()) {
				if (key instanceof JButton button && "7".equals(button.getText()))
					button.doClick(0);
			}
			assertEquals("7", input.getText(), "The touch keypad must still type into Code");
			missing.invoke(panel, "344444");
			layoutTree(panel);
			if (panel instanceof JPanelTicketSales) {
				BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(),
						BufferedImage.TYPE_INT_RGB);
				java.awt.Graphics2D graphics = image.createGraphics();
				panel.printAll(graphics);
				graphics.dispose();
				Path output = Path.of("build", "reports", "barcode-notice");
				Files.createDirectories(output);
				ImageIO.write(image, "png",
						output.resolve(language + "-" + (dark ? "dark" : "light") + "-" + scale + "-" + height + ".png")
								.toFile());
			}
		}
	}

	private static void layoutTree(Container parent) {
		parent.doLayout();
		for (Component child : parent.getComponents()) {
			if (child instanceof Container container)
				layoutTree(container);
		}
	}

	@Test
	void compactScreensGiveTheKeypadPriorityOverTheConfiguredCatalogHeight() throws Exception {
		Method catalogHeight = JPanelTicketSales.class.getDeclaredMethod("catalogHeight", int.class, int.class);
		catalogHeight.setAccessible(true);
		assertEquals(245, catalogHeight.invoke(null, 312, 900));
		assertEquals(113, catalogHeight.invoke(null, 312, 768));
		assertEquals(300, catalogHeight.invoke(null, 300, 1080));
	}

	@Test
	@SuppressWarnings("unchecked")
	void subcategoryQueriesPreserveParentIdsForFullBreadcrumbs() throws Exception {
		Session session = new Session("jdbc:derby:memory:catalogPath" + UUID.randomUUID() + ";create=true", null, null);
		try {
			try (Statement sql = session.getConnection().createStatement()) {
				sql.execute(
						"CREATE TABLE CATEGORIES (ID VARCHAR(64), NAME VARCHAR(64), PARENTID VARCHAR(64), IMAGE BLOB)");
				sql.execute("INSERT INTO CATEGORIES VALUES ('root', 'Women', NULL, NULL)");
				sql.execute("INSERT INTO CATEGORIES VALUES ('middle', 'Clothing', 'root', NULL)");
				sql.execute("INSERT INTO CATEGORIES VALUES ('leaf', 'Classic', 'middle', NULL)");
				sql.execute("ALTER TABLE CATEGORIES ADD COLUMN SORT_ORDER INTEGER");
			}
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			assertEquals("root", sales.getSubcategories("root").get(0).getParentID());
			assertEquals("middle", sales.getSubcategories("middle").get(0).getParentID());
			JCatalog catalog = new JCatalog(sales);
			ProductInfoExt product = new ProductInfoExt();
			product.setCategoryID("leaf");
			Method resolve = JCatalog.class.getDeclaredMethod("productCategory", ProductInfoExt.class);
			resolve.setAccessible(true);
			CategoryInfo resolved = (CategoryInfo) resolve.invoke(catalog, product);
			assertEquals("leaf", resolved.getID());
			Map<String, CategoryInfo> categories = (Map<String, CategoryInfo>) catalogField(catalog, "categoriesById");
			assertEquals("middle", categories.get("leaf").getParentID());
			assertEquals("root", categories.get("middle").getParentID());
		} finally {
			session.close();
		}
	}

	@Test
	@SuppressWarnings("unchecked")
	void nestedCategoryBreadcrumbShowsEveryAncestorAndNavigatesBackToEachLevel() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			try {
				JCatalog catalog = new JCatalog(null);
				CategoryInfo root = new CategoryInfo("root", "Women", null);
				CategoryInfo middle = new CategoryInfo("middle", "Clothing", "root", null);
				CategoryInfo leaf = new CategoryInfo("leaf", "Classic", "middle", null);
				Map<String, CategoryInfo> categories = (Map<String, CategoryInfo>) catalogField(catalog,
						"categoriesById");
				for (CategoryInfo category : new CategoryInfo[]{root, middle, leaf}) {
					categories.put(category.getID(), category);
					((Set<String>) catalogField(catalog, "m_categoriesset")).add(category.getID());
					((JPanel) catalogField(catalog, "m_jProducts")).add(new JPanel(), category.getID());
				}
				JList<CategoryInfo> roots = (JList<CategoryInfo>) catalogField(catalog, "m_jListCategories");
				DefaultListModel<CategoryInfo> model = new DefaultListModel<CategoryInfo>();
				model.addElement(root);
				roots.setModel(model);
				roots.setSelectedIndex(0);
				Method open = JCatalog.class.getDeclaredMethod("showSubcategoryPanel", CategoryInfo.class);
				open.setAccessible(true);
				open.invoke(catalog, leaf);
				JPanel trail = (JPanel) catalogField(catalog, "breadcrumbs");
				Component header = ((BorderLayout) catalog.getLayout()).getLayoutComponent(BorderLayout.NORTH);
				assertTrue(header.isVisible());
				assertEquals("Women", ((JButton) trail.getComponent(0)).getText());
				assertEquals("Clothing", ((JButton) trail.getComponent(2)).getText());
				assertEquals("Classic", ((JLabel) trail.getComponent(4)).getText());
				Method detail = JCatalog.class.getDeclaredMethod("showBreadcrumb", CategoryInfo.class, String.class);
				detail.setAccessible(true);
				detail.invoke(catalog, leaf, "Blue shirt");
				assertEquals("Blue shirt", ((JLabel) trail.getComponent(6)).getText());
				((JButton) trail.getComponent(2)).doClick();
				assertEquals(3, trail.getComponentCount());
				assertEquals("Clothing", ((JLabel) trail.getComponent(2)).getText());
				((JButton) trail.getComponent(0)).doClick();
				assertEquals(1, trail.getComponentCount());
				assertEquals("Women", ((JLabel) trail.getComponent(0)).getText());
				assertTrue(((JPanel) catalogField(catalog, "m_jCategories")).isVisible());
				assertFalse(header.isVisible());
				catalog.setSize(900, 312);
				catalog.doLayout();
				assertEquals(0, ((BorderLayout) catalog.getLayout()).getLayoutComponent(BorderLayout.CENTER).getY());
				assertEquals(312,
						((BorderLayout) catalog.getLayout()).getLayoutComponent(BorderLayout.CENTER).getHeight());
				detail.invoke(catalog, root, "Blue shirt");
				assertTrue(header.isVisible());
			} catch (Exception ex) {
				throw new AssertionError(ex);
			}
		});
	}

	private Object catalogField(JCatalog target, String name) throws Exception {
		Field field = JCatalog.class.getDeclaredField(name);
		field.setAccessible(true);
		return field.get(target);
	}

	@Test
	void salesSummaryKeepsACountBesideItsLabelAndAllAmountsOnOneBaseline() throws Exception {
		Locale original = Locale.getDefault();
		try {
			for (Locale locale : new Locale[]{Locale.ENGLISH, new Locale("es"), new Locale("ca")}) {
				AppLocal.setLocale(locale);
				SwingUtilities.invokeAndWait(() -> {
					try {
						JPanelTicketSales sales = new JPanelTicketSales();
						JPanel summary = (JPanel) field(sales, "m_jPanTotals");
						JLabel countLabel = (JLabel) field(sales, "m_jLblProductCount");
						JLabel count = (JLabel) field(sales, "m_jProductCount");
						JLabel taxes = (JLabel) field(sales, "m_jTaxesEuros");
						JLabel subtotal = (JLabel) field(sales, "m_jSubtotalEuros");
						JLabel total = (JLabel) field(sales, "m_jTotalEuros");
						taxes.setText("€ 5,03");
						subtotal.setText("€ 23,97");
						total.setText("€ 29,00");
						summary.setSize(950, summary.getPreferredSize().height);
						summary.doLayout();
						assertEquals(AppLocal.getIntString("label.sales.products") + ":", countLabel.getText());
						assertTrue(count.getX() - (countLabel.getX() + countLabel.getWidth()) <= 4);
						int baseline = count.getY() + count.getBaseline(count.getWidth(), count.getHeight());
						for (JLabel value : new JLabel[]{taxes, subtotal, total}) {
							assertEquals(baseline,
									value.getY() + value.getBaseline(value.getWidth(), value.getHeight()));
						}
						int x = total.getX();
						total.setText("€ 123,45");
						Method resize = JPanelTicket.class.getDeclaredMethod("updateSummaryWidths");
						resize.setAccessible(true);
						resize.invoke(sales);
						summary.doLayout();
						assertEquals(x, total.getX());
						total.setText("€ 123.456.789,99");
						resize.invoke(sales);
						assertTrue(total.getPreferredSize().width >= total.getFontMetrics(total.getFont())
								.stringWidth(total.getText()));
					} catch (Exception ex) {
						throw new AssertionError(ex);
					}
				});
			}
		} finally {
			AppLocal.setLocale(original);
		}
	}

	private Object field(Object target, String name) throws Exception {
		Field field = JPanelTicket.class.getDeclaredField(name);
		field.setAccessible(true);
		return field.get(target);
	}

	@Test
	void productCountExcludesNonProductsAndLongCustomerCaptionsKeepToolbarUsable() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			try {
				JPanelTicketSales sales = new JPanelTicketSales();
				TicketInfo ticket = new TicketInfo();
				TaxInfo tax = new TaxInfo("tax", "Tax", "cat", new Date(0), null, null, 0.0, false, null);
				ticket.addLine(new TicketLineInfo("Shirt", "cat", 2.5, 10, tax));
				ticket.addLine(new TicketLineInfo("Return", "cat", -3, 10, tax));
				TicketLineInfo comment = new TicketLineInfo("Comment", "cat", 4, 0, tax);
				comment.setProperty("product.com", "true");
				ticket.addLine(comment);
				TicketLineInfo discount = new TicketLineInfo("Discount", "cat", 1, -1, tax);
				discount.setProperty("discount.scope", "total");
				ticket.addLine(discount);
				TicketLineInfo redemption = new TicketLineInfo("Redemption", "cat", 1, -1, tax);
				LoyaltyStamps.markRedemption(redemption);
				ticket.addLine(redemption);
				Field current = JPanelTicket.class.getDeclaredField("m_oTicket");
				current.setAccessible(true);
				current.set(sales, ticket);
				Method totals = JPanelTicket.class.getDeclaredMethod("printPartialTotals");
				totals.setAccessible(true);
				totals.invoke(sales);
				assertEquals(Formats.DOUBLE.formatValue(5.5), ((JLabel) field(sales, "m_jProductCount")).getText());
				CustomerInfoExt customer = new CustomerInfoExt("c1");
				customer.setName("Very long customer name ".repeat(10));
				ticket.setCustomer(customer);
				Method updateCustomer = JPanelTicket.class.getDeclaredMethod("updateCustomerButton");
				updateCustomer.setAccessible(true);
				updateCustomer.invoke(sales);
				JButton customerButton = (JButton) field(sales, "btnCustomer");
				assertTrue(customerButton.getPreferredSize().width <= 160);
				assertTrue(customerButton.getText().endsWith("…"));
				assertTrue(customerButton.getToolTipText().contains(customer.getName()));
				Method clear = JPanelTicket.class.getDeclaredMethod("clearSummary");
				clear.setAccessible(true);
				clear.invoke(sales);
				assertEquals("0", ((JLabel) field(sales, "m_jProductCount")).getText());
			} catch (Exception ex) {
				throw new AssertionError(ex);
			}
		});
	}

	@Test
	void compactSubcategoryUsesFullWidthAndLongProductNamesStayInsideTouchTiles() throws Exception {
		Locale original = Locale.getDefault();
		try {
			for (Locale locale : new Locale[]{Locale.ENGLISH, new Locale("es"), new Locale("ca")}) {
				AppLocal.setLocale(locale);
				SwingUtilities.invokeAndWait(() -> {
					try {
						JCatalog catalog = new JCatalog(null);
						Method open = JCatalog.class.getDeclaredMethod("selectIndicatorPanel", String.class);
						open.setAccessible(true);
						open.invoke(catalog, "Clàssics");
						catalog.setSize(900, 312);
						catalog.doLayout();
						BorderLayout layout = (BorderLayout) catalog.getLayout();
						assertFalse(layout.getLayoutComponent(BorderLayout.LINE_START).isVisible());
						Component header = layout.getLayoutComponent(BorderLayout.NORTH);
						assertEquals(900, header.getWidth());
						assertTrue(layout.getLayoutComponent(BorderLayout.CENTER).getHeight() >= 245);
						assertTrue(header.getHeight() >= 48);

						JCatalogTab tab = new JCatalogTab();
						String name = "MUJER — AZUL / 3XL [L766231] MODELO LARGO ".repeat(5);
						tab.addButton(new String[]{name, "29,00 €"}, null, 144, 100, false, e -> {
						});
						JScrollPane scroll = (JScrollPane) tab.getComponent(0);
						Container tiles = (Container) scroll.getViewport().getView();
						JButton tile = (JButton) tiles.getComponent(0);
						assertTrue(tile.getPreferredSize().width >= 144);
						assertTrue(tile.getPreferredSize().height >= 100);
						assertTrue(tile.getText().contains("29,00 €"));
						assertTrue(tile.getText().contains("…"));
						assertTrue(tile.getToolTipText().contains(name));
						tab.addButton(new String[]{name, "29,00 €"},
								new ImageIcon(new BufferedImage(40, 30, BufferedImage.TYPE_INT_ARGB)), 144, 100, false,
								e -> {
								});
						JButton imageTile = (JButton) tiles.getComponent(1);
						assertTrue(imageTile.getText().contains("29,00 €"));
						assertEquals(tile.getPreferredSize(), imageTile.getPreferredSize());
					} catch (Exception ex) {
						throw new AssertionError(ex);
					}
				});
			}
		} finally {
			AppLocal.setLocale(original);
		}
	}
}
