package com.dustynora.bettergraves.storage;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import org.bukkit.configuration.ConfigurationSection;

import com.dustynora.bettergraves.BetterGraves;
import com.dustynora.bettergraves.graves.Grave;

/**
 * Storage manager that selects and delegates to the configured backend.
 */
public class GraveStorageManager {

	private final BetterGraves plugin;
	private GraveStorageBackend backend;
	private DataStorageType type = DataStorageType.FLATFILE;
	private final List<GravesConfig> retainedUnloadedWorldGraves = Collections.synchronizedList(new ArrayList<>());
	private final List<GravesConfig> retainedUnloadedWorldBrokenGraves = Collections.synchronizedList(new ArrayList<>());

	/**
	 * Construct a storage manager.
	 *
	 * @param plugin plugin
	 */
	public GraveStorageManager(BetterGraves plugin) {
		this.plugin = plugin;
	}

	/**
	 * Initialize backend based on config.
	 */
	public void init() {
		type = DataStorageType.parse(plugin.getConfigFile().getData().getString("DataStorage", "FLATFILE"));

		if (type == DataStorageType.MYSQL) {
			ConfigurationSection dbSection = plugin.getConfigFile().getData().getConfigurationSection("Database");
			if (dbSection == null) {
				throw new IllegalStateException("DataStorage is MYSQL but the Database section is missing; refusing to open an empty flat-file store.");
			}
			String configuredName = dbSection.getString("Name", "");
			String prefix = dbSection.getString("Prefix", "");
			String tableName = configuredName.isBlank() ? prefix + "bettergraves_graves" : configuredName;
			backend = new MySQLGraveStorageBackend(plugin, tableName, dbSection);
		} else {
			backend = new FlatFileGraveStorageBackend(new GraveLocations(plugin));
		}

		backend.init();
	}

	/**
	 * Load active graves.
	 *
	 * @return list of configs
	 */
	public List<GravesConfig> loadGraves() {
		List<GravesConfig> loaded = backend != null ? backend.loadGraves() : new ArrayList<>();
		return resolveWorlds(loaded, retainedUnloadedWorldGraves);
	}

	/**
	 * Load broken graves.
	 *
	 * @return list of configs
	 */
	public List<GravesConfig> loadBrokenGraves() {
		List<GravesConfig> loaded = backend != null ? backend.loadBrokenGraves() : new ArrayList<>();
		return resolveWorlds(loaded, retainedUnloadedWorldBrokenGraves);
	}

	private List<GravesConfig> resolveWorlds(List<GravesConfig> loaded, List<GravesConfig> retained) {
		List<GravesConfig> result = new ArrayList<>();
		if (loaded != null) result.addAll(loaded);
		synchronized (retained) { for (GravesConfig record : retained) if (result.stream().noneMatch(current -> sameRecord(current, record))) result.add(record); }
		result.removeIf(record -> {
			if (record == null || record.getLocation() == null || record.getLocation().getWorld() != null) return false;
			UUID worldId = record.getWorldUuid();
			World world = worldId == null ? null : Bukkit.getWorld(worldId);
			if (world == null) { synchronized (retained) { if (retained.stream().noneMatch(current -> sameRecord(current, record))) retained.add(record); } return true; }
			Location old = record.getLocation();
			GravesConfig resolved = new GravesConfig(record.getUuid(), record.getPlayerName(), new Location(world, old.getX(), old.getY(), old.getZ()), record.getItems(), record.getExp(), record.getDeathMessage(), record.getTime(), record.isDestroyed(), record.getDestroyedTime(), record.getDisplayUUID(), record.getHeadDisplayUUID(), record.getGraveDisplayType());
			resolved.setMainHandSlot(record.getMainHandSlot());
			result.set(result.indexOf(record), resolved);
			synchronized (retained) { retained.removeIf(current -> sameRecord(current, record)); }
			return false;
		});
		return result;
	}

	private boolean sameRecord(GravesConfig left, GravesConfig right) {
		if (left == null || right == null || left.getUuid() == null || right.getUuid() == null) return false;
		return left.getUuid().equals(right.getUuid()) && Objects.equals(left.getWorldUuid(), right.getWorldUuid())
				&& left.getTime() == right.getTime() && left.getLocation() != null && right.getLocation() != null
				&& left.getLocation().getBlockX() == right.getLocation().getBlockX()
				&& left.getLocation().getBlockY() == right.getLocation().getBlockY()
				&& left.getLocation().getBlockZ() == right.getLocation().getBlockZ();
	}

	/**
	 * Incremental broken flag update. For flatfile this is a no-op here (flatfile
	 * is saved via bulk list).
	 *
	 * @param grave  config
	 * @param broken broken flag
	 */
	public void setBroken(GravesConfig grave, boolean broken) {
		if (backend != null && isMySQL()) {
			backend.setBroken(grave, broken);
		}
	}

	/**
	 * Save active graves from Grave objects.
	 *
	 * @param graves active grave objects
	 */
	public void saveGravesFromObjects(List<Grave> graves) {
		List<GravesConfig> list = new ArrayList<GravesConfig>();
		if (graves != null) {
			for (Grave g : graves) {
				if (g != null && g.getGravesConfig() != null) {
					list.add(g.getGravesConfig());
				}
			}
		}
		if (backend != null) {
			if (!isMySQL()) synchronized (retainedUnloadedWorldGraves) { for (GravesConfig record : retainedUnloadedWorldGraves) if (list.stream().noneMatch(current -> sameRecord(current, record))) list.add(record); }
			backend.saveGraves(list);
		}
	}

	/**
	 * @return true if using MySQL backend
	 */
	public boolean isMySQL() {
		return type == DataStorageType.MYSQL;
	}

	/**
	 * Incremental save for a single grave. For flatfile this is a no-op here
	 * (flatfile is saved via bulk list).
	 *
	 * @param grave  config
	 * @param broken broken flag
	 */
	public void upsertGrave(GravesConfig grave, boolean broken) {
		if (backend != null && isMySQL()) {
			backend.upsertGrave(grave, broken);
		}
	}

/**
 * Update an existing grave row (no insert). Intended for state transitions such as removal.
 *
 * @param grave  config
 * @param broken broken flag
 */
public void updateExistingGrave(GravesConfig grave, boolean broken) {
	if (backend != null && isMySQL()) {
		backend.updateExistingGrave(grave, broken);
	}
}



	/**
	 * Save broken graves from Grave objects.
	 *
	 * @param brokenGraves broken grave objects
	 */
	public void saveBrokenGravesFromObjects(List<Grave> brokenGraves) {
		List<GravesConfig> list = new ArrayList<GravesConfig>();
		if (brokenGraves != null) {
			for (Grave g : brokenGraves) {
				if (g != null && g.getGravesConfig() != null) {
					list.add(g.getGravesConfig());
				}
			}
		}
		if (backend != null) {
			if (!isMySQL()) synchronized (retainedUnloadedWorldBrokenGraves) { for (GravesConfig record : retainedUnloadedWorldBrokenGraves) if (list.stream().noneMatch(current -> sameRecord(current, record))) list.add(record); }
			backend.saveBrokenGraves(list);
		}
	}

	public void deleteGrave(GravesConfig grave) {
		if (backend != null) backend.deleteGrave(grave);
	}

	/**
	 * Close backend.
	 */
	public void close() {
		if (backend != null) {
			backend.close();
		}
	}
}