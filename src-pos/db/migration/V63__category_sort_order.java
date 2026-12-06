package db.migration;

import java.sql.Connection;
import java.sql.Statement;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

public class V63__category_sort_order extends BaseJavaMigration {

	@Override
	public void migrate(Context context) throws Exception {
		Connection connection = context.getConnection();
		if (SchemaObjects.tableExists(connection, "CATEGORIES")
				&& !SchemaObjects.columnExists(connection, "CATEGORIES", "SORT_ORDER")) {
			try (Statement statement = connection.createStatement()) {
				statement.execute("ALTER TABLE CATEGORIES ADD COLUMN SORT_ORDER INTEGER");
			}
		}
	}
}
