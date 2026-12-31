package com.openbravo.pos.forms;

import static org.assertj.core.api.Assertions.assertThat;

import com.openbravo.data.loader.Session;
import com.openbravo.pos.customers.CustomerInfo;
import com.openbravo.pos.customers.CustomerInfoExt;
import com.openbravo.pos.customers.DataLogicCustomers;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CustomerSearchIT {
	@Test
	void derby() throws Exception {
		verify("jdbc:derby:memory:customerSearchIT;create=true", null, null);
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
		Locale original = Locale.getDefault();
		try {
			session.begin();
			String prefix = UUID.randomUUID().toString();
			DataLogicCustomers customers = new DataLogicCustomers();
			customers.init(session);
			CustomerInfoExt jose = insert(session, customers, prefix, "José", "34655123456", true, 10.0);
			insert(session, customers, prefix, "Jose", "34655123457", true, null);
			insert(session, customers, prefix, "Núria", "", true, 0.0);
			insert(session, customers, prefix, "Nu\u0301ria", "", true, 0.0);
			insert(session, customers, prefix, "MÜLLER", "", true, 0.0);
			insert(session, customers, prefix, "Mercè Muñoz", "", true, 0.0);
			insert(session, customers, prefix, "François", "", true, 0.0);
			insert(session, customers, prefix, "Irene", "", true, 0.0);
			insert(session, customers, prefix, "O'Brien [A].*\\E", "", true, 0.0);
			insert(session, customers, prefix, "José inactive", "", false, 20.0);

			// Search comparisons must not depend on the till's language or default locale.
			for (String language : new String[]{"en", "es", "ca", "tr"}) {
				Locale.setDefault(Locale.forLanguageTag(language));
				assertSearch(customers, "jose", "José", "Jose");
				assertSearch(customers, " JOSÉ ", "José", "Jose");
				assertSearch(customers, "ose", "José", "Jose");
				assertSearch(customers, "nuria", "Núria", "Nu\u0301ria");
				assertSearch(customers, "NU\u0301RIA", "Núria", "Nu\u0301ria");
				assertSearch(customers, "müller", "MÜLLER");
				assertSearch(customers, "muller", "MÜLLER");
				assertSearch(customers, "merce munoz", "Mercè Muñoz");
				assertSearch(customers, "francois", "François");
				assertSearch(customers, "IRENE", "Irene");
			}
			assertSearch(customers, "+34 (655) 123-456", "José");
			assertSearch(customers, "12345", "José", "Jose");
			assertSearch(customers, "j_s%", "José", "Jose");
			assertSearch(customers, "O'Brien [A].*\\E", "O'Brien [A].*\\E");
			assertSearch(customers, "' OR 1=1 --");
			assertSearch(customers, "does not exist");

			List<String> ordered = names(customers.searchCustomers(""));
			assertThat(ordered).hasSize(9).doesNotContain("José inactive");
			assertThat(names(customers.searchCustomers(null))).containsExactlyElementsOf(ordered);
			assertThat(names(customers.searchCustomers("  "))).containsExactlyElementsOf(ordered);
			assertThat(names(customers.searchCustomerSummaries(null))).containsExactlyElementsOf(ordered);
			assertThat(names(customers.searchCustomerSummaries("  "))).containsExactlyElementsOf(ordered);
			assertThat(names(customers.searchCustomerSummaries("jose", true, false))).containsExactly("José");
			assertThat(names(customers.searchCustomerSummaries("jose", false, true))).containsExactlyInAnyOrder("José",
					"Jose", "José inactive");
			assertThat(names(customers.searchCustomerSummaries("jose", true, true))).containsExactlyInAnyOrder("José",
					"José inactive");
			assertThat(customers.searchCustomerSummaries("jose", true, false))
					.filteredOn(c -> c.getId().equals(jose.getId())).singleElement().satisfies(c -> {
						assertThat(c.getCurdebt()).isEqualTo(10.0);
						assertThat(c.getPhone()).isEqualTo("34655123456");
						assertThat(c.getNotes()).isEqualTo(prefix);
					});
			assertThat(customers.getCustomer(jose.getId()).getName()).isEqualTo("José");

			// No stale normalized-name cache after editing an existing customer.
			jose.setName("Àngela");
			customers.updateCustomer(jose);
			assertSearch(customers, "angela", "Àngela");
			assertSearch(customers, "jose", "Jose");

			if (url.startsWith("jdbc:derby:"))
				measureCustomerList(session, customers, prefix);
		} finally {
			Locale.setDefault(original);
			if (session.isTransaction())
				session.rollback();
			session.close();
		}
	}

	private CustomerInfoExt insert(Session session, DataLogicCustomers customers, String prefix, String name,
			String phone, boolean visible, Double debt) throws Exception {
		CustomerInfoExt customer = customers.createCustomer(name, phone, prefix);
		customer.setVisible(visible);
		customer.setCurdebt(debt);
		customers.updateCustomer(customer);
		try (PreparedStatement update = session.getConnection()
				.prepareStatement("UPDATE CUSTOMERS SET CURDEBT = ? WHERE ID = ?")) {
			update.setObject(1, debt, java.sql.Types.DOUBLE);
			update.setString(2, customer.getId());
			update.executeUpdate();
		}
		fixtureIds.add(customer.getId());
		return customer;
	}

	private void assertSearch(DataLogicCustomers customers, String query, String... expected) throws Exception {
		List<String> finder = names(customers.searchCustomers(query));
		assertThat(finder).as("finder query %s", query).containsExactlyInAnyOrder(expected);
		assertThat(names(customers.searchCustomerSummaries(query))).as("customer screen query %s", query)
				.containsExactlyElementsOf(finder);
	}

	private List<String> names(List<? extends CustomerInfo> customers) {
		// Keep assertions isolated from existing database rows.
		List<String> result = new ArrayList<>();
		for (CustomerInfo customer : customers) {
			if (fixtureIds.contains(customer.getId()))
				result.add(customer.getName());
		}
		return result;
	}

	private final List<String> fixtureIds = new ArrayList<>();

	private void measureCustomerList(Session session, DataLogicCustomers customers, String prefix) throws Exception {
		try (PreparedStatement insert = session.getConnection().prepareStatement(
				"INSERT INTO CUSTOMERS (ID, SEARCHKEY, NAME, VISIBLE) VALUES (?, ?, ?, " + session.DB.TRUE() + ")")) {
			for (int i = 0; i < 5000; i++) {
				String id = prefix + "-" + i;
				insert.setString(1, id);
				insert.setString(2, id);
				insert.setString(3, "Clienta Núria " + i);
				insert.addBatch();
			}
			insert.executeBatch();
		}
		long start = System.nanoTime();
		for (int i = 0; i < 5; i++) {
			assertThat(customers.searchCustomers("nuria")).hasSize(5002);
			assertThat(customers.searchCustomerSummaries("nuria")).hasSize(5002);
		}
		System.out.printf("Customer search: 5,010 rows, 10 searches in %.0f ms%n",
				(System.nanoTime() - start) / 1_000_000.0);
	}
}
