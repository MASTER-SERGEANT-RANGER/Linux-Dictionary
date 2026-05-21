package com.dictionary.app.util;

import java.sql.*;

public class DatabaseConnection {
    private static DatabaseConnection instance;
    private String databasePath;

    private final ThreadLocal<Connection> threadConn = new ThreadLocal<>() {
        @Override protected Connection initialValue() {
            try {
                Class.forName("org.sqlite.JDBC");
                Connection c = DriverManager.getConnection("jdbc:sqlite:" + databasePath);
                try (Statement s = c.createStatement()) {
                    s.execute("PRAGMA foreign_keys = ON;");
                    s.execute("PRAGMA journal_mode = MEMORY;");
                }
                return c;
            } catch (Exception e) { throw new RuntimeException(e); }
        }
    };

    private DatabaseConnection() {
        this.databasePath = ConfigManager.getInstance().getDatabasePath();
    }

    public static synchronized DatabaseConnection getInstance() {
        if (instance == null) instance = new DatabaseConnection();
        return instance;
    }

    public Connection getConnection() throws SQLException {
        Connection c = threadConn.get();
        try {
            if (c == null || c.isClosed()) {
                threadConn.remove();
                // Re-resolve database path in case it changed (installed vs dev)
                this.databasePath = ConfigManager.getInstance().getDatabasePath();
                c = threadConn.get();
            }
            // Quick sanity check
            c.createStatement().execute("SELECT 1");
        } catch (Exception e) {
            threadConn.remove();
            this.databasePath = ConfigManager.getInstance().getDatabasePath();
            c = threadConn.get();
        }
        return c;
    }

    public void closeConnection() {
        try {
            Connection c = threadConn.get();
            if (c != null && !c.isClosed()) c.close();
            threadConn.remove();
        } catch (SQLException ignored) {}
    }

    public boolean testConnection() {
        try { return !getConnection().isClosed(); } catch (Exception e) { return false; }
    }

    public boolean verifyDatabase() {
        try (Statement s = getConnection().createStatement()) {
            s.execute("SELECT COUNT(*) FROM words");
            return true;
        } catch (SQLException e) { return false; }
    }
}
