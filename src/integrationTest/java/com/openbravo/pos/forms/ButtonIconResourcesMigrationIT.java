package com.openbravo.pos.forms;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class ButtonIconResourcesMigrationIT {
	@Test
	void derby() throws Exception {
		verifyUpgrade("jdbc:derby:memory:buttonIcons_" + UUID.randomUUID() + ";create=true", null, null);
	}

	@Test
	void mysql() throws Exception {
		verifyUpgrade(System.getProperty("pos.mysql.url", "jdbc:mysql://127.0.0.1:13306/pos"),
				System.getProperty("pos.mysql.user", "root"), System.getProperty("pos.mysql.password", "pos"));
	}

	@Test
	void postgres() throws Exception {
		verifyUpgrade(System.getProperty("pos.postgres.url", "jdbc:postgresql://127.0.0.1:15432/pos"),
				System.getProperty("pos.postgres.user", "pos"), System.getProperty("pos.postgres.password", "pos"));
	}

	private void verifyUpgrade(String url, String user, String password) throws Exception {
		// Isolate all test writes/cleanup in a new schema, never an application's
		// default schema.
		String schema = "ICON_RESOURCES_"
				+ UUID.randomUUID().toString().replace("-", "").toUpperCase(java.util.Locale.ROOT);
		var configuration = Flyway.configure();
		if (url.startsWith("jdbc:derby:"))
			configuration.dataSource(new org.flywaydb.core.internal.jdbc.DriverDataSource(getClass().getClassLoader(),
					"org.apache.derby.iapi.jdbc.AutoloadedDriver", url, user, password));
		else
			configuration.dataSource(url, user, password);
		Flyway flyway = configuration.locations("classpath:db/migration").schemas(schema).defaultSchema(schema)
				.baselineVersion("69").cleanDisabled(false).load();
		byte[] marker = new byte[]{1, 3, 5, 7};
		try {
			flyway.baseline();
			try (Connection connection = flyway.getConfiguration().getDataSource().getConnection()) {
				selectSchema(connection, url, schema);
				String binary = url.startsWith("jdbc:postgresql:") ? "BYTEA" : "BLOB";
				try (var statement = connection.createStatement()) {
					statement.execute("CREATE TABLE RESOURCES (NAME VARCHAR(255) PRIMARY KEY, CONTENT " + binary + ")");
				}
				try (var insert = connection.prepareStatement("INSERT INTO RESOURCES (NAME, CONTENT) VALUES (?, ?)")) {
					for (String name : new String[]{"Button.Print", "Button.OpenDrawer", "Window.Logo",
							"Printer.Ticket.Logo", "Button.Print.Custom", "Custom.Image"}) {
						insert.setString(1, name);
						insert.setBytes(2, marker); // Customized button art is deliberately removed too.
						insert.executeUpdate();
					}
				}
			}
			flyway.migrate();
			verifyResources(flyway, url, schema, marker);
			flyway.migrate();
			verifyResources(flyway, url, schema, marker);
			try (Connection connection = flyway.getConfiguration().getDataSource().getConnection();
					var input = getClass().getResourceAsStream("/db/migration/V70__remove_button_icon_resources.sql")) {
				selectSchema(connection, url, schema);
				assertNotNull(input);
				String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8).replaceFirst(";\\s*$", "");
				try (var statement = connection.createStatement()) {
					assertEquals(0, statement.executeUpdate(sql), "The deletion itself must also be safe to repeat");
				}
			}
		} finally {
			flyway.clean(); // Only this test's unique, explicitly configured schema.
		}
	}

	private static void verifyResources(Flyway flyway, String url, String schema, byte[] marker) throws Exception {
		try (Connection connection = flyway.getConfiguration().getDataSource().getConnection()) {
			selectSchema(connection, url, schema);
			try (var query = connection.createStatement();
					var result = query.executeQuery(
							"SELECT NAME FROM RESOURCES WHERE NAME IN ('Button.Print', 'Button.OpenDrawer')")) {
				assertFalse(result.next());
			}
			try (var query = connection.prepareStatement("SELECT CONTENT FROM RESOURCES WHERE NAME = ?")) {
				for (String name : new String[]{"Window.Logo", "Printer.Ticket.Logo", "Button.Print.Custom",
						"Custom.Image"}) {
					query.setString(1, name);
					try (var result = query.executeQuery()) {
						assertTrue(result.next(), name);
						assertArrayEquals(marker, result.getBytes(1), name);
					}
				}
			}
		}
	}

	private static void selectSchema(Connection connection, String url, String schema) throws Exception {
		if (url.startsWith("jdbc:mysql:"))
			connection.setCatalog(schema);
		else
			connection.setSchema(schema);
	}
}
