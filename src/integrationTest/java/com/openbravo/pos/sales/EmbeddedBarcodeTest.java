package com.openbravo.pos.sales;

import static org.junit.jupiter.api.Assertions.*;

import com.openbravo.basic.BasicException;
import com.openbravo.pos.forms.AppProperties;
import com.openbravo.pos.ticket.ProductInfoExt;
import org.junit.jupiter.api.Test;

class EmbeddedBarcodeTest {

	@Test
	void formatsAreOptInAndUseConfiguredPrefixes() {
		Settings settings = new Settings();
		assertNull(EmbeddedBarcode.decode(ean("250123401234"), settings));
		assertNull(EmbeddedBarcode.decode(ean("210123401234"), settings));
		settings.setProperty(EmbeddedBarcode.TICKET_PREFIX, " 260 ");
		settings.setProperty(EmbeddedBarcode.PRICE_PREFIX, "220");
		assertNull(EmbeddedBarcode.decode(ean("250123401234"), settings));
		assertEquals(EmbeddedBarcode.Kind.TICKET, EmbeddedBarcode.decode(ean("260123401234"), settings).kind());
		assertEquals("1234", EmbeddedBarcode.decode(ean("260123401234"), settings).ticketNumber());
		assertEquals("2201234", EmbeddedBarcode.decode(ean("220123401234"), settings).productCode());
		assertEquals(12.34, EmbeddedBarcode.decode(ean("220123401234"), settings).value());
		assertEquals(0.0, EmbeddedBarcode.decode(ean("220123400000"), settings).value());
		assertEquals(999.99, EmbeddedBarcode.decode(ean("220123499999"), settings).value());
	}

	@Test
	void rejectsMalformedCodesAndInvalidOrConflictingConfiguration() {
		Settings settings = enabled();
		String valid = ean("250123401234");
		for (String code : new String[]{null, "", "250123401234", valid + "0", "2501234A12345",
				valid.substring(0, 12) + ((valid.charAt(12) - '0' + 1) % 10), "２５０１２３４０１２３４５"})
			assertNull(EmbeddedBarcode.decode(code, settings), code);
		for (String prefix : new String[]{"25", "2500", "abc", "2.5", "٢٥٠"}) {
			settings.setProperty(EmbeddedBarcode.TICKET_PREFIX, prefix);
			assertNull(EmbeddedBarcode.decode(valid, settings));
		}
		settings.setProperty(EmbeddedBarcode.TICKET_PREFIX, "210");
		assertNull(EmbeddedBarcode.decode(ean("210123401234"), settings));
	}

	@Test
	void registeredCodesAndFallbackAlwaysWinOverEmbeddedAmounts() throws Exception {
		for (String prefix : new String[]{"250", "210"}) {
			String code = ean(prefix + "123401234");
			ProductInfoExt registered = new ProductInfoExt();
			registered.setCode(code);
			registered.setPriceSell(17.0);
			EmbeddedBarcode.Resolution sale = EmbeddedBarcode.resolve(code, enabled(), full -> registered, full -> {
				throw new AssertionError("A registered product must not enter fallback");
			});
			assertSame(registered, sale.product());
			assertNull(sale.amount());
			assertEquals(17.0, sale.product().getPriceSell());
			EmbeddedBarcode.Resolution fallback = EmbeddedBarcode.resolve(code, enabled(), full -> null,
					full -> registered);
			assertNull(fallback.product(), "Fallback still needs normal import confirmation");
			assertNull(fallback.amount(), "A complete known fallback code is not an embedded amount");
		}
		assertThrows(BasicException.class, () -> EmbeddedBarcode.resolve(ean("250123401234"), enabled(), code -> {
			throw new BasicException("lookup failed");
		}, code -> null));
	}

	@Test
	void onlyUnknownCompleteCodesUseEnabledEmbeddedAmounts() throws Exception {
		for (String prefix : new String[]{"250", "210"}) {
			String code = ean(prefix + "123401234");
			assertNotNull(EmbeddedBarcode.resolve(code, enabled(), full -> null, full -> null).amount());
			EmbeddedBarcode.Resolution ordinary = EmbeddedBarcode.resolve(code, new Settings(), full -> null, full -> {
				throw new AssertionError("Disabled formats leave fallback to normal import");
			});
			assertNull(ordinary.product());
			assertNull(ordinary.amount());
		}
	}

	static Settings enabled() {
		Settings settings = new Settings();
		settings.setProperty(EmbeddedBarcode.TICKET_PREFIX, "250");
		settings.setProperty(EmbeddedBarcode.PRICE_PREFIX, "210");
		return settings;
	}

	static class Settings extends java.util.Properties implements AppProperties {
		@Override
		public String getHost() {
			return "scanner-test";
		}
	}

	static String ean(String data) {
		int sum = 0;
		for (int i = 0; i < 12; i++)
			sum += (data.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
		return data + (10 - sum % 10) % 10;
	}
}
