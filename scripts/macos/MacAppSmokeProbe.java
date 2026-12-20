import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.logging.Handler;
import java.util.logging.Logger;

/** Runs through the packaged native launcher without starting the POS or a database. */
public final class MacAppSmokeProbe {
    public static void main(String[] args) throws Exception {
        require(Runtime.version().feature() == 21, "Bundled Java must be 21");
        require(Boolean.getBoolean("retailpos.macosApp"), "App bundle marker missing");
        require("Retail POS".equals(System.getProperty("apple.awt.application.name")), "App name missing");
        Path app = Path.of(System.getProperty("dirname.path"));
        require(Files.isRegularFile(app.resolve("retail-pos.jar")), "Application directory missing");
        require(Path.of(System.getProperty("java.home")).toString().contains("Retail POS.app/Contents/runtime"),
                "Native launcher must use its bundled runtime");
        require(Files.isRegularFile(Path.of(System.getProperty("java.util.logging.config.file"))),
                "Logging configuration missing");
        for (String name : new String[]{"com.openbravo.pos.forms.StartPOS", "com.formdev.flatlaf.FlatLightLaf",
                "org.apache.derby.iapi.jdbc.AutoloadedDriver", "org.postgresql.Driver", "com.mysql.cj.jdbc.Driver",
                "org.flywaydb.core.Flyway"}) {
            // Loading without initialization avoids JDBC registration and connection side effects.
            Class.forName(name, false, MacAppSmokeProbe.class.getClassLoader());
        }
        for (String name : new String[]{"pos_messages.properties", "pos_messages_es.properties",
                "pos_messages_ca.properties", "com/openbravo/images/favicon.png", "db/migration/V1__baseline.sql"}) {
            require(MacAppSmokeProbe.class.getClassLoader().getResource(name) != null, "Missing resource: " + name);
        }
        Class.forName("com.openbravo.pos.forms.FileLogging").getMethod("install").invoke(null);
        Logger.getLogger("package-probe").info("macOS app package smoke verification");
        for (Handler handler : Logger.getLogger("").getHandlers()) {
            handler.flush();
        }
        Path logs = Path.of(System.getProperty("user.home"), "Library", "Logs", "Retail POS");
        try (var files = Files.list(logs)) {
            require(files.anyMatch(path -> path.getFileName().toString().endsWith(".log")), "External logs missing");
        }
        require(!Files.exists(app.resolve("logs")), "Logs must not modify the application bundle");
        // A valid portable update must be ignored by the .app distribution.
        Path updates = Files.createDirectories(Path.of(System.getProperty("user.home"), "updates"));
        Path archive = updates.resolve("RetailPOS-999.0.0-macos-x86_64.tar.gz");
        Files.writeString(archive, "packaging probe, never extracted");
        String checksum = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(archive)));
        Files.writeString(Path.of(archive + ".sha256"), checksum + "  " + archive.getFileName());
        var findLocal = Class.forName("com.openbravo.pos.forms.UpdateChecker").getDeclaredMethod("findLocal", String.class);
        findLocal.setAccessible(true);
        require(findLocal.invoke(null, updates.toString()) == null, "App bundle must ignore portable updates");
        System.setProperty("retailpos.macosApp", "false");
        require(findLocal.invoke(null, updates.toString()) != null, "Portable updates must remain available");
        System.setProperty("retailpos.macosApp", "true");
        Files.writeString(Path.of(System.getProperty("package.probe.output")), "verified\n");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
