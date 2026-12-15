package com.zestiex.orbitalstasis.purpur.data;

import org.bukkit.Location;
import org.bukkit.block.Block;

/**
 * Immutable block coordinate key with chunk coordinate helpers.
 */
public record BlockPosKey(int x, int y, int z) {
	public static BlockPosKey of(Block block) {
		return new BlockPosKey(block.getX(), block.getY(), block.getZ());
	}

	public static BlockPosKey of(Location location) {
		return new BlockPosKey(location.getBlockX(), location.getBlockY(), location.getBlockZ());
	}

	public int chunkX() {
		return this.x >> 4;
	}

	public int chunkZ() {
		return this.z >> 4;
	}
}
