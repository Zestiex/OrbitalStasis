package com.zestiex.orbitalstasis.bridge;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.phys.AABB;

/**
 * Bridge interface implemented by {@code BasePressurePlateBlockMixin} so server-side orchestration
 * can inspect, force, and refresh pressure plate states without access wideners.
 */
public interface PressurePlateAccess {
	int orbitalStasis$getSignalForState(BlockState state);

	BlockState orbitalStasis$setSignalForState(BlockState state, int signal);

	void orbitalStasis$updateNeighbours(Level level, BlockPos pos);

	BlockSetType orbitalStasis$getBlockSetType();

	void orbitalStasis$refreshPlateState(Level level, BlockPos pos, BlockState state);

	AABB orbitalStasis$getTouchAabb();
}
