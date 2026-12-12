package com.zestiex.orbitalstasis.bridge;

/**
 * Bridge interface implemented by {@code ItemEntityMixin} to distinguish mob/player item pickups
 * from item destruction or despawn when {@code Entity#remove} runs.
 */
public interface ItemEntityRemovalTracker {
	void orbitalStasis$markPickedUp();

	boolean orbitalStasis$wasPickedUp();
}
