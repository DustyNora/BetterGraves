package com.dustynora.bettergraves.tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import com.dustynora.bettergraves.util.ItemBuilder;
import com.dustynora.bettergraves.util.MiscUtils;
import com.dustynora.bettergraves.BetterGraves;
import com.dustynora.bettergraves.config.Config;
import com.dustynora.bettergraves.graves.Grave;
import com.dustynora.bettergraves.graves.GraveDisplayType;
import com.dustynora.bettergraves.graves.MarkerRecoveryStatus;
import com.dustynora.bettergraves.events.GraveRemoveReason;
import com.dustynora.bettergraves.events.GraveRemoveEvent;
import com.dustynora.bettergraves.listeners.GraveBlockProtectionListener;
import com.dustynora.bettergraves.storage.GraveStorageManager;
import com.dustynora.bettergraves.storage.GravesConfig;

class GraveRecoveryTest {
    private GravesConfig record(boolean broken, String displayType, Block block) {
        World world = mock(World.class);
        when(world.getUID()).thenReturn(UUID.randomUUID());
        Location location = mock(Location.class);
        when(location.getWorld()).thenReturn(world);
        when(location.getBlock()).thenReturn(block);
        HashMap<Integer, ItemStack> items = new HashMap<>();
        items.put(-1, mock(ItemStack.class));
        items.put(27, mock(ItemStack.class));
        return new GravesConfig(UUID.randomUUID(), "Owner", location,
                items, 42, "Death", 1234L, broken, broken ? 4567L : 0,
                null, null, displayType);
    }

    @Test
    void airAndFluidsRepairActiveRecordWithoutMovingContents() {
        for (Material material : new Material[] {Material.AIR, Material.CAVE_AIR, Material.WATER, Material.LAVA}) {
            Block block = mock(Block.class);
            when(block.getType()).thenReturn(material);
            GravesConfig record = record(false, "PLAYER_HEAD", block);
            BetterGraves plugin = mock(BetterGraves.class, RETURNS_DEEP_STUBS);
            Grave grave = new Grave(plugin, record);
            var items = record.getItems();
            assertEquals(MarkerRecoveryStatus.REPAIR_SCHEDULED, grave.inspectAndRecoverMarker(), material.name());
            verify(plugin.getBukkitScheduler()).runTask(eq(plugin), any(Runnable.class), eq(record.getLocation()));
            assertSame(record, grave.getGravesConfig());
            assertSame(items, record.getItems());
            assertEquals(42, record.getExp());
            assertFalse(record.isDestroyed());
        }
    }

    @Test
    void existingMarkersAreAcceptedAndSolidReplacementsAreNotOverwritten() {
        for (String type : new String[] {"PLAYER_HEAD", "CHEST", "DISPLAY_ENTITY"}) {
            Block block = mock(Block.class);
            when(block.getType()).thenReturn(Material.valueOf(type.equals("DISPLAY_ENTITY") ? "BARRIER" : type));
            Grave grave = spy(new Grave(null, record(false, type, block)));
            assertEquals(MarkerRecoveryStatus.PRESENT, grave.inspectAndRecoverMarker());
            verify(grave, never()).createGrave();
        }
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(Material.STONE);
        GravesConfig blockedRecord = record(false, "PLAYER_HEAD", block);
        Grave grave = spy(new Grave(null, blockedRecord));
        assertEquals(MarkerRecoveryStatus.BLOCKED, grave.inspectAndRecoverMarker());
        assertEquals(MarkerRecoveryStatus.BLOCKED, grave.inspectAndRecoverMarker());
        assertFalse(grave.isRemove());
        assertFalse(blockedRecord.isDestroyed());
        verify(grave, never()).createGrave();
    }

    @Test
    void brokenRecordsNeverAutomaticallyResurrect() {
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(Material.WATER);
        Grave grave = spy(new Grave(null, record(true, "PLAYER_HEAD", block)));
        assertTrue(grave.isRemove());
        assertEquals(MarkerRecoveryStatus.INACTIVE, grave.inspectAndRecoverMarker());
        verify(grave, never()).createGrave();
    }

    @Test
    void explicitRecreationClearsRemovalAndDestroyedState() {
        BetterGraves plugin = mock(BetterGraves.class, RETURNS_DEEP_STUBS);
        GravesConfig record = record(true, "CHEST", mock(Block.class));
        Grave grave = spy(new Grave(plugin, record));
        grave.setLastClick(987L);
        doNothing().when(grave).createGrave();
        grave.createBrokenGrave();
        assertFalse(grave.isRemove());
        assertFalse(record.isDestroyed());
        assertEquals(0, record.getDestroyedTime());
        assertEquals(0, grave.getLastClick());
        assertEquals(42, record.getExp());
        verify(grave).createGrave();
    }

    @Test
    void staleRecoveryClickDoesNotRecreateOrDuplicateAnActiveGrave() throws Exception {
        BetterGraves plugin = mock(BetterGraves.class, RETURNS_DEEP_STUBS);
        GraveStorageManager storage = mock(GraveStorageManager.class);
        Block marker = mock(Block.class);
        when(marker.getType()).thenReturn(Material.AIR);
        GravesConfig record = record(true, "CHEST", marker);
        when(plugin.getBukkitScheduler().isOwnedByCurrentRegion(record.getLocation())).thenReturn(true);
        Grave grave = spy(new Grave(plugin, record));
        doNothing().when(grave).createGrave();
        ArrayList<Grave> active = new ArrayList<>();
        ArrayList<Grave> broken = new ArrayList<>();
        broken.add(grave);
        setField(plugin, "graves", active);
        setField(plugin, "brokenGraves", broken);
        setField(plugin, "storageManager", storage);
        doCallRealMethod().when(plugin).recreateBrokenGrave(grave);
        plugin.recreateBrokenGrave(grave);
        plugin.recreateBrokenGrave(grave);
        assertEquals(1, active.size());
        assertSame(grave, active.getFirst());
        assertTrue(broken.isEmpty());
        assertFalse(grave.isRemove());
        verify(grave, times(1)).createBrokenGrave();
        verify(storage, times(1)).saveGravesFromObjects(active);
        verify(storage, times(1)).saveBrokenGravesFromObjects(broken);
    }

    @Test
    void chestModeMenuIconNeverLooksUpAPlayerProfile() throws Exception {
        BetterGraves plugin = mock(BetterGraves.class);
        Config config = mock(Config.class);
        when(plugin.getConfigFile()).thenReturn(config);
        when(config.getGraveDisplayTypeEnum()).thenReturn(GraveDisplayType.CHEST);
        Grave grave = new Grave(plugin, record(true, "PLAYER_HEAD", mock(Block.class)));
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
                MockedConstruction<ItemBuilder> builders = mockConstruction(ItemBuilder.class, (mock, context) -> {
                    assertEquals(Material.CHEST, context.arguments().getFirst());
                })) {
            var method = Grave.class.getDeclaredMethod("getGUIIcon");
            method.setAccessible(true);
            Object icon = method.invoke(grave);
            assertSame(builders.constructed().getFirst(), icon);
            bukkit.verifyNoInteractions();
        }
    }

    @Test
    void deferredPhysicsRepairDoesNotRestoreRemovedGrave() {
        BetterGraves plugin = mock(BetterGraves.class, RETURNS_DEEP_STUBS);
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(Material.PLAYER_HEAD);
        GravesConfig record = record(false, "PLAYER_HEAD", block);
        when(block.getLocation()).thenReturn(record.getLocation());
        Grave grave = spy(new Grave(plugin, record));
        BlockPhysicsEvent event = mock(BlockPhysicsEvent.class);
        when(event.getBlock()).thenReturn(block);
        MiscUtils misc = mock(MiscUtils.class);
        try (MockedStatic<MiscUtils> utils = mockStatic(MiscUtils.class)) {
            utils.when(MiscUtils::getInstance).thenReturn(misc);
            when(misc.getBlockMeta(block, "Grave")).thenReturn(grave);
            new GraveBlockProtectionListener(plugin).onPhysics(event);
            verify(event).setCancelled(true);
            ArgumentCaptor<Runnable> callback = ArgumentCaptor.forClass(Runnable.class);
            verify(plugin.getBukkitScheduler()).runTask(eq(plugin), callback.capture(), eq(record.getLocation()));
            record.setDestroyed(true);
            when(block.getType()).thenReturn(Material.AIR);
            callback.getValue().run();
            verify(grave, never()).createGrave();
        }
    }

    @Test
    void queuedMarkerCreationDoesNotRestoreRemovedGrave() {
        BetterGraves plugin = mock(BetterGraves.class, RETURNS_DEEP_STUBS);
        Block block = mock(Block.class);
        GravesConfig record = record(false, "CHEST", block);
        Grave grave = new Grave(plugin, record);
        grave.createGrave();
        ArgumentCaptor<Runnable> callback = ArgumentCaptor.forClass(Runnable.class);
        verify(plugin.getBukkitScheduler()).runTask(eq(plugin), callback.capture(), eq(record.getLocation()));
        record.setDestroyed(true);
        callback.getValue().run();
        verifyNoInteractions(block);
    }

    @Test
    void cancelledRemovalPreflightDoesNotGiveItemsOrExperience() {
        BetterGraves plugin = mock(BetterGraves.class, RETURNS_DEEP_STUBS);
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(Material.CHEST);
        GravesConfig record = record(false, "CHEST", block);
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(record.getUuid());
        when(player.isOnline()).thenReturn(true);
        PluginManager pluginManager = mock(PluginManager.class);
        doAnswer(invocation -> {
            Object event = invocation.getArgument(0);
            if (event instanceof GraveRemoveEvent removal) removal.setCancelled(true);
            return null;
        }).when(pluginManager).callEvent(any());

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
            Grave grave = new Grave(plugin, record);
            grave.claim(player);
            ArgumentCaptor<Runnable> playerStep = ArgumentCaptor.forClass(Runnable.class);
            verify(plugin.getBukkitScheduler()).runTask(eq(plugin), playerStep.capture(), eq(player));
            playerStep.getValue().run();

            ArgumentCaptor<Runnable> graveStep = ArgumentCaptor.forClass(Runnable.class);
            verify(plugin.getBukkitScheduler()).runTask(eq(plugin), graveStep.capture(), eq(record.getLocation()));
            graveStep.getValue().run();

            verify(player, never()).giveExp(anyInt());
            verify(block, never()).setType(Material.AIR);
            assertFalse(record.isDestroyed());
        }
    }

    @Test
    void delayedRemovalCannotEraseARecreatedGrave() {
        BetterGraves plugin = mock(BetterGraves.class, RETURNS_DEEP_STUBS);
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(Material.CHEST);
        GravesConfig record = record(false, "CHEST", block);
        Grave grave = new Grave(plugin, record);
        PluginManager pluginManager = mock(PluginManager.class);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
            bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);

            grave.removeGrave(GraveRemoveReason.MANUAL_REMOVE);
            ArgumentCaptor<Runnable> cleanup = ArgumentCaptor.forClass(Runnable.class);
            verify(plugin.getBukkitScheduler()).runTask(eq(plugin), cleanup.capture(), eq(record.getLocation()));

            // Recovery runs before the old region task gets its turn.
            grave.createBrokenGrave();
            cleanup.getValue().run();

            verify(block, never()).setType(Material.AIR);
            verify(block, never()).removeMetadata("Grave", plugin);
            assertFalse(record.isDestroyed());
            assertFalse(grave.isRemove());
        }
    }

    @Test
    void delayedRemovalCannotEraseANewerGravesMarkerAtTheSameLocation() {
        BetterGraves plugin = mock(BetterGraves.class, RETURNS_DEEP_STUBS);
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(Material.CHEST);
        GravesConfig record = record(false, "CHEST", block);
        Grave oldGrave = new Grave(plugin, record);
        Grave newGrave = new Grave(plugin, record(false, "CHEST", block));
        PluginManager pluginManager = mock(PluginManager.class);
        MiscUtils misc = mock(MiscUtils.class);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
                MockedStatic<MiscUtils> utils = mockStatic(MiscUtils.class)) {
            bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
            bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
            utils.when(MiscUtils::getInstance).thenReturn(misc);
            when(misc.getBlockMeta(block, "Grave")).thenReturn(newGrave);

            oldGrave.removeGrave(GraveRemoveReason.MANUAL_REMOVE);
            ArgumentCaptor<Runnable> cleanup = ArgumentCaptor.forClass(Runnable.class);
            verify(plugin.getBukkitScheduler()).runTask(eq(plugin), cleanup.capture(), eq(record.getLocation()));
            cleanup.getValue().run();

            verify(block, never()).removeMetadata("Grave", plugin);
            verify(block, never()).setType(Material.AIR);
        }
    }

    @Test
    void delayedRemovalLeavesAReplacementBlockAlone() {
        BetterGraves plugin = mock(BetterGraves.class, RETURNS_DEEP_STUBS);
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(Material.CHEST, Material.STONE);
        GravesConfig record = record(false, "CHEST", block);
        Grave grave = new Grave(plugin, record);
        PluginManager pluginManager = mock(PluginManager.class);
        MiscUtils misc = mock(MiscUtils.class);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
                MockedStatic<MiscUtils> utils = mockStatic(MiscUtils.class)) {
            bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
            bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
            utils.when(MiscUtils::getInstance).thenReturn(misc);
            when(misc.getBlockMeta(block, "Grave")).thenReturn(grave);
            assertSame(misc, MiscUtils.getInstance());

            grave.removeGrave(GraveRemoveReason.MANUAL_REMOVE);
            ArgumentCaptor<Runnable> cleanup = ArgumentCaptor.forClass(Runnable.class);
            verify(plugin.getBukkitScheduler()).runTask(eq(plugin), cleanup.capture(), eq(record.getLocation()));
            when(block.getType()).thenReturn(Material.STONE);
            cleanup.getValue().run();

            verify(misc).getBlockMeta(block, "Grave");
            verify(block).removeMetadata("Grave", plugin);
            verify(block, never()).setType(Material.AIR);
        }
    }

    @Test
    void recoveryRechecksSolidReplacementAtFinalWrite() {
        BetterGraves plugin = mock(BetterGraves.class, RETURNS_DEEP_STUBS);
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(Material.WATER);
        GravesConfig record = record(false, "CHEST", block);
        Grave grave = new Grave(plugin, record);
        assertEquals(MarkerRecoveryStatus.REPAIR_SCHEDULED, grave.inspectAndRecoverMarker());
        ArgumentCaptor<Runnable> callback = ArgumentCaptor.forClass(Runnable.class);
        verify(plugin.getBukkitScheduler()).runTask(eq(plugin), callback.capture(), eq(record.getLocation()));
        when(block.getType()).thenReturn(Material.STONE);
        callback.getValue().run();
        verify(block, never()).setType(any(Material.class), anyBoolean());
        assertFalse(record.isDestroyed());
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = BetterGraves.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

}
