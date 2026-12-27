package com.openbravo.pos.forms;

import com.openbravo.data.loader.Session;
import com.openbravo.pos.inventory.ReplenishmentPanel;
import java.awt.Window;
import java.lang.reflect.Field;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Own only the disposable databases and Swing resources created by one test.
 */
final class ReplenishmentTestResources implements BeforeEachCallback, AfterEachCallback, AutoCloseable {
	private final Map<String, Session> databases = new LinkedHashMap<>();
	private final List<ReplenishmentPanel> panels = new ArrayList<>();
	private final Set<Window> existingWindows = new HashSet<>();

	@Override
	public void beforeEach(ExtensionContext context) throws Exception {
		SwingUtilities.invokeAndWait(() -> existingWindows.addAll(List.of(Window.getWindows())));
	}

	Session openDatabase(String url) throws Exception {
		if (!url.startsWith("jdbc:derby:memory:") || !url.endsWith(";create=true"))
			throw new IllegalArgumentException("Only disposable Derby memory databases are supported");
		databases.put(url, null);
		DatabaseMigrator.migrate(url, null, null);
		Session session = new Session(url, null, null);
		databases.put(url, session);
		return session;
	}

	ReplenishmentPanel newPanel() {
		ReplenishmentPanel panel = new ReplenishmentPanel();
		panels.add(panel);
		return panel;
	}

	@Override
	public void afterEach(ExtensionContext context) throws Exception {
		close();
	}

	@Override
	public void close() throws Exception {
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					Field timerField = ReplenishmentPanel.class.getDeclaredField("filterTimer");
					timerField.setAccessible(true);
					for (ReplenishmentPanel panel : panels) {
						Timer timer = (Timer) timerField.get(panel);
						if (timer != null)
							timer.stop();
					}
				} catch (ReflectiveOperationException exception) {
					throw new IllegalStateException(exception);
				} finally {
					panels.clear();
					for (Window window : Window.getWindows())
						if (!existingWindows.contains(window))
							window.dispose();
				}
			});
			// Drain the panel's nested invokeLater callbacks before closing its DB.
			SwingUtilities.invokeAndWait(() -> {
			});
			SwingUtilities.invokeAndWait(() -> {
			});
		} finally {
			try {
				for (Map.Entry<String, Session> database : databases.entrySet()) {
					try {
						if (database.getValue() != null)
							database.getValue().close();
					} finally {
						dropDatabase(database.getKey());
					}
				}
			} finally {
				databases.clear();
			}
		}
	}

	private static void dropDatabase(String url) throws SQLException {
		// Closing connections alone leaves an embedded memory database booted.
		try (var connection = DriverManager.getConnection(url.replace(";create=true", ";drop=true"))) {
			throw new AssertionError("Derby must signal a successful database drop with SQLState 08006");
		} catch (SQLException exception) {
			if (!"08006".equals(exception.getSQLState()))
				throw exception;
		}
	}
}
