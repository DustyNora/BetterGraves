package com.dustynora.bettergraves.util;

import java.util.Locale;

/** Audience policy for the grave-created chat notice. */
public enum DeathNoticeVisibility {
    PRIVATE,
    PUBLIC;

    public static DeathNoticeVisibility parse(String value) {
        if (value == null || value.isBlank()) {
            return PRIVATE;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return PRIVATE;
        }
    }
}
