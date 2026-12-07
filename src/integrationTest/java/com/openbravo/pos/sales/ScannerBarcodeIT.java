package com.openbravo.pos.sales;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.data.loader.Session;
import com.openbravo.data.gui.ComboBoxValModel;
import com.openbravo.pos.forms.AppProperties;
import com.openbravo.pos.forms.AppLocal;
import com.openbravo.pos.forms.AppView;
import com.openbravo.pos.forms.DataLogicSales;
import com.openbravo.pos.forms.BrandServiceTest;
import com.openbravo.pos.inventory.TaxCategoryInfo;
import com.openbravo.pos.ticket.TaxInfo;
import com.openbravo.pos.ticket.TicketInfo;
import com.openbravo.pos.ticket.TicketLineInfo;
import java.awt.event.KeyEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class ScannerBarcodeIT {

	@Test
	void enterSellsRegisteredProductsAndAliasesAtStoredPricesInAllLanguages() throws Exception {
		String url = "jdbc:derby:memory:barcode" + UUID.randomUUID() + ";create=true";
		BrandServiceTest.migrate(url);
		Session session = new Session(url, null, null);
		Locale previous = Locale.getDefault();
		try {
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			for (String prefix : List.of("250", "210")) {
				String code = EmbeddedBarcodeTest.ean(prefix + "123401234");
				try (var statement = session.getConnection().prepareStatement(
						"INSERT INTO PRODUCTS (ID, REFERENCE, CODE, NAME, PRICEBUY, PRICESELL, CATEGORY, TAXCAT) VALUES (?, ?, ?, ?, 1, 17, 'gift-vouchers', '000')")) {
					for (int i = 1; i <= 4; i++)
						statement.setString(i, code);
					statement.executeUpdate();
				}
				String alias = EmbeddedBarcodeTest.ean(prefix + "432109876");
				try (var statement = session.getConnection()
						.prepareStatement("INSERT INTO BARCODE_TABLE (PID, CODE) VALUES (?, ?)")) {
					statement.setString(1, code);
					statement.setString(2, alias);
					statement.executeUpdate();
				}
				for (String language : List.of("en", "es", "ca")) {
					AppLocal.setLocale(Locale.forLanguageTag(language));
					for (AppProperties config : List.of(new EmbeddedBarcodeTest.Settings(),
							EmbeddedBarcodeTest.enabled())) {
						for (String scanned : List.of(code, alias)) {
							SwingUtilities.invokeAndWait(() -> {
								try {
									RecordingTill till = till(sales, config);
									enter(till, scanned);
									assertEquals(1, till.m_oTicket.getLinesCount());
									TicketLineInfo line = till.m_oTicket.getLine(0);
									assertEquals(code, line.getProductID());
									assertEquals(17.0, line.getPrice());
									assertEquals(1.0, line.getMultiply());
								} catch (Exception error) {
									throw new RuntimeException(error);
								}
							});
						}
					}
				}
			}
		} finally {
			AppLocal.setLocale(previous);
			session.close();
		}
	}

	@Test
	void explicitFormatsReachTheEnterHandlerOnlyWhenUnknown() throws Exception {
		String url = "jdbc:derby:memory:embedded" + UUID.randomUUID() + ";create=true";
		BrandServiceTest.migrate(url);
		Session session = new Session(url, null, null);
		try {
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			try (var statement = session.getConnection().createStatement()) {
				statement.executeUpdate(
						"INSERT INTO PRODUCTS (ID, REFERENCE, CODE, NAME, PRICEBUY, PRICESELL, CATEGORY, TAXCAT) VALUES ('embedded-base', 'embedded-base', '2101234', 'Variable price item', 1, 17, 'gift-vouchers', '000')");
				statement.executeUpdate(
						"INSERT INTO CATALOG_FALLBACK_PRODUCTS (ID, BARCODE, REFERENCE, NAME, CATEGORY_NAME, BRAND, FAMILY) VALUES ('fallback', '"
								+ EmbeddedBarcodeTest.ean("250432109876")
								+ "', 'fallback', 'Known fallback', 'Category', 'Brand', 'Brand|model')");
			}
			assertNull(EmbeddedBarcode
					.resolve(EmbeddedBarcodeTest.ean("250432109876"), EmbeddedBarcodeTest.enabled(),
							sales::getProductInfoByCode, code -> sales.getCatalogProductByCode(code, null, null))
					.amount());
			SwingUtilities.invokeAndWait(() -> {
				try {
					RecordingTill till = till(sales, EmbeddedBarcodeTest.enabled());
					enter(till, EmbeddedBarcodeTest.ean("250123401234"));
					assertEquals(1, till.m_oTicket.getLinesCount());
					assertNull(till.m_oTicket.getLine(0).getProductID());
					assertEquals("Ticket 1234", till.m_oTicket.getLine(0).getProductName());
					assertEquals(12.34, till.m_oTicket.getLine(0).getPrice());
					RecordingTill priced = till(sales, EmbeddedBarcodeTest.enabled());
					enter(priced, EmbeddedBarcodeTest.ean("210123401234"));
					assertEquals("embedded-base", priced.m_oTicket.getLine(0).getProductID());
					assertEquals(12.34, priced.m_oTicket.getLine(0).getPrice());
					for (String ordinary : List.of(EmbeddedBarcodeTest.ean("250123401234"), "2501234A12345")) {
						RecordingTill disabled = till(sales, new EmbeddedBarcodeTest.Settings());
						enter(disabled, ordinary);
						assertEquals(0, disabled.m_oTicket.getLinesCount());
					}
				} catch (Exception error) {
					throw new RuntimeException(error);
				}
			});
		} finally {
			session.close();
		}
	}

	private static RecordingTill till(DataLogicSales sales, AppProperties settings) throws Exception {
		RecordingTill till = new RecordingTill();
		till.dlSales = sales;
		till.m_oTicket = new TicketInfo();
		ComboBoxValModel categories = new ComboBoxValModel(List.of(new TaxCategoryInfo("000", "No tax")));
		categories.setSelectedKey("000");
		field("taxcategoriesmodel").set(till, categories);
		field("senttaxcategories").set(till, sales.getTaxCategoriesList());
		till.m_App = (AppView) Proxy.newProxyInstance(AppView.class.getClassLoader(), new Class[]{AppView.class},
				(proxy, method, args) -> method.getName().equals("getProperties") ? settings : null);
		field("taxeslogic").set(till, new TaxesLogic(
				List.of(new TaxInfo("000", "No tax", "000", new java.util.Date(0), null, null, 0.0, false, 0))));
		return till;
	}

	private static Field field(String name) throws Exception {
		Field field = JPanelTicket.class.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static void enter(RecordingTill till, String scanned) throws Exception {
		JTextField code = (JTextField) field("m_jKeyFactory").get(till);
		code.setText(scanned);
		KeyEvent event = new KeyEvent(code, KeyEvent.KEY_TYPED, System.currentTimeMillis(), 0, KeyEvent.VK_UNDEFINED,
				'\n');
		for (var listener : code.getKeyListeners())
			listener.keyTyped(event);
		assertTrue(event.isConsumed());
	}

	private static class RecordingTill extends JPanelTicketSales {
		@Override
		protected void addTicketLine(TicketLineInfo line) {
			m_oTicket.addLine(line);
		}
	}
}
