package com.zestiex.orbitalstasis.purpur.data;

import java.util.Objects;

/**
 * Uniquely identifies a pressure plate block position within a specific world.
 */
public record PlateLocationKey(String worldKey, BlockPosKey pos) {
	public PlateLocationKey {
		Objects.requireNonNull(worldKey, "worldKey");
		Objects.requireNonNull(pos, "pos");
	}
}
