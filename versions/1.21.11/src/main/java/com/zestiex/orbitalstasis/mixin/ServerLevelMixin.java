package com.zestiex.orbitalstasis.mixin;

import com.zestiex.orbitalstasis.core.ChamberManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Listens to every server-side block state transition via
 * {@link ServerLevel#updatePOIOnBlockStateChange(BlockPos, BlockState, BlockState)} (invoked at
 * the tail of {@code Level#setBlock}) to immediately unbind chambers when a pressure plate is
 * mined, exploded, piston-broken, detached, or replaced.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
	/**
	 * Removes all chamber bindings for {@code pos} when a pressure plate block is replaced by a
	 * different block (while ignoring property-only changes like {@code POWERED} / {@code POWER}).
	 */
	@Inject(method = "updatePOIOnBlockStateChange", at = @At("HEAD"))
	private void orbitalStasis$onBlockStateChange(
			BlockPos pos,
			BlockState oldState,
			BlockState newState,
			CallbackInfo ci
	) {
		if (oldState.getBlock() instanceof BasePressurePlateBlock && !newState.is(oldState.getBlock())) {
			ChamberManager.onPressurePlateRemoved((ServerLevel) (Object) this, pos);
		}
	}
}
