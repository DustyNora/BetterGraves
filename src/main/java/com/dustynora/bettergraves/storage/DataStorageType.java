package com.dustynora.bettergraves.storage;

/** Supported grave stores. Unknown values fail closed instead of silently switching stores. */
public enum DataStorageType {
    FLATFILE,
    MYSQL;

    public static DataStorageType parse(String value) {
        if (value == null || value.isBlank()) return FLATFILE;
        String normalized = value.trim().toUpperCase(java.util.Locale.ROOT);
        if (normalized.equals("MARIADB")) return MYSQL;
        try { return valueOf(normalized); }
        catch (IllegalArgumentException error) { throw new IllegalArgumentException("Unsupported DataStorage value: " + value, error); }
    }
}
