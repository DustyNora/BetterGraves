package com.dustynora.bettergraves.graves;

/**
 * Represents the visual representation used for a grave.
 */
public enum GraveDisplayType {

	/**
	 * Uses a player head (skull block) as the grave marker.
	 */
	PLAYER_HEAD,

	/**
	 * Uses a Paper Mannequin with the player skin and stored equipment when available.
	 * Earlier 1.21.x servers use a player-head display fallback.
	 */
	DISPLAY_ENTITY,

	/**
	 * Uses a chest block as the grave marker.
	 */
	CHEST
}