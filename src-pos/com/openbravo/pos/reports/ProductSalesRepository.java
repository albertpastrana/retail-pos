package com.openbravo.pos.reports;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import com.openbravo.pos.sales.TaxesException;
import com.openbravo.pos.sales.TaxesLogic;
import com.openbravo.pos.ticket.TaxInfo;
import com.openbravo.pos.ticket.TicketLineInfo;
import com.openbravo.pos.ticket.TicketTaxInfo;

/** Database boundary for product sales. */
public final class ProductSalesRepository {

	private static final String SALES_SQL = "SELECT T.ID, L.PRODUCT, P.REFERENCE, P.NAME, P.CATEGORY, P.BRAND, "
			+ "P.FAMILY, L.TAXID, SUM(L.UNITS), SUM(L.UNITS * L.PRICE), COUNT(*), P.EXCLUDE_STATS "
			+ "FROM TICKETLINES L " + "JOIN TICKETS T ON T.ID = L.TICKET " + "JOIN RECEIPTS R ON R.ID = T.ID "
			+ "LEFT JOIN PRODUCTS P ON P.ID = L.PRODUCT " + "WHERE R.DATENEW >= ? AND R.DATENEW < ? "
			+ "AND T.TICKETTYPE IN (0, 1) "
			+ "GROUP BY T.ID, L.PRODUCT, P.REFERENCE, P.NAME, P.CATEGORY, P.BRAND, P.FAMILY, L.TAXID, P.EXCLUDE_STATS "
			+ "ORDER BY SUM(L.UNITS * L.PRICE) DESC, P.NAME";
	private static final String TAXLINES_SQL = "SELECT X.RECEIPT, X.TAXID, SUM(X.AMOUNT) FROM TAXLINES X "
			+ "JOIN RECEIPTS R ON R.ID = X.RECEIPT WHERE R.DATENEW >= ? AND R.DATENEW < ? "
			+ "GROUP BY X.RECEIPT, X.TAXID";
	private static final String TAXES_SQL = "SELECT ID, NAME, CATEGORY, VALIDFROM, CUSTCATEGORY, PARENTID, RATE, "
			+ "RATECASCADE, RATEORDER FROM TAXES";

	public Map<String, Category> categories(Connection connection) throws SQLException {
		Map<String, Category> categories = new HashMap<>();
		try (PreparedStatement statement = connection.prepareStatement("SELECT ID, NAME, PARENTID FROM CATEGORIES");
				ResultSet result = statement.executeQuery()) {
			while (result.next()) {
				Category category = new Category(result.getString(1), result.getString(2), result.getString(3));
				categories.put(category.id, category);
			}
		}
		return categories;
	}

	static String categoryPath(String id, Map<String, Category> categories) {
		List<String> names = new ArrayList<>();
		Set<String> visited = new HashSet<>();
		while (id != null && visited.add(id) && categories.containsKey(id)) {
			Category category = categories.get(id);
			names.add(0, category.name);
			id = category.parentId;
		}
		return String.join(" › ", names);
	}

	static final class Category {
		final String id;
		final String name;
		final String parentId;

		Category(String id, String name, String parentId) {
			this.id = id;
			this.name = name;
			this.parentId = parentId;
		}
	}

	public List<ProductSalesRow> load(Connection connection, SalesSummaryParameters parameters) throws SQLException {
		List<TaxInfo> taxInfos = taxInfos(connection);
		Map<String, TaxInfo> taxesById = new HashMap<>();
		for (TaxInfo tax : taxInfos) {
			taxesById.put(tax.getId(), tax);
		}
		TaxesLogic taxesLogic = new TaxesLogic(taxInfos);
		List<LineSales> lines = new ArrayList<>();
		try (PreparedStatement statement = connection.prepareStatement(SALES_SQL)) {
			statement.setTimestamp(1, new java.sql.Timestamp(parameters.getStartInclusive().getTime()));
			statement.setTimestamp(2, new java.sql.Timestamp(parameters.getEndExclusive().getTime()));
			try (ResultSet result = statement.executeQuery()) {
				while (result.next()) {
					lines.add(new LineSales(result.getString(1), result.getString(2), valueOrEmpty(result.getString(3)),
							valueOrEmpty(result.getString(4)), result.getString(5), valueOrEmpty(result.getString(6)),
							valueOrEmpty(result.getString(7)), result.getString(8), result.getDouble(9),
							result.getDouble(10), result.getLong(11), result.getBoolean(12)));
				}
			}
		}

		Map<String, Map<String, Double>> baseByReceiptTax = new HashMap<>();
		Map<String, Set<String>> lineTaxIdsByReceipt = new HashMap<>();
		for (LineSales line : lines) {
			add(baseByReceiptTax, line.receipt, line.taxId, line.base);
			lineTaxIdsByReceipt.computeIfAbsent(line.receipt, ignored -> new HashSet<>()).add(line.taxId);
		}
		Map<String, Map<String, Double>> taxByReceiptTax = taxAmountsByLineTax(connection, parameters, taxesById,
				lineTaxIdsByReceipt);
		Map<ProductKey, ProductTotals> products = new HashMap<>();
		for (LineSales line : lines) {
			// Keep every line in the receipt/tax base above. Filtering in SQL would
			// allocate excluded products' saved taxes to the remaining products.
			if (line.excludeStats) {
				continue;
			}
			double taxBase = value(baseByReceiptTax, line.receipt, line.taxId);
			double taxAmount = value(taxByReceiptTax, line.receipt, line.taxId);
			double tax = Math.abs(taxBase) > 0.0000001
					? line.base * taxAmount / taxBase
					: calculateTax(line.base, line.taxId, taxesById, taxesLogic);
			ProductKey key = new ProductKey(line.productId, line.reference, line.productName, line.categoryId,
					line.brand, line.family);
			products.computeIfAbsent(key, ignored -> new ProductTotals(line)).add(line, tax);
		}

		List<ProductSalesRow> rows = new ArrayList<>();
		for (ProductTotals totals : products.values()) {
			LineSales line = totals.representative;
			rows.add(new ProductSalesRow(line.productId, line.reference, line.productName, "", line.categoryId,
					line.brand, line.family, line.productId == null, totals.units, totals.amount, totals.lineCount));
		}
		return rows;
	}

	private List<TaxInfo> taxInfos(Connection connection) throws SQLException {
		List<TaxInfo> taxes = new ArrayList<>();
		try (PreparedStatement statement = connection.prepareStatement(TAXES_SQL);
				ResultSet result = statement.executeQuery()) {
			while (result.next()) {
				int orderValue = result.getInt(9);
				Integer order = result.wasNull() ? null : orderValue;
				taxes.add(new TaxInfo(result.getString(1), result.getString(2), result.getString(3),
						result.getTimestamp(4), result.getString(5), result.getString(6), result.getDouble(7),
						result.getBoolean(8), order));
			}
		}
		return taxes;
	}

	private Map<String, Map<String, Double>> taxAmountsByLineTax(Connection connection,
			SalesSummaryParameters parameters, Map<String, TaxInfo> taxesById,
			Map<String, Set<String>> lineTaxIdsByReceipt) throws SQLException {
		Map<String, Map<String, Double>> resultByReceipt = new HashMap<>();
		try (PreparedStatement statement = connection.prepareStatement(TAXLINES_SQL)) {
			statement.setTimestamp(1, new java.sql.Timestamp(parameters.getStartInclusive().getTime()));
			statement.setTimestamp(2, new java.sql.Timestamp(parameters.getEndExclusive().getTime()));
			try (ResultSet result = statement.executeQuery()) {
				while (result.next()) {
					String receipt = result.getString(1);
					String taxId = result.getString(2);
					double amount = result.getDouble(3);
					Set<String> lineTaxIds = lineTaxIdsByReceipt.get(receipt);
					String allocatedTaxId = lineTaxIds != null && lineTaxIds.contains(taxId) ? taxId : null;
					Set<String> seen = new HashSet<>();
					while (allocatedTaxId == null && taxId != null && seen.add(taxId)) {
						TaxInfo tax = taxesById.get(taxId);
						taxId = tax == null ? null : tax.getParentID();
						if (taxId != null && lineTaxIds != null && lineTaxIds.contains(taxId)) {
							allocatedTaxId = taxId;
						}
					}
					if (allocatedTaxId != null) {
						add(resultByReceipt, receipt, allocatedTaxId, amount);
					}
				}
			}
		}
		return resultByReceipt;
	}

	private void add(Map<String, Map<String, Double>> values, String receipt, String taxId, double amount) {
		values.computeIfAbsent(receipt, ignored -> new HashMap<>()).merge(taxId, amount, Double::sum);
	}

	private double value(Map<String, Map<String, Double>> values, String receipt, String taxId) {
		Map<String, Double> byTax = values.get(receipt);
		return byTax == null ? 0 : byTax.getOrDefault(taxId, 0.0);
	}

	private double calculateTax(double base, String taxId, Map<String, TaxInfo> taxesById, TaxesLogic taxesLogic)
			throws SQLException {
		TaxInfo tax = taxesById.get(taxId);
		if (tax == null || base == 0) {
			return 0;
		}
		try {
			double amount = 0;
			for (TicketTaxInfo lineTax : taxesLogic.calculateTaxes(new TicketLineInfo(null, 1, base, tax))) {
				amount += lineTax.getTax();
			}
			return amount;
		} catch (TaxesException e) {
			throw new SQLException("Unable to calculate tax-inclusive product sales", e);
		}
	}

	private static final class LineSales {
		final String receipt;
		final String productId;
		final String reference;
		final String productName;
		final String categoryId;
		final String brand;
		final String family;
		final String taxId;
		final double units;
		final double base;
		final long lineCount;
		final boolean excludeStats;

		LineSales(String receipt, String productId, String reference, String productName, String categoryId,
				String brand, String family, String taxId, double units, double base, long lineCount,
				boolean excludeStats) {
			this.receipt = receipt;
			this.productId = productId;
			this.reference = reference;
			this.productName = productName;
			this.categoryId = categoryId;
			this.brand = brand;
			this.family = family;
			this.taxId = taxId;
			this.units = units;
			this.base = base;
			this.lineCount = lineCount;
			this.excludeStats = excludeStats;
		}
	}

	private static final class ProductKey {
		final String productId;
		final String reference;
		final String productName;
		final String categoryId;
		final String brand;
		final String family;

		ProductKey(String productId, String reference, String productName, String categoryId, String brand,
				String family) {
			this.productId = productId;
			this.reference = reference;
			this.productName = productName;
			this.categoryId = categoryId;
			this.brand = brand;
			this.family = family;
		}

		@Override
		public boolean equals(Object other) {
			if (!(other instanceof ProductKey)) {
				return false;
			}
			ProductKey key = (ProductKey) other;
			return Objects.equals(productId, key.productId) && Objects.equals(reference, key.reference)
					&& Objects.equals(productName, key.productName) && Objects.equals(categoryId, key.categoryId)
					&& Objects.equals(brand, key.brand) && Objects.equals(family, key.family);
		}

		@Override
		public int hashCode() {
			return Objects.hash(productId, reference, productName, categoryId, brand, family);
		}
	}

	private static final class ProductTotals {
		final LineSales representative;
		double units;
		double amount;
		long lineCount;

		ProductTotals(LineSales representative) {
			this.representative = representative;
		}

		void add(LineSales line, double tax) {
			units += line.units;
			amount += line.base + tax;
			lineCount += line.lineCount;
		}
	}

	private static String valueOrEmpty(String value) {
		return value == null ? "" : value;
	}
}
