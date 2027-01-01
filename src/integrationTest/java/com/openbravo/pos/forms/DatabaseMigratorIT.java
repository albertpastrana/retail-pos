package com.openbravo.pos.forms;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.nio.charset.StandardCharsets;
import java.io.StringReader;
import javax.xml.parsers.DocumentBuilderFactory;
import org.xml.sax.InputSource;

import org.junit.jupiter.api.Test;

import com.openbravo.data.loader.Session;
import com.openbravo.pos.ticket.ProductInfoExt;
import com.openbravo.pos.inventory.DataLogicReplenishment;
import com.openbravo.pos.inventory.ReplenishmentEntry;
import com.openbravo.pos.inventory.ReplenishmentSupplier;
import db.migration.V53__repair_postgres_replenishment_status;
import java.util.UUID;
import org.flywaydb.core.api.migration.Context;
import db.migration.V62__external_voucher_custom_receipts;
import db.migration.V65__employee_customer_list_permission;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DatabaseMigratorIT {

	private static final long WAIT_MS = 60000L;

	@Test
	public void migratesEmptyDerby() throws Exception {
		String url = "jdbc:derby:memory:flywayIT;create=true";
		assertFreshInstall(url, null, null);
		assertIdempotent(url, null, null);
	}

	@Test
	public void addsExternalVoucherToCustomizedReceiptConditionsOnlyOnce() throws Exception {
		String url = "jdbc:derby:memory:externalVoucherCustomReceiptsIT;create=true";
		try (Connection connection = open(url, null, null); Statement statement = connection.createStatement()) {
			statement.execute("CREATE TABLE RESOURCES (NAME VARCHAR(255) PRIMARY KEY, CONTENT BLOB)");
			try (PreparedStatement insert = connection
					.prepareStatement("INSERT INTO RESOURCES (NAME, CONTENT) VALUES (?, ?)")) {
				insert.setString(1, "Printer.Ticket");
				insert.setBytes(2,
						"#foreach ($paymentline in $ticket.payments)\n#if( $paymentline.name == 'cash' )\n#end\n#end"
								.getBytes(StandardCharsets.UTF_8));
				insert.executeUpdate();
				insert.setString(1, "Printer.TicketPreview");
				insert.setBytes(2,
						"#foreach ($paymentline in $ticket.payments)\n#if ( $paymentline.name  ==  \"cash\" )\n#end\n#end"
								.getBytes(StandardCharsets.UTF_8));
				insert.executeUpdate();
			}
			Context context = new Context() {
				@Override
				public org.flywaydb.core.api.configuration.Configuration getConfiguration() {
					return null;
				}

				@Override
				public Connection getConnection() {
					return connection;
				}
			};
			V62__external_voucher_custom_receipts repair = new V62__external_voucher_custom_receipts();
			repair.migrate(context);
			repair.migrate(context);
			for (String resource : new String[]{"Printer.Ticket", "Printer.TicketPreview"}) {
				try (PreparedStatement select = connection
						.prepareStatement("SELECT CONTENT FROM RESOURCES WHERE NAME = ?")) {
					select.setString(1, resource);
					try (ResultSet result = select.executeQuery()) {
						assertTrue(result.next());
						String content = new String(result.getBytes(1), StandardCharsets.UTF_8);
						assertEquals(1, content.split("paymentline.printLabel\\(\\)", -1).length - 1);
					}
				}
			}
		}
	}

	@Test
	public void addsCustomerListPermissionToExistingCustomizedEmployeeRoleOnlyOnce() throws Exception {
		String url = "jdbc:derby:memory:employeeCustomerPermissionIT;create=true";
		DatabaseMigrator.migrate(url, null, null);
		try (Connection connection = open(url, null, null)) {
			try (PreparedStatement update = connection
					.prepareStatement("UPDATE ROLES SET PERMISSIONS = ? WHERE ID = '2'")) {
				update.setBytes(1, ("<permissions><!-- <class name=\"com.openbravo.pos.customers.CustomersPanel\"/> -->"
						+ "<class name=\"custom.Unknown\"/></permissions>").getBytes(StandardCharsets.UTF_8));
				update.executeUpdate();
			}
			Context context = new Context() {
				@Override
				public org.flywaydb.core.api.configuration.Configuration getConfiguration() {
					return null;
				}

				@Override
				public Connection getConnection() {
					return connection;
				}
			};
			V65__employee_customer_list_permission migration = new V65__employee_customer_list_permission();
			migration.migrate(context);
			migration.migrate(context);
			assertTrue(roleContains(connection, "2", "custom.Unknown"));
			assertTrue(roleContains(connection, "2", "com.openbravo.pos.customers.CustomersPanel"));
			assertEquals(1,
					activeRolePermissionOccurrences(connection, "2", "com.openbravo.pos.customers.CustomersPanel"));
			try (PreparedStatement update = connection
					.prepareStatement("UPDATE ROLES SET PERMISSIONS = ? WHERE ID = '2'")) {
				update.setBytes(1, "<permissions/>".getBytes(StandardCharsets.UTF_8));
				update.executeUpdate();
			}
			migration.migrate(context);
			assertEquals(1,
					activeRolePermissionOccurrences(connection, "2", "com.openbravo.pos.customers.CustomersPanel"));
		}
	}

	@Test
	public void readsFallbackCatalogPriceOverlay() throws Exception {
		String url = "jdbc:derby:memory:fallbackCatalogIT;create=true";
		DatabaseMigrator.migrate(url, null, null);
		Session session = new Session(url, null, null);
		try {
			try (Statement statement = session.getConnection().createStatement()) {
				statement.executeUpdate("INSERT INTO CATALOG_FALLBACK_PRODUCTS "
						+ "(ID, BARCODE, REFERENCE, NAME, CATEGORY_ID, CATEGORY_NAME, PRICE_BUY, PRICE_SELL, BRAND) "
						+ "VALUES ('fallback-1', '9990000000101', 'P761237-R64-3XL', 'Fallback shirt', "
						+ "'cat-1', 'Shirts', 10.0, 20.0, 'Massana')");
				statement.executeUpdate("INSERT INTO CATALOG_FALLBACK_PRICES "
						+ "(LOOKUP_CODE, REFERENCE, PRICE_BUY, PRICE_SELL, BRAND, SOURCE) VALUES "
						+ "('9990000000101', 'P761237-R64-3XL', 12.5, 25.0, 'Massana', 'supplier')");
			}
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			ProductInfoExt product = sales.getCatalogProductByCode("9990000000101", null, null);
			assertEquals("Fallback shirt", product.getName());
			assertEquals(12.5, product.getPriceBuy(), 0.0001);
			assertEquals("Shirts", product.getProperty("catalog.category.name"));
		} finally {
			session.close();
		}
	}

	@Test
	public void readsFallbackCatalogFamilyByFamilyKey() throws Exception {
		String url = "jdbc:derby:memory:fallbackCatalogFamilyIT;create=true";
		DatabaseMigrator.migrate(url, null, null);
		Session session = new Session(url, null, null);
		try {
			try (Statement statement = session.getConnection().createStatement()) {
				statement.executeUpdate("INSERT INTO CATALOG_FALLBACK_PRODUCTS "
						+ "(ID, BARCODE, REFERENCE, NAME, CATEGORY_ID, CATEGORY_NAME, PRICE_BUY, PRICE_SELL, BRAND, FAMILY) "
						+ "VALUES ('fallback-family-1', '9990000000201', 'P761237-R64-3XL', 'Variant one', "
						+ "'cat-1', 'Shirts', 10.0, 20.0, 'Massana', 'Massana|P761237')");
				statement.executeUpdate("INSERT INTO CATALOG_FALLBACK_PRODUCTS "
						+ "(ID, BARCODE, REFERENCE, NAME, CATEGORY_ID, CATEGORY_NAME, PRICE_BUY, PRICE_SELL, BRAND, FAMILY) "
						+ "VALUES ('fallback-family-2', '9990000000202', 'P761237-R65-3XL', 'Variant two', "
						+ "'cat-1', 'Shirts', 11.0, 21.0, 'Massana', 'Massana|P761237')");
			}
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			assertEquals(2, sales.getCatalogProductFamily("9990000000201", null, null).size());
			assertEquals("Massana|P761237",
					sales.getCatalogProductFamily("9990000000202", null, null).get(0).getFamily());
		} finally {
			session.close();
		}
	}

	@Test
	public void doesNotTreatBlankFallbackFamilyAsFamilyKey() throws Exception {
		String url = "jdbc:derby:memory:fallbackCatalogBlankFamilyIT;create=true";
		DatabaseMigrator.migrate(url, null, null);
		Session session = new Session(url, null, null);
		try {
			try (Statement statement = session.getConnection().createStatement()) {
				statement.executeUpdate("INSERT INTO CATALOG_FALLBACK_PRODUCTS "
						+ "(ID, BARCODE, REFERENCE, NAME, CATEGORY_ID, CATEGORY_NAME, PRICE_BUY, PRICE_SELL, BRAND, FAMILY) "
						+ "VALUES ('fallback-blank-family-1', '9990000000401', '26222', 'Variant without family', "
						+ "'cat-1', 'Shirts', 10.0, 20.0, 'Ysabel Mora', '')");
				statement.executeUpdate("INSERT INTO CATALOG_FALLBACK_PRODUCTS "
						+ "(ID, BARCODE, REFERENCE, NAME, CATEGORY_ID, CATEGORY_NAME, PRICE_BUY, PRICE_SELL, BRAND, FAMILY) "
						+ "VALUES ('fallback-blank-family-2', '9990000000402', '26223', 'Variant without family', "
						+ "'cat-1', 'Shirts', 10.0, 20.0, 'Ysabel Mora', '   ')");
				statement.executeUpdate("INSERT INTO CATALOG_FALLBACK_PRODUCTS "
						+ "(ID, BARCODE, REFERENCE, NAME, CATEGORY_ID, CATEGORY_NAME, PRICE_BUY, PRICE_SELL, BRAND, FAMILY) "
						+ "VALUES ('fallback-blank-family-3', '9990000000403', '26224', 'Variant without family', "
						+ "'cat-1', 'Shirts', 10.0, 20.0, 'Ysabel Mora', NULL)");
			}
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			assertEquals(0, sales.getCatalogProductFamily("9990000000401", null, null).size());
			assertEquals(0, sales.getCatalogProductFamily("9990000000402", null, null).size());
			assertEquals(0, sales.getCatalogProductFamily("9990000000403", null, null).size());
		} finally {
			session.close();
		}
	}

	@Test
	public void adoptsDerbySchemaCreatedBeforeFlyway() throws Exception {
		String url = "jdbc:derby:memory:flywayLegacyIT;create=true";
		DatabaseMigrator.migrate(url, null, null);

		Connection connection = open(url, null, null);
		try {
			assertEquals(0, queryInt(connection, "SELECT COUNT(*) FROM RESOURCES WHERE NAME = 'Ticket.Buttons'"));
			assertEquals(4, count(connection, "PRODUCTS"));
			assertEquals(4, queryInt(connection,
					"SELECT COUNT(*) FROM PRODUCTS WHERE CREATED_AT IS NOT NULL AND UPDATED_AT IS NOT NULL"));
			assertEquals(4, queryInt(connection, "SELECT COUNT(*) FROM PRODUCTS WHERE ISVOUCHER = TRUE"));
			assertEquals(4, queryInt(connection, "SELECT COUNT(*) FROM PRODUCTS WHERE EXCLUDE_STATS = FALSE"));
			assertEquals(1, count(connection, "PRICE_RULES"));
			assertEquals(0, count(connection, "CATALOG_FALLBACK_PRODUCTS"));
			assertEquals(0, count(connection, "CATALOG_FALLBACK_PRICES"));
		} finally {
			connection.close();
		}
	}

	@Test
	public void ignoresObjectsLeftInOtherSchemas() throws Exception {
		String url = "jdbc:derby:memory:flywayOtherSchemaIT;create=true";
		Connection connection = open(url, null, null);
		try {
			Statement statement = connection.createStatement();
			try {
				statement.execute("CREATE SCHEMA LEFTOVER");
				statement.execute("CREATE TABLE LEFTOVER.PRICE_RULES (ID VARCHAR(255) NOT NULL PRIMARY KEY)");
				statement.execute("CREATE TABLE LEFTOVER.PRODUCTS (ID VARCHAR(255), PRICEBUY_WHOLESALE DOUBLE)");
			} finally {
				statement.close();
			}
		} finally {
			connection.close();
		}

		DatabaseMigrator.migrate(url, null, null);

		connection = open(url, null, null);
		try {
			assertEquals(1, count(connection, "PRICE_RULES"));
			assertEquals(0, queryInt(connection, "SELECT COUNT(PRICEBUY_WHOLESALE) FROM PRODUCTS"));
		} finally {
			connection.close();
		}
	}

	@Test
	public void migratesEmptyMysql() throws Exception {
		String url = System.getProperty("pos.mysql.url", "jdbc:mysql://127.0.0.1:13306/pos");
		String user = System.getProperty("pos.mysql.user", "root");
		String password = System.getProperty("pos.mysql.password", "pos");
		waitFor(url, user, password).close();
		assertFreshInstall(url, user, password);
		assertIdempotent(url, user, password);
	}

	@Test
	public void migratesEmptyPostgres() throws Exception {
		String url = System.getProperty("pos.postgres.url", "jdbc:postgresql://127.0.0.1:15432/pos");
		String user = System.getProperty("pos.postgres.user", "pos");
		String password = System.getProperty("pos.postgres.password", "pos");
		waitFor(url, user, password).close();
		assertFreshInstall(url, user, password);
		assertIdempotent(url, user, password);
	}

	@Test
	public void repairsOldPostgresReplenishmentCheck() throws Exception {
		String baseUrl = System.getProperty("pos.postgres.url", "jdbc:postgresql://127.0.0.1:15432/pos");
		String user = System.getProperty("pos.postgres.user", "pos");
		String password = System.getProperty("pos.postgres.password", "pos");
		String schema = "replenishment_repair_" + UUID.randomUUID().toString().replace("-", "");
		try (Connection connection = waitFor(baseUrl, user, password);
				Statement statement = connection.createStatement()) {
			statement.executeUpdate("CREATE SCHEMA " + schema);
		}
		try {
			String url = baseUrl + (baseUrl.contains("?") ? "&" : "?") + "currentSchema=" + schema;
			DatabaseMigrator.migrate(url, user, password);
			try (Connection connection = open(url, user, password);
					Statement statement = connection.createStatement()) {
				statement.executeUpdate("ALTER TABLE REPLENISHMENT_ENTRIES DROP CONSTRAINT REPLENISHMENT_STATUS");
				statement.executeUpdate("ALTER TABLE REPLENISHMENT_ENTRIES ADD CONSTRAINT REPLENISHMENT_STATUS "
						+ "CHECK (STATUS IN ('PENDING', 'ORDERED', 'RECEIVED'))");
				statement.executeUpdate("INSERT INTO REPLENISHMENT_ENTRIES "
						+ "(ID, STATUS, CREATED_AT, UPDATED_AT, CREATED_BY, UPDATED_BY) "
						+ "VALUES ('old-order', 'RECEIVED', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'user', 'user')");
				assertEquals("23514",
						assertThrows(SQLException.class,
								() -> statement.executeUpdate(
										"UPDATE REPLENISHMENT_ENTRIES SET STATUS='DELIVERED' WHERE ID='old-order'"))
								.getSQLState());
				V53__repair_postgres_replenishment_status repair = new V53__repair_postgres_replenishment_status();
				Context context = new Context() {
					@Override
					public org.flywaydb.core.api.configuration.Configuration getConfiguration() {
						return null;
					}
					@Override
					public Connection getConnection() {
						return connection;
					}
				};
				repair.migrate(context);
				repair.migrate(context);
				assertEquals(1, statement
						.executeUpdate("UPDATE REPLENISHMENT_ENTRIES SET STATUS='DELIVERED' WHERE ID='old-order'"));
			}
			DatabaseMigrator.migrate(url, user, password);
			Session session = new Session(url, user, password);
			try {
				DataLogicReplenishment data = new DataLogicReplenishment();
				data.init(session);
				ReplenishmentEntry entry = new ReplenishmentEntry();
				entry.manualDescription = "Repair test";
				entry.customerId = "customer";
				entry.customerName = "Customer";
				entry.createdBy = "user";
				data.add(entry);
				data.updateStatus(entry.id, "RECEIVED", "user");
				data.updateStatus(entry.id, "DELIVERED", "user");
				assertEquals("DELIVERED", data.list("", "ALL", "DELIVERED").get(0).status);
			} finally {
				session.close();
			}
		} finally {
			try (Connection connection = open(baseUrl, user, password);
					Statement statement = connection.createStatement()) {
				statement.executeUpdate("DROP SCHEMA " + schema + " CASCADE");
			}
		}
	}

	private static void assertFreshInstall(String url, String user, String password) throws SQLException {
		DatabaseMigrator.migrate(url, user, password);
		Connection connection = open(url, user, password);
		try {
			assertEquals(0, queryInt(connection,
					"SELECT COUNT(*) FROM RESOURCES WHERE NAME IN ('Button.Print', 'Button.OpenDrawer')"));
			assertEquals(0, queryInt(connection, "SELECT COUNT(*) FROM RESOURCES WHERE NAME = 'Ticket.Buttons'"));
			assertEquals(4, countWhereNotNull(connection, "ROLES", "PERMISSIONS"));
			assertEquals(4, count(connection, "ROLES"));
			assertTrue(indexExists(connection, "PAYMENTS", "PAYMENTS_RECEIPT_INX"));
			assertEquals(1, queryInt(connection,
					"SELECT COUNT(*) FROM EXTERNAL_VOUCHER_SETTINGS " + "WHERE ID = '0' AND NAME = ''"));
			assertTrue(roleContains(connection, "0", "payment.externalvoucher"));
			assertTrue(roleContains(connection, "1", "payment.externalvoucher"));
			assertTrue(roleContains(connection, "2", "payment.externalvoucher"));
			assertTrue(resourceContains(connection, "Printer.Ticket", "paymentline.printLabel()"));
			assertTrue(resourceContains(connection, "Printer.TicketPreview", "paymentline.printLabel()"));
			try (Statement column = connection.createStatement()) {
				column.executeQuery("SELECT PAYMENTLABEL FROM PAYMENTS WHERE 1 = 0").close();
			}
			assertEquals(0, queryInt(connection, "SELECT COUNT(*) FROM TICKETLINES WHERE LOYALTYREDEMPTION = TRUE"));
			assertEquals(1,
					queryInt(connection, "SELECT COUNT(*) FROM ROLES WHERE ID = '0' AND NAME = 'Administrator'"));
			assertEquals(1, queryInt(connection, "SELECT COUNT(*) FROM ROLES WHERE ID = '1' AND NAME = 'Manager'"));
			assertEquals(0, queryInt(connection, "SELECT COUNT(*) FROM RESOURCES WHERE NAME = 'Menu.Root'"));
			assertEquals(0,
					queryInt(connection,
							"SELECT COUNT(*) FROM RESOURCES WHERE NAME IN "
									+ "('payment.cash', 'banknote.50euro', 'banknote.20euro', 'banknote.10euro', "
									+ "'banknote.5euro', 'coin.2euro', 'coin.1euro', 'coin.50cent', 'coin.20cent', "
									+ "'coin.10cent', 'coin.5cent', 'coin.2cent', 'coin.1cent')"));
			assertTrue(roleContains(connection, "0", "com.openbravo.pos.forms.JPanelWelcome"));
			assertTrue(roleContains(connection, "1", "com.openbravo.pos.forms.JPanelWelcome"));
			assertTrue(resourceContains(connection, "Printer.Ticket", "Entregat:"));
			assertTrue(resourceContains(connection, "Printer.Ticket", "printChange()"));
			assertTrue(resourceContains(connection, "Printer.TicketPreview", "Entregat:"));
			assertTrue(resourceContains(connection, "Printer.TicketPreview", "printChange()"));
			assertFalse(roleContains(connection, "0", "JPanelSalesSummary"));
			assertTrue(roleContains(connection, "0", "JPanelProductSales"));
			assertTrue(roleContains(connection, "0", "JPanelPaymentSales"));
			assertTrue(roleContains(connection, "0", "JPanelLowStock"));
			assertTrue(roleContains(connection, "0", "JPanelTaxSummary"));
			assertTrue(roleContains(connection, "0", "JPanelCashClosing"));
			assertTrue(roleContains(connection, "0", "JPanelCustomerDebt"));
			assertFalse(roleContains(connection, "1", "JPanelSalesSummary"));
			assertTrue(roleContains(connection, "1", "JPanelProductSales"));
			assertTrue(roleContains(connection, "1", "JPanelPaymentSales"));
			assertTrue(roleContains(connection, "1", "JPanelLowStock"));
			assertTrue(roleContains(connection, "1", "JPanelTaxSummary"));
			assertTrue(roleContains(connection, "1", "JPanelCashClosing"));
			assertTrue(roleContains(connection, "1", "JPanelCustomerDebt"));
			assertTrue(roleContains(connection, "0", "button.print"));
			assertTrue(roleContains(connection, "1", "button.print"));
			assertTrue(roleContains(connection, "2", "button.print"));
			assertTrue(roleContains(connection, "2", "com.openbravo.pos.customers.CustomersPanel"));
			assertEquals(1, queryInt(connection, "SELECT COUNT(*) FROM ROLES WHERE ID = '2' AND NAME = 'Employee'"));
			assertEquals(4, count(connection, "PRODUCTS"));
			assertEquals(4, queryInt(connection,
					"SELECT COUNT(*) FROM PRODUCTS WHERE CREATED_AT IS NOT NULL AND UPDATED_AT IS NOT NULL"));
			assertEquals(4, queryInt(connection, "SELECT COUNT(*) FROM PRODUCTS WHERE ISVOUCHER = TRUE"));
			assertEquals(4, count(connection, "PEOPLE"));
			assertEquals(1, count(connection, "PRICE_RULES"));
			assertEquals(0, count(connection, "CATALOG_FALLBACK_PRODUCTS"));
			assertEquals(0, count(connection, "CATALOG_FALLBACK_PRICES"));
			assertEquals(1, count(connection, "LOYALTY_SETTINGS"));
			assertEquals(0, count(connection, "TERMINALS"));
			assertEquals(0, count(connection, "TERMINAL_SETTINGS"));
			assertEquals(0, count(connection, "REPLENISHMENT_SUPPLIERS"));
			assertEquals(1, queryInt(connection, "SELECT COUNT(*) FROM BACKUP_POLICY WHERE ID = '0' "
					+ "AND ENABLED = 0 AND HOUR_OF_DAY = 2 AND RETENTION_DAYS = 30"));
			assertEquals(1,
					queryInt(connection, "SELECT COUNT(*) FROM LOYALTY_SETTINGS WHERE ID = '0' AND ENABLED = FALSE "
							+ "AND NAME = '' AND ELIGIBLE_SPEND_PER_STAMP = 10.0 AND REDEMPTION_VALUE = 5.0"));
			assertEquals(0, tableCount(connection, "APPLICATIONS"));
		} finally {
			connection.close();
		}
	}

	private static void assertIdempotent(String url, String user, String password) throws Exception {
		DatabaseMigrator.migrate(url, user, password);
		Connection connection = open(url, user, password);
		try {
			assertEquals(0, queryInt(connection,
					"SELECT COUNT(*) FROM RESOURCES WHERE NAME IN ('Button.Print', 'Button.OpenDrawer')"));
			assertTrue(indexExists(connection, "PAYMENTS", "PAYMENTS_RECEIPT_INX"));
			assertEquals(4, queryInt(connection,
					"SELECT COUNT(*) FROM PRODUCTS WHERE CREATED_AT IS NOT NULL AND UPDATED_AT IS NOT NULL"));
			assertEquals(0, tableCount(connection, "APPLICATIONS"));
		} finally {
			connection.close();
		}
		Session session = new Session(url, user, password);
		try {
			DataLogicReplenishment data = new DataLogicReplenishment();
			data.init(session);
			ReplenishmentEntry first = new ReplenishmentEntry();
			first.productId = "bulk-first-" + UUID.randomUUID();
			first.createdBy = "user";
			first.customerId = "customer";
			first.customerName = "Customer";
			ReplenishmentEntry second = new ReplenishmentEntry();
			second.productId = "bulk-second-" + UUID.randomUUID();
			second.createdBy = "user";
			data.add(first);
			data.add(second);
			ReplenishmentSupplier supplier = new ReplenishmentSupplier();
			supplier.name = "Sample supplier";
			supplier.contactFirstName = "Ada";
			supplier.contactLastName = "Lovelace";
			supplier.whatsapp = "+34600000000";
			supplier.whatsapp2 = "+34611111111";
			supplier.email = "ada@example.com";
			data.saveSupplier(supplier);
			try {
				data.assignSupplier(java.util.List.of(first.id), supplier.id, "user");
				data.updateStatuses(java.util.List.of(first.id, second.id), "RECEIVED", "user");
				assertEquals(2, data.list("", "ALL", "RECEIVED").stream()
						.filter(entry -> first.id.equals(entry.id) || second.id.equals(entry.id)).count());
				assertThrows(com.openbravo.basic.BasicException.class,
						() -> data.updateStatuses(java.util.List.of(first.id, second.id), "DELIVERED", "user"));
				assertEquals("RECEIVED", data.list("", "ALL", "ALL").stream().filter(entry -> first.id.equals(entry.id))
						.findFirst().orElseThrow().status);
				DatabaseMigrator.migrate(url, user, password);
				assertTrue(indexExists(session.getConnection(), "REPLENISHMENT_ENTRIES", "REPLENISHMENT_OPEN_KEY_INX"));
				assertEquals(supplier.id, data.list("", "ALL", "ALL", supplier.id).stream()
						.filter(entry -> first.id.equals(entry.id)).findFirst().orElseThrow().supplierId);
				assertEquals("ada@example.com", data.suppliers().stream().filter(s -> supplier.id.equals(s.id))
						.findFirst().orElseThrow().email);
				assertEquals("+34611111111", data.suppliers().stream().filter(s -> supplier.id.equals(s.id)).findFirst()
						.orElseThrow().whatsapp2);
			} finally {
				try {
					data.deleteAll(java.util.List.of(first.id, second.id));
				} finally {
					data.deleteSupplier(supplier.id, "user");
				}
			}
		} finally {
			session.close();
		}
	}

	private static boolean indexExists(Connection connection, String table, String index) throws SQLException {
		DatabaseMetaData metadata = connection.getMetaData();
		boolean derby = metadata.getDatabaseProductName().toLowerCase().contains("derby");
		String actualTable = null;
		String actualCatalog = null;
		String actualSchema = null;
		try (ResultSet tables = metadata.getTables(null, null, null, new String[]{"TABLE"})) {
			while (tables.next()) {
				if (table.equalsIgnoreCase(tables.getString("TABLE_NAME"))) {
					actualTable = tables.getString("TABLE_NAME");
					actualCatalog = tables.getString("TABLE_CAT");
					actualSchema = tables.getString("TABLE_SCHEM");
					break;
				}
			}
		}
		if (actualTable == null) {
			return false;
		}
		try (ResultSet indexes = metadata.getIndexInfo(actualCatalog, actualSchema, actualTable, false, false)) {
			while (indexes.next()) {
				if (index.equalsIgnoreCase(indexes.getString("INDEX_NAME"))
						|| (derby && "RECEIPT".equalsIgnoreCase(indexes.getString("COLUMN_NAME")))) {
					return true;
				}
			}
			return false;
		}
	}

	private static Connection waitFor(String url, String user, String password) {
		long deadline = System.currentTimeMillis() + WAIT_MS;
		SQLException last = null;
		while (System.currentTimeMillis() < deadline) {
			try {
				return open(url, user, password);
			} catch (SQLException e) {
				last = e;
				try {
					Thread.sleep(500L);
				} catch (InterruptedException interrupted) {
					Thread.currentThread().interrupt();
					throw new AssertionError("Interrupted waiting for " + url, interrupted);
				}
			}
		}
		throw new AssertionError("Database not reachable for " + System.getProperty("pos.test.lane", "unknown")
				+ " (engine=" + databaseEngine(url) + ", url=" + url + ")", last);
	}

	private static String databaseEngine(String url) {
		int separator = url.indexOf(':', "jdbc:".length());
		return separator > 0 ? url.substring("jdbc:".length(), separator) : "unknown";
	}

	private static Connection open(String url, String user, String password) throws SQLException {
		if (user == null || user.isEmpty()) {
			return DriverManager.getConnection(url);
		}
		return DriverManager.getConnection(url, user, password);
	}

	private static int count(Connection connection, String table) throws SQLException {
		return queryInt(connection, "SELECT COUNT(*) FROM " + quotedTable(connection, table));
	}

	private static int tableCount(Connection connection, String table) throws SQLException {
		DatabaseMetaData metadata = connection.getMetaData();
		try (ResultSet tables = metadata.getTables(connection.getCatalog(), connection.getSchema(), null,
				new String[]{"TABLE"})) {
			int count = 0;
			while (tables.next()) {
				if (table.equalsIgnoreCase(tables.getString("TABLE_NAME"))) {
					count++;
				}
			}
			return count;
		}
	}

	private static int countWhereNotNull(Connection connection, String table, String column) throws SQLException {
		return queryInt(connection,
				"SELECT COUNT(*) FROM " + quotedTable(connection, table) + " WHERE " + column + " IS NOT NULL");
	}

	private static int queryInt(Connection connection, String sql) throws SQLException {
		Statement statement = connection.createStatement();
		try {
			ResultSet results = statement.executeQuery(sql);
			try {
				results.next();
				return results.getInt(1);
			} finally {
				results.close();
			}
		} finally {
			statement.close();
		}
	}

	private static boolean resourceContains(Connection connection, String name, String text) throws SQLException {
		try (java.sql.PreparedStatement statement = connection
				.prepareStatement("SELECT CONTENT FROM RESOURCES WHERE NAME = ?")) {
			statement.setString(1, name);
			try (ResultSet results = statement.executeQuery()) {
				results.next();
				return new String(results.getBytes(1), StandardCharsets.UTF_8).contains(text);
			}
		}
	}

	private static boolean roleContains(Connection connection, String id, String text) throws SQLException {
		try (java.sql.PreparedStatement statement = connection
				.prepareStatement("SELECT PERMISSIONS FROM ROLES WHERE ID = ?")) {
			statement.setString(1, id);
			try (ResultSet results = statement.executeQuery()) {
				results.next();
				return new String(results.getBytes(1), StandardCharsets.UTF_8).contains(text);
			}
		}
	}

	private static int activeRolePermissionOccurrences(Connection connection, String id, String permission)
			throws Exception {
		try (PreparedStatement statement = connection.prepareStatement("SELECT PERMISSIONS FROM ROLES WHERE ID = ?")) {
			statement.setString(1, id);
			try (ResultSet results = statement.executeQuery()) {
				results.next();
				var document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(
						new InputSource(new StringReader(new String(results.getBytes(1), StandardCharsets.UTF_8))));
				var classes = document.getDocumentElement().getElementsByTagName("class");
				int count = 0;
				for (int i = 0; i < classes.getLength(); i++) {
					var name = classes.item(i).getAttributes().getNamedItem("name");
					if (name != null && permission.equals(name.getNodeValue())) {
						count++;
					}
				}
				return count;
			}
		}
	}

	private static String quotedTable(Connection connection, String name) throws SQLException {
		DatabaseMetaData metadata = connection.getMetaData();
		String quote = metadata.getIdentifierQuoteString();
		ResultSet tables = metadata.getTables(connection.getCatalog(), null, "%", new String[]{"TABLE"});
		try {
			while (tables.next()) {
				String actual = tables.getString("TABLE_NAME");
				if (name.equalsIgnoreCase(actual)) {
					return quote + actual + quote;
				}
			}
		} finally {
			tables.close();
		}
		throw new SQLException("Missing table " + name);
	}
}
