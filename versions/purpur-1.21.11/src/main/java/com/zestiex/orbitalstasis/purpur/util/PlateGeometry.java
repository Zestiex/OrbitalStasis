package com.zestiex.orbitalstasis.purpur.util;

import com.zestiex.orbitalstasis.purpur.data.BlockPosKey;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.Nullable;

/**
 * Geometry and material helpers matching vanilla {@code BasePressurePlateBlock#TOUCH_AABB}
 * ({@code Block.column(14.0, 0.0, 4.0)}) and pressure-plate entity filtering rules.
 */
public final class PlateGeometry {
	public static final double TOUCH_MIN_XZ = 1.0D / 16.0D;
	public static final double TOUCH_MAX_XZ = 15.0D / 16.0D;
	public static final double TOUCH_MIN_Y = 0.0D;
	public static final double TOUCH_MAX_Y = 4.0D / 16.0D;

	private PlateGeometry() {
	}

	public static boolean isPressurePlate(@Nullable Material material) {
		return material != null && Tag.PRESSURE_PLATES.isTagged(material);
	}

	public static boolean isWeightedPlate(@Nullable Material material) {
		return material == Material.LIGHT_WEIGHTED_PRESSURE_PLATE
				|| material == Material.HEAVY_WEIGHTED_PRESSURE_PLATE;
	}

	public static boolean isMobOnlyPlate(@Nullable Material material) {
		return material == Material.STONE_PRESSURE_PLATE
				|| material == Material.POLISHED_BLACKSTONE_PRESSURE_PLATE;
	}

	public static BoundingBox touchBoundingBox(BlockPosKey pos) {
		return new BoundingBox(
				pos.x() + TOUCH_MIN_XZ,
				pos.y() + TOUCH_MIN_Y,
				pos.z() + TOUCH_MIN_XZ,
				pos.x() + TOUCH_MAX_XZ,
				pos.y() + TOUCH_MAX_Y,
				pos.z() + TOUCH_MAX_XZ
		);
	}

	public static boolean intersectsPlateTouchBox(
			int blockX,
			int blockY,
			int blockZ,
			double minX,
			double minY,
			double minZ,
			double maxX,
			double maxY,
			double maxZ
	) {
		return maxX > blockX + TOUCH_MIN_XZ && minX < blockX + TOUCH_MAX_XZ
				&& maxY > blockY + TOUCH_MIN_Y && minY < blockY + TOUCH_MAX_Y
				&& maxZ > blockZ + TOUCH_MIN_XZ && minZ < blockZ + TOUCH_MAX_XZ;
	}

	public static boolean intersectsPlate(World world, BlockPosKey pos, BoundingBox bb) {
		Block block = world.getBlockAt(pos.x(), pos.y(), pos.z());
		if (!isPressurePlate(block.getType())) {
			return false;
		}
		return intersectsPlateTouchBox(
				pos.x(),
				pos.y(),
				pos.z(),
				bb.getMinX(),
				bb.getMinY(),
				bb.getMinZ(),
				bb.getMaxX(),
				bb.getMaxY(),
				bb.getMaxZ()
		);
	}

	public static @Nullable BlockPosKey findIntersectingPlate(
			World world,
			BoundingBox bb,
			@Nullable BlockPosKey preferredPos
	) {
		if (preferredPos != null && intersectsPlate(world, preferredPos, bb)) {
			return preferredPos;
		}
		int minX = (int) Math.floor(bb.getMinX());
		int minY = (int) Math.floor(bb.getMinY());
		int minZ = (int) Math.floor(bb.getMinZ());
		int maxX = (int) Math.floor(bb.getMaxX());
		int maxY = (int) Math.floor(bb.getMaxY());
		int maxZ = (int) Math.floor(bb.getMaxZ());

		for (int x = minX; x <= maxX; x++) {
			for (int y = minY; y <= maxY; y++) {
				for (int z = minZ; z <= maxZ; z++) {
					BlockPosKey candidate = new BlockPosKey(x, y, z);
					if (intersectsPlate(world, candidate, bb)) {
						return candidate;
					}
				}
			}
		}
		return null;
	}

	public static @Nullable BlockPosKey findPlateForEntity(
			World world,
			BlockPosKey entityBlockPos,
			double entityY,
			BoundingBox bb,
			@Nullable BlockPosKey preferredPos
	) {
		BlockPosKey intersecting = findIntersectingPlate(world, bb, preferredPos);
		if (intersecting != null) {
			return intersecting;
		}
		if (entityY <= entityBlockPos.y() + 0.35D
				&& isPressurePlate(world.getBlockAt(entityBlockPos.x(), entityBlockPos.y(), entityBlockPos.z()).getType())) {
			return entityBlockPos;
		}
		return null;
	}
}
