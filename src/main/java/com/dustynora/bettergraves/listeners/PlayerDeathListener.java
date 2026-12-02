package com.dustynora.bettergraves.listeners;

import java.util.HashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;


import com.dustynora.bettergraves.BetterGraves;
import com.dustynora.bettergraves.events.GraveRemoveReason;
import com.dustynora.bettergraves.graves.Grave;
import com.dustynora.bettergraves.nbt.NBTRule;
import com.dustynora.bettergraves.storage.GravesConfig;
import com.dustynora.bettergraves.util.MessageAPI;
import com.dustynora.bettergraves.util.RecoveryCompassPolicy;
import com.dustynora.bettergraves.util.DeathNoticeVisibility;

public class PlayerDeathListener implements Listener {
	private static final int MAX_COMPASS_LOOKUP_RETRIES = 20;
	private BetterGraves plugin;

	/**
	 * Instantiates a new player interact.
	 *
	 * @param plugin the plugin
	 */
	public PlayerDeathListener(BetterGraves plugin) {
		this.plugin = plugin;
	}

	private final Map<UUID, HashMap<Integer, ItemStack>> deathItems = new ConcurrentHashMap<>();
	private final Map<UUID, PendingDeath> pendingDeaths = new ConcurrentHashMap<>();

	private static final class PendingDeath {
		private final long requestedAtMillis = System.currentTimeMillis();
		private volatile Grave grave;
	}

	@EventHandler(priority = EventPriority.HIGHEST)
	public void onPlayerDeath(PlayerDeathEvent event) {
		final Location deathLocation = event.getEntity().getLocation();
		if (plugin.getConfigFile().getDisabledWorlds().contains(deathLocation.getWorld().getName())) {
			plugin.debug("Graves in " + deathLocation.getWorld().getName() + " are disabled");
			return;
		}

		if (event.getEntity().hasMetadata("NPC")) {
			plugin.getLogger().info("Not creating grave for NPC");
			return;
		}

		if (!event.getEntity().hasPermission("BetterGraves.AllowGrave")) {
			plugin.getLogger().info("Not creating grave for " + event.getEntity().getName() + ", no permission");
			return;
		}

		if (event.getKeepInventory()) {
			plugin.getLogger().info("Inventory was not dropped, not making grave");
			return;
		}

		if (plugin.getPvpManager() != null) {
			if (!plugin.getPvpManager().canHaveGrave(event.getEntity())) {
				plugin.getLogger().info("Can't create grave, player was in combat");
				return;
			}
		}

		if (isInventoryEmpty(event.getEntity().getInventory())) {
			if (!plugin.getConfigFile().isCreateGraveForEmptyInventories()) {
				plugin.getLogger().info("Not creating grave, player has an empty inventory");
				return;
			}
		}

		final Player entity = event.getEntity();
		if (plugin.numberOfGraves(entity.getUniqueId()) >= plugin.getConfigFile().getGraveLimit()) {
			Grave oldest = plugin.getOldestGrave(entity.getUniqueId());
			if (oldest != null) {
				if (plugin.getConfigFile().isDropItemsOnGraveRemoval()) {
					oldest.dropItemsOnGround(entity);
				}
				oldest.removeGrave(GraveRemoveReason.LIMIT_REACHED);
				entity.sendMessage(MessageAPI.colorize(plugin.getConfigFile().getFormatGraveLimitBreak()));
			}
		}

		Location emptyBlock = null;
		if (deathLocation.getBlock().isEmpty() && deathLocation.getBlockY() > deathLocation.getWorld().getMinHeight()
				&& deathLocation.getBlockY() < deathLocation.getWorld().getMaxHeight()) {
			emptyBlock = deathLocation;
		} else {
			emptyBlock = getAirBlock(deathLocation);
		}

		if (emptyBlock == null) {
			plugin.getLogger().info("Failed to find air block, can't make grave");
			return;
		}

		PlayerInventory inv = event.getEntity().getInventory();

		// Important improvement: Define the placeholder map here and use it inside
		// processItem
		// This ensures that placeholders are correctly replaced for Lore rules each
		// time an item is processed
		final HashMap<String, String> playerPlaceholders = new HashMap<>();
		playerPlaceholders.put("player", entity.getName());
		playerPlaceholders.put("displayname", entity.getDisplayName());
		// Add any other player-related placeholders you might need here

		final String deathMessage = event.getDeathMessage();
		if (plugin.getConfigFile().isKeepAllExp()) {
			event.setDroppedExp(getTotalExperience(event.getEntity()));
		}
		final int droppedExp = event.getDroppedExp();
		event.setDroppedExp(0); // Clear Bukkit's default dropped experience
		event.getDrops().clear(); // Clear Bukkit's default dropped items

		// Store items that will go into the grave and items that will be kept
		HashMap<Integer, ItemStack> itemsWithSlot = new HashMap<Integer, ItemStack>(); // Items to be placed in the
																						// grave
		HashMap<Integer, ItemStack> keepItems = new HashMap<Integer, ItemStack>(); // Items to be kept in the player's
																					// inventory

		BiConsumer<Integer, ItemStack> processItem = (idx, item) -> {
			if (item != null && !item.getType().isAir()) { // Ensure item exists and is not air
				// plugin.getLogger().info("Processing item: " + item.getType().name() + " at
				// slot " + idx); // Debug log

				// --- Priority 1: Ignore NBT Rules ---
				if (plugin.getNbtConfigManager() != null
						&& doesItemMatchAnyRule(item, plugin.getNbtConfigManager().getIgnoreNbtRules())) {
					// plugin.getLogger().info(" Item " + item.getType().name() + " matched an
					// 'ignore' NBT rule. Skipping further processing.");
					return; // Return immediately; another plugin owns this item
				}

				// --- Priority 2: Slimefun Soulbound Items ---
				if (plugin.getSlimefun() != null && plugin.getSlimefun().isSoulBoundItem(item)) {
					// plugin.getLogger().info(" Item " + item.getType().name() + " is Slimefun
					// Soulbound. Allowing Slimefun to handle.");
					return; // Assume Slimefun will handle and keep these items itself, so we don't
							// interfere
				}

				// --- Priority 3: Lore Matching Rules ---
				// Here, playerPlaceholders will be used to replace placeholders in the
				// keepItemsWithLore config
				final String loreToMatch = com.dustynora.bettergraves.util.PlaceholderUtils
						.replacePlaceHolder(plugin.getConfigFile().getKeepItemsWithLore(), playerPlaceholders);
				if (keepItemsWithMatchingLore(item, loreToMatch)) {
					keepItems.put(idx, item.clone());
					// plugin.getLogger().info(" Item " + item.getType().name() + " kept due to
					// matching lore: '" + loreToMatch + "'");
					return;
				}

				// --- Priority 4: Keep NBT Rules ---
				if (plugin.getNbtConfigManager() != null
						&& doesItemMatchAnyRule(item, plugin.getNbtConfigManager().getKeepNbtRules())) {
					keepItems.put(idx, item.clone());
					// plugin.getLogger().info(" Item " + item.getType().name() + " kept due to
					// matching NBT 'keep' rule.");
					return;
				}

				// --- Priority 5: Grave NBT Rules ---
				if (plugin.getNbtConfigManager() != null
						&& doesItemMatchAnyRule(item, plugin.getNbtConfigManager().getGraveNbtRules())) {
					itemsWithSlot.put(idx, item.clone());
					// plugin.getLogger().info(" Item " + item.getType().name() + " put in grave due
					// to matching NBT 'grave' rule.");
					return;
				}

				// --- Priority 6: Curse of Vanishing ---
				if (hasCurseOfVanishing(item)) {
					// plugin.getLogger().info(" Item " + item.getType().name() + " has Curse of
					// Vanishing and not kept by any rule, will be removed.");
					return; // The item will not be added to any list, thus being removed
				}

				// --- Priority 7: Default behavior (if none of the above rules match) ---
				itemsWithSlot.put(idx, item.clone());
				// plugin.getLogger().info(" Item " + item.getType().name() + " (default) put in
				// grave.");

			} else {
				// plugin.getLogger().info(" Slot " + idx + " is empty or air, skipping.");
			}
		};

		// Iterate through player inventory slots and process items
		for (int i = 0; i < 36; i++) { // Main inventory (0-35)
			ItemStack item = inv.getItem(i);
			processItem.accept(i, item);
		}
		processItem.accept(-1, inv.getHelmet()); // Helmet
		processItem.accept(-2, inv.getChestplate()); // Chestplate
		processItem.accept(-3, inv.getLeggings()); // Leggings
		processItem.accept(-4, inv.getBoots()); // Boots
		processItem.accept(-5, inv.getItemInOffHand()); // Offhand

		if (!keepItems.isEmpty()) {
			deathItems.put(event.getEntity().getUniqueId(), keepItems);
		}

		final Location emptyBlockFinal = emptyBlock;
		final PendingDeath pendingDeath = new PendingDeath();
		pendingDeaths.put(entity.getUniqueId(), pendingDeath);

		plugin.getBukkitScheduler().runTaskLater(plugin, new Runnable() {
			@Override
			public void run() {
				Grave grave = new Grave(plugin,
						new GravesConfig(entity.getUniqueId(), entity.getName(), emptyBlockFinal, itemsWithSlot,
								droppedExp, deathMessage, System.currentTimeMillis(), false, 0, null, null,
								plugin.getConfigFile().getGraveDisplayTypeEnum().name()));
				grave.getGravesConfig().setMainHandSlot(entity.getInventory().getHeldItemSlot());
				grave.loadChunk(false);

				grave.createGrave();

				grave.createHologram();
				grave.checkTimeLimit(plugin.getConfigFile().getGraveTimeLimit());
				plugin.addGrave(grave);
				pendingDeath.grave = grave;
				grave.loadBlockMeta(emptyBlockFinal.getBlock());

				sendDeathNotice(entity, emptyBlockFinal);

				plugin.getLogger().info("Grave: " + emptyBlockFinal.toString());
			}
		}, 2, emptyBlockFinal);

	}

	private void sendDeathNotice(Player player, Location graveLocation) {
		var config = plugin.getConfigFile();
		if (!config.isDeathNoticeEnabled()) return;

		String playerName = config.isDeathNoticeShowPlayerName() ? player.getName() : "";
		String message = config.getDeathNoticeFormat()
				.replace("%player%", escapeMiniMessage(playerName))
				.replace("%world%", escapeMiniMessage(graveLocation.getWorld().getName()))
				.replace("%x%", Integer.toString(graveLocation.getBlockX()))
				.replace("%y%", Integer.toString(graveLocation.getBlockY()))
				.replace("%z%", Integer.toString(graveLocation.getBlockZ()));
		String richMessage = config.isDeathNoticeShowPlayerHead()
				? "<head:" + escapeMiniMessage(player.getName()) + "> " + message
				: message;
		String fallbackMessage = miniMessageToLegacy(message);

		if (DeathNoticeVisibility.parse(config.getDeathNoticeVisibility()) == DeathNoticeVisibility.PUBLIC) {
			plugin.getBukkitScheduler().runTask(plugin, () -> {
				for (Player recipient : Bukkit.getOnlinePlayers()) {
					plugin.getBukkitScheduler().runTask(plugin,
							() -> sendDeathNoticeTo(recipient, richMessage, fallbackMessage), recipient);
				}
			});
		} else {
			plugin.getBukkitScheduler().runTask(plugin,
					() -> sendDeathNoticeTo(player, richMessage, fallbackMessage), player);
		}
	}

	/** Uses Paper's Adventure chat/head rendering when present; otherwise remains Bukkit-only. */
	private void sendDeathNoticeTo(Player recipient, String richMessage, String fallbackMessage) {
		if (trySendAdventureMessage(recipient, richMessage)) return;
		recipient.sendMessage(fallbackMessage);
	}

	private boolean trySendAdventureMessage(Player recipient, String message) {
		try {
			Class<?> miniMessageType = Class.forName("net.kyori.adventure.text.minimessage.MiniMessage");
			Object miniMessage = miniMessageType.getMethod("miniMessage").invoke(null);
			Object component = miniMessageType.getMethod("deserialize", String.class).invoke(miniMessage, message);
			Class<?> componentType = Class.forName("net.kyori.adventure.text.Component");
			recipient.getClass().getMethod("sendMessage", componentType).invoke(recipient, component);
			return true;
		} catch (ReflectiveOperationException | LinkageError unavailable) {
			return false;
		}
	}

	private String escapeMiniMessage(String value) {
		return value == null ? "" : value.replace("\\", "\\\\").replace("<", "\\<");
	}

	/** Converts common MiniMessage color tags for Bukkit implementations without Adventure. */
	private String miniMessageToLegacy(String message) {
		String legacy = message
				.replaceAll("(?i)<black>", "&0").replaceAll("(?i)<dark_blue>", "&1")
				.replaceAll("(?i)<dark_green>", "&2").replaceAll("(?i)<dark_aqua>", "&3")
				.replaceAll("(?i)<dark_red>", "&4").replaceAll("(?i)<dark_purple>", "&5")
				.replaceAll("(?i)<gold>", "&6").replaceAll("(?i)<gray>", "&7")
				.replaceAll("(?i)<dark_gray>", "&8").replaceAll("(?i)<blue>", "&9")
				.replaceAll("(?i)<green>", "&a").replaceAll("(?i)<aqua>", "&b")
				.replaceAll("(?i)<red>", "&c").replaceAll("(?i)<light_purple>", "&d")
				.replaceAll("(?i)<yellow>", "&e").replaceAll("(?i)<white>", "&f")
				.replaceAll("(?i)<reset>|</[^>]+>", "&r")
				.replaceAll("<[^>]+>", "")
				.replace("\\<", "<");
		return MessageAPI.colorize(legacy);
	}

	private Grave findLatestOwnedGrave(Player player, long notBeforeMillis) {
		return java.util.stream.Stream.concat(plugin.getGraves(player).stream(), plugin.getBrokenGraves(player).stream())
				.filter(candidate -> candidate.getGravesConfig().getUuid().equals(player.getUniqueId())
						&& candidate.getGravesConfig().getTime() >= notBeforeMillis)
				.max(java.util.Comparator.comparingLong(candidate -> candidate.getGravesConfig().getTime()))
				.orElse(null);
	}

	private void issueRespawnCompassWhenGraveIsReady(Player player, PendingDeath pendingDeath, int attempt) {
		if (!player.isOnline()) {
			return;
		}

		Grave grave = pendingDeath.grave;
		if (grave == null) {
			if (attempt < MAX_COMPASS_LOOKUP_RETRIES) {
				plugin.getBukkitScheduler().runTaskLater(plugin,
						() -> issueRespawnCompassWhenGraveIsReady(player, pendingDeath, attempt + 1), 2L, player);
			} else {
				grave = findLatestOwnedGrave(player, pendingDeath.requestedAtMillis);
				if (grave == null) {
					plugin.getLogger().warning("Could not issue a recovery compass to " + player.getName()
							+ ": no active or recoverable grave was available after respawn.");
					return;
				}
				plugin.debug("Using the latest saved grave as a recovery-compass fallback for " + player.getName());
			}
		}
		long windowMillis = plugin.getConfigFile().getRecoveryCompassRespawnWindow().getMillis();
		if (!RecoveryCompassPolicy.shouldIssue(grave.getGravesConfig().getTime(), System.currentTimeMillis(), windowMillis)) {
			plugin.debug("The grave is outside the recovery compass respawn window for " + player.getName());
			return;
		}

		grave.giveCompass(player);
		plugin.debug("Issued a recovery compass to " + player.getName());
	}

	private boolean doesItemMatchAnyRule(ItemStack item, List<NBTRule> keepNbtRules) {
		if (plugin.isNbtAPIHooked()) {
			return new PlayerDeathNBTHandle().doesItemMatchAnyRule(plugin, item, keepNbtRules);
		}
		return false;
	}

	@EventHandler(priority = EventPriority.HIGH)
	public void onRespawn(PlayerRespawnEvent event) {
		Player player = event.getPlayer();
		UUID uuid = player.getUniqueId();
		PendingDeath pendingDeath = pendingDeaths.remove(uuid);
		if (deathItems.containsKey(uuid)) {
			HashMap<Integer, ItemStack> items = deathItems.remove(uuid);
			plugin.getBukkitScheduler().runTask(plugin, () -> {
				PlayerInventory inv = player.getInventory();
				items.forEach((slot, item) -> {
					if (item == null || item.getType().isAir())
						return;
					if (slot >= 0) {
						if (inv.getItem(slot) == null)
							inv.setItem(slot, item);
						else
							giveOrDrop(player, item);
					} else {
						switch (slot) {
						case -1:
							if (isSlotAvailable(inv.getHelmet()))
								inv.setHelmet(item);
							else
								giveOrDrop(player, item);
							break;
						case -2:
							if (isSlotAvailable(inv.getChestplate()))
								inv.setChestplate(item);
							else
								giveOrDrop(player, item);
							break;
						case -3:
							if (isSlotAvailable(inv.getLeggings()))
								inv.setLeggings(item);
							else
								giveOrDrop(player, item);
							break;
						case -4:
							if (isSlotAvailable(inv.getBoots()))
								inv.setBoots(item);
							else
								giveOrDrop(player, item);
							break;
						case -5:
							if (isSlotAvailable(inv.getItemInOffHand()))
								inv.setItemInOffHand(item);
							else
								giveOrDrop(player, item);
							break;
						}
					}
				});
			}, player);
		}

		if (plugin.getConfigFile().isRecoveryCompassEnabled()) {
			if (pendingDeath == null) {
				plugin.debug("Respawn event had no matching grave-eligible death for " + player.getName()
						+ "; no recovery compass will be issued.");
			} else {
				plugin.getBukkitScheduler().runTaskLater(plugin,
						() -> issueRespawnCompassWhenGraveIsReady(player, pendingDeath, 0), 5L, player);
			}
		}
	}

	/**
	 * Calculates a player's total experience as an integer. This sums up the XP for
	 * each completed level plus the XP in the current level.
	 */
	private int getTotalExperience(Player player) {
		int level = player.getLevel();
		int exp = 0;

		// Sum XP required for each full level they've completed
		for (int i = 0; i < level; i++) {
			exp += getExpForLevel(i);
		}

		// Add the XP they've earned toward the next level
		exp += Math.round(player.getExp() * player.getExpToLevel());

		return exp;
	}

	/**
	 * Returns the XP required to go from level n to n+1.
	 */
	private int getExpForLevel(int n) {
		if (n <= 15) {
			return 2 * n + 7;
		} else if (n <= 30) {
			return 5 * n - 38;
		} else {
			return 9 * n - 158;
		}
	}

	private boolean isInventoryEmpty(PlayerInventory inventory) {
		// Check main inventory slots
		for (ItemStack item : inventory.getContents()) {
			if (item != null && !item.getType().isAir()) {
				return false;
			}
		}
		// Check armor slots
		for (ItemStack item : inventory.getArmorContents()) {
			if (item != null && !item.getType().isAir()) {
				return false;
			}
		}
		// Check offhand slot
		ItemStack offHandItem = inventory.getItemInOffHand(); // Corrected method call from IgetItemInOffHand()
		if (offHandItem != null && !offHandItem.getType().isAir()) {
			return false;
		}
		return true;
	}

	private void giveOrDrop(Player player, ItemStack item) {
		for (ItemStack overflow : player.getInventory().addItem(item).values()) {
			player.getWorld().dropItemNaturally(player.getLocation(), overflow);
		}
	}

	public boolean isSlotAvailable(ItemStack slot) {
		return slot == null || slot.getType().isAir();
	}

	public boolean keepItemsWithMatchingLore(ItemStack item, String text) {
		if (item == null || item.getType().isAir() || text == null || text.isEmpty()) {
			return false;
		}
		if (item.hasItemMeta()) {
			ItemMeta meta = item.getItemMeta();
			if (meta.hasLore()) {
				// Iterate through each line of the item's Lore and compare with the provided
				// text
				for (String loreLine : meta.getLore()) {
					if (loreLine.equalsIgnoreCase(text)) { // Use equalsIgnoreCase for case-insensitive comparison
						return true;
					}
				}
			}
		}
		return false;
	}

	public boolean hasCurseOfVanishing(ItemStack item) {
		if (item != null && item.hasItemMeta()) {
			return item.getItemMeta().getEnchants().containsKey(Enchantment.VANISHING_CURSE);
		}
		return false;
	}

	public Location getAirBlock(Location loc) {
		int startingY = loc.getBlockY();
		boolean reverse = false;
		if (startingY < loc.getWorld().getMinHeight()) {
			startingY = loc.getWorld().getMinHeight();
		}
		if (startingY > loc.getWorld().getMaxHeight()) {
			reverse = true;
			startingY = loc.getWorld().getMaxHeight();
		}
		if (!reverse) {
			for (int i = startingY; i < loc.getWorld().getMaxHeight(); i++) {
				Block b = loc.getWorld().getBlockAt((int) loc.getX(), i, (int) loc.getZ());
				if (b.isEmpty() || isReplaceable(b.getType())) {
					return b.getLocation();
				}
			}
		} else {
			for (int i = startingY - 1; i > loc.getWorld().getMinHeight(); i--) {
				Block b = loc.getWorld().getBlockAt((int) loc.getX(), i, (int) loc.getZ());
				if (b.isEmpty() || isReplaceable(b.getType())) {
					return b.getLocation();
				}
			}
		}
		return null;
	}

	public boolean isReplaceable(Material material) {
		switch (material.toString()) {
		case "TALL_GRASS":
		case "GRASS":
		case "SHORT_GRASS":
		case "FERN":
		case "LARGE_FERN":
		case "SNOW":
			return true;
		default:
			return false;
		}
	}
}