package com.dustynora.bettergraves.commands;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.Permission;
import org.bukkit.persistence.PersistentDataType;

import com.dustynora.bettergraves.commands.CommandHandler;
import com.dustynora.bettergraves.ui.BInventory;
import com.dustynora.bettergraves.BetterGraves;
import com.dustynora.bettergraves.events.GraveRemoveReason;
import com.dustynora.bettergraves.graves.Grave;
import com.dustynora.bettergraves.storage.GravesConfig;

import net.md_5.bungee.api.chat.TextComponent;

public class CommandLoader {
	private BetterGraves plugin;

	public CommandLoader(BetterGraves plugin) {
		this.plugin = plugin;
	}

	public ArrayList<TextComponent> helpText(CommandSender sender) {
		ArrayList<TextComponent> msg = new ArrayList<TextComponent>();
		HashMap<String, TextComponent> unsorted = new HashMap<String, TextComponent>();

		boolean requirePerms = plugin.getConfigFile().isFormatHelpRequirePermission();

		for (CommandHandler cmdHandle : plugin.getCommands()) {
			if (!requirePerms || cmdHandle.hasPerm(sender)) {
				unsorted.put(cmdHandle.getHelpLineCommand("/graves"),
						cmdHandle.getHelpLine("/graves"));
			}
		}
		ArrayList<String> unsortedList = new ArrayList<String>();
		unsortedList.addAll(unsorted.keySet());
		Collections.sort(unsortedList, String.CASE_INSENSITIVE_ORDER);
		for (String cmd : unsortedList) {
			msg.add(unsorted.get(cmd));
		}

		return msg;
	}

	public void loadCommands() {
		plugin.getCommands().add(
				new CommandHandler(plugin, new String[] { "Reload" }, "BetterGraves.Reload", "Reload the plugin") {

					@Override
					public void execute(CommandSender sender, String[] args) {
						plugin.reload();
						sendMessage(sender, "&aBetterGraves reloaded");
					}
				});

		plugin.getCommands()
				.add(new CommandHandler(plugin, new String[] { "Help" }, "BetterGraves.Help", "Shows this page") {

					@Override
					public void execute(CommandSender sender, String[] args) {
						sendMessageJson(sender, helpText(sender));
					}
				});

		plugin.getCommands()
				.add(new CommandHandler(plugin, new String[] { "Perms" }, "BetterGraves.Perms", "List all perms") {

					@Override
					public void execute(CommandSender sender, String[] args) {
						ArrayList<String> msg = new ArrayList<String>();
						for (CommandHandler handle : plugin.getCommands()) {
							if (sender instanceof Player) {
								if (handle.hasPerm(sender)) {
									msg.add("&6" + handle.getHelpLineCommand("/graves") + " : "
											+ handle.getPerm().split(Pattern.quote("|"))[0] + " : &atrue");
								} else {
									msg.add("&6" + handle.getHelpLineCommand("/graves") + " : "
											+ handle.getPerm().split(Pattern.quote("|"))[0] + " : &cfalse");
								}
							} else {
								msg.add(handle.getHelpLineCommand("/graves") + " : "
										+ handle.getPerm().split(Pattern.quote("|"))[0]);
							}
						}

						for (Permission perm : plugin.getDescription().getPermissions()) {
							if (sender instanceof Player) {
								Set<String> child = perm.getChildren().keySet();
								if (child.size() > 0) {
									if (sender.hasPermission(perm)) {
										msg.add("&6" + perm.getName() + " : &atrue");
									} else {
										msg.add("&6" + perm.getName() + " : &cfalse");
									}
								} else {
									if (sender.hasPermission(perm)) {
										msg.add("&6" + perm.getName() + " : &atrue");
									} else {
										msg.add("&6" + perm.getName() + " : &cfalse");
									}
								}

							} else {
								msg.add(perm.getName());
							}
						}
						sendMessage(sender, msg);
					}
				});

		plugin.getCommands().add(new CommandHandler(plugin, new String[] { "Graves" }, "BetterGraves.Graves",
				"See current graves", false) {

			@Override
			public void execute(CommandSender sender, String[] args) {
				List<Grave> graves = plugin.getGraves((Player) sender);
				ArrayList<String> msg = new ArrayList<String>();
				msg.add("Current graves:");
				for (Grave gr : graves) {
					msg.add(gr.getGraveMessage());
				}
				sendMessage(sender, msg);
			}
		});

		plugin.getCommands().add(new CommandHandler(plugin, new String[] { "AllGraves" }, "BetterGraves.AllGraves",
				"See all current graves", false) {

			@Override
			public void execute(CommandSender sender, String[] args) {
				List<Grave> graves = plugin.getGraves();
				BInventory inv = new BInventory("All Graves");
				for (Grave gr : graves) {
					inv.addButton(gr.getGUIItem());
				}

				inv.openInventory((Player) sender);
			}
		});

		plugin.getCommands().add(new CommandHandler(plugin, new String[] { "AllGraves", "(Player)" },
				"BetterGraves.AllGraves.Player", "See all current graves of player", false) {

			@Override
			public void execute(CommandSender sender, String[] args) {
				List<Grave> graves = plugin.getGraves();
				BInventory inv = new BInventory("All Graves: " + args[1]);
				for (Grave gr : graves) {
					if (gr.isOwner(args[1])) {
						inv.addButton(gr.getGUIItem());
					}
				}

				inv.openInventory((Player) sender);
			}
		});

		plugin.getCommands().add(new CommandHandler(plugin, new String[] { "AllBrokenGraves" },
				"BetterGraves.AllBrokenGraves", "See all current recent broken graves", false) {

			@Override
			public void execute(CommandSender sender, String[] args) {
				List<Grave> graves = plugin.getBrokenGraves();
				BInventory inv = new BInventory("All Broken Graves");
				for (Grave gr : graves) {
					inv.addButton(gr.getGUIItemBroken());
				}

				inv.openInventory((Player) sender);
			}
		});

		plugin.getCommands().add(new CommandHandler(plugin, new String[] { "AllBrokenGraves", "(Player)" },
				"BetterGraves.AllBrokenGraves.Player", "See all current recent broken graves", false) {

			@Override
			public void execute(CommandSender sender, String[] args) {
				List<Grave> graves = plugin.getBrokenGraves();
				BInventory inv = new BInventory("All Broken Graves: " + args[1]);
				for (Grave gr : graves) {
					if (gr.isOwner(args[1])) {
						inv.addButton(gr.getGUIItemBroken());
					}
				}

				inv.openInventory((Player) sender);
			}
		});

		plugin.getCommands().add(new CommandHandler(plugin, new String[] { "CheckValidGraves" },
				"BetterGraves.CheckValidGraves", "Check and remove invalid graves") {

			@Override
			public void execute(CommandSender sender, String[] args) {
				sendMessage(sender, "&aChecking and removing invalid graves");
				List<Grave> graves = plugin.getGraves();
				for (Grave grave : graves) {
					plugin.getBukkitScheduler().runTask(plugin, () -> {
						if (grave.isRemove() || grave.isValid()) return;
						String message = "&aRemoving grave: " + grave.getAllGraveMessage();
					grave.removeGrave(GraveRemoveReason.INVALID);
					if (sender instanceof Player player) plugin.getBukkitScheduler().runTask(plugin, () -> sendMessage(player, message), player);
					else sendMessage(sender, message);
				}, grave.getGravesConfig().getLocation());
				}

			}
		});

		plugin.getCommands().add(new CommandHandler(plugin, new String[] { "Graves", "(player)" },
				"BetterGraves.Graves.Other", "See current graves", false) {

			@Override
			public void execute(CommandSender sender, String[] args) {
				List<Grave> graves = plugin.getGraves(args[1]);
				ArrayList<String> msg = new ArrayList<String>();
				msg.add("Current graves for " + args[1] + ":");
				for (Grave gr : graves) {
					msg.add(gr.getGraveMessage());
				}
				sendMessage(sender, msg);
			}
		});

		plugin.getCommands().add(new CommandHandler(plugin, new String[] { "KillGravesRadius" },
				"BetterGraves.KillGravesRadius", "Removes BetterGraves markers within 10 blocks", false) {
			@Override public void execute(CommandSender sender, String[] args) {
				Player player = (Player) sender;
				plugin.getBukkitScheduler().runTask(plugin, () -> {
					Location center = player.getLocation().clone();
					java.util.UUID worldId = center.getWorld().getUID();
					java.util.concurrent.atomic.AtomicInteger removed = new java.util.concurrent.atomic.AtomicInteger();
					java.util.List<Grave> candidates = plugin.getGraves();
					for (Grave grave : candidates) {
						if (!grave.getGravesConfig().getWorldUuid().equals(worldId)) continue;
						Location graveLoc = grave.getGravesConfig().getLocation();
						double dx=graveLoc.getX()-center.getX(), dy=graveLoc.getY()-center.getY(), dz=graveLoc.getZ()-center.getZ();
						if (dx*dx+dy*dy+dz*dz > 100) continue;
						plugin.getBukkitScheduler().runTask(plugin, () -> {
							if (!grave.isRemove()) { grave.removeGrave(GraveRemoveReason.ADMIN_REMOVED); removed.incrementAndGet(); }
						}, graveLoc);
					}
					for (Entity entity : player.getNearbyEntities(10,10,10)) {
						if (entity.getPersistentDataContainer().has(plugin.getKey(),PersistentDataType.INTEGER)) {
							Integer marker=entity.getPersistentDataContainer().get(plugin.getKey(),PersistentDataType.INTEGER);
							if (marker!=null&&marker==1) { entity.remove(); removed.incrementAndGet(); }
						}
					}
					plugin.getBukkitScheduler().runTaskLater(plugin, () -> sendMessage(player,"Finished removing plugin markers within 10 blocks; removed "+removed.get()+"."),2L,player);
				}, player);
			}
		});

		plugin.getCommands().add(new CommandHandler(plugin, new String[] { "Teleport" }, "BetterGraves.Teleport",
				"Teleport to latest grave", false) {

			@Override
			public void execute(CommandSender sender, String[] args) {
				Grave grave = plugin.getLatestGrave((Player) sender);
				if (grave != null) {
					Player p = (Player) sender;
					Location target = grave.getGravesConfig().getLocation().clone().add(0, 1, 0);
					plugin.getBukkitScheduler().teleportAsync(p,target);
				} else {
					sendMessage(sender, "&cYou don't have a grave");
				}
			}
		});

		plugin.getCommands().add(new CommandHandler(plugin, new String[] { "Compass" }, "BetterGraves.Compass",
				"Get compass to last grave", false) {

			@Override
			public void execute(CommandSender sender, String[] args) {
				Grave grave = plugin.getLatestGrave((Player) sender);
				if (grave != null) {
					grave.giveCompass((Player) sender);
				} else {
					sendMessage(sender, "&cYou don't have a grave");
				}
			}
		});

		plugin.getCommands().add(new CommandHandler(plugin, new String[] { "ClaimGrave" }, "BetterGraves.ClaimGrave",
				"Claim Grave nearby", false) {

			@Override
			public void execute(CommandSender sender, String[] args) {
				Player p = (Player) sender;
				List<Grave> graves = plugin.getGraves(p);
				if (graves != null) {
					for (Grave grave : graves) {
						double distance = grave.getDistance(p);
						if (distance < plugin.getConfigFile().getGraveClaimDistance() && distance >= 0) {
							grave.claim(p);
							return;
						}
					}
					sendMessage(sender, "&cNo graves found");
				} else {
					sendMessage(sender, "&cYou don't have a grave");
				}
			}
		});

		plugin.getCommands().add(new CommandHandler(plugin, new String[] { "ViewGrave" }, "BetterGraves.ViewGrave",
				"View current grave items that you are looking at", false) {

			@Override
			public void execute(CommandSender sender, String[] args) {
				Player p = (Player) sender;
				Block b = p.getTargetBlock(null, 7);
				for (Grave grave : plugin.getGraves()) {
					if (grave.isGrave(b)) {
						grave.openGUIWithItems(p);
					}
				}
			}
		});

		plugin.getCommands().add(new CommandHandler(plugin, new String[] { "GenerateGrave", "(Player)" },
				"BetterGraves.GenerateGrave", "Generate a grave for a player (test command)", false) {

			@Override
			public void execute(CommandSender sender, String[] args) {
				if (!(sender instanceof Player playerSender)) {
					sender.sendMessage("Only players can use this command");
					return;
				}

				if (args.length < 2) {
					sender.sendMessage("/graves gengrave <player>");
					return;
				}

				String playerName = args[1];
				Player online = plugin.getServer().getPlayerExact(playerName);

				UUID uuid;
				String name;

				if (online != null) {
					uuid = online.getUniqueId();
					name = online.getName();
				} else {
					@SuppressWarnings("deprecation")
					OfflinePlayer offline = Bukkit.getOfflinePlayer(playerName);
					uuid = offline.getUniqueId();
					name = offline.getName() != null ? offline.getName() : playerName;
				}

				Location location = playerSender.getLocation();

				HashMap<Integer, ItemStack> items = generateRandomItems();
				int exp = ThreadLocalRandom.current().nextInt(5, 51);
				String deathMessage = name + " died mysteriously (dev test)";

				createTestGrave(uuid, name, location, items, exp, deathMessage, sender);
			}
		});

	}

	public void createTestGrave(UUID uuid, String name, Location deathLocation,
			HashMap<Integer, ItemStack> itemsWithSlot, int droppedExp, String deathMessage, CommandSender sender) {
		if (plugin.getConfigFile().getDisabledWorlds().contains(deathLocation.getWorld().getName())) {
			sender.sendMessage("World is disabled for graves");
			return;
		}

		Location emptyBlock;
		if (deathLocation.getBlock().isEmpty() && deathLocation.getBlockY() > deathLocation.getWorld().getMinHeight()
				&& deathLocation.getBlockY() < deathLocation.getWorld().getMaxHeight()) {
			emptyBlock = deathLocation;
		} else {
			emptyBlock = getAirBlock(deathLocation); // or move helper elsewhere
		}

		if (emptyBlock == null) {
			sender.sendMessage("Failed to find air block for grave");
			return;
		}

		if (plugin.numberOfGraves(uuid) >= plugin.getConfigFile().getGraveLimit()) {
			Grave oldest = plugin.getOldestGrave(uuid);
			if (oldest != null) {
				if (plugin.getConfigFile().isDropItemsOnGraveRemoval()) {
					oldest.dropItemsOnGround(null); // if your method supports null, otherwise make a dev-safe overload
				}
				oldest.removeGrave(GraveRemoveReason.LIMIT_REACHED);
			}
		}

		final Location emptyBlockFinal = emptyBlock;

		plugin.getBukkitScheduler().runTaskLater(plugin, () -> {
			Grave grave = new Grave(plugin,
					new GravesConfig(uuid, name, emptyBlockFinal, itemsWithSlot, droppedExp, deathMessage,
							System.currentTimeMillis(), false, 0, null, null,
							plugin.getConfigFile().getGraveDisplayTypeEnum().name()));

			grave.loadChunk(false);
			grave.createGrave();
			grave.createHologram();
			grave.checkTimeLimit(plugin.getConfigFile().getGraveTimeLimit());
			plugin.addGrave(grave);
			grave.loadBlockMeta(emptyBlockFinal.getBlock());

			sender.sendMessage("Generated grave for " + name + " at " + emptyBlockFinal.getBlockX() + ", "
					+ emptyBlockFinal.getBlockY() + ", " + emptyBlockFinal.getBlockZ());
		}, 2L, emptyBlockFinal);
	}

	private HashMap<Integer, ItemStack> generateRandomItems() {
		ThreadLocalRandom random = ThreadLocalRandom.current();
		HashMap<Integer, ItemStack> items = new HashMap<>();

		Material[] materials = new Material[] { Material.DIAMOND_SWORD, Material.IRON_SWORD, Material.BREAD,
				Material.COOKED_BEEF, Material.TORCH, Material.COBBLESTONE, Material.OAK_LOG, Material.DIAMOND,
				Material.IRON_INGOT, Material.GOLD_INGOT, Material.EMERALD, Material.ARROW, Material.BOW,
				Material.SHIELD };

		int stacks = random.nextInt(5, 13);

		for (int i = 0; i < stacks; i++) {
			int slot = random.nextInt(36);
			Material mat = materials[random.nextInt(materials.length)];
			int amount = mat.getMaxStackSize() == 1 ? 1 : random.nextInt(1, Math.min(32, mat.getMaxStackSize()) + 1);
			items.put(slot, new ItemStack(mat, amount));
		}

		if (random.nextBoolean())
			items.put(-1, new ItemStack(Material.DIAMOND_HELMET));
		if (random.nextBoolean())
			items.put(-2, new ItemStack(Material.IRON_CHESTPLATE));
		if (random.nextBoolean())
			items.put(-3, new ItemStack(Material.CHAINMAIL_LEGGINGS));
		if (random.nextBoolean())
			items.put(-4, new ItemStack(Material.GOLDEN_BOOTS));
		if (random.nextBoolean())
			items.put(-5, new ItemStack(Material.SHIELD));

		return items;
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
