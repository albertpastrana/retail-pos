package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Session;
import db.migration.V68__replenishment_quantities;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.api.configuration.Configuration;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.Test;

class ReplenishmentQuantitiesIT {
	@Test
	void derby() throws Exception {
		String url = "jdbc:derby:memory:requestQuantities" + UUID.randomUUID();
		try {
			verify(url + ";create=true", null, null);
		} finally {
			assertThrows(SQLException.class, () -> DriverManager.getConnection(url + ";drop=true"));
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
		verifyUpgrade(url, user, password);
		var migrate = Class.forName("com.openbravo.pos.forms.DatabaseMigrator").getDeclaredMethod("migrate",
				String.class, String.class, String.class);
		migrate.setAccessible(true);
		migrate.invoke(null, url, user, password);
		String prefix = "qty-" + UUID.randomUUID();
		Session session = new Session(url, user, password);
		DataLogicReplenishment data = new DataLogicReplenishment();
		data.init(session);
		List<String> ids = new ArrayList<>();
		List<String> receipts = new ArrayList<>();
		try {
			try (var sql = session.getConnection().createStatement()) {
				sql.executeUpdate("INSERT INTO TAXCATEGORIES(ID,NAME) VALUES ('" + prefix + "','Quantity test')");
				sql.executeUpdate("INSERT INTO PRODUCTS(ID,REFERENCE,CODE,NAME,PRICEBUY,PRICESELL,CATEGORY,TAXCAT) "
						+ "VALUES ('" + prefix + "','" + prefix + "','" + prefix
						+ "','Quantity product',1,2,'gift-vouchers','" + prefix + "')");
			}
			var store = entry(prefix, null, 6);
			data.add(store);
			ids.add(store.id);
			var order = entry(prefix, prefix + "-customer", 2);
			data.add(order);
			ids.add(order.id);
			assertEquals(6, reload(data, store).quantity);
			assertEquals(2, reload(data, order).quantity);
			var current = reload(data, order);
			data.updateDetailsSupplierAndStatus(current.id, "Note", current.customerId, "Maria", null, "ORDERED", "2",
					current.updatedAt, current.status, 3);
			current = reload(data, order);
			assertEquals(3, current.quantity);
			assertEquals("ORDERED", current.status);
			final var expected = current;
			assertThrows(BasicException.class, () -> data.updateDetailsAndStatus(expected.id, "Invalid",
					expected.customerId, "Maria", "RECEIVED", "2", expected.updatedAt, expected.status, 0));
			assertEquals(3, reload(data, order).quantity);
			assertEquals("ORDERED", reload(data, order).status);
			data.updateDetails(order.id, "Legacy editor", order.customerId, "Maria", "2");
			assertEquals(3, reload(data, order).quantity, "Existing call sites must preserve quantity");
			current = reload(data, order);
			current.quantity = 4;
			data.update(current, "2", current.status);
			assertEquals(4, reload(data, order).quantity);
			current = reload(data, order);
			current.quantity = 3;
			data.update(current, "2", current.status);
			current = reload(data, store);
			data.updateDetailsAndStatus(current.id, "Store", null, null, "ORDERED", "2", current.updatedAt,
					current.status, 6);
			for (int quantity : new int[]{0, -1}) {
				var invalid = entry(null, null, quantity);
				assertThrows(BasicException.class, () -> data.add(invalid));
			}
			migrate.invoke(null, url, user, password);
			assertEquals(6, reload(data, store).quantity);
			assertEquals(3, reload(data, order).quantity);

			StockSessionRepository repo = new StockSessionRepository(session.getConnection());
			var shortReceipt = repo.open("Quantity supplier", "Short delivery", "0", "2");
			receipts.add(shortReceipt.id);
			repo.scanProduct(shortReceipt.id, prefix, prefix, 2, true);
			var preview = repo.previewCustomerOrders(repo.lines(shortReceipt.id, false));
			assertEquals(3, preview.get(0).quantity());
			assertFalse(preview.get(0).included(), "Two units cannot complete a three-unit order");
			assertTrue(repo.post(shortReceipt.id, "2").isEmpty());
			assertEquals("ORDERED", reload(data, order).status);
			assertEquals("ORDERED", reload(data, store).status);

			var receipt = repo.open("Quantity supplier", "Full delivery", "0", "2");
			receipts.add(receipt.id);
			repo.scanProduct(receipt.id, prefix, prefix, 9, true);
			var full = repo.previewCustomerOrders(repo.lines(receipt.id, false));
			assertTrue(full.get(0).included());
			assertEquals(3, full.get(0).quantity());
			try (var sql = session.getConnection().createStatement()) {
				sql.executeUpdate("UPDATE REPLENISHMENT_ENTRIES SET QUANTITY=4 WHERE ID='" + order.id + "'");
				assertThrows(IllegalArgumentException.class, () -> repo.post(receipt.id, "2", full),
						"A same-timestamp quantity edit must invalidate a staged customer notification");
				assertEquals("ORDERED", reload(data, order).status);
				sql.executeUpdate("UPDATE REPLENISHMENT_ENTRIES SET QUANTITY=3 WHERE ID='" + order.id + "'");
			}
			assertEquals(List.of(order.id), repo.post(receipt.id, "2"));
			assertEquals("RECEIVED", reload(data, order).status);
			assertEquals("RECEIVED", reload(data, store).status);
			assertEquals(3, data.awaitingPickup(order.customerId).get(0).quantity);
			try (var sql = session.getConnection().createStatement();
					var rows = sql.executeQuery("SELECT UNITS FROM STOCKCURRENT WHERE PRODUCT='" + prefix + "'")) {
				assertTrue(rows.next());
				assertEquals(11.0, rows.getDouble(1), "Requested units do not deduct or reserve physical stock");
			}
		} finally {
			try (var sql = session.getConnection().createStatement()) {
				for (String id : ids)
					sql.executeUpdate("DELETE FROM REPLENISHMENT_ENTRIES WHERE ID='" + id + "'");
				for (String id : receipts) {
					sql.executeUpdate("DELETE FROM STOCKSESSIONLINE WHERE STOCKSESSION='" + id + "'");
					sql.executeUpdate("DELETE FROM STOCKDIARY WHERE STOCKSESSION='" + id + "'");
					sql.executeUpdate("DELETE FROM STOCKSESSION WHERE ID='" + id + "'");
				}
				sql.executeUpdate("DELETE FROM STOCKCURRENT WHERE PRODUCT='" + prefix + "'");
				sql.executeUpdate("DELETE FROM PRODUCTS WHERE ID='" + prefix + "'");
				sql.executeUpdate("DELETE FROM TAXCATEGORIES WHERE ID='" + prefix + "'");
			} finally {
				session.close();
			}
		}
	}

	private void verifyUpgrade(String url, String user, String password) throws Exception {
		// Isolated disposable test schema; never alter another test's migrated table.
		try (Connection connection = DriverManager.getConnection(url, user, password);
				var admin = connection.createStatement()) {
			String schema = ("QTY" + UUID.randomUUID().toString().replace("-", "")).toUpperCase(java.util.Locale.ROOT);
			boolean mysql = url.startsWith("jdbc:mysql:");
			if (url.startsWith("jdbc:postgresql:"))
				schema = schema.toLowerCase(java.util.Locale.ROOT);
			String original = mysql ? connection.getCatalog() : connection.getSchema();
			admin.executeUpdate((mysql ? "CREATE DATABASE " : "CREATE SCHEMA ") + schema);
			try {
				if (mysql)
					connection.setCatalog(schema);
				else
					connection.setSchema(schema);
				try (var sql = connection.createStatement()) {
					sql.executeUpdate("CREATE TABLE REPLENISHMENT_ENTRIES (ID VARCHAR(40) PRIMARY KEY)");
					sql.executeUpdate("INSERT INTO REPLENISHMENT_ENTRIES VALUES ('old-request')");
					Context context = new Context() {
						public Configuration getConfiguration() {
							return null;
						}
						public Connection getConnection() {
							return connection;
						}
					};
					var migration = new V68__replenishment_quantities();
					migration.migrate(context);
					try (var rows = sql.executeQuery("SELECT QUANTITY FROM REPLENISHMENT_ENTRIES")) {
						assertTrue(rows.next());
						assertEquals(1, rows.getInt(1));
					}
					for (String invalid : List.of("0", "-1", "NULL"))
						assertThrows(SQLException.class,
								() -> sql.executeUpdate("UPDATE REPLENISHMENT_ENTRIES SET QUANTITY=" + invalid));
					sql.executeUpdate("UPDATE REPLENISHMENT_ENTRIES SET QUANTITY=7");
					migration.migrate(context);
					try (var rows = sql.executeQuery("SELECT QUANTITY FROM REPLENISHMENT_ENTRIES")) {
						assertTrue(rows.next());
						assertEquals(7, rows.getInt(1));
					}
					sql.executeUpdate("DROP TABLE REPLENISHMENT_ENTRIES");
				}
			} finally {
				if (mysql)
					connection.setCatalog(original);
				else
					connection.setSchema(original);
				admin.executeUpdate((mysql ? "DROP DATABASE " : "DROP SCHEMA ") + schema + (mysql ? "" : " RESTRICT"));
			}
		}
	}

	private static ReplenishmentEntry entry(String product, String customer, int quantity) {
		var entry = new ReplenishmentEntry();
		entry.productId = product;
		entry.name = "Quantity product";
		entry.manualDescription = product == null ? "Manual" : null;
		entry.customerId = customer;
		entry.customerName = customer == null ? null : "Maria";
		entry.quantity = quantity;
		entry.createdBy = "2";
		return entry;
	}

	private static ReplenishmentEntry reload(DataLogicReplenishment data, ReplenishmentEntry entry) throws Exception {
		return data.list("", "ALL", "ALL").stream().filter(e -> e.id.equals(entry.id)).findFirst().orElseThrow();
	}
}
