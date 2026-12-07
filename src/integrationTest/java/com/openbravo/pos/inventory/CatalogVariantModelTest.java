package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.openbravo.pos.forms.DataLogicSales;
import com.openbravo.pos.ticket.CategoryInfo;
import com.openbravo.pos.ticket.ProductInfoExt;

public class CatalogVariantModelTest {

	private static final String FIXTURE_DIR = System.getProperty("pos.projectDir", ".")
			+ "/src/integrationTest/fixtures/catalog/";
	private static final String PRODUCTS = FIXTURE_DIR + "import-products.tsv";
	private static final String CATEGORIES = FIXTURE_DIR + "import-categories.tsv";

	@Test
	public void explicitModelsAndLegacyProfilesAgreeWithPython() throws Exception {
		for (String line : java.nio.file.Files.readAllLines(java.nio.file.Path.of(FIXTURE_DIR, "models.tsv"))) {
			if (line.startsWith("#"))
				continue;
			String[] fields = line.split("\t", -1);
			String[] row = {"id", fields[0], "code", "name", "cat", "0", "0", fields[1], fields[2]};
			assertEquals(fields[3], CatalogImportModel.fromRow(row), line);
		}
		assertEquals("New brand|P761237",
				CatalogFamily.rebrand("Massana|P761237", "changed-reference", "Massana", "New brand"));
		assertEquals("Massana|model-M",
				CatalogFamily.rebrand("Other|model-M", "changed-reference", "Other", " Massana "));
		assertEquals(null, CatalogFamily.rebrand("Other|model", "ref", "Other", " "));
		assertEquals("Massana|ref-M", CatalogFamily.rebrand(null, "ref-M", "Other", "Massana"));
		String padded = "\u2003Old\u2003";
		for (String family : new String[]{CatalogFamily.of("M1", padded), CatalogVariantModel.family("M1", padded)}) {
			assertEquals("M1", CatalogFamily.model(family, padded));
			assertEquals("New|M1", CatalogFamily.rebrand(family, "unrelated-reference", padded, "New"));
		}
		ProcessBuilder command = new ProcessBuilder("python3", "data/test_catalog_models.py")
				.directory(new java.io.File(System.getProperty("pos.projectDir", "."))).redirectErrorStream(true);
		command.environment().put("PYTHONDONTWRITEBYTECODE", "1");
		Process process = command.start();
		String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		assertEquals(0, process.waitFor(), output);
	}

	@Test
	public void groupsSupplierReferencesByModel() {
		assertEquals("3267", CatalogVariantModel.fromReference("3267-358-E", "Avetset"));
		assertEquals("P761237", CatalogVariantModel.fromReference("P761237-R64-3XL", "Massana"));
		assertEquals("26211064", CatalogVariantModel.fromReference("26211064-178-M", "Petrus"));
		assertEquals("26512", CatalogVariantModel.fromReference("26512-11-50", "Dusen"));
		assertEquals("262102", CatalogVariantModel.fromReference("262102-13-XL", "Señoretta"));
		assertEquals("262106", CatalogVariantModel.fromReference("262106-08-M", "Egatex"));
		assertEquals("262201", CatalogVariantModel.fromReference("262201-01-L", "Soy"));
		assertEquals("265652", CatalogVariantModel.fromReference("265652-000017-M", "Muslher"));
		assertEquals("1/10011T", CatalogVariantModel.fromReference("1/10011T NGR XL", "Gisela"));
		assertEquals("A5398E2", CatalogVariantModel.fromReference("A5398E2-1SE XXL/60", "Abanderado"));
		assertEquals("P4716P1", CatalogVariantModel.fromReference("P4716P1-001 L", "Playtex"));
		assertEquals("000M1AC04", CatalogVariantModel.fromReference("000M1AC04-01-UN", "Focenza"));
		assertEquals("2345410", CatalogVariantModel.fromReference("2345410-90-U", "Punto Blanco"));
		assertEquals("8513", CatalogVariantModel.fromReference("8513-UN", "Ruipérez"));
		assertEquals("M0326", CatalogVariantModel.fromReference("M0326-UNICO-M", "Intimalia"));
		assertEquals("00001", CatalogVariantModel.fromReference("00001-L-TIERRA", "Naiara"));
		assertEquals("00001", CatalogVariantModel.fromReference("00001-100-TIERRA", "Selene"));
		assertEquals("12733", CatalogVariantModel.fromReference("12733UNGR", "Ysabel Mora"));
	}

	@Test
	public void leavesUnknownAndSeleneReferencesAlone() {
		assertEquals("06032", CatalogVariantModel.fromReference("06032", "Selene"));
		assertEquals("ABC", CatalogVariantModel.fromReference("ABC", "Other"));
	}

	@Test
	public void familyIsNullWhenBrandOrReferenceIsMissing() {
		assertEquals("Massana|P761237", CatalogVariantModel.family("P761237-R64-3XL", "Massana"));
		assertEquals(null, CatalogVariantModel.family("P761237-R64-3XL", null));
		assertEquals(null, CatalogVariantModel.family(null, "Massana"));
	}

	@Test
	public void findsEveryVariantFromOneScannedBarcode() throws Exception {
		DataLogicSales sales = new DataLogicSales();

		List<ProductInfoExt> massana = sales.getCatalogProductFamily("9990000000101", PRODUCTS, CATEGORIES);
		assertEquals(4, massana.size());
		assertTrue(containsCode(massana, "9990000000104"));
		// P761238 is another Massana model, and the Gisela row splits to the same
		// P761237 model string under a different brand.
		assertFalse(containsCode(massana, "9990000000110"));
		assertFalse(containsCode(massana, "9990000000301"));

		List<ProductInfoExt> avet = sales.getCatalogProductFamily("9990000000201", PRODUCTS, CATEGORIES);
		assertEquals(3, avet.size());
		assertTrue(containsCode(avet, "9990000000203"));
		assertFalse(containsCode(avet, "9990000000210"));
	}

	@Test
	public void receivingImportLoadsTheWholeFamilyButReturnsTheScannedVariant() throws Exception {
		DataLogicSales fixtureSales = new DataLogicSales();
		List<ProductInfoExt> sourceFamily = fixtureSales.getCatalogProductFamily("9990000000101", PRODUCTS, CATEGORIES);
		ProductInfoExt scanned = sourceFamily.get(0);

		List<ProductInfoExt> family = CatalogImportDialog.familyForImport("9990000000101", scanned, fixtureSales,
				PRODUCTS, CATEGORIES);

		assertEquals(4, family.size());
		assertTrue(containsCode(family, "9990000000101"));
		assertTrue(containsCode(family, "9990000000104"));
		assertEquals("9990000000101", CatalogImportDialog.receivingVariant(family, "9990000000101").getCode());
	}

	@Test
	public void keepsOneVariantWhenFallbackHasNoFamily() throws Exception {
		DataLogicSales fixtureSales = new DataLogicSales();
		ProductInfoExt product = new ProductInfoExt();
		product.setCode("9990000000999");
		product.setReference("REF-ONE");
		product.setName("One product");

		List<ProductInfoExt> family = CatalogImportDialog.familyForImport("9990000000999", product, fixtureSales,
				PRODUCTS, CATEGORIES);

		assertEquals(1, family.size());
		assertEquals(product, family.get(0));
	}

	@Test
	public void createsOneEditableVariantForUnknownStockBarcode() throws Exception {
		List<ProductInfoExt> family = CatalogImportDialog.familyForImport("9990000000998", null, new DataLogicSales(),
				PRODUCTS, CATEGORIES);

		assertEquals(1, family.size());
		assertEquals("9990000000998", family.get(0).getCode());
		assertEquals("9990000000998", family.get(0).getReference());
		assertEquals("", family.get(0).getName());
	}

	@Test
	public void doesNotOfferFallbackCategoryThatIsMissingLocally() {
		ProductInfoExt product = new ProductInfoExt();
		product.setCategoryID("missing");

		assertEquals(null, CatalogImportDialog
				.findImportCategory(Arrays.asList(new CategoryInfo("available", "Available", null)), product));
	}

	@Test
	public void keepsFallbackCategoryWhenItExistsLocally() {
		ProductInfoExt product = new ProductInfoExt();
		product.setCategoryID("available");
		CategoryInfo available = new CategoryInfo("available", "Available", null);

		assertEquals(available, CatalogImportDialog.findImportCategory(Arrays.asList(available), product));
	}

	private boolean containsCode(List<ProductInfoExt> products, String code) {
		for (ProductInfoExt product : products) {
			if (code.equals(product.getCode())) {
				return true;
			}
		}
		return false;
	}
}
