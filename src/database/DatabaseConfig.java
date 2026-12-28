package database;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import models.ErrorCode;
import models.ServiceException;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

public final class DatabaseConfig implements AutoCloseable {
    private final String url;
    private final Properties credentials = new Properties();
    private final String mongoUri = System.getenv("MONGODB_URI");
    private final String database = System.getenv().getOrDefault("MONGODB_DATABASE", "motorsport");
    private MongoClient client;
    private volatile boolean closed;

    public DatabaseConfig() throws ServiceException {
        url = required("ORACLE_JDBC_URL");
        if (!url.startsWith("jdbc:oracle:thin:@")) {
            throw new ServiceException(ErrorCode.DATABASE, "Use an Oracle Thin JDBC service URL.");
        }
        credentials.setProperty("user", required("ORACLE_USER"));
        credentials.setProperty("password", required("ORACLE_PASSWORD"));
        credentials.setProperty("oracle.net.CONNECT_TIMEOUT", "8000");
        credentials.setProperty("oracle.jdbc.ReadTimeout", "30000");
    }

    private static String required(String key) throws ServiceException {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            throw new ServiceException(ErrorCode.DATABASE, "Missing environment setting " + key);
        }
        return value;
    }

    public Connection open() throws SQLException {
        if (closed) throw new SQLException("Backend closed");
        return DriverManager.getConnection(url, credentials);
    }

    public synchronized MongoDatabase mongo() throws ServiceException {
        if (closed || mongoUri == null || mongoUri.isBlank()) throw analyticsUnavailable();
        try {
            if (client == null) {
                var settings = MongoClientSettings.builder()
                        .applyConnectionString(new ConnectionString(mongoUri))
                        .applyToClusterSettings(s -> s.serverSelectionTimeout(6, TimeUnit.SECONDS))
                        .applyToSocketSettings(s -> s.readTimeout(30, TimeUnit.SECONDS))
                        .build();
                client = MongoClients.create(settings);
            }
            return client.getDatabase(database);
        } catch (RuntimeException error) {
            throw analyticsUnavailable();
        }
    }

    public static ServiceException analyticsUnavailable() {
        return new ServiceException(ErrorCode.ANALYTICS_UNAVAILABLE, "Pit analytics are unavailable.");
    }

    @Override
    public synchronized void close() {
        closed = true;
        credentials.clear();
        if (client != null) client.close();
    }
}
