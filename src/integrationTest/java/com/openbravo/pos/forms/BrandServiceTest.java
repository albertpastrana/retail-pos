package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.data.loader.Session;
import com.openbravo.pos.inventory.BrandService;
import com.openbravo.pos.inventory.CatalogFamily;
import com.openbravo.pos.inventory.PriceRuleService;
import com.openbravo.pos.inventory.PriceRule;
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
	void renamePreservesModelsWhenEnteringAndLeavingSpecialBrandConventions() throws Exception {
		String url = "jdbc:derby:memory:brandModels" + UUID.randomUUID() + ";create=true";
		migrate(url);
		Session session = new Session(url, null, null);
		try {
			String id = "models-" + UUID.randomUUID();
			seed(session.getConnection(), id, "Masana", 25);
			for (String table : new String[]{"PRODUCTS", "CATALOG_FALLBACK_PRODUCTS"}) {
				try (PreparedStatement update = session.getConnection()
						.prepareStatement("UPDATE " + table + " SET FAMILY = 'Masana|MODEL-7' WHERE ID = ?")) {
					update.setString(1, id);
					update.executeUpdate();
				}
			}
			BrandService service = new BrandService(session, () -> user(session, AppUser.ROLE_MANAGER));
			service.rename(service.preview("Masana", "Massana"), null);
			assertEquals("Massana|MODEL-7", value(session.getConnection(), "PRODUCTS", "ID", id, "FAMILY"));
			assertEquals("Massana|MODEL-7",
					value(session.getConnection(), "CATALOG_FALLBACK_PRODUCTS", "ID", id, "FAMILY"));
			service.rename(service.preview("Massana", "New name"), null);
			for (String table : new String[]{"PRODUCTS", "CATALOG_FALLBACK_PRODUCTS"})
				assertEquals("New name|MODEL-7", value(session.getConnection(), table, "ID", id, "FAMILY"));
			for (boolean historical : new boolean[]{false, true}) {
				String source = "\u2003Old " + historical + "\u2003";
				String paddedId = "padded-" + historical;
				seed(session.getConnection(), paddedId, source, 25);
				String family = historical
						? com.openbravo.pos.inventory.CatalogVariantModel.family("MODEL-7", source)
						: CatalogFamily.of("MODEL-7", source);
				for (String table : new String[]{"PRODUCTS", "CATALOG_FALLBACK_PRODUCTS"}) {
					try (PreparedStatement update = session.getConnection()
							.prepareStatement("UPDATE " + table + " SET FAMILY = ? WHERE ID = ?")) {
						update.setString(1, family);
						update.setString(2, paddedId);
						update.executeUpdate();
					}
				}
				String target = "Clean " + historical;
				service.rename(service.preview(source, target), null);
				for (String table : new String[]{"PRODUCTS", "CATALOG_FALLBACK_PRODUCTS"})
					assertEquals(target + "|MODEL-7", value(session.getConnection(), table, "ID", paddedId, "FAMILY"));
			}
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
	void cleanupFailuresReportCommittedRenameWithoutRollingItBack() throws Exception {
		String url = "jdbc:derby:memory:brandCleanup" + UUID.randomUUID() + ";create=true";
		migrate(url);
		Session observer = new Session(url, null, null);
		java.util.concurrent.atomic.AtomicBoolean failCleanup = new java.util.concurrent.atomic.AtomicBoolean();
		Session connectionFailure = new Session(url, null, null) {
			@Override
			public Connection getConnection() throws SQLException {
				Connection actual = super.getConnection();
				return (Connection) java.lang.reflect.Proxy.newProxyInstance(Connection.class.getClassLoader(),
						new Class[]{Connection.class}, (proxy, method, args) -> {
							try {
								Object result = method.invoke(actual, args);
								if (method.getName().equals("setAutoCommit") && Boolean.TRUE.equals(args[0])
										&& failCleanup.get())
									throw new SQLException("Forced connection cleanup failure");
								return result;
							} catch (java.lang.reflect.InvocationTargetException error) {
								throw error.getCause();
							}
						});
			}
		};
		try {
			String id = "cleanup-" + UUID.randomUUID();
			seed(observer.getConnection(), id, "Old name", 25);
			BrandService service = new BrandService(connectionFailure, () -> user(observer, AppUser.ROLE_MANAGER));
			BrandService.Preview preview = service.preview("Old name", "New name");
			failCleanup.set(true);
			SQLException error = assertThrows(SQLException.class, () -> service.rename(preview, null));
			assertEquals(AppLocal.getIntString("brands.savedCleanupError"), error.getMessage());
			assertGroup(observer.getConnection(), id, "New name");
			assertEquals(25, new PriceRuleService(observer).findForBrand("New name").getMarkupPercent());
		} finally {
			failCleanup.set(false);
			connectionFailure.close();
			observer.close();
		}
	}

	@Test
	void postgres() throws Exception {
		verify(System.getProperty("pos.postgres.url"), System.getProperty("pos.postgres.user"),
				System.getProperty("pos.postgres.password"));
	}

	@Test
	void bulkRepricingReadsRuleMembershipInsideSerializableTransaction() throws Exception {
		String url = "jdbc:derby:memory:brandScope" + UUID.randomUUID() + ";create=true";
		migrate(url);
		Session observer = new Session(url, null, null);
		AtomicReference<String> failAt = new AtomicReference<>("");
		java.util.concurrent.atomic.AtomicBoolean isolationRestored = new java.util.concurrent.atomic.AtomicBoolean();
		Session guarded = new Session(url, null, null) {
			@Override
			public Connection getConnection() throws SQLException {
				Connection actual = super.getConnection();
				return (Connection) java.lang.reflect.Proxy.newProxyInstance(Connection.class.getClassLoader(),
						new Class[]{Connection.class}, (proxy, method, args) -> {
							if (method.getName().equals("setAutoCommit") && Boolean.FALSE.equals(args[0])
									&& failAt.get().equals("setup"))
								throw new SQLException("Forced transaction setup failure");
							if (method.getName().equals("prepareStatement") && args[0].toString()
									.startsWith("SELECT ID, BRAND, MARKUP_PERCENT, ROUNDING FROM PRICE_RULES")) {
								assertFalse(actual.getAutoCommit(),
										"Rule membership must be read inside the update transaction");
								assertEquals(Connection.TRANSACTION_SERIALIZABLE, actual.getTransactionIsolation());
							}
							try {
								Object result = method.invoke(actual, args);
								if (method.getName().equals("setAutoCommit") && Boolean.TRUE.equals(args[0])
										&& (failAt.get().equals("autoCleanup") || failAt.get().equals("bothCleanup")))
									throw new SQLException("Forced auto-commit restoration failure");
								if (method.getName().equals("setTransactionIsolation")
										&& !Integer.valueOf(Connection.TRANSACTION_SERIALIZABLE).equals(args[0])) {
									isolationRestored.set(true);
									if (failAt.get().equals("bothCleanup"))
										throw new SQLException("Forced isolation restoration failure");
								}
								return result;
							} catch (java.lang.reflect.InvocationTargetException error) {
								throw error.getCause();
							}
						});
			}
		};
		try {
			seed(observer.getConnection(), "scope-explicit", "Explicit", 25);
			product(observer.getConnection(), "scope-default", null);
			PriceRuleService rules = new PriceRuleService(observer);
			PriceRule old = rules.findForBrand(null);
			double price = PriceRuleService.calculateGross(5, 0, old, rules.getTaxRegime());
			try (PreparedStatement update = observer.getConnection()
					.prepareStatement("UPDATE PRODUCTS SET PRICESELL = ? WHERE ID = ?")) {
				for (String id : new String[]{"scope-explicit", "scope-default"}) {
					update.setDouble(1, price);
					update.setString(2, id);
					update.executeUpdate();
				}
			}
			PriceRule replacement = new PriceRule(old.getId(), null, 65, PriceRule.ROUND_NONE);
			assertEquals(1, rules.countProductsUsingOldRule(null, old));
			assertEquals(1, new PriceRuleService(guarded).repriceProductsUsingOldRule(null, old, replacement));
			assertEquals(price,
					((Number) value(observer.getConnection(), "PRODUCTS", "ID", "scope-explicit", "PRICESELL"))
							.doubleValue());
			assertEquals(PriceRuleService.calculateGross(5, 0, replacement, rules.getTaxRegime()),
					((Number) value(observer.getConnection(), "PRODUCTS", "ID", "scope-default", "PRICESELL"))
							.doubleValue());
			int originalIsolation = guarded.getConnection().getTransactionIsolation();
			for (String stage : new String[]{"setup", "autoCleanup", "bothCleanup"}) {
				isolationRestored.set(false);
				failAt.set(stage);
				SQLException error = assertThrows(SQLException.class,
						() -> new PriceRuleService(guarded).repriceProductsUsingOldRule(null, old, replacement));
				assertTrue(isolationRestored.get(), "Isolation cleanup must run after " + stage);
				assertEquals(originalIsolation, guarded.getConnection().getTransactionIsolation());
				assertTrue(guarded.getConnection().getAutoCommit());
				if (stage.equals("bothCleanup")) {
					assertEquals("Forced auto-commit restoration failure", error.getMessage());
					assertEquals(1, error.getSuppressed().length);
					assertEquals("Forced isolation restoration failure", error.getSuppressed()[0].getMessage());
				}
			}
			failAt.set("");
		} finally {
			guarded.close();
			observer.close();
		}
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
			assertEquals(25, cachedRules.findForBrand(old).getMarkupPercent());
			try {
				Session otherTill = new Session(url, username, password);
				try {
					PriceRuleService remoteRules = new PriceRuleService(otherTill);
					remoteRules.save(new PriceRule(prefix + "-a", old, 31, PriceRule.ROUND_NONE));
					assertEquals(31, cachedRules.findForBrand(old).getMarkupPercent());
				} finally {
					otherTill.close();
				}
			} finally {
				cachedRules.save(new PriceRule(prefix + "-a", old, 25, PriceRule.ROUND_NONE));
			}
			assertNull(cachedRules.findForBrand(old.toLowerCase(java.util.Locale.ROOT)).getBrand());
			assertNull(cachedRules.findForBrand(old.replace("Typo", "Týpo")).getBrand());
			PriceRule explicit = cachedRules.findForBrand(old);
			double rulePrice = PriceRuleService.calculateGross(5, 0, explicit, cachedRules.getTaxRegime());
			try (PreparedStatement price = connection
					.prepareStatement("UPDATE PRODUCTS SET PRICESELL = ? WHERE ID = ?")) {
				for (String id : new String[]{prefix + "-a", prefix + "-case"}) {
					price.setDouble(1, rulePrice);
					price.setString(2, id);
					price.executeUpdate();
				}
				assertEquals(1, cachedRules.countProductsUsingOldRule(old, explicit));
				assertEquals(1, cachedRules.repriceProductsUsingOldRule(old, explicit,
						new PriceRule(explicit.getId(), old, 35, PriceRule.ROUND_NONE)));
				assertEquals(rulePrice,
						((Number) value(connection, "PRODUCTS", "ID", prefix + "-case", "PRICESELL")).doubleValue());
				for (String id : new String[]{prefix + "-a", prefix + "-case"}) {
					price.setDouble(1, 17);
					price.setString(2, id);
					price.executeUpdate();
				}
			}
			cachedRules.findForBrand(corrected); // The next lookup must observe the committed rename.
			if (connection.getMetaData().getDatabaseProductName().equals("MySQL")) {
				IllegalArgumentException collision = assertThrows(IllegalArgumentException.class,
						() -> service.preview(old, destination.toLowerCase(java.util.Locale.ROOT)));
				assertEquals(AppLocal.getIntString("brands.ruleCollision", destination), collision.getMessage());
				assertThrows(IllegalArgumentException.class,
						() -> service.preview(old, destination.replace("Destination", "Déstination")));
			}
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
			String caseVariant = upper.toLowerCase(java.util.Locale.ROOT);
			service.rename(service.preview(old.toLowerCase(java.util.Locale.ROOT), caseVariant), null);
			assertEquals(caseVariant, value(connection, "PRODUCTS", "ID", prefix + "-case", "BRAND"));
			assertNull(cachedRules.findForBrand(caseVariant).getBrand(),
					"Case variants must not inherit another brand's rule");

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
			assertThrows(IllegalArgumentException.class, () -> service.preview(upper, "\u2003"));
			assertThrows(IllegalArgumentException.class, () -> service.preview(upper, "\u00A0"));
			assertThrows(IllegalArgumentException.class, () -> service.preview(upper, "\u2007\u202F"));
			assertInvalidFamilyLengths(connection, service, prefix);
			assertLegacyUnicodeRuleIdentity(connection, cachedRules, prefix);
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

	private static void assertLegacyUnicodeRuleIdentity(Connection connection, PriceRuleService rules, String prefix)
			throws SQLException {
		String brand = "\u2003" + prefix + "-Legacy\u2003";
		String id = prefix + "-legacy";
		seed(connection, id, brand, 25);
		PriceRule oldRule = rules.findForBrand(brand);
		assertEquals(id, oldRule.getId(), "Imported Unicode padding remains part of the stored rule identity");
		assertNull(rules.findForBrand(brand.strip()).getBrand());
		double price = PriceRuleService.calculateGross(5, 0, oldRule, rules.getTaxRegime());
		try (PreparedStatement update = connection.prepareStatement("UPDATE PRODUCTS SET PRICESELL = ? WHERE ID = ?")) {
			update.setDouble(1, price);
			update.setString(2, id);
			update.executeUpdate();
		}
		assertEquals(1, rules.countProductsUsingOldRule(brand, oldRule));
		int isolation = connection.getTransactionIsolation();
		assertEquals(1,
				rules.repriceProductsUsingOldRule(brand, oldRule, new PriceRule(id, brand, 35, PriceRule.ROUND_NONE)));
		assertEquals(isolation, connection.getTransactionIsolation());
		assertEquals(
				PriceRuleService.calculateGross(5, 0, new PriceRule(id, brand, 35, PriceRule.ROUND_NONE),
						rules.getTaxRegime()),
				((Number) value(connection, "PRODUCTS", "ID", id, "PRICESELL")).doubleValue());
	}

	private static void assertInvalidFamilyLengths(Connection connection, BrandService service, String prefix)
			throws SQLException {
		String id = prefix + "-long";
		String source = "L" + UUID.randomUUID();
		String reference = "R".repeat(210);
		seed(connection, id, source, 25);
		for (String table : new String[]{"PRODUCTS", "CATALOG_FALLBACK_PRODUCTS"}) {
			try (PreparedStatement update = connection
					.prepareStatement("UPDATE " + table + " SET REFERENCE = ?, FAMILY = ? WHERE ID = ?")) {
				update.setString(1, reference);
				update.setString(2, source + "|" + reference);
				update.setString(3, id);
				update.executeUpdate();
			}
			IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
					() -> service.preview(source, prefix + "-LongerName"));
			assertEquals(AppLocal.getIntString("brands.familyTooLong"), error.getMessage());
			try (PreparedStatement update = connection
					.prepareStatement("UPDATE " + table + " SET REFERENCE = 'short', FAMILY = 'short' WHERE ID = ?")) {
				update.setString(1, id);
				update.executeUpdate();
			}
		}
		assertEquals(source, value(connection, "PRODUCTS", "ID", id, "BRAND"));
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
		assertEquals(CatalogFamily.of("123-M-" + id, brand), value(c, "PRODUCTS", "ID", id, "FAMILY"));
		assertEquals(17.0, ((Number) value(c, "PRODUCTS", "ID", id, "PRICESELL")).doubleValue());
		assertEquals(brand, value(c, "CATALOG_FALLBACK_PRODUCTS", "ID", id, "BRAND"));
		assertEquals(CatalogFamily.of("123-M", brand), value(c, "CATALOG_FALLBACK_PRODUCTS", "ID", id, "FAMILY"));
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
