package com.zestiex.orbitalstasis.mixin;

import com.zestiex.orbitalstasis.bridge.FishingHookHandTracker;
import com.zestiex.orbitalstasis.core.ChamberManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tracks which {@link InteractionHand} cast a {@link FishingHook} and drives the 25-tick (1.25s)
 * settle timer before binding the bobber to a pressure plate.
 */
@Mixin(FishingHook.class)
public abstract class FishingHookMixin implements FishingHookHandTracker {
	@Unique
	private @Nullable InteractionHand orbitalStasis$castHand;

	@Unique
	private @Nullable BlockPos orbitalStasis$pendingPlatePos;

	@Unique
	private int orbitalStasis$plateContactTicks;

	@Override
	public @Nullable InteractionHand orbitalStasis$getCastHand() {
		return this.orbitalStasis$castHand;
	}

	@Override
	public void orbitalStasis$setCastHand(@Nullable InteractionHand hand) {
		this.orbitalStasis$castHand = hand;
	}

	/**
	 * Checks pressure plate bounding-box intersection directly on every server tick and binds the
	 * bobber once it has rested on the same plate for {@link ChamberManager#BIND_DELAY_TICKS} ticks.
	 */
	@Inject(method = "tick", at = @At("RETURN"))
	private void orbitalStasis$onTickReturn(CallbackInfo ci) {
		FishingHook self = (FishingHook) (Object) this;
		if (self.isRemoved() || !(self.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		if (!(self.getPlayerOwner() instanceof ServerPlayer player)) {
			this.orbitalStasis$pendingPlatePos = null;
			this.orbitalStasis$plateContactTicks = 0;
			return;
		}
		boolean requireCrouch = ChamberManager.isCrouchToBindRequired(serverLevel.getServer());
		boolean crouching = ChamberManager.isPlayerCrouching(player);
		if ((requireCrouch && !crouching)
				|| !ChamberManager.hasBindableFishingRod(serverLevel.getServer(), player, this.orbitalStasis$castHand)) {
			this.orbitalStasis$pendingPlatePos = null;
			this.orbitalStasis$plateContactTicks = 0;
			return;
		}

		BlockPos currentPos = ChamberManager.findPlateForEntity(
				serverLevel,
				self.blockPosition(),
				self.getY(),
				self.getBoundingBox(),
				this.orbitalStasis$pendingPlatePos
		);
		int nextTicks = ChamberManager.nextBindTickCount(
				this.orbitalStasis$pendingPlatePos,
				this.orbitalStasis$plateContactTicks,
				currentPos,
				requireCrouch,
				crouching
		);
		this.orbitalStasis$pendingPlatePos = currentPos;
		this.orbitalStasis$plateContactTicks = nextTicks;

		if (currentPos != null && ChamberManager.isBindReady(nextTicks)) {
			BlockState state = serverLevel.getBlockState(currentPos);
			if (state.getBlock() instanceof BasePressurePlateBlock plate) {
				ChamberManager.tryBindBobberToPlate(serverLevel, currentPos, state, plate, self);
			}
			this.orbitalStasis$pendingPlatePos = null;
			this.orbitalStasis$plateContactTicks = 0;
		}
	}
}
