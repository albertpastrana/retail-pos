package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.inventory.DataLogicReplenishment;
import com.openbravo.pos.inventory.ReplenishmentEntry;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.api.configuration.Configuration;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.Test;

class ReplenishmentNotificationIT {
	@Test
	void derby() throws Exception {
		String url = "jdbc:derby:memory:notification" + UUID.randomUUID();
		try {
			verify(url + ";create=true", null, null);
		} finally {
			java.sql.SQLException dropped = assertThrows(java.sql.SQLException.class,
					() -> DriverManager.getConnection(url + ";drop=true"));
			assertEquals("08006", dropped.getSQLState());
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
		DatabaseMigrator.migrate(url, user, password);
		Session session = new Session(url, user, password);
		DataLogicReplenishment data = new DataLogicReplenishment();
		data.init(session);
		ReplenishmentEntry customer = entry("notification-customer-" + UUID.randomUUID());
		ReplenishmentEntry store = entry(null);
		try {
			data.add(customer);
			data.add(store);
			assertThrows(BasicException.class, () -> data.setCustomerNotified(reload(data, customer), true, "2"));
			data.updateStatuses(List.of(customer.id, store.id), "RECEIVED", "2");
			assertThrows(BasicException.class, () -> data.setCustomerNotified(reload(data, store), true, "2"));
			ReplenishmentEntry before = reload(data, customer);
			assertNull(before.notifiedAt);
			assertTrue(before.matchesStatusFilter("AWAITING_NOTIFICATION"));
			assertTrue(data.list("", "ALL", "AWAITING_NOTIFICATION").stream().anyMatch(e -> e.id.equals(customer.id)));
			data.setCustomerNotified(before, true, "2");
			assertThrows(BasicException.class, () -> data.setCustomerNotified(before, true, "2"));
			ReplenishmentEntry marked = reload(data, customer);
			assertEquals("RECEIVED", marked.status);
			assertNotNull(marked.notifiedAt);
			assertEquals("2", marked.notifiedBy);
			assertNotNull(marked.notifierName);
			assertEquals(before.receivedAt, marked.receivedAt);
			assertFalse(marked.matchesStatusFilter("AWAITING_NOTIFICATION"));
			assertFalse(data.list("", "ALL", "AWAITING_NOTIFICATION").stream().anyMatch(e -> e.id.equals(customer.id)));
			assertTrue(data.awaitingPickup(customer.customerId).stream().anyMatch(e -> e.notifiedAt != null));
			assertTrue(marked.matchesStatusFilter("AWAITING_PICKUP"));
			assertEquals(data.list("", "ALL", "AWAITING_NOTIFICATION").stream().map(e -> e.id).sorted().toList(),
					data.listForExport("", "ALL", "AWAITING_NOTIFICATION").stream().map(e -> e.id).sorted().toList());
			DatabaseMigrator.migrate(url, user, password);
			assertEquals(marked.notifiedAt, reload(data, customer).notifiedAt);
			data.setCustomerNotified(marked, false, "2");
			assertNull(reload(data, customer).notifiedBy);
			assertThrows(BasicException.class, () -> data.setCustomerNotified(marked, false, "2"));
			mark(data, customer);
			data.updateDetails(customer.id, "note", customer.customerId, "Clienta", "2");
			assertNotNull(reload(data, customer).notifiedAt, "Note edits preserve the mark");
			data.updateDetailsSupplierAndStatus(customer.id, "note", customer.customerId, "Clienta", null, "DELIVERED",
					"2");
			assertNotNull(reload(data, customer).notifiedAt, "Delivery preserves notification history");
			assertThrows(BasicException.class, () -> data.setCustomerNotified(reload(data, customer), false, "2"));
			data.updateStatuses(List.of(customer.id), "PENDING", "2");
			assertNull(reload(data, customer).notifiedAt);
			data.updateStatus(customer.id, "RECEIVED", "2");
			mark(data, customer);
			data.updateDetailsAndStatus(customer.id, "new client", "other-customer", "Other", "RECEIVED", "2");
			assertNull(reload(data, customer).notifiedAt, "Changing customer clears the mark");
			mark(data, customer);
			ReplenishmentEntry edited = reload(data, customer);
			edited.note = "Full edit";
			data.update(edited, "2", "RECEIVED");
			assertNotNull(reload(data, customer).notifiedAt);
			edited = reload(data, customer);
			edited.customerId = null;
			edited.customerName = null;
			data.update(edited, "2", "RECEIVED");
			assertNull(reload(data, customer).notifiedAt);
			data.updateDetails(customer.id, "", customer.customerId, "Clienta", "2");
			mark(data, customer);
			data.updateStatus(customer.id, "ORDERED", "2");
			assertNull(reload(data, customer).notifiedAt, "Earlier states clear notification");
			data.updateStatus(customer.id, "RECEIVED", "2");
			mark(data, customer);
			ReplenishmentEntry stale = reload(data, customer);
			data.updateStatus(customer.id, "DELIVERED", "2");
			assertThrows(BasicException.class, () -> data.setCustomerNotified(stale, false, "2"));
			assertNotNull(reload(data, customer).notifiedAt);
			assertTrue(data.list("", "REPLENISHMENT", "AWAITING_NOTIFICATION").isEmpty());
		} finally {
			data.deleteAll(List.of(customer.id, store.id));
			session.close();
		}
	}

	private static void mark(DataLogicReplenishment data, ReplenishmentEntry entry) throws Exception {
		data.setCustomerNotified(reload(data, entry), true, "2");
	}

	private static ReplenishmentEntry reload(DataLogicReplenishment data, ReplenishmentEntry entry) throws Exception {
		return data.list("", "ALL", "ALL").stream().filter(e -> e.id.equals(entry.id)).findFirst().orElseThrow();
	}

	private static ReplenishmentEntry entry(String customer) {
		ReplenishmentEntry entry = new ReplenishmentEntry();
		entry.manualDescription = "Notification regression " + UUID.randomUUID();
		entry.customerId = customer;
		entry.customerName = customer == null ? null : "Clienta";
		entry.createdBy = "2";
		return entry;
	}

	private void verifyUpgrade(String url, String user, String password) throws Exception {
		String namespace = "notice" + UUID.randomUUID().toString().replace("-", "");
		try (Connection connection = DriverManager.getConnection(url, user, password)) {
			boolean mysql = url.startsWith("jdbc:mysql:");
			String original = mysql ? connection.getCatalog() : connection.getSchema();
			try (Statement sql = connection.createStatement()) {
				sql.executeUpdate("CREATE SCHEMA " + namespace);
			}
			try {
				if (mysql)
					connection.setCatalog(namespace);
				else
					connection.setSchema(
							url.startsWith("jdbc:derby:") ? namespace.toUpperCase(java.util.Locale.ROOT) : namespace);
				try (Statement sql = connection.createStatement()) {
					sql.executeUpdate(
							"CREATE TABLE REPLENISHMENT_ENTRIES (ID VARCHAR(255) PRIMARY KEY, STATUS VARCHAR(32))");
					sql.executeUpdate("INSERT INTO REPLENISHMENT_ENTRIES VALUES ('existing', 'RECEIVED')");
				}
				new db.migration.V67__customer_order_notification().migrate(new Context() {
					public Configuration getConfiguration() {
						return null;
					}
					public Connection getConnection() {
						return connection;
					}
				});
				try (Statement sql = connection.createStatement();
						var rows = sql
								.executeQuery("SELECT STATUS, NOTIFIED_AT, NOTIFIED_BY FROM REPLENISHMENT_ENTRIES")) {
					assertTrue(rows.next());
					assertEquals("RECEIVED", rows.getString(1));
					assertNull(rows.getTimestamp(2));
					assertNull(rows.getString(3));
				}
			} finally {
				try (Statement sql = connection.createStatement()) {
					sql.executeUpdate("DROP TABLE REPLENISHMENT_ENTRIES");
				}
				if (mysql)
					connection.setCatalog(original);
				else
					connection.setSchema(original);
				try (Statement sql = connection.createStatement()) {
					sql.executeUpdate("DROP SCHEMA " + namespace + (mysql ? "" : " RESTRICT"));
				}
			}
		}
	}
}
