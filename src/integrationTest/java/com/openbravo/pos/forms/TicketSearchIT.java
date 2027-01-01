package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.assertThat;
import com.openbravo.data.loader.QBFCompareEnum;
import com.openbravo.data.loader.Session;
import com.openbravo.pos.ticket.FindTicketsInfo;
import com.openbravo.pos.ticket.TicketSearchFilter;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TicketSearchIT {
	@Test
	void derby() throws Exception {
		verify("jdbc:derby:memory:ticketSearch;create=true", null, null);
	}

	@Test
	void mysql() throws Exception {
		verify(System.getProperty("pos.mysql.url"), System.getProperty("pos.mysql.user"),
				System.getProperty("pos.mysql.password"));
	}

	@Test
	void postgres() throws Exception {
		verify(System.getProperty("pos.postgres.url"), System.getProperty("pos.postgres.user"),
				System.getProperty("pos.postgres.password"));
	}

	private void verify(String url, String user, String password) throws Exception {
		DatabaseMigrator.migrate(url, user, password);
		Session session = new Session(url, user, password);
		try {
			session.begin();
			String prefix = UUID.randomUUID().toString();
			sql(session, "INSERT INTO CLOSEDCASH (MONEY, HOST, HOSTSEQUENCE, DATESTART) VALUES (?, ?, 1, ?)", prefix,
					prefix, Timestamp.valueOf("2020-01-01 00:00:00"));
			sql(session, "INSERT INTO PEOPLE (ID, NAME, ROLE, VISIBLE) VALUES (?, ?, '0', " + session.DB.TRUE() + ")",
					prefix, prefix + " Seller");
			sql(session, "INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME) VALUES (?, ?, ?)", prefix, prefix,
					prefix + " Customer");
			product(session, prefix + "-blue", prefix + "-REF%_!\\", prefix + " Blue Shirt O'Brien", "0098765432101");
			product(session, prefix + "-plain", prefix + "-REFxx", prefix + " Plain Shirt", prefix + "-code");
			String brand = prefix + "-L'Atelier%_!\\";
			sql(session, "UPDATE PRODUCTS SET BRAND = ? WHERE ID = ?", brand, prefix + "-blue");
			sql(session, "INSERT INTO BARCODE_TABLE (PID, CODE) VALUES (?, ?)", prefix + "-blue", prefix + "-alias");
			sql(session, "INSERT INTO BARCODE_TABLE (PID, CODE) VALUES (?, ?)", prefix + "-blue", prefix + "-alias2");
			receipt(session, prefix, "old", 876543210, 0, "2020-01-01 00:00:00", prefix + "-blue", 30);
			// Repeated matching lines and two payment methods must still produce one
			// receipt, total 30 + 20 = 50, with both methods intact.
			sql(session,
					"INSERT INTO TICKETLINES (TICKET, LINE, PRODUCT, UNITS, PRICE, TAXID) VALUES (?, 1, ?, 1, 20, '000')",
					prefix + "-old", prefix + "-blue");
			sql(session, "INSERT INTO PAYMENTS (ID, RECEIPT, PAYMENT, TOTAL) VALUES (?, ?, 'magcard', 20)",
					prefix + "-card", prefix + "-old");
			receipt(session, prefix, "plain", 876543211, 0, "2020-01-02 23:59:59", prefix + "-plain", 20);
			receipt(session, prefix, "refund", 876543210, 1, "2020-01-03 00:00:00", prefix + "-blue", -10);
			receipt(session, prefix, "payment", 876543212, 2, "2020-01-04 12:00:00", null, 10);
			for (int i = 0; i < 35; i++)
				receipt(session, prefix, "new" + i, 876540000 + i, 0, "2026-01-01 12:00:00", null, 1);
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			assertThat(sales.getRecentTickets(0, 30)).extracting(t -> ((FindTicketsInfo) t).getTicketId())
					.doesNotContain(876543210);
			assertThat(find(sales, prefix + " bLuE", 0)).singleElement().satisfies(t -> {
				assertThat(t.getTicketId()).isEqualTo(876543210);
				assertThat(t.getTotal()).isEqualTo(50);
				assertThat(t.hasMultiplePayments()).isTrue();
			});
			assertThat(find(sales, brand, 0)).singleElement().satisfies(t -> {
				assertThat(t.getTicketId()).isEqualTo(876543210);
				assertThat(t.getTotal()).isEqualTo(50);
				assertThat(t.hasMultiplePayments()).isTrue();
			});
			for (String query : List.of("l'aTeLiEr", brand, prefix + " Customer l'atelier", "l'atelier blue"))
				assertThat(find(sales, query, 0)).as(query).extracting(FindTicketsInfo::getTicketId)
						.containsExactly(876543210);
			assertThat(find(sales, brand, 1)).extracting(FindTicketsInfo::getTotal).containsExactly(-10.0);
			assertThat(find(sales, brand, null)).extracting(FindTicketsInfo::getTicketType).containsExactly(1, 0);
			for (String query : List.of(prefix + "-L'Atelier_!%", "l'atelier plain", "missing-brand"))
				assertThat(find(sales, query, null)).as(query).isEmpty();
			for (String query : List.of("0098765432101", prefix + "-alias", prefix + "-alias2", "O'Brien",
					prefix + "-REF%_!\\", prefix + " Customer BLUE", prefix + " Seller SHIRT Blue",
					"876543210 " + prefix))
				assertThat(find(sales, query, 0)).as(query).extracting(FindTicketsInfo::getTicketId)
						.containsExactly(876543210);
			assertThat(find(sales, prefix + " shirt", 0)).extracting(FindTicketsInfo::getTicketId)
					.containsExactly(876543211, 876543210);
			assertThat(find(sales, prefix + " shirt", 1)).extracting(FindTicketsInfo::getTotal).containsExactly(-10.0);
			assertThat(find(sales, prefix + " blue", null)).extracting(FindTicketsInfo::getTicketType)
					.containsExactly(1, 0);
			assertThat(find(sales, "R876543210 " + prefix, null)).extracting(FindTicketsInfo::getTicketType)
					.containsExactly(1);
			assertThat(find(sales, "T876543210 " + prefix, null)).extracting(FindTicketsInfo::getTicketType)
					.containsExactly(0);
			assertThat(find(sales, prefix, null)).extracting(FindTicketsInfo::getTicketType).doesNotContain(2);
			for (String query : List.of(prefix + " missing", "' OR 1=1 --", "99999999999999999999", prefix + "-REF_!%"))
				assertThat(find(sales, query, null)).as(query).isEmpty();
			LocalDate first = LocalDate.of(2020, 1, 1);
			assertThat(sales
					.searchTickets(new TicketSearchFilter(brand, 0, first, first, QBFCompareEnum.COMP_EQUALS, 50.0)))
					.extracting(FindTicketsInfo::getTicketId).containsExactly(876543210);
			assertThat(sales.searchTickets(new TicketSearchFilter(brand, 0, first.plusDays(1), first.plusDays(1),
					QBFCompareEnum.COMP_EQUALS, 50.0))).isEmpty();
			assertThat(sales.searchTickets(
					new TicketSearchFilter(prefix, 0, first, first.plusDays(1), QBFCompareEnum.COMP_EQUALS, null)))
					.extracting(FindTicketsInfo::getTicketId).containsExactly(876543211, 876543210);
			assertThat(sales
					.searchTickets(new TicketSearchFilter(prefix, 0, first, first, QBFCompareEnum.COMP_EQUALS, 50.0)))
					.extracting(FindTicketsInfo::getTicketId).containsExactly(876543210);
			assertThat(sales.searchTickets(
					new TicketSearchFilter(prefix, 0, first, first.plusDays(1), QBFCompareEnum.COMP_LESS, 30.0)))
					.extracting(FindTicketsInfo::getTicketId).containsExactly(876543211);
			assertThat(sales.searchTickets(new TicketSearchFilter(prefix, 0, first.plusDays(1), first.plusDays(1),
					QBFCompareEnum.COMP_EQUALS, 50.0))).isEmpty();
			// The existing API and its fixed-size filter remain compatible.
			assertThat(sales.getRecentTickets(0,
					java.util.Date.from(first.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()),
					java.util.Date.from(first.plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant())))
					.extracting(t -> ((FindTicketsInfo) t).getTicketId()).contains(876543210);
		} finally {
			if (session.isTransaction())
				session.rollback();
			session.close();
		}
	}

	private List<FindTicketsInfo> find(DataLogicSales sales, String text, Integer type) throws Exception {
		return sales.searchTickets(new TicketSearchFilter(text, type, null, null, QBFCompareEnum.COMP_EQUALS, null));
	}

	private void product(Session session, String id, String reference, String name, String code) throws Exception {
		sql(session, "INSERT INTO PRODUCTS (ID, REFERENCE, NAME, CODE, PRICEBUY, PRICESELL, CATEGORY, TAXCAT) "
				+ "VALUES (?, ?, ?, ?, 1, 10, '000', '000')", id, reference, name, code);
	}

	private void receipt(Session session, String prefix, String suffix, int number, int type, String timestamp,
			String product, double total) throws Exception {
		String id = prefix + "-" + suffix;
		sql(session, "INSERT INTO RECEIPTS (ID, MONEY, DATENEW) VALUES (?, ?, ?)", id, prefix,
				Timestamp.valueOf(timestamp));
		sql(session, "INSERT INTO TICKETS (ID, TICKETID, TICKETTYPE, PERSON, CUSTOMER) VALUES (?, ?, ?, ?, ?)", id,
				number, type, prefix, prefix);
		sql(session,
				"INSERT INTO TICKETLINES (TICKET, LINE, PRODUCT, UNITS, PRICE, TAXID) VALUES (?, 0, ?, 1, ?, '000')",
				id, product, total);
		sql(session, "INSERT INTO PAYMENTS (ID, RECEIPT, PAYMENT, TOTAL) VALUES (?, ?, 'cash', ?)", id, id, total);
	}

	private void sql(Session session, String sql, Object... parameters) throws Exception {
		try (var statement = session.getConnection().prepareStatement(sql)) {
			for (int i = 0; i < parameters.length; i++)
				statement.setObject(i + 1, parameters[i]);
			statement.executeUpdate();
		}
	}
}
