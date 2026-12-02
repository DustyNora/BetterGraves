package com.dustynora.bettergraves.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.bukkit.NamespacedKey;
import com.dustynora.bettergraves.graves.Grave;

import com.dustynora.bettergraves.util.RecoveryCompassPolicy;

class RecoveryCompassPolicyTest {
    @Test
    void acceptsGraveWithinConfiguredRespawnWindow() {
        assertTrue(RecoveryCompassPolicy.shouldIssue(1_000L, 301_000L, 300_000L));
    }

    @Test
    void rejectsGraveOlderThanConfiguredRespawnWindow() {
        assertFalse(RecoveryCompassPolicy.shouldIssue(1_000L, 301_001L, 300_000L));
    }

    @Test
    void nonPositiveWindowMeansNoAgeLimit() {
        assertTrue(RecoveryCompassPolicy.shouldIssue(1_000L, 10_000_000L, 0L));
    }

    @Test
    void rejectsInvalidOrFutureGraveTimestamps() {
        assertFalse(RecoveryCompassPolicy.shouldIssue(0L, 1_000L, 300_000L));
        assertFalse(RecoveryCompassPolicy.shouldIssue(2_000L, 1_000L, 300_000L));
    }

    @Test
    void particleGuideAllowsDistanceUpToConfiguredLimit() {
        assertTrue(RecoveryCompassPolicy.isWithinParticleGuideRange(256.0, 256));
        assertTrue(RecoveryCompassPolicy.isWithinParticleGuideRange(127.5, 256));
    }

    @Test
    void particleGuideRejectsDistancePastConfiguredLimit() {
        assertFalse(RecoveryCompassPolicy.isWithinParticleGuideRange(256.1, 256));
    }

    @Test
    void nonPositiveParticleRangeMeansUnlimited() {
        assertTrue(RecoveryCompassPolicy.isWithinParticleGuideRange(10_000.0, 0));
        assertTrue(RecoveryCompassPolicy.isWithinParticleGuideRange(10_000.0, -1));
    }

    @Test
    void particleGuideRejectsInvalidDistances() {
        assertFalse(RecoveryCompassPolicy.isWithinParticleGuideRange(-1.0, 256));
        assertFalse(RecoveryCompassPolicy.isWithinParticleGuideRange(Double.NaN, 256));
        assertFalse(RecoveryCompassPolicy.isWithinParticleGuideRange(Double.POSITIVE_INFINITY, 256));
    }

    @Test
    void trackingCompassUsesTheSharedMetadataKey() {
        assertEquals(new NamespacedKey("bettergraves", "grave_compass"), Grave.COMPASS_KEY);
    }
}
