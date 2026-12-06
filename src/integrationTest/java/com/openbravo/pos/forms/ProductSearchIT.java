package com.openbravo.pos.forms;

import com.openbravo.data.loader.*;
import com.openbravo.pos.ticket.ProductInfoExt;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ProductSearchIT {
	@Test
	void derby() throws Exception {
		verify("jdbc:derby:memory:productSearchIT;create=true", null, null);
	}

	@Test
	void mysql() throws Exception {
		verify(System.getProperty("pos.mysql.url", "jdbc:mysql://127.0.0.1:13306/pos"),
				System.getProperty("pos.mysql.user", "root"), System.getProperty("pos.mysql.password", "pos"));
	}

	@Test
	void postgres() throws Exception {
		verify(System.getProperty("pos.postgres.url", "jdbc:postgresql://127.0.0.1:15432/pos"),
				System.getProperty("pos.postgres.user", "pos"), System.getProperty("pos.postgres.password", "pos"));
	}

	private void verify(String url, String user, String password) throws Exception {
		DatabaseMigrator.migrate(url, user, password);
		Session session = new Session(url, user, password);
		try {
			session.begin();
			String prefix = UUID.randomUUID().toString();
			String quoted = prefix + "-O'Brien";
			String payload = prefix + "'OR'1'='1";
			String backslash = prefix + "-A\\B!";
			insertProduct(session, prefix + "-a", quoted, prefix + "'Blue shirt", "00" + prefix, 12.5);
			insertProduct(session, prefix + "-b", payload, prefix + " Green shirt", prefix + "-code", 20.0);
			insertProduct(session, prefix + "-c", backslash, prefix + " Backslash shirt", prefix + "-slash", 20.0);
			insertProduct(session, prefix + "-d", prefix + "-AB!", prefix + " Plain shirt", prefix + "-plain", 20.0);
			try (PreparedStatement insert = session.getConnection()
					.prepareStatement("INSERT INTO BARCODE_TABLE(PID, CODE) VALUES (?, ?)")) {
				insert.setString(1, prefix + "-a");
				insert.setString(2, "0" + quoted);
				insert.executeUpdate();
			}
			DataLogicSales sales = new DataLogicSales();
			sales.init(session);
			SentenceList catalogue = sales.getProductCatQBF();
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_CONTAINS, quoted)).containsExactly(quoted);
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_CONTAINS, payload)).containsExactly(payload);
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_CONTAINS, backslash)).containsExactly(backslash);
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_STARTSWITH, backslash)).containsExactly(backslash);
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_CONTAINS, prefix + "-A\\"))
					.containsExactly(backslash);
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_STARTSWITH, prefix + "-A\\"))
					.containsExactly(backslash);
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_CONTAINS, prefix + "-A_B!"))
					.containsExactly(backslash);
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_CONTAINS, prefix + "-A%B!"))
					.containsExactlyInAnyOrder(backslash, prefix + "-AB!");
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_CONTAINS, "' OR 1=1 --")).isEmpty();
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_CONTAINS, "'")).contains(quoted, payload);
			assertThat(references(catalogue, 0, QBFCompareEnum.COMP_CONTAINS, "SHIRT " + prefix + "'blue"))
					.containsExactly(quoted);
			assertThat(references(catalogue, 0, QBFCompareEnum.COMP_CONTAINS, prefix + " missing")).isEmpty();
			assertThat(references(catalogue, 4, QBFCompareEnum.COMP_BLOOKUP, prefix)).containsExactly(quoted);
			assertThat(references(catalogue, 4, QBFCompareEnum.COMP_BLOOKUP, quoted)).containsExactly(quoted);
			assertThat(references(catalogue, 4, QBFCompareEnum.COMP_BLOOKUP, "' OR 1=1 --")).isEmpty();
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_EQUALS, null)).isEmpty();
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_STARTSWITH, quoted)).containsExactly(quoted);
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_RE, quoted)).containsExactly(quoted);
			assertThat(references(catalogue, 6, QBFCompareEnum.COMP_IN, quoted + "," + payload))
					.containsExactlyInAnyOrder(quoted, payload);
			Object[] combined = filter(6, QBFCompareEnum.COMP_EQUALS, quoted);
			combined[2] = QBFCompareEnum.COMP_GREATEROREQUALS;
			combined[3] = 12.0;
			assertThat(catalogue.list(combined)).hasSize(1);
			combined[3] = 13.0;
			assertThat(catalogue.list(combined)).isEmpty();
			assertThat(catalogue.list()).hasSizeGreaterThanOrEqualTo(2);
			assertThat(catalogue.list(filter(6, QBFCompareEnum.COMP_CONTAINS, "   "))).hasSameSizeAs(catalogue.list());
			assertThat(catalogue.listPage(filter(6, QBFCompareEnum.COMP_STARTSWITH, prefix), 0, 1)).hasSize(1);
			Object[] salesFilter = {QBFCompareEnum.COMP_CONTAINS, prefix + "'blue", QBFCompareEnum.COMP_IN,
					"gift-vouchers,missing", QBFCompareEnum.COMP_NONE, null, QBFCompareEnum.COMP_NONE, null};
			for (SentenceList list : new SentenceList[]{sales.getProductList(), sales.getProductListNormal()}) {
				List<ProductInfoExt> products = list.list(salesFilter);
				assertThat(products).extracting(ProductInfoExt::getReference).containsExactly(quoted);
			}
			assertThat(sales.getProductListAuxiliar().list(salesFilter)).isEmpty();
			assertThat(sales.getRecentTickets(0, 10)).isNotNull();
			assertThat(sales.getRecentTickets(0, new java.util.Date(0), new java.util.Date())).isNotNull();
			StaticSentence typedFilter = new StaticSentence(session,
					new QBFBuilder("SELECT REFERENCE FROM PRODUCTS WHERE ?(QBF_FILTER)",
							new String[]{"REFERENCE", "ISCOM", "PRICEBUY", "BRAND"}),
					new SerializerWriteBasic(Datas.OBJECT, Datas.STRING, Datas.OBJECT, Datas.BOOLEAN, Datas.OBJECT,
							Datas.DOUBLE, Datas.OBJECT, Datas.STRING),
					SerializerReadString.INSTANCE);
			assertThat(typedFilter.list(new Object[]{QBFCompareEnum.COMP_EQUALS, quoted, QBFCompareEnum.COMP_EQUALS,
					false, QBFCompareEnum.COMP_LESS, 13.0, QBFCompareEnum.COMP_ISNULL, null})).containsExactly(quoted);
			assertThat(typedFilter.list(new Object[]{QBFCompareEnum.COMP_EQUALS, quoted, QBFCompareEnum.COMP_EQUALS,
					false, QBFCompareEnum.COMP_LESS, 13.0, QBFCompareEnum.COMP_ISNOTNULL, null})).isEmpty();
		} finally {
			if (session.isTransaction())
				session.rollback();
			session.close();
		}
	}

	private List<String> references(SentenceList sentence, int field, QBFCompareEnum compare, String value)
			throws Exception {
		List<Object[]> rows = sentence.list(filter(field, compare, value));
		return rows.stream().map(row -> (String) row[1]).toList();
	}

	private Object[] filter(int field, QBFCompareEnum compare, String value) {
		Object[] filter = new Object[16];
		for (int i = 0; i < filter.length; i += 2)
			filter[i] = QBFCompareEnum.COMP_NONE;
		filter[field * 2] = compare;
		filter[field * 2 + 1] = value;
		return filter;
	}

	private void insertProduct(Session session, String id, String reference, String name, String code, double price)
			throws Exception {
		try (PreparedStatement insert = session.getConnection().prepareStatement(
				"INSERT INTO PRODUCTS(ID, REFERENCE, CODE, NAME, PRICEBUY, PRICESELL, CATEGORY, TAXCAT) "
						+ "VALUES (?, ?, ?, ?, ?, ?, 'gift-vouchers', '000')")) {
			insert.setString(1, id);
			insert.setString(2, reference);
			insert.setString(3, code);
			insert.setString(4, name);
			insert.setDouble(5, price);
			insert.setDouble(6, price);
			insert.executeUpdate();
		}
		try (PreparedStatement insert = session.getConnection()
				.prepareStatement("INSERT INTO PRODUCTS_CAT(PRODUCT, CATORDER) VALUES (?, 1)")) {
			insert.setString(1, id);
			insert.executeUpdate();
		}
	}
}
