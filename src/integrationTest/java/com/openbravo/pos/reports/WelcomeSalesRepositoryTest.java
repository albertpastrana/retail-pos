package com.openbravo.pos.reports;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

public class WelcomeSalesRepositoryTest {

	@Test
	public void exclusionRemovesHistoricalProductRollupsButNotPaymentsOrOverallTrends() throws Exception {
		try (Connection connection = connection()) {
			createSchema(connection);
			try (Statement sql = connection.createStatement()) {
				sql.executeUpdate("INSERT INTO CATEGORIES VALUES ('goods', 'Goods', NULL), ('bags', 'Bags', NULL)");
				sql.executeUpdate("INSERT INTO PRODUCTS (ID, REFERENCE, NAME, CATEGORY, BRAND, FAMILY) VALUES "
						+ "('p', 'P', 'Product', 'goods', 'Brand', 'Brand|P'), "
						+ "('bag', 'B', 'Bag', 'bags', 'Other', 'Other|B')");
				sql.executeUpdate("INSERT INTO TAXES VALUES "
						+ "('vat', 'VAT', 'cat', '2020-01-01 00:00:00', NULL, NULL, 0.21, FALSE, 1)");
				sql.executeUpdate("INSERT INTO TICKETS VALUES ('sale', 0), ('refund', 1), ('old', 0)");
				sql.executeUpdate("INSERT INTO RECEIPTS VALUES ('sale', '2026-10-10 12:00:00'), "
						+ "('refund', '2026-10-10 13:00:00'), ('old', '2025-10-10 12:00:00')");
				sql.executeUpdate("INSERT INTO TICKETLINES VALUES "
						+ "('sale', 'p', 2, 10, 'vat'), ('sale', 'bag', 8, 1, 'vat'), "
						+ "('sale', NULL, 1, 2, 'vat'), ('refund', 'p', -1, 10, 'vat'), "
						+ "('refund', 'bag', -1, 1, 'vat'), ('old', 'p', 1, 5, 'vat'), "
						+ "('old', 'bag', 1, 1, 'vat')");
				sql.executeUpdate("INSERT INTO TAXLINES VALUES ('s', 'sale', 'vat', 30, 6.30), "
						+ "('r', 'refund', 'vat', -11, -2.31), ('o', 'old', 'vat', 6, 1.26)");
				sql.executeUpdate("INSERT INTO PAYMENTS (RECEIPT, PAYMENT, TOTAL) VALUES "
						+ "('sale', 'cash', 36.30), ('refund', 'cashrefund', -13.31), ('old', 'cash', 7.26)");
				assertEquals(2, load(connection).getProducts().size());

				sql.executeUpdate("UPDATE PRODUCTS SET EXCLUDE_STATS = TRUE WHERE ID = 'bag'");
				WelcomeSalesRepository.WelcomeSalesData data = load(connection);
				assertEquals(1, data.getProducts().size());
				assertEquals("p", data.getProducts().get(0).getRow().getProductId());
				assertEquals(1, data.getProducts().get(0).getRow().getUnits(), 0.000001);
				assertEquals(12.10, data.getProducts().get(0).getRow().getAmount(), 0.000001);
				assertEquals(6.05, data.getProducts().get(0).getPrevious(), 0.000001);
				assertEquals(1, data.getCategories().size());
				assertEquals("Goods", data.getCategories().get(0).getName());
				assertEquals(12.10, data.getCategories().get(0).getAmount(), 0.000001);

				SalesSummaryParameters current = new SalesSummaryParameters(date(2026, 10, 10), date(2026, 10, 11));
				ProductSalesRepository products = new ProductSalesRepository();
				List<ProductSalesRow> rows = products.load(connection, current);
				assertEquals(2, rows.size(), "Manual lines remain visible");
				for (ProductSalesView.Grouping grouping : ProductSalesView.Grouping.values()) {
					ProductSalesView view = ProductSalesView.build(rows, products.categories(connection), "", grouping,
							java.util.Map.of(), "No category", "No brand", "Manual", "Total");
					assertEquals(14.52, view.amount, 0.000001);
					assertEquals(2, view.units, 0.000001);
					assertEquals(1, view.productCount);
					assertEquals(2.42, view.manualAmount, 0.000001);
					if (grouping != ProductSalesView.Grouping.NONE) {
						assertEquals(100,
								view.lines.stream().filter(line -> line.group).mapToDouble(line -> line.share).sum(),
								0.000001);
						assertEquals(100.0 * 12.10 / 14.52, view.lines.stream()
								.filter(line -> line.group && line.productCount == 1).findFirst().orElseThrow().share,
								0.000001);
					}
				}
				ProductSalesView searched = ProductSalesView.build(rows, products.categories(connection), "Bag",
						ProductSalesView.Grouping.NONE, java.util.Map.of(), "No category", "No brand", "Manual",
						"Total");
				assertEquals(0, searched.amount, 0.000001);
				assertEquals(0, searched.productCount);
				assertEquals(22.99,
						data.getPayments().stream().mapToDouble(WelcomeSalesRepository.PaymentInsight::getAmount).sum(),
						0.000001);
				SalesTrend trend = new SalesTrendRepository().load(connection, ReportsWelcomePeriod.MONTH,
						date(2026, 10, 11));
				assertEquals(22.99, java.util.Arrays.stream(trend.current).sum(), 0.000001);

				sql.executeUpdate("UPDATE PRODUCTS SET EXCLUDE_STATS = TRUE");
				assertTrue(load(connection).getProducts().isEmpty());
				assertTrue(load(connection).getCategories().isEmpty());
				assertEquals(1, products.load(connection, current).size(), "All products excluded leaves manual lines");
				sql.executeUpdate("DELETE FROM TICKETLINES WHERE PRODUCT IS NULL");
				assertTrue(products.load(connection, current).isEmpty(), "All-excluded report can be empty");
				sql.executeUpdate("UPDATE PRODUCTS SET EXCLUDE_STATS = FALSE");
				assertEquals(2, load(connection).getProducts().size(), "Unchecking restores historical products");
			}
		}
	}

	@Test
	public void categoryWithSalesOnlyLastYearIsNotComparable() throws Exception {
		try (Connection connection = connection()) {
			createSchema(connection);
			try (Statement statement = connection.createStatement()) {
				statement.executeUpdate(
						"INSERT INTO CATEGORIES VALUES ('current', 'Current', NULL), ('old', 'Old', NULL)");
				statement.executeUpdate(
						"INSERT INTO PRODUCTS (ID, REFERENCE, NAME, CATEGORY, BRAND, FAMILY) VALUES ('p-current', 'C-1', 'Current product', 'current', 'Brand', 'Brand|C'),"
								+ " ('p-old', 'O-1', 'Old product', 'old', 'Brand', 'Brand|O')");
				statement.executeUpdate("INSERT INTO TICKETS VALUES ('now', 0), ('last', 0)");
				statement.executeUpdate(
						"INSERT INTO RECEIPTS VALUES ('now', '2026-10-10 12:00:00'), ('last', '2025-10-10 12:00:00')");
				statement.executeUpdate(
						"INSERT INTO TICKETLINES VALUES ('now', 'p-current', 1, 100, 'vat'), ('last', 'p-current', 1, 80, 'vat'),"
								+ " ('last', 'p-old', 1, 50, 'vat')");
				statement.executeUpdate("INSERT INTO PAYMENTS (RECEIPT, PAYMENT, TOTAL) "
						+ "VALUES ('now', 'cash', 100), ('last', 'cash', 80)");
			}

			WelcomeSalesRepository.WelcomeSalesData data = load(connection);
			WelcomeSalesRepository.CategoryInsight old = data.getCategories().stream()
					.filter(category -> "Old".equals(category.getName())).findFirst().orElseThrow();
			assertEquals(0, old.getAmount(), 0.000001);
			assertEquals(50, old.getPrevious(), 0.000001);
			assertFalse(old.hasComparablePeriods());
		}
	}

	@Test
	public void refundKeepsItsTenderClassification() throws Exception {
		assertEquals(PaymentSalesRepository.CASH, PaymentSalesRepository.classify("cashrefund"));
		assertEquals(PaymentSalesRepository.CARD, PaymentSalesRepository.classify("magcardrefund"));

		try (Connection connection = connection()) {
			createSchema(connection);
			try (Statement statement = connection.createStatement()) {
				statement.executeUpdate("INSERT INTO TICKETS VALUES ('sale', 0), ('refund', 1)");
				statement.executeUpdate(
						"INSERT INTO RECEIPTS VALUES ('sale', '2026-10-10 12:00:00'), ('refund', '2025-10-10 12:00:00')");
				statement.executeUpdate("INSERT INTO PAYMENTS (RECEIPT, PAYMENT, TOTAL) "
						+ "VALUES ('sale', 'cash', 100), ('refund', 'cashrefund', -20)");
			}
			WelcomeSalesRepository.WelcomeSalesData data = load(connection);
			WelcomeSalesRepository.PaymentInsight cash = data.getPayments().stream()
					.filter(payment -> PaymentSalesRepository.CASH.equals(payment.getCategory())).findFirst()
					.orElseThrow();
			WelcomeSalesRepository.PaymentInsight other = data.getPayments().stream()
					.filter(payment -> PaymentSalesRepository.OTHER.equals(payment.getCategory())).findFirst()
					.orElseThrow();
			assertEquals(100, cash.getAmount(), 0.000001);
			assertEquals(-20, cash.getPrevious(), 0.000001);
			assertEquals(0, other.getAmount(), 0.000001);
			assertEquals(0, other.getPrevious(), 0.000001);
			assertTrue(data.getPayments().size() >= 2);
		}
	}

	@Test
	public void topProductsCombineVariantsByModelAndKeepTaxInclusiveAmounts() throws Exception {
		try (Connection connection = connection()) {
			createSchema(connection);
			try (Statement statement = connection.createStatement()) {
				statement.executeUpdate("INSERT INTO CATEGORIES VALUES ('clothes', 'Clothes', NULL)");
				statement.executeUpdate("INSERT INTO TAXES VALUES "
						+ "('vat21', 'VAT 21', 'cat', '2020-01-01 00:00:00', NULL, NULL, 0.21, FALSE, 1), "
						+ "('vat05', 'VAT 5', 'cat', '2020-01-01 00:00:00', NULL, NULL, 0.05, FALSE, 1)");
				statement.executeUpdate("INSERT INTO PRODUCTS (ID, REFERENCE, NAME, CATEGORY, BRAND, FAMILY) VALUES "
						+ "('p-m', '123-M', 'Pyjama blue M', 'clothes', 'Acme', 'Acme|123'), "
						+ "('p-l', '123-L', 'Pyjama blue L', 'clothes', 'Acme', 'Acme|123'), "
						+ "('p-other', '456-M', 'Nightshirt M', 'clothes', 'Acme', 'Acme|456'), "
						+ "('p-pipe', '789-M', 'Piped brand shirt', 'clothes', 'A|B', 'A|B|789')");
				statement.executeUpdate("INSERT INTO TICKETS VALUES ('now-model', 0), ('last-model', 0)");
				statement.executeUpdate("INSERT INTO RECEIPTS VALUES "
						+ "('now-model', '2026-10-10 12:00:00'), ('last-model', '2025-10-10 12:00:00')");
				statement.executeUpdate("INSERT INTO TICKETLINES VALUES "
						+ "('now-model', 'p-m', 2, 10.00, 'vat21'), ('now-model', 'p-l', 1, 11.00, 'vat21'), "
						+ "('now-model', 'p-other', 1, 5.00, 'vat21'), ('now-model', 'p-pipe', 2, 4.00, 'vat21'), "
						+ "('last-model', 'p-m', 1, 10.00, 'vat05'), ('last-model', 'p-l', 1, 10.00, 'vat05')");
				statement.executeUpdate(
						"INSERT INTO TAXLINES VALUES " + "('tax-now', 'now-model', 'vat21', 44.00, 9.24), "
								+ "('tax-last', 'last-model', 'vat05', 20.00, 1.00)");
				statement.executeUpdate("INSERT INTO PAYMENTS (RECEIPT, PAYMENT, TOTAL) VALUES "
						+ "('now-model', 'cash', 53.24), ('last-model', 'cash', 21.00)");
			}

			WelcomeSalesRepository.WelcomeSalesData data = load(connection);
			WelcomeSalesRepository.ProductInsight model = data.getProducts().stream()
					.filter(product -> "Acme 123".equals(product.getRow().getProductName())).findFirst().orElseThrow();
			assertEquals(3, model.getRow().getUnits(), 0.000001);
			assertEquals(37.51, model.getRow().getAmount(), 0.000001);
			assertEquals(21.00, model.getPrevious(), 0.000001);
			WelcomeSalesRepository.ProductInsight other = data.getProducts().stream()
					.filter(product -> "Acme 456".equals(product.getRow().getProductName())).findFirst().orElseThrow();
			assertEquals(1, other.getRow().getUnits(), 0.000001);
			assertEquals(6.05, other.getRow().getAmount(), 0.000001);
			WelcomeSalesRepository.ProductInsight pipedBrand = data.getProducts().stream()
					.filter(product -> "A|B 789".equals(product.getRow().getProductName())).findFirst().orElseThrow();
			assertEquals(9.68, pipedBrand.getRow().getAmount(), 0.000001);
			assertEquals(3, data.getProducts().size());
		}
	}

	@Test
	public void compoundTaxChildrenAreIncludedWhenTheLineStoresItsParentTax() throws Exception {
		try (Connection connection = connection()) {
			createSchema(connection);
			try (Statement statement = connection.createStatement()) {
				statement.executeUpdate("INSERT INTO CATEGORIES VALUES ('clothes', 'Clothes', NULL)");
				statement.executeUpdate("INSERT INTO TAXES VALUES "
						+ "('compound', 'Combined tax', 'cat', '2020-01-01 00:00:00', NULL, NULL, 0, FALSE, 1), "
						+ "('regional', 'Regional', 'cat', '2020-01-01 00:00:00', NULL, 'compound', 0.05, FALSE, 2), "
						+ "('national', 'National', 'cat', '2020-01-01 00:00:00', NULL, 'compound', 0.10, FALSE, 3)");
				statement.executeUpdate("INSERT INTO PRODUCTS (ID, REFERENCE, NAME, CATEGORY, BRAND, FAMILY) VALUES "
						+ "('p', '123-M', 'Pyjama blue M', 'clothes', 'Acme', 'Acme|123')");
				statement.executeUpdate("INSERT INTO TICKETS VALUES ('compound-sale', 0)");
				statement.executeUpdate("INSERT INTO RECEIPTS VALUES ('compound-sale', '2026-10-10 12:00:00')");
				statement.executeUpdate("INSERT INTO TICKETLINES VALUES ('compound-sale', 'p', 1, 100, 'compound')");
				statement.executeUpdate(
						"INSERT INTO TAXLINES VALUES " + "('regional-line', 'compound-sale', 'regional', 100, 5), "
								+ "('national-line', 'compound-sale', 'national', 100, 10)");
				statement.executeUpdate(
						"INSERT INTO PAYMENTS (RECEIPT, PAYMENT, TOTAL) VALUES ('compound-sale', 'cash', 115)");
			}

			WelcomeSalesRepository.ProductInsight model = load(connection).getProducts().get(0);
			assertEquals("Acme 123", model.getRow().getProductName());
			assertEquals(115, model.getRow().getAmount(), 0.000001);
		}
	}

	@Test
	public void savedTaxAmountIsAllocatedOnlyToTheNearestUsedLineTax() throws Exception {
		try (Connection connection = connection()) {
			createSchema(connection);
			try (Statement statement = connection.createStatement()) {
				statement.executeUpdate("INSERT INTO CATEGORIES VALUES ('clothes', 'Clothes', NULL)");
				statement.executeUpdate("INSERT INTO TAXES VALUES "
						+ "('root', 'Root tax', 'cat', '2020-01-01 00:00:00', NULL, NULL, 0, FALSE, 1), "
						+ "('middle', 'Middle tax', 'cat', '2020-01-01 00:00:00', NULL, 'root', 0, FALSE, 2), "
						+ "('leaf', 'Leaf tax', 'cat', '2020-01-01 00:00:00', NULL, 'middle', 0.15, FALSE, 3)");
				statement.executeUpdate("INSERT INTO PRODUCTS (ID, REFERENCE, NAME, CATEGORY, BRAND, FAMILY) VALUES "
						+ "('p-middle', '123-M', 'Middle model', 'clothes', 'Acme', 'Acme|M'), "
						+ "('p-root', '456-M', 'Root model', 'clothes', 'Acme', 'Acme|R')");
				statement.executeUpdate("INSERT INTO TICKETS VALUES ('reparented-tax', 0)");
				statement.executeUpdate("INSERT INTO RECEIPTS VALUES ('reparented-tax', '2026-10-10 12:00:00')");
				statement.executeUpdate(
						"INSERT INTO TICKETLINES VALUES " + "('reparented-tax', 'p-middle', 1, 100, 'middle'), "
								+ "('reparented-tax', 'p-root', 1, 100, 'root')");
				statement.executeUpdate("INSERT INTO TAXLINES VALUES ('leaf-tax', 'reparented-tax', 'leaf', 100, 15)");
				statement.executeUpdate(
						"INSERT INTO PAYMENTS (RECEIPT, PAYMENT, TOTAL) " + "VALUES ('reparented-tax', 'cash', 215)");
			}

			List<WelcomeSalesRepository.ProductInsight> products = load(connection).getProducts();
			WelcomeSalesRepository.ProductInsight middle = products.stream()
					.filter(product -> "Acme M".equals(product.getRow().getProductName())).findFirst().orElseThrow();
			WelcomeSalesRepository.ProductInsight root = products.stream()
					.filter(product -> "Acme R".equals(product.getRow().getProductName())).findFirst().orElseThrow();
			assertEquals(115, middle.getRow().getAmount(), 0.000001);
			assertEquals(100, root.getRow().getAmount(), 0.000001);
			assertEquals(215, products.stream().mapToDouble(product -> product.getRow().getAmount()).sum(), 0.000001);
		}
	}

	@Test
	public void exchangeWithZeroReceiptTaxBaseStillShowsTaxPerModel() throws Exception {
		try (Connection connection = connection()) {
			createSchema(connection);
			try (Statement statement = connection.createStatement()) {
				statement.executeUpdate("INSERT INTO CATEGORIES VALUES ('clothes', 'Clothes', NULL)");
				statement.executeUpdate("INSERT INTO TAXES VALUES "
						+ "('vat21', 'VAT 21', 'cat', '2020-01-01 00:00:00', NULL, NULL, 0.21, FALSE, 1)");
				statement.executeUpdate("INSERT INTO PRODUCTS (ID, REFERENCE, NAME, CATEGORY, BRAND, FAMILY) VALUES "
						+ "('p-in', '123-M', 'Incoming model', 'clothes', 'Acme', 'Acme|IN'), "
						+ "('p-out', '456-M', 'Returned model', 'clothes', 'Acme', 'Acme|OUT')");
				statement.executeUpdate("INSERT INTO TICKETS VALUES ('exchange', 0)");
				statement.executeUpdate("INSERT INTO RECEIPTS VALUES ('exchange', '2026-10-10 12:00:00')");
				statement.executeUpdate("INSERT INTO TICKETLINES VALUES "
						+ "('exchange', 'p-in', 1, 100, 'vat21'), ('exchange', 'p-out', -1, 100, 'vat21')");
				statement.executeUpdate("INSERT INTO TAXLINES VALUES ('exchange-tax', 'exchange', 'vat21', 0, 0)");
				statement
						.executeUpdate("INSERT INTO PAYMENTS (RECEIPT, PAYMENT, TOTAL) VALUES ('exchange', 'cash', 0)");
			}

			List<WelcomeSalesRepository.ProductInsight> products = load(connection).getProducts();
			WelcomeSalesRepository.ProductInsight incoming = products.stream()
					.filter(product -> "Acme IN".equals(product.getRow().getProductName())).findFirst().orElseThrow();
			WelcomeSalesRepository.ProductInsight returned = products.stream()
					.filter(product -> "Acme OUT".equals(product.getRow().getProductName())).findFirst().orElseThrow();
			assertEquals(121, incoming.getRow().getAmount(), 0.000001);
			assertEquals(-121, returned.getRow().getAmount(), 0.000001);
		}
	}

	private static WelcomeSalesRepository.WelcomeSalesData load(Connection connection) throws Exception {
		Date currentStart = date(2026, 10, 1);
		Date currentEnd = date(2026, 11, 1);
		Date previousStart = date(2025, 10, 1);
		Date previousEnd = date(2025, 11, 1);
		return new WelcomeSalesRepository().load(connection, new SalesSummaryParameters(currentStart, currentEnd),
				new SalesSummaryParameters(previousStart, previousEnd));
	}

	private static Connection connection() throws Exception {
		return DriverManager.getConnection("jdbc:derby:memory:welcomeSales" + UUID.randomUUID() + ";create=true");
	}

	private static Date date(int year, int month, int day) {
		return Date.from(LocalDate.of(year, month, day).atStartOfDay(ZoneId.systemDefault()).toInstant());
	}

	private static void createSchema(Connection connection) throws Exception {
		try (Statement statement = connection.createStatement()) {
			statement.executeUpdate(
					"CREATE TABLE CATEGORIES (ID VARCHAR(255), NAME VARCHAR(255), PARENTID VARCHAR(255))");
			statement.executeUpdate(
					"CREATE TABLE PRODUCTS (ID VARCHAR(255), REFERENCE VARCHAR(255), NAME VARCHAR(255), CATEGORY VARCHAR(255), BRAND VARCHAR(255), FAMILY VARCHAR(255), EXCLUDE_STATS BOOLEAN DEFAULT FALSE NOT NULL)");
			statement.executeUpdate(
					"CREATE TABLE TICKETLINES (TICKET VARCHAR(255), PRODUCT VARCHAR(255), UNITS DOUBLE, PRICE DOUBLE, TAXID VARCHAR(255))");
			statement.executeUpdate(
					"CREATE TABLE TAXLINES (ID VARCHAR(255), RECEIPT VARCHAR(255), TAXID VARCHAR(255), BASE DOUBLE, AMOUNT DOUBLE)");
			statement.executeUpdate("CREATE TABLE TAXES (ID VARCHAR(255), NAME VARCHAR(255), CATEGORY VARCHAR(255), "
					+ "VALIDFROM TIMESTAMP, CUSTCATEGORY VARCHAR(255), PARENTID VARCHAR(255), RATE DOUBLE, "
					+ "RATECASCADE BOOLEAN, RATEORDER INTEGER)");
			statement.executeUpdate("CREATE TABLE TICKETS (ID VARCHAR(255), TICKETTYPE INTEGER)");
			statement.executeUpdate("CREATE TABLE RECEIPTS (ID VARCHAR(255), DATENEW TIMESTAMP)");
			statement.executeUpdate("CREATE TABLE PAYMENTS (RECEIPT VARCHAR(255), PAYMENT VARCHAR(255), "
					+ "TOTAL DOUBLE, PAYMENTLABEL VARCHAR(255))");
		}
	}
}
