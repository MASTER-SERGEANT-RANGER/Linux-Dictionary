package com.dictionary.app.util;

import java.io.*;
import java.util.Properties;

/**
 * Manages application configuration settings.
 * Implements singleton pattern for global access.
 */
public class ConfigManager {
    
    private static ConfigManager instance;
    private Properties properties;
    private final String configFilePath = "config.properties";
    
    // Default configuration values
    private static final String DEFAULT_DB_PATH = "MasterSergeantDB.db";
    private static final String DEFAULT_THEME = "light";
    private static final String DEFAULT_FONT_SIZE = "14";
    
    /**
     * Private constructor to enforce singleton pattern
     */
    private ConfigManager() {
        properties = new Properties();
        loadConfiguration();
    }
    
    /**
     * Get the singleton instance of ConfigManager
     * @return ConfigManager instance
     */
    public static synchronized ConfigManager getInstance() {
        if (instance == null) {
            instance = new ConfigManager();
        }
        return instance;
    }
    
    /**
     * Load configuration from file or create default configuration
     */
    private void loadConfiguration() {
        File configFile = new File(configFilePath);
        
        if (configFile.exists()) {
            // Load existing configuration
            try (FileInputStream fis = new FileInputStream(configFile)) {
                properties.load(fis);
                System.out.println("✓ Configuration loaded from: " + configFilePath);
            } catch (IOException e) {
                System.err.println("✗ Error loading configuration file");
                e.printStackTrace();
                createDefaultConfiguration();
            }
        } else {
            // Create default configuration
            createDefaultConfiguration();
            saveConfiguration();
        }
    }
    
    /**
     * Create default configuration settings
     */
    private void createDefaultConfiguration() {
        properties.setProperty("database.path", DEFAULT_DB_PATH);
        properties.setProperty("app.theme", DEFAULT_THEME);
        properties.setProperty("app.fontSize", DEFAULT_FONT_SIZE);
        properties.setProperty("app.windowWidth", "1200");
        properties.setProperty("app.windowHeight", "700");
        properties.setProperty("app.dividerPosition", "0.35");
        properties.setProperty("search.autoComplete", "true");
        properties.setProperty("search.caseSensitive", "false");
        properties.setProperty("history.maxItems", "20");
        
        System.out.println("✓ Default configuration created");
    }
    
    /**
     * Save current configuration to file
     */
    public void saveConfiguration() {
        try (FileOutputStream fos = new FileOutputStream(configFilePath)) {
            properties.store(fos, "Dictionary Application Configuration");
            System.out.println("✓ Configuration saved to: " + configFilePath);
        } catch (IOException e) {
            System.err.println("✗ Error saving configuration file");
            e.printStackTrace();
        }
    }
    
    /**
     * Get a configuration value as String
     * @param key the configuration key
     * @return the value, or null if not found
     */
    public String getProperty(String key) {
        return properties.getProperty(key);
    }
    
    /**
     * Get a configuration value with a default fallback
     * @param key the configuration key
     * @param defaultValue default value if key not found
     * @return the value or default
     */
    public String getProperty(String key, String defaultValue) {
        return properties.getProperty(key, defaultValue);
    }
    
    /**
     * Set a configuration value
     * @param key the configuration key
     * @param value the value to set
     */
    public void setProperty(String key, String value) {
        properties.setProperty(key, value);
    }
    
    /**
     * Get database path
     * @return database file path
     */

    
    /**
     * Set database path
     * @param path database file path
     */
    public void setDatabasePath(String path) {
        setProperty("database.path", path);
    }
    
    /**
     * Get application theme
     * @return theme name (light/dark)
     */
    public String getTheme() {
        return getProperty("app.theme", DEFAULT_THEME);
    }
    
    /**
     * Set application theme
     * @param theme theme name
     */
    public void setTheme(String theme) {
        setProperty("app.theme", theme);
    }
    
    /**
     * Get font size
     * @return font size as integer
     */
    public int getFontSize() {
        return Integer.parseInt(getProperty("app.fontSize", DEFAULT_FONT_SIZE));
    }
    
    /**
     * Set font size
     * @param size font size
     */
    public void setFontSize(int size) {
        setProperty("app.fontSize", String.valueOf(size));
    }
    
    /**
     * Get window width
     * @return window width in pixels
     */
    public int getWindowWidth() {
        return Integer.parseInt(getProperty("app.windowWidth", "1200"));
    }
    
    /**
     * Get window height
     * @return window height in pixels
     */
    public int getWindowHeight() {
        return Integer.parseInt(getProperty("app.windowHeight", "700"));
    }
    
    /**
     * Get split pane divider position
     * @return divider position (0.0 to 1.0)
     */
    public double getDividerPosition() {
        return Double.parseDouble(getProperty("app.dividerPosition", "0.35"));
    }
    
    /**
     * Is autocomplete enabled
     * @return true if autocomplete is enabled
     */
    public boolean isAutoCompleteEnabled() {
        return Boolean.parseBoolean(getProperty("search.autoComplete", "true"));
    }
    
    /**
     * Get maximum history items
     * @return maximum number of history items to keep
     */
    public int getMaxHistoryItems() {
        return Integer.parseInt(getProperty("history.maxItems", "20"));
    }
    
    /**
     * Print all configuration settings (for debugging)
     */
    public void printConfiguration() {
        System.out.println("\n=== Current Configuration ===");
        properties.forEach((key, value) -> 
            System.out.println(key + " = " + value)
        );
        System.out.println("============================\n");
    }

    public String getDatabasePath() {
        String home = System.getProperty("user.home");
        java.io.File userDir = new java.io.File(home, ".local/share/maverick-dictionary");
        java.io.File userDb  = new java.io.File(userDir, "MasterSergeantDB.db");
        if (userDb.exists()) return userDb.getAbsolutePath();
        java.io.File bundled = findBundledDatabase();
        if (bundled != null && bundled.exists()) {
            try {
                userDir.mkdirs();
                java.nio.file.Files.copy(bundled.toPath(), userDb.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                System.out.println("Database copied to: " + userDb);
                return userDb.getAbsolutePath();
            } catch (Exception e) {
                System.err.println("DB copy failed: " + e.getMessage());
                return bundled.getAbsolutePath();
            }
        }
        return properties.getProperty("db.path", "MasterSergeantDB.db");
    }

    private java.io.File findBundledDatabase() {
        String[] paths = {
            "/opt/maverick-dictionary/lib/MasterSergeantDB.db",
            "/opt/master-sergeant-dictionary/lib/MasterSergeantDB.db",
            "MasterSergeantDB.db"
        };
        for (String p : paths) {
            java.io.File f = new java.io.File(p);
            if (f.exists()) return f;
        }
        try {
            java.io.File jarDir = new java.io.File(
                ConfigManager.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI()).getParentFile();
            for (java.io.File d = jarDir; d != null; d = d.getParentFile()) {
                java.io.File db = new java.io.File(d, "MasterSergeantDB.db");
                if (db.exists()) return db;
            }
        } catch (Exception ignored) {}
        return null;
    }

}