package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CatalogModelHelpersIT {

	@TempDir
	Path directory;

	@Test
	void legacyHelpersPersistExplicitModelsOnInsertUpdateAndFallbackReload() throws Exception {
		String database = directory.resolve("catalogue").toString();
		String url = "jdbc:derby:" + database;
		DatabaseMigrator.migrate(url + ";create=true", null, null);
		Path categories = directory.resolve("categories.tsv");
		Path products = directory.resolve("products.tsv");
		Path prices = directory.resolve("prices.tsv");
		Files.writeString(categories, "test-category\tTest category\n");
		Files.writeString(products,
				"test-product\tREF-S\t9990000000101\tTest product\ttest-category\t1\t2\tMassana\texplicit-model\n");
		Files.writeString(prices, "barcode\treference\tprice_buy\tprice_sell\tbrand\tsource\n");
		run("InsertCatalogRows", url, "", "", categories.toString(), products.toString());
		assertFamily(url, "PRODUCTS", "Massana|explicit-model");
		Files.writeString(products, Files.readString(products).replace("Massana", "Renamed"));
		run("InsertCatalogRows", url, "", "", categories.toString(), products.toString());
		assertFamily(url, "PRODUCTS", "Renamed|explicit-model");
		run("LoadFallbackCatalog", url, "", "", categories.toString(), products.toString(), prices.toString());
		assertFamily(url, "CATALOG_FALLBACK_PRODUCTS", "Renamed|explicit-model");
		run("LoadFallbackCatalog", url, "", "", categories.toString(), products.toString(), prices.toString());
		assertFamily(url, "CATALOG_FALLBACK_PRODUCTS", "Renamed|explicit-model");
		// Destructive helper is exercised only against this disposable test database.
		run("ImportCatalog", database, categories.toString(), products.toString());
		assertFamily(url, "PRODUCTS", "Renamed|explicit-model");
	}

	private static void run(String helper, String... arguments) throws Exception {
		Class.forName(helper).getMethod("main", String[].class).invoke(null, (Object) arguments);
	}

	private static void assertFamily(String url, String table, String expected) throws Exception {
		try (var connection = DriverManager.getConnection(url);
				var statement = connection
						.prepareStatement("SELECT FAMILY FROM " + table + " WHERE ID = 'test-product'");
				var rows = statement.executeQuery()) {
			rows.next();
			assertEquals(expected, rows.getString(1));
		}
	}
}
