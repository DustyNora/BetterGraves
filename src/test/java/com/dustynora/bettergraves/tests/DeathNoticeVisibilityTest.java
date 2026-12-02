package com.dustynora.bettergraves.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.dustynora.bettergraves.util.DeathNoticeVisibility;

class DeathNoticeVisibilityTest {
    @Test
    void supportsPrivateAndPublicVisibilityValues() {
        assertEquals(DeathNoticeVisibility.PRIVATE, DeathNoticeVisibility.parse("PRIVATE"));
        assertEquals(DeathNoticeVisibility.PUBLIC, DeathNoticeVisibility.parse("public"));
    }

    @Test
    void defaultsUnknownVisibilityValuesToPrivate() {
        assertEquals(DeathNoticeVisibility.PRIVATE, DeathNoticeVisibility.parse(null));
        assertEquals(DeathNoticeVisibility.PRIVATE, DeathNoticeVisibility.parse("invalid"));
    }
}
