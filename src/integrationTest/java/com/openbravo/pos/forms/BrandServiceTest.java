package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.data.loader.Session;
import com.openbravo.pos.inventory.BrandService;
import com.openbravo.pos.inventory.CatalogVariantModel;
import com.openbravo.pos.inventory.PriceRuleService;
import com.openbravo.pos.forms.AppUser;
import com.openbravo.pos.forms.DataLogicSystem;
import com.openbravo.pos.forms.DatabaseMigrator;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

public class BrandServiceTest {

	@Test
	void derby() throws Exception {
		verify("jdbc:derby:memory:brands" + UUID.randomUUID() + ";create=true", null, null);
	}

	@Test
	void renameRecomputesFamiliesWhenEnteringAndLeavingSpecialBrandConventions() throws Exception {
		String url = "jdbc:derby:memory:brandModels" + UUID.randomUUID() + ";create=true";
		migrate(url);
		Session session = new Session(url, null, null);
		try {
			String id = "models-" + UUID.randomUUID();
			seed(session.getConnection(), id, "Masana", 25);
			BrandService service = new BrandService(session, () -> user(session, AppUser.ROLE_MANAGER));
			service.rename(service.preview("Masana", "Massana"), null);
			assertEquals("Massana|123", value(session.getConnection(), "PRODUCTS", "ID", id, "FAMILY"));
			assertEquals("Massana|123",
					value(session.getConnection(), "CATALOG_FALLBACK_PRODUCTS", "ID", id, "FAMILY"));
			service.rename(service.preview("Massana", "New name"), null);
			assertGroup(session.getConnection(), id, "New name");
		} finally {
			session.close();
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

	public static void migrate(String url) throws Exception {
		DatabaseMigrator.migrate(url, null, null);
	}

	public static AppUser user(Session session, String role) {
		AppUser user = new AppUser("brand-test", "Brand test", null, null, role, null);
		DataLogicSystem system = new DataLogicSystem();
		system.init(session);
		user.fillPermissions(system);
		return user;
	}

	private void verify(String url, String username, String password) throws Exception {
		assertNotNull(url, "Run external tests with the configured externalDatabaseTest lane");
		DatabaseMigrator.migrate(url, username, password);
		Session session = new Session(url, username, password);
		String prefix = "brands-" + UUID.randomUUID();
		try {
			Connection connection = session.getConnection();
			AtomicReference<AppUser> actor = new AtomicReference<>(user(session, AppUser.ROLE_MANAGER));
			BrandService service = new BrandService(session, actor::get);
			String old = prefix + "-Typo";
			String corrected = prefix + "-Correct";
			String destination = prefix + "-Destination";
			seed(connection, prefix + "-a", old, 25);
			seed(connection, prefix + "-b", destination, 50);
			// Case/accent variants must remain separate, even on MySQL's CI collation.
			product(connection, prefix + "-case", old.toLowerCase(java.util.Locale.ROOT));
			product(connection, prefix + "-accent", old.replace("Typo", "Týpo"));
			assertEquals(1,
					service.findAll().stream().filter(b -> b.name().equals(old)).findFirst().orElseThrow().products());
			assertTrue(
					service.findAll().stream().anyMatch(b -> b.name().equals(old.toLowerCase(java.util.Locale.ROOT))));
			PriceRuleService cachedRules = new PriceRuleService(session);
			cachedRules.findForBrand(corrected); // Cache the old default before the rename.
			BrandService.Preview preview = service.preview(old, " " + corrected + " ");
			assertFalse(preview.merge());
			assertEquals(new BrandService.Counts(1, 1, 1, 1), preview.counts());
			service.rename(preview, null);
			assertGroup(connection, prefix + "-a", corrected);
			assertEquals(old.toLowerCase(java.util.Locale.ROOT),
					value(connection, "PRODUCTS", "ID", prefix + "-case", "BRAND"));
			assertEquals(old.replace("Typo", "Týpo"), value(connection, "PRODUCTS", "ID", prefix + "-accent", "BRAND"));
			assertEquals(25, cachedRules.findForBrand(corrected).getMarkupPercent());
			BrandService.Preview stale = preview;
			assertThrows(SQLException.class, () -> service.rename(stale, null));

			preview = service.preview(corrected, destination);
			assertTrue(preview.merge());
			assertTrue(preview.ruleConflict());
			BrandService.Preview conflict = preview;
			assertThrows(IllegalArgumentException.class, () -> service.rename(conflict, null));
			assertGroup(connection, prefix + "-a", corrected);
			service.rename(conflict, BrandService.RuleChoice.KEEP_SOURCE);
			assertGroup(connection, prefix + "-a", destination);
			assertEquals(25, cachedRules.findForBrand(destination).getMarkupPercent());
			assertNull(value(connection, "PRICE_RULES", "ID", prefix + "-b", "BRAND"));

			String third = prefix + "-Third";
			seed(connection, prefix + "-c", third, 75);
			service.rename(service.preview(third, destination), BrandService.RuleChoice.KEEP_TARGET);
			assertEquals(25, cachedRules.findForBrand(destination).getMarkupPercent());
			assertNull(value(connection, "PRICE_RULES", "ID", prefix + "-c", "BRAND"));
			// A spelling-only rename is not a merge into itself.
			String upper = destination.toUpperCase(java.util.Locale.ROOT);
			preview = service.preview(destination, upper);
			assertFalse(preview.merge());
			assertFalse(preview.ruleConflict());
			service.rename(preview, null);
			assertGroup(connection, prefix + "-a", upper);

			String blocked = prefix + "-Blocked";
			String constraint = "BR" + UUID.randomUUID().toString().replace("-", "");
			try (Statement sql = connection.createStatement()) {
				sql.executeUpdate("ALTER TABLE CATALOG_FALLBACK_PRICES ADD CONSTRAINT " + constraint
						+ " CHECK (BRAND <> '" + blocked + "')");
			}
			try {
				BrandService.Preview rollback = service.preview(upper, blocked);
				assertThrows(SQLException.class, () -> service.rename(rollback, null));
				assertGroup(connection, prefix + "-a", upper);
				assertEquals(upper, value(connection, "PRICE_RULES", "ID", prefix + "-a", "BRAND"));
				assertTrue(connection.getAutoCommit());
			} finally {
				String drop = connection.getMetaData().getDatabaseProductName().equals("MySQL")
						? " DROP CHECK "
						: " DROP CONSTRAINT ";
				try (Statement sql = connection.createStatement()) {
					sql.executeUpdate("ALTER TABLE CATALOG_FALLBACK_PRICES" + drop + constraint);
				}
			}

			BrandService.Preview authorized = service.preview(upper, corrected);
			actor.set(user(session, AppUser.ROLE_SELLER));
			assertFalse(actor.get().hasPermission(BrandService.PERMISSION));
			assertThrows(SecurityException.class, service::findAll);
			assertThrows(SecurityException.class, () -> service.preview(upper, corrected));
			assertThrows(SecurityException.class, () -> service.rename(authorized, null));
			assertGroup(connection, prefix + "-a", upper);
			actor.set(user(session, AppUser.ROLE_ADMINISTRATOR));
			assertTrue(actor.get().hasPermission(BrandService.PERMISSION));
			assertThrows(IllegalArgumentException.class, () -> service.preview(upper, " "));
		} finally {
			for (String table : new String[]{"PRODUCTS", "PRICE_RULES", "CATALOG_FALLBACK_PRODUCTS",
					"CATALOG_FALLBACK_PRICES"}) {
				String key = table.equals("CATALOG_FALLBACK_PRICES") ? "LOOKUP_CODE" : "ID";
				try (PreparedStatement delete = session.getConnection()
						.prepareStatement("DELETE FROM " + table + " WHERE " + key + " LIKE ?")) {
					delete.setString(1, prefix + "%");
					delete.executeUpdate();
				}
			}
			session.close();
		}
	}

	private static void seed(Connection c, String id, String brand, double markup) throws SQLException {
		product(c, id, brand);
		try (PreparedStatement insert = c.prepareStatement(
				"INSERT INTO PRICE_RULES (ID, BRAND, MARKUP_PERCENT, ROUNDING) VALUES (?, ?, ?, 'NONE')")) {
			insert.setString(1, id);
			insert.setString(2, brand);
			insert.setDouble(3, markup);
			insert.executeUpdate();
		}
		try (PreparedStatement insert = c.prepareStatement(
				"INSERT INTO CATALOG_FALLBACK_PRODUCTS (ID, BARCODE, REFERENCE, BRAND, FAMILY) VALUES (?, ?, '123-M', ?, ?)")) {
			insert.setString(1, id);
			insert.setString(2, id);
			insert.setString(3, brand);
			insert.setString(4, brand + "|123-M");
			insert.executeUpdate();
		}
		try (PreparedStatement insert = c.prepareStatement(
				"INSERT INTO CATALOG_FALLBACK_PRICES (LOOKUP_CODE, BRAND, PRICE_SELL) VALUES (?, ?, 17)")) {
			insert.setString(1, id);
			insert.setString(2, brand);
			insert.executeUpdate();
		}
	}

	public static void product(Connection c, String id, String brand) throws SQLException {
		try (PreparedStatement insert = c.prepareStatement(
				"INSERT INTO PRODUCTS (ID, REFERENCE, CODE, NAME, PRICEBUY, PRICESELL, CATEGORY, TAXCAT, BRAND, FAMILY) VALUES (?, ?, ?, ?, 5, 17, 'gift-vouchers', '000', ?, ?)")) {
			insert.setString(1, id);
			insert.setString(2, "123-M-" + id);
			insert.setString(3, id);
			insert.setString(4, id);
			insert.setString(5, brand);
			insert.setString(6, brand + "|123-M-" + id);
			insert.executeUpdate();
		}
	}

	private static void assertGroup(Connection c, String id, String brand) throws SQLException {
		assertEquals(brand, value(c, "PRODUCTS", "ID", id, "BRAND"));
		assertEquals(CatalogVariantModel.family("123-M-" + id, brand), value(c, "PRODUCTS", "ID", id, "FAMILY"));
		assertEquals(17.0, ((Number) value(c, "PRODUCTS", "ID", id, "PRICESELL")).doubleValue());
		assertEquals(brand, value(c, "CATALOG_FALLBACK_PRODUCTS", "ID", id, "BRAND"));
		assertEquals(CatalogVariantModel.family("123-M", brand),
				value(c, "CATALOG_FALLBACK_PRODUCTS", "ID", id, "FAMILY"));
		assertEquals(brand, value(c, "CATALOG_FALLBACK_PRICES", "LOOKUP_CODE", id, "BRAND"));
		assertEquals(17.0,
				((Number) value(c, "CATALOG_FALLBACK_PRICES", "LOOKUP_CODE", id, "PRICE_SELL")).doubleValue());
	}

	public static Object value(Connection c, String table, String key, String id, String column) throws SQLException {
		try (PreparedStatement select = c
				.prepareStatement("SELECT " + column + " FROM " + table + " WHERE " + key + " = ?")) {
			select.setString(1, id);
			try (ResultSet row = select.executeQuery()) {
				return row.next() ? row.getObject(1) : null;
			}
		}
	}
}
