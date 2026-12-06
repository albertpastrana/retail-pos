package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.basic.BasicException;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.ticket.CategoryInfo;
import db.migration.V63__category_sort_order;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.api.configuration.Configuration;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.Test;

class CategoryOrderIT {
	@Test
	void derby() throws Exception {
		verify("jdbc:derby:memory:categoryOrder" + UUID.randomUUID() + ";create=true", null, null);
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
		DatabaseMigrator.migrate(url, user, password);
		String prefix = "order-" + UUID.randomUUID();
		Session session = new Session(url, user, password);
		try {
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate(
						"INSERT INTO CATEGORIES(ID, NAME) VALUES ('" + prefix + "', 'Order test " + prefix + "')");
				for (String id : List.of("a", "b", "c"))
					sql.executeUpdate("INSERT INTO CATEGORIES(ID, NAME, PARENTID) VALUES ('" + prefix + id + "', '" + id
							+ "', '" + prefix + "')");
			}
			assertEquals(List.of(prefix + "a", prefix + "b", prefix + "c"), ids(sales.getSubcategories(prefix)));
			List<String> originalRoots = ids(sales.getRootCategories());
			sales.moveCategory(prefix + "c", prefix + "a", false);
			assertEquals(List.of(prefix + "c", prefix + "a", prefix + "b"), ids(sales.getSubcategories(prefix)));
			assertEquals(originalRoots, ids(sales.getRootCategories()));
			assertEquals(prefix, sales.getCatalogCategory(prefix + "c").getParentID());
			sales.moveCategory(prefix + "c", prefix + "b", true);
			assertEquals(List.of(prefix + "a", prefix + "b", prefix + "c"), ids(sales.getSubcategories(prefix)));
			assertThrows(BasicException.class, () -> sales.moveCategory(prefix + "a", prefix, false));
			assertThrows(BasicException.class, () -> sales.moveCategory(prefix + "a", "missing", false));
			// Simulates a stale editor save: its four-column record must not reset order.
			sales.moveCategory(prefix + "c", prefix + "a", false);
			sales.getTableCategories().getUpdateSentence().exec(new Object[]{prefix + "c", "z renamed", prefix, null});
			DatabaseMigrator.migrate(url, user, password);
			Session second = new Session(url, user, password);
			try {
				DataLogicSales otherTill = new DataLogicSales();
				otherTill.init(second);
				assertEquals(List.of(prefix + "c", prefix + "a", prefix + "b"),
						ids(otherTill.getSubcategories(prefix)));
				assertTrue(otherTill.getCategoryDisplayOrder().indexOf(prefix + "c") < otherTill
						.getCategoryDisplayOrder().indexOf(prefix + "a"));
			} finally {
				second.close();
			}
			// A failed second update must roll back the already-written first sibling.
			String constraint = "ORDER_ROLLBACK_" + UUID.randomUUID().toString().replace("-", "");
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate("UPDATE CATEGORIES SET SORT_ORDER = NULL WHERE PARENTID = '" + prefix + "'");
				sql.executeUpdate("ALTER TABLE CATEGORIES ADD CONSTRAINT " + constraint + " CHECK (ID <> '" + prefix
						+ "a' OR SORT_ORDER <> 1)");
				try {
					assertThrows(BasicException.class, () -> sales.moveCategory(prefix + "c", prefix + "a", false));
					try (ResultSet rows = sql.executeQuery("SELECT COUNT(*) FROM CATEGORIES WHERE PARENTID = '" + prefix
							+ "' AND SORT_ORDER IS NULL")) {
						assertTrue(rows.next());
						assertEquals(3, rows.getInt(1));
					}
				} finally {
					sql.executeUpdate("ALTER TABLE CATEGORIES DROP CONSTRAINT " + constraint);
				}
			}
		} finally {
			try (Statement sql = session.getConnection().createStatement()) {
				sql.executeUpdate("DELETE FROM CATEGORIES WHERE PARENTID = '" + prefix + "'");
				sql.executeUpdate("DELETE FROM CATEGORIES WHERE ID = '" + prefix + "'");
			} finally {
				session.close();
			}
		}
	}

	@Test
	void upgradesExistingCategoriesAndRepeatingMigrationPreservesTheirOrder() throws Exception {
		try (Connection connection = DriverManager.getConnection("jdbc:derby:memory:categoryOrderUpgrade;create=true");
				Statement sql = connection.createStatement()) {
			sql.executeUpdate(
					"CREATE TABLE CATEGORIES (ID VARCHAR(30), NAME VARCHAR(30), PARENTID VARCHAR(30), IMAGE BLOB)");
			sql.executeUpdate("INSERT INTO CATEGORIES(ID, NAME) VALUES ('a', 'Existing category')");
			Context context = new Context() {
				public Configuration getConfiguration() {
					return null;
				}
				public Connection getConnection() {
					return connection;
				}
			};
			V63__category_sort_order migration = new V63__category_sort_order();
			migration.migrate(context);
			sql.executeUpdate("UPDATE CATEGORIES SET SORT_ORDER = 42 WHERE ID = 'a'");
			migration.migrate(context);
			try (ResultSet rows = sql.executeQuery("SELECT NAME, SORT_ORDER FROM CATEGORIES WHERE ID = 'a'")) {
				assertTrue(rows.next());
				assertEquals("Existing category", rows.getString(1));
				assertEquals(42, rows.getInt(2));
			}
		}
	}

	private static List<String> ids(List<CategoryInfo> categories) {
		return categories.stream().map(CategoryInfo::getID).toList();
	}
}
