package com.zestiex.orbitalstasis.mixin;

import com.zestiex.orbitalstasis.core.ChamberManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WeightedPressurePlateBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ensures weighted pressure plates always report full signal strength (15) when locked by an
 * active stasis chamber binding.
 */
@Mixin(WeightedPressurePlateBlock.class)
public abstract class WeightedPressurePlateBlockMixin {
	/**
	 * Short-circuits {@link WeightedPressurePlateBlock#getSignalStrength(Level, BlockPos)} to 15
	 * whenever the plate is locked in the active chamber registry.
	 */
	@Inject(method = "getSignalStrength", at = @At("HEAD"), cancellable = true)
	private void orbitalStasis$forceMaxWeightedSignal(
			Level level,
			BlockPos pos,
			CallbackInfoReturnable<Integer> cir
	) {
		if (level instanceof ServerLevel serverLevel && ChamberManager.isPlateLocked(serverLevel, pos)) {
			cir.setReturnValue(15);
		}
	}
}
