package com.zestiex.orbitalstasis.purpur.data;

import java.util.Objects;
import java.util.UUID;

/**
 * Persistent metadata for a single fishing-rod or goat-horn stasis chamber binding.
 */
public record PurpurChamberData(String worldKey, String worldName, BlockPosKey platePos, UUID ownerUuid) {
	public PurpurChamberData {
		Objects.requireNonNull(worldKey, "worldKey");
		Objects.requireNonNull(worldName, "worldName");
		Objects.requireNonNull(platePos, "platePos");
		Objects.requireNonNull(ownerUuid, "ownerUuid");
	}

	public PlateLocationKey plateKey() {
		return new PlateLocationKey(this.worldKey, this.platePos);
	}
}
