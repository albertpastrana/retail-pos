package db.migration;

import java.sql.Statement;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/** Requested whole units, including a safe default for existing requests. */
public class V68__replenishment_quantities extends BaseJavaMigration {
	@Override
	public void migrate(Context context) throws Exception {
		if (!SchemaObjects.tableExists(context.getConnection(), "REPLENISHMENT_ENTRIES")
				|| SchemaObjects.columnExists(context.getConnection(), "REPLENISHMENT_ENTRIES", "QUANTITY"))
			return;
		try (Statement statement = context.getConnection().createStatement()) {
			statement.executeUpdate("ALTER TABLE REPLENISHMENT_ENTRIES ADD COLUMN QUANTITY INTEGER DEFAULT 1 NOT NULL");
			statement.executeUpdate(
					"ALTER TABLE REPLENISHMENT_ENTRIES ADD CONSTRAINT REPLENISHMENT_QUANTITY_POSITIVE CHECK (QUANTITY > 0)");
		}
	}
}
