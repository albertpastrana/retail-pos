package com.openbravo.pos.sales;

import com.openbravo.basic.BasicException;
import com.openbravo.pos.forms.AppProperties;
import com.openbravo.pos.ticket.ProductInfoExt;
import java.util.logging.Logger;

/**
 * Optional device formats, evaluated only after complete product identities.
 */
final class EmbeddedBarcode {

	static final String TICKET_PREFIX = "scanner.embedded.ticketPrefix";
	static final String PRICE_PREFIX = "scanner.embedded.pricePrefix";
	private static final Logger LOGGER = Logger.getLogger(EmbeddedBarcode.class.getName());

	enum Kind {
		TICKET, PRICE
	}

	record Amount(Kind kind, String productCode, String ticketNumber, double value) {
	}

	record Resolution(ProductInfoExt product, Amount amount) {
	}

	@FunctionalInterface
	interface Lookup {
		ProductInfoExt find(String code) throws BasicException;
	}

	private EmbeddedBarcode() {
	}

	static Resolution resolve(String code, AppProperties settings, Lookup products, Lookup fallback)
			throws BasicException {
		ProductInfoExt registered = products.find(code);
		if (registered != null)
			return new Resolution(registered, null);
		Amount amount = decode(code, settings);
		// Returning an ordinary lookup keeps fallback import confirmation/cancellation.
		return new Resolution(null, amount == null || fallback.find(code) != null ? null : amount);
	}

	static Amount decode(String code, AppProperties settings) {
		String ticket = prefix(settings, TICKET_PREFIX);
		String price = prefix(settings, PRICE_PREFIX);
		if (!ticket.isEmpty() && ticket.equals(price)) {
			LOGGER.warning("event=embedded_barcode_config_invalid reason=conflicting_prefixes");
			return null;
		}
		if (code == null || !code.matches("[0-9]{13}") || !validChecksum(code))
			return null;
		Kind kind = !ticket.isEmpty() && code.startsWith(ticket)
				? Kind.TICKET
				: !price.isEmpty() && code.startsWith(price) ? Kind.PRICE : null;
		return kind == null
				? null
				: new Amount(kind, code.substring(0, 7), code.substring(3, 7),
						Integer.parseInt(code.substring(7, 12)) / 100.0);
	}

	private static String prefix(AppProperties settings, String key) {
		String value = settings.getProperty(key);
		if (value == null || value.isBlank())
			return "";
		value = value.strip();
		if (value.matches("[0-9]{3}"))
			return value;
		LOGGER.warning("event=embedded_barcode_config_invalid setting=" + key + " reason=invalid_prefix");
		return "";
	}

	private static boolean validChecksum(String code) {
		int sum = 0;
		for (int i = 0; i < 13; i++)
			sum += (code.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
		return sum % 10 == 0;
	}
}
