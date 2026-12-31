package com.openbravo.pos.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.openbravo.data.loader.Session;
import java.sql.Statement;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReplenishmentExportOrderTest {
	@Test
	void optionalDetailsAreIndependentLocalizedAndNeverIncludePhones() {
		java.util.Locale original = java.util.Locale.getDefault();
		try {
			ReplenishmentEntry entry = new ReplenishmentEntry();
			entry.manualDescription = "Jumper";
			entry.customerName = "  Maria\r\nFerrer ";
			entry.customerPhone = "PRIVATE-PHONE";
			entry.creatorName = "PRIVATE-SELLER";
			entry.note = "  Blau\tclar\nsi us plau ";
			for (java.util.Locale locale : List.of(java.util.Locale.ENGLISH, new java.util.Locale("es"),
					new java.util.Locale("ca"))) {
				com.openbravo.pos.forms.AppLocal.setLocale(locale);
				String base = ReplenishmentOrderText.format(List.of(entry));
				String customer = "  " + com.openbravo.pos.forms.AppLocal.getIntString("Replenishment.CustomerColumn")
						+ ": Maria Ferrer\n";
				String note = "  " + com.openbravo.pos.forms.AppLocal.getIntString("Replenishment.Note")
						+ ": Blau clar si us plau\n";
				assertEquals(base, ReplenishmentOrderText.format(List.of(entry), false, false));
				assertEquals(base + customer, ReplenishmentOrderText.format(List.of(entry), false, true));
				assertEquals(base + note, ReplenishmentOrderText.format(List.of(entry), true, false));
				assertEquals(base + customer + note, ReplenishmentOrderText.format(List.of(entry), true, true));
			}
			entry.note = " \n\t ";
			entry.customerName = null;
			assertEquals(ReplenishmentOrderText.format(List.of(entry)),
					ReplenishmentOrderText.format(List.of(entry), true, true));
		} finally {
			com.openbravo.pos.forms.AppLocal.setLocale(original);
		}
	}

	@Test
	void exportSortsFilteredEntriesByCatalogueBrandAndFamilyWithoutChangingListOrder() throws Exception {
		Session session = new Session("jdbc:derby:memory:replenishmentExport" + UUID.randomUUID() + ";create=true",
				null, null);
		try (Statement sql = session.getConnection().createStatement()) {
			sql.execute("CREATE TABLE PEOPLE (ID VARCHAR(40), NAME VARCHAR(80))");
			sql.execute("CREATE TABLE CUSTOMERS (ID VARCHAR(40), PHONE VARCHAR(40))");
			sql.execute("CREATE TABLE PRODUCTS (ID VARCHAR(40), BRAND VARCHAR(80), FAMILY VARCHAR(80))");
			sql.execute("CREATE TABLE REPLENISHMENT_ENTRIES (ID VARCHAR(40), PRODUCT_ID VARCHAR(40), "
					+ "PRODUCT_REFERENCE VARCHAR(40), PRODUCT_NAME VARCHAR(80), PRODUCT_EAN VARCHAR(40), "
					+ "VARIANT_SIZE VARCHAR(40), VARIANT_COLOUR VARCHAR(40), MANUAL_DESCRIPTION VARCHAR(80), "
					+ "MANUAL_EAN VARCHAR(40), NOTE VARCHAR(80), CUSTOMER_ID VARCHAR(40), CUSTOMER_NAME VARCHAR(80), "
					+ "STATUS VARCHAR(20), RECEIVED_AT TIMESTAMP, NOTIFIED_AT TIMESTAMP, NOTIFIED_BY VARCHAR(255), CREATED_AT TIMESTAMP, UPDATED_AT TIMESTAMP, CREATED_BY VARCHAR(40), UPDATED_BY VARCHAR(40), SUPPLIER_ID VARCHAR(40), QUANTITY INTEGER DEFAULT 1 NOT NULL)");
			sql.execute("INSERT INTO PRODUCTS VALUES ('alpha2', 'Alpha', 'Alpha|Two'), "
					+ "('beta', 'Beta', 'Beta|One'), ('alpha1', 'Alpha', 'Alpha|One'), "
					+ "('alpha1b', 'Alpha', 'Alpha|One'), ('noFamily', 'Alpha', NULL), ('noBrand', NULL, NULL)");
			sql.execute("INSERT INTO REPLENISHMENT_ENTRIES "
					+ "(ID, PRODUCT_ID, PRODUCT_NAME, CUSTOMER_ID, CUSTOMER_NAME, STATUS, CREATED_AT) VALUES "
					+ "('manual', NULL, 'Manual', 'c', 'Ana', 'PENDING', '2026-10-24 12:10:00'), "
					+ "('noBrand', 'noBrand', 'No brand', 'c', 'Ana', 'PENDING', '2026-10-24 12:09:00'), "
					+ "('alpha2', 'alpha2', 'Alpha Two', 'c', 'Ana', 'PENDING', '2026-10-24 12:08:00'), "
					+ "('alpha1', 'alpha1', 'Alpha One', 'c', 'Ana', 'PENDING', '2026-10-24 12:07:00'), "
					+ "('alpha1b', 'alpha1b', 'Alpha One', 'c', 'Ana', 'PENDING', '2026-10-24 12:07:00'), "
					+ "('noFamily', 'noFamily', 'No family', 'c', 'Ana', 'PENDING', '2026-10-24 12:06:00'), "
					+ "('beta', 'beta', 'Beta One', 'c', 'Ana', 'ORDERED', '2026-10-24 12:05:00'), "
					+ "('ordinary', 'beta', 'Not a customer order', NULL, NULL, 'PENDING', '2026-10-24 12:11:00'), "
					+ "('received', 'beta', 'Received', 'c', 'Ana', 'RECEIVED', '2026-10-24 12:12:00')");
			DataLogicReplenishment data = new DataLogicReplenishment();
			data.init(session);
			assertEquals("received", data.list("", "ENCARGO", "OPEN").get(0).id);
			assertEquals(List.of("alpha1", "alpha1b", "alpha2", "noFamily", "received", "beta", "manual", "noBrand"),
					data.listForExport("", "ENCARGO", "OPEN").stream().map(e -> e.id).toList());
			assertEquals(List.of("alpha1", "alpha1b"),
					data.listForExport("Alpha One", "ENCARGO", "PENDING").stream().map(e -> e.id).toList());
			String text = ReplenishmentOrderText.format(data.listForExport("", "ENCARGO", "OPEN"));
			assertTrue(text.indexOf("Alpha · Alpha|One") < text.indexOf("Alpha · Alpha|Two"));
			assertTrue(text.indexOf("Alpha · Alpha|Two") < text.indexOf("Beta · Beta|One"));
			assertFalse(text.contains("Ana"));
			assertFalse(text.contains("Customer"));
			sql.executeUpdate("UPDATE REPLENISHMENT_ENTRIES SET SUPPLIER_ID='supplier' "
					+ "WHERE ID IN ('beta', 'alpha2', 'alpha1')");
			assertEquals(List.of("alpha1", "alpha2", "beta"),
					data.list("", "ALL", "ALL", "supplier").stream().map(e -> e.id).toList());
			assertEquals("received", data.list("", "ALL", "ALL", "NONE").get(0).id);
		} finally {
			session.close();
		}
	}

	@Test
	void outgoingTextContainsReferenceAndNameButNeverCustomerDetails() {
		ReplenishmentEntry entry = new ReplenishmentEntry();
		entry.brand = "Brand";
		entry.family = "Family";
		entry.productId = "product";
		entry.reference = "REF-1";
		entry.name = "Jumper";
		entry.customerName = "Private customer";
		entry.customerPhone = "Private phone";
		entry.note = "Private note";
		assertEquals("Brand · Family\n1 × REF-1 - Jumper\n", ReplenishmentOrderText.format(List.of(entry)));
		assertFalse(ReplenishmentOrderText.format(List.of(entry)).contains("Private phone"));
		entry.id = "one";
		ReplenishmentEntry other = new ReplenishmentEntry();
		other.id = "two";
		other.productId = "other";
		other.name = "Second";
		ReplenishmentEntry notDisplayed = new ReplenishmentEntry();
		notDisplayed.id = "three";
		assertEquals(List.of(entry, other), ReplenishmentOrderText.scope(List.of(entry, other, notDisplayed),
				List.of(entry, other), Set.of(entry.id), false));
		assertEquals(List.of(entry), ReplenishmentOrderText.scope(List.of(entry, other, notDisplayed),
				List.of(entry, other), Set.of(entry.id), true));
		entry.status = "PENDING";
		other.status = "ORDERED";
		assertEquals(List.of(entry.id), ReplenishmentOrderText.selectedPendingIds(List.of(entry, other)));
		ReplenishmentEntry manual = new ReplenishmentEntry();
		manual.manualDescription = "Item 2";
		assertEquals("1 × Manual - Item 2\n", ReplenishmentOrderText.format(List.of(manual)));
	}
	@Test
	void catalogueSnapshotsDoNotRepeatReferencesOrExposeFamilyCodes() {
		ReplenishmentEntry entry = new ReplenishmentEntry();
		entry.productId = "catalogue";
		entry.brand = "Cotó";
		entry.family = "A0256P1";
		entry.reference = "A0256P1-001 M/48";
		entry.name = "Samarreta — M/48 [A0256P1-001 M/48]";
		assertEquals("Cotó\n1 × A0256P1-001 - Samarreta — M/48\n", ReplenishmentOrderText.format(List.of(entry)));
	}

	@Test
	void totalsOnlyIdenticalCatalogueProductsWithinTheSelectedScope() {
		ReplenishmentEntry store = new ReplenishmentEntry();
		store.id = "store";
		store.productId = "product";
		store.name = "Jumper";
		store.quantity = 6;
		ReplenishmentEntry customer = new ReplenishmentEntry();
		customer.id = "customer";
		customer.productId = "product";
		customer.name = "Jumper";
		customer.quantity = 2;
		customer.customerName = "Maria";
		ReplenishmentEntry variant = new ReplenishmentEntry();
		variant.productId = "different-size";
		variant.name = "Jumper";
		variant.quantity = 3;
		ReplenishmentEntry manual = new ReplenishmentEntry();
		manual.manualDescription = "Jumper";
		manual.quantity = 4;
		var entries = List.of(store, customer, variant, manual, manual);
		assertEquals("8 × Jumper\n3 × Jumper\n4 × Manual - Jumper\n4 × Manual - Jumper\n",
				ReplenishmentOrderText.format(entries));
		assertEquals("2 × Jumper\n", ReplenishmentOrderText.format(ReplenishmentOrderText
				.scope(List.of(store, customer), List.of(store, customer), Set.of(customer.id), true)));
		assertEquals("6 × Jumper\n2 × Jumper\n  Customer: Maria\n",
				ReplenishmentOrderText.format(List.of(store, customer), false, true));
		assertEquals(6, store.quantity, "Formatting must not mutate internal requests");
		assertEquals(2, customer.quantity);
	}
}
