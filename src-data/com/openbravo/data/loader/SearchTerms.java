package com.openbravo.data.loader;

import java.util.Arrays;
import java.util.List;

/** Splits free-text searches into the terms that must all match. */
public final class SearchTerms {
	public static final String FIELD_SEPARATOR = "\u001f";

	private SearchTerms() {
	}

	public static String[] split(String value) {
		if (value == null || value.trim().isEmpty())
			return new String[0];
		return Arrays.stream(value.trim().split("\\s+")).filter(term -> !term.isEmpty()).toArray(String[]::new);
	}

	public static String fields(String... fields) {
		return String.join(FIELD_SEPARATOR, fields);
	}

	public static String[] fields(String encodedFields) {
		return encodedFields.split(FIELD_SEPARATOR, -1);
	}

	/**
	 * Builds a parameterized all-terms search across any of the supplied SQL
	 * fields.
	 */
	public static String containsAnyExpression(String[] fields, String text, List<Object> parameters) {
		String[] terms = split(text);
		if (terms.length == 0 || fields.length == 0)
			return null;
		StringBuilder expression = new StringBuilder();
		for (String term : terms) {
			if (expression.length() > 0)
				expression.append(" AND ");
			expression.append('(');
			for (String field : fields) {
				if (expression.charAt(expression.length() - 1) != '(')
					expression.append(" OR ");
				expression.append("UPPER(").append(field).append(") LIKE UPPER(?) ESCAPE '!'");
				parameters.add("%" + term.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
			}
			expression.append(')');
		}
		return expression.toString();
	}
}
