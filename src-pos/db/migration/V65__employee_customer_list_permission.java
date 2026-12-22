package db.migration;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * Adds customer-list access to the default employee role without replacing
 * custom permissions.
 */
public class V65__employee_customer_list_permission extends BaseJavaMigration {

	private static final String ROLE_ID = "2";
	private static final String PERMISSION = "com.openbravo.pos.customers.CustomersPanel";

	@Override
	public void migrate(Context context) throws Exception {
		Connection connection = context.getConnection();
		byte[] rawPermissions;
		try (PreparedStatement select = connection.prepareStatement("SELECT PERMISSIONS FROM ROLES WHERE ID = ?")) {
			select.setString(1, ROLE_ID);
			try (ResultSet result = select.executeQuery()) {
				if (!result.next()) {
					return;
				}
				rawPermissions = result.getBytes(1);
			}
		}

		if (rawPermissions == null) {
			return;
		}
		String permissions = new String(rawPermissions, StandardCharsets.UTF_8);
		String marker = "<class name=\"" + PERMISSION + "\"/>";
		if (permissions.contains(marker)) {
			return;
		}
		int end = permissions.lastIndexOf("</permissions>");
		if (end < 0) {
			throw new IllegalStateException("Employee role permissions have no closing permissions element");
		}
		String updated = permissions.substring(0, end) + "    " + marker + "\n" + permissions.substring(end);
		try (PreparedStatement update = connection.prepareStatement("UPDATE ROLES SET PERMISSIONS = ? WHERE ID = ?")) {
			update.setBytes(1, updated.getBytes(StandardCharsets.UTF_8));
			update.setString(2, ROLE_ID);
			update.executeUpdate();
		}
	}
}
