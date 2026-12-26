package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.data.loader.Session;
import db.migration.V66__exclude_product_statistics;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;
import org.flywaydb.core.api.configuration.Configuration;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.Test;

class ProductStatisticsIT {
	@Test
	void derby() throws Exception {
		verify("jdbc:derby:memory:productStats" + UUID.randomUUID() + ";create=true", null, null);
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
		verifyExistingProductsMigration(url, user, password);
		DatabaseMigrator.migrate(url, user, password);
		Session session = new Session(url, user, password);
		String id = "stats-" + UUID.randomUUID();
		try {
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			// Normal imports/inserts that omit the new column keep products included.
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO PRODUCTS (ID, REFERENCE, CODE, NAME, PRICEBUY, PRICESELL, CATEGORY, TAXCAT) "
								+ "VALUES ('" + id + "', '" + id + "', '" + id
								+ "', 'Bag', 0, 1, 'gift-vouchers', '000')");
				sql.executeUpdate("INSERT INTO PRODUCTS_CAT (PRODUCT) VALUES ('" + id + "')");
			}
			java.util.List<Object[]> rows = sales.getProductCatQBF().list();
			Object[] row = rows.stream().filter(value -> id.equals(value[0])).findFirst().orElseThrow();
			assertEquals(false, row[19]);
			Object[] edited = java.util.Arrays.copyOf(row, 25);
			edited[19] = true;
			// Editor-only stock/wholesale fields move after the new persisted flag.
			edited[20] = 7.0;
			edited[21] = "0";
			edited[22] = 2.0;
			edited[23] = 0.5;
			edited[24] = 3.0;
			sales.getProductCatUpdate().exec(edited);
			assertEquals(7, sales.findProductStock("0", id, null), 0.000001);
			assertEquals(0.5, sales.findPriceBuyWholesale(id), 0.000001);
			DatabaseMigrator.migrate(url, user, password);
			java.util.List<Object[]> reloadedRows = sales.getProductCatQBF().list();
			Object[] reloaded = reloadedRows.stream().filter(value -> id.equals(value[0])).findFirst().orElseThrow();
			assertEquals(true, reloaded[19], "A second migration must preserve the setting");
			edited[19] = false;
			edited[22] = null;
			edited[24] = null;
			sales.getProductCatUpdate().exec(edited);
			assertFalse(flag(session.getConnection(), id));
		} finally {
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate("DELETE FROM STOCKDIARY WHERE PRODUCT = '" + id + "'");
				sql.executeUpdate("DELETE FROM STOCKCURRENT WHERE PRODUCT = '" + id + "'");
				sql.executeUpdate("DELETE FROM PRODUCTS_CAT WHERE PRODUCT = '" + id + "'");
				sql.executeUpdate("DELETE FROM PRODUCTS WHERE ID = '" + id + "'");
			} finally {
				session.close();
			}
		}
	}

	private void verifyExistingProductsMigration(String url, String user, String password) throws Exception {
		// Isolate a pre-migration table from all other test schemas/databases.
		String namespace = "stats" + UUID.randomUUID().toString().replace("-", "");
		try (Connection connection = DriverManager.getConnection(url, user, password);
				Statement sql = connection.createStatement()) {
			boolean mysql = url.startsWith("jdbc:mysql:");
			String original = mysql ? connection.getCatalog() : connection.getSchema();
			sql.executeUpdate("CREATE SCHEMA " + namespace);
			try {
				if (mysql)
					connection.setCatalog(namespace);
				else
					connection.setSchema(
							url.startsWith("jdbc:derby:") ? namespace.toUpperCase(java.util.Locale.ROOT) : namespace);
				Context context = new Context() {
					public Configuration getConfiguration() {
						return null;
					}
					public Connection getConnection() {
						return connection;
					}
				};
				V66__exclude_product_statistics migration = new V66__exclude_product_statistics();
				// MySQL statements retain the catalog active when they are created.
				try (Statement scoped = connection.createStatement()) {
					scoped.executeUpdate("CREATE TABLE PRODUCTS (ID VARCHAR(255) PRIMARY KEY)");
					scoped.executeUpdate("INSERT INTO PRODUCTS VALUES ('existing')");
					migration.migrate(context);
					assertFalse(flag(connection, "existing"));
					scoped.executeUpdate("INSERT INTO PRODUCTS (ID) VALUES ('new')");
					assertFalse(flag(connection, "new"));
					scoped.executeUpdate("UPDATE PRODUCTS SET EXCLUDE_STATS = TRUE WHERE ID = 'existing'");
					migration.migrate(context);
					assertTrue(flag(connection, "existing"));
					assertFalse(flag(connection, "new"));
					scoped.executeUpdate("DROP TABLE PRODUCTS");
				}
			} finally {
				if (mysql)
					connection.setCatalog(original);
				else
					connection.setSchema(original);
				sql.executeUpdate("DROP SCHEMA " + namespace + (url.startsWith("jdbc:derby:") ? " RESTRICT" : ""));
			}
		}
	}

	private boolean flag(Connection connection, String id) throws Exception {
		try (var sql = connection.prepareStatement("SELECT EXCLUDE_STATS FROM PRODUCTS WHERE ID = ?")) {
			sql.setString(1, id);
			try (ResultSet row = sql.executeQuery()) {
				assertTrue(row.next());
				boolean value = row.getBoolean(1);
				assertFalse(row.wasNull());
				return value;
			}
		}
	}
}
