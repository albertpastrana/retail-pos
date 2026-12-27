package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.openbravo.pos.customers.CustomerWhatsApp;
import com.openbravo.pos.customers.DataLogicCustomers;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.AppView;
import com.openbravo.pos.forms.DataLogicSales;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.font.TextAttribute;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.swing.JLabel;
import javax.swing.JButton;
import javax.swing.JTable;
import javax.swing.KeyStroke;
import javax.swing.SortOrder;
import javax.swing.RowSorter;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import org.junit.jupiter.api.Test;

class ReplenishmentCustomerWhatsAppTest {
	@Test
	void receivedOrderContactsUsePickupMessageWhileOtherContactsStayGeneric() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			try {
				Probe panel = fixture();
				List<ReplenishmentEntry> rows = field(panel, "visibleRows", List.class);
				ReplenishmentEntry entry = rows.get(0);
				entry.status = "RECEIVED";
				entry.customerId = "customer";
				JTable table = field(panel, "table", JTable.class);
				int column = table.convertColumnIndexToView(2);
				click(table, 0, column, 0, MouseEvent.BUTTON1);
				assertEquals(List.of("612345678"), panel.pickupPhones);
				assertTrue(panel.opened.isEmpty());
				table.setRowSelectionInterval(0, 0);
				table.getActionMap().get("customerWhatsApp").actionPerformed(null);
				assertEquals(2, panel.pickupPhones.size());
				set(panel, "editingEntry", entry);
				var show = ReplenishmentPanel.class.getDeclaredMethod("showNotification", ReplenishmentEntry.class);
				show.setAccessible(true);
				show.invoke(panel, entry);
				JButton pickup = field(panel, "pickupWhatsApp", JButton.class);
				assertTrue(pickup.isVisible());
				assertFalse(field(panel, "detailCustomerWhatsApp", CustomerWhatsApp.class).isVisible());
				pickup.doClick();
				assertEquals(3, panel.pickupPhones.size());
				entry.status = "ORDERED";
				show.invoke(panel, entry);
				assertFalse(pickup.isVisible());
				assertTrue(field(panel, "detailCustomerWhatsApp", CustomerWhatsApp.class).isVisible());
				click(table, 0, column, 0, MouseEvent.BUTTON1);
				assertEquals(1, panel.opened.size());
			} catch (Exception ex) {
				throw new RuntimeException(ex);
			}
		});
	}

	@Test
	void customerClickUsesClickedRowAfterSortingAndColumnReorderingWithoutChangingSelection() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			try {
				Probe panel = fixture();
				JTable table = field(panel, "table", JTable.class);
				TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>((DefaultTableModel) table.getModel());
				table.setRowSorter(sorter);
				sorter.setSortKeys(List.of(new RowSorter.SortKey(2, SortOrder.DESCENDING)));
				table.moveColumn(table.convertColumnIndexToView(2), 0);
				int selected = table.convertRowIndexToView(1);
				table.setRowSelectionInterval(selected, selected);
				int target = table.convertRowIndexToView(0);
				int column = table.convertColumnIndexToView(2);
				Point point = centre(table, target, column);
				table.dispatchEvent(mouse(table, MouseEvent.MOUSE_MOVED, point, 0, MouseEvent.NOBUTTON));
				assertEquals(Cursor.HAND_CURSOR, table.getCursor().getType());
				assertTrue(table.getToolTipText(mouse(table, MouseEvent.MOUSE_MOVED, point, 0, MouseEvent.NOBUTTON))
						.contains(AppLocal.getIntString("customer.whatsapp.open")));
				click(table, target, column, 0, MouseEvent.BUTTON1);
				assertEquals(List.of(URI.create("https://wa.me/34612345678")), panel.opened);
				assertEquals(selected, table.getSelectedRow());
				assertEquals(1, table.getSelectedRowCount());
				click(table, selected, column, 0, MouseEvent.BUTTON1);
				assertEquals(URI.create("https://wa.me/447700900123"), panel.opened.get(1));
				for (int modelRow : new int[]{2, 3, 4}) {
					int row = table.convertRowIndexToView(modelRow);
					point = centre(table, row, column);
					table.dispatchEvent(mouse(table, MouseEvent.MOUSE_MOVED, point, 0, MouseEvent.NOBUTTON));
					assertEquals(Cursor.DEFAULT_CURSOR, table.getCursor().getType());
					click(table, row, column, 0, MouseEvent.BUTTON1);
				}
				click(table, target, table.convertColumnIndexToView(1), 0, MouseEvent.BUTTON1);
				click(table, target, column, InputEvent.CTRL_DOWN_MASK, MouseEvent.BUTTON1);
				click(table, target, column, 0, MouseEvent.BUTTON3);
				assertEquals(2, panel.opened.size());
				assertEquals(5, table.getRowCount());
				for (Object row : field(panel, "visibleRows", List.class))
					if (row instanceof ReplenishmentEntry entry)
						assertEquals("PENDING", entry.status);
			} catch (Exception exception) {
				throw new RuntimeException(exception);
			}
		});
	}

	@Test
	void keyboardAndLinkAffordanceWorkInBothThemesAndThreeLanguages() throws Exception {
		Locale original = Locale.getDefault();
		javax.swing.LookAndFeel originalTheme = UIManager.getLookAndFeel();
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					RetailPOSTheme.registerDefaultsSource();
					for (boolean dark : new boolean[]{false, true}) {
						UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
						RetailPOSTheme.applyFonts();
						for (String language : new String[]{"en", "es", "ca"}) {
							AppLocal.setLocale(Locale.forLanguageTag(language));
							Probe panel = fixture();
							JTable table = field(panel, "table", JTable.class);
							java.lang.reflect.Method showCustomer = ReplenishmentPanel.class
									.getDeclaredMethod("showDetailCustomer", String.class, String.class);
							showCustomer.setAccessible(true);
							CustomerWhatsApp detailContact = field(panel, "detailCustomerWhatsApp",
									CustomerWhatsApp.class);
							Field link = CustomerWhatsApp.class.getDeclaredField("link");
							link.setAccessible(true);
							for (String phone : new String[]{"612345678", "+44 7700 900123", null, "123"}) {
								showCustomer.invoke(panel, "Test customer", phone);
								assertEquals(CustomerWhatsApp.linkFor(phone), link.get(detailContact));
								assertEquals(CustomerWhatsApp.linkFor(phone) != null, detailContact.isEnabled());
							}
							showCustomer.invoke(panel, "Anna", "612345678");
							JLabel detailPhone = field(panel, "detailCustomerPhone", JLabel.class);
							Container contactRow = detailContact.getParent();
							contactRow.setSize(contactRow.getPreferredSize());
							contactRow.doLayout();
							assertEquals(detailPhone.getParent(), contactRow);
							assertTrue(detailContact.getX() > detailPhone.getX() + detailPhone.getWidth());
							assertTrue(detailContact.getX() + detailContact.getWidth() <= contactRow.getWidth());
							assertEquals(AppLocal.getIntString("customer.whatsapp.open"),
									detailContact.getAccessibleContext().getAccessibleName());
							assertNotNull(detailContact.getIcon());
							assertTrue(detailContact.getText() == null || detailContact.getText().isEmpty());
							int column = table.convertColumnIndexToView(2);
							Component cell = table.prepareRenderer(table.getCellRenderer(0, column), 0, column);
							JLabel name = label((Container) cell, "Anna");
							assertNotNull(name);
							assertEquals(TextAttribute.UNDERLINE_ON,
									name.getFont().getAttributes().get(TextAttribute.UNDERLINE));
							cell = table.prepareRenderer(table.getCellRenderer(2, column), 2, column);
							name = label((Container) cell, "No phone");
							assertFalse(TextAttribute.UNDERLINE_ON
									.equals(name.getFont().getAttributes().get(TextAttribute.UNDERLINE)));
							assertEquals("customerWhatsApp", table.getInputMap().get(KeyStroke.getKeyStroke("alt W")));
							assertEquals("toggleRequest", table.getInputMap().get(KeyStroke.getKeyStroke("SPACE")));
							assertEquals("clearRequests", table.getInputMap().get(KeyStroke.getKeyStroke("ESCAPE")));
							for (int row = 0; row < table.getRowCount(); row++) {
								table.setRowSelectionInterval(row, row);
								table.getActionMap().get("customerWhatsApp").actionPerformed(null);
							}
							assertEquals(List.of(URI.create("https://wa.me/34612345678"),
									URI.create("https://wa.me/447700900123")), panel.opened);
							table.clearSelection();
							table.getActionMap().get("customerWhatsApp").actionPerformed(null);
							assertEquals(2, panel.opened.size());
							// The keyboard action also works when compact layout hides Customer.
							table.removeColumn(table.getColumnModel().getColumn(column));
							table.setRowSelectionInterval(0, 0);
							table.getActionMap().get("customerWhatsApp").actionPerformed(null);
							assertEquals(3, panel.opened.size());
							table.addColumn(field(panel, "customerColumn", javax.swing.table.TableColumn.class));
							table.clearSelection();
							BufferedImage image = new BufferedImage(table.getWidth(), table.getHeight(),
									BufferedImage.TYPE_INT_RGB);
							var graphics = image.createGraphics();
							table.printAll(graphics);
							graphics.dispose();
							Path directory = Path.of("build/reports/replenishment-customer-whatsapp");
							Files.createDirectories(directory);
							ImageIO.write(image, "png", directory.resolve(language + "-" + dark + ".png").toFile());
						}
					}
				} catch (Exception exception) {
					throw new RuntimeException(exception);
				}
			});
		} finally {
			AppLocal.setLocale(original);
			UIManager.setLookAndFeel(originalTheme);
		}
	}

	private static Probe fixture() throws Exception {
		Probe panel = new Probe();
		com.openbravo.pos.forms.AppUser user = new com.openbravo.pos.forms.AppUser("2", "Test seller", null, null, "2",
				null);
		com.openbravo.pos.forms.AppUserView view = (com.openbravo.pos.forms.AppUserView) Proxy.newProxyInstance(
				ReplenishmentCustomerWhatsAppTest.class.getClassLoader(),
				new Class<?>[]{com.openbravo.pos.forms.AppUserView.class},
				(proxy, method, args) -> "getUser".equals(method.getName()) ? user : null);
		AppView app = (AppView) Proxy.newProxyInstance(ReplenishmentCustomerWhatsAppTest.class.getClassLoader(),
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
						throw new com.openbravo.pos.forms.BeanFactoryException();
					}
					return null;
				});
		panel.init(app);
		set(panel, "loading", true); // Isolate contact navigation from database-backed selection loading.
		set(panel, "administrationMode", true);
		@SuppressWarnings("unchecked")
		List<ReplenishmentEntry> rows = field(panel, "visibleRows", List.class);
		DefaultTableModel model = field(panel, "model", DefaultTableModel.class);
		String[][] contacts = {{"Anna", "612345678"}, {"Beth", "+44 7700 900123"}, {"No phone", null},
				{"Invalid", "123"}};
		for (String[] contact : contacts) {
			ReplenishmentEntry entry = new ReplenishmentEntry();
			entry.id = contact[0];
			entry.customerName = contact[0];
			entry.customerPhone = contact[1];
			entry.status = "PENDING";
			rows.add(entry);
			model.addRow(new Object[]{false, "Product", entry.customerName, entry.status, "", ""});
		}
		rows.add(null);
		model.addRow(new Object[]{false, "Group", "", "", "", ""});
		JTable table = field(panel, "table", JTable.class);
		if (table.convertColumnIndexToView(2) < 0)
			table.addColumn(field(panel, "customerColumn", javax.swing.table.TableColumn.class));
		table.setSize(1000, 240);
		table.doLayout();
		return panel;
	}

	private static void click(JTable table, int row, int column, int modifiers, int button) {
		Point point = centre(table, row, column);
		int down = button == MouseEvent.BUTTON1 ? InputEvent.BUTTON1_DOWN_MASK : InputEvent.BUTTON3_DOWN_MASK;
		table.dispatchEvent(mouse(table, MouseEvent.MOUSE_PRESSED, point, modifiers | down, button));
		table.dispatchEvent(mouse(table, MouseEvent.MOUSE_RELEASED, point, modifiers, button));
		table.dispatchEvent(mouse(table, MouseEvent.MOUSE_CLICKED, point, modifiers, button));
	}

	private static Point centre(JTable table, int row, int column) {
		Rectangle cell = table.getCellRect(row, column, true);
		return new Point(cell.x + cell.width / 2, cell.y + cell.height / 2);
	}

	private static MouseEvent mouse(JTable table, int id, Point point, int modifiers, int button) {
		return new MouseEvent(table, id, System.currentTimeMillis(), modifiers, point.x, point.y, 1, false, button);
	}

	private static <T> T field(Object target, String name, Class<T> type) throws Exception {
		Field field = ReplenishmentPanel.class.getDeclaredField(name);
		field.setAccessible(true);
		return type.cast(field.get(target));
	}

	private static void set(Object target, String name, Object value) throws Exception {
		Field field = ReplenishmentPanel.class.getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}

	private static JLabel label(Container parent, String text) {
		for (Component child : parent.getComponents()) {
			if (child instanceof JLabel label && text.equals(label.getText()))
				return label;
			if (child instanceof Container container) {
				JLabel result = label(container, text);
				if (result != null)
					return result;
			}
		}
		return null;
	}

	private static final class Probe extends ReplenishmentPanel {
		private final List<URI> opened = new ArrayList<>();
		private final List<String> pickupPhones = new ArrayList<>();

		@Override
		protected void openPickupWhatsApp(String phone) {
			pickupPhones.add(phone);
		}

		@Override
		protected void openCustomerWhatsApp(String phone) {
			opened.add(CustomerWhatsApp.linkFor(phone));
		}
	}
}
