package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.customers.CustomerOrderPickup;
import com.openbravo.pos.inventory.DataLogicReplenishment;
import com.openbravo.pos.inventory.ReplenishmentEntry;
import com.openbravo.pos.inventory.ReplenishmentPanel;
import com.openbravo.pos.sales.*;
import com.openbravo.pos.sales.shared.JTicketsBagShared;
import com.openbravo.pos.sales.simple.JTicketsBagSimple;
import com.openbravo.pos.ticket.*;
import java.lang.reflect.Proxy;
import java.util.*;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class CustomerOrderPickupIT {
	@Test
	void selectedOrderRequestUsesSharedRecoveryAndPreservesAnAssignedSale() throws Exception {
		for (boolean assigned : List.of(false, true)) {
			try (Fixture f = new Fixture()) {
				var order = f.order("customer", "ORDERED", "product");
				var untouched = f.order("customer", "RECEIVED", "product");
				var selection = CustomerOrderPickup.SelectedOrder.from(f.orders.customerOrder(order.id));
				SwingUtilities.invokeAndWait(() -> {
					var app = f.app();
					Editor editor = new Editor();
					JTicketsBagShared bag = new JTicketsBagShared(app, editor);
					try {
						bag.activate();
						editor.ticket.addLine(f.ticket().getLine(0));
						if (assigned)
							editor.ticket.setCustomer(f.sales.loadCustomerExt("other"));
						String originalId = bag.getCurrentTicketId();
						assertTrue(bag.deactivate());
						bag.activate();
						var sales = new JPanelTicketSales() {
							{
								m_App = app;
							}
							@Override
							protected List<String> pickupCustomerOrder(String customerId,
									CustomerOrderPickup.SelectedOrder selected) throws BasicException {
								assertEquals(selection, selected);
								return bag.pickupCustomerOrders(customerId, List.of(selected.id()), selected)
										.manualProducts();
							}
						};
						JPanelTicketSales.requestOrderPickup("customer", selection);
						assertTrue(JPanelTicketSales.hasCustomerRequest());
						sales.applyPendingCustomer();
						assertFalse(JPanelTicketSales.hasCustomerRequest());
						assertEquals(assigned ? 1 : 2, editor.ticket.getLinesCount());
						assertEquals("customer", editor.ticket.getCustomerId());
						assertEquals(assigned ? 2 : 1, f.receipts.getSharedTicketList().size());
						assertEquals("DELIVERED", f.status(order));
						assertEquals("RECEIVED", f.status(untouched));
						if (assigned)
							assertEquals("other", f.receipts.getSharedTicket(originalId).getCustomerId());
						else
							assertEquals(originalId, bag.getCurrentTicketId());
					} catch (Exception ex) {
						throw new AssertionError(ex);
					} finally {
						JPanelTicketSales.requestCustomer(null);
						bag.deactivate();
					}
				});
			}
		}
	}

	@Test
	void selectedOrderTransfersOnlyThatOrderInEveryStateAndRejectsRepeatedSnapshot() throws Exception {
		try (Fixture f = new Fixture()) {
			var other = f.order("customer", "RECEIVED", "product");
			for (String state : List.of("PENDING", "ORDERED", "RECEIVED", "DELIVERED")) {
				var order = f.order("customer", state.equals("DELIVERED") ? "RECEIVED" : state, "product");
				if (state.equals("DELIVERED"))
					f.orders.updateStatus(order.id, "DELIVERED", "0");
				// Include whole-second storage and an already delivered order: neither
				// can rely solely on a status change to reject a duplicate submission.
				try (var sql = f.session.getConnection()
						.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET QUANTITY=3, UPDATED_AT=? WHERE ID=?")) {
					sql.setTimestamp(1, java.sql.Timestamp.valueOf("2027-01-01 10:00:00"));
					sql.setString(2, order.id);
					sql.executeUpdate();
				}
				var selection = CustomerOrderPickup.SelectedOrder.from(f.orders.customerOrder(order.id));
				var source = f.ticket();
				String saleId = "selected-" + state;
				var result = f.pickup.transfer("customer", List.of(order.id), source, saleId, false, true, "till", "0",
						selection);
				assertEquals(2, result.ticket().getLinesCount());
				assertEquals(3.0, result.ticket().getLine(1).getMultiply());
				assertEquals("product", result.ticket().getLine(1).getProductID());
				assertEquals("customer", result.ticket().getCustomerId());
				assertEquals(1, source.getLinesCount(), "Never mutate the source before installation");
				assertEquals("DELIVERED", f.status(order));
				assertEquals("RECEIVED", f.status(other), "Do not transfer the customer's other orders");
				assertThrows(BasicException.class, () -> f.pickup.transfer("customer", List.of(order.id),
						result.ticket(), saleId, false, true, "till", "0", selection));
				assertEquals(2, f.receipts.getSharedTicket(saleId).getLinesCount());
			}
		}
	}

	@Test
	void selectedOrderRefusesStoreRequestsMissingProductsStaleVersionsAndFailedPersistence() throws Exception {
		try (Fixture f = new Fixture()) {
			var store = f.order(null, "PENDING", "product");
			var storeSnapshot = f.orders.list("", "ALL", "ALL").stream().filter(e -> e.id.equals(store.id)).findFirst()
					.orElseThrow();
			assertThrows(BasicException.class, () -> f.pickup.transfer("customer", List.of(store.id), f.ticket(),
					"store-sale", false, true, "till", "0", CustomerOrderPickup.SelectedOrder.from(storeSnapshot)));
			assertEquals("PENDING", f.status(store));
			assertNull(f.receipts.getSharedTicket("store-sale"));

			var missing = f.order("customer", "ORDERED", null);
			var missingVersion = CustomerOrderPickup.SelectedOrder.from(f.orders.customerOrder(missing.id));
			assertThrows(BasicException.class, () -> f.pickup.transfer("customer", List.of(missing.id), f.ticket(),
					"manual-sale", false, true, "till", "0", missingVersion));
			assertEquals("ORDERED", f.status(missing));
			assertNull(f.receipts.getSharedTicket("manual-sale"));

			var order = f.order("customer", "PENDING", "product");
			var stale = CustomerOrderPickup.SelectedOrder.from(f.orders.customerOrder(order.id));
			f.orders.updateStatus(order.id, "ORDERED", "0");
			assertThrows(BasicException.class, () -> f.pickup.transfer("customer", List.of(order.id), f.ticket(),
					"stale-sale", false, true, "till", "0", stale));
			assertEquals("ORDERED", f.status(order));
			var selection = CustomerOrderPickup.SelectedOrder.from(f.orders.customerOrder(order.id));
			var source = f.ticket();
			assertTrue(f.receipts.saveSharedTicket("occupied", source, "other-till"));
			assertThrows(BasicException.class, () -> f.pickup.transfer("customer", List.of(order.id), source,
					"occupied", false, true, "till", "0", selection));
			assertEquals("ORDERED", f.status(order), "Delivery rolls back if saving the sale fails");
			assertEquals(selection, CustomerOrderPickup.SelectedOrder.from(f.orders.customerOrder(order.id)));
			assertEquals(1, f.receipts.getSharedTicket("occupied").getLinesCount());
			assertEquals(1, source.getLinesCount());
		}
	}

	@Test
	void editingAPickupRefreshesTheSalesSummaryBeforeOpeningPayment() throws Exception {
		Locale previous = Locale.getDefault();
		try (Fixture f = new Fixture()) {
			try (var sql = f.session.getConnection()
					.prepareStatement("UPDATE PRODUCTS SET PRICESELL=? WHERE ID='product'")) {
				sql.setDouble(1, 16.0 / 1.21);
				sql.executeUpdate();
			}
			for (String language : List.of("en", "es", "ca")) {
				AppLocal.setLocale(Locale.forLanguageTag(language));
				var order = f.order("customer", "RECEIVED", "product");
				var result = f.pickup.transfer("customer", List.of(order.id), new TicketInfo(), "sale-" + language,
						false, true, "till", "0");
				SwingUtilities.invokeAndWait(() -> {
					var editor = new JPanelTicketSales() {
						{
							m_App = f.app();
						}
						@Override
						protected void resetSouthComponent() {
							// Exercise the real sale editor without loading its catalogue.
						}
						void append(TicketLineInfo line) {
							addTicketLine(line);
						}
					};
					try {
						var taxes = new TaxesLogic(f.sales.getTaxList().list());
						var system = new DataLogicSystem();
						system.init(f.session);
						setSalesField(editor, "taxeslogic", taxes);
						setSalesField(editor, "m_ticketlines", new JTicketLines());
						setSalesField(editor, "dlSystem", system);
						setSalesField(editor, "m_TTP", new com.openbravo.pos.printer.TicketParser(
								new com.openbravo.pos.printer.DeviceTicket(), system));
						editor.setActivePickupTicket(result.ticket());
						var ticket = editor.getActiveTicket();
						assertTrue(ticket.hasTaxesCalculated());
						assertSalesSummary(editor, 16);
						var product = f.sales.getProductInfo("product");
						var added = new TicketLineInfo(product, 1, 18.5 / 1.21, ticket.getLine(0).getTaxInfo(),
								new Properties());
						editor.append(added);
						assertEquals(2, ticket.getLinesCount());
						assertSalesSummary(editor, 34.5);
						taxes.calculateTaxes(ticket);
						editor.append(added.copyTicketLine());
						assertEquals(2, ticket.getLinesCount());
						assertEquals(2, ticket.getLine(1).getMultiply());
						assertSalesSummary(editor, 53);
						taxes.calculateTaxes(ticket);
						var edited = ticket.getLine(1).copyTicketLine();
						edited.setPriceTax(20);
						var paint = JPanelTicket.class.getDeclaredMethod("paintTicketLine", int.class,
								TicketLineInfo.class);
						paint.setAccessible(true);
						paint.invoke(editor, 1, edited);
						assertSalesSummary(editor, 56);
						taxes.calculateTaxes(ticket);
						var remove = JPanelTicket.class.getDeclaredMethod("removeTicketLine", int.class);
						remove.setAccessible(true);
						remove.invoke(editor, 1);
						assertSalesSummary(editor, 16);
						taxes.calculateTaxes(ticket);
						assertSalesSummary(editor, 16);
					} catch (Exception exception) {
						throw new RuntimeException(exception);
					}
				});
				assertEquals("DELIVERED", f.status(order));
			}
		} finally {
			AppLocal.setLocale(previous);
		}
	}

	private static void setSalesField(JPanelTicket editor, String name, Object value) throws Exception {
		var field = JPanelTicket.class.getDeclaredField(name);
		field.setAccessible(true);
		field.set(editor, value);
	}

	private static void assertSalesSummary(JPanelTicket editor, double gross) throws Exception {
		double net = gross / 1.21;
		assertEquals(gross, editor.getActiveTicket().getTotal(), 0.00001);
		for (var entry : Map.of("m_jSubtotalEuros", net, "m_jTaxesEuros", gross - net, "m_jTotalEuros", gross)
				.entrySet()) {
			var field = JPanelTicket.class.getDeclaredField(entry.getKey());
			field.setAccessible(true);
			assertEquals(com.openbravo.format.Formats.CURRENCY.formatValue(entry.getValue()),
					((javax.swing.JLabel) field.get(editor)).getText());
		}
	}

	@Test
	void pickupTransfersRequestedUnitsAndKeepsManualQuantityInTheReminder() throws Exception {
		try (Fixture f = new Fixture()) {
			var product = f.order("customer", "RECEIVED", "product");
			var manual = f.order("customer", "RECEIVED", null);
			try (var sql = f.session.getConnection().createStatement()) {
				sql.executeUpdate("UPDATE REPLENISHMENT_ENTRIES SET QUANTITY=3 WHERE ID='" + product.id + "'");
				sql.executeUpdate("UPDATE REPLENISHMENT_ENTRIES SET QUANTITY=4 WHERE ID='" + manual.id + "'");
			}
			var result = f.pickup.transfer("customer", List.of(product.id, manual.id), new TicketInfo(), "sale", false,
					true, "till", "0");
			assertEquals(3.0, result.ticket().getLine(0).getMultiply());
			assertEquals(3.0, f.receipts.getSharedTicket("sale").getLine(0).getMultiply());
			assertEquals(List.of("4 × Manual request"), result.manualProducts());
		}
	}

	@Test
	void aResolvablePickupRepeatsTheEarlierManualHandoffWhenReclaiming() throws Exception {
		try (Fixture f = new Fixture()) {
			var first = f.order("customer", "RECEIVED", null);
			var original = f.pickup
					.transfer("customer", List.of(first.id), new TicketInfo(), "sale", false, true, "till", "0")
					.ticket();
			original.setCustomer(null);
			assertTrue(f.receipts.parkSharedTicket("sale", original, "till"));
			var next = f.order("other", "RECEIVED", "product");
			var result = f.pickup.transfer("other", List.of(next.id), new TicketInfo(), "sale", true, true, "till",
					"0");
			assertEquals(List.of("Anna: Manual request"), result.manualProducts());
			assertEquals(result.manualProducts(), CustomerOrderPickup.manualProducts(result.ticket()));
			assertEquals(1, result.ticket().getLinesCount());
		}
	}

	@Test
	void paidReceiptExcludesTheTemporaryHandoffWithoutMutatingTheDraft() throws Exception {
		try (Fixture f = new Fixture()) {
			var manual = f.order("customer", "RECEIVED", null);
			var product = f.order("customer", "RECEIVED", "product");
			var result = f.pickup.transfer("customer", List.of(manual.id, product.id), f.ticket(), "sale", false, true,
					"till", "0");
			var draft = result.ticket();
			draft.setCustomer(f.sales.loadCustomerExt("other"));
			draft.setProperty("ticket.note", "Keep this receipt note");
			assertTrue(f.receipts.saveSharedTicket("sale", draft, "till"));
			try (var sql = f.session.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO CLOSEDCASH VALUES ('pickup-cash','pickup-host',1,CURRENT_TIMESTAMP,NULL)");
			}
			draft.setActiveCash("pickup-cash");
			draft.getPayments().add(new com.openbravo.pos.payment.PaymentInfoCash(draft.getTotal(), draft.getTotal()));
			f.sales.saveTicket(draft, "0");
			var receipt = f.sales.loadTicket(TicketInfo.RECEIPT_NORMAL, draft.getTicketId());
			assertEquals("Keep this receipt note", receipt.getProperty("ticket.note"));
			assertFalse(CustomerOrderPickup.isPickup(receipt));
			assertTrue(receipt.getProperties().stringPropertyNames().stream()
					.noneMatch(key -> key.startsWith("customer.pickup")));
			assertEquals(List.of("Anna: Manual request"), CustomerOrderPickup.manualProducts(draft));
			assertEquals(List.of("Anna: Manual request"),
					CustomerOrderPickup.manualProducts(f.receipts.getSharedTicket("sale")));
		}
	}

	@Test
	void editingTheReplacementDraftDoesNotRedirectFailedPickupRecovery() throws Exception {
		for (boolean navigate : new boolean[]{false, true}) {
			try (Fixture f = new Fixture()) {
				var order = f.order("customer", "RECEIVED", "product");
				SwingUtilities.invokeAndWait(() -> {
					Editor editor = new Editor();
					JTicketsBagShared bag = new JTicketsBagShared(f.app(), editor);
					try {
						bag.activate();
						editor.ticket.addLine(f.ticket().getLine(0));
						String originalId = bag.getCurrentTicketId();
						bag.deactivate();
						bag.activate();
						assertThrows(BasicException.class,
								() -> bag.pickupCustomerOrders("customer", List.of("stale")));
						String replacementId = bag.getCurrentTicketId();
						editor.ticket.addLine(f.ticket().getLine(0));
						editor.ticket.getLine(0).setPrice(99);
						editor.listener.run();
						if (navigate) {
							bag.deactivate();
							bag.activate();
						}
						var result = bag.pickupCustomerOrders("customer", List.of(order.id));
						assertEquals(originalId, result.sharedId());
						assertEquals(2, result.ticket().getLinesCount());
						assertEquals(99, f.receipts.getSharedTicket(replacementId).getLine(0).getPrice());
						assertEquals(2, f.receipts.getSharedTicketList().size());
					} catch (Exception ex) {
						throw new RuntimeException(ex);
					} finally {
						bag.deactivate();
					}
				});
			}
		}
	}

	@Test
	void realPickupInstallationPreservesItsDateAcrossATaxValidityBoundary() throws Exception {
		try (Fixture f = new Fixture()) {
			SwingUtilities.invokeAndWait(() -> {
				var editor = new JPanelTicketSales() {
					{
						m_App = f.app();
					}
					@Override
					protected void resetSouthComponent() {
						// No catalogue is needed to exercise real ticket installation.
					}
				};
				try {
					Date boundary = new Date(System.currentTimeMillis() - 60_000);
					var taxes = new TaxesLogic(List.of(
							new TaxInfo("pickup-tax", "Earlier", "pickup-tax", new Date(0), null, null, 0.21, false, 0),
							new TaxInfo("later-tax", "Later", "pickup-tax", boundary, null, null, 0.10, false, 0)));
					var taxField = JPanelTicket.class.getDeclaredField("taxeslogic");
					taxField.setAccessible(true);
					taxField.set(editor, taxes);
					var linesField = JPanelTicket.class.getDeclaredField("m_ticketlines");
					linesField.setAccessible(true);
					linesField.set(editor, new JTicketLines());
					var persisted = f.ticket();
					persisted.setDate(new Date(boundary.getTime() - 1000));
					assertTrue(f.receipts.saveSharedTicket("boundary", persisted, "till"));
					editor.setActivePickupTicket(f.receipts.getSharedTicket("boundary"));
					assertEquals(persisted.getDate(), editor.getActiveTicket().getDate());
					assertEquals(0.21, editor.getActiveTicket().getLine(0).getTaxRate(), 0.00001);
					editor.setActiveTicket(f.ticket(), null);
					assertTrue(editor.getActiveTicket().getDate().after(boundary));
					assertEquals(0.10, editor.getActiveTicket().getLine(0).getTaxRate(), 0.00001);
				} catch (Exception ex) {
					throw new RuntimeException(ex);
				}
			});
		}
	}

	@Test
	void pickupKeepsTheActivatedSalesTaxSnapshotThroughCheckoutCalculation() throws Exception {
		try (Fixture f = new Fixture()) {
			var order = f.order("customer", "RECEIVED", "product");
			SwingUtilities.invokeAndWait(() -> {
				var editor = new JPanelTicketSales() {
					private TicketInfo active;
					@Override
					public TicketInfo getActiveTicket() {
						return active;
					}
					@Override
					public void setActiveTicket(TicketInfo ticket, Object extension) {
						active = ticket;
						// Same tax refresh as JPanelTicket's installation, without unrelated UI.
						if (ticket != null)
							for (var line : ticket.getLines())
								line.setTaxInfo(getTaxSnapshot().getTaxInfo(line.getProductTaxCategoryID(),
										ticket.getDate(), ticket.getCustomer()));
					}
				};
				JTicketsBagShared bag = null;
				try {
					var snapshot = new TaxesLogic(f.sales.getTaxList().list());
					var taxField = JPanelTicket.class.getDeclaredField("taxeslogic");
					taxField.setAccessible(true);
					taxField.set(editor, snapshot);
					bag = new JTicketsBagShared(f.app(), editor);
					bag.activate();
					editor.getActiveTicket().addLine(f.ticket().getLine(0));
					try (var sql = f.session.getConnection().createStatement()) {
						sql.executeUpdate("UPDATE TAXES SET RATE=0.10 WHERE ID='pickup-tax'");
					}
					assertEquals(0.10, new TaxesLogic(f.sales.getTaxList().list())
							.getTaxInfo("pickup-tax", new Date(), null).getRate(), 0.00001);
					var result = bag.pickupCustomerOrders("customer", List.of(order.id));
					TicketInfo saved = f.receipts.getSharedTicket(result.sharedId());
					assertSame(snapshot, editor.getTaxSnapshot());
					for (int index = 0; index < saved.getLinesCount(); index++) {
						assertEquals(0.21, saved.getLine(index).getTaxRate(), 0.00001);
						assertEquals(saved.getLine(index).getTaxRate(),
								editor.getActiveTicket().getLine(index).getTaxRate(), 0.00001);
					}
					// Checkout uses this same Sales TaxesLogic instance to calculate totals.
					editor.getTaxSnapshot().calculateTaxes(editor.getActiveTicket());
					assertEquals(saved.getTotal(), editor.getActiveTicket().getTotal(), 0.00001);
					assertEquals(20.57, saved.getTotal(), 0.00001);
				} catch (Exception ex) {
					throw new RuntimeException(ex);
				} finally {
					if (bag != null)
						bag.deactivate();
				}
			});
		}
	}

	@Test
	void missingTaxReportsConfigurationAndLeavesOrdersUndeliveredInEveryLanguage() throws Exception {
		var previous = java.util.Locale.getDefault();
		try (Fixture f = new Fixture()) {
			var order = f.order("customer", "RECEIVED", "product");
			try (var sql = f.session.getConnection().createStatement()) {
				sql.executeUpdate("DELETE FROM TAXES WHERE ID='pickup-tax'");
			}
			for (String language : List.of("en", "es", "ca")) {
				AppLocal.setLocale(java.util.Locale.forLanguageTag(language));
				var failure = assertThrows(CustomerOrderPickup.PickupException.class, () -> f.pickup
						.transfer("customer", List.of(order.id), new TicketInfo(), "sale", false, true, "till", "0"));
				assertEquals(AppLocal.getIntString("customers.pickup.missingProduct", "Requested product"),
						failure.getMessage());
				assertTrue(failure.getMessage().contains(switch (language) {
					case "ca" -> "impost";
					case "es" -> "impuesto";
					default -> "tax";
				}));
				assertEquals("RECEIVED", f.status(order));
				assertTrue(f.receipts.getSharedTicketList().isEmpty());
			}
		} finally {
			AppLocal.setLocale(previous);
		}
	}

	@Test
	void aPickupBeforeBagActivationDoesNotEraseTheSuspendedSale() throws Exception {
		for (boolean assigned : new boolean[]{false, true}) {
			try (Fixture f = new Fixture()) {
				var order = f.order("customer", "RECEIVED", "product");
				SwingUtilities.invokeAndWait(() -> {
					Editor editor = new Editor();
					JTicketsBagShared bag = new JTicketsBagShared(f.app(), editor);
					try {
						bag.activate();
						editor.ticket.addLine(f.ticket().getLine(0));
						if (assigned)
							editor.ticket.setCustomer(f.sales.loadCustomerExt("customer"));
						String originalId = bag.getCurrentTicketId();
						assertTrue(bag.deactivate());
						assertNull(editor.ticket);
						// Sales failed before bag.activate(), but navigation still invokes pickup.
						assertThrows(BasicException.class,
								() -> bag.pickupCustomerOrders("customer", List.of(order.id)));
						assertEquals("RECEIVED", f.status(order));
						assertTrue(bag.deactivate());
						bag.activate();
						var result = bag.pickupCustomerOrders("customer", List.of(order.id));
						assertEquals(assigned ? 1 : 2, result.ticket().getLinesCount());
						if (assigned) {
							assertNotEquals(originalId, result.sharedId());
							assertEquals(1, f.receipts.getSharedTicket(originalId).getLinesCount());
						} else
							assertEquals(originalId, result.sharedId());
						assertEquals(assigned ? 2 : 1, f.receipts.getSharedTicketList().size());
					} catch (Exception ex) {
						throw new RuntimeException(ex);
					} finally {
						bag.deactivate();
					}
				});
			}
		}
	}

	@Test
	void aStaleOrderEditorCannotUndoCommittedPickup() throws Exception {
		try (Fixture f = new Fixture()) {
			var order = f.order("customer", "RECEIVED", "product");
			var stale = f.orders.awaitingPickup("customer").get(0);
			f.pickup.transfer("customer", List.of(order.id), f.ticket(), "sale", false, true, "till", "0");
			assertThrows(BasicException.class, () -> f.orders.updateDetailsSupplierAndStatus(stale.id, "Stale note",
					"other", "Joana", null, "RECEIVED", "0", stale.updatedAt, stale.status));
			assertThrows(BasicException.class, () -> f.orders.updateDetailsAndStatus(stale.id, "Stale form",
					stale.customerId, stale.customerName, "RECEIVED", "0", stale.updatedAt, stale.status));
			// Emulate a second-precision database storing the same version on pickup.
			try (var sql = f.session.getConnection()
					.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET UPDATED_AT=? WHERE ID=?")) {
				sql.setTimestamp(1, (java.sql.Timestamp) stale.updatedAt);
				sql.setString(2, stale.id);
				sql.executeUpdate();
			}
			assertThrows(BasicException.class, () -> f.orders.update(stale, "0", stale.status));
			assertEquals("DELIVERED", f.status(order));
			var saved = f.orders.list("", "ALL", "ALL").stream().filter(e -> e.id.equals(order.id)).findFirst()
					.orElseThrow();
			assertEquals("customer", saved.customerId);
			assertNull(saved.note);
			assertThrows(BasicException.class, () -> f.pickup.transfer("customer", List.of(order.id), f.ticket(),
					"another", false, true, "till", "0"));
			assertEquals(1, f.receipts.getSharedTicketList().size());
		}
	}

	@Test
	void pickupRequiresReplenishmentAsWellAsSalesAuthority() throws Exception {
		try (Fixture f = new Fixture()) {
			var order = f.order("customer", "RECEIVED", "product");
			SwingUtilities.invokeAndWait(() -> {
				Editor editor = new Editor();
				JTicketsBagShared bag = new JTicketsBagShared(f.app(false), editor);
				try {
					bag.activate();
					assertThrows(BasicException.class, () -> bag.pickupCustomerOrders("customer", List.of(order.id)));
					assertEquals("RECEIVED", f.status(order));
					assertTrue(f.receipts.getSharedTicketList().isEmpty());
				} catch (Exception ex) {
					throw new RuntimeException(ex);
				} finally {
					bag.deactivate();
				}
			});
		}
	}

	@Test
	void manualRemindersIdentifyTheirOriginalCustomersAcrossReassignmentAndAnotherPickup() throws Exception {
		try (Fixture f = new Fixture()) {
			var order = f.order("customer", "RECEIVED", null);
			var original = f.pickup
					.transfer("customer", List.of(order.id), new TicketInfo(), "original", false, true, "till", "0")
					.ticket();
			original.setCustomer(f.sales.loadCustomerExt("other"));
			assertEquals(List.of("Anna: Manual request"), CustomerOrderPickup.manualProducts(original));
			original.setCustomer(null);
			assertEquals(List.of("Anna: Manual request"), CustomerOrderPickup.manualProducts(original));
			assertTrue(f.receipts.saveSharedTicket("original", original, "till"));
			var next = f.order("other", "RECEIVED", null);
			var result = f.pickup.transfer("other", List.of(next.id), original, "original", true, true, "till", "0");
			assertEquals("original", result.sharedId(), "Keep the anonymous-sale append contract");
			assertEquals(List.of("Anna: Manual request", "Manual request"),
					CustomerOrderPickup.manualProducts(result.ticket()));
			assertEquals(List.of("Anna: Manual request", "Manual request"),
					CustomerOrderPickup.manualProducts(f.receipts.getSharedTicket("original")));
			result.ticket().setCustomer(null);
			assertEquals(List.of("Anna: Manual request", "Joana: Manual request"),
					CustomerOrderPickup.manualProducts(result.ticket()));
			assertEquals(1, f.receipts.getSharedTicketList().size());
		}
	}

	@Test
	void anEmptyPickupKeepsItsGuardedIdentityAcrossAccountNavigation() throws Exception {
		for (String change : List.of("none", "empty", "claim", "delete", "edit")) {
			try (Fixture f = new Fixture()) {
				var order = f.order("customer", "RECEIVED", null);
				SwingUtilities.invokeAndWait(() -> {
					Editor editor = new Editor();
					JTicketsBagShared bag = new JTicketsBagShared(f.app(), editor);
					try {
						bag.activate();
						assertNull(bag.getAccountTicketId(), "A fresh empty sale has no durable identity");
						var result = bag.pickupCustomerOrders("customer", List.of(order.id));
						String id = bag.getAccountTicketId();
						assertEquals(result.sharedId(), id);
						var snapshot = editor.ticket.copyTicket();
						assertTrue(bag.deactivate());
						switch (change) {
							case "claim" -> f.receipts.claimSharedTicket(id, "other-till");
							case "delete" -> {
								assertNotNull(f.receipts.claimSharedTicket(id, "other-till"));
								assertTrue(f.receipts.deleteSharedTicket(id, "other-till"));
							}
							case "edit" -> {
								var modified = f.receipts.reclaimParkedTicket(id, "other-till");
								modified.setProperty("ticket.note", "Changed elsewhere");
								assertTrue(f.receipts.parkSharedTicket(id, modified, "other-till"));
							}
						}
						bag.activate();
						if ("edit".equals(change)) {
							assertThrows(BasicException.class, () -> bag.restoreTicket(id, snapshot));
						} else if (!"none".equals(change) && !"empty".equals(change)) {
							assertFalse(bag.restoreTicket(id, snapshot));
						} else {
							assertTrue(bag.restoreTicket(id, snapshot));
							assertEquals(id, bag.getCurrentTicketId());
							if ("none".equals(change)) {
								editor.ticket.addLine(f.ticket().getLine(0));
								editor.listener.run();
							}
							assertEquals(1, f.receipts.getSharedTicketList().size());
							assertEquals("none".equals(change) ? 1 : 0, f.receipts.getSharedTicket(id).getLinesCount());
							bag.deleteTicket();
							assertTrue(f.receipts.getSharedTicketList().isEmpty());
							assertEquals("DELIVERED", f.status(order));
						}
					} catch (Exception ex) {
						throw new RuntimeException(ex);
					} finally {
						bag.deactivate();
					}
				});
			}
		}
	}

	@Test
	void appendsAllReceivedRequestsAndNeverReopensThem() throws Exception {
		try (Fixture f = new Fixture()) {
			ReplenishmentEntry first = f.order("customer", "RECEIVED", "product");
			ReplenishmentEntry second = f.order("customer", "RECEIVED", "product");
			ReplenishmentEntry pending = f.order("customer", "PENDING", "product");
			ReplenishmentEntry ordered = f.order("customer", "ORDERED", "product");
			ReplenishmentEntry other = f.order("other", "RECEIVED", "product");
			ReplenishmentEntry store = f.order(null, "RECEIVED", "product");
			TicketInfo original = f.ticket();
			assertTrue(f.receipts.saveSharedTicket("sale", original, "till"));
			var result = f.pickup.transfer("customer", List.of(first.id, second.id), original, "sale", false, true,
					"till", "0");
			assertEquals("sale", result.sharedId());
			assertEquals(1, original.getLinesCount(), "The live ticket is not mutated while preparing the draft");
			TicketInfo saved = f.receipts.getSharedTicket("sale");
			assertEquals("customer", saved.getCustomerId());
			assertEquals(3, saved.getLinesCount());
			for (int i = 1; i < 3; i++) {
				assertEquals("product", saved.getLine(i).getProductID());
				assertEquals(1, saved.getLine(i).getMultiply());
				assertEquals(10, saved.getLine(i).getPrice());
				assertEquals(0.21, saved.getLine(i).getTaxRate(), 0.00001);
			}
			assertEquals("DELIVERED", f.status(first));
			assertEquals("DELIVERED", f.status(second));
			assertEquals("PENDING", f.status(pending));
			assertEquals("ORDERED", f.status(ordered));
			assertEquals("RECEIVED", f.status(other));
			assertEquals("RECEIVED", f.status(store));
			assertThrows(BasicException.class, () -> f.pickup.transfer("customer", List.of(first.id, second.id), saved,
					"sale", false, true, "till", "0"));
			assertEquals(3, f.receipts.getSharedTicket("sale").getLinesCount());
			saved.removeLine(2);
			assertTrue(f.receipts.saveSharedTicket("sale", saved, "till"));
			assertTrue(f.receipts.deleteSharedTicket("sale", "till"));
			assertEquals("DELIVERED", f.status(first));
			assertEquals("DELIVERED", f.status(second));
		}
	}

	@Test
	void anyAssignedCustomerStartsANewSaleIncludingTheSameCustomer() throws Exception {
		for (String assigned : List.of("customer", "other")) {
			try (Fixture f = new Fixture()) {
				var order = f.order("customer", "RECEIVED", "product");
				TicketInfo original = f.ticket();
				original.setCustomer(f.sales.loadCustomerExt(assigned));
				assertTrue(f.receipts.saveSharedTicket("original", original, "till"));
				var result = f.pickup.transfer("customer", List.of(order.id), original, "original", false, true, "till",
						"0");
				assertNotEquals("original", result.sharedId());
				assertEquals(assigned, f.receipts.getSharedTicket("original").getCustomerId());
				assertEquals(1, f.receipts.getSharedTicket("original").getLinesCount());
				assertFalse(f.receipts.isSharedTicketOwned("original", "till"), "The old sale is parked");
				assertEquals("customer", result.ticket().getCustomerId());
				assertEquals(1, result.ticket().getLinesCount());
				assertEquals("0", result.ticket().getUser().getId());
				assertEquals(2, f.receipts.getSharedTicketList().size());
			}
		}
	}

	@Test
	void unresolvedManualProductsWarnWithoutBlockingTheOtherProducts() throws Exception {
		try (Fixture f = new Fixture()) {
			var known = f.order("customer", "RECEIVED", "product");
			var manual = f.order("customer", "RECEIVED", null);
			TicketInfo original = f.ticket();
			assertTrue(f.receipts.saveSharedTicket("sale", original, "till"));
			assertThrows(BasicException.class,
					() -> f.pickup.transfer("customer", List.of(known.id), original, "sale", false, true, "till", "0"),
					"Do not silently skip an order from a stale screen");
			assertEquals("RECEIVED", f.status(known));
			assertEquals("RECEIVED", f.status(manual));
			var result = f.pickup.transfer("customer", List.of(known.id, manual.id), original, "sale", false, true,
					"till", "0");
			assertEquals(List.of("Manual request"), result.manualProducts());
			assertEquals(result.manualProducts(),
					CustomerOrderPickup.manualProducts(f.receipts.getSharedTicket("sale")));
			assertEquals(2, result.ticket().getLinesCount(),
					"Do not invent a product line or price for the manual request");
			assertEquals(2, f.receipts.getSharedTicket("sale").getLinesCount());
			assertEquals("DELIVERED", f.status(known));
			assertEquals("DELIVERED", f.status(manual));
			assertThrows(BasicException.class, () -> f.pickup.transfer("customer", List.of(known.id, manual.id),
					original, "sale", false, true, "till", "0"));
			assertFalse(f.session.isTransaction());
		}
	}

	@Test
	void onlyUnresolvedProductsStillCreateANewSaleWhenTheCurrentSaleHasACustomer() throws Exception {
		try (Fixture f = new Fixture()) {
			var manual = f.order("customer", "RECEIVED", null);
			var missing = f.order("customer", "RECEIVED", "missing-product");
			TicketInfo original = f.ticket();
			original.setCustomer(f.sales.loadCustomerExt("customer"));
			assertTrue(f.receipts.saveSharedTicket("original", original, "till"));
			var result = f.pickup.transfer("customer", List.of(manual.id, missing.id), original, "original", false,
					true, "till", "0");
			assertNotEquals("original", result.sharedId());
			assertEquals("customer", result.ticket().getCustomerId());
			assertEquals(0, result.ticket().getLinesCount());
			assertEquals(0, f.receipts.getSharedTicket(result.sharedId()).getLinesCount());
			assertEquals(1, f.receipts.getSharedTicket("original").getLinesCount());
			assertFalse(f.receipts.isSharedTicketOwned("original", "till"));
			assertEquals(2, result.manualProducts().size());
			assertTrue(result.manualProducts().contains("Manual request"));
			assertTrue(result.manualProducts().contains("Requested product"));
			assertEquals("DELIVERED", f.status(manual));
			assertEquals("DELIVERED", f.status(missing));
		}
	}

	@Test
	void failedTicketPersistenceRollsBackEveryDelivery() throws Exception {
		try (Fixture f = new Fixture()) {
			var first = f.order("customer", "RECEIVED", "product");
			var second = f.order("customer", "RECEIVED", null);
			TicketInfo original = f.ticket();
			assertTrue(f.receipts.saveSharedTicket("sale", original, "other-till"));
			// Delivery updates run before the rejected save, exercising rollback
			// rather than merely failing product validation before any writes.
			assertThrows(BasicException.class, () -> f.pickup.transfer("customer", List.of(first.id, second.id),
					original, "sale", false, true, "till", "0"));
			assertEquals("RECEIVED", f.status(first));
			assertEquals("RECEIVED", f.status(second));
			assertEquals(1, f.receipts.getSharedTicket("sale").getLinesCount());
			assertTrue(f.receipts.isSharedTicketOwned("sale", "other-till"));
			assertFalse(f.session.isTransaction());
		}
	}

	@Test
	void aDeletedPersistedSourceCannotBeRecreatedByPickup() throws Exception {
		try (Fixture f = new Fixture()) {
			var order = f.order("customer", "RECEIVED", "product");
			TicketInfo original = f.ticket();
			assertTrue(f.receipts.saveSharedTicket("sale", original, "till"));
			assertTrue(f.receipts.deleteSharedTicket("sale", "till"));
			assertThrows(BasicException.class,
					() -> f.pickup.transfer("customer", List.of(order.id), original, "sale", true, true, "till", "0"));
			assertTrue(f.receipts.getSharedTicketList().isEmpty());
			assertEquals("RECEIVED", f.status(order));
			assertFalse(f.session.isTransaction());
		}
	}

	@Test
	void concurrentTillsCannotTransferTheSameRequestsTwice() throws Exception {
		try (Fixture f = new Fixture()) {
			var first = f.order("customer", "RECEIVED", "product");
			var second = f.order("customer", "RECEIVED", "product");
			List<String> ids = List.of(first.id, second.id);
			TicketInfo original = f.ticket();
			Session other = new Session(f.url, null, null);
			var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
			var ready = new java.util.concurrent.CountDownLatch(2);
			try {
				List<java.util.concurrent.Future<Boolean>> results = new ArrayList<>();
				for (Session session : List.of(f.session, other)) {
					results.add(executor.submit(() -> {
						DataLogicSales sales = new DataLogicSales();
						sales.init(session);
						DataLogicReceipts receipts = new DataLogicReceipts();
						receipts.init(session);
						DataLogicReplenishment orders = new DataLogicReplenishment() {
							@Override
							public List<ReplenishmentEntry> awaitingPickup(String customerId) throws BasicException {
								List<ReplenishmentEntry> found = super.awaitingPickup(customerId);
								ready.countDown();
								try {
									if (!ready.await(10, java.util.concurrent.TimeUnit.SECONDS))
										throw new BasicException("Both tills must read before either writes");
								} catch (InterruptedException ex) {
									Thread.currentThread().interrupt();
									throw new BasicException(ex);
								}
								return found;
							}
						};
						orders.init(session);
						try {
							new CustomerOrderPickup(session, sales, receipts, orders).transfer("customer", ids,
									original, UUID.randomUUID().toString(), false, true, "till", "0");
							return true;
						} catch (BasicException expected) {
							return false;
						}
					}));
				}
				int successes = 0;
				for (var result : results)
					if (result.get(45, java.util.concurrent.TimeUnit.SECONDS))
						successes++;
				assertEquals(1, successes);
				assertEquals(1, f.receipts.getSharedTicketList().size());
				assertEquals("DELIVERED", f.status(first));
				assertEquals("DELIVERED", f.status(second));
				assertFalse(f.session.isTransaction());
				assertFalse(other.isTransaction());
			} finally {
				executor.shutdownNow();
				other.close();
			}
		}
	}

	@Test
	void resumedSaleMustStillBeAvailableAndManualBarcodeCanResolve() throws Exception {
		try (Fixture f = new Fixture()) {
			var order = f.order("customer", "RECEIVED", null);
			try (var sql = f.session.getConnection()
					.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET MANUAL_EAN='pickup-code' WHERE ID=?")) {
				sql.setString(1, order.id);
				sql.executeUpdate();
			}
			try (var sql = f.session.getConnection()
					.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET UPDATED_AT=? WHERE ID=?")) {
				sql.setTimestamp(1, java.sql.Timestamp.valueOf("2026-12-26 12:34:56.123456"));
				sql.setString(2, order.id);
				sql.executeUpdate();
			}
			TicketInfo original = f.ticket();
			assertTrue(f.receipts.parkSharedTicket("sale", original, "till"));
			assertNotNull(f.receipts.claimSharedTicket("sale", "other-till"));
			assertThrows(BasicException.class,
					() -> f.pickup.transfer("customer", List.of(order.id), original, "sale", true, true, "till", "0"));
			assertTrue(f.receipts.isSharedTicketOwned("sale", "other-till"));
			assertEquals("RECEIVED", f.status(order));
			assertTrue(f.receipts.parkSharedTicket("sale", original, "other-till"));
			var result = f.pickup.transfer("customer", List.of(order.id), original, "sale", true, true, "till", "0");
			assertEquals(2, result.ticket().getLinesCount());
			assertEquals("product", result.ticket().getLine(1).getProductID());
			assertTrue(result.manualProducts().isEmpty(), "Resolvable manual barcodes need no warning");
			assertTrue(f.receipts.isSharedTicketOwned("sale", "till"));
		}
	}

	@Test
	void entirelyManualPickupKeepsTheEmptyCustomerSaleRecoverableAndCancellable() throws Exception {
		for (boolean park : new boolean[]{false, true}) {
			try (Fixture f = new Fixture()) {
				var order = f.order("customer", "RECEIVED", null);
				SwingUtilities.invokeAndWait(() -> {
					Editor editor = new Editor();
					JTicketsBagShared bag = new JTicketsBagShared(f.app(), editor);
					try {
						bag.activate();
						var result = bag.pickupCustomerOrders("customer", List.of(order.id));
						assertEquals(List.of("Manual request"), result.manualProducts());
						assertEquals("customer", editor.ticket.getCustomerId());
						assertEquals(0, editor.ticket.getLinesCount());
						assertEquals(0, f.receipts.getSharedTicket(result.sharedId()).getLinesCount());
						assertEquals("DELIVERED", f.status(order));
						if (park) {
							assertTrue(bag.deactivate());
							assertNull(f.receipts.getSharedTicketList().get(0).getHost());
							bag.activate();
							var resume = JTicketsBagShared.class.getDeclaredMethod("setActiveTicket", String.class);
							resume.setAccessible(true);
							resume.invoke(bag, result.sharedId());
							assertEquals("customer", editor.ticket.getCustomerId());
							assertEquals(0, editor.ticket.getLinesCount());
							assertEquals(List.of(List.of("Manual request")), editor.reminders);
							editor.ticket.addLine(f.ticket().getLine(0));
							editor.listener.run();
							assertEquals(1, f.receipts.getSharedTicket(result.sharedId()).getLinesCount(),
									"The cashier can add and persist the product after the warning");
							editor.ticket.removeLine(0);
							editor.listener.run();
							assertEquals(0, f.receipts.getSharedTicket(result.sharedId()).getLinesCount(),
									"Removing the last line is not explicit cancellation");
							assertTrue(bag.deactivate());
							bag.activate();
							resume.invoke(bag, result.sharedId());
							assertEquals(List.of(List.of("Manual request"), List.of("Manual request")),
									editor.reminders);
						}
						bag.deleteTicket();
						assertTrue(f.receipts.getSharedTicketList().isEmpty(),
								"Cancelling an empty pickup must not orphan it");
						assertEquals("DELIVERED", f.status(order));
					} catch (Exception ex) {
						throw new RuntimeException(ex);
					} finally {
						bag.deactivate();
					}
				});
			}
		}
	}

	@Test
	void sharedNavigationRecoversTheExactTicketAndSimplePickupIsRefusedWithoutWrites() throws Exception {
		for (boolean shared : new boolean[]{true, false}) {
			for (boolean assigned : new boolean[]{true, false}) {
				try (Fixture f = new Fixture()) {
					var order = f.order("customer", "RECEIVED", "product");
					SwingUtilities.invokeAndWait(() -> {
						Editor editor = new Editor();
						JTicketsBag bag = shared
								? new JTicketsBagShared(f.app(), editor)
								: new JTicketsBagSimple(f.app(), editor);
						try {
							bag.activate();
							editor.ticket.setUser(new UserInfo("0", "Cashier"));
							editor.ticket.addLine(f.ticket().getLine(0));
							if (assigned)
								editor.ticket.setCustomer(f.sales.loadCustomerExt("customer"));
							if (!shared) {
								TicketInfo source = editor.ticket;
								assertThrows(BasicException.class,
										() -> bag.pickupCustomerOrders("customer", List.of(order.id)));
								assertSame(source, editor.ticket);
								assertEquals(1, editor.ticket.getLinesCount());
								assertTrue(f.receipts.getSharedTicketList().isEmpty());
								assertEquals("RECEIVED", f.status(order));
								return;
							}
							assertTrue(bag.deactivate());
							bag.activate();
							assertEquals(0, editor.ticket.getLinesCount());
							bag.pickupCustomerOrders("customer", List.of(order.id));
							assertEquals(assigned ? 1 : 2, editor.ticket.getLinesCount());
							assertEquals("customer", editor.ticket.getCustomerId());
							assertEquals(assigned ? 2 : 1, f.receipts.getSharedTicketList().size());
							assertEquals("DELIVERED", f.status(order));
						} catch (Exception ex) {
							throw new RuntimeException(ex);
						} finally {
							bag.deactivate(); // Stops the shared bag's ownership timer.
						}
					});
				}
			}
		}
	}

	@Test
	void aFailedPickupRetainsTheSourceAcrossRepeatedNavigationAndRetry() throws Exception {
		for (boolean assigned : new boolean[]{false, true}) {
			try (Fixture f = new Fixture()) {
				var order = f.order("customer", "RECEIVED", "product");
				SwingUtilities.invokeAndWait(() -> {
					Editor editor = new Editor();
					JTicketsBagShared bag = new JTicketsBagShared(f.app(), editor);
					try {
						bag.activate();
						editor.ticket.addLine(f.ticket().getLine(0));
						if (assigned)
							editor.ticket.setCustomer(f.sales.loadCustomerExt("customer"));
						String originalId = bag.getCurrentTicketId();
						for (int attempt = 0; attempt < 2; attempt++) {
							assertTrue(bag.deactivate());
							bag.activate();
							assertThrows(BasicException.class,
									() -> bag.pickupCustomerOrders("customer", List.of("stale-order")));
							assertEquals("RECEIVED", f.status(order));
						}
						assertTrue(bag.deactivate());
						bag.activate();
						var result = bag.pickupCustomerOrders("customer", List.of(order.id));
						assertEquals(assigned ? 1 : 2, result.ticket().getLinesCount());
						if (assigned) {
							assertNotEquals(originalId, result.sharedId());
							assertEquals(1, f.receipts.getSharedTicket(originalId).getLinesCount());
						} else
							assertEquals(originalId, result.sharedId());
						assertEquals(assigned ? 2 : 1, f.receipts.getSharedTicketList().size());
					} catch (Exception ex) {
						throw new RuntimeException(ex);
					} finally {
						bag.deactivate();
					}
				});
			}
		}
	}

	@Test
	void retainedLinesUseTheAssignedCustomersTaxBeforePersistence() throws Exception {
		try (Fixture f = new Fixture()) {
			try (var sql = f.session.getConnection().createStatement()) {
				sql.executeUpdate("INSERT INTO TAXCUSTCATEGORIES (ID, NAME) VALUES ('pickup-special','Special')");
				sql.executeUpdate("INSERT INTO TAXES (ID, NAME, CATEGORY, CUSTCATEGORY, RATE) "
						+ "VALUES ('pickup-special','Special','pickup-tax','pickup-special',0.10)");
			}
			DataLogicSales sales = new DataLogicSales() {
				@Override
				public com.openbravo.pos.customers.CustomerInfoExt loadCustomerExt(String id) throws BasicException {
					var customer = super.loadCustomerExt(id);
					customer.setTaxCustomerID("pickup-special");
					return customer;
				}
			};
			sales.init(f.session);
			var order = f.order("customer", "RECEIVED", "product");
			TicketInfo original = f.ticket();
			assertEquals(0.21, original.getLine(0).getTaxRate(), 0.00001);
			var result = new CustomerOrderPickup(f.session, sales, f.receipts, f.orders).transfer("customer",
					List.of(order.id), original, "sale", false, true, "till", "0");
			TicketInfo saved = f.receipts.getSharedTicket("sale");
			for (int index = 0; index < result.ticket().getLinesCount(); index++) {
				assertEquals(0.10, result.ticket().getLine(index).getTaxRate(), 0.00001);
				assertEquals(result.ticket().getLine(index).getTaxRate(), saved.getLine(index).getTaxRate());
			}
			assertEquals(18.70, saved.getTotal(), 0.00001);
			assertEquals(result.ticket().getTotal(), saved.getTotal(), 0.00001);
		}
	}

	private static final class Editor implements TicketsEditor {
		TicketInfo ticket;
		Runnable listener;
		final List<List<String>> reminders = new ArrayList<>();
		public void showPickupReminder(TicketInfo ticket) {
			reminders.add(CustomerOrderPickup.manualProducts(ticket));
		}
		public TicketInfo getActiveTicket() {
			return ticket;
		}
		public void setActiveTicket(TicketInfo ticket, Object extension) {
			this.ticket = ticket;
		}
		public void setTicketChangeListener(Runnable listener) {
			this.listener = listener;
		}
	}

	private static final class Fixture implements AutoCloseable {
		final String url;
		final Session session;
		final DataLogicSales sales = new DataLogicSales();
		final DataLogicReceipts receipts = new DataLogicReceipts();
		final DataLogicReplenishment orders = new DataLogicReplenishment();
		final CustomerOrderPickup pickup;

		Fixture() throws Exception {
			url = "jdbc:derby:memory:pickup" + UUID.randomUUID() + ";create=true";
			DatabaseMigrator.migrate(url, null, null);
			session = new Session(url, null, null);
			sales.init(session);
			receipts.init(session);
			orders.init(session);
			pickup = new CustomerOrderPickup(session, sales, receipts, orders);
			try (var sql = session.getConnection().createStatement()) {
				sql.executeUpdate("INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME, VISIBLE, CURDEBT) "
						+ "VALUES ('customer','pickup-customer','Anna',1,0), ('other','pickup-other','Joana',1,0)");
				sql.executeUpdate("INSERT INTO TAXCATEGORIES (ID, NAME) VALUES ('pickup-tax','Pickup tax')");
				sql.executeUpdate("INSERT INTO TAXES (ID, NAME, CATEGORY, RATE) "
						+ "VALUES ('pickup-tax','Pickup tax','pickup-tax',0.21)");
				sql.executeUpdate(
						"INSERT INTO PRODUCTS (ID, REFERENCE, CODE, NAME, PRICEBUY, PRICESELL, CATEGORY, TAXCAT) "
								+ "VALUES ('product','pickup-ref','pickup-code','Requested product',5,10,'gift-vouchers','pickup-tax')");
			}
		}

		ReplenishmentEntry order(String customer, String status, String product) throws Exception {
			ReplenishmentEntry entry = new ReplenishmentEntry();
			entry.productId = product;
			entry.name = "Requested product";
			entry.customerId = customer;
			entry.customerName = "Anna";
			entry.manualDescription = product == null ? "Manual request" : null;
			entry.createdBy = "0";
			orders.add(entry);
			if (!"PENDING".equals(status))
				orders.updateStatus(entry.id, status, "0");
			return entry;
		}

		String status(ReplenishmentEntry entry) throws Exception {
			return orders.list("", "ALL", "ALL").stream().filter(e -> e.id.equals(entry.id)).findFirst()
					.orElseThrow().status;
		}

		TicketInfo ticket() throws Exception {
			TicketInfo ticket = new TicketInfo();
			ticket.setUser(new UserInfo("0", "Cashier"));
			ticket.addLine(new TicketLineInfo("Existing purchase", "pickup-tax", 1, 7,
					new TaxesLogic(sales.getTaxList().list()).getTaxInfo("pickup-tax", ticket.getDate(), null)));
			return ticket;
		}

		AppView app() {
			return app(true);
		}

		AppView app(boolean allowReplenishment) {
			AppConfig config = new AppConfig();
			config.setProperty("terminal.id", "pickup-till");
			AppUser user = new AppUser("0", "Cashier", null, null, AppUser.ROLE_SELLER, null) {
				@Override
				public boolean hasPermission(String permission) {
					return allowReplenishment || !ReplenishmentPanel.class.getName().equals(permission);
				}
			};
			AppUserView view = (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{AppUserView.class},
					(proxy, method, args) -> method.getName().equals("getUser") ? user : null);
			DataLogicSystem system = new DataLogicSystem();
			system.init(session);
			return (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> switch (method.getName()) {
						case "getSession" -> session;
						case "getDeviceTicket" -> new com.openbravo.pos.printer.DeviceTicket();
						case "getAppUserView" -> view;
						case "getProperties" -> config;
						case "getBean" -> args[0] == DataLogicSales.class
								? sales
								: args[0] == DataLogicReceipts.class
										? receipts
										: args[0] == DataLogicReplenishment.class ? orders : system;
						default -> null;
					});
		}

		public void close() throws Exception {
			session.close();
			// Closing the last connection does not release a Derby memory DB.
			// Do not retain our fully migrated fixtures for the entire test lane.
			try {
				java.sql.DriverManager.getConnection(url.replace(";create=true", ";drop=true")).close();
				fail("Derby reports successful database drop with SQLState 08006");
			} catch (java.sql.SQLException ex) {
				if (!"08006".equals(ex.getSQLState()))
					throw ex;
			}
		}
	}
}
