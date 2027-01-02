package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import java.util.List;

import com.openbravo.data.loader.Session;
import com.openbravo.pos.customers.DataLogicCustomers;
import com.openbravo.pos.inventory.DataLogicReplenishment;
import com.openbravo.pos.inventory.ReplenishmentEntry;
import com.openbravo.pos.inventory.ReplenishmentPanel;
import com.openbravo.pos.inventory.ReplenishmentSupplier;
import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.MouseEvent;
import java.awt.event.WindowEvent;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

class ReplenishmentStatusTest {
	@RegisterExtension
	final ReplenishmentTestResources resources = new ReplenishmentTestResources();

	@Test
	void activeWorkHistoryAndExportsFollowRequestTypeAndUpdatedPeriod() throws Exception {
		String url = "jdbc:derby:memory:replenishmentHistory" + UUID.randomUUID() + ";create=true";
		Session session = resources.openDatabase(url);
		try {
			DataLogicReplenishment data = new DataLogicReplenishment();
			data.init(session);
			ReplenishmentEntry store = entry(null);
			ReplenishmentEntry customer = entry("customer");
			data.add(store);
			data.add(customer);
			assertEquals(2, data.list("", "ALL", "OPEN").size());
			data.updateStatuses(List.of(store.id, customer.id), "ORDERED", "2");
			assertEquals(2, data.list("", "ALL", "OPEN").size());
			data.updateStatuses(List.of(store.id, customer.id), "RECEIVED", "2");
			assertEquals(List.of(customer.id), ids(data.list("", "ALL", "OPEN")));
			assertEquals(List.of(customer.id), ids(data.list("", "ALL", "AWAITING_PICKUP")));
			assertEquals(List.of(store.id), ids(data.list("", "ALL", "HISTORY")));
			assertEquals(0, data.list("", "REPLENISHMENT", "AWAITING_PICKUP").size());
			data.updateStatus(customer.id, "DELIVERED", "2");
			assertTrue(data.list("", "ALL", "OPEN").isEmpty());
			assertTrue(data.list("", "ALL", "AWAITING_PICKUP").isEmpty());
			assertEquals(2, data.list("", "ALL", "HISTORY").size());

			// Old existing rows become history without a migration or status rewrite.
			java.util.Date cutoff = java.util.Date.from(java.time.Instant.parse("2026-12-01T00:00:00Z"));
			try (java.sql.PreparedStatement sql = session.getConnection()
					.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET UPDATED_AT=? WHERE ID=?")) {
				sql.setTimestamp(1, new java.sql.Timestamp(cutoff.getTime() - 1));
				sql.setString(2, store.id);
				sql.executeUpdate();
				sql.setTimestamp(1, new java.sql.Timestamp(cutoff.getTime()));
				sql.setString(2, customer.id);
				sql.executeUpdate();
			}
			assertEquals(List.of(customer.id), ids(data.list("Test item", "ALL", "HISTORY", "ALL", cutoff)));
			assertEquals(List.of(customer.id), ids(data.listForExport("Test item", "ALL", "HISTORY", "ALL", cutoff)));
			assertEquals(List.of(customer.id), ids(data.list("", "ENCARGO", "HISTORY", "NONE", cutoff)));
			assertTrue(data.list("not found", "ALL", "HISTORY", "ALL", cutoff).isEmpty());
			assertEquals(2, data.list("", "ALL", "HISTORY", "ALL", null).size());

			com.openbravo.pos.inventory.ReplenishmentSupplier supplier = new com.openbravo.pos.inventory.ReplenishmentSupplier();
			supplier.name = "History supplier";
			supplier.contactFirstName = "Anna";
			supplier.contactLastName = "Serra";
			data.saveSupplier(supplier);
			try (java.sql.PreparedStatement sql = session.getConnection()
					.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET SUPPLIER_ID=? WHERE ID=?")) {
				sql.setString(1, supplier.id);
				sql.setString(2, customer.id);
				sql.executeUpdate();
			}
			assertEquals(List.of(customer.id), ids(data.list("", "ALL", "HISTORY", supplier.id, cutoff)));
			assertEquals(List.of(customer.id), ids(data.listForExport("", "ALL", "HISTORY", supplier.id, cutoff)));
			assertTrue(data.list("", "ALL", "HISTORY", "NONE", cutoff).isEmpty());
			for (String filter : List.of("OPEN", "PENDING", "ORDERED", "AWAITING_PICKUP", "HISTORY", "ALL")) {
				assertEquals(ids(data.list("", "ALL", filter)).stream().sorted().toList(), data.list("", "ALL", "ALL")
						.stream().filter(e -> e.matchesStatusFilter(filter)).map(e -> e.id).sorted().toList());
			}
			data.updateStatuses(List.of(store.id, customer.id), "PENDING", "2");
			assertEquals(2, data.list("", "ALL", "OPEN").size());
			assertTrue(data.list("", "ALL", "HISTORY").isEmpty());
		} finally {
			resources.close();
		}
	}

	private static List<String> ids(List<ReplenishmentEntry> entries) {
		return entries.stream().map(e -> e.id).toList();
	}

	@Test
	void refreshLoadsOnlyTheVisibleListAndKeepsSupplierCountersIndependent() throws Exception {
		Session session = resources
				.openDatabase("jdbc:derby:memory:countedRefresh" + UUID.randomUUID() + ";create=true");
		int[] listCalls = {0};
		DataLogicReplenishment data = new DataLogicReplenishment() {
			@Override
			public List<ReplenishmentEntry> list(String search, String type, String status, String supplierId,
					java.util.Date since) throws com.openbravo.basic.BasicException {
				listCalls[0]++;
				assertFalse("ALL".equals(status), "An active refresh must not fetch history just to count it");
				return super.list(search, type, status, supplierId, since);
			}
		};
		data.init(session);
		ReplenishmentSupplier supplier = new ReplenishmentSupplier();
		supplier.name = "Counted supplier";
		supplier.contactFirstName = "Ada";
		supplier.contactLastName = "Lovelace";
		data.saveSupplier(supplier);
		ReplenishmentEntry assigned = entry("customer");
		ReplenishmentEntry unassigned = entry(null);
		ReplenishmentEntry history = entry(null);
		data.add(assigned);
		data.add(unassigned);
		data.add(history);
		data.assignSupplier(List.of(assigned.id), supplier.id, "2");
		data.updateStatus(history.id, "RECEIVED", "2");
		AppUser user = new AppUser("2", "Employee", null, null, "2", null);
		user.setAdministrationMode(true);
		AppUserView userView = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{AppUserView.class},
				(proxy, method, args) -> "getUser".equals(method.getName()) ? user : null);
		AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
				(proxy, method, args) -> {
					if ("getAppUserView".equals(method.getName()))
						return userView;
					if ("getBean".equals(method.getName())) {
						if (args[0] == DataLogicReplenishment.class)
							return data;
						if (args[0] == DataLogicSales.class)
							return new DataLogicSales();
						if (args[0] == DataLogicCustomers.class)
							return new DataLogicCustomers();
						throw new BeanFactoryException();
					}
					return null;
				});
		SwingUtilities.invokeAndWait(() -> {
			try {
				ReplenishmentPanel panel = resources.newPanel();
				panel.init(app);
				listCalls[0] = 0;
				panel.activate();
				assertEquals(1, listCalls[0]);
				assertEquals(2, first(panel, JTable.class).getRowCount());
				java.lang.reflect.Field field = ReplenishmentPanel.class.getDeclaredField("supplierFilter");
				field.setAccessible(true);
				javax.swing.JComboBox<?> suppliers = (javax.swing.JComboBox<?>) field.get(panel);
				field = ReplenishmentPanel.class.getDeclaredField("supplierSidebar");
				field.setAccessible(true);
				Container sidebar = (Container) field.get(panel);
				for (int index : new int[]{2, 1, 0}) {
					listCalls[0] = 0;
					suppliers.setSelectedIndex(index);
					assertEquals(1, listCalls[0], "One visible-list query for every supplier change");
					assertTrue(toggle(panel, "Replenishment.Active", index == 0 ? 2 : 1).isSelected());
					assertNotNull(toggle(panel, "Replenishment.History", index == 2 ? 0 : 1));
					List<javax.swing.JLabel> numbers = new java.util.ArrayList<>();
					collectLabels(sidebar, numbers);
					assertEquals(List.of("2", "1", "1"), numbers.stream().map(javax.swing.JLabel::getText).toList(),
							"Supplier counts always cover all suppliers, even when one supplier is selected");
				}
			} catch (Exception ex) {
				throw new AssertionError(ex);
			}
		});
	}

	private static void collectLabels(Container root, List<javax.swing.JLabel> labels) {
		for (Component child : root.getComponents()) {
			if (child instanceof javax.swing.JLabel label)
				labels.add(label);
			else if (child instanceof Container container)
				collectLabels(container, labels);
		}
	}

	@Test
	void checkboxColumnTogglesRowsWithoutModifierKeys() throws Exception {
		String url = "jdbc:derby:memory:replenishmentCheckboxClick" + UUID.randomUUID() + ";create=true";
		Session session = resources.openDatabase(url);
		try {
			DataLogicReplenishment data = new DataLogicReplenishment();
			data.init(session);
			ReplenishmentEntry first = entry(null);
			ReplenishmentEntry second = entry("customer");
			first.productId = "checkbox-product-one";
			second.productId = "checkbox-product-two";
			data.add(first);
			data.add(second);
			AppUser user = new AppUser("user", "Employee", null, null, "2", null);
			user.setAdministrationMode(true);
			AppUserView userView = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class},
					(proxy, method, args) -> "getUser".equals(method.getName()) ? user : null);
			AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> {
						if ("getAppUserView".equals(method.getName()))
							return userView;
						if ("getBean".equals(method.getName())) {
							if (args[0] == DataLogicReplenishment.class)
								return data;
							if (args[0] == DataLogicSales.class)
								return new DataLogicSales();
							if (args[0] == DataLogicCustomers.class)
								return new DataLogicCustomers();
							throw new BeanFactoryException();
						}
						return null;
					});
			SwingUtilities.invokeAndWait(() -> {
				try {
					ReplenishmentPanel panel = resources.newPanel();
					panel.init(app);
					panel.activate();
					JTable table = first(panel, JTable.class);
					table.setSize(800, 200);
					table.doLayout();
					clickCheckbox(table, 0);
					assertEquals(1, table.getSelectedRowCount());
					assertTrue((Boolean) table.getValueAt(0, 0));
					clickCheckbox(table, 0);
					assertEquals(0, table.getSelectedRowCount());
					assertFalse((Boolean) table.getValueAt(0, 0));
					clickCheckbox(table, 0);
					clickCheckbox(table, 1);
					assertEquals(2, table.getSelectedRowCount());
				} catch (Exception e) {
					throw new AssertionError(e);
				}
			});
		} finally {
			resources.close();
		}
	}

	@Test
	void selectionStatusMenuConfirmsTheWholeBatchAndPreservesFieldsAndFilters() throws Exception {
		DataLogicReplenishment data = new DataLogicReplenishment();
		data.init(resources.openDatabase("jdbc:derby:memory:bulkStatusMenu" + UUID.randomUUID() + ";create=true"));
		ReplenishmentSupplier supplier = new ReplenishmentSupplier();
		supplier.name = "Batch supplier";
		supplier.contactFirstName = "Ada";
		supplier.contactLastName = "Lovelace";
		data.saveSupplier(supplier);
		ReplenishmentEntry customer = entry("first-customer");
		customer.note = "Call on arrival";
		customer.manualEan = "12345";
		ReplenishmentEntry store = entry(null);
		store.note = "Shop request";
		data.add(customer);
		data.add(store);
		data.assignSupplier(List.of(customer.id, store.id), supplier.id, "2");
		AppUser user = new AppUser("2", "Employee", null, null, "2", null);
		user.setAdministrationMode(true);
		AppUserView userView = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{AppUserView.class},
				(proxy, method, args) -> "getUser".equals(method.getName()) ? user : null);
		AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
				(proxy, method, args) -> {
					if ("getAppUserView".equals(method.getName()))
						return userView;
					if ("getBean".equals(method.getName())) {
						if (args[0] == DataLogicReplenishment.class)
							return data;
						if (args[0] == DataLogicSales.class)
							return new DataLogicSales();
						if (args[0] == DataLogicCustomers.class)
							return new DataLogicCustomers();
						throw new BeanFactoryException();
					}
					return null;
				});
		SwingUtilities.invokeAndWait(() -> {
			try {
				ReplenishmentPanel panel = resources.newPanel();
				panel.init(app);
				panel.activate();
				JTable table = first(panel, JTable.class);
				toggle(panel, "Replenishment.Pending", 2).doClick();
				table.setRowSelectionInterval(0, 0);
				java.lang.reflect.Field noteField = ReplenishmentPanel.class.getDeclaredField("detailNote");
				noteField.setAccessible(true);
				JTextArea note = (JTextArea) noteField.get(panel);
				String savedNote = note.getText();
				note.setText("Unsaved note");
				table.addRowSelectionInterval(1, 1);
				answerStatusWarning(() -> statusItem(panel, "ORDERED").doClick(), "Replenishment.UnsavedBulkEdits");
				assertEquals(2, data.list("", "ALL", "PENDING").size());
				assertEquals("Unsaved note", note.getText(), "The blocked batch preserves unsaved detail edits");
				note.setText(savedNote);
				table.setRowSelectionInterval(0, 1);
				assertFalse(statusItem(panel, "PENDING").isEnabled());
				assertFalse(statusItem(panel, "DELIVERED").isEnabled());
				assertTrue(statusItem(panel, "ORDERED").isEnabled());
				answerStatusConfirmation(() -> statusItem(panel, "ORDERED").doClick(), 2, "ORDERED", false);
				assertEquals(2, data.list("", "ALL", "PENDING").size());
				assertEquals(2, table.getSelectedRowCount(), "Cancel preserves selection");
				answerStatusConfirmation(() -> statusItem(panel, "ORDERED").doClick(), 2, "ORDERED", true);
				assertEquals(0, table.getRowCount(), "Completed requests leave the active pending filter");
				assertTrue(toggle(panel, "Replenishment.Pending", 0).isSelected());
				toggle(panel, "Replenishment.Ordered", 2).doClick();
				table.setRowSelectionInterval(0, 1);
				assertFalse(statusItem(panel, "ORDERED").isEnabled());
				assertFalse(statusItem(panel, "DELIVERED").isEnabled());
				answerStatusConfirmation(() -> statusItem(panel, "RECEIVED").doClick(), 2, "RECEIVED", true);
				assertTrue(toggle(panel, "Replenishment.Ordered", 0).isSelected());
				assertEquals(2, data.list("", "ALL", "RECEIVED").size());
				ReplenishmentEntry received = data.list("", "ALL", "RECEIVED").stream()
						.filter(e -> customer.id.equals(e.id)).findFirst().orElseThrow();
				assertEquals(customer.customerId, received.customerId);
				assertEquals(customer.note, received.note);
				assertEquals(customer.manualEan, received.manualEan);
				assertEquals(supplier.id, received.supplierId);
				assertEquals(null, received.notifiedAt, "Batch receipt does not send notifications");
				data.updateStatus(store.id, "ORDERED", "2");
				panel.activate();
				toggle(panel, "Replenishment.Active", 2).doClick();
				table.setRowSelectionInterval(0, 1);
				assertTrue(statusItem(panel, "RECEIVED").isEnabled(), "Mixed states can be marked received");
				assertTrue(statusItem(panel, "ORDERED").isEnabled(), "A mixed selection has no single current state");
				assertFalse(statusItem(panel, "DELIVERED").isEnabled());
				answerStatusConfirmation(() -> statusItem(panel, "RECEIVED").doClick(), 2, "RECEIVED", true);
				assertEquals(2, data.list("", "ALL", "RECEIVED").size());
				data.updateDetails(store.id, store.note, "second-customer", "Customer", "2");
				panel.activate();
				toggle(panel, "Replenishment.AwaitingPickup", 2).doClick();
				table.setRowSelectionInterval(0, 1);
				assertTrue(statusItem(panel, "DELIVERED").isEnabled());
				answerStatusConfirmation(() -> statusItem(panel, "DELIVERED").doClick(), 2, "DELIVERED", true);
				assertEquals(2, data.list("", "ALL", "DELIVERED").size());
				assertTrue(toggle(panel, "Replenishment.AwaitingPickup", 0).isSelected());
				assertEquals(0, table.getRowCount());
				user.setAdministrationMode(false);
				panel.activate();
				assertFalse(statusItem(panel, "PENDING").isEnabled(), "Bulk actions are not available in sales");
			} catch (Exception ex) {
				throw new AssertionError(ex);
			}
		});
	}

	private static JMenuItem statusItem(ReplenishmentPanel panel, String status) {
		try {
			Method createMenu = ReplenishmentPanel.class.getDeclaredMethod("createSelectionStatusMenu");
			createMenu.setAccessible(true);
			JPopupMenu menu = (JPopupMenu) createMenu.invoke(panel);
			for (Component component : menu.getComponents())
				if (("replenishment.selectionStatus." + status).equals(component.getName()))
					return (JMenuItem) component;
			throw new AssertionError("Missing status " + status);
		} catch (ReflectiveOperationException ex) {
			throw new AssertionError(ex);
		}
	}

	private static JToggleButton toggle(Container root, String key, int count) {
		String text = AppLocal.getIntString(key) + " (" + count + ")";
		return (JToggleButton) findButton(root, text);
	}

	private static javax.swing.AbstractButton findButton(Container root, String text) {
		for (Component child : root.getComponents()) {
			if (child instanceof javax.swing.AbstractButton button && text.equals(button.getText()))
				return button;
			if (child instanceof Container container) {
				javax.swing.AbstractButton found = findButton(container, text);
				if (found != null)
					return found;
			}
		}
		return null;
	}

	static void answerStatusConfirmation(Runnable action, int count, String status, boolean confirm) {
		String statusKey = switch (status) {
			case "PENDING" -> "Replenishment.FormPending";
			case "ORDERED" -> "Replenishment.FormOrdered";
			case "RECEIVED" -> "Replenishment.FormReceived";
			default -> "Replenishment.FormDelivered";
		};
		answerStatusDialog(action, String.format(AppLocal.getIntString("Replenishment.ConfirmBulkStatus"), count,
				AppLocal.getIntString(statusKey)), confirm, true);
	}

	private static void answerStatusWarning(Runnable action, String messageKey) {
		answerStatusDialog(action, AppLocal.getIntString(messageKey), false, false);
	}

	private static void answerStatusDialog(Runnable action, String message, boolean confirm, boolean confirmation) {
		AtomicReference<Throwable> failure = new AtomicReference<>();
		java.util.concurrent.atomic.AtomicBoolean answered = new java.util.concurrent.atomic.AtomicBoolean();
		AWTEventListener listener = event -> {
			if (event.getID() != WindowEvent.WINDOW_OPENED
					|| !(((WindowEvent) event).getWindow() instanceof JDialog dialog))
				return;
			try {
				JOptionPane pane = first(dialog, JOptionPane.class);
				assertEquals(message, pane.getMessage());
				if (confirmation) {
					assertEquals(AppLocal.getIntString("Replenishment.ChangeStatus"), dialog.getTitle());
					assertEquals(AppLocal.getIntString("Button.Cancel"),
							dialog.getRootPane().getDefaultButton().getText(), "Enter defaults to Cancel");
					assertNotNull(dialog.getRootPane().getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW)
							.get(javax.swing.KeyStroke.getKeyStroke("ESCAPE")));
					for (String key : new String[]{"Button.Cancel", "Replenishment.ChangeStatus"}) {
						javax.swing.AbstractButton button = findButton(dialog, AppLocal.getIntString(key));
						assertTrue(button.getWidth() >= button.getFontMetrics(button.getFont())
								.stringWidth(button.getText()) + button.getInsets().left + button.getInsets().right);
					}
				}
				answered.set(true);
				if (confirmation)
					((JButton) findButton(dialog,
							AppLocal.getIntString(confirm ? "Replenishment.ChangeStatus" : "Button.Cancel"))).doClick();
			} catch (Throwable ex) {
				failure.set(ex);
			} finally {
				dialog.dispose();
			}
		};
		Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.WINDOW_EVENT_MASK);
		try {
			action.run();
		} finally {
			Toolkit.getDefaultToolkit().removeAWTEventListener(listener);
		}
		if (failure.get() != null)
			throw new AssertionError(failure.get());
		assertTrue(answered.get(), "The status change requires confirmation");
	}

	@Test
	void bulkStatusIsAtomicAndRespectsDeliveryRules() throws Exception {
		String url = "jdbc:derby:memory:replenishmentBulk" + UUID.randomUUID() + ";create=true";
		Session session = resources.openDatabase(url);
		try {
			DataLogicReplenishment data = new DataLogicReplenishment();
			data.init(session);
			ReplenishmentEntry first = entry("customer");
			ReplenishmentEntry second = entry(null);
			first.productId = "bulk-product-one";
			second.productId = "bulk-product-two";
			data.add(first);
			data.add(second);
			data.updateStatuses(List.of(first.id, second.id), "ORDERED", "user");
			assertEquals(2, data.list("", "ALL", "ORDERED").size());
			data.updateStatuses(List.of(first.id, second.id), "RECEIVED", "user");
			assertEquals(2, data.list("", "ALL", "RECEIVED").size());
			assertThrows(com.openbravo.basic.BasicException.class,
					() -> data.updateStatuses(List.of(first.id, second.id), "DELIVERED", "user"));
			assertEquals(2, data.list("", "ALL", "RECEIVED").size(), "the first delivery must roll back");
			assertThrows(com.openbravo.basic.BasicException.class,
					() -> data.updateStatuses(List.of(first.id, "missing-id"), "PENDING", "user"));
			assertEquals(2, data.list("", "ALL", "RECEIVED").size());
			data.updateStatuses(List.of(first.id), "DELIVERED", "user");
			data.updateStatuses(List.of(first.id, second.id), "RECEIVED", "user");
			assertEquals(2, data.list("", "ALL", "RECEIVED").size(), "mixed statuses can be marked received");
			assertThrows(com.openbravo.basic.BasicException.class,
					() -> data.deleteAll(List.of(first.id, "missing-id")));
			assertEquals(2, data.list("", "ALL", "ALL").size(), "delete must roll back");
			data.deleteAll(List.of(first.id, second.id));
			assertEquals(0, data.list("", "ALL", "ALL").size());
		} finally {
			resources.close();
		}
	}
	@Test
	void refreshingSelectedRequestKeepsUnsavedNote() throws Exception {
		String url = "jdbc:derby:memory:replenishmentRefresh" + UUID.randomUUID() + ";create=true";
		Session session = resources.openDatabase(url);
		try {
			DataLogicReplenishment data = new DataLogicReplenishment();
			data.init(session);
			ReplenishmentEntry request = entry(null);
			data.add(request);
			AppUser user = new AppUser("user", "Employee", null, null, "2", null);
			user.setAdministrationMode(true);
			AppUserView userView = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class},
					(proxy, method, args) -> "getUser".equals(method.getName()) ? user : null);
			AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> {
						if ("getAppUserView".equals(method.getName()))
							return userView;
						if ("getBean".equals(method.getName())) {
							if (args[0] == DataLogicReplenishment.class)
								return data;
							if (args[0] == DataLogicSales.class)
								return new DataLogicSales();
							if (args[0] == DataLogicCustomers.class)
								return new DataLogicCustomers();
							throw new BeanFactoryException();
						}
						return null;
					});
			SwingUtilities.invokeAndWait(() -> {
				try {
					ReplenishmentPanel panel = resources.newPanel();
					panel.init(app);
					panel.activate();
					JTable table = first(panel, JTable.class);
					table.setRowSelectionInterval(0, 0);
					JTextArea note = editableArea(panel);
					note.setText("Keep this note");
					JTextField search = first(panel, JTextField.class);
					search.setText("Test item");
					search.postActionEvent();
					assertEquals(0, table.getSelectedRow());
					assertEquals("Keep this note", note.getText());
				} catch (Exception e) {
					throw new AssertionError(e);
				}
			});
		} finally {
			resources.close();
		}
	}
	private static <T extends Component> T first(Container root, Class<T> type) {
		for (Component child : root.getComponents()) {
			if (type.isInstance(child))
				return type.cast(child);
			if (child instanceof Container) {
				T match = first((Container) child, type);
				if (match != null)
					return match;
			}
		}
		return null;
	}
	private static void clickCheckbox(JTable table, int row) {
		java.awt.Rectangle cell = table.getCellRect(row, 0, true);
		long when = System.currentTimeMillis();
		table.dispatchEvent(new MouseEvent(table, MouseEvent.MOUSE_PRESSED, when, 0, cell.x + cell.width / 2,
				cell.y + cell.height / 2, 1, false, MouseEvent.BUTTON1));
		table.dispatchEvent(new MouseEvent(table, MouseEvent.MOUSE_RELEASED, when, 0, cell.x + cell.width / 2,
				cell.y + cell.height / 2, 1, false, MouseEvent.BUTTON1));
	}
	private static JTextArea editableArea(Container root) {
		for (Component child : root.getComponents()) {
			if (child instanceof JTextArea && ((JTextArea) child).isEditable())
				return (JTextArea) child;
			if (child instanceof Container) {
				JTextArea match = editableArea((Container) child);
				if (match != null)
					return match;
			}
		}
		return null;
	}
	@Test
	void onlyCustomerOrdersCanBeDelivered() throws Exception {
		String url = "jdbc:derby:memory:replenishmentStatus" + UUID.randomUUID() + ";create=true";
		DataLogicReplenishment data = new DataLogicReplenishment();
		data.init(resources.openDatabase(url));

		ReplenishmentEntry replenishment = entry(null);
		data.add(replenishment);
		data.updateStatus(replenishment.id, "RECEIVED", "user");
		java.util.Date receivedAt = data.list("", "ALL", "RECEIVED").get(0).receivedAt;
		assertNotNull(receivedAt);
		assertThrows(com.openbravo.basic.BasicException.class,
				() -> data.updateStatus(replenishment.id, "DELIVERED", "user"));

		replenishment.updatedAt = data.list("", "ALL", "RECEIVED").get(0).updatedAt;
		replenishment.customerId = "customer-1";
		replenishment.customerName = "Customer";
		replenishment.status = "RECEIVED";
		data.update(replenishment, "user", "RECEIVED");
		data.updateStatus(replenishment.id, "DELIVERED", "user");
		assertEquals("DELIVERED", data.list("", "ALL", "DELIVERED").get(0).status);
		assertEquals(receivedAt, data.list("", "ALL", "DELIVERED").get(0).receivedAt);
		assertThrows(com.openbravo.basic.BasicException.class,
				() -> data.updateDetails(replenishment.id, "new note", null, null, "user"));
		assertEquals("customer-1", data.list("", "ALL", "DELIVERED").get(0).customerId);
		assertEquals(0, data.list("", "ENCARGO", "OPEN").size());
		data.updateStatus(replenishment.id, "PENDING", "user");
		ReplenishmentEntry reopened = data.list("", "ENCARGO", "OPEN").get(0);
		assertEquals("PENDING", reopened.status);
		assertEquals(null, reopened.receivedAt);
	}

	@Test
	void storeReplenishmentAndCustomerOrderCanShareAProduct() throws Exception {
		String url = "jdbc:derby:memory:replenishmentTypes" + UUID.randomUUID() + ";create=true";
		Session session = resources.openDatabase(url);
		try {
			DataLogicReplenishment data = new DataLogicReplenishment();
			data.init(session);
			ReplenishmentEntry store = entry(null);
			store.productId = "shared-product";
			data.add(store);

			ReplenishmentEntry order = entry("customer-1");
			order.productId = "shared-product";
			data.add(order);

			assertEquals(2, data.list("", "ALL", "PENDING").size());
			assertEquals(1, data.list("", "REPLENISHMENT", "PENDING").size());
			assertEquals(1, data.list("", "ENCARGO", "PENDING").size());

			ReplenishmentEntry secondOrder = entry("customer-2");
			secondOrder.productId = "shared-product";
			data.add(secondOrder);
			assertEquals(3, data.list("", "ALL", "PENDING").size());
			assertEquals(2, data.list("", "ENCARGO", "PENDING").size());
			ReplenishmentEntry duplicateStore = entry(null);
			duplicateStore.productId = "shared-product";
			com.openbravo.basic.BasicException duplicate = assertThrows(com.openbravo.basic.BasicException.class,
					() -> data.add(duplicateStore));
			assertEquals("REPLENISHMENT_STORE_ALREADY_EXISTS", duplicate.getMessage());
			assertEquals(3, data.list("", "ALL", "PENDING").size());
		} finally {
			resources.close();
		}
	}

	@Test
	void editingSavedRequestPreservesProductAndStatusAndResolvesCreatorName() throws Exception {
		String url = "jdbc:derby:memory:replenishmentEdit" + UUID.randomUUID() + ";create=true";
		DataLogicReplenishment data = new DataLogicReplenishment();
		data.init(resources.openDatabase(url));
		ReplenishmentEntry request = entry(null);
		request.createdBy = "2";
		request.manualEan = "12345";
		data.add(request);
		data.updateStatus(request.id, "RECEIVED", "2");
		java.util.Date receivedAt = data.list("", "ALL", "RECEIVED").get(0).receivedAt;
		data.updateDetails(request.id, "Call on arrival", "customer-2", "Maria", "2");
		ReplenishmentEntry saved = data.list("", "ALL", "RECEIVED").get(0);
		assertEquals("12345", saved.manualEan);
		assertEquals("Test item", saved.manualDescription);
		assertEquals("RECEIVED", saved.status);
		assertEquals("Maria", saved.customerName);
		assertEquals("Call on arrival", saved.note);
		assertEquals(receivedAt, saved.receivedAt);
		assertEquals("Employee", saved.creatorName);
	}

	@Test
	void formSavesCustomerNoteAndStatusTogetherWithoutChangingProduct() throws Exception {
		String url = "jdbc:derby:memory:replenishmentForm" + UUID.randomUUID() + ";create=true";
		DataLogicReplenishment data = new DataLogicReplenishment();
		data.init(resources.openDatabase(url));
		ReplenishmentEntry order = entry(null);
		order.manualEan = "56789";
		data.add(order);
		assertThrows(com.openbravo.basic.BasicException.class,
				() -> data.updateDetailsAndStatus(order.id, "Too early", "customer", "Anna", "DELIVERED", "user"));
		assertEquals("PENDING", data.list("", "ALL", "ALL").get(0).status);
		assertEquals(null, data.list("", "ALL", "ALL").get(0).note);
		data.updateStatus(order.id, "RECEIVED", "user");
		data.updateDetailsAndStatus(order.id, "Collect at counter", "customer", "Anna", "DELIVERED", "user");
		ReplenishmentEntry delivered = data.list("", "ALL", "DELIVERED").get(0);
		assertEquals("56789", delivered.manualEan);
		assertEquals("Test item", delivered.manualDescription);
		assertEquals("Collect at counter", delivered.note);
		assertEquals("Anna", delivered.customerName);
		data.updateDetailsAndStatus(order.id, "Reopened", null, null, "PENDING", "user");
		assertEquals(null, data.list("", "ALL", "PENDING").get(0).customerId);
	}

	private ReplenishmentEntry entry(String customerId) {
		ReplenishmentEntry entry = new ReplenishmentEntry();
		entry.manualDescription = "Test item";
		entry.customerId = customerId;
		entry.customerName = customerId == null ? null : "Customer";
		entry.createdBy = "user";
		return entry;
	}
}
