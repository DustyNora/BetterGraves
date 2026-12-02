package com.dustynora.bettergraves.graves;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Map.Entry;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.Skull;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.persistence.PersistentDataType;

import com.dustynora.bettergraves.ui.Hologram;
import com.dustynora.bettergraves.ui.BInventory;
import com.dustynora.bettergraves.ui.BInventoryButton.ClickEvent;
import com.dustynora.bettergraves.ui.BInventoryButton;
import com.dustynora.bettergraves.util.ItemBuilder;
import com.dustynora.bettergraves.util.PlaceholderUtils;
import com.dustynora.bettergraves.util.MiscUtils;

import com.dustynora.bettergraves.BetterGraves;
import com.dustynora.bettergraves.events.GraveClaimEvent;
import com.dustynora.bettergraves.events.GraveRemoveEvent;
import com.dustynora.bettergraves.events.GraveRemoveReason;
import com.dustynora.bettergraves.storage.GravesConfig;
import com.dustynora.bettergraves.util.MessageAPI;
import com.dustynora.bettergraves.util.ParsedDuration;

import lombok.Getter;
import lombok.Setter;

/**
 * Represents a single grave instance in the world.
 */
public class Grave {
	public static final NamespacedKey COMPASS_KEY = new NamespacedKey("bettergraves", "grave_compass");

	@Getter
	private final GravesConfig gravesConfig;

	@Getter
	private Hologram topHologram;

	@Getter
	private Hologram middleHologram;

	@Getter
	private Hologram bottomHologram;

	/**
	 * Scheduled expiration task for this grave.
	 */
	private ScheduledFuture<?> expirationTask;

	@Getter
	@Setter
	private long lastClick = 0;

	private final BetterGraves plugin;

	@Getter
	private boolean remove = false;

	@Getter
	private Entity mannequin;

	private ItemDisplay glowingHeadDisplay;
	private volatile boolean modelDestroyedByDamage;
	private volatile boolean glowingHeadDestroyedByDamage;

	private boolean chunkLoaded = false;

	/** Invalidates delayed block tasks after recreation or removal. */
	private long markerGeneration;

	/** Prevents duplicate claim clicks while recovery/claim work is queued. */
	private volatile boolean claiming;
	private volatile long claimApprovedGeneration = -1L;

	/**
	 * Constructor.
	 *
	 * @param plugin       Plugin instance
	 * @param gravesConfig Stored grave config
	 */
	public Grave(BetterGraves plugin, GravesConfig gravesConfig) {
		this.plugin = plugin;
		this.gravesConfig = gravesConfig;
		this.remove = gravesConfig.isDestroyed();
	}

	/**
	 * Sets metadata for quick lookup.
	 *
	 * @param block Block
	 */
	public void loadBlockMeta(Block block) {
		MiscUtils.getInstance().setBlockMeta(block, "Grave", this);
	}

	/**
	 * Calls a Bukkit event on the main thread. If called off-thread, it schedules
	 * the call for next tick.
	 *
	 * @param event Event
	 */
	private void callEventSync(final Event event) {
		if (event == null) {
			return;
		}
		if (Bukkit.isPrimaryThread() || plugin.getBukkitScheduler().isOwnedByCurrentRegion(gravesConfig.getLocation())) {
			Bukkit.getPluginManager().callEvent(event);
			return;
		}
		plugin.getBukkitScheduler().runTask(plugin, () -> Bukkit.getPluginManager().callEvent(event), gravesConfig.getLocation());
	}

	/**
	 * Loads the chunk for this grave and releases it later.
	 *
	 * @param task If true, run chunk load in a scheduled task
	 */
	public void loadChunk(boolean task) {
		if (task) {
			plugin.getBukkitScheduler().runTask(plugin, new Runnable() {

				@Override
				public void run() {
					Block block = gravesConfig.getLocation().getBlock();
					if (!block.getChunk().isForceLoaded()) {
						block.getChunk().setForceLoaded(true);
						block.getChunk().load(false);
						chunkLoaded = true;
						unLoadChunk();
					}
				}
			}, gravesConfig.getLocation());
		} else {
			Block block = gravesConfig.getLocation().getBlock();
			if (!block.getChunk().isForceLoaded()) {
				block.getChunk().setForceLoaded(true);
				block.getChunk().load(false);
				chunkLoaded = true;
				unLoadChunk();
			}
		}
	}

	private void unLoadChunk() {
		plugin.getBukkitScheduler().runTaskLater(plugin, new Runnable() {

			@Override
			public void run() {
				if (chunkLoaded) {
					Block block = gravesConfig.getLocation().getBlock();
					block.getChunk().setForceLoaded(false);
					chunkLoaded = false;
				}
			}
		}, 20 * 6, gravesConfig.getLocation());
	}

	/**
	 * Gets the display type stored on this grave, falling back to global config if
	 * missing/invalid.
	 *
	 * @return Grave display type
	 */
	private GraveDisplayType getStoredDisplayTypeOrDefault() {
		try {
			String raw = gravesConfig.getGraveDisplayType();
			if (raw != null && !raw.trim().isEmpty()) {
				return GraveDisplayType.valueOf(raw.trim().toUpperCase());
			}
		} catch (Exception ignored) {
			// fall back below
		}
		return plugin.getConfigFile().getGraveDisplayTypeEnum();
	}

	/**
	 * Stores the display type on the grave config for persistence.
	 *
	 * @param type Type to store
	 */
	private void storeDisplayType(GraveDisplayType type) {
		if (type == null) {
			return;
		}
		try {
			gravesConfig.setGraveDisplayType(type.name());
		} catch (Exception ignored) {
			// best-effort
		}
	}

	/**
	 * Creates the grave marker in the world based on the stored display type.
	 */
	public void createGrave() {
		createGrave(false);
	}

	private void createGrave(final boolean recoveryOnly) {
		final Grave grave = this;
		final long generation = ++markerGeneration;

		final GraveDisplayType typeToUse = getStoredDisplayTypeOrDefault();
		storeDisplayType(typeToUse);

		switch (typeToUse) {
		case CHEST:
			plugin.getBukkitScheduler().runTask(plugin, new Runnable() {

				@Override
				public void run() {
					if (!isCurrentMarkerGeneration(generation) || remove || gravesConfig.isDestroyed()
								|| (recoveryOnly && !isReplaceableMarkerBlock())
								|| (!isExpectedMarkerMaterial(gravesConfig.getLocation().getBlock().getType()) && !isReplaceableMarkerBlock())) {
						return;
					}
					loadChunk(false);

					Block block = grave.getGravesConfig().getLocation().getBlock();
					block.setType(Material.CHEST, false);

					// Fake chest only: cosmetic name, do not store items in chest inventory
					if (block.getState() instanceof Chest) {
						Chest chest = (Chest) block.getState();
						String name = "&3" + grave.getGravesConfig().getPlayerName() + "'s Grave";
						chest.setCustomName(MessageAPI.colorize(name));
						chest.update(true);
					}

					loadBlockMeta(block);
				}
			}, gravesConfig.getLocation());
			break;

		case DISPLAY_ENTITY:
			plugin.getBukkitScheduler().runTask(plugin, new Runnable() {

				@Override
				public void run() {
					if (!isCurrentMarkerGeneration(generation) || remove || gravesConfig.isDestroyed()
								|| (recoveryOnly && !isReplaceableMarkerBlock())
								|| (!isExpectedMarkerMaterial(gravesConfig.getLocation().getBlock().getType()) && !isReplaceableMarkerBlock())) {
						return;
					}
					loadChunk(false);

					Block block = grave.getGravesConfig().getLocation().getBlock();

					if (plugin.getConfigFile().isDisplayEntityShowPlayerModel()) {
						try {
							mannequin = plugin.getGraveDisplayEntityHandler().createModelEntity(grave);
							getGravesConfig().setDisplayUUID(mannequin.getUniqueId());
						} catch (RuntimeException error) {
							plugin.getLogger().warning("Could not create the player mannequin for grave "
									+ gravesConfig.getPlayerName() + ": " + error.getMessage());
						}
					}

					block.setType(Material.BARRIER, false);
					loadBlockMeta(block);
				}
			}, gravesConfig.getLocation());
			break;

		case PLAYER_HEAD:
		default:
			plugin.getBukkitScheduler().runTask(plugin, new Runnable() {

				@Override
				public void run() {
					if (!isCurrentMarkerGeneration(generation) || remove || gravesConfig.isDestroyed()
								|| (recoveryOnly && !isReplaceableMarkerBlock())
								|| (!isExpectedMarkerMaterial(gravesConfig.getLocation().getBlock().getType()) && !isReplaceableMarkerBlock())) {
						return;
					}
					loadChunk(false);

					Block block = grave.getGravesConfig().getLocation().getBlock();
					block.setType(Material.PLAYER_HEAD, false);
					if (block.getState() instanceof Skull) {
						Skull skull = (Skull) block.getState();
						skull.setOwningPlayer(Bukkit.getOfflinePlayer(getGravesConfig().getUuid()));
						skull.update();
					}
					loadBlockMeta(block);
				}
			}, gravesConfig.getLocation());
			break;
		}
	}

	private boolean isCurrentMarkerGeneration(long generation) {
		return markerGeneration == generation;
	}

	/**
	 * Checks ownership.
	 *
	 * @param player Player
	 * @return True if owner
	 */
	public boolean isOwner(Player player) {
		return gravesConfig.getUuid().equals(player.getUniqueId());
	}

	/**
	 * Click message handler.
	 *
	 * @param player Player
	 */
	public void onClick(Player player) {
		HashMap<String, String> placeholders = new HashMap<String, String>();
		placeholders.put("player", gravesConfig.getPlayerName());
		placeholders.put("time", "" + new Date(gravesConfig.getTime()));
		placeholders.put("reason", gravesConfig.getDeathMessage());
		player.sendMessage(MessageAPI.colorize(
				PlaceholderUtils.replacePlaceHolder(plugin.getConfigFile().getFormatClickMessage(), placeholders)));
	}

	/**
	 * Removes nearby hologram entities associated with the grave.
	 */
	public void removeHologramsAround() {
		try {
			Location center = gravesConfig.getLocation().getBlock().getLocation().clone().add(0.5, 0, 0.5);
			for (Entity entity : center.getWorld().getNearbyEntities(center, 1.0, 3.5, 1.0)) {
				Location entityLocation = entity.getLocation();
				if (Math.abs(entityLocation.getX() - center.getX()) <= 0.2
						&& Math.abs(entityLocation.getZ() - center.getZ()) <= 0.2
						&& entity.getPersistentDataContainer().has(plugin.getKey(), PersistentDataType.INTEGER)) {
					entity.remove();
				}
			}
		} catch (Exception error) {
			plugin.debug(error);
		}
	}

	/**
	 * Creates the hologram lines above the grave.
	 */
	public void createHologram() {
		Location hologramLocation = gravesConfig.getLocation().getBlock().getLocation().clone().add(.5, 0, .5);

		HashMap<String, String> placeholders = new HashMap<String, String>();
		placeholders.put("player", gravesConfig.getPlayerName());
		placeholders.put("time", "" + new Date(gravesConfig.getTime()));
		placeholders.put("reason", gravesConfig.getDeathMessage());

		if (topHologram != null) {
			topHologram.kill();
		}
		topHologram = new Hologram(hologramLocation.add(0, 1.5, 0),
				PlaceholderUtils.replacePlaceHolder(plugin.getConfigFile().getFormatGraveTop(), placeholders), true,
				false, plugin.getKey(), plugin.getConfigFile().getGlowingEffectColor(),
				plugin.getConfigFile().getGlowingEffectBlockBrightness(), plugin.getConfigFile().getGlowingEffectSkyBrightness(),
				plugin.getConfigFile().getGlowingEffectViewRange());

		if (middleHologram != null) {
			middleHologram.kill();
		}
		middleHologram = new Hologram(hologramLocation.subtract(0, .25, 0),
				PlaceholderUtils.replacePlaceHolder(plugin.getConfigFile().getFormatGraveMiddle(), placeholders), true,
				false, plugin.getKey(), plugin.getConfigFile().getGlowingEffectColor(),
				plugin.getConfigFile().getGlowingEffectBlockBrightness(), plugin.getConfigFile().getGlowingEffectSkyBrightness(),
				plugin.getConfigFile().getGlowingEffectViewRange());

		if (bottomHologram != null) {
			bottomHologram.kill();
		}
		bottomHologram = new Hologram(hologramLocation.subtract(0, .25, 0),
				PlaceholderUtils.replacePlaceHolder(plugin.getConfigFile().getFormatGraveBottom(), placeholders), true,
				false, plugin.getKey(), plugin.getConfigFile().getGlowingEffectColor(),
				plugin.getConfigFile().getGlowingEffectBlockBrightness(), plugin.getConfigFile().getGlowingEffectSkyBrightness(),
				plugin.getConfigFile().getGlowingEffectViewRange());

		checkGlowing();
	}

	/**
	 * Removes the hologram for this grave.
	 */
	public void removeHologram() {
		if (topHologram != null) {
			topHologram.kill();
			topHologram = null;
		}
		if (middleHologram != null) {
			middleHologram.kill();
			middleHologram = null;
		}
		if (bottomHologram != null) {
			bottomHologram.kill();
			bottomHologram = null;
		}
	}

	/**
	 * Checks if the grave marker is valid based on its stored display type.
	 *
	 * @return True if valid
	 */
	public boolean isValid() {
		return isExpectedMarkerMaterial(gravesConfig.getLocation().getBlock().getType());
	}

	private boolean isExpectedMarkerMaterial(Material material) {
		switch (getStoredDisplayTypeOrDefault()) {
		case CHEST:
			return material == Material.CHEST;
		case DISPLAY_ENTITY:
			return material == Material.BARRIER;
		case PLAYER_HEAD:
		default:
			return material == Material.PLAYER_HEAD;
		}
	}

	public String getGraveMessage() {
		Location loc = gravesConfig.getLocation();
		return "Location: " + loc.getWorld().getName() + " (" + loc.getBlockX() + "," + loc.getBlockY() + ","
				+ loc.getBlockZ() + ") Time of death: " + new Date(gravesConfig.getTime());
	}

	public boolean isOwner(String player) {
		return gravesConfig.getPlayerName().equalsIgnoreCase(player);
	}

	/**
	 * Removes the grave with a reason, firing {@link GraveRemoveEvent}.
	 *
	 * @param reason Removal reason
	 */
	public void removeGrave(final GraveRemoveReason reason) {
		removeGrave(reason, false);
	}

	private void removeGraveAfterClaimApproval(GraveRemoveReason reason) {
		if (claimApprovedGeneration != markerGeneration || remove || gravesConfig.isDestroyed()) return;
		claimApprovedGeneration = -1L;
		removeGrave(reason, true);
	}

	private void removeGrave(final GraveRemoveReason reason, boolean removalAlreadyApproved) {
		// Always handle remove on the grave's owning region.
		if (!Bukkit.isPrimaryThread() && !plugin.getBukkitScheduler().isOwnedByCurrentRegion(gravesConfig.getLocation())) {
			plugin.getBukkitScheduler().runTask(plugin, () -> removeGrave(reason, removalAlreadyApproved), gravesConfig.getLocation());
			return;
		}

		if (!removalAlreadyApproved) {
			GraveRemoveEvent removeEvent = new GraveRemoveEvent(this,
					reason == null ? GraveRemoveReason.MANUAL_REMOVE : reason);
			Bukkit.getPluginManager().callEvent(removeEvent);
			if (removeEvent.isCancelled()) return;
		}

		final long removalGeneration = ++markerGeneration;
		remove = true;

		gravesConfig.setDestroyed(true);
		gravesConfig.setDestroyedTime(System.currentTimeMillis());

		plugin.getBukkitScheduler().runTask(plugin, new Runnable() {

			@Override
			public void run() {
				removeHologram();
				// A delayed cleanup must not erase a grave restored or replaced after it
				// was queued.
				if (!isCurrentMarkerGeneration(removalGeneration) || !remove || !gravesConfig.isDestroyed()) {
					return;
				}

				removeDisplayEntities();

				Block block = gravesConfig.getLocation().getBlock();
				Object markerOwner = MiscUtils.getInstance().getBlockMeta(block, "Grave");
				if (markerOwner == Grave.this) {
					block.removeMetadata("Grave", plugin);
					// Only clear the block if it is still this grave's marker.
					if (isExpectedMarkerMaterial(block.getType())) {
						block.setType(Material.AIR);
					}
				}
			}
		}, gravesConfig.getLocation());

		removeTimer();
		plugin.removeGrave(this, reason == null ? GraveRemoveReason.MANUAL_REMOVE : reason);
	}

	/**
	 * Removes the grave using {@link GraveRemoveReason#MANUAL_REMOVE}.
	 */
	@Deprecated
	public void removeGrave() {
		removeGrave(GraveRemoveReason.MANUAL_REMOVE);
	}

	/**
	 * Schedule the grave expiration task using the shared scheduler.
	 *
	 * @param duration the configured grave lifetime
	 */
	private void schedule(ParsedDuration duration) {
		if (duration == null) {
			return;
		}

		if (expirationTask != null && !expirationTask.isDone()) {
			expirationTask.cancel(false);
		}

		final long durationMillis = duration.getMillis();
		long deathTime = gravesConfig.getTime();
		long expireTime = deathTime + durationMillis;
		long delay = expireTime - System.currentTimeMillis();

		if (delay <= 0) {
			removeGrave(GraveRemoveReason.EXPIRED);
			return;
		}

		expirationTask = plugin.getTimer().schedule(new Runnable() {

			@Override
			public void run() {
				long currentExpireTime = gravesConfig.getTime() + durationMillis;
				if (currentExpireTime < System.currentTimeMillis()) {
					removeGrave(GraveRemoveReason.EXPIRED);
				}
			}
		}, delay + 500L, TimeUnit.MILLISECONDS);
	}

	/** Checks the configured grave lifetime using an explicit duration value. */
	public void checkTimeLimit(String timeLimitRaw) {
		if (timeLimitRaw == null || timeLimitRaw.trim().isEmpty()) {
			return;
		}

		try {
			checkTimeLimit(ParsedDuration.parse(timeLimitRaw.trim()));
		} catch (IllegalArgumentException | ArithmeticException error) {
			plugin.debug("Invalid grave time limit duration: " + timeLimitRaw);
		}
	}

	/**
	 * Checks the configured grave time limit using a parsed duration and removes or
	 * schedules the grave.
	 *
	 * @param timeLimit the parsed duration
	 */
	public void checkTimeLimit(ParsedDuration timeLimit) {
		if (timeLimit == null) {
			return;
		}

		long durationMillis = timeLimit.getMillis();
		if (durationMillis <= 0) {
			return;
		}

		long deathTime = gravesConfig.getTime();
		long expireTime = deathTime + durationMillis;

		if (expireTime < System.currentTimeMillis()) {
			removeGrave(GraveRemoveReason.EXPIRED);
		} else {
			schedule(timeLimit);
		}
	}

	private ItemBuilder getGUIIcon() {
		// Respect the global opt-out from player profiles in recovery menus too.
		if (plugin.getConfigFile().getGraveDisplayTypeEnum() == GraveDisplayType.CHEST) {
			return new ItemBuilder(Material.CHEST);
		}
		return new ItemBuilder(Material.PLAYER_HEAD)
				.setSkullOwner(Bukkit.getOfflinePlayer(gravesConfig.getUuid()));
	}

	/**
	 * Repair an active grave whose cosmetic block was lost to fluids or physics.
	 * Never overwrite a replacement solid block or resurrect a broken record.
	 *
	 * @return whether the marker is present or repair was scheduled
	 */
	public MarkerRecoveryStatus inspectAndRecoverMarker() {
		if (remove || gravesConfig.isDestroyed()) {
			return MarkerRecoveryStatus.INACTIVE;
		}
		if (isValid()) {
			return MarkerRecoveryStatus.PRESENT;
		}
		if (isReplaceableMarkerBlock()) {
			createGrave(true);
			return MarkerRecoveryStatus.REPAIR_SCHEDULED;
		}
		return MarkerRecoveryStatus.BLOCKED;
	}

	private boolean isReplaceableMarkerBlock() {
		Material material = gravesConfig.getLocation().getBlock().getType();
		return material == Material.AIR || material == Material.CAVE_AIR || material == Material.VOID_AIR
				|| material == Material.WATER || material == Material.LAVA;
	}

	public BInventoryButton getGUIItem() {
		Location loc = gravesConfig.getLocation();
		BInventoryButton b = new BInventoryButton(
				getGUIIcon()
						.setName("&3&l" + gravesConfig.getPlayerName())
						.addLoreLine("&3" + "Location: " + loc.getWorld().getName() + " (" + loc.getBlockX() + ","
								+ loc.getBlockY() + "," + loc.getBlockZ() + ")")
						.addLoreLine("&3" + "Time of death: " + new Date(gravesConfig.getTime()))
						.addLoreLine("&b" + "Click to Teleport").addLoreLine("&4Shift right click to remove")
						.addLoreLine("&cShift left click to view items")) {

			@Override
			public void onClick(ClickEvent clickEvent) {
				Grave grave = (Grave) getData("grave");
				if (clickEvent.getClick().equals(ClickType.SHIFT_RIGHT)) {
					grave.removeGrave(GraveRemoveReason.MANUAL_REMOVE);
					clickEvent.getWhoClicked().sendMessage(MessageAPI.colorize("&cGrave removed"));
				} else if (clickEvent.getClick().equals(ClickType.SHIFT_LEFT)) {
					openGUIWithItems(clickEvent.getPlayer());
				} else {
					Location destination = grave.getGravesConfig().getLocation().clone().add(0, 1, 0);
					Player player = clickEvent.getPlayer();
					if (player != null) plugin.getBukkitScheduler().teleportAsync(player,destination);
				}
			}
		};
		b.addData("grave", this);
		return b;
	}

	public BInventoryButton getGUIItemBroken() {
		Location loc = gravesConfig.getLocation();
		BInventoryButton b = new BInventoryButton(
				getGUIIcon()
						.setName("&3&l" + gravesConfig.getPlayerName())
						.addLoreLine("&3" + "Location: " + loc.getWorld().getName() + " (" + loc.getBlockX() + ","
								+ loc.getBlockY() + "," + loc.getBlockZ() + ")")
						.addLoreLine("&3" + "Time of death: " + new Date(gravesConfig.getTime()))
						.addLoreLine("&b" + "Click to Teleport").addLoreLine("&4Shift right click to create")
						.addLoreLine("&cShift left click to view items")
						.addLoreLine("&aTime of removal: " + new Date(gravesConfig.getDestroyedTime()))) {

			@Override
			public void onClick(ClickEvent clickEvent) {
				Grave grave = (Grave) getData("grave");
				if (clickEvent.getClick().equals(ClickType.SHIFT_RIGHT)) {
					plugin.recreateBrokenGrave(grave);
					clickEvent.getWhoClicked().sendMessage(MessageAPI.colorize("&cGrave readded"));
				} else if (clickEvent.getClick().equals(ClickType.SHIFT_LEFT)) {
					openGUIWithItems(clickEvent.getPlayer());
				} else {
					Location destination = grave.getGravesConfig().getLocation().clone().add(0, 1, 0);
					Player player = clickEvent.getPlayer();
					if (player != null) plugin.getBukkitScheduler().teleportAsync(player,destination);
				}

			}
		};
		b.addData("grave", this);
		return b;
	}

	public String getAllGraveMessage() {
		Location loc = gravesConfig.getLocation();
		return "Player: " + gravesConfig.getPlayerName() + ", Location: " + loc.getWorld().getName() + " ("
				+ loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ() + ") Time of death: "
				+ new Date(gravesConfig.getTime());
	}

	public double getDistance(Player p) {
		if (p.getWorld().getUID().equals(gravesConfig.getLocation().getWorld().getUID())) {
			return gravesConfig.getLocation().distance(p.getLocation());
		}
		return -1;
	}

	public boolean isGrave(Block clicked) {
		Block currentBlock = gravesConfig.getLocation().getBlock();
		if (currentBlock.getLocation().getWorld().getUID().equals(clicked.getWorld().getUID())) {
			if (currentBlock.getX() == clicked.getX()) {
				if (currentBlock.getY() == clicked.getY()) {
					if (currentBlock.getZ() == clicked.getZ()) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/**
	 * For display entities, try to find the ItemDisplay and recreate it if missing.
	 * This prevents startup from marking graves as broken just because the entity
	 * is not discoverable on the first tick.
	 */
	public void checkBlockDisplayAndFixIfMissing() {
		if (getStoredDisplayTypeOrDefault() != GraveDisplayType.DISPLAY_ENTITY
				|| !gravesConfig.getLocation().getBlock().getType().equals(Material.BARRIER)) {
			return;
		}

		if (!plugin.getConfigFile().isDisplayEntityShowPlayerModel() || modelDestroyedByDamage) {
			plugin.getGraveDisplayEntityHandler().removeModelEntity(this);
			mannequin = null;
			gravesConfig.setDisplayUUID(null);
			return;
		}

		mannequin = plugin.getGraveDisplayEntityHandler().findModelEntity(this);
		if (mannequin == null) {
			try {
				mannequin = plugin.getGraveDisplayEntityHandler().createModelEntity(this);
				gravesConfig.setDisplayUUID(mannequin.getUniqueId());
			} catch (RuntimeException error) {
				plugin.getLogger().warning("Could not create the player mannequin for grave " + gravesConfig.getPlayerName()
						+ ": " + error.getMessage());
			}
		} else {
			gravesConfig.setDisplayUUID(mannequin.getUniqueId());
		}
	}

	private void removeDisplayEntities() {
		plugin.getGraveDisplayEntityHandler().removeModelEntity(this);
		mannequin = null;
		plugin.getGraveDisplayEntityHandler().removeGlowingHeadDisplay(this);
		glowingHeadDisplay = null;
		if (gravesConfig != null) {
			gravesConfig.setDisplayUUID(null);
			gravesConfig.setHeadDisplayUUID(null);
		}
	}

	public void giveCompass(Player p) {
		Location graveLocation = getGravesConfig().getLocation();
		if (graveLocation == null || graveLocation.getWorld() == null || p == null) {
			return;
		}

		Material compassType = plugin.getConfigFile().isUseRecoveryCompass()
				? Material.RECOVERY_COMPASS
				: Material.COMPASS;
		ItemStack compass = new ItemStack(compassType);
		if (!(compass.getItemMeta() instanceof CompassMeta meta)) {
			return;
		}

		meta.setLodestone(graveLocation.clone());
		meta.setLodestoneTracked(false);
		NamespacedKey key = COMPASS_KEY;
		meta.getPersistentDataContainer().set(key, PersistentDataType.LONG, getGravesConfig().getTime());

		java.util.Map<String, String> placeholders = new java.util.HashMap<>();
		placeholders.put("player", getGravesConfig().getPlayerName());
		placeholders.put("world", graveLocation.getWorld().getName());
		placeholders.put("x", Integer.toString(graveLocation.getBlockX()));
		placeholders.put("y", Integer.toString(graveLocation.getBlockY()));
		placeholders.put("z", Integer.toString(graveLocation.getBlockZ()));
		String name = PlaceholderUtils.replacePlaceHolder(plugin.getConfigFile().getRecoveryCompassName(), placeholders);
		String lore = PlaceholderUtils.replacePlaceHolder(plugin.getConfigFile().getRecoveryCompassLore(), placeholders);
		meta.setDisplayName(MessageAPI.colorize(name));
		meta.setLore(java.util.List.of(MessageAPI.colorize(lore)));

		if (plugin.getConfigFile().isRecoveryCompassEnchantedGlow()) {
			// Unbreaking has no gameplay effect on compasses; it supplies a recognizable glint.
			meta.addEnchant(Enchantment.UNBREAKING, 1, true);
			meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
		}

		compass.setItemMeta(meta);
		plugin.getBukkitScheduler().runTask(plugin, () -> {
			java.util.Map<Integer, ItemStack> overflow = p.getInventory().addItem(compass);
			for (ItemStack leftover : overflow.values()) {
				p.getWorld().dropItemNaturally(p.getLocation(), leftover);
			}
		}, p);
	}

	public void removeTimer() {
		if (expirationTask != null && !expirationTask.isDone()) {
			expirationTask.cancel(false);
		}
	}

	public boolean canPlayerBreak(Player player) {
		if (isOwner(player)) {
			return true;
		}
		return player.hasPermission("BetterGraves.BreakOtherGraves");
	}

	public boolean canNonOwnerClaim() {
		long claimDelay = plugin.getConfigFile().getBreakOtherGravesTimeBeforeBreakable().getMillis();

		if (claimDelay <= 0) {
			return true;
		}
		long graveTime = getGravesConfig().getTime();

		return System.currentTimeMillis() >= graveTime + claimDelay;
	}

	public String getTimeUntilNonOwnerClaimFormatted() {
		long claimDelay = plugin.getConfigFile().getBreakOtherGravesTimeBeforeBreakable().getMillis();

		if (claimDelay <= 0) {
			return "Ready";
		}

		long graveTime = getGravesConfig().getTime();
		long remaining = (graveTime + claimDelay) - System.currentTimeMillis();

		if (remaining <= 0) {
			return "Ready";
		}

		return formatDuration(remaining);
	}

	private String formatDuration(long millis) {
		long seconds = millis / 1000;

		long days = seconds / 86400;
		seconds %= 86400;

		long hours = seconds / 3600;
		seconds %= 3600;

		long minutes = seconds / 60;
		seconds %= 60;

		StringBuilder sb = new StringBuilder();

		if (days > 0)
			sb.append(days).append("d ");
		if (hours > 0)
			sb.append(hours).append("h ");
		if (minutes > 0)
			sb.append(minutes).append("m ");
		if (seconds > 0 || sb.length() == 0)
			sb.append(seconds).append("s");

		return sb.toString().trim();
	}

	public void faceDisplayModel(Location viewerLocation) {
		if (viewerLocation == null || gravesConfig.getLocation() == null) return;
		Location graveLocation = gravesConfig.getLocation();
		Location viewerSnapshot = viewerLocation.clone();
		plugin.getBukkitScheduler().runTask(plugin,
				() -> plugin.getGraveDisplayEntityHandler().faceModelTo(this, viewerSnapshot), graveLocation);
	}

	public void checkGlowing() {
		if (remove || gravesConfig.isDestroyed() || !plugin.getConfigFile().isGlowingEffectNearGrave() || !isValid()
				|| gravesConfig.getUuid() == null || gravesConfig.getLocation() == null
				|| gravesConfig.getLocation().getWorld() == null) {
			updateGlowingMarker(false, null);
			return;
		}

		Player owner = plugin.getBukkitScheduler().getPlayer(gravesConfig.getUuid());
		if (owner == null) {
			updateGlowingMarker(false, null);
			return;
		}

		Location graveLocation = gravesConfig.getLocation();
		UUID graveWorldId = graveLocation.getWorld().getUID();
		double x = graveLocation.getX(), y = graveLocation.getY(), z = graveLocation.getZ();
		int distance = Math.max(0, plugin.getConfigFile().getGlowingEffectDistance());
		plugin.getBukkitScheduler().runTask(plugin, () -> {
			Location ownerLocation = owner.getLocation().clone();
			double dx = ownerLocation.getX() - x, dy = ownerLocation.getY() - y, dz = ownerLocation.getZ() - z;
			boolean near = owner.isOnline() && ownerLocation.getWorld().getUID().equals(graveWorldId)
					&& dx * dx + dy * dy + dz * dz <= (double) distance * distance;
			plugin.getBukkitScheduler().runTask(plugin, () -> updateGlowingMarker(near, ownerLocation), graveLocation);
		}, owner);
	}

	private void updateGlowingMarker(boolean nearOwner, Location ownerLocation) {
		var config = plugin.getConfigFile();
		Color glowColor = config.getGlowingEffectColor();
		boolean showTextGlow = nearOwner && config.isGlowingEffectText();
		if (topHologram != null) topHologram.glow(showTextGlow, glowColor);
		if (middleHologram != null) middleHologram.glow(showTextGlow, glowColor);
		if (bottomHologram != null) bottomHologram.glow(showTextGlow, glowColor);

		boolean showHeadGlow = nearOwner && config.isGlowingEffectHead();
		boolean modelHandlesGlow = plugin.getGraveDisplayEntityHandler().updateModelGlow(this, showHeadGlow,
				glowColor, nearOwner ? ownerLocation : null);
		if (modelHandlesGlow || !showHeadGlow || glowingHeadDestroyedByDamage) {
			removeGlowingHeadDisplay();
			return;
		}
		if (glowingHeadDisplay == null || glowingHeadDisplay.isDead()) {
			glowingHeadDisplay = plugin.getGraveDisplayEntityHandler().findGlowingHeadDisplay(this);
		}
		if (glowingHeadDisplay == null) {
			glowingHeadDisplay = plugin.getGraveDisplayEntityHandler().createGlowingHeadDisplay(this);
			gravesConfig.setHeadDisplayUUID(glowingHeadDisplay.getUniqueId());
		}
		plugin.getGraveDisplayEntityHandler().refreshGlowingHeadDisplay(glowingHeadDisplay);
		glowingHeadDisplay.setGlowing(true);
	}

	private void removeGlowingHeadDisplay() {
		plugin.getGraveDisplayEntityHandler().removeGlowingHeadDisplay(this);
		glowingHeadDisplay = null;
		gravesConfig.setHeadDisplayUUID(null);
	}

	public void markDisplayDestroyedByDamage(Entity entity) {
		if (entity == null || gravesConfig == null) return;
		if (entity.getUniqueId().equals(gravesConfig.getDisplayUUID())) {
			modelDestroyedByDamage = true;
			mannequin = null;
			gravesConfig.setDisplayUUID(null);
		}
		if (entity.getUniqueId().equals(gravesConfig.getHeadDisplayUUID())) {
			glowingHeadDestroyedByDamage = true;
			glowingHeadDisplay = null;
			gravesConfig.setHeadDisplayUUID(null);
		}
	}

	public boolean canRecreateMarker() {
		Material material = gravesConfig.getLocation().getBlock().getType();
		return isExpectedMarkerMaterial(material) || isReplaceableMarkerBlock();
	}

	public void createBrokenGrave() {
		remove = false;
		modelDestroyedByDamage = false;
		glowingHeadDestroyedByDamage = false;
		gravesConfig.setDisplayUUID(null);
		gravesConfig.setHeadDisplayUUID(null);
		lastClick = 0;
		gravesConfig.setDestroyed(false);
		gravesConfig.setDestroyedTime(0);
		createGrave();
		plugin.getBukkitScheduler().runTask(plugin, this::createHologram, gravesConfig.getLocation());
	}

	public void dropItemsOnGround(Player p) {
		Location loc = getGravesConfig().getLocation();
		ArrayList<ItemStack> items = new ArrayList<ItemStack>(getGravesConfig().getItems().values());
		int chance = plugin.getConfigFile().getPercentageDrops();
		final ArrayList<ItemStack> itemsToDrop = new ArrayList<ItemStack>();
		for (ItemStack item : items) {
			if (item != null && !item.getType().equals(Material.AIR)) {
				if (chance == 100 || ThreadLocalRandom.current().nextInt(100) < chance) {
					itemsToDrop.add(item);
				}
			}
		}
		plugin.getBukkitScheduler().runTask(plugin, new Runnable() {

			@Override
			public void run() {
				for (ItemStack item : itemsToDrop) {
					if (item != null && !item.getType().equals(Material.AIR)) {
						loc.getWorld().dropItem(loc, item);
					}
				}
			}
		}, loc);
	}

	public void openGUIWithItems(Player p) {
		BInventory inv = new BInventory("Grave Items");
		for (Entry<Integer, ItemStack> entry : getGravesConfig().getItems().entrySet()) {
			switch (entry.getKey().intValue()) {
			case -1:
				inv.addButton(36, new BInventoryButton(entry.getValue()) {

					@Override
					public void onClick(ClickEvent clickEvent) {
						// view only
					}
				});
				break;
			case -2:
				inv.addButton(37, new BInventoryButton(entry.getValue()) {

					@Override
					public void onClick(ClickEvent clickEvent) {
						// view only
					}
				});
				break;
			case -3:
				inv.addButton(38, new BInventoryButton(entry.getValue()) {

					@Override
					public void onClick(ClickEvent clickEvent) {
						// view only
					}
				});
				break;
			case -4:
				inv.addButton(39, new BInventoryButton(entry.getValue()) {

					@Override
					public void onClick(ClickEvent clickEvent) {
						// view only
					}
				});
				break;
			case -5:
				inv.addButton(44, new BInventoryButton(entry.getValue()) {

					@Override
					public void onClick(ClickEvent clickEvent) {
						// view only
					}
				});
				break;
			default:
				int num = entry.getKey().intValue();
				if (num < 9) {
					num = 27 + num;
				} else {
					num = num - 9;
				}

				inv.addButton(num, new BInventoryButton(entry.getValue()) {

					@Override
					public void onClick(ClickEvent clickEvent) {
						// view only
					}
				});
				break;
			}
		}

		inv.addButton(53,
				new BInventoryButton(new ItemBuilder("OAK_SIGN").setName(getGravesConfig().getPlayerName())
						.addLoreLine("&cDeath: " + getGravesConfig().getDeathMessage())
						.addLoreLine("&cTime: " + getGravesConfig().getTime())
						.addLoreLine("&cEXP: " + getGravesConfig().getExp())) {

					@Override
					public void onClick(ClickEvent clickEvent) {
						// info only
					}
				});

		inv.openInventory(p);
	}

	public void claim(final Player player) {
		if (player == null || claiming || remove || gravesConfig.isDestroyed()) return;
		claiming = true;
		plugin.getBukkitScheduler().runTask(plugin, () -> claimOnPlayerRegion(player), player);
	}

	private void claimOnPlayerRegion(Player player) {
		if (remove || gravesConfig.isDestroyed() || !player.isOnline()) { claiming = false; return; }
		GraveClaimEvent claimEvent = new GraveClaimEvent(this, player, isOwner(player));
		Bukkit.getPluginManager().callEvent(claimEvent);
		if (claimEvent.isCancelled()) { claiming = false; return; }
		plugin.getBukkitScheduler().runTask(plugin, () -> approveClaimOnGraveRegion(player), gravesConfig.getLocation());
	}

	private void approveClaimOnGraveRegion(Player player) {
		if (remove || gravesConfig.isDestroyed()) { resetClaimOnPlayer(player); return; }
		GraveRemoveEvent removeEvent = new GraveRemoveEvent(this, GraveRemoveReason.CLAIMED);
		Bukkit.getPluginManager().callEvent(removeEvent);
		if (removeEvent.isCancelled()) { resetClaimOnPlayer(player); return; }
		claimApprovedGeneration = markerGeneration;
		plugin.getBukkitScheduler().runTask(plugin, () -> deliverClaimOnPlayerRegion(player), player);
	}

	private void resetClaimOnPlayer(Player player) {
		plugin.getBukkitScheduler().runTask(plugin, () -> claiming = false, player);
	}

	private void deliverClaimOnPlayerRegion(Player player) {
		if (!player.isOnline() || remove || gravesConfig.isDestroyed() || claimApprovedGeneration != markerGeneration) {
			claiming = false;
			return;
		}

		player.giveExp(Math.max(0, gravesConfig.getExp()));
		int chance = Math.max(0, Math.min(100, plugin.getConfigFile().getPercentageDrops()));
		PlayerInventory inventory = player.getInventory();
		ArrayList<ItemStack> leftovers = new ArrayList<>();
		boolean misplaced = false;
		for (Entry<Integer, ItemStack> entry : new HashMap<>(gravesConfig.getItems()).entrySet()) {
			ItemStack stored = entry.getValue();
			if (stored == null || stored.getType().isAir() || (chance != 100 && ThreadLocalRandom.current().nextInt(100) >= chance)) continue;
			ItemStack stack = stored.clone();
			int slot = entry.getKey();
			if (slot >= 0 && slot < inventory.getSize()) {
				ItemStack current = inventory.getItem(slot);
				if (current == null || current.getType().isAir()) inventory.setItem(slot, stack);
				else { misplaced = true; leftovers.add(stack); }
				continue;
			}
			ItemStack equipped = switch (slot) { case -1 -> inventory.getHelmet(); case -2 -> inventory.getChestplate(); case -3 -> inventory.getLeggings(); case -4 -> inventory.getBoots(); case -5 -> inventory.getItemInOffHand(); default -> stack; };
			if (equipped == null || equipped.getType().isAir()) {
				switch (slot) { case -1 -> inventory.setHelmet(stack); case -2 -> inventory.setChestplate(stack); case -3 -> inventory.setLeggings(stack); case -4 -> inventory.setBoots(stack); case -5 -> inventory.setItemInOffHand(stack); default -> { misplaced = true; leftovers.add(stack); } }
			} else { misplaced = true; leftovers.add(stack); }
		}
		if (!leftovers.isEmpty()) for (ItemStack overflow : inventory.addItem(leftovers.toArray(new ItemStack[0])).values()) player.getWorld().dropItemNaturally(player.getLocation(), overflow);
		removeCompass();
		if (isOwner(player)) player.sendMessage(MessageAPI.colorize(plugin.getConfigFile().getFormatGraveBroke()));
		if (misplaced) player.sendMessage(MessageAPI.colorize(plugin.getConfigFile().getFormatItemsNotInGrave()));
		plugin.getBukkitScheduler().runTask(plugin, () -> removeGraveAfterClaimApproval(GraveRemoveReason.CLAIMED), gravesConfig.getLocation());
	}

	public void removeCompass() {
		Player owner = plugin.getBukkitScheduler().getPlayer(gravesConfig.getUuid());
		if (owner == null) return;
		plugin.getBukkitScheduler().runTask(plugin, () -> {
			NamespacedKey compassKey = COMPASS_KEY;
			for (ItemStack item : owner.getInventory().getContents()) {
				if (item == null || (item.getType() != Material.COMPASS && item.getType() != Material.RECOVERY_COMPASS) || !item.hasItemMeta()) continue;
				if (!(item.getItemMeta() instanceof CompassMeta meta)) continue;
				Long id = meta.getPersistentDataContainer().get(compassKey, PersistentDataType.LONG);
				if (id != null && id.longValue() == gravesConfig.getTime()) owner.getInventory().remove(item);
			}
		}, owner);
	}

	public void checkBlockDisplay() {
		checkBlockDisplayAndFixIfMissing();
	}

}
