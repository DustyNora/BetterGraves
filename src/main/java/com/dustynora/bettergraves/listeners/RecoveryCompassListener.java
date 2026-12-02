package com.dustynora.bettergraves.listeners;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import com.dustynora.bettergraves.BetterGraves;
import com.dustynora.bettergraves.graves.Grave;
import com.dustynora.bettergraves.util.MessageAPI;
import com.dustynora.bettergraves.util.RecoveryCompassPolicy;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;

/** Adds private coordinate and animated particle guidance for a grave compass. */
public final class RecoveryCompassListener implements Listener {
    private static final NamespacedKey COMPASS_KEY = Grave.COMPASS_KEY;
    private static final int MAX_PARTICLE_POINTS = 200;

    private final BetterGraves plugin;
    private final Map<UUID, Long> lastTrailAt = new ConcurrentHashMap<>();

    public RecoveryCompassListener(BetterGraves plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onCompassUse(PlayerInteractEvent event) {
        if (event.getHand() == null
                || (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK)) {
            return;
        }

        Player player = event.getPlayer();
        if (event.getHand() == EquipmentSlot.OFF_HAND && isTrackedCompass(player.getInventory().getItemInMainHand())) {
            return;
        }

        ItemStack item = event.getItem();
        if (item == null || !item.hasItemMeta() || !(item.getItemMeta() instanceof CompassMeta meta)) {
            return;
        }

        Long graveTime = meta.getPersistentDataContainer().get(COMPASS_KEY, PersistentDataType.LONG);
        if (graveTime == null) {
            return;
        }

        UUID playerId = player.getUniqueId();
        Grave grave = plugin.getGraves(player).stream()
                .filter(candidate -> candidate.getGravesConfig().getUuid().equals(playerId)
                        && candidate.getGravesConfig().getTime() == graveTime)
                .findFirst()
                .orElseGet(() -> plugin.getBrokenGraves().stream()
                        .filter(candidate -> candidate.getGravesConfig().getUuid().equals(playerId)
                                && candidate.getGravesConfig().getTime() == graveTime)
                        .findFirst()
                        .orElse(null));
        if (grave == null) {
            sendActionBar(player, "&c该指南针对应的墓地记录已不再有效。");
            return;
        }

        Location destination = grave.getGravesConfig().getLocation();
        if (destination == null || destination.getWorld() == null) {
            sendActionBar(player, "&c墓地所在世界当前不可用。");
            return;
        }

        World graveWorld = destination.getWorld();
        String coordinates = "&b墓地：&f" + graveWorld.getName() + " &7(" + destination.getBlockX() + ", "
                + destination.getBlockY() + ", " + destination.getBlockZ() + ")";
        if (!player.getWorld().getUID().equals(graveWorld.getUID())) {
            sendActionBar(player, coordinates + " &8| &e请先前往该世界");
            return;
        }

        Location playerLocation = player.getLocation();
        grave.faceDisplayModel(playerLocation);
        double distance = Math.sqrt(playerLocation.distanceSquared(destination));
        boolean particlesEnabled = plugin.getConfigFile().isRecoveryCompassParticleGuideEnabled();
        int maxDistance = plugin.getConfigFile().getRecoveryCompassParticleGuideMaxDistance();
        boolean inParticleRange = RecoveryCompassPolicy.isWithinParticleGuideRange(distance, maxDistance);
        String status = coordinates + " &8| &e距离 " + Math.round(distance) + " 格";
        if (particlesEnabled && !inParticleRange && maxDistance > 0) {
            status += " &8| &c超出粒子导航距离";
        }
        sendActionBar(player, status);

        if (!particlesEnabled || !inParticleRange) {
            return;
        }
        if (isOnCooldown(playerId)) {
            sendActionBar(player, status + " &8| &7导航冷却中");
            return;
        }
        showTrail(player, playerLocation, destination);
    }

    private boolean isTrackedCompass(ItemStack item) {
        if (item == null || !item.hasItemMeta() || !(item.getItemMeta() instanceof CompassMeta meta)) return false;
        return meta.getPersistentDataContainer().has(COMPASS_KEY, PersistentDataType.LONG);
    }

    private boolean isOnCooldown(UUID playerId) {
        long now = System.currentTimeMillis();
        long configuredCooldown = Math.max(0, plugin.getConfigFile().getRecoveryCompassParticleGuideCooldown().getMillis());
        long trailDuration = plugin.getConfigFile().getRecoveryCompassParticleGuideDurationTicks() * 50L;
        long cooldown = Math.max(configuredCooldown, trailDuration);
        AtomicBoolean allowed = new AtomicBoolean();
        lastTrailAt.compute(playerId, (ignored, previous) -> {
            if (previous == null || now - previous >= cooldown) {
                allowed.set(true);
                return now;
            }
            return previous;
        });
        return !allowed.get();
    }

    private void showTrail(Player player, Location playerLocation, Location destination) {
        World world = destination.getWorld();
        if (world == null || playerLocation.getWorld() == null
                || !playerLocation.getWorld().getUID().equals(world.getUID())) {
            return;
        }

        var config = plugin.getConfigFile();
        Particle particle = config.getRecoveryCompassParticleGuideParticle();
        int particleCount = config.getRecoveryCompassParticleGuideCount();
        int stepSize = config.getRecoveryCompassParticleGuideStepSize();
        int durationTicks = config.getRecoveryCompassParticleGuideDurationTicks();
        int stepTicks = Math.min(config.getRecoveryCompassParticleGuideStepTicks(), durationTicks);

        Location end = destination.clone().add(0.5, 0.65, 0.5);
        Location start = playerLocation.clone().add(0, 1.0, 0);
        Vector path = end.toVector().subtract(start.toVector());
        double distance = path.length();
        if (distance <= 0.05) {
            player.spawnParticle(particle, end, particleCount, 0.08, 0.08, 0.08, 0.01);
            return;
        }

        int desiredPoints = (int) Math.ceil(distance / stepSize);
        int durationPoints = Math.max(1, durationTicks / stepTicks);
        int points = Math.max(1, Math.min(MAX_PARTICLE_POINTS, Math.min(desiredPoints, durationPoints)));
        Vector step = path.multiply(1.0 / points);
        scheduleTrailPoint(player, world.getUID(), end, start.clone().add(step), step, points,
                particle, particleCount, stepTicks);
    }

    /** Sends each step only to the player who used the compass, spacing it over configured ticks. */
    private void scheduleTrailPoint(Player player, UUID worldId, Location end, Location point, Vector step,
            int pointsRemaining, Particle particle, int particleCount, int stepTicks) {
        plugin.getBukkitScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || !player.getWorld().getUID().equals(worldId)) {
                return;
            }

            Location particleLocation = pointsRemaining == 1 ? end : point;
            player.spawnParticle(particle, particleLocation, particleCount, 0.04, 0.04, 0.04, 0.01);
            if (pointsRemaining > 1) {
                scheduleTrailPoint(player, worldId, end, point.clone().add(step), step, pointsRemaining - 1,
                        particle, particleCount, stepTicks);
            }
        }, stepTicks, player);
    }

    private void sendActionBar(Player player, String message) {
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR,
                TextComponent.fromLegacyText(MessageAPI.colorize(message)));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastTrailAt.remove(event.getPlayer().getUniqueId());
    }
}
