package com.openbravo.pos.inventory;

import com.openbravo.pos.forms.AppLocal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/** Shop-wide plain text, read without the legacy resource cache. */
public final class PickupMessageSettings {
	public static final String KEY = "customer.pickup.whatsapp.message";
	private static final String RESOURCE = "Customer.PickupWhatsApp";

	private PickupMessageSettings() {
	}

	public static String message(String configured) {
		return configured == null || configured.isBlank()
				? AppLocal.getIntString("pickup.message.default")
				: configured.strip();
	}

	public static String load(Connection connection) throws SQLException {
		try (PreparedStatement ps = connection.prepareStatement("SELECT CONTENT FROM RESOURCES WHERE NAME=?")) {
			ps.setString(1, RESOURCE);
			try (ResultSet rs = ps.executeQuery()) {
				byte[] content = rs.next() ? rs.getBytes(1) : null;
				return message(content == null ? null : new String(content, StandardCharsets.UTF_8));
			}
		}
	}

	/** Participate in the configuration transaction; never swallow write errors. */
	public static void save(Connection connection, String text) throws SQLException {
		byte[] content = message(text).getBytes(StandardCharsets.UTF_8);
		try (PreparedStatement ps = connection.prepareStatement("UPDATE RESOURCES SET CONTENT=? WHERE NAME=?")) {
			ps.setBytes(1, content);
			ps.setString(2, RESOURCE);
			if (ps.executeUpdate() != 0)
				return;
		}
		try (PreparedStatement ps = connection
				.prepareStatement("INSERT INTO RESOURCES (ID,NAME,RESTYPE,CONTENT) VALUES (?,?,0,?)")) {
			ps.setString(1, UUID.randomUUID().toString());
			ps.setString(2, RESOURCE);
			ps.setBytes(3, content);
			ps.executeUpdate();
		}
	}
}
