package config;

import exceptions.UniFixDatabaseException;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Singleton / Static utility to manage JDBC connection lifecycle for the MySQL database.
 * Supports configurable credentials via environment variables and system properties,
 * safe reconnection logic, and clean resource closing helpers.
 */
public class DatabaseConnection {

    private static final String DEFAULT_HOST = "localhost:3306";
    private static final String DEFAULT_DB = "unifix_db";
    private static final String DEFAULT_USER = "root";
    private static final String DEFAULT_PASSWORD = "i@mpranav";
    private static final int VALIDATION_TIMEOUT_SECONDS = 2;

    private static Connection connection = null;

    // Private constructor to prevent direct instantiation
    private DatabaseConnection() {}

    /**
     * Resolves configuration property with priority:
     * 1. System property (e.g. -Ddb.password=...)
     * 2. Environment variable (e.g. UNIFIX_DB_PASSWORD)
     * 3. Fallback default
     */
    private static String getEnvOrProp(String sysProp, String envVar, String defaultValue) {
        String prop = System.getProperty(sysProp);
        if (prop != null && !prop.trim().isEmpty()) {
            return prop.trim();
        }
        String env = System.getenv(envVar);
        if (env != null && !env.trim().isEmpty()) {
            return env.trim();
        }
        return defaultValue;
    }

    /**
     * Checks whether the currently cached JDBC connection is open and responsive.
     *
     * @return true if the active connection is valid, false otherwise
     */
    public static synchronized boolean isConnectionValid() {
        if (connection == null) {
            return false;
        }
        try {
            return !connection.isClosed() && connection.isValid(VALIDATION_TIMEOUT_SECONDS);
        } catch (SQLException e) {
            return false;
        }
    }

    /**
     * Retrieves an active database connection, safely reconnecting if the previous
     * connection became stale or closed.
     *
     * @return active JDBC {@link Connection}
     * @throws UniFixDatabaseException if driver loading or database connection fails
     */
    public static synchronized Connection getConnectionOrThrow() throws UniFixDatabaseException {
        if (isConnectionValid()) {
            return connection;
        }

        // Safely close any stale connection before reconnecting
        closeConnection();

        try {
            Class.forName("com.mysql.cj.jdbc.Driver");

            String host = getEnvOrProp("db.host", "UNIFIX_DB_HOST", DEFAULT_HOST);
            String database = getEnvOrProp("db.name", "UNIFIX_DB_NAME", DEFAULT_DB);
            String user = getEnvOrProp("db.user", "UNIFIX_DB_USER", DEFAULT_USER);
            String password = getEnvOrProp("db.password", "UNIFIX_DB_PASSWORD", DEFAULT_PASSWORD);

            String url = String.format(
                "jdbc:mysql://%s/%s?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC",
                host, database
            );

            connection = DriverManager.getConnection(url, user, password);
            return connection;
        } catch (ClassNotFoundException e) {
            throw new UniFixDatabaseException("MySQL JDBC Driver not found in classpath.", e);
        } catch (SQLException e) {
            throw new UniFixDatabaseException("Failed to connect to MySQL database: " + e.getMessage(), e);
        }
    }

    /**
     * Retrieves or establishes a connection to the MySQL database, logging errors
     * gracefully and returning null on failure.
     *
     * @return Connection instance, or null if connection fails
     */
    public static synchronized Connection getConnection() {
        try {
            return getConnectionOrThrow();
        } catch (UniFixDatabaseException e) {
            System.err.println("[DatabaseConnection ERROR] " + e.getMessage());
            return null;
        }
    }

    /**
     * Checks if the database is reachable by verifying or establishing a valid connection.
     *
     * @return true if connected and valid
     */
    public static synchronized boolean isConnected() {
        getConnection();
        return isConnectionValid();
    }

    /**
     * Safely closes JDBC statement and result set resources without throwing checked exceptions.
     *
     * @param rs   ResultSet to close (nullable)
     * @param stmt Statement to close (nullable)
     */
    public static void closeResources(ResultSet rs, Statement stmt) {
        closeQuietly(rs, stmt);
    }

    /**
     * Quietly closes any number of {@link AutoCloseable} resources.
     *
     * @param resources closeable resources to release
     */
    public static void closeQuietly(AutoCloseable... resources) {
        if (resources == null) {
            return;
        }
        for (AutoCloseable resource : resources) {
            if (resource != null) {
                try {
                    resource.close();
                } catch (Exception e) {
                    System.err.println("[DatabaseConnection WARN] Error closing resource: " + e.getMessage());
                }
            }
        }
    }

    /**
     * Safely closes the active singleton connection if open.
     */
    public static synchronized void closeConnection() {
        if (connection != null) {
            try {
                if (!connection.isClosed()) {
                    connection.close();
                }
            } catch (SQLException e) {
                System.err.println("[DatabaseConnection ERROR] Failed to close connection: " + e.getMessage());
            } finally {
                connection = null;
            }
        }
    }
}
