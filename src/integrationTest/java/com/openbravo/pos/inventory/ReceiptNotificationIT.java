package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Session;
import java.sql.DriverManager;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReceiptNotificationIT {
	@Test
	void derby() throws Exception {
		String url = "jdbc:derby:memory:receiptNotification" + UUID.randomUUID();
		try {
			verify(url + ";create=true", null, null);
		} finally {
			assertThrows(java.sql.SQLException.class, () -> DriverManager.getConnection(url + ";drop=true"));
		}
	}

	@Test
	void mysql() throws Exception {
		verify(System.getProperty("pos.mysql.url"), System.getProperty("pos.mysql.user"),
				System.getProperty("pos.mysql.password"));
	}

	@Test
	void postgres() throws Exception {
		verify(System.getProperty("pos.postgres.url"), System.getProperty("pos.postgres.user"),
				System.getProperty("pos.postgres.password"));
	}

	private void verify(String url, String user, String password) throws Exception {
		var migrate = Class.forName("com.openbravo.pos.forms.DatabaseMigrator").getDeclaredMethod("migrate",
				String.class, String.class, String.class);
		migrate.setAccessible(true);
		migrate.invoke(null, url, user, password);
		Session session = new Session(url, user, password);
		var connection = session.getConnection();
		String prefix = "receipt-" + UUID.randomUUID();
		String product = prefix + "-p";
		String customer = prefix + "-c";
		DataLogicReplenishment data = new DataLogicReplenishment();
		data.init(session);
		List<String> ids = new ArrayList<>();
		List<String> receipts = new ArrayList<>();
		String previousMessage = PickupMessageSettings.load(connection);
		try {
			try (var sql = connection.createStatement()) {
				sql.executeUpdate("INSERT INTO CUSTOMERS (ID,SEARCHKEY,NAME,PHONE) VALUES ('" + customer + "','"
						+ customer + "','Clienta','612345678')");
				sql.executeUpdate("INSERT INTO TAXCATEGORIES (ID,NAME) VALUES ('" + prefix + "','Receipt tax')");
				sql.executeUpdate(
						"INSERT INTO PRODUCTS (ID,REFERENCE,CODE,NAME,PRICEBUY,PRICESELL,CATEGORY,TAXCAT) VALUES ('"
								+ product + "','" + product + "','" + product
								+ "','Received product',1,2,'gift-vouchers','" + prefix + "')");
			}
			ReplenishmentEntry first = order(data, product, customer, "ORDERED", ids);
			ReplenishmentEntry second = order(data, product, customer, "ORDERED", ids);
			ReplenishmentEntry later = order(data, product, customer + "-other", "ORDERED", ids);
			ReplenishmentEntry pending = order(data, product, customer, "PENDING", ids);
			ReplenishmentEntry store = order(data, product, null, "ORDERED", ids);
			ReplenishmentEntry manual = order(data, null, customer, "ORDERED", ids);
			try (var ps = connection.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET NOTE=? WHERE ID=?")) {
				ps.setString(1, "Guardar a part · talla M");
				ps.setString(2, first.id);
				ps.executeUpdate();
			}
			try (var ps = connection.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET CREATED_AT=? WHERE ID=?")) {
				for (int i = 0; i < ids.size(); i++) {
					ps.setTimestamp(1, new Timestamp(1_700_000_000_000L + i * 1000));
					ps.setString(2, ids.get(i));
					ps.executeUpdate();
				}
			}
			StockSessionRepository repo = new StockSessionRepository(connection);
			var receipt = repo.open("Supplier", "Receipt notifications", "0", "2");
			receipts.add(receipt.id);
			repo.scanProduct(receipt.id, product, product, 2, true);
			repo.scan(receipt.id, prefix + "-unknown", 1, true);
			assertEquals("ORDERED", reload(data, first).status);
			var unknown = repo.lines(receipt.id, false).stream().filter(line -> line.product == null).findFirst()
					.orElseThrow();
			repo.remove(receipt.id, unknown.id);
			var reviewLines = repo.lines(receipt.id, false);
			var preview = repo.previewCustomerOrders(reviewLines);
			assertEquals(List.of(first.id, second.id, later.id, pending.id),
					preview.stream().map(StockSessionRepository.CustomerOrderPreview::id).toList());
			assertEquals(List.of(first.id, second.id),
					preview.stream().filter(StockSessionRepository.CustomerOrderPreview::included)
							.map(StockSessionRepository.CustomerOrderPreview::id).toList());
			assertEquals("PENDING", preview.get(3).status());
			assertTrue(preview.stream().allMatch(order -> product.equals(order.productId())));
			assertEquals("Guardar a part · talla M", preview.get(0).note());
			var otherProduct = new StockSessionRepository.Line();
			otherProduct.product = prefix + "-not-ordered";
			otherProduct.name = reviewLines.get(0).name;
			otherProduct.units = 1;
			var severalProducts = new ArrayList<>(reviewLines);
			severalProducts.add(otherProduct);
			assertEquals(preview, repo.previewCustomerOrders(severalProducts),
					"Bulk matching uses product identity, never an identical description");
			assertFalse(preview.get(3).included());
			assertEquals(preview, repo.previewCustomerOrders(repo.lines(receipt.id, false)),
					"Repeating review is read-only");
			assertNotNull(repo.get(receipt.id));
			assertEquals("ORDERED", reload(data, first).status);
			assertNull(reload(data, first).notifiedAt);
			// Context includes requests outside the delivery note, without allocating
			// them or broadening the notification draft.
			assertEquals(List.of(pending.id, manual.id), repo.pendingCustomerOrders(preview).stream()
					.map(StockSessionRepository.PendingCustomerOrder::id).toList());
			assertEquals("Manual", repo.pendingCustomerOrders(preview).get(1).product());
			assertTrue(repo.pendingCustomerOrders(List.of()).isEmpty());
			assertTrue(
					repo.pendingCustomerOrders(preview.stream().filter(order -> !order.included()).toList()).isEmpty());
			String absentProduct = prefix + "-absent";
			List<String> contextIds = new ArrayList<>();
			try {
				try (var sql = connection.createStatement()) {
					sql.executeUpdate(
							"INSERT INTO PRODUCTS (ID,REFERENCE,CODE,NAME,PRICEBUY,PRICESELL,CATEGORY,TAXCAT) VALUES ('"
									+ absentProduct + "','" + absentProduct + "','" + absentProduct
									+ "','Absent product',1,2,'gift-vouchers','" + prefix + "')");
				}
				var outside = order(data, absentProduct, customer, "PENDING", contextIds);
				var received = order(data, absentProduct, customer, "RECEIVED", contextIds);
				var delivered = order(data, absentProduct, customer, "RECEIVED", contextIds);
				data.updateStatus(delivered.id, "DELIVERED", "2");
				order(data, absentProduct, customer + "-other", "ORDERED", contextIds);
				order(data, absentProduct, null, "ORDERED", contextIds);
				try (var ps = connection.prepareStatement(
						"UPDATE REPLENISHMENT_ENTRIES SET PRODUCT_REFERENCE=?,PRODUCT_NAME=?,QUANTITY=? WHERE ID=?")) {
					ps.setString(1, "REF-OTHER");
					ps.setString(2, "Absent product");
					ps.setInt(3, 4);
					ps.setString(4, outside.id);
					ps.executeUpdate();
				}
				var context = repo.pendingCustomerOrders(preview);
				assertEquals(java.util.Set.of(pending.id, manual.id, outside.id),
						context.stream().map(StockSessionRepository.PendingCustomerOrder::id)
								.collect(java.util.stream.Collectors.toSet()));
				var detail = context.stream().filter(order -> outside.id.equals(order.id())).findFirst().orElseThrow();
				assertEquals("REF-OTHER · Absent product", detail.product());
				assertEquals(4, detail.quantity());
				assertEquals(context, repo.pendingCustomerOrders(preview), "Refreshing context is read-only");
				assertEquals(preview, repo.previewCustomerOrders(reviewLines), "Context never changes receipt matches");
				assertEquals("PENDING", reload(data, outside).status);
				assertEquals("RECEIVED", reload(data, received).status);
				assertEquals("DELIVERED", reload(data, delivered).status);
				assertNull(reload(data, outside).notifiedAt);
				assertEquals(0.0, stockUnits(connection, absentProduct));
				var allCovered = preview.stream().filter(order -> customer.equals(order.customerId()))
						.map(order -> new StockSessionRepository.CustomerOrderPreview(order.id(), order.product(),
								order.customer(), order.status(), true, order.customerId(), order.phone(),
								order.updatedAt(), order.quantity(), order.productId(), order.note()))
						.collect(java.util.stream.Collectors.toCollection(ArrayList::new));
				for (var order : context)
					allCovered.add(new StockSessionRepository.CustomerOrderPreview(order.id(), order.product(),
							"Clienta", "PENDING", true, order.customerId(), null, new Timestamp(0)));
				assertTrue(repo.pendingCustomerOrders(allCovered).isEmpty(), "All covered means no pending notice");
			} finally {
				data.deleteAll(contextIds);
				try (var ps = connection.prepareStatement("DELETE FROM PRODUCTS WHERE ID=?")) {
					ps.setString(1, absentProduct);
					ps.executeUpdate();
				}
			}
			// A mark from a previous review cannot over-allocate reduced quantities.
			repo.quantity(receipt.id, reviewLines.get(0).id, 1);
			assertThrows(IllegalArgumentException.class, () -> repo.post(receipt.id, "2", List.of(preview.get(1))));
			assertEquals("ORDERED", reload(data, first).status, "Failed post rolls back received statuses too");
			assertEquals(0.0, stockUnits(connection, product), "Failed notification intent cannot post stock");
			assertNull(reload(data, second).notifiedAt);
			assertNotNull(repo.get(receipt.id));
			repo.quantity(receipt.id, reviewLines.get(0).id, 2);
			try (var ps = connection.prepareStatement("SELECT COUNT(*) FROM STOCKDIARY WHERE STOCKSESSION=?")) {
				ps.setString(1, receipt.id);
				try (var rows = ps.executeQuery()) {
					rows.next();
					assertEquals(0, rows.getInt(1), "Review cannot post stock");
				}
			}
			List<String> affected = repo.post(receipt.id, "2");
			assertEquals(List.of(first.id, second.id), affected);
			assertEquals(List.of(later.id, pending.id),
					repo.previewCustomerOrders(reviewLines).stream()
							.map(StockSessionRepository.CustomerOrderPreview::id).toList(),
					"Receipt confirmation rechecks actual matches; received orders disappear");
			assertThrows(IllegalStateException.class, () -> repo.post(receipt.id, "2"));
			assertEquals("ORDERED", reload(data, store).status,
					"Customer requests use the arriving units before store replenishment");
			assertEquals("ORDERED", reload(data, later).status);
			assertEquals("PENDING", reload(data, pending).status);
			assertEquals("ORDERED", reload(data, manual).status);
			List<ReplenishmentEntry> group = data.receivedCustomerOrders(affected);
			assertEquals(2, group.size());
			assertEquals("612345678", group.get(0).customerPhone);
			assertTrue(group.stream().allMatch(entry -> entry.notifiedAt == null));

			// A stale second order must roll back the mark written to the first.
			data.updateDetails(second.id, "Changed on another terminal", customer, "Clienta", "2");
			// MySQL's legacy timestamp columns store whole seconds. Make the
			// simulated intervening edit deterministically newer on every engine.
			try (var ps = connection.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET UPDATED_AT=? WHERE ID=?")) {
				ps.setTimestamp(1, new Timestamp(group.get(1).updatedAt.getTime() + 2000));
				ps.setString(2, second.id);
				ps.executeUpdate();
			}
			assertThrows(BasicException.class, () -> data.notifyCustomerOrders(group, "2"));
			assertNull(reload(data, first).notifiedAt);
			assertNull(reload(data, second).notifiedAt);
			data.notifyCustomerOrders(data.receivedCustomerOrders(affected), "2");
			assertEquals("RECEIVED", reload(data, first).status);
			assertEquals("2", reload(data, first).notifiedBy);
			assertNotNull(reload(data, second).notifiedAt);
			assertNotNull(reload(data, second).notifierName);
			assertThrows(BasicException.class, () -> data.notifyCustomerOrders(group, "2"));
			assertTrue(data.receivedCustomerOrders(List.of(store.id, pending.id, "missing")).isEmpty());

			var next = repo.open("Supplier", "Partial arrival", "0", "2");
			receipts.add(next.id);
			repo.scanProduct(next.id, product, product, 1, true);
			assertEquals(List.of(later.id), repo.post(next.id, "2"));
			assertNotNull(reload(data, first).notifiedAt);
			assertNull(reload(data, later).notifiedAt);
			assertThrows(BasicException.class,
					() -> data.notifyCustomerOrders(List.of(reload(data, first), reload(data, later)), "2"));

			// A pending linked customer request can be contacted from review as well.
			var pendingReceipt = repo.open("Supplier", "Pending customer arrival", "0", "2");
			receipts.add(pendingReceipt.id);
			repo.scanProduct(pendingReceipt.id, product, product, 1, true);
			var pendingReview = repo.previewCustomerOrders(repo.lines(pendingReceipt.id, false));
			assertEquals(1, pendingReview.size());
			assertTrue(pendingReview.get(0).included());
			assertEquals("PENDING", pendingReview.get(0).status());
			assertNull(reload(data, pending).notifiedAt, "Review and draft checkboxes do not write notifications");
			data.updateDetails(pending.id, "Changed customer", customer + "-changed", "Other customer", "2");
			assertThrows(IllegalArgumentException.class, () -> repo.post(pendingReceipt.id, "2", pendingReview));
			assertEquals("PENDING", reload(data, pending).status);
			assertNull(reload(data, pending).notifiedAt);
			assertNotNull(repo.get(pendingReceipt.id));
			assertEquals(3.0, stockUnits(connection, product));
			data.updateDetails(pending.id, "", customer, "Clienta", "2");
			var stalePending = repo.previewCustomerOrders(repo.lines(pendingReceipt.id, false));
			try (var ps = connection.prepareStatement("UPDATE REPLENISHMENT_ENTRIES SET UPDATED_AT=? WHERE ID=?")) {
				ps.setTimestamp(1, new Timestamp(stalePending.get(0).updatedAt().getTime() + 2000));
				ps.setString(2, pending.id);
				ps.executeUpdate();
			}
			assertThrows(IllegalArgumentException.class, () -> repo.post(pendingReceipt.id, "2", stalePending));
			assertEquals(3.0, stockUnits(connection, product));
			assertNull(reload(data, pending).notifiedAt);
			var currentPending = repo.previewCustomerOrders(repo.lines(pendingReceipt.id, false));
			assertEquals(List.of(pending.id), repo.post(pendingReceipt.id, "2", currentPending));
			assertEquals("RECEIVED", reload(data, pending).status);
			assertNotNull(reload(data, pending).notifiedAt);
			assertEquals("2", reload(data, pending).notifiedBy);
			assertNotNull(reload(data, pending).notifierName);
			assertEquals(4.0, stockUnits(connection, product));
			assertThrows(IllegalStateException.class, () -> repo.post(pendingReceipt.id, "2", currentPending));

			String text = "Hola! Ja és aquí ☺\nGràcies! & fins aviat + 100%";
			connection.setAutoCommit(false);
			PickupMessageSettings.save(connection, text);
			connection.commit();
			connection.setAutoCommit(true);
			try (var reopened = DriverManager.getConnection(url, user, password)) {
				assertEquals(text, PickupMessageSettings.load(reopened));
				reopened.setAutoCommit(false);
				PickupMessageSettings.save(reopened, "Must roll back");
				reopened.rollback();
			}
			assertEquals(text, PickupMessageSettings.load(connection));
			assertThrows(java.sql.SQLException.class, () -> {
				try (var closed = DriverManager.getConnection(url, user, password)) {
					closed.close();
					PickupMessageSettings.save(closed, "No silent success");
				}
			});
		} finally {
			connection.setAutoCommit(true);
			PickupMessageSettings.save(connection, previousMessage);
			data.deleteAll(ids);
			for (String receipt : receipts) {
				try (var ps = connection.prepareStatement("DELETE FROM STOCKDIARY WHERE STOCKSESSION=?")) {
					ps.setString(1, receipt);
					ps.executeUpdate();
				}
				try (var ps = connection.prepareStatement("DELETE FROM STOCKSESSIONLINE WHERE STOCKSESSION=?")) {
					ps.setString(1, receipt);
					ps.executeUpdate();
				}
				try (var ps = connection.prepareStatement("DELETE FROM STOCKSESSION WHERE ID=?")) {
					ps.setString(1, receipt);
					ps.executeUpdate();
				}
			}
			try (var sql = connection.createStatement()) {
				sql.executeUpdate("DELETE FROM STOCKCURRENT WHERE PRODUCT='" + product + "'");
				sql.executeUpdate("DELETE FROM PRODUCTS WHERE ID='" + product + "'");
				sql.executeUpdate("DELETE FROM TAXCATEGORIES WHERE ID='" + prefix + "'");
				sql.executeUpdate("DELETE FROM CUSTOMERS WHERE ID='" + customer + "'");
			}
			session.close();
		}
	}

	private static ReplenishmentEntry order(DataLogicReplenishment data, String product, String customer, String status,
			List<String> ids) throws Exception {
		ReplenishmentEntry entry = new ReplenishmentEntry();
		entry.productId = product;
		entry.name = "Received product";
		entry.manualDescription = product == null ? "Manual" : null;
		entry.customerId = customer;
		entry.customerName = customer == null ? null : "Clienta";
		entry.createdBy = "2";
		data.add(entry);
		ids.add(entry.id);
		data.updateStatus(entry.id, status, "2");
		return entry;
	}

	private static ReplenishmentEntry reload(DataLogicReplenishment data, ReplenishmentEntry entry) throws Exception {
		return data.list("", "ALL", "ALL").stream().filter(row -> row.id.equals(entry.id)).findFirst().orElseThrow();
	}

	private static double stockUnits(java.sql.Connection connection, String product) throws Exception {
		try (var ps = connection.prepareStatement("SELECT COALESCE(SUM(UNITS),0) FROM STOCKCURRENT WHERE PRODUCT=?")) {
			ps.setString(1, product);
			try (var rows = ps.executeQuery()) {
				rows.next();
				return rows.getDouble(1);
			}
		}
	}
}
