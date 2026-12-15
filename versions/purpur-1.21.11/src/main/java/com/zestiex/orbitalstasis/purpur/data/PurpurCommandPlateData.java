package com.zestiex.orbitalstasis.purpur.data;

import java.util.Objects;

/**
 * Immutable metadata for a special pressure plate configured to execute a server command on
 * Purpur/Paper when triggered via a bound fishing rod or goat horn.
 */
public record PurpurCommandPlateData(
		String name,
		String worldKey,
		String worldName,
		BlockPosKey platePos,
		String command
) {
	public PurpurCommandPlateData {
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(worldKey, "worldKey");
		Objects.requireNonNull(worldName, "worldName");
		Objects.requireNonNull(platePos, "platePos");
		Objects.requireNonNull(command, "command");
	}

	public PlateLocationKey plateKey() {
		return new PlateLocationKey(this.worldKey, this.platePos);
	}
}
