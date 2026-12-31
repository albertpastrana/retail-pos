package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.customers.DataLogicCustomers;
import com.openbravo.pos.inventory.DataLogicReplenishment;
import com.openbravo.pos.inventory.ReplenishmentEntry;
import com.openbravo.pos.inventory.ReplenishmentPanel;
import com.openbravo.pos.theme.RetailPOSTheme;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

class ReplenishmentModesLayoutTest {
	@RegisterExtension
	final ReplenishmentTestResources resources = new ReplenishmentTestResources();

	@Test
	void sharingDetailsStayOptInAcrossChannelsScopesLocalesAndThemes() throws Exception {
		org.junit.jupiter.api.Assumptions.assumeFalse(java.awt.GraphicsEnvironment.isHeadless());
		Session session = resources
				.openDatabase("jdbc:derby:memory:replenishmentShareDetails" + UUID.randomUUID() + ";create=true");
		DataLogicReplenishment data = new DataLogicReplenishment();
		data.init(session);
		for (String name : new String[]{"First item", "Second item"}) {
			ReplenishmentEntry entry = new ReplenishmentEntry();
			entry.manualDescription = name;
			entry.createdBy = "2";
			entry.customerId = "customer";
			entry.customerName = "Maria Ferrer";
			entry.note = "Blau clar";
			data.add(entry);
		}
		AppUser user = new AppUser("2", "Marta", null, null, AppUser.ROLE_SELLER, null);
		user.setAdministrationMode(true);
		AppUserView view = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{AppUserView.class},
				(proxy, method, args) -> "getUser".equals(method.getName()) ? user : null);
		AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
				(proxy, method, args) -> {
					if ("getAppUserView".equals(method.getName()))
						return view;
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
		Locale originalLocale = Locale.getDefault();
		javax.swing.LookAndFeel originalTheme = UIManager.getLookAndFeel();
		String originalScale = System.getProperty("flatlaf.uiScale");
		Method resetScale = com.formdev.flatlaf.util.UIScale.class.getDeclaredMethod("tests_uninitialize");
		resetScale.setAccessible(true);
		try {
			RetailPOSTheme.registerDefaultsSource();
			for (String scale : new String[]{"1.0", "1.25", "1.5", "2.0"}) {
				System.setProperty("flatlaf.uiScale", scale);
				resetScale.invoke(null);
				for (javax.swing.LookAndFeel theme : new javax.swing.LookAndFeel[]{new FlatLightLaf(),
						new FlatDarkLaf()}) {
					UIManager.setLookAndFeel(theme);
					RetailPOSTheme.applyFonts();
					for (Locale locale : new Locale[]{Locale.ENGLISH, new Locale("es"), new Locale("ca")}) {
						AppLocal.setLocale(locale);
						SwingUtilities.invokeAndWait(() -> {
							try {
								ReplenishmentPanel panel = resources.newPanel();
								panel.init(app);
								panel.activate();
								JTable table = field(panel, "table", JTable.class);
								table.setRowSelectionInterval(0, 0);
								Method create = ReplenishmentPanel.class.getDeclaredMethod("createSendDialog",
										String.class);
								create.setAccessible(true);
								javax.swing.JDialog dialog = (javax.swing.JDialog) create.invoke(panel, "PRINT");
								try {
									layout(dialog);
									java.util.List<Component> components = new java.util.ArrayList<>();
									collectShareComponents(dialog, components);
									javax.swing.JCheckBox notes = components.stream()
											.filter(c -> c instanceof javax.swing.JCheckBox box && box.getText()
													.equals(AppLocal.getIntString("Replenishment.IncludeNotes")))
											.map(c -> (javax.swing.JCheckBox) c).findFirst().orElseThrow();
									javax.swing.JCheckBox customer = components.stream()
											.filter(c -> c instanceof javax.swing.JCheckBox box && box.getText()
													.equals(AppLocal.getIntString("Replenishment.IncludeCustomerName")))
											.map(c -> (javax.swing.JCheckBox) c).findFirst().orElseThrow();
									javax.swing.JTextArea preview = components.stream()
											.filter(c -> c instanceof javax.swing.JTextArea)
											.map(c -> (javax.swing.JTextArea) c).findFirst().orElseThrow();
									assertFalse(notes.isSelected());
									assertFalse(customer.isSelected());
									assertFalse(preview.getText().contains("Maria Ferrer"));
									assertFalse(preview.getText().contains("Blau clar"));
									notes.doClick();
									assertTrue(preview.getText().contains("Blau clar"));
									assertFalse(preview.getText().contains("Maria Ferrer"));
									customer.doClick();
									assertTrue(preview.getText().contains("Maria Ferrer"));
									assertTrue(preview.isEditable());
									assertFalse(
											preview.getText().contains("First item")
													&& preview.getText().contains("Second item"),
											"Selection limits the export");
									for (String key : new String[]{"Replenishment.TextFile",
											"Replenishment.WhatsAppChannel", "Replenishment.Print"}) {
										components.stream()
												.filter(c -> c instanceof javax.swing.JToggleButton button
														&& button.getText().equals(AppLocal.getIntString(key)))
												.map(c -> (javax.swing.JToggleButton) c).findFirst().orElseThrow()
												.doClick();
										assertTrue(preview.getText().contains("Maria Ferrer"));
										assertTrue(preview.getText().contains("Blau clar"));
									}
									components.stream()
											.filter(c -> c instanceof javax.swing.JToggleButton button && button
													.getText()
													.equals(String.format(
															AppLocal.getIntString("Replenishment.AllVisible"), 2)))
											.map(c -> (javax.swing.JToggleButton) c).findFirst().orElseThrow()
											.doClick();
									assertTrue(preview.getText().contains("First item"));
									assertTrue(preview.getText().contains("Second item"));
									notes.doClick();
									assertFalse(preview.getText().contains("Blau clar"));
									assertTrue(preview.getText().contains("Maria Ferrer"));
									customer.doClick();
									assertFalse(preview.getText().contains("Maria Ferrer"));
									notes.doClick();
									customer.doClick();
									for (javax.swing.JCheckBox box : new javax.swing.JCheckBox[]{notes, customer}) {
										assertTrue(box.isFocusable());
										assertTrue(box.getHeight() >= com.formdev.flatlaf.util.UIScale.scale(48));
										assertTrue(box.getWidth() >= box.getPreferredSize().width, box.getText());
										assertTrue(box.getInputMap(javax.swing.JComponent.WHEN_FOCUSED)
												.get(javax.swing.KeyStroke.getKeyStroke("pressed SPACE")) != null);
									}
									for (int width : new int[]{dialog.getWidth(), dialog.getWidth() + 120}) {
										dialog.setSize(width, dialog.getHeight());
										layout(dialog);
										BufferedImage image = new BufferedImage(width, dialog.getHeight(),
												BufferedImage.TYPE_INT_RGB);
										java.awt.Graphics2D graphics = image.createGraphics();
										dialog.getContentPane().printAll(graphics);
										graphics.dispose();
										Path output = Path.of("build", "reports", "replenishment-screenshots", "share-"
												+ theme.getName() + "-" + locale + "-" + scale + "-" + width + ".png");
										Files.createDirectories(output.getParent());
										ImageIO.write(image, "png", output.toFile());
									}
								} finally {
									dialog.dispose();
								}
								javax.swing.JDialog reopened = (javax.swing.JDialog) create.invoke(panel, "TEXT");
								try {
									java.util.List<Component> components = new java.util.ArrayList<>();
									collectShareComponents(reopened, components);
									assertTrue(components.stream().filter(c -> c instanceof javax.swing.JCheckBox)
											.noneMatch(c -> ((javax.swing.JCheckBox) c).isSelected()));
								} finally {
									reopened.dispose();
								}
							} catch (Exception failure) {
								throw new AssertionError(failure);
							}
						});
					}
				}
			}
		} finally {
			if (originalScale == null)
				System.clearProperty("flatlaf.uiScale");
			else
				System.setProperty("flatlaf.uiScale", originalScale);
			resetScale.invoke(null);
			AppLocal.setLocale(originalLocale);
			UIManager.setLookAndFeel(originalTheme);
			RetailPOSTheme.applyFonts();
		}
	}

	private static void collectShareComponents(Container parent, java.util.List<Component> components) {
		for (Component child : parent.getComponents()) {
			components.add(child);
			if (child instanceof Container container)
				collectShareComponents(container, components);
		}
	}

	@Test
	void cleanupReleasesTimersWindowsAndMemoryDatabaseEvenWhenTestFails() throws Exception {
		String url = "jdbc:derby:memory:replenishmentCleanup" + UUID.randomUUID() + ";create=true";
		resources.openDatabase(url);
		javax.swing.Timer timer = new javax.swing.Timer(60_000, event -> {
		});
		javax.swing.JDialog[] dialog = new javax.swing.JDialog[1];
		SwingUtilities.invokeAndWait(() -> {
			try {
				ReplenishmentPanel panel = resources.newPanel();
				Field timerField = ReplenishmentPanel.class.getDeclaredField("filterTimer");
				timerField.setAccessible(true);
				timerField.set(panel, timer);
				timer.start();
				if (!java.awt.GraphicsEnvironment.isHeadless()) {
					dialog[0] = new javax.swing.JDialog();
					dialog[0].pack();
					assertTrue(dialog[0].isDisplayable());
				}
			} catch (Exception failure) {
				throw new AssertionError(failure);
			}
		});
		assertTrue(timer.isRunning());
		assertThrows(IllegalStateException.class, () -> {
			try {
				throw new IllegalStateException("Simulated assertion/setup failure");
			} finally {
				resources.close();
			}
		});
		assertFalse(timer.isRunning());
		SwingUtilities.invokeAndWait(() -> {
			if (dialog[0] != null)
				assertFalse(dialog[0].isDisplayable());
		});
		java.sql.SQLException dropped = assertThrows(java.sql.SQLException.class,
				() -> java.sql.DriverManager.getConnection(url.replace(";create=true", "")));
		assertEquals("XJ004", dropped.getSQLState(), "Closing the fixture actually drops its memory DB");
		resources.close(); // Cleanup is safe when both a finally block and JUnit call it.
		assertThrows(IllegalArgumentException.class,
				() -> resources.openDatabase("jdbc:derby:do-not-touch;create=true"));
	}

	@Test
	void activePickupAndHistoryFiltersMatchCountsAcrossModesLocalesAndThemes() throws Exception {
		String url = "jdbc:derby:memory:replenishmentHistoryUI" + UUID.randomUUID() + ";create=true";
		Session session = resources.openDatabase(url);
		Locale originalLocale = Locale.getDefault();
		javax.swing.LookAndFeel originalTheme = UIManager.getLookAndFeel();
		try {
			DataLogicReplenishment data = new DataLogicReplenishment();
			data.init(session);
			for (String name : new String[]{"Old store", "Recent store", "Pickup customer", "Pending store"}) {
				ReplenishmentEntry entry = new ReplenishmentEntry();
				entry.manualDescription = name;
				entry.createdBy = "2";
				if (name.startsWith("Pickup")) {
					entry.customerId = "customer";
					entry.customerName = "Montserrat Ferrer";
				}
				data.add(entry);
				if (!name.startsWith("Pending"))
					data.updateStatus(entry.id, "RECEIVED", "2");
				if (name.startsWith("Old")) {
					try (java.sql.PreparedStatement sql = session.getConnection()
							.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET UPDATED_AT=? WHERE ID=?")) {
						sql.setTimestamp(1, java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().minusDays(400)));
						sql.setString(2, entry.id);
						sql.executeUpdate();
					}
				}
			}
			AppUser user = new AppUser("2", "Marta", null, null, AppUser.ROLE_SELLER, null);
			AppUserView view = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class},
					(proxy, method, args) -> "getUser".equals(method.getName()) ? user : null);
			AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> {
						if ("getAppUserView".equals(method.getName()))
							return view;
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
			Path screenshots = Path.of("build", "reports", "replenishment-screenshots");
			Files.createDirectories(screenshots);
			RetailPOSTheme.registerDefaultsSource();
			for (javax.swing.LookAndFeel theme : new javax.swing.LookAndFeel[]{new FlatLightLaf(), new FlatDarkLaf()}) {
				UIManager.setLookAndFeel(theme);
				RetailPOSTheme.applyFonts();
				for (Locale locale : new Locale[]{Locale.ENGLISH, new Locale("es"), new Locale("ca")}) {
					AppLocal.setLocale(locale);
					for (boolean admin : new boolean[]{false, true}) {
						user.setAdministrationMode(admin);
						SwingUtilities.invokeAndWait(() -> {
							try {
								ReplenishmentPanel panel = resources.newPanel();
								panel.init(app);
								panel.activate();
								JTable table = field(panel, "table", JTable.class);
								java.util.Map<String, javax.swing.JToggleButton> statuses = field(panel,
										"statusButtons", java.util.Map.class);
								assertTrue(statuses.get("OPEN").isSelected());
								assertEquals(2, table.getRowCount());
								assertTrue(table.convertColumnIndexToView(3) >= 0);
								panel.showQueue("ENCARGO");
								assertEquals(1, table.getRowCount(), "Landing customer queue includes awaiting pickup");
								statuses.get("AWAITING_PICKUP").doClick();
								assertEquals(1, table.getRowCount());
								assertFalse(field(panel, "historyFilters", JPanel.class).isVisible());
								statuses.get("HISTORY").doClick();
								assertEquals(2, table.getRowCount());
								assertTrue(table.convertColumnIndexToView(3) >= 0);
								JComboBox<?> period = field(panel, "historyPeriod", JComboBox.class);
								for (int index : new int[]{1, 2, 3}) {
									period.setSelectedIndex(index);
									assertEquals(1, table.getRowCount());
									assertTrue(statuses.get("HISTORY").getText().endsWith("(1)"));
								}
								assertTrue(period.isFocusable());
								assertTrue(period.getAccessibleContext().getAccessibleName().length() > 0);
								for (int width : new int[]{980, 1200}) {
									panel.setSize(width, 750);
									for (int pass = 0; pass < 5; pass++)
										layout(panel);
									assertTrue(period.getHeight() >= com.formdev.flatlaf.util.UIScale.scale(44));
									assertTrue(period.getWidth() >= period.getPreferredSize().width);
									Container segments = field(panel, "statusToggles", JPanel.class);
									for (Component child : segments.getComponents()) {
										javax.swing.JToggleButton toggle = (javax.swing.JToggleButton) child;
										int needed = toggle.getFontMetrics(toggle.getFont()).stringWidth(
												toggle.getText()) + toggle.getInsets().left + toggle.getInsets().right;
										assertTrue(toggle.getWidth() >= needed, toggle.getText());
										assertTrue(toggle.isFocusable());
										if (toggle.isSelected())
											assertTrue(
													((javax.swing.JViewport) segments.getParent()).getViewRect()
															.contains(toggle.getBounds()),
													"Selected history tab stays visible");
									}
									capture(panel, screenshots, admin ? "history-admin" : "history-sales", theme,
											locale, width);
								}
								javax.swing.JTextField search = field(panel, "search", javax.swing.JTextField.class);
								search.setText("Old store");
								search.postActionEvent();
								assertEquals(0, table.getRowCount());
								period.setSelectedIndex(0);
								assertEquals(1, table.getRowCount(), "Old entries remain searchable with all dates");
								statuses.get("OPEN").doClick();
								assertEquals("Old store", search.getText(),
										"Switching views preserves the visible search");
								assertEquals(0, table.getRowCount());
								assertFalse(field(panel, "historyFilters", JPanel.class).isVisible());
								for (String queue : new String[]{"RECEIVED", "DELIVERED", "ALL", "ENCARGO"}) {
									panel.showQueue(queue);
									int expected = "DELIVERED".equals(queue) ? 1 : 0;
									assertEquals("Old store", search.getText());
									assertEquals(expected, table.getRowCount(), "Queue keeps text filter: " + queue);
									assertEquals("Old store", field(panel, "displayedSearch", String.class));
									assertTrue(statuses.get("HISTORY").getText()
											.endsWith("ENCARGO".equals(queue) ? "(0)" : "(1)"));
									assertTrue(statuses.get("AWAITING_PICKUP").getText().endsWith("(0)"));
								}
								panel.activate();
								assertEquals(2, table.getRowCount(), "Returning defaults to active work");
							} catch (Exception failure) {
								throw new AssertionError(failure);
							}
						});
					}
				}
			}
			SwingUtilities.invokeAndWait(() -> {
				try {
					ReplenishmentPanel panel = resources.newPanel();
					panel.init(app);
					panel.activate();
					JTable table = field(panel, "table", JTable.class);
					java.util.Map<String, javax.swing.JToggleButton> statuses = field(panel, "statusButtons",
							java.util.Map.class);
					javax.swing.JTextField search = field(panel, "search", javax.swing.JTextField.class);
					search.setText("Pending store");
					search.postActionEvent();
					table.setRowSelectionInterval(0, 0);
					field(panel, "nextStep", javax.swing.JButton.class).doClick();
					assertEquals(1, table.getRowCount(), "Ordered store request stays active");
					field(panel, "nextStep", javax.swing.JButton.class).doClick();
					assertEquals(0, table.getRowCount(), "Received store request leaves active work immediately");
					search.setText("");
					search.postActionEvent();
					statuses.get("AWAITING_PICKUP").doClick();
					assertEquals(1, table.getRowCount(), "Received customer order still needs delivery");
					table.setRowSelectionInterval(0, 0);
					field(panel, "nextStep", javax.swing.JButton.class).doClick();
					assertEquals(0, table.getRowCount(), "Delivered customer order leaves the pickup queue");
					statuses.get("HISTORY").doClick();
					assertEquals(4, table.getRowCount());
					table.setRowSelectionInterval(0, 0);
					Method reopen = ReplenishmentPanel.class.getDeclaredMethod("applyDetailStep", String.class);
					reopen.setAccessible(true);
					reopen.invoke(panel, "PENDING");
					assertEquals(3, table.getRowCount(), "Reopening removes the request from history");
					statuses.get("OPEN").doClick();
					assertEquals(1, table.getRowCount(), "Reopened request returns to active work");
				} catch (Exception failure) {
					throw new AssertionError(failure);
				}
			});
		} finally {
			AppLocal.setLocale(originalLocale);
			UIManager.setLookAndFeel(originalTheme);
			resources.close();
		}
	}

	@Test
	void savingRequestsKeepsTextFilterForExistingAndNewRequests() throws Exception {
		String url = "jdbc:derby:memory:replenishmentSaveSearch" + UUID.randomUUID() + ";create=true";
		Session session = resources.openDatabase(url);
		try {
			DataLogicReplenishment data = new DataLogicReplenishment();
			data.init(session);
			// Each status has a non-matching row which must never leak into the list.
			for (String status : new String[]{"PENDING", "ORDERED", "RECEIVED", "DELIVERED"}) {
				ReplenishmentEntry other = new ReplenishmentEntry();
				other.manualDescription = "Other request";
				other.customerId = "customer";
				other.customerName = "Other customer";
				other.createdBy = "2";
				data.add(other);
				if (!"PENDING".equals(status))
					data.updateStatus(other.id, "RECEIVED", "2");
				if (!"PENDING".equals(status) && !"RECEIVED".equals(status))
					data.updateStatus(other.id, status, "2");
			}
			AppUser user = new AppUser("2", "Marta", null, null, AppUser.ROLE_SELLER, null);
			AppUserView view = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class},
					(proxy, method, args) -> "getUser".equals(method.getName()) ? user : null);
			AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> {
						if ("getAppUserView".equals(method.getName()))
							return view;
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
					for (boolean admin : new boolean[]{false, true}) {
						user.setAdministrationMode(admin);
						for (boolean customerOrder : new boolean[]{false, true}) {
							ReplenishmentPanel panel = resources.newPanel();
							panel.init(app);
							panel.activate();
							javax.swing.JTextField search = field(panel, "search", javax.swing.JTextField.class);
							JTable table = field(panel, "table", JTable.class);
							java.util.Map<String, javax.swing.JToggleButton> statuses = field(panel, "statusButtons",
									java.util.Map.class);
							String term = "Needle " + admin + " " + customerOrder;
							search.setText(term);
							search.postActionEvent();
							assertEquals(0, table.getRowCount());
							panel.startManualEntry("");
							field(panel, "formDescription", javax.swing.text.JTextComponent.class).setText(term);
							if (customerOrder) {
								com.openbravo.pos.customers.CustomerInfo customer = new com.openbravo.pos.customers.CustomerInfo(
										"customer");
								customer.setName("Customer");
								Field customerField = ReplenishmentPanel.class.getDeclaredField("formCustomer");
								customerField.setAccessible(true);
								customerField.set(panel, customer);
							}
							field(panel, "save", javax.swing.JButton.class).doClick();
							assertFilteredRequest(panel, data, term, 1);
							for (String status : customerOrder
									? new String[]{"ORDERED", "RECEIVED", "DELIVERED"}
									: new String[]{"ORDERED", "RECEIVED"}) {
								table.setRowSelectionInterval(0, 0);
								field(panel,
										"form" + status.charAt(0)
												+ status.substring(1).toLowerCase(java.util.Locale.ROOT),
										javax.swing.JToggleButton.class).doClick();
								field(panel, "save", javax.swing.JButton.class).doClick();
								assertFilteredRequest(panel, data, term, 0);
								String target = switch (status) {
									case "RECEIVED" -> customerOrder ? "AWAITING_PICKUP" : "HISTORY";
									case "DELIVERED" -> "HISTORY";
									default -> status;
								};
								statuses.get(target).doClick();
								assertFilteredRequest(panel, data, term, 1);
								assertTrue(statuses.get(target).getText().endsWith("(1)"));
							}
						}
					}
				} catch (Exception failure) {
					throw new AssertionError(failure);
				}
			});
		} finally {
			resources.close();
		}
	}

	private static void assertFilteredRequest(ReplenishmentPanel panel, DataLogicReplenishment data, String term,
			int expected) throws Exception {
		assertEquals(term, field(panel, "search", javax.swing.JTextField.class).getText());
		assertEquals(term, field(panel, "displayedSearch", String.class), "Exports use the displayed text filter");
		JTable table = field(panel, "table", JTable.class);
		assertEquals(expected, table.getRowCount());
		java.util.List<ReplenishmentEntry> entries = field(panel, "entries", java.util.List.class);
		assertEquals(expected, entries.size());
		assertTrue(entries.stream().allMatch(entry -> term.equals(entry.manualDescription)));
		assertEquals(entries.stream().map(entry -> entry.id).sorted().toList(),
				data.listForExport(term, field(panel, "selectedType", String.class),
						field(panel, "selectedStatus", String.class), field(panel, "selectedSupplier", String.class))
						.stream().map(entry -> entry.id).sorted().toList());
	}

	@Test
	void selectedRequestRemainsVisibleWhenDetailDockNarrowsScrolledList() throws Exception {
		String url = "jdbc:derby:memory:replenishmentScroll" + UUID.randomUUID() + ";create=true";
		Session session = resources.openDatabase(url);
		try {
			DataLogicReplenishment data = new DataLogicReplenishment();
			data.init(session);
			for (int i = 0; i < 16; i++) {
				ReplenishmentEntry entry = new ReplenishmentEntry();
				entry.createdBy = "2";
				entry.manualDescription = "Long cotton replenishment request " + i;
				data.add(entry);
			}
			AppUser user = new AppUser("2", "Marta", null, null, AppUser.ROLE_SELLER, null);
			user.setAdministrationMode(true);
			AppUserView view = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class},
					(proxy, method, args) -> "getUser".equals(method.getName()) ? user : null);
			AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> {
						if ("getAppUserView".equals(method.getName()))
							return view;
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
			ReplenishmentPanel[] panel = new ReplenishmentPanel[1];
			JTable[] table = new JTable[1];
			SwingUtilities.invokeAndWait(() -> {
				try {
					panel[0] = resources.newPanel();
					panel[0].init(app);
					panel[0].activate();
					panel[0].setSize(1000, 480);
					layout(panel[0]);
					layout(panel[0]);
					table[0] = field(panel[0], "table", JTable.class);
					javax.swing.JScrollPane scroll = (javax.swing.JScrollPane) table[0].getParent().getParent();
					javax.swing.JViewport viewport = scroll.getViewport();
					int lastRow = table[0].getRowCount() - 1;
					viewport.setViewPosition(
							new java.awt.Point(0, Math.max(0, table[0].getHeight() - viewport.getHeight())));
					table[0].setRowSelectionInterval(lastRow, lastRow);
				} catch (Exception failure) {
					throw new AssertionError(failure);
				}
			});
			awaitSelectedRowVisible(panel[0], table[0]);
		} finally {
			resources.close();
		}
	}

	@Test
	void longProductNamesStopAtTwoLinesWithEllipsis() throws Exception {
		Method preview = ReplenishmentPanel.class.getDeclaredMethod("preview", String.class, int.class);
		preview.setAccessible(true);
		String text = "Samarreta interior de cotó de màniga llarga amb estampat de flors i una descripció llarga";
		String shown = (String) preview.invoke(null, text, 140);
		assertTrue(shown.split("\n", -1).length <= 2);
		assertTrue(shown.endsWith("…"));
	}
	@Test
	void salesAndAdministrationRebuildFromApplicationMode() throws Exception {
		String url = "jdbc:derby:memory:replenishmentModes" + UUID.randomUUID() + ";create=true";
		Locale originalLocale = Locale.getDefault();
		javax.swing.LookAndFeel originalTheme = UIManager.getLookAndFeel();
		Session session = resources.openDatabase(url);
		try {
			DataLogicReplenishment data = new DataLogicReplenishment();
			data.init(session);
			try (java.sql.Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate("INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME, PHONE) "
						+ "VALUES ('customer', 'customer', 'Montserrat Ferrer', '34600123456')");
			}
			for (int i = 0; i < 3; i++) {
				ReplenishmentEntry entry = new ReplenishmentEntry();
				entry.createdBy = "2";
				entry.manualDescription = "Samarreta de cotó molt suau " + i;
				entry.customerId = "customer";
				entry.customerName = "Montserrat Ferrer";
				data.add(entry);
			}
			assertEquals(3, data.list("600 123 456", "ALL", "PENDING").size());
			AppUser user = new AppUser("2", "Marta", null, null, AppUser.ROLE_SELLER, null);
			AppUserView view = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class},
					(proxy, method, args) -> "getUser".equals(method.getName()) ? user : null);
			AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> {
						if ("getAppUserView".equals(method.getName()))
							return view;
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
			RetailPOSTheme.registerDefaultsSource();
			Path screenshots = Path.of("build", "reports", "replenishment-screenshots");
			Files.createDirectories(screenshots);
			for (javax.swing.LookAndFeel theme : new javax.swing.LookAndFeel[]{new FlatLightLaf(), new FlatDarkLaf()}) {
				UIManager.setLookAndFeel(theme);
				RetailPOSTheme.applyFonts();
				for (Locale locale : new Locale[]{Locale.ENGLISH, new Locale("es"), new Locale("ca")}) {
					AppLocal.setLocale(locale);
					SwingUtilities.invokeAndWait(() -> {
						try {
							ReplenishmentPanel panel = resources.newPanel();
							panel.init(app);
							user.setAdministrationMode(false);
							panel.activate();
							for (int width : new int[]{1000, 1280, 1470}) {
								panel.setSize(width, 750);
								layout(panel);
								layout(panel);
								layout(panel);
								layout(panel);
								layout(panel);
								assertSales(panel);
								layout(panel);
								layout(panel);
								if (width == 1000) {
									Method showCustomer = ReplenishmentPanel.class
											.getDeclaredMethod("setFormCustomerText", String.class, String.class);
									showCustomer.setAccessible(true);
									showCustomer.invoke(panel, "Montserrat Ferrer", "34600123456");
									layout(panel);
									javax.swing.JLabel phone = field(panel, "selectedCustomerPhone",
											javax.swing.JLabel.class);
									assertTrue(phone.isVisible());
									assertEquals("34600123456", phone.getText());
									assertEquals(13f, phone.getFont().getSize2D());
									capture(panel, screenshots, "sales-customer-phone", theme, locale, width);
									showCustomer.invoke(panel, AppLocal.getIntString("Replenishment.NoCustomer"), null);
									layout(panel);
									assertFalse(phone.isVisible());
								}
								capture(panel, screenshots, "sales", theme, locale, width);
								field(panel, "table", JTable.class).setRowSelectionInterval(0, 0);
								layout(panel);
								capture(panel, screenshots, "sales-detail", theme, locale, width);
								field(panel, "table", JTable.class).clearSelection();
							}
							user.setAdministrationMode(true);
							panel.activate();
							for (int width : new int[]{1000, 1280, 1470}) {
								panel.setSize(width, 750);
								layout(panel);
								layout(panel);
								layout(panel);
								layout(panel);
								layout(panel);
								assertAdmin(panel);
								layout(panel);
								layout(panel);
								capture(panel, screenshots, "admin", theme, locale, width);
								field(panel, "table", JTable.class).setRowSelectionInterval(0, 0);
								layout(panel);
								capture(panel, screenshots, "admin-detail", theme, locale, width);
								field(panel, "table", JTable.class).clearSelection();
							}
							panel.setSize(900, 750);
							layout(panel);
							assertFalse(field(panel, "supplierSidebar", JPanel.class).isVisible());
							assertTrue(((JComboBox<?>) field(panel, "supplierFilter", JComboBox.class)).getParent()
									.isVisible(), "Below 980 px admin uses the supplier combo");
							panel.setSize(1470, 750);
							layout(panel);
							if (theme instanceof FlatLightLaf && "ca".equals(locale.getLanguage())) {
								field(panel, "newRequestButton", javax.swing.JButton.class).doClick();
								assertTrue(field(panel, "detailDock", JPanel.class).isVisible());
								field(panel, "formCode", javax.swing.JTextField.class).setText("A-ADMIN");
								((javax.swing.JTextArea) field(panel, "formDescription",
										javax.swing.text.JTextComponent.class)).setText("Sol·licitud administrativa");
								field(field(panel, "formQuantity", JPanel.class), "value", javax.swing.JTextField.class)
										.setText("5");
								field(panel, "save", javax.swing.JButton.class).doClick();
								assertEquals(5,
										data.list("Sol·licitud administrativa", "ALL", "PENDING").get(0).quantity);
								assertFalse(field(panel, "detailDock", JPanel.class).isVisible(),
										"Admin list reclaims space after saving a new request");
							}
							user.setAdministrationMode(false);
							panel.activate();
							layout(panel);
							assertSales(panel);
							if (theme instanceof FlatLightLaf && "ca".equals(locale.getLanguage()))
								verifySalesFlow(panel, data, screenshots, theme, locale);
						} catch (Exception failure) {
							throw new AssertionError(failure);
						}
					});
				}
			}
		} finally {
			AppLocal.setLocale(originalLocale);
			UIManager.setLookAndFeel(originalTheme);
			resources.close();
		}
	}
	private static void assertSales(ReplenishmentPanel panel) throws Exception {
		JTable table = field(panel, "table", JTable.class);
		assertFalse(field(panel, "supplierSidebar", JPanel.class).isVisible());
		assertFalse(((JComboBox<?>) field(panel, "supplierFilter", JComboBox.class)).getParent().isVisible());
		assertFalse(field(panel, "footerActions", JPanel.class).isVisible());
		assertTrue(field(panel, "detailDock", JPanel.class).isVisible());
		assertTrue(field(panel, "detailDock", JPanel.class).getWidth() >= 340);
		assertTrue(field(panel, "detailDock", JPanel.class).getWidth() <= 380);
		assertToolbarHeights(panel);
		assertEquals(-1, table.convertColumnIndexToView(0));
		assertEquals(-1, table.convertColumnIndexToView(5));
		assertTrue(table.convertColumnIndexToView(2) >= 0);
		javax.swing.JTextArea note = field(panel, "formNoteArea", javax.swing.JTextArea.class);
		javax.swing.JScrollPane noteScroll = (javax.swing.JScrollPane) note.getParent().getParent();
		assertTrue(noteScroll.getHeight() >= note.getPreferredSize().height,
				"Form note keeps its four content rows: " + noteScroll.getHeight());
		assertTrue(noteScroll.getHeight() <= noteScroll.getPreferredSize().height + 2,
				"Form note does not expand with the viewport");
		JPanel formChoices = field(panel, "formStatusButtons", JPanel.class);
		for (Component choice : formChoices.getComponents())
			if (choice.isVisible())
				assertTrue(choice.getHeight() >= choice.getPreferredSize().height,
						"Form status choice must not be clipped");
		javax.swing.JLabel customerLabel = field(panel, "selectedCustomer", javax.swing.JLabel.class);
		assertEquals(javax.swing.JLabel.CENTER, customerLabel.getVerticalAlignment());
		assertTrue(customerLabel.getWidth() >= customerLabel.getFontMetrics(customerLabel.getFont())
				.stringWidth(customerLabel.getToolTipText()), "Full customer value remains readable");
		assertFalse(field(panel, "selectedCustomerPhone", javax.swing.JLabel.class).isVisible());
		assertTabRow(panel);
		assertVisibleButtonsFit(panel);
		int customerRow = customerRow(table);
		table.setRowSelectionInterval(customerRow, customerRow);
		layout(panel);
		assertEquals(1, table.getSelectedRowCount());
		assertFalse(field(panel, "detailSupplierChange", javax.swing.JButton.class).isVisible());
		javax.swing.JLabel customerPhone = field(panel, "detailCustomerPhone", javax.swing.JLabel.class);
		assertTrue(customerPhone.isVisible());
		assertEquals("34600123456", customerPhone.getText());
		assertCustomerContact(panel);
		assertNextStepHeight(panel);
		panel.getActionMap().get("closeDetail").actionPerformed(null);
		assertEquals(0, table.getSelectedRowCount(), "Escape returns to the new-request form");
		assertFalse(field(panel, "detailCustomerWhatsApp", javax.swing.JButton.class).isEnabled());
		table.setRowSelectionInterval(customerRow, customerRow);
		field(panel, "closeDetail", javax.swing.JButton.class).doClick();
		assertEquals(0, table.getSelectedRowCount(), "Close returns to the new-request form");
	}
	private static void assertAdmin(ReplenishmentPanel panel) throws Exception {
		JTable table = field(panel, "table", JTable.class);
		assertTrue(field(panel, "supplierSidebar", JPanel.class).isVisible());
		assertFalse(field(panel, "detailDock", JPanel.class).isVisible());
		assertTrue(field(panel, "footerActions", JPanel.class).isVisible());
		assertToolbarHeights(panel);
		if (panel.getWidth() == 1470) {
			JPanel toolbar = field(panel, "toolbar", JPanel.class);
			int twoRows = field(panel, "segmentHolder", JPanel.class).getPreferredSize().height
					+ field(panel, "searchRow", JPanel.class).getPreferredSize().height + 4;
			assertTrue(toolbar.getHeight() <= twoRows,
					"Wide toolbar: " + toolbar.getHeight() + " / " + toolbar.getPreferredSize() + " width="
							+ toolbar.getWidth() + " holder="
							+ field(panel, "segmentHolder", JPanel.class).getPreferredSize());
		}
		assertTabRow(panel);
		assertVisibleButtonsFit(panel);
		int customerRow = customerRow(table);
		table.setRowSelectionInterval(customerRow, customerRow);
		layout(panel);
		JPanel dock = field(panel, "detailDock", JPanel.class);
		assertTrue(dock.isVisible());
		assertTrue(dock.getWidth() <= 380, "Detail width: " + dock.getWidth());
		assertNextStepHeight(panel);
		javax.swing.JLabel badge = field(panel, "detailStatus", javax.swing.JLabel.class);
		assertTrue(badge.getHeight() <= badge.getPreferredSize().height + 2);
		javax.swing.JLabel customer = field(panel, "detailCustomer", javax.swing.JLabel.class);
		javax.swing.JLabel customerPhone = field(panel, "detailCustomerPhone", javax.swing.JLabel.class);
		assertTrue(customerPhone.isVisible());
		assertEquals("34600123456", customerPhone.getText());
		assertCustomerContact(panel);
		javax.swing.JButton change = field(panel, "detailCustomerButton", javax.swing.JButton.class);
		assertTrue(Math.abs(customer.getParent().getY() + customer.getParent().getHeight() / 2 - change.getY()
				- change.getHeight() / 2) <= 2);
		table.addRowSelectionInterval(customerRow == 0 ? 1 : 0, customerRow == 0 ? 1 : 0);
		assertEquals(2, table.getSelectedRowCount());
		table.clearSelection();
		layout(panel);
		assertFalse(dock.isVisible());
	}
	private static void assertNextStepHeight(ReplenishmentPanel panel) throws Exception {
		javax.swing.JButton next = field(panel, "nextStep", javax.swing.JButton.class);
		int minimum = com.formdev.flatlaf.util.UIScale.scale(48);
		assertTrue(next.getHeight() >= minimum && next.getHeight() <= minimum + 4,
				"Detail action: " + next.getHeight() + " preferred=" + next.getPreferredSize().height);
	}
	private static void assertCustomerContact(ReplenishmentPanel panel) throws Exception {
		javax.swing.JLabel customer = field(panel, "detailCustomer", javax.swing.JLabel.class);
		javax.swing.JLabel phone = field(panel, "detailCustomerPhone", javax.swing.JLabel.class);
		javax.swing.JButton contact = field(panel, "detailCustomerWhatsApp", javax.swing.JButton.class);
		assertTrue(customer.getHeight() >= customer.getFontMetrics(customer.getFont()).getHeight(),
				"Customer name must not disappear above the phone action");
		assertTrue(customer.getWidth() >= customer.getFontMetrics(customer.getFont()).stringWidth(customer.getText()),
				"Customer name must remain readable above the phone action");
		assertTrue(contact.isEnabled());
		assertEquals(phone.getParent(), contact.getParent());
		assertTrue(contact.getWidth() >= contact.getPreferredSize().width);
		assertTrue(contact.getHeight() >= contact.getPreferredSize().height);
		assertTrue(contact.getX() > phone.getX() + phone.getWidth());
		java.awt.Rectangle bounds = javax.swing.SwingUtilities.convertRectangle(contact.getParent(),
				contact.getBounds(), customer.getParent());
		assertTrue(bounds.y >= customer.getY() + customer.getHeight());
		assertTrue(bounds.y + bounds.height <= customer.getParent().getHeight());
	}
	private static int customerRow(JTable table) {
		for (int row = 0; row < table.getRowCount(); row++)
			if ("Montserrat Ferrer".equals(table.getModel().getValueAt(table.convertRowIndexToModel(row), 2)))
				return row;
		throw new AssertionError("Customer request missing from the list");
	}
	private static void assertTabRow(ReplenishmentPanel panel) throws Exception {
		JPanel toolbar = field(panel, "toolbar", JPanel.class);
		assertTrue(toolbar.getHeight() >= 44, "Status and search toolbar stays touch-sized");
		JPanel segments = field(panel, "statusToggles", JPanel.class);
		javax.swing.JViewport viewport = (javax.swing.JViewport) segments.getParent();
		assertTrue(viewport.getHeight() >= segments.getComponent(0).getPreferredSize().height,
				"Status labels remain visible above the horizontal scrollbar at " + panel.getWidth() + ": viewport="
						+ viewport.getHeight() + ", button=" + segments.getComponent(0).getPreferredSize().height
						+ ", scroll=" + viewport.getParent().getHeight() + ", pref="
						+ viewport.getParent().getPreferredSize() + ", holder="
						+ field(panel, "segmentHolder", JPanel.class).getSize() + "/"
						+ field(panel, "segmentHolder", JPanel.class).getPreferredSize() + ", toolbar="
						+ toolbar.getSize() + "/" + toolbar.getPreferredSize());
		int top = segments.getComponent(0).getY();
		for (Component segment : segments.getComponents())
			assertEquals(top, segment.getY(), "Status segments must never wrap");
	}
	private static void assertToolbarHeights(ReplenishmentPanel panel) throws Exception {
		int scale40 = com.formdev.flatlaf.util.UIScale.scale(40);
		int scale44 = com.formdev.flatlaf.util.UIScale.scale(44);
		JPanel segments = field(panel, "statusToggles", JPanel.class);
		for (Component segment : segments.getComponents())
			assertTrue(segment.getHeight() >= scale40 && segment.getHeight() <= scale40 + 3,
					"Status segment height: " + segment.getHeight());
		javax.swing.JTextField search = field(panel, "search", javax.swing.JTextField.class);
		javax.swing.JButton create = field(panel, "newRequestButton", javax.swing.JButton.class);
		for (Component component : new Component[]{search, create})
			assertTrue(component.getHeight() >= scale44 && component.getHeight() <= scale44 + 4,
					"Toolbar control height: " + component.getHeight());
	}
	private static void assertVisibleButtonsFit(Container root) {
		for (Component child : root.getComponents()) {
			if (!child.isVisible())
				continue;
			if (child instanceof javax.swing.JButton button && button.getWidth() > 0) {
				int needed = button.getFontMetrics(button.getFont()).stringWidth(button.getText())
						+ button.getInsets().left + button.getInsets().right;
				if (button.getIcon() != null)
					needed += button.getIcon().getIconWidth() + button.getIconTextGap();
				assertTrue(button.getWidth() >= needed, button.getText() + ": " + button.getWidth() + " < " + needed);
			}
			if (child instanceof Container)
				assertVisibleButtonsFit((Container) child);
		}
	}
	private static void verifySalesFlow(ReplenishmentPanel panel, DataLogicReplenishment data, Path screenshots,
			javax.swing.LookAndFeel theme, Locale locale) throws Exception {
		JTable table = field(panel, "table", JTable.class);
		javax.swing.JTextField code = field(panel, "formCode", javax.swing.JTextField.class);
		code.setText("990000");
		((javax.swing.JTextArea) field(panel, "formDescription", javax.swing.text.JTextComponent.class))
				.setText("Brusa del taulell");
		JPanel quantity = field(panel, "formQuantity", JPanel.class);
		javax.swing.JTextField units = field(quantity, "value", javax.swing.JTextField.class);
		units.setText("6");
		field(panel, "save", javax.swing.JButton.class).doClick();
		assertEquals("", code.getText(), "Saving clears the scanner field");
		assertTrue(data.list("Brusa del taulell", "ALL", "PENDING").size() == 1);
		assertEquals(6, data.list("Brusa del taulell", "ALL", "PENDING").get(0).quantity);
		assertEquals("1", units.getText(), "Next request defaults to one unit");
		layout(panel);
		capture(panel, screenshots, "sales-flow-new", theme, locale, 1470);
		@SuppressWarnings("unchecked")
		java.util.Map<String, javax.swing.JToggleButton> statuses = field(panel, "statusButtons", java.util.Map.class);
		statuses.get("OPEN").doClick();
		javax.swing.JTextField search = field(panel, "search", javax.swing.JTextField.class);
		search.setText("600 123 456");
		search.postActionEvent();
		assertEquals(3, table.getRowCount(), "Customer phone finds the three requests");
		search.setText("Montserrat");
		search.postActionEvent();
		assertEquals(3, table.getRowCount(), "Customer name finds the three requests");
		table.setRowSelectionInterval(0, 0);
		javax.swing.JTextField detailUnits = field(field(panel, "detailQuantity", JPanel.class), "value",
				javax.swing.JTextField.class);
		detailUnits.setText("2");
		assertTrue(field(panel, "detailSave", javax.swing.JButton.class).isEnabled());
		field(panel, "detailUndo", javax.swing.JButton.class).doClick();
		assertEquals("1", detailUnits.getText(), "Undo restores the saved quantity");
		detailUnits.setText("2");
		field(panel, "detailSave", javax.swing.JButton.class).doClick();
		assertEquals(2, field(panel, "editingEntry", ReplenishmentEntry.class).quantity);
		layout(panel);
		capture(panel, screenshots, "sales-flow-find", theme, locale, 1470);
		javax.swing.JButton next = field(panel, "nextStep", javax.swing.JButton.class);
		detailUnits.setText("3");
		next.doClick();
		assertEquals(3, field(panel, "editingEntry", ReplenishmentEntry.class).quantity,
				"Next step saves the edited quantity together with the status");
		java.util.concurrent.atomic.AtomicBoolean offered = new java.util.concurrent.atomic.AtomicBoolean();
		java.util.concurrent.atomic.AtomicReference<Throwable> promptFailure = new java.util.concurrent.atomic.AtomicReference<>();
		javax.swing.Timer dismissReceiptPrompt = new javax.swing.Timer(20, event -> {
			for (java.awt.Window window : java.awt.Window.getWindows()) {
				if (!(window instanceof javax.swing.JDialog dialog) || !dialog.isShowing())
					continue;
				try {
					assertEquals(AppLocal.getIntString("Replenishment.FormReceived"), dialog.getTitle());
					var received = data.list("Montserrat", "ALL", "RECEIVED");
					assertEquals(1, received.size(), "Receipt is committed before offering WhatsApp");
					assertEquals(null, received.get(0).notifiedAt);
					javax.swing.JButton safe = dialog.getRootPane().getDefaultButton();
					assertEquals(AppLocal.getIntString("Replenishment.NotNow"), safe.getText());
					safe.getActionMap().get("activate").actionPerformed(null);
					offered.set(true);
				} catch (Throwable failure) {
					promptFailure.set(failure);
					dialog.dispose();
				}
			}
		});
		dismissReceiptPrompt.start();
		try {
			next.doClick();
		} finally {
			dismissReceiptPrompt.stop();
		}
		if (promptFailure.get() != null)
			throw new AssertionError(promptFailure.get());
		assertTrue(offered.get(), "Receiving a customer order offers WhatsApp");
		assertEquals(null, data.list("Montserrat", "ALL", "RECEIVED").get(0).notifiedAt);
		next.doClick();
		assertEquals(1, data.list("Montserrat", "ALL", "DELIVERED").size());
		layout(panel);
		capture(panel, screenshots, "sales-flow-delivered", theme, locale, 1470);
	}
	@SuppressWarnings("unchecked")
	private static <T> T field(Object owner, String name, Class<T> type) throws Exception {
		Field field = owner.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return (T) field.get(owner);
	}
	private static void capture(ReplenishmentPanel panel, Path directory, String mode, javax.swing.LookAndFeel theme,
			Locale locale, int width) throws Exception {
		BufferedImage image = new BufferedImage(width, 750, BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D graphics = image.createGraphics();
		try {
			panel.paint(graphics);
		} finally {
			graphics.dispose();
		}
		ImageIO.write(image, "png", directory.resolve(mode + "-" + (theme instanceof FlatDarkLaf ? "dark" : "light")
				+ "-" + locale.getLanguage() + "-" + width + ".png").toFile());
	}
	private static void layout(Container root) {
		root.doLayout();
		for (Component child : root.getComponents())
			if (child instanceof Container)
				layout((Container) child);
	}

	private static void awaitSelectedRowVisible(ReplenishmentPanel panel, JTable table) throws Exception {
		java.util.concurrent.atomic.AtomicBoolean visible = new java.util.concurrent.atomic.AtomicBoolean();
		java.util.concurrent.atomic.AtomicReference<String> diagnostic = new java.util.concurrent.atomic.AtomicReference<>();
		// Resizing rows and scrolling the selected row enqueue nested EDT callbacks.
		// Wait for that observable result, not a fixed number of event-queue passes.
		for (int attempt = 0; attempt < 100; attempt++) {
			SwingUtilities.invokeAndWait(() -> {
				layout(panel);
				int row = table.getSelectedRow();
				java.awt.Rectangle rowBounds = table.getCellRect(row, 0, true);
				visible.set(row >= 0 && table.getVisibleRect().intersects(rowBounds));
				diagnostic.set("Selected row stays in the viewport after the detail dock opens: row=" + rowBounds
						+ " visible=" + table.getVisibleRect() + " table=" + table.getSize());
			});
			if (visible.get())
				return;
			Thread.sleep(50);
		}
		assertTrue(visible.get(), diagnostic.get());
	}
}
