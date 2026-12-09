import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public class DBconnection {

    private static final String DEFAULT_URL = "jdbc:mysql://localhost:3306/pawnshop_db";
    private static final String DEFAULT_USER = "root";
    private static final String PROPERTIES_FILE = "db.properties";

    private static final Properties config = loadProperties();

    private static Properties loadProperties() {
        Properties props = new Properties();
        try (InputStream in = new FileInputStream(PROPERTIES_FILE)) {
            props.load(in);
        } catch (IOException ignored) {
            // Falls back to environment variables or defaults below.
        }
        return props;
    }

    private static String resolveSetting(String envKey, String propKey, String fallback) {
        String env = System.getenv(envKey);
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        String prop = config.getProperty(propKey);
        if (prop != null) {
            return prop.trim();
        }
        return fallback;
    }

    public static Connection getConnection() throws SQLException {
        String url = resolveSetting("NEZU_DB_URL", "db.url", DEFAULT_URL);
        String user = resolveSetting("NEZU_DB_USER", "db.user", DEFAULT_USER);
        String password = resolveSetting("NEZU_DB_PASSWORD", "db.password", "");
        return DriverManager.getConnection(url, user, password);
    }
}
