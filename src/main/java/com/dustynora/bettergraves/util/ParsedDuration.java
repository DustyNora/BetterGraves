package com.dustynora.bettergraves.util;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small, dependency-free duration value for explicit unit-bearing configuration values. */
public final class ParsedDuration {
    private static final Pattern PART = Pattern.compile("(\\d+)\\s*(ms|s|m|h|d|w)", Pattern.CASE_INSENSITIVE);
    private final long millis;
    private ParsedDuration(long millis) { this.millis = millis; }
    public static ParsedDuration ofMillis(long millis) { return new ParsedDuration(millis); }
    public long getMillis() { return millis; }
    public static ParsedDuration parse(String raw) {
        if (raw == null || raw.isBlank()) return ofMillis(0);
        String value = raw.trim().toLowerCase(Locale.ROOT);
        Matcher matcher = PART.matcher(value); long total = 0; int end = 0; boolean found = false;
        while (matcher.find()) {
            if (!value.substring(end, matcher.start()).isBlank()) throw new IllegalArgumentException("Invalid duration: " + raw);
            long n = Long.parseLong(matcher.group(1)); String unit = matcher.group(2).toLowerCase(Locale.ROOT);
            long factor = switch (unit) { case "ms" -> 1L; case "s" -> 1000L; case "m" -> 60_000L; case "h" -> 3_600_000L; case "d" -> 86_400_000L; case "w" -> 604_800_000L; default -> throw new IllegalArgumentException("Invalid unit: " + unit); };
            total = Math.addExact(total, Math.multiplyExact(n, factor)); end = matcher.end(); found = true;
        }
        if (!found || !value.substring(end).isBlank()) throw new IllegalArgumentException("Invalid duration: " + raw);
        return ofMillis(total);
    }
    @Override public String toString() { return millis + "ms"; }
}
