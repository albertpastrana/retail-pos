package db.migration;

import java.sql.Statement;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * Notification is independent of receipt and delivery; existing rows remain
 * unnotified.
 */
public class V67__customer_order_notification extends BaseJavaMigration {
	@Override
	public void migrate(Context context) throws Exception {
		if (!SchemaObjects.tableExists(context.getConnection(), "REPLENISHMENT_ENTRIES"))
			return;
		try (Statement statement = context.getConnection().createStatement()) {
			statement.executeUpdate("ALTER TABLE REPLENISHMENT_ENTRIES ADD COLUMN NOTIFIED_AT TIMESTAMP");
			statement.executeUpdate("ALTER TABLE REPLENISHMENT_ENTRIES ADD COLUMN NOTIFIED_BY VARCHAR(255)");
		}
	}
}
