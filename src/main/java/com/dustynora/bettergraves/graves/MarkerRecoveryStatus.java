package com.dustynora.bettergraves.graves;

/** Result of reconciling a persisted grave with its current world marker. */
public enum MarkerRecoveryStatus {
	/** The expected marker currently occupies the grave location. */
	PRESENT,
	/** The location is replaceable and marker creation has been queued. */
	REPAIR_SCHEDULED,
	/** Another solid block occupies the location; retain the grave record. */
	BLOCKED,
	/** The grave has already been removed or marked destroyed. */
	INACTIVE
}
