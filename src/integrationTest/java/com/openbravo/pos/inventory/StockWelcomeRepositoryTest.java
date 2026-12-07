package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.junit.jupiter.api.Test;

class StockWelcomeRepositoryTest {
	@Test
	void scanCombinesCatalogueTaxStockAndOpenOrderWithoutDuplicatingAProduct() throws Exception {
		try (Connection connection = DriverManager.getConnection("jdbc:derby:memory:stockWelcomeIT;create=true");
				Statement sql = connection.createStatement()) {
			sql.executeUpdate("CREATE TABLE CATEGORIES (ID VARCHAR(40), NAME VARCHAR(80), PARENTID VARCHAR(40))");
			sql.executeUpdate("CREATE TABLE TAXCATEGORIES (ID VARCHAR(40), NAME VARCHAR(80))");
			sql.executeUpdate(
					"CREATE TABLE TAXES (CATEGORY VARCHAR(40), CUSTCATEGORY VARCHAR(40), VALIDFROM TIMESTAMP, RATE DOUBLE)");
			sql.executeUpdate(
					"CREATE TABLE PRODUCTS (ID VARCHAR(40), NAME VARCHAR(80), REFERENCE VARCHAR(40), CODE VARCHAR(40), PRICESELL DOUBLE, SALE_PERCENT DOUBLE, CATEGORY VARCHAR(40), TAXCAT VARCHAR(40), BRAND VARCHAR(40), FAMILY VARCHAR(80))");
			sql.executeUpdate(
					"CREATE TABLE PRICE_RULES (BRAND VARCHAR(40), MARKUP_PERCENT DOUBLE, ROUNDING VARCHAR(30))");
			sql.executeUpdate("CREATE TABLE STOCKCURRENT (PRODUCT VARCHAR(40), UNITS DOUBLE)");
			sql.executeUpdate("CREATE TABLE STOCKDIARY (PRODUCT VARCHAR(40), DATENEW TIMESTAMP)");
			sql.executeUpdate(
					"CREATE TABLE REPLENISHMENT_ENTRIES (ID VARCHAR(40), OPEN_PRODUCT_ID VARCHAR(40), STATUS VARCHAR(20), CUSTOMER_ID VARCHAR(40), CUSTOMER_NAME VARCHAR(80), CREATED_AT TIMESTAMP)");
			sql.executeUpdate(
					"INSERT INTO CATEGORIES VALUES ('food', 'Food', NULL), ('c', 'Dairy', 'food'), ('gift-vouchers', 'Vouchers', NULL)");
			sql.executeUpdate("INSERT INTO TAXCATEGORIES VALUES ('t', 'Reduced')");
			sql.executeUpdate(
					"INSERT INTO TAXES VALUES ('t', NULL, '2020-01-01 00:00:00', 0.08), ('t', NULL, '2025-01-01 00:00:00', 0.10)");
			sql.executeUpdate(
					"INSERT INTO PRODUCTS VALUES ('milk', 'Milk', 'REF1', '12345678', 2.50, 15, 'c', 't', 'Farm', 'Sleepwear')");
			sql.executeUpdate(
					"INSERT INTO PRODUCTS VALUES ('suje-blanc', 'Suje Blanc', 'OTHER', '87654321', 3.50, 10, 'c', 't', 'Other', 'Bedding')");
			sql.executeUpdate("INSERT INTO PRICE_RULES VALUES ('Farm', 25, 'CENT')");
			sql.executeUpdate("INSERT INTO STOCKCURRENT VALUES ('milk', 3), ('milk', -5)");
			sql.executeUpdate("INSERT INTO STOCKDIARY VALUES ('milk', '2026-09-20 12:00:00')");
			sql.executeUpdate(
					"INSERT INTO REPLENISHMENT_ENTRIES (ID, OPEN_PRODUCT_ID, STATUS, CUSTOMER_ID, CUSTOMER_NAME, CREATED_AT) VALUES ('pending-customer', 'milk', 'PENDING', 'customer', 'Ana', '2026-09-18 12:00:00')");
			StockWelcomeRepository repository = new StockWelcomeRepository(connection);
			assertFalse(repository.emptyCatalogue());
			for (String term : new String[]{"12345678", "REF1", "REF", "mil"}) {
				assertEquals(1, repository.search(term).size());
				StockWelcomeRepository.Product product = repository.search(term).get(0);
				assertEquals(2.50, product.price);
				assertEquals(15, product.salePercent);
				assertEquals(-2, product.units);
				assertEquals("Dairy", product.category);
				assertEquals("Food", product.categoryParent);
				assertEquals("Reduced", product.tax);
				assertEquals(0.10, product.taxRate);
				assertEquals(25.0, product.ruleMarkup);
				assertEquals("CENT", product.ruleRounding);
				assertEquals("PENDING", product.status);
				assertEquals("Ana", product.customer);
				assertEquals("2026-09-18 12:00:00.0", product.replenishmentCreated.toString());
			}
			assertTrue(repository.search("not found").isEmpty());
			assertEquals(1, repository.search("suje blan").size());
			assertTrue(repository.search("suje zzz").isEmpty());
			assertEquals("milk", repository.search("farm dairy").get(0).id);
			assertEquals("milk", repository.search("sleep dairy").get(0).id);
			assertTrue(repository.search("farm food").isEmpty());
			assertTrue(repository.search("farm missing").isEmpty());
			assertEquals(2, repository.search("").size());
			StockWelcomeRepository.Queue queue = repository.queue();
			assertEquals(1, queue.pending);
			assertEquals(0, queue.ordered);
			assertEquals(1, queue.customers);
			assertEquals("2026-09-18 12:00:00.0", queue.oldest.toString());
			sql.executeUpdate(
					"INSERT INTO REPLENISHMENT_ENTRIES (ID, STATUS, CUSTOMER_ID, CUSTOMER_NAME, CREATED_AT) VALUES "
							+ "('pending-no-customer', 'PENDING', NULL, NULL, '2026-09-19 12:00:00'), "
							+ "('ordered-no-customer', 'ORDERED', NULL, NULL, '2026-09-20 12:00:00'), "
							+ "('ordered-customer', 'ORDERED', 'waiting', 'Waiting', '2026-09-21 12:00:00'), "
							+ "('received-customer', 'RECEIVED', 'closed', 'Closed', '2026-09-22 12:00:00'), "
							+ "('received-no-customer', 'RECEIVED', NULL, NULL, '2026-09-23 12:00:00'), "
							+ "('delivered-customer', 'DELIVERED', 'delivered', 'Delivered', '2026-09-24 12:00:00'), "
							+ "('delivered-no-customer', 'DELIVERED', NULL, NULL, '2026-09-25 12:00:00')");
			queue = repository.queue();
			assertEquals(2, queue.pending);
			assertEquals(2, queue.ordered);
			assertEquals(2, queue.customers);
			sql.executeUpdate("DELETE FROM REPLENISHMENT_ENTRIES");
			assertEquals(0, repository.queue().pending + repository.queue().ordered + repository.queue().customers);
			sql.executeUpdate("DELETE FROM PRODUCTS");
			assertTrue(repository.emptyCatalogue());
		}
	}
}
