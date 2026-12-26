package db.migration;

import java.sql.Connection;
import java.sql.Statement;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

public class V66__exclude_product_statistics extends BaseJavaMigration {
	@Override
	public void migrate(Context context) throws Exception {
		Connection connection = context.getConnection();
		try (Statement statement = connection.createStatement()) {
			if (!SchemaObjects.columnExists(connection, "PRODUCTS", "EXCLUDE_STATS")) {
				statement.execute("ALTER TABLE PRODUCTS ADD COLUMN EXCLUDE_STATS BOOLEAN DEFAULT FALSE NOT NULL");
			}
		}
	}
}
