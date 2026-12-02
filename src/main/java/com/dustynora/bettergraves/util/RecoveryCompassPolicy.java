package com.dustynora.bettergraves.util;

/** Time-window and guide-range checks for recovery compasses. */
public final class RecoveryCompassPolicy {
    private RecoveryCompassPolicy() {
    }

    /** Returns whether a grave is recent enough to receive a respawn compass. */
    public static boolean shouldIssue(long graveCreatedAtMillis, long nowMillis, long windowMillis) {
        if (graveCreatedAtMillis <= 0 || nowMillis < graveCreatedAtMillis) {
            return false;
        }
        return windowMillis <= 0 || nowMillis - graveCreatedAtMillis <= windowMillis;
    }

    /** Zero or a negative maximum distance disables the range limit. */
    public static boolean isWithinParticleGuideRange(double distance, int maxDistance) {
        if (!Double.isFinite(distance) || distance < 0) {
            return false;
        }
        return maxDistance <= 0 || distance <= maxDistance;
    }
}
