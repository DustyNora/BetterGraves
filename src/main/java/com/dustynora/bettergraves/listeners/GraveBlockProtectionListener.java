package com.dustynora.bettergraves.listeners;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Directional;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;

import com.dustynora.bettergraves.util.MiscUtils;
import com.dustynora.bettergraves.BetterGraves;
import com.dustynora.bettergraves.graves.Grave;
import com.dustynora.bettergraves.storage.GravesConfig;

import lombok.Getter;
import lombok.Setter;

/**
 * Prevents environmental and block-system interactions from affecting graves.
 *
 * This listener is responsible for: - Explosions - Fluid movement - Bucket
 * placement - Pistons - Physics updates - Item drops from grave blocks
 */
@Getter
@Setter
public class GraveBlockProtectionListener implements Listener {

	/**
	 * Plugin instance.
	 */
	private BetterGraves plugin;

	/**
	 * Constructor.
	 *
	 * @param plugin Plugin instance
	 */
	public GraveBlockProtectionListener(BetterGraves plugin) {
		this.plugin = plugin;
	}

	/** Protects BetterGraves display entities unless the matching damage option is enabled. */
	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onDisplayEntityDamage(EntityDamageEvent event) {
		Entity entity = event.getEntity();
		if (entity instanceof Player || !isBetterGravesDisplay(entity)) return;

		boolean living = entity instanceof LivingEntity;
		boolean allowed = living
				? plugin.getConfigFile().isDisplayEntityAllowLivingDamage()
				: plugin.getConfigFile().isDisplayEntityAllowNonLivingDamage();
		if (!allowed) {
			event.setCancelled(true);
			return;
		}

		// Display entities do not have meaningful health; an allowed hit destroys that visual explicitly.
		if (!living) {
			event.setCancelled(true);
			plugin.getBukkitScheduler().runTask(plugin, () -> destroyDisplayEntity(entity), entity.getLocation());
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onDisplayMannequinDeath(EntityDeathEvent event) {
		Entity entity = event.getEntity();
		if (entity instanceof Player || !isBetterGravesDisplay(entity)) return;
		event.getDrops().clear();
		event.setDroppedExp(0);
		destroyDisplayEntity(entity);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onDisplayEntityInteract(PlayerInteractEntityEvent event) {
		if (isBetterGravesDisplay(event.getRightClicked())) {
			event.setCancelled(true);
		}
	}

	private boolean isBetterGravesDisplay(Entity entity) {
		return entity.getPersistentDataContainer().has(plugin.getKey(), PersistentDataType.INTEGER);
	}

	private void destroyDisplayEntity(Entity entity) {
		Grave grave = findGraveForDisplay(entity.getUniqueId());
		if (grave != null) {
			grave.markDisplayDestroyedByDamage(entity);
			persistDisplayReference(grave);
		}
		if (!entity.isDead()) entity.remove();
	}

	private Grave findGraveForDisplay(java.util.UUID entityId) {
		for (Grave grave : plugin.getGraves()) {
			if (referencesDisplay(grave, entityId)) return grave;
		}
		for (Grave grave : plugin.getBrokenGraves()) {
			if (referencesDisplay(grave, entityId)) return grave;
		}
		return null;
	}

	private boolean referencesDisplay(Grave grave, java.util.UUID entityId) {
		GravesConfig record = grave.getGravesConfig();
		return entityId.equals(record.getDisplayUUID()) || entityId.equals(record.getHeadDisplayUUID());
	}

	private void persistDisplayReference(Grave grave) {
		GravesConfig record = grave.getGravesConfig();
		boolean broken = plugin.getBrokenGraves().stream().anyMatch(candidate -> candidate == grave);
		if (plugin.getStorageManager().isMySQL()) {
			plugin.getStorageManager().updateExistingGrave(record, broken);
		} else if (broken) {
			plugin.getStorageManager().saveBrokenGravesFromObjects(plugin.getBrokenGraves());
		} else {
			plugin.getStorageManager().saveGravesFromObjects(plugin.getGraves());
		}
	}

	/**
	 * Prevents entity explosions from breaking grave markers.
	 *
	 * @param event Entity explode event
	 */
	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onEntityExplode(EntityExplodeEvent event) {
		for (Block block : event.blockList().toArray(new Block[0])) {
			if (isProtectedGraveMarker(block)) {
				event.blockList().remove(block);
			}
		}
	}

	/**
	 * Prevents block explosions from breaking grave markers.
	 *
	 * @param event Block explode event
	 */
	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onBlockExplode(BlockExplodeEvent event) {
		for (Block block : event.blockList().toArray(new Block[0])) {
			if (isProtectedGraveMarker(block)) {
				event.blockList().remove(block);
			}
		}
	}

	/**
	 * Prevents grave blocks from dropping items.
	 *
	 * @param event Block drop item event
	 */
	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onBlockDropItem(BlockDropItemEvent event) {
		if (isProtectedGraveMarker(event.getBlock())) {
			event.setCancelled(true);
		}
	}

	/**
	 * Prevents water or lava from flowing into grave markers.
	 *
	 * @param event Block from-to event
	 */
	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onBlockFromTo(BlockFromToEvent event) {
		Material type = event.getBlock().getType();
		if (type != Material.WATER && type != Material.LAVA) {
			return;
		}

		if (isProtectedGraveMarker(event.getToBlock())) {
			event.setCancelled(true);
		}
	}

	/**
	 * Prevents bucket emptying into protected grave blocks.
	 *
	 * @param event Player bucket empty event
	 */
	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onPlayerBucketEmpty(PlayerBucketEmptyEvent event) {
		if (isProtectedGraveMarker(event.getBlock())) {
			event.setCancelled(true);
		}
	}

	/**
	 * Prevents pistons from pushing grave markers or affecting them nearby.
	 *
	 * @param event Block piston extend event
	 */
	@SuppressWarnings("deprecation")
	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onPistonExtend(BlockPistonExtendEvent event) {
		for (Block block : event.getBlocks()) {
			if (isProtectedGraveMarker(block)) {
				event.setCancelled(true);
				return;
			}
		}

		if (pistonWouldAffectProtected(event.getBlock(), event.getLength())) {
			event.setCancelled(true);
		}
	}

	/**
	 * Prevents pistons from retracting grave markers or affecting them nearby.
	 *
	 * @param event Block piston retract event
	 */
	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onPistonRetract(BlockPistonRetractEvent event) {
		for (Block block : event.getBlocks()) {
			if (isProtectedGraveMarker(block)) {
				event.setCancelled(true);
				return;
			}
		}

		if (pistonWouldAffectProtected(event.getBlock(), Math.max(1, event.getBlocks().size()))) {
			event.setCancelled(true);
		}
	}

	/**
	 * Prevents physics updates from removing or changing grave markers.
	 *
	 * @param event Block physics event
	 */
	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onPhysics(BlockPhysicsEvent event) {
		Block block = event.getBlock();
		if (!isProtectedGraveMarker(block)) {
			return;
		}

		event.setCancelled(true);

		restoreIfRemovedNextTick(block);
	}

	/**
	 * Checks whether a block has grave protection metadata.
	 *
	 * @param block Block
	 * @return true if protected
	 */
	private boolean isProtected(Block block) {
		if (block == null) {
			return false;
		}

		return MiscUtils.getInstance().getBlockMeta(block, "Grave") != null || block.hasMetadata("Grave");
	}

	/**
	 * Gets a grave from a block's metadata.
	 *
	 * @param block Block
	 * @return Grave or null
	 */
	private Grave getGrave(Block block) {
		if (block == null) {
			return null;
		}

		Object obj = MiscUtils.getInstance().getBlockMeta(block, "Grave");
		if (obj instanceof Grave) {
			return (Grave) obj;
		}

		return null;
	}

	/**
	 * Checks whether a block is a piston base.
	 *
	 * @param block Block
	 * @return true if piston base
	 */
	private boolean isPistonBase(Block block) {
		if (block == null) {
			return false;
		}

		Material type = block.getType();
		return type == Material.PISTON || type == Material.STICKY_PISTON;
	}

	/**
	 * Checks whether a material is any supported grave marker.
	 *
	 * @param type Material
	 * @return true if grave marker
	 */
	private boolean isAnyGraveMarker(Material type) {
		return type == Material.PLAYER_HEAD || type == Material.BARRIER || type == Material.CHEST;
	}

	/**
	 * Checks whether a block is a protected grave marker.
	 *
	 * @param block Block
	 * @return true if protected grave marker
	 */
	private boolean isProtectedGraveMarker(Block block) {
		if (block == null) {
			return false;
		}

		if (!isAnyGraveMarker(block.getType())) {
			return false;
		}

		Grave grave = getGrave(block);
		return grave != null && grave.isValid() && isProtected(block);
	}

	/**
	 * Checks whether piston movement would affect any protected grave marker.
	 *
	 * @param pistonBase        Piston base block
	 * @param extendLengthGuess Guess for extend distance
	 * @return true if a protected grave could be affected
	 */
	private boolean pistonWouldAffectProtected(Block pistonBase, int extendLengthGuess) {
		if (!isPistonBase(pistonBase)) {
			return false;
		}

		if (!(pistonBase.getBlockData() instanceof Directional)) {
			return false;
		}

		Directional data = (Directional) pistonBase.getBlockData();
		int max = Math.min(12, Math.max(1, extendLengthGuess));

		for (int i = 1; i <= max + 1; i++) {
			Block front = pistonBase.getRelative(data.getFacing(), i);
			if (isProtectedGraveMarker(front)) {
				return true;
			}
		}

		Block headPos = pistonBase.getRelative(data.getFacing(), 1);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dz = -1; dz <= 1; dz++) {
					Block near = headPos.getRelative(dx, dy, dz);
					if (isProtectedGraveMarker(near)) {
						return true;
					}
				}
			}
		}

		return false;
	}

	/**
	 * Restores a grave marker block on the next tick if it was removed.
	 *
	 * @param block    Block
	 */
	private void restoreIfRemovedNextTick(final Block block) {
		final Grave grave = getGrave(block);
		if (grave == null) {
			return;
		}

		plugin.getBukkitScheduler().runTask(plugin, () -> {
			// The grave may have been claimed/removed since the physics event.
			// Recovery checks its live state before restoring either air or fluids.
			grave.inspectAndRecoverMarker();
		}, block.getLocation());
	}
}
