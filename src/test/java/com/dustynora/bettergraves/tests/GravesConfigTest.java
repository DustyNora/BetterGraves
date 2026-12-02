package com.dustynora.bettergraves.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.dustynora.bettergraves.storage.GravesConfig;

class GravesConfigTest {
    @Test
    void currentRecordRoundTripsWhileWorldIsUnloaded() {
        UUID owner = UUID.randomUUID();
        UUID worldId = UUID.randomUUID();
        GravesConfig source = new GravesConfig(owner, "Owner", new org.bukkit.Location(null, 12, 64, -8),
                new HashMap<>(), 9, "death", 123L, false, 0, null, null, "CHEST");
        source.setWorldUuid(worldId);
        source.setMainHandSlot(6);
        source.setDisplayUUID(UUID.randomUUID());
        source.setHeadDisplayUUID(UUID.randomUUID());
        Map<String, Object> saved = source.serialize();
        assertEquals(worldId.toString(), saved.get("World"));

        try (MockedStatic<Bukkit> bukkit = org.mockito.Mockito.mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(null);
            GravesConfig loaded = GravesConfig.deserialize(saved);
            assertEquals(worldId, loaded.getWorldUuid());
            assertEquals(9, loaded.getExp());
            assertEquals("CHEST", loaded.getGraveDisplayType());
            assertEquals(6, loaded.getMainHandSlot());
            assertEquals(source.getDisplayUUID(), loaded.getDisplayUUID());
            assertEquals(source.getHeadDisplayUUID(), loaded.getHeadDisplayUUID());
            assertTrue(loaded.getItems().isEmpty());
        }
    }

    @Test
    void rejectsRecordWithoutCurrentInventoryField() {
        UUID worldId = UUID.randomUUID();
        Map<String, Object> record = new HashMap<>();
        record.put("UUID", UUID.randomUUID().toString());
        record.put("PlayerName", "Owner");
        record.put("World", worldId.toString());
        record.put("X", 1);
        record.put("Y", 64);
        record.put("Z", 2);
        record.put("EXP", 0);
        record.put("Time", 10L);
        World world = mock(World.class);
        try (MockedStatic<Bukkit> bukkit = org.mockito.Mockito.mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
            assertThrows(IllegalArgumentException.class, () -> GravesConfig.deserialize(record));
        }
    }
}
