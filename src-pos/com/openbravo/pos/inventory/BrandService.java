package com.openbravo.pos.inventory;

import com.openbravo.data.loader.Session;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.AppUser;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.logging.Logger;

/** Renames catalogue text in one transaction; never changes product prices. */
public final class BrandService {

	public static final String PERMISSION = "com.openbravo.pos.inventory.BrandsPanel";
	private static final Logger LOGGER = Logger.getLogger(BrandService.class.getName());
	private final Session session;
	private final Supplier<AppUser> currentUser;

	public enum RuleChoice {
		KEEP_SOURCE, KEEP_TARGET
	}

	public record Brand(String name, int products) {
	}
	public record Counts(int products, int rules, int fallbackProducts, int fallbackPrices) {
		int total() {
			return products + rules + fallbackProducts + fallbackPrices;
		}
	}
	public record Rule(String id, double markup, String rounding) {
	}
	public record Preview(String oldName, String newName, Counts counts, boolean merge, Rule sourceRule,
			Rule targetRule) {
		public boolean ruleConflict() {
			return sourceRule != null && targetRule != null && !sourceRule.equals(targetRule);
		}
	}

	public BrandService(Session session, Supplier<AppUser> currentUser) {
		this.session = session;
		this.currentUser = currentUser;
	}

	public static boolean isManager(AppUser user) {
		return user != null
				&& (AppUser.ROLE_MANAGER.equals(user.getRole()) || AppUser.ROLE_ADMINISTRATOR.equals(user.getRole()));
	}

	private void requireManager() {
		AppUser user = currentUser.get();
		if (!isManager(user) || !user.hasPermission(PERMISSION)) {
			throw new SecurityException(AppLocal.getIntString("brands.denied"));
		}
	}

	public List<Brand> findAll() throws SQLException {
		requireManager();
		Map<String, Integer> counts = new TreeMap<>();
		// Compare the stored spelling in Java: MySQL's usual collation ignores case
		// and accents, whereas stored brand identities use exact spelling.
		for (String table : List.of("PRODUCTS", "PRICE_RULES", "CATALOG_FALLBACK_PRODUCTS",
				"CATALOG_FALLBACK_PRICES")) {
			try (PreparedStatement select = session.getConnection()
					.prepareStatement("SELECT BRAND FROM " + table + " WHERE BRAND IS NOT NULL");
					ResultSet rows = select.executeQuery()) {
				while (rows.next()) {
					String name = rows.getString(1);
					if (!name.isBlank())
						counts.merge(name, "PRODUCTS".equals(table) ? 1 : 0, Integer::sum);
				}
			}
		}
		return counts.entrySet().stream().map(entry -> new Brand(entry.getKey(), entry.getValue())).toList();
	}

	public Preview preview(String oldName, String newName) throws SQLException {
		requireManager();
		String target = newName == null ? "" : newName.strip();
		if (oldName == null || oldName.isBlank()
				|| target.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c))
				|| target.length() > 255 || oldName.equals(target)) {
			throw new IllegalArgumentException(AppLocal.getIntString("brands.invalidName"));
		}
		return preview(session.getConnection(), oldName, target);
	}

	private Preview preview(Connection connection, String source, String target) throws SQLException {
		Counts counts = counts(connection, source);
		if (counts.total() == 0)
			throw new SQLException(AppLocal.getIntString("brands.changed"));
		Rule sourceRule = rule(connection, source);
		Rule targetRule = rule(connection, target);
		validateRuleCollision(connection, target, sourceRule, targetRule);
		validateFamilies(connection, "PRODUCTS", source, target);
		validateFamilies(connection, "CATALOG_FALLBACK_PRODUCTS", source, target);
		return new Preview(source, target, counts, counts(connection, target).total() > 0, sourceRule, targetRule);
	}

	private static void validateRuleCollision(Connection connection, String target, Rule sourceRule, Rule targetRule)
			throws SQLException {
		if (sourceRule == null || targetRule != null)
			return;
		try (PreparedStatement select = connection
				.prepareStatement("SELECT ID, BRAND FROM PRICE_RULES WHERE BRAND = ?")) {
			select.setString(1, target);
			try (ResultSet rows = select.executeQuery()) {
				while (rows.next()) {
					if (!sourceRule.id().equals(rows.getString(1)))
						throw new IllegalArgumentException(
								AppLocal.getIntString("brands.ruleCollision", rows.getString(2)));
				}
			}
		}
	}

	private static void validateFamilies(Connection connection, String table, String source, String target)
			throws SQLException {
		try (PreparedStatement select = connection
				.prepareStatement("SELECT REFERENCE, BRAND, FAMILY FROM " + table + " WHERE BRAND = ?")) {
			select.setString(1, source);
			try (ResultSet rows = select.executeQuery()) {
				while (rows.next()) {
					if (source.equals(rows.getString(2))) {
						String family = CatalogFamily.rebrand(rows.getString(3), rows.getString(1), source, target);
						if (family != null && family.length() > 255)
							throw new IllegalArgumentException(AppLocal.getIntString("brands.familyTooLong"));
					}
				}
			}
		}
	}

	public Counts rename(Preview approved, RuleChoice choice) throws SQLException {
		requireManager();
		Objects.requireNonNull(approved);
		// Revalidate caller-supplied names as well as the confirmation snapshot.
		Preview valid = preview(approved.oldName(), approved.newName());
		if (!valid.equals(approved))
			throw new SQLException(AppLocal.getIntString("brands.changed"));
		Connection connection = session.getConnection();
		if (!connection.getAutoCommit())
			throw new SQLException("Brand rename requires its own transaction");
		int isolation = connection.getTransactionIsolation();
		Counts changed;
		boolean committed = false;
		boolean transactionStarted = false;
		Throwable failure = null;
		try {
			connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
			connection.setAutoCommit(false);
			transactionStarted = true;
			Preview current = preview(connection, approved.oldName(), approved.newName());
			if (!approved.equals(current))
				throw new SQLException(AppLocal.getIntString("brands.changed"));
			if (current.ruleConflict() && choice == null)
				throw new IllegalArgumentException(AppLocal.getIntString("brands.ruleConflict"));
			int products = renameFamilies(connection, "PRODUCTS", current);
			int fallback = renameFamilies(connection, "CATALOG_FALLBACK_PRODUCTS", current);
			int rules = 0;
			if (current.ruleConflict()) {
				String discarded = (choice == RuleChoice.KEEP_SOURCE ? current.targetRule() : current.sourceRule())
						.id();
				try (PreparedStatement delete = connection.prepareStatement("DELETE FROM PRICE_RULES WHERE ID = ?")) {
					delete.setString(1, discarded);
					rules += delete.executeUpdate();
				}
			}
			rules += renameColumn(connection, "PRICE_RULES", current);
			int prices = renameColumn(connection, "CATALOG_FALLBACK_PRICES", current);
			changed = new Counts(products, rules, fallback, prices);
			connection.commit();
			committed = true;
			LOGGER.info("event=brand_renamed old_name=" + logName(approved.oldName()) + " new_name="
					+ logName(approved.newName()) + " products=" + changed.products() + " price_rules="
					+ changed.rules() + " fallback_products=" + changed.fallbackProducts() + " fallback_prices="
					+ changed.fallbackPrices());
		} catch (SQLException | RuntimeException error) {
			failure = error;
			if (!committed && transactionStarted) {
				try {
					connection.rollback();
				} catch (SQLException rollback) {
					error.addSuppressed(rollback);
				}
			}
			throw error;
		} finally {
			restoreConnection(connection, isolation, committed, failure);
		}
		return changed;
	}

	private static void restoreConnection(Connection connection, int isolation, boolean committed, Throwable failure)
			throws SQLException {
		SQLException cleanup = null;
		try {
			connection.setAutoCommit(true);
		} catch (SQLException error) {
			cleanup = error;
		}
		try {
			connection.setTransactionIsolation(isolation);
		} catch (SQLException error) {
			if (cleanup == null)
				cleanup = error;
			else
				cleanup.addSuppressed(error);
		}
		if (cleanup != null) {
			if (failure != null)
				failure.addSuppressed(cleanup);
			else if (committed)
				throw new SQLException(AppLocal.getIntString("brands.savedCleanupError"), cleanup);
			else
				throw cleanup;
		}
	}

	private static String logName(String value) {
		return value.replace('\n', ' ').replace('\r', ' ');
	}

	private static Counts counts(Connection connection, String brand) throws SQLException {
		return new Counts(count(connection, "PRODUCTS", brand), count(connection, "PRICE_RULES", brand),
				count(connection, "CATALOG_FALLBACK_PRODUCTS", brand),
				count(connection, "CATALOG_FALLBACK_PRICES", brand));
	}

	private static int count(Connection connection, String table, String brand) throws SQLException {
		try (PreparedStatement select = connection
				.prepareStatement("SELECT BRAND FROM " + table + " WHERE BRAND = ?")) {
			select.setString(1, brand);
			try (ResultSet rows = select.executeQuery()) {
				int count = 0;
				while (rows.next())
					if (brand.equals(rows.getString(1)))
						count++;
				return count;
			}
		}
	}

	private static Rule rule(Connection connection, String brand) throws SQLException {
		try (PreparedStatement select = connection
				.prepareStatement("SELECT ID, MARKUP_PERCENT, ROUNDING, BRAND FROM PRICE_RULES WHERE BRAND = ?")) {
			select.setString(1, brand);
			try (ResultSet rows = select.executeQuery()) {
				while (rows.next()) {
					if (brand.equals(rows.getString(4)))
						return new Rule(rows.getString(1), rows.getDouble(2), rows.getString(3));
				}
				return null;
			}
		}
	}

	private static int renameColumn(Connection connection, String table, Preview preview) throws SQLException {
		String key = "CATALOG_FALLBACK_PRICES".equals(table) ? "LOOKUP_CODE" : "ID";
		List<String> ids = new ArrayList<>();
		try (PreparedStatement select = connection
				.prepareStatement("SELECT " + key + ", BRAND FROM " + table + " WHERE BRAND = ?")) {
			select.setString(1, preview.oldName());
			try (ResultSet rows = select.executeQuery()) {
				while (rows.next())
					if (preview.oldName().equals(rows.getString(2)))
						ids.add(rows.getString(1));
			}
		}
		try (PreparedStatement update = connection
				.prepareStatement("UPDATE " + table + " SET BRAND = ? WHERE " + key + " = ?")) {
			for (String id : ids) {
				update.setString(1, preview.newName());
				update.setString(2, id);
				update.addBatch();
			}
			update.executeBatch();
			return ids.size();
		}
	}

	private static int renameFamilies(Connection connection, String table, Preview preview) throws SQLException {
		List<String[]> products = new ArrayList<>();
		try (PreparedStatement select = connection
				.prepareStatement("SELECT ID, REFERENCE, BRAND, FAMILY FROM " + table + " WHERE BRAND = ?")) {
			select.setString(1, preview.oldName());
			try (ResultSet rows = select.executeQuery()) {
				while (rows.next()) {
					if (preview.oldName().equals(rows.getString(3)))
						products.add(new String[]{rows.getString(1), rows.getString(2), rows.getString(4)});
				}
			}
		}
		String timestamp = "PRODUCTS".equals(table) ? ", UPDATED_AT = CURRENT_TIMESTAMP" : "";
		try (PreparedStatement update = connection
				.prepareStatement("UPDATE " + table + " SET BRAND = ?, FAMILY = ?" + timestamp + " WHERE ID = ?")) {
			for (String[] product : products) {
				update.setString(1, preview.newName());
				update.setString(2,
						CatalogFamily.rebrand(product[2], product[1], preview.oldName(), preview.newName()));
				update.setString(3, product[0]);
				update.addBatch();
			}
			update.executeBatch();
		}
		return products.size();
	}
}
