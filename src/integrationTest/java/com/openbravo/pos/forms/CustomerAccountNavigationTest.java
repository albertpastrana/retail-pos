package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.assertThat;

import com.openbravo.data.loader.Session;
import com.openbravo.pos.customers.CustomerInfoExt;
import com.openbravo.pos.customers.CustomersPanel;
import com.openbravo.pos.customers.DataLogicCustomers;
import com.openbravo.pos.inventory.DataLogicReplenishment;
import com.openbravo.pos.sales.DataLogicReceipts;
import com.openbravo.pos.sales.JPanelTicketSales;
import com.openbravo.pos.sales.TicketsEditor;
import com.openbravo.pos.sales.shared.JTicketsBagShared;
import com.openbravo.pos.ticket.TicketInfo;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.lang.reflect.Proxy;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.junit.jupiter.api.Test;

class CustomerAccountNavigationTest {
	@Test
	void statementReloadsAfterAnotherTillCollectsAndWithholdsPrintingOnReadFailure() throws Exception {
		try (var fixture = new Fixture()) {
			String customer = CustomerVisitIT.customer(fixture.session);
			CustomerVisitIT.sale(fixture.sales, customer, 1, 50);
			var permissions = AppUser.class.getDeclaredField("m_apermissions");
			permissions.setAccessible(true);
			Object originalPermissions = permissions.get(fixture.user);
			permissions.set(fixture.user, new java.util.HashSet<>(java.util.List.of(CustomersPanel.class.getName())));
			var printerAccess = new java.util.concurrent.atomic.AtomicInteger();
			AppView app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> {
						if (method.getName().equals("getDeviceTicket")) {
							printerAccess.incrementAndGet();
							return null;
						}
						if (method.getName().equals("getBean") && args[0] == DataLogicSystem.class)
							throw new BeanFactoryException("Synthetic unavailable printer");
						try {
							return method.invoke(fixture.app, args);
						} catch (java.lang.reflect.InvocationTargetException exception) {
							throw exception.getCause();
						}
					});
			var account = edt(() -> new com.openbravo.pos.customers.CustomerAccountPanel(app,
					fixture.sales.loadCustomerExt(customer), () -> {
					}));
			assertThat(((com.openbravo.pos.customers.CustomerAccount) field(account, "account")).storedBalance())
					.isEqualByComparingTo("50");
			var otherSession = new Session(fixture.dropUrl.replace(";drop=true", ""), null, null);
			TicketInfo collected;
			try {
				var otherSales = new DataLogicSales();
				otherSales.init(otherSession);
				var visit = new com.openbravo.pos.customers.CustomerVisit(otherSession, otherSales);
				collected = CustomerVisitIT.settle(visit, customer, visit.load(customer), java.util.List.of(), 20)
						.collection();
				try (var sql = otherSession.getConnection()
						.prepareStatement("UPDATE CUSTOMERS SET MAXDEBT = 725 WHERE ID = ?")) {
					sql.setString(1, customer);
					sql.executeUpdate();
				}
			} finally {
				otherSession.close();
			}
			edt(() -> {
				assertThat(findButton(account, AppLocal.getIntString("customer.visit.action")).isEnabled()).isFalse();
				findButton(account, AppLocal.getIntString("customer.account.statement")).doClick(0);
				var refreshed = (com.openbravo.pos.customers.CustomerAccount) field(account, "account");
				assertThat(refreshed.storedBalance()).isEqualByComparingTo("30");
				assertThat(refreshed.movements()).hasSize(2);
				assertAccountView(account, "30", 2, false);
				assertThat(((javax.swing.JLabel) field(account, "limit")).getText()).endsWith(
						com.openbravo.pos.customers.CustomerAccountPrint.amount(new java.math.BigDecimal("725")));
				var staleCustomer = new CustomerInfoExt(customer);
				staleCustomer.setName("Fictional statement customer");
				staleCustomer.setMaxdebt(1.0);
				String statement = com.openbravo.pos.customers.CustomerAccountPrint.document(staleCustomer, refreshed,
						null);
				assertThat(statement).contains(
						com.openbravo.pos.customers.CustomerAccountPrint.amount(new java.math.BigDecimal("725")));
				assertThat(statement).doesNotContain(
						AppLocal.getIntString("customer.account.limit") + " " + staleCustomer.printMaxDebt());
				assertThat(printerAccess.get()).isEqualTo(1);
				return null;
			});
			permissions.set(fixture.user, originalPermissions);
			for (boolean newDebt : new boolean[]{false, true}) {
				var changingSession = new Session(fixture.dropUrl.replace(";drop=true", ""), null, null);
				try {
					var otherSales = new DataLogicSales();
					otherSales.init(changingSession);
					if (newDebt)
						CustomerVisitIT.sale(otherSales, customer, 1, 12);
					else {
						var visit = new com.openbravo.pos.customers.CustomerVisit(changingSession, otherSales);
						CustomerVisitIT.settle(visit, customer, visit.load(customer), java.util.List.of(), 30);
					}
				} finally {
					changingSession.close();
				}
				edt(() -> {
					findButton(account, AppLocal.getIntString("customer.account.statement")).doClick(0);
					assertAccountView(account, newDebt ? "12" : "0", newDebt ? 4 : 3, newDebt);
					return null;
				});
			}
			int accessesBeforeFailure = printerAccess.get();
			edt(() -> {
				var latest = (com.openbravo.pos.customers.CustomerAccount) field(account, "account");
				var staleCustomer = new CustomerInfoExt(customer);
				staleCustomer.setName("Fictional collection customer");
				staleCustomer.setMaxdebt(1.0);
				String receipt = com.openbravo.pos.customers.CustomerAccountPrint.document(staleCustomer, latest,
						collected);
				assertThat(receipt).contains(AppLocal.getIntString("customer.account.limit") + " "
						+ com.openbravo.pos.customers.CustomerAccountPrint.amount(new java.math.BigDecimal("725")));
				assertThat(receipt).contains(AppLocal.getIntString("customer.debt") + " "
						+ com.openbravo.pos.customers.CustomerAccountPrint.amount(new java.math.BigDecimal("30")));
				assertThat(latest.storedBalance()).isEqualByComparingTo("12");
				return null;
			});
			var physical = fixture.session.getConnection();
			var connection = Session.class.getDeclaredField("m_c");
			connection.setAccessible(true);
			connection.set(fixture.session, Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[]{java.sql.Connection.class}, (proxy, method, args) -> {
						if (method.getName().equals("prepareStatement")
								&& ((String) args[0]).startsWith("SELECT R.DATENEW"))
							throw new java.sql.SQLException("Injected statement reload failure");
						try {
							return method.invoke(physical, args);
						} catch (java.lang.reflect.InvocationTargetException exception) {
							throw exception.getCause();
						}
					}));
			try {
				edt(() -> {
					findButton(account, AppLocal.getIntString("customer.account.statement")).doClick(0);
					assertThat(printerAccess.get()).isEqualTo(accessesBeforeFailure);
					assertThat(((javax.swing.JLabel) field(account, "state")).getText())
							.isEqualTo(AppLocal.getIntString("customer.account.loaderror"));
					return null;
				});
			} finally {
				connection.set(fixture.session, physical);
			}
		}
	}

	private static void assertAccountView(com.openbravo.pos.customers.CustomerAccountPanel account, String debt,
			int movements, boolean canCollect) throws Exception {
		assertThat(((javax.swing.JLabel) field(account, "balance")).getText())
				.endsWith(com.openbravo.pos.customers.CustomerAccountPrint.amount(new java.math.BigDecimal(debt)));
		JPanel content = (JPanel) field(account, "content");
		var ledger = (javax.swing.JScrollPane) ((java.awt.BorderLayout) content.getLayout())
				.getLayoutComponent(java.awt.BorderLayout.CENTER);
		assertThat(((javax.swing.JTable) ledger.getViewport().getView()).getRowCount()).isEqualTo(movements);
		assertThat(findButton(account, AppLocal.getIntString("customer.visit.action")).isEnabled())
				.isEqualTo(canCollect);
	}

	@Test
	void mixedVoucherAndCashArePreparedWithoutWritesAndSavedAsOneReceipt() throws Exception {
		try (var fixture = new Fixture()) {
			String code = CustomerVisitIT.issueAccountVoucher(fixture.session, fixture.sales);
			String customer = CustomerVisitIT.customer(fixture.session);
			CustomerVisitIT.sale(fixture.sales, customer, 1, 50);
			edt(() -> {
				var panel = new com.openbravo.pos.customers.CustomerVisitPanel(fixture.app,
						fixture.sales.loadCustomerExt(customer), () -> {
						}, () -> {
						});
				((javax.swing.JToggleButton) field(panel, "paperVoucher")).doClick(0);
				((javax.swing.JTextField) field(panel, "voucherCode")).setText(code);
				((javax.swing.JTextField) field(panel, "partial")).setText("20");
				((javax.swing.JButton) field(panel, "addPart")).doClick(0);
				assertThat(fixture.sales.findGiftVoucher(code).getBalance()).isEqualTo(30);
				assertThat(fixture.sales.loadCustomerExt(customer).getCurdebt()).isEqualTo(50);
				assertThat(((javax.swing.JToggleButton) field(panel, "cash")).isSelected()).isTrue();
				assertThat(((javax.swing.JTextField) field(panel, "partial")).getText()).contains("30");
				((javax.swing.JButton) field(panel, "undoPart")).doClick(0);
				assertThat(((java.util.List<?>) field(panel, "stagedPayments"))).isEmpty();
				assertThat(((javax.swing.JToggleButton) field(panel, "paperVoucher")).isSelected()).isTrue();
				assertThat(((javax.swing.JTextField) field(panel, "voucherCode")).getText()).isEqualTo(code);
				((javax.swing.JButton) field(panel, "addPart")).doClick(0);
				((javax.swing.JTextField) field(panel, "cashGiven")).setText("35");
				((javax.swing.JButton) field(panel, "addPart")).doClick(0);
				((javax.swing.JToggleButton) field(panel, "card")).doClick(0);
				var change = (javax.swing.JLabel) field(panel, "change");
				assertThat(change.getText()).isEqualTo(
						com.openbravo.pos.customers.CustomerAccountPrint.amount(new java.math.BigDecimal("5")));
				assertThat(change.isVisible()).isTrue();
				assertThat(change.getParent().isVisible()).isTrue();
				var permissions = AppUser.class.getDeclaredField("m_apermissions");
				permissions.setAccessible(true);
				Object originalPermissions = permissions.get(fixture.user);
				permissions.set(fixture.user, new java.util.HashSet<>(java.util.List.of("payment.cash")));
				invoke(panel, "update");
				assertThat(((javax.swing.JButton) field(panel, "confirm")).isEnabled()).isFalse();
				assertThat(fixture.sales.findGiftVoucher(code).getBalance()).isEqualTo(30);
				permissions.set(fixture.user, originalPermissions);
				invoke(panel, "update");
				((javax.swing.JButton) field(panel, "confirm")).doClick(0);
				assertThat(panel.getResult()).isNotNull();
				assertThat(panel.getResult().collection().getPayments()).extracting(payment -> payment.getName())
						.containsExactly("paperin", "cash", "debtpaid");
				assertThat(fixture.sales.findGiftVoucher(code).getBalance()).isEqualTo(10);
				assertThat(com.openbravo.pos.customers.CustomerAccount
						.money(fixture.sales.loadCustomerExt(customer).getCurdebt())).isZero();
				return null;
			});
		}
	}

	@Test
	void plainCollectionsPreserveTenderPermissionsWithoutFullSalePermission() throws Exception {
		try (var fixture = new Fixture()) {
			String code = CustomerVisitIT.issueAccountVoucher(fixture.session, fixture.sales);
			for (String tender : new String[]{"cash", "paper"}) {
				String customer = CustomerVisitIT.customer(fixture.session);
				CustomerVisitIT.sale(fixture.sales, customer, 1, 50);
				var permissions = AppUser.class.getDeclaredField("m_apermissions");
				permissions.setAccessible(true);
				permissions.set(fixture.user, new java.util.HashSet<>(java.util.List.of("payment." + tender,
						"sales.RefundTicket", "com.openbravo.pos.sales.JPanelTicketEdits")));
				edt(() -> {
					var account = new com.openbravo.pos.customers.CustomerAccountPanel(fixture.app,
							fixture.sales.loadCustomerExt(customer), () -> {
							});
					assertThat(findButton(account, AppLocal.getIntString("customer.visit.action")).isEnabled())
							.isTrue();
					var panel = new com.openbravo.pos.customers.CustomerVisitPanel(fixture.app,
							fixture.sales.loadCustomerExt(customer), () -> {
							}, () -> {
							});
					assertThat(((javax.swing.JTable) field(panel, "table")).getRowCount()).isZero();
					var confirm = (javax.swing.JButton) field(panel, "confirm");
					if (tender.equals("paper")) {
						assertThat(((javax.swing.JToggleButton) field(panel, "paperVoucher")).isSelected()).isTrue();
						assertThat(((javax.swing.JToggleButton) field(panel, "externalVoucher")).isVisible()).isFalse();
						assertThat(confirm.isEnabled()).isFalse();
						((javax.swing.JTextField) field(panel, "voucherCode")).setText("missing-voucher");
						confirm.doClick(0);
						assertThat(panel.getResult()).isNull();
						((javax.swing.JTextField) field(panel, "voucherCode")).setText(code);
						confirm.doClick(0); // 50 cannot be redeemed from the 30 voucher.
						assertThat(panel.getResult()).isNull();
						assertThat(fixture.sales.findGiftVoucher(code).getBalance()).isEqualTo(30);
						((javax.swing.JTextField) field(panel, "partial")).setText("20");
					}
					assertThat(confirm.isEnabled()).isTrue();
					Object grantedPermissions = permissions.get(fixture.user);
					permissions.set(fixture.user, new java.util.HashSet<>(
							java.util.List.of("payment." + tender, CustomersPanel.class.getName())));
					var readOnlyAccount = new com.openbravo.pos.customers.CustomerAccountPanel(fixture.app,
							fixture.sales.loadCustomerExt(customer), () -> {
							});
					assertThat(findButton(readOnlyAccount, AppLocal.getIntString("customer.visit.action")).isEnabled())
							.isFalse();
					invoke(panel, "update");
					assertThat(confirm.isEnabled()).isFalse();
					invoke(panel, "save");
					assertThat(panel.getResult()).isNull();
					permissions.set(fixture.user, new java.util.HashSet<>(java.util.List.of("payment." + tender,
							CustomersPanel.class.getName(), "com.openbravo.pos.sales.JPanelTicketEdits")));
					invoke(panel, "update");
					assertThat(confirm.isEnabled()).as("receipt history alone cannot collect").isFalse();
					invoke(panel, "save");
					assertThat(panel.getResult()).isNull();
					permissions.set(fixture.user, new java.util.HashSet<>(java.util.List.of("payment." + tender,
							"com.openbravo.pos.sales.JPanelTicketEdits", "sales.EditTicket")));
					invoke(panel, "update");
					assertThat(confirm.isEnabled()).as("receipt edit authority can collect without sales.Total")
							.isTrue();
					permissions.set(fixture.user, grantedPermissions);
					invoke(panel, "update");
					confirm.doClick(0);
					assertThat(panel.getResult()).isNotNull();
					if (tender.equals("paper")) {
						assertThat(fixture.sales.findGiftVoucher(code).getBalance()).isEqualTo(10);
						assertThat(panel.getResult().collection().getPayments())
								.filteredOn(payment -> "paperin".equals(payment.getName())).singleElement()
								.satisfies(payment -> assertThat(payment.getTransactionID()).isEqualTo(code));
					}
					return null;
				});
			}
		}
	}

	@Test
	void replacingAnOwnershipRejectedDraftRestartsMonitoring() throws Exception {
		try (var fixture = new Fixture()) {
			String customer = CustomerVisitIT.customer(fixture.session);
			var source = CustomerVisitIT.sale(fixture.sales, customer, 1, 50);
			edt(() -> {
				for (String replacement : new String[]{"edit", "delete"}) {
					var editor = new Editor();
					var bag = new JTicketsBagShared(fixture.app, editor);
					bag.activate();
					try {
						editor.ticket.addLine(source.getLine(0).copyTicketLine());
						editor.changed.run();
						String rejected = bag.getCurrentTicketId();
						fixture.receipts.claimSharedTicket(rejected, "other-till");
						assertThat(closingDialogs(bag::deactivate)).isFalse();
						var timer = (Timer) field(bag, "ownershipTimer");
						assertThat(timer.isRunning()).isFalse();
						closingDialogs(() -> {
							if (replacement.equals("edit"))
								editor.changed.run();
							else
								bag.deleteTicket();
							return null;
						});
						assertThat(bag.getCurrentTicketId()).isNotEqualTo(rejected);
						assertThat(timer.isRunning()).isTrue();
						editor.ticket.addLine(source.getLine(0).copyTicketLine());
						editor.changed.run();
						String fresh = bag.getCurrentTicketId();
						fixture.receipts.claimSharedTicket(fresh, "other-till");
						for (var listener : timer.getActionListeners())
							listener.actionPerformed(new java.awt.event.ActionEvent(timer, 0, "test ownership tick"));
						assertThat(bag.getCurrentTicketId()).isNotEqualTo(fresh);
						assertThat(timer.isRunning()).isTrue();
					} finally {
						((Timer) field(bag, "ownershipTimer")).stop();
					}
				}
				return null;
			});
		}
	}

	@Test
	void pendingAccountSurvivesAnObsoleteFirstLoadWithoutOverwritingNewEdits() throws Exception {
		try (var fixture = new Fixture()) {
			String previous = CustomerVisitIT.customer(fixture.session);
			String requested = CustomerVisitIT.customer(fixture.session);
			CustomerVisitIT.sale(fixture.sales, previous, 1, 50);
			CustomerVisitIT.sale(fixture.sales, requested, 1, 50);
			CustomersPanel panel = edt(() -> {
				var screen = new CustomersPanel();
				screen.init(fixture.app);
				var show = CustomersPanel.class.getDeclaredMethod("showCustomer", CustomerInfoExt.class);
				show.setAccessible(true);
				show.invoke(screen, fixture.sales.loadCustomerExt(previous));
				return screen;
			});
			for (boolean dirty : new boolean[]{false, true}) {
				fixture.customers.delayNextLoad();
				String target = dirty ? previous : requested;
				edt(() -> {
					var staleAccount = (com.openbravo.pos.customers.CustomerAccountPanel) ((JPanel) field(panel,
							"accountTab")).getComponent(0);
					JPanelTicketSales.requestCustomerAccount(fixture.owner, target, null, new TicketInfo());
					panel.activate();
					assertThat(findButton((JPanel) field(panel, "accountTab"),
							AppLocal.getIntString("customer.account.statement"))).isNull();
					findButton(staleAccount, AppLocal.getIntString("customer.account.statement")).doClick(0);
					findButton(staleAccount, AppLocal.getIntString("customer.visit.action")).doClick(0);
					assertThat(field(panel, "activeVisit")).isNull();
					return null;
				});
				assertThat(fixture.customers.entered.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
				var obsoleteDone = new java.util.concurrent.CountDownLatch(1);
				edt(() -> {
					((javax.swing.SwingWorker<?, ?>) field(panel, "customerLoad")).addPropertyChangeListener(event -> {
						if ("state".equals(event.getPropertyName())
								&& event.getNewValue() == javax.swing.SwingWorker.StateValue.DONE)
							obsoleteDone.countDown();
					});
					return null;
				});
				try {
					edt(() -> {
						if (dirty)
							((javax.swing.JTextField) field(panel, "name")).setText("New edit while account loads");
						panel.activate();
						return null;
					});
					awaitLoaded(panel);
					edt(() -> {
						assertThat(((CustomerInfoExt) field(panel, "selected")).getId()).isEqualTo(requested);
						if (dirty) {
							assertThat(((javax.swing.JTextField) field(panel, "name")).getText())
									.isEqualTo("New edit while account loads");
							assertThat(field(panel, "requestedCustomerId")).isEqualTo(previous);
							assertThat(findButton((JPanel) field(panel, "accountTab"),
									AppLocal.getIntString("customer.account.statement"))).isNull();
							((javax.swing.JTextField) field(panel, "name"))
									.setText((String) field(panel, "originalName"));
							invoke(panel, "loadCustomers");
						} else {
							assertThat(field(panel, "requestedCustomerId")).isNull();
						}
						return null;
					});
					if (dirty) {
						awaitLoaded(panel);
						edt(() -> {
							assertThat(((CustomerInfoExt) field(panel, "selected")).getId()).isEqualTo(previous);
							assertThat(field(panel, "requestedCustomerId")).isNull();
							return null;
						});
					}
				} finally {
					fixture.customers.release.countDown();
					assertThat(fixture.customers.exited.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
					assertThat(obsoleteDone.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
				}
				edt(() -> {
					assertThat(((CustomerInfoExt) field(panel, "selected")).getId())
							.isEqualTo(dirty ? previous : requested);
					assertThat(((javax.swing.JLabel) field(panel, "state")).getText())
							.isNotEqualTo(AppLocal.getIntString("customers.screen.loadError"));
					return null;
				});
			}
			fixture.customers.delayNextLoad();
			edt(() -> {
				JPanelTicketSales.requestCustomerAccount(fixture.owner, requested, null, new TicketInfo());
				panel.activate();
				return null;
			});
			assertThat(fixture.customers.entered.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			fixture.customers.release.countDown();
			awaitLoaded(panel);
			edt(() -> {
				assertThat(field(panel, "requestedCustomerId")).isEqualTo(requested);
				assertThat(findButton((JPanel) field(panel, "accountTab"),
						AppLocal.getIntString("customer.account.statement"))).isNull();
				assertThat(field(panel, "activeVisit")).isNull();
				// Explicit list selection acknowledges switching away from the request.
				assertThat(((javax.swing.JTable) field(panel, "table")).getSelectedRow()).isEqualTo(-1);
				var select = CustomersPanel.class.getDeclaredMethod("selectId", String.class);
				select.setAccessible(true);
				select.invoke(panel, previous);
				assertThat(field(panel, "requestedCustomerId")).isNull();
				assertThat(((CustomerInfoExt) field(panel, "selected")).getId()).isEqualTo(previous);
				assertThat(findButton((JPanel) field(panel, "accountTab"),
						AppLocal.getIntString("customer.account.statement"))).isNotNull();
				return null;
			});
			try (var sql = fixture.session.getConnection()
					.prepareStatement("UPDATE CUSTOMERS SET VISIBLE = ? WHERE ID = ?")) {
				sql.setBoolean(1, false);
				sql.setString(2, previous);
				sql.executeUpdate();
			}
			for (int refresh = 0; refresh < 2; refresh++) {
				edt(() -> {
					invoke(panel, "loadCustomers");
					return null;
				});
				awaitLoaded(panel);
				edt(() -> {
					assertThat(((javax.swing.JTable) field(panel, "table")).getRowCount()).isPositive();
					assertThat(((javax.swing.JTable) field(panel, "table")).getSelectedRow()).isEqualTo(-1);
					assertThat(field(panel, "selected")).isNull();
					assertThat(findButton((JPanel) field(panel, "accountTab"),
							AppLocal.getIntString("customer.account.statement"))).isNull();
					return null;
				});
			}
		}
	}

	@Test
	void changedAndReparkedSalesCannotSilentlyReplaceTheAccountSnapshot() throws Exception {
		try (var fixture = new Fixture()) {
			String customer = CustomerVisitIT.customer(fixture.session);
			String other = CustomerVisitIT.customer(fixture.session);
			var snapshot = CustomerVisitIT.sale(fixture.sales, customer, 2, 50).copyTicket();
			String host = fixture.config.getHost();
			edt(() -> {
				var editor = new Editor();
				var bag = new JTicketsBagShared(fixture.app, editor);
				bag.activate();
				String initialId = bag.getCurrentTicketId();
				var initialTicket = editor.ticket;
				try {
					for (String change : new String[]{"customer", "quantity", "price", "line", "ticket"}) {
						String id = "changed-" + change;
						fixture.receipts.saveSharedTicket(id, snapshot, host);
						fixture.receipts.parkSharedTicket(id, snapshot, host);
						var modified = fixture.receipts.reclaimParkedTicket(id, "other-till");
						switch (change) {
							case "customer" -> modified.setCustomer(fixture.sales.loadCustomerExt(other));
							case "quantity" -> modified.getLine(0).setMultiply(3);
							case "price" -> modified.getLine(0).setPrice(75);
							case "line" -> modified.getLine(0).setProperty("product.name", "Changed fictional item");
							case "ticket" -> modified.setProperty("ticket.note", "Changed elsewhere");
						}
						assertThat(fixture.receipts.parkSharedTicket(id, modified, "other-till")).isTrue();
						var failure = org.junit.jupiter.api.Assertions.assertThrows(
								com.openbravo.basic.BasicException.class, () -> bag.restoreTicket(id, snapshot));
						assertThat(failure.getMessage())
								.contains(AppLocal.getIntString("customer.account.salechanged"));
						assertThat(bag.getCurrentTicketId()).isEqualTo(initialId);
						assertThat(editor.ticket).isSameAs(initialTicket);
						assertThat(fixture.receipts.getSharedTicketList().stream().filter(row -> row.getId().equals(id))
								.findFirst().orElseThrow().getHost()).isNull();
					}
					fixture.receipts.saveSharedTicket("unchanged", snapshot, host);
					fixture.receipts.parkSharedTicket("unchanged", snapshot, host);
					var taxValidator = new JPanelTicketSales() {
						@Override
						public boolean restoreTicket(String id, TicketInfo ticket)
								throws com.openbravo.basic.BasicException {
							validateAccountRestore(ticket);
							return true;
						}
					};
					var taxLogic = com.openbravo.pos.sales.JPanelTicket.class.getDeclaredField("taxeslogic");
					taxLogic.setAccessible(true);
					taxLogic.set(taxValidator,
							new com.openbravo.pos.sales.TaxesLogic(java.util.List
									.of(new com.openbravo.pos.ticket.TaxInfo("current-tax", "Fictional new tax", "000",
											new java.util.Date(0), null, null, 0.21, false, 0))));
					editor.taxValidator = taxValidator;
					var taxFailure = org.junit.jupiter.api.Assertions.assertThrows(
							com.openbravo.basic.BasicException.class, () -> bag.restoreTicket("unchanged", snapshot));
					assertThat(taxFailure.getMessage()).contains(AppLocal.getIntString("customer.account.taxchanged"));
					assertThat(bag.getCurrentTicketId()).isEqualTo(initialId);
					assertThat(editor.ticket).isSameAs(initialTicket);
					assertThat(fixture.receipts.getSharedTicketList().stream()
							.filter(row -> row.getId().equals("unchanged")).findFirst().orElseThrow().getHost())
							.isNull();
					var detached = snapshot.copyTicket();
					detached.setCustomer(null);
					assertThat(taxValidator.restoreItemsWithoutCustomer(detached)).isTrue();
					assertThat(detached.getLine(0).getTaxInfo().getId()).isEqualTo("current-tax");
					assertThat(snapshot.getLine(0).getTaxInfo().getId()).isNotEqualTo("current-tax");
					var rootTax = snapshot.getLine(0).getTaxInfo();
					var compound = snapshot.copyTicket();
					taxLogic.set(taxValidator,
							new com.openbravo.pos.sales.TaxesLogic(java.util.List.of(rootTax,
									new com.openbravo.pos.ticket.TaxInfo("leaf", "Fictional child", "000",
											new java.util.Date(0), null, rootTax.getId(), 0.1, false, 1))));
					compound.setProperty("account.restore.taxBreakdown", taxValidator.accountTaxBreakdown(compound));
					fixture.receipts.saveSharedTicket("compound", compound, host);
					fixture.receipts.parkSharedTicket("compound", compound, host);
					taxLogic.set(taxValidator,
							new com.openbravo.pos.sales.TaxesLogic(java.util.List.of(rootTax,
									new com.openbravo.pos.ticket.TaxInfo("leaf", "Fictional child", "000",
											new java.util.Date(0), null, rootTax.getId(), 0.2, false, 1))));
					var compoundFailure = org.junit.jupiter.api.Assertions.assertThrows(
							com.openbravo.basic.BasicException.class, () -> bag.restoreTicket("compound", compound));
					assertThat(compoundFailure.getMessage())
							.contains(AppLocal.getIntString("customer.account.taxchanged"));
					assertThat(editor.ticket).isSameAs(initialTicket);
					assertThat(fixture.receipts.getSharedTicketList().stream()
							.filter(row -> row.getId().equals("compound")).findFirst().orElseThrow().getHost())
							.isNull();
					taxLogic.set(taxValidator, new com.openbravo.pos.sales.TaxesLogic(
							java.util.List.of(snapshot.getLine(0).getTaxInfo())));
					assertThat(bag.restoreTicket("unchanged", snapshot)).isTrue();
					assertThat(editor.ticket.getLinesCount()).isEqualTo(2);
					assertThat(editor.ticket.getCustomerId()).isEqualTo(customer);
				} finally {
					((Timer) field(bag, "ownershipTimer")).stop();
				}
				return null;
			});
		}
	}

	@Test
	void failedCustomerReloadRollsBackTheClaimAndKeepsBothRestoreModesRetryable() throws Exception {
		try (var fixture = new Fixture()) {
			String customer = CustomerVisitIT.customer(fixture.session);
			CustomerVisitIT.sale(fixture.sales, customer, 2, 50);
			var snapshot = new TicketInfo();
			snapshot.setCustomer(fixture.sales.loadCustomerExt(customer));
			var original = CustomerVisitIT.sale(fixture.sales, customer, 1, 50);
			snapshot.addLine(original.getLine(0));
			String host = fixture.config.getHost();
			fixture.receipts.saveSharedTicket("reload-failure", snapshot, host);
			fixture.receipts.parkSharedTicket("reload-failure", snapshot, host);
			edt(() -> {
				var editor = new Editor();
				var bag = new JTicketsBagShared(fixture.app, editor);
				bag.activate();
				try {
					String freshId = bag.getCurrentTicketId();
					var fresh = editor.ticket;
					fixture.sales.failReload = true;
					org.junit.jupiter.api.Assertions.assertThrows(com.openbravo.basic.BasicException.class,
							() -> bag.restoreTicket("reload-failure", snapshot));
					assertThat(bag.getCurrentTicketId()).isEqualTo(freshId);
					assertThat(editor.ticket).isSameAs(fresh);
					assertThat(fixture.receipts.getSharedTicketList().get(0).getHost()).isNull();
					fresh.addLine(original.getLine(0));
					editor.changed.run();
					assertThat(fixture.receipts.getSharedTicket("reload-failure").getLinesCount()).isEqualTo(1);
					assertThat(fixture.receipts.isSharedTicketOwned(freshId, host)).isTrue();
					org.junit.jupiter.api.Assertions.assertThrows(com.openbravo.basic.BasicException.class,
							() -> bag.restoreTicket(null, snapshot));
					assertThat(editor.ticket).isSameAs(fresh);
					var simple = new com.openbravo.pos.sales.simple.JTicketsBagSimple(fixture.app, editor);
					org.junit.jupiter.api.Assertions.assertThrows(com.openbravo.basic.BasicException.class,
							() -> simple.restoreTicket(null, snapshot));
					assertThat(editor.ticket).isSameAs(fresh);
					assertThat(snapshot.getCustomer().getId()).isEqualTo(customer);
					fixture.sales.failReload = false;
					assertThat(bag.restoreTicket("reload-failure", snapshot)).isTrue();
					assertThat(editor.ticket.getCustomer().getId()).isEqualTo(customer);
					assertThat(simple.restoreTicket(null, snapshot)).isTrue();
					assertThat(editor.ticket.getLinesCount()).isEqualTo(1);
				} finally {
					((Timer) field(bag, "ownershipTimer")).stop();
				}
				return null;
			});
		}
	}

	@Test
	void failedSalesActivationKeepsCustomersAndItsOnlySnapshotUntilRetrySucceeds() throws Exception {
		try (var fixture = new Fixture()) {
			String customer = CustomerVisitIT.customer(fixture.session);
			var receipt = CustomerVisitIT.sale(fixture.sales, customer, 2, 50);
			var snapshot = receipt.copyTicket();
			edt(() -> {
				var principalRef = new java.util.concurrent.atomic.AtomicReference<JPrincipalApp>();
				JRootApp root = new JRootApp() {
					@Override
					public <T> T getBean(Class<T> type) throws BeanFactoryException {
						return fixture.app.getBean(type);
					}
					@Override
					public AppConfig getProperties() {
						return fixture.config;
					}
					@Override
					public Session getSession() {
						return fixture.session;
					}
					@Override
					public AppUserView getAppUserView() {
						return principalRef.get();
					}
				};
				var principal = new JPrincipalApp(root, fixture.user);
				principalRef.set(principal);
				var editor = new Editor();
				var bag = new com.openbravo.pos.sales.simple.JTicketsBagSimple(root, editor);
				var sales = new JPanelTicketSales() {
					@Override
					public void activate() throws com.openbravo.basic.BasicException {
						bag.activate();
						restorePendingAccount();
						clearRestoreRequest();
					}
					@Override
					public boolean restoreTicket(String id, TicketInfo ticket)
							throws com.openbravo.basic.BasicException {
						return bag.restoreTicket(id, ticket);
					}
					@Override
					public boolean deactivate() {
						return bag.deactivate();
					}
				};
				var appField = com.openbravo.pos.sales.JPanelTicket.class.getDeclaredField("m_App");
				appField.setAccessible(true);
				appField.set(sales, root);
				var customers = new CustomersPanel();
				customers.init(root);
				var returnField = CustomersPanel.class.getDeclaredField("returnRequest");
				returnField.setAccessible(true);
				returnField.set(customers,
						new JPanelTicketSales.CustomerAccountRequest(principal, customer, null, snapshot));
				@SuppressWarnings("unchecked")
				var views = (java.util.Map<String, JPanelView>) field(principal, "m_aCreatedViews");
				views.put(CustomersPanel.class.getName(), customers);
				views.put(JPanelTicketSales.class.getName(), sales);
				var last = JPrincipalApp.class.getDeclaredField("m_jLastView");
				last.setAccessible(true);
				last.set(principal, customers);
				var cards = (JPanel) field(principal, "m_jPanelContainer");
				cards.add(customers, CustomersPanel.class.getName());
				cards.add(sales, JPanelTicketSales.class.getName());
				assertThat(closingDialogs(principal::deactivate)).isFalse();
				assertThat(principal.isCurrentTask(CustomersPanel.class.getName())).isTrue();
				assertThat(field(customers, "returnRequest")).isNotNull();
				// Accept the initial dirty-edit prompt, then veto task deactivation.
				// The abandoned New sale customer must not leak into a later restore.
				returnField.set(customers,
						new JPanelTicketSales.CustomerAccountRequest(principal, customer, "parked", snapshot));
				((javax.swing.JTextField) field(customers, "name")).setText("Dirty account details");
				var prompts = new java.util.concurrent.atomic.AtomicInteger();
				Timer veto = new Timer(80, event -> {
					for (Window window : Window.getWindows())
						if (window instanceof JDialog && window.isShowing()) {
							var discard = findButton(window, AppLocal.getIntString("customer.discard"));
							if (discard != null) {
								if (prompts.incrementAndGet() == 1)
									discard.doClick(0);
								else
									window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
							}
						}
				});
				veto.start();
				try {
					var open = CustomersPanel.class.getDeclaredMethod("openSalesTask", Class.class, Runnable.class);
					open.setAccessible(true);
					open.invoke(customers, JPanelTicketSales.class,
							(Runnable) () -> JPanelTicketSales.requestCustomer("abandoned-customer"));
				} finally {
					veto.stop();
				}
				assertThat(prompts.get()).isEqualTo(2);
				assertThat(principal.isCurrentTask(CustomersPanel.class.getName())).isTrue();
				assertThat(JPanelTicketSales.hasCustomerRequest()).isFalse();
				((javax.swing.JTextField) field(customers, "name")).setText((String) field(customers, "originalName"));
				returnField.set(customers,
						new JPanelTicketSales.CustomerAccountRequest(principal, customer, null, snapshot));
				fixture.sales.failReload = true;
				closingDialogs(() -> {
					invoke(customers, "backToSale");
					return null;
				});
				assertThat(principal.isCurrentTask(CustomersPanel.class.getName())).isTrue();
				assertThat(field(customers, "returnRequest")).isNotNull();
				assertThat(JPanelTicketSales.hasRestoreRequest(principal)).isFalse();
				assertThat(snapshot.getLinesCount()).isEqualTo(2);
				fixture.sales.failReload = false;
				// Ordinary Sales entry must acknowledge the snapshot by actually restoring it.
				principal.showTask(JPanelTicketSales.class.getName(), JPanelTicketSales.class);
				assertThat(principal.isCurrentTask(JPanelTicketSales.class.getName())).isTrue();
				assertThat(field(customers, "returnRequest")).isNull();
				assertThat(editor.ticket.getLinesCount()).isEqualTo(2);
				assertThat(editor.ticket.getCustomer().getId()).isEqualTo(customer);
				last.set(principal, customers);
				returnField.set(customers,
						new JPanelTicketSales.CustomerAccountRequest(principal, customer, null, snapshot));
				fixture.sales.failReload = true;
				closingDialogs(() -> {
					invoke(customers, "recoverSale");
					return null;
				});
				assertThat(field(customers, "returnRequest")).isNotNull();
				assertThat(snapshot.getCustomer()).isNotNull();
				Timer recover = new Timer(80, event -> {
					for (Window window : Window.getWindows())
						if (window instanceof JDialog && window.isShowing()) {
							var button = findButton(window, AppLocal.getIntString("customers.screen.recoverSale"));
							if (button != null)
								button.doClick(0);
						}
				});
				recover.start();
				try {
					invoke(customers, "recoverSale");
				} finally {
					recover.stop();
				}
				assertThat(principal.isCurrentTask(JPanelTicketSales.class.getName())).isTrue();
				assertThat(editor.ticket.getLinesCount()).isEqualTo(2);
				assertThat(editor.ticket.getCustomer()).isNull();
				assertThat(snapshot.getCustomer()).isNotNull();
				assertThat(field(customers, "returnRequest")).isNull();
				root.removeAll();
				return null;
			});
		}
	}

	@Test
	void deferredRequestsResumeOnCancelButNotAfterSelectionOrContextCleanup() throws Exception {
		try (var fixture = new Fixture()) {
			String first = CustomerVisitIT.customer(fixture.session);
			String second = CustomerVisitIT.customer(fixture.session);
			var panel = edt(() -> {
				var screen = new CustomersPanel();
				screen.init(fixture.app);
				JPanelTicketSales.requestCustomerAccount(fixture.owner, first, null, new TicketInfo());
				screen.activate();
				return screen;
			});
			awaitLoaded(panel);
			for (String action : new String[]{"cancelEdit", "selection", "clear"}) {
				edt(() -> {
					((javax.swing.JTextField) field(panel, "name")).setText("Unsaved edit");
					JPanelTicketSales.requestCustomerAccount(fixture.owner, second, null, new TicketInfo());
					panel.activate();
					return null;
				});
				awaitLoaded(panel);
				edt(() -> {
					assertThat(field(panel, "requestedCustomerId")).isEqualTo(second);
					if (action.equals("cancelEdit"))
						invoke(panel, "cancelEdit");
					else {
						((javax.swing.JTextField) field(panel, "name")).setText((String) field(panel, "originalName"));
						if (action.equals("selection")) {
							var select = CustomersPanel.class.getDeclaredMethod("selectId", String.class);
							select.setAccessible(true);
							select.invoke(panel, first);
							assertThat(field(panel, "requestedCustomerId")).isNull();
						} else {
							panel.clearSaleReturn(fixture.owner);
							assertThat(field(panel, "requestedCustomerId")).isNull();
						}
						invoke(panel, "loadCustomers");
					}
					return null;
				});
				awaitLoaded(panel);
				edt(() -> {
					assertThat(((CustomerInfoExt) field(panel, "selected")).getId())
							.isEqualTo(action.equals("cancelEdit") ? second : first);
					return null;
				});
				// Reset to the first customer without introducing a return context.
				edt(() -> {
					var select = CustomersPanel.class.getDeclaredMethod("selectId", String.class);
					select.setAccessible(true);
					select.invoke(panel, first);
					return null;
				});
			}
		}
	}

	@Test
	void vetoedNewSaleClearsItsCustomerAndSimpleDraftRequiresExplicitDiscard() throws Exception {
		try (var fixture = new Fixture()) {
			String customer = CustomerVisitIT.customer(fixture.session);
			var snapshot = CustomerVisitIT.sale(fixture.sales, customer, 2, 50).copyTicket();
			edt(() -> {
				var panel = new CustomersPanel();
				panel.init(fixture.app);
				var request = CustomersPanel.class.getDeclaredField("returnRequest");
				request.setAccessible(true);
				request.set(panel,
						new JPanelTicketSales.CustomerAccountRequest(fixture.owner, customer, null, snapshot));
				assertThat(closingDialogs(() -> panel.confirmSaleReturnDiscard(fixture.owner))).isFalse();
				assertThat(field(panel, "returnRequest")).isNotNull();
				// Bypass the snapshot discard prompt to exercise a navigation veto after
				// prepare.
				request.set(panel,
						new JPanelTicketSales.CustomerAccountRequest(fixture.owner, customer, "parked", snapshot));
				var open = CustomersPanel.class.getDeclaredMethod("openSalesTask", Class.class, Runnable.class);
				open.setAccessible(true);
				open.invoke(panel, JPanelTicketSales.class,
						(Runnable) () -> JPanelTicketSales.requestCustomer(customer));
				assertThat(JPanelTicketSales.hasCustomerRequest()).isFalse();
				assertThat(field(panel, "returnRequest")).isNotNull();
				return null;
			});
		}
	}

	@Test
	void pendingLoadCannotChangeTheCustomerBehindAnEmbeddedVisit() throws Exception {
		try (var fixture = new Fixture()) {
			String first = CustomerVisitIT.customer(fixture.session);
			String second = CustomerVisitIT.customer(fixture.session);
			CustomerVisitIT.sale(fixture.sales, first, 2, 50);
			var panel = edt(() -> {
				var screen = new CustomersPanel();
				screen.init(fixture.app);
				JPanelTicketSales.requestCustomerAccount(fixture.owner, first, null, new TicketInfo());
				screen.activate();
				return screen;
			});
			awaitLoaded(panel);
			fixture.customers.delayNextLoad();
			edt(() -> {
				// An ordinary refresh may retain the bound account; an explicit
				// Sales request is separately tested to remove all account actions.
				panel.activate();
				return null;
			});
			assertThat(fixture.customers.entered.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			var done = new java.util.concurrent.CountDownLatch(1);
			edt(() -> {
				((javax.swing.SwingWorker<?, ?>) field(panel, "customerLoad")).addPropertyChangeListener(event -> {
					if ("state".equals(event.getPropertyName())
							&& event.getNewValue() == javax.swing.SwingWorker.StateValue.DONE)
						done.countDown();
				});
				var account = ((JPanel) field(panel, "accountTab")).getComponent(0);
				invoke(account, "showVisit");
				assertThat(field(panel, "activeVisit")).isNotNull();
				return null;
			});
			fixture.customers.release.countDown();
			assertThat(done.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			edt(() -> {
				assertThat(((CustomerInfoExt) field(panel, "selected")).getId()).isEqualTo(first);
				var visit = (com.openbravo.pos.customers.CustomerVisitPanel) field(panel, "activeVisit");
				((Runnable) field(visit, "back")).run();
				return null;
			});
			awaitLoaded(panel);
			edt(() -> {
				assertThat(((CustomerInfoExt) field(panel, "selected")).getId()).isEqualTo(first);
				var account = ((JPanel) field(panel, "accountTab")).getComponent(0);
				assertThat(((CustomerInfoExt) field(account, "customer")).getId()).isEqualTo(first);
				assertThat(((javax.swing.JLabel) field(panel, "detailTitle")).getText())
						.isEqualTo(((CustomerInfoExt) field(panel, "selected")).getName());
				return null;
			});
		}
	}

	@Test
	void embeddedVisitPreservesDirtyFieldsAndBlocksHiddenEditorShortcuts() throws Exception {
		try (var fixture = new Fixture()) {
			String customer = CustomerVisitIT.customer(fixture.session);
			CustomerVisitIT.sale(fixture.sales, customer, 2, 50);
			var panel = edt(() -> {
				var screen = new CustomersPanel();
				screen.init(fixture.app);
				JPanelTicketSales.requestCustomerAccount(fixture.owner, customer, null, new TicketInfo());
				screen.activate();
				return screen;
			});
			awaitLoaded(panel);
			edt(() -> {
				((javax.swing.JTextField) field(panel, "name")).setText("Unsaved fictional name");
				((javax.swing.JTextField) field(panel, "phone")).setText("600123456");
				((javax.swing.JTextField) field(panel, "maxDebt")).setText("345");
				((javax.swing.JTextArea) field(panel, "notes")).setText("Unsaved fictional notes");
				var account = ((JPanel) field(panel, "accountTab")).getComponent(0);
				invoke(account, "showVisit");
				var visit = (com.openbravo.pos.customers.CustomerVisitPanel) field(panel, "activeVisit");
				assertThat(visit).isNotNull();
				for (String shortcut : new String[]{"cancel", "save", "new"}) {
					panel.getActionMap().get(shortcut).actionPerformed(new java.awt.event.ActionEvent(panel,
							java.awt.event.ActionEvent.ACTION_PERFORMED, shortcut));
					assertThat(field(panel, "activeVisit")).isSameAs(visit);
					assertThat(field(panel, "saving")).isEqualTo(false);
					assertThat(field(panel, "creating")).isEqualTo(false);
					assertThat(((javax.swing.JTextField) field(panel, "name")).getText())
							.isEqualTo("Unsaved fictional name");
					assertThat(fixture.sales.loadCustomerExt(customer).getName())
							.isNotEqualTo("Unsaved fictional name");
				}
				((javax.swing.JButton) field(visit, "confirm")).doClick(0);
				assertThat(visit.getResult()).isNotNull();
				assertThat(visit.getResult().collection()).isNotNull();
				return null;
			});
			awaitLoaded(panel);
			edt(() -> {
				assertThat(((javax.swing.JTextField) field(panel, "name")).getText())
						.isEqualTo("Unsaved fictional name");
				assertThat(((javax.swing.JTextField) field(panel, "phone")).getText()).isEqualTo("600123456");
				assertThat(((javax.swing.JTextField) field(panel, "maxDebt")).getText()).isEqualTo("345");
				assertThat(((javax.swing.JTextArea) field(panel, "notes")).getText())
						.isEqualTo("Unsaved fictional notes");
				assertThat(field(panel, "originalName")).isNotEqualTo("Unsaved fictional name");
				assertThat(field(panel, "originalNotes")).isNotEqualTo("Unsaved fictional notes");
				var debt = (javax.swing.JLabel) field(panel, "debtValue");
				assertThat(debt.getText())
						.isEqualTo(((java.text.DecimalFormat) field(panel, "MONEY")).format(0) + " €");
				assertThat(debt.getForeground()).isEqualTo(com.openbravo.pos.theme.RetailPOSColors.ink());
				assertThat(((CustomerInfoExt) field(panel, "selected")).getId()).isEqualTo(customer);
				var account = ((JPanel) field(panel, "accountTab")).getComponent(0);
				assertThat(((CustomerInfoExt) field(account, "customer")).getId()).isEqualTo(customer);
				invoke(panel, "cancelEdit");
				assertThat(((javax.swing.JTextField) field(panel, "name")).getText())
						.isNotEqualTo("Unsaved fictional name");
				return null;
			});
		}
	}

	@Test
	void confirmedCardFailureReconcilesOnceAndDisplaysStaleState() throws Exception {
		try (var fixture = new Fixture()) {
			String customer = CustomerVisitIT.customer(fixture.session);
			CustomerVisitIT.sale(fixture.sales, customer, 4, 50);
			edt(() -> {
				var panel = new com.openbravo.pos.customers.CustomerVisitPanel(fixture.app,
						fixture.sales.loadCustomerExt(customer), () -> {
						}, () -> {
						});
				var frame = new javax.swing.JFrame();
				frame.add(panel);
				frame.pack();
				frame.setVisible(true);
				var accepted = new java.util.concurrent.atomic.AtomicInteger();
				Timer timer = new Timer(100, event -> {
					for (Window window : Window.getWindows())
						if (window instanceof JDialog && window.isShowing())
							for (String key : new String[]{"customer.visit.carddone", "payment.card.reconciled"}) {
								var button = findButton(window, AppLocal.getIntString(key));
								if (button != null) {
									accepted.incrementAndGet();
									button.doClick(0);
								}
							}
				});
				try {
					try (var sql = fixture.session.getConnection().createStatement()) {
						sql.executeUpdate("UPDATE CUSTOMERS SET CURDEBT = 0 WHERE ID = '" + customer + "'");
					}
					((javax.swing.JToggleButton) field(panel, "card")).doClick(0);
					timer.start();
					((javax.swing.JButton) field(panel, "confirm")).doClick(0);
					timer.stop();
					assertThat(accepted.get()).isEqualTo(2);
					assertThat(panel.getResult()).isNull();
					assertThat(field(panel, "completedCard")).isNull();
					var error = (javax.swing.JLabel) field(panel, "error");
					assertThat(error.isVisible()).isTrue();
					assertThat(error.getText()).contains(AppLocal.getIntString("customer.visit.changed"));
					assertThat(((javax.swing.JButton) field(panel, "confirm")).isEnabled()).isFalse();
					((javax.swing.JToggleButton) field(panel, "cash")).doClick(0);
					((javax.swing.JButton) field(panel, "confirm")).doClick(0);
					assertThat(((javax.swing.JButton) field(panel, "confirm")).isEnabled()).isFalse();
					((javax.swing.JToggleButton) field(panel, "card")).doClick(0);
					((javax.swing.JTextField) field(panel, "partial")).setText("50");
					assertThat(((javax.swing.JButton) field(panel, "confirm")).isEnabled()).isFalse();
					timer.start();
					try {
						invoke(panel, "save");
					} finally {
						timer.stop();
					}
					assertThat(accepted.get()).isEqualTo(2);
					assertThat(error.isVisible()).isTrue();
					assertThat(panel.getResult()).isNull();
				} finally {
					timer.stop();
					frame.dispose();
				}
				return null;
			});
		}
	}

	private static javax.swing.AbstractButton findButton(java.awt.Component source, String text) {
		if (source instanceof javax.swing.AbstractButton button && text.equals(button.getText()))
			return button;
		if (source instanceof java.awt.Container container)
			for (var child : container.getComponents()) {
				var button = findButton(child, text);
				if (button != null)
					return button;
			}
		return null;
	}

	@Test
	void handoffsAreScopedToTheOperatorAndClearedOnCancelledNavigation() throws Exception {
		try (var fixture = new Fixture()) {
			edt(() -> {
				var owner = fixture.owner;
				var accountAction = com.openbravo.pos.sales.JPanelTicket.class
						.getDeclaredMethod("canOpenCustomerAccount");
				accountAction.setAccessible(true);
				assertThat(accountAction.invoke(new com.openbravo.pos.sales.JPanelTicketEdits())).isEqualTo(false);
				var salesPanel = new JPanelTicketSales();
				var app = com.openbravo.pos.sales.JPanelTicket.class.getDeclaredField("m_App");
				app.setAccessible(true);
				app.set(salesPanel, fixture.app);
				assertThat(accountAction.invoke(salesPanel)).isEqualTo(true);
				JPanelTicketSales.requestCustomerAccount(owner, "customer", null, new TicketInfo());
				assertThat(JPanelTicketSales.consumeCustomerAccountRequest(fixture.otherOwner())).isNull();
				JPanelTicketSales.requestCustomerAccount(owner, "customer", null, new TicketInfo());
				var request = JPanelTicketSales.consumeCustomerAccountRequest(owner);
				assertThat(request).isNotNull();
				JPanelTicketSales.requestRestore(request);
				JPanelTicketSales.clearAccountNavigation(owner);
				assertThat(consumeRestore(owner)).isNull();
				JPanelTicketSales.requestCustomerAccount(owner, "customer", null, new TicketInfo());
				JPanelTicketSales.clearCustomerAccountRequest();
				assertThat(JPanelTicketSales.consumeCustomerAccountRequest(owner)).isNull();
				return null;
			});
		}
	}

	@Test
	void parkingFailureRetainsTheDraftAndRestorationReloadsTheBalance() throws Exception {
		try (var fixture = new Fixture()) {
			edt(() -> {
				var editor = new Editor();
				var bag = new JTicketsBagShared(fixture.app, editor);
				bag.activate();
				try {
					String sharedId = bag.getCurrentTicketId();
					String customer = CustomerVisitIT.customer(fixture.session);
					CustomerVisitIT.sale(fixture.sales, customer, 4, 50);
					var draft = editor.ticket;
					draft.setCustomer(fixture.sales.loadCustomerExt(customer));
					for (int item = 0; item < 2; item++)
						draft.addLine(new com.openbravo.pos.ticket.TicketLineInfo("gift-voucher-10",
								"Fictional draft item", "000", 1, 50, new com.openbravo.pos.ticket.TaxInfo("000",
										"Tax Exempt", "000", new java.util.Date(0), null, null, 0, false, null)));
					assertThat(bag.deactivate()).isTrue();
					assertThat(editor.ticket).isNull();
					try (var sql = fixture.session.getConnection().createStatement()) {
						sql.executeUpdate("UPDATE CUSTOMERS SET CURDEBT = 0 WHERE ID = '" + customer + "'");
					}
					bag.activate();
					assertThat(bag.restoreTicket(sharedId, draft)).isTrue();
					assertThat(editor.ticket.getLinesCount()).isEqualTo(2);
					assertThat(editor.ticket.getCustomer().getId()).isEqualTo(customer);
					assertThat(fixture.receipts.getSharedTicketList()).hasSize(1);
					assertThat(editor.ticket.getCustomer().getCurdebt()).isEqualTo(0);
					assertThat(bag.restoreTicket(null, draft)).isTrue();
					assertThat(editor.ticket.getCustomer().getCurdebt()).isEqualTo(0);
					var simple = new com.openbravo.pos.sales.simple.JTicketsBagSimple(fixture.app, editor);
					assertThat(simple.restoreTicket(null, draft)).isTrue();
					assertThat(editor.ticket.getCustomer().getCurdebt()).isEqualTo(0);
					var retained = editor.ticket;
					fixture.receipts.claimSharedTicket(sharedId, "another-till");
					assertThat(closingDialogs(bag::deactivate)).isFalse();
					assertThat(editor.ticket).isSameAs(retained);
					assertThat(((Timer) field(bag, "ownershipTimer")).isRunning()).isFalse();
					assertThat(bag.getCurrentTicketId()).isEqualTo(sharedId);
					assertThat(fixture.receipts.deleteSharedTicket(sharedId, "another-till")).isTrue();
					assertThat(closingDialogs(bag::deactivate)).isFalse();
					assertThat(fixture.receipts.getSharedTicket(sharedId)).isNull();
					assertThat(editor.ticket).isSameAs(retained);
					try (var sql = fixture.session.getConnection().createStatement()) {
						sql.executeUpdate("DROP TABLE SHAREDTICKETS");
					}
					assertThat(closingDialogs(bag::deactivate)).isFalse();
					assertThat(editor.ticket).isSameAs(retained);
					assertThat(bag.getCurrentTicketId()).isEqualTo(sharedId);
					assertThat(((Timer) field(bag, "ownershipTimer")).isRunning()).isTrue();
				} finally {
					((Timer) field(bag, "ownershipTimer")).stop();
				}
				return null;
			});
		}
	}

	@Test
	void archivedAndMissingCustomersAndReturnContextNeverExposeAnotherAccount() throws Exception {
		try (var fixture = new Fixture()) {
			String customer = CustomerVisitIT.customer(fixture.session);
			CustomerVisitIT.sale(fixture.sales, customer, 1, 50);
			try (var sql = fixture.session.getConnection().createStatement()) {
				sql.executeUpdate("UPDATE CUSTOMERS SET VISIBLE = 0 WHERE ID = '" + customer + "'");
			}
			CustomersPanel panel = edt(() -> {
				var screen = new CustomersPanel();
				screen.init(fixture.app);
				JPanelTicketSales.requestCustomerAccount(fixture.owner, customer, null, new TicketInfo());
				screen.activate();
				return screen;
			});
			awaitLoaded(panel);
			edt(() -> {
				assertThat(((CustomerInfoExt) field(panel, "selected")).getId()).isEqualTo(customer);
				assertThat(((JPanel) field(panel, "accountTab")).getComponentCount()).isPositive();
				assertThat(field(panel, "returnRequest")).isNotNull();
				panel.activate();
				((javax.swing.JTextField) field(panel, "name")).setText("Unsaved customer edit");
				return null;
			});
			awaitLoaded(panel);
			edt(() -> {
				assertThat(field(panel, "returnRequest")).isNotNull();
				assertThat(((javax.swing.JTextField) field(panel, "name")).getText())
						.isEqualTo("Unsaved customer edit");
				((javax.swing.JTextField) field(panel, "name")).setText((String) field(panel, "originalName"));
				invoke(panel, "backToSale");
				assertThat(field(panel, "returnRequest")).isNotNull();
				assertThat(consumeRestore(fixture.owner)).isNull();
				invoke(panel, "startNewCustomer");
				assertThat(((JPanel) field(panel, "accountTab")).getComponentCount()).isZero();
				invoke(panel, "clearDetail");
				JPanelTicketSales.requestCustomerAccount(fixture.owner, "missing-customer", null, new TicketInfo());
				panel.activate();
				return null;
			});
			awaitLoaded(panel);
			edt(() -> {
				assertThat(field(panel, "selected")).isNull();
				assertThat(((JPanel) field(panel, "accountTab")).getComponentCount()).isZero();
				panel.clearSaleReturn(fixture.owner);
				assertThat(field(panel, "returnRequest")).isNull();
				return null;
			});
		}
	}

	private static Object consumeRestore(AppUserView owner) throws Exception {
		var method = JPanelTicketSales.class.getDeclaredMethod("peekRestore", AppUserView.class);
		method.setAccessible(true);
		return method.invoke(null, owner);
	}

	private static void awaitLoaded(CustomersPanel panel) throws Exception {
		long end = System.nanoTime() + 10_000_000_000L;
		while (System.nanoTime() < end) {
			if (edt(() -> !((Boolean) field(panel, "loading"))))
				return;
			Thread.sleep(20);
		}
		throw new AssertionError("Customers did not finish loading");
	}

	private static <T> T closingDialogs(Callable<T> action) throws Exception {
		Timer timer = new Timer(100, event -> {
			for (Window window : Window.getWindows())
				if (window instanceof JDialog && window.isShowing())
					window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
		});
		timer.start();
		try {
			return action.call();
		} finally {
			timer.stop();
		}
	}

	private static Object field(Object target, String name) throws Exception {
		var field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return field.get(target);
	}

	private static void invoke(Object target, String name) throws Exception {
		var method = target.getClass().getDeclaredMethod(name);
		method.setAccessible(true);
		method.invoke(target);
	}

	private static <T> T edt(Callable<T> action) throws Exception {
		var task = new FutureTask<>(action);
		SwingUtilities.invokeLater(task);
		return task.get(30, java.util.concurrent.TimeUnit.SECONDS);
	}

	private static final class Editor implements TicketsEditor {
		private TicketInfo ticket;
		private Runnable changed;
		private JPanelTicketSales taxValidator;
		public void validateAccountRestore(TicketInfo ticket) throws com.openbravo.basic.BasicException {
			if (taxValidator != null)
				taxValidator.validateAccountRestore(ticket);
		}
		public void setActiveTicket(TicketInfo ticket, Object extension) {
			this.ticket = ticket;
		}
		public TicketInfo getActiveTicket() {
			return ticket;
		}
		public void setTicketChangeListener(Runnable listener) {
			changed = listener;
		}
	}

	private static final class FailingSales extends DataLogicSales {
		boolean failReload;
		@Override
		public CustomerInfoExt loadCustomerExt(String id) throws com.openbravo.basic.BasicException {
			if (failReload)
				throw new com.openbravo.basic.BasicException("Injected customer reload failure");
			return super.loadCustomerExt(id);
		}
	}

	private static final class DelayedCustomers extends DataLogicCustomers {
		final java.util.concurrent.atomic.AtomicBoolean delay = new java.util.concurrent.atomic.AtomicBoolean();
		java.util.concurrent.CountDownLatch entered, release, exited;
		void delayNextLoad() {
			entered = new java.util.concurrent.CountDownLatch(1);
			release = new java.util.concurrent.CountDownLatch(1);
			exited = new java.util.concurrent.CountDownLatch(1);
			delay.set(true);
		}
		@Override
		public java.util.List<CustomerInfoExt> searchCustomerSummaries(String query, boolean debtOnly, boolean inactive)
				throws com.openbravo.basic.BasicException {
			if (delay.compareAndSet(true, false)) {
				entered.countDown();
				try {
					if (!release.await(10, java.util.concurrent.TimeUnit.SECONDS))
						throw new AssertionError("Delayed load was not released");
					throw new com.openbravo.basic.BasicException("Injected obsolete load");
				} catch (InterruptedException exception) {
					Thread.currentThread().interrupt();
					throw new com.openbravo.basic.BasicException(exception);
				} finally {
					exited.countDown();
				}
			}
			return super.searchCustomerSummaries(query, debtOnly, inactive);
		}
	}

	private static final class Fixture implements AutoCloseable {
		final Session session;
		final FailingSales sales = new FailingSales();
		final DataLogicReceipts receipts = new DataLogicReceipts();
		final AppUser user = new AppUser("0", "Test operator", "", null, "0", null);
		final AppUserView owner = otherOwner();
		final AppView app;
		final AppConfig config = new AppConfig();
		final DelayedCustomers customers = new DelayedCustomers();
		final String dropUrl;
		Fixture() throws Exception {
			String url = "jdbc:derby:memory:navigation" + UUID.randomUUID().toString().replace("-", "")
					+ ";create=true";
			dropUrl = url.replace(";create=true", ";drop=true");
			DatabaseMigrator.migrate(url, null, null);
			session = new Session(url, null, null);
			sales.init(session);
			receipts.init(session);
			var system = new DataLogicSystem();
			system.init(session);
			user.fillPermissions(system);
			customers.init(session);
			var replenishment = new DataLogicReplenishment();
			replenishment.init(session);
			config.load(null);
			config.setProperty("terminal.id", UUID.randomUUID().toString());
			try (var sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO CLOSEDCASH VALUES ('visit-cash', 'navigation-host', 1, CURRENT_TIMESTAMP, NULL)");
				sql.executeUpdate("INSERT INTO TERMINALS (ID, LEGACY_RESOURCE, LOCATION_ID) VALUES ('"
						+ config.getHost() + "', '" + config.getHost() + "', '0')");
			}
			app = (AppView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppView.class},
					(proxy, method, args) -> switch (method.getName()) {
						case "getSession" -> session;
						case "getAppUserView" -> owner;
						case "getProperties" -> config;
						case "getInventoryLocation" -> "0";
						case "getBean" -> args[0] == DataLogicSales.class
								? sales
								: args[0] == DataLogicReceipts.class
										? receipts
										: args[0] == DataLogicCustomers.class
												? customers
												: args[0] == DataLogicReplenishment.class ? replenishment : system;
						default -> null;
					});
		}
		AppUserView otherOwner() {
			return (AppUserView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AppUserView.class},
					(proxy, method, args) -> switch (method.getName()) {
						case "getUser" -> user;
						case "isCurrentTask" -> false;
						default -> null;
					});
		}
		public void close() throws Exception {
			JPanelTicketSales.clearAccountNavigation(owner);
			session.close();
			try {
				java.sql.DriverManager.getConnection(dropUrl);
				throw new AssertionError("Dropping the isolated in-memory test database did not signal success");
			} catch (java.sql.SQLException dropped) {
				assertThat(dropped.getSQLState()).isEqualTo("08006");
			}
		}
	}
}
