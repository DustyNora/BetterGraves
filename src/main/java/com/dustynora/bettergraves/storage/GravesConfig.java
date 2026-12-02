package com.dustynora.bettergraves.storage;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.NumberConversions;

import com.dustynora.bettergraves.graves.GraveDisplayType;

import lombok.Getter;
import lombok.Setter;

/**
 * Stores a single grave entry for persistence.
 */
public class GravesConfig implements ConfigurationSerializable {

	@Getter
	private HashMap<Integer, ItemStack> items;

	@Getter
	private int exp;

	@Getter
	@Setter
	private int mainHandSlot = -1;

	@Getter
	private Location location;

	/** Persisted independently so records survive world unloads. */
	@Getter
	@Setter
	private UUID worldUuid;

	@Getter
	private UUID uuid;

	@Getter
	private String playerName;

	@Getter
	private String deathMessage;

	@Getter
	private long time;

	@Getter
	@Setter
	private boolean destroyed;

	@Getter
	@Setter
	private long destroyedTime;

	@Getter
	@Setter
	private UUID displayUUID;

	@Getter
	@Setter
	private UUID headDisplayUUID;


	/**
	 * Display type used when this grave was created. Stored as a string for config
	 * serialization stability.
	 */
	@Getter
	@Setter
	private String graveDisplayType;

	/**
	 * Full constructor.
	 *
	 * @param uuid             UUID
	 * @param playerName       Player name
	 * @param loc              Location
	 * @param items            Items
	 * @param exp              Experience
	 * @param deathMessage     Death message
	 * @param time             Time
	 * @param destroyed        Destroyed flag
	 * @param destroyedTime    Destroyed time
	 * @param displayUUID      Display entity UUID
	 * @param headDisplayUUID  Auxiliary player-head display UUID
	 * @param graveDisplayType Display type name
	 */
	public GravesConfig(UUID uuid, String playerName, Location loc, HashMap<Integer, ItemStack> items, int exp,
			String deathMessage, long time, boolean destroyed, long destroyedTime, UUID displayUUID, UUID headDisplayUUID,
			String graveDisplayType) {
		this.uuid = uuid;
		this.location = loc;
		this.worldUuid = loc != null && loc.getWorld() != null ? loc.getWorld().getUID() : null;
		this.items = items != null ? items : new HashMap<Integer, ItemStack>();
		this.exp = exp;
		this.playerName = playerName;
		this.deathMessage = deathMessage;
		this.time = time;
		this.destroyed = destroyed;
		this.destroyedTime = destroyedTime;
		this.displayUUID = displayUUID;
		this.headDisplayUUID = headDisplayUUID;
		this.graveDisplayType = normalizeDisplayType(graveDisplayType);
	}

	@Override
	public Map<String, Object> serialize() {
		Map<String, Object> serialized = new HashMap<String, Object>();

		serialized.put("DeathMessage", deathMessage);
		serialized.put("Time", time);
		serialized.put("UUID", uuid.toString());

		if (displayUUID != null) {
			serialized.put("DisplayUUID", displayUUID.toString());
		}
		if (headDisplayUUID != null) {
			serialized.put("HeadDisplayUUID", headDisplayUUID.toString());
		}

		serialized.put("PlayerName", playerName);
		if (worldUuid == null) throw new IllegalStateException("Cannot serialize grave without a persisted world UUID");
		serialized.put("World", worldUuid.toString());
		serialized.put("X", location.getBlockX());
		serialized.put("Y", location.getBlockY());
		serialized.put("Z", location.getBlockZ());
		serialized.put("EXP", exp);
		serialized.put("MainHandSlot", mainHandSlot);
		serialized.put("Destroyed", destroyed);
		serialized.put("DestroyedTime", destroyedTime);

		// New: store the display type used for this grave
		serialized.put("GraveDisplayType", graveDisplayType);

		// New primary format
		try {
			serialized.put("ItemsEncoded", InventorySerializer.encode(items));
		} catch (IOException e) {
			throw new IllegalStateException("Refusing to overwrite a grave with unserializable items", e);
		}

		return serialized;
	}

	public static GravesConfig deserialize(Map<String, Object> deserialize) {
		Object displayObj = deserialize.get("DisplayUUID");
		String displayStr = displayObj != null ? displayObj.toString() : null;

		Object headDisplayObj = deserialize.get("HeadDisplayUUID");
		String headDisplayStr = headDisplayObj != null ? headDisplayObj.toString() : null;

		UUID displayUUID = displayStr != null && !displayStr.isEmpty() ? UUID.fromString(displayStr) : null;
		UUID headDisplayUUID = headDisplayStr != null && !headDisplayStr.isEmpty() ? UUID.fromString(headDisplayStr) : null;

		UUID uuid = UUID.fromString(deserialize.get("UUID").toString());
		String playerName = deserialize.get("PlayerName").toString();

		World world = Bukkit.getWorld(UUID.fromString(deserialize.get("World").toString()));
		Location loc = new Location(world, NumberConversions.toInt(deserialize.get("X")),
				NumberConversions.toInt(deserialize.get("Y")), NumberConversions.toInt(deserialize.get("Z")));

		int exp = NumberConversions.toInt(deserialize.get("EXP"));
		String deathMessage = (deserialize.get("DeathMessage") != null ? deserialize.get("DeathMessage").toString()
				: "");
		long time = NumberConversions.toLong(deserialize.get("Time"));
		boolean destroyed = Boolean
				.valueOf((deserialize.get("Destroyed") != null ? deserialize.get("Destroyed").toString() : "false"));
		long destroyedTime = NumberConversions.toLong(deserialize.get("DestroyedTime"));

		String displayType = deserialize.get("GraveDisplayType") == null
				? GraveDisplayType.PLAYER_HEAD.name()
				: deserialize.get("GraveDisplayType").toString();
		Object encodedObj = deserialize.get("ItemsEncoded");
		if (!(encodedObj instanceof String encoded) || encoded.isBlank()) {
			throw new IllegalArgumentException("Grave record is missing its encoded inventory");
		}

		HashMap<Integer, ItemStack> items;
		try {
			items = InventorySerializer.decode(encoded);
		} catch (IOException error) {
			throw new IllegalArgumentException("Stored grave inventory is corrupt", error);
		}

		GravesConfig record = new GravesConfig(uuid, playerName, loc, items, exp, deathMessage, time, destroyed,
				destroyedTime, displayUUID, headDisplayUUID, normalizeDisplayType(displayType));
		record.worldUuid = UUID.fromString(deserialize.get("World").toString());
		record.setMainHandSlot((deserialize.get("MainHandSlot") == null ? -1 : NumberConversions.toInt(deserialize.get("MainHandSlot"))));
		return record;
	}

	/** Normalizes the configured display marker name. */
	private static String normalizeDisplayType(String value) {
		String normalized = value == null || value.isBlank()
				? GraveDisplayType.PLAYER_HEAD.name()
				: value.trim().toUpperCase(java.util.Locale.ROOT);
		return GraveDisplayType.valueOf(normalized).name();
	}
}
