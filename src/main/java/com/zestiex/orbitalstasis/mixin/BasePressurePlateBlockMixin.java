package com.zestiex.orbitalstasis.mixin;

import com.zestiex.orbitalstasis.bridge.FishingHookHandTracker;
import com.zestiex.orbitalstasis.bridge.PressurePlateAccess;
import com.zestiex.orbitalstasis.core.ChamberManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts pressure plate entity collisions, scheduled unpower ticks, and state updates
 * to bind fishing bobbers and hold bound plates powered without marker entities.
 */
@Mixin(BasePressurePlateBlock.class)
public abstract class BasePressurePlateBlockMixin implements PressurePlateAccess {
	@Shadow
	@Final
	protected static AABB TOUCH_AABB;

	@Shadow
	@Final
	protected BlockSetType type;

	@Shadow
	protected abstract int getSignalForState(BlockState state);

	@Shadow
	protected abstract BlockState setSignalForState(BlockState state, int signal);

	@Shadow
	protected abstract void updateNeighbours(Level level, BlockPos pos);

	@Shadow
	private void checkPressed(@Nullable Entity entity, Level level, BlockPos pos, BlockState state, int oldSignal) {
		throw new AssertionError();
	}

	@Override
	public int orbitalStasis$getSignalForState(BlockState state) {
		return this.getSignalForState(state);
	}

	@Override
	public BlockState orbitalStasis$setSignalForState(BlockState state, int signal) {
		return this.setSignalForState(state, signal);
	}

	@Override
	public void orbitalStasis$updateNeighbours(Level level, BlockPos pos) {
		this.updateNeighbours(level, pos);
	}

	@Override
	public BlockSetType orbitalStasis$getBlockSetType() {
		return this.type;
	}

	@Override
	public void orbitalStasis$refreshPlateState(Level level, BlockPos pos, BlockState state) {
		this.checkPressed(null, level, pos, state, this.getSignalForState(state));
	}

	@Override
	public AABB orbitalStasis$getTouchAabb() {
		return TOUCH_AABB;
	}

	/**
	 * Records per-tick contact between a fishing bobber and this pressure plate while letting
	 * vanilla entity-inside behavior run naturally; {@link FishingHookMixin} binds the chamber once
	 * the bobber rests on the plate for {@link ChamberManager#BIND_DELAY_TICKS} ticks.
	 */
	@Inject(method = "entityInside", at = @At("HEAD"))
	private void orbitalStasis$onEntityInside(
			BlockState state,
			Level level,
			BlockPos pos,
			Entity entity,
			InsideBlockEffectApplier applier,
			boolean isPrecise,
			CallbackInfo ci
	) {
		if (level instanceof ServerLevel
				&& entity instanceof FishingHook hook
				&& !hook.isRemoved()
				&& hook.getBoundingBox().intersects(TOUCH_AABB.move(pos))) {
			((FishingHookHandTracker) hook).orbitalStasis$recordPlateContact(pos);
		}
	}

	/**
	 * Cancels scheduled unpower ticks while this pressure plate is locked by an active chamber.
	 */
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void orbitalStasis$preventScheduledUnpower(
			BlockState state,
			ServerLevel level,
			BlockPos pos,
			RandomSource random,
			CallbackInfo ci
	) {
		if (ChamberManager.isPlateLocked(level, pos)) {
			if (this.getSignalForState(state) != 15) {
				ChamberManager.forcePlatePowered(level, pos, state, (BasePressurePlateBlock) (Object) this);
			}
			ci.cancel();
		}
	}

	/**
	 * Cancels vanilla pressure plate state recalculation while locked so the plate stays forced
	 * at full power until explicitly unbound.
	 */
	@Inject(method = "checkPressed", at = @At("HEAD"), cancellable = true)
	private void orbitalStasis$keepPlatePowered(
			@Nullable Entity entity,
			Level level,
			BlockPos pos,
			BlockState state,
			int oldSignal,
			CallbackInfo ci
	) {
		if (level instanceof ServerLevel serverLevel && ChamberManager.isPlateLocked(serverLevel, pos)) {
			if (this.getSignalForState(state) != 15) {
				ChamberManager.forcePlatePowered(serverLevel, pos, state, (BasePressurePlateBlock) (Object) this);
			}
			ci.cancel();
		}
	}
}
