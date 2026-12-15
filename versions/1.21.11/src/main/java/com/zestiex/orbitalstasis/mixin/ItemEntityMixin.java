package com.zestiex.orbitalstasis.mixin;

import com.zestiex.orbitalstasis.bridge.ItemEntityRemovalTracker;
import com.zestiex.orbitalstasis.core.ChamberManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tracks whether an {@link ItemEntity} was picked up by a living entity before removal so
 * mob/player pickups do not trigger orphan unbinding, and drives the 25-tick (1.25s) settle timer
 * when an unbound or stale-tagged goat horn rests on a pressure plate.
 */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin implements ItemEntityRemovalTracker {
	@Unique
	private boolean orbitalStasis$pickedUp;

	@Unique
	private @Nullable BlockPos orbitalStasis$pendingPlatePos;

	@Unique
	private int orbitalStasis$plateContactTicks;

	@Override
	public void orbitalStasis$markPickedUp() {
		this.orbitalStasis$pickedUp = true;
	}

	@Override
	public boolean orbitalStasis$wasPickedUp() {
		return this.orbitalStasis$pickedUp;
	}

	/**
	 * Checks pressure plate bounding-box intersection directly on every server tick (since
	 * stationary {@link ItemEntity} instances only invoke {@code applyEffectsFromBlocks()} every 4th
	 * tick) and binds a bindable goat horn after {@link ChamberManager#BIND_DELAY_TICKS} ticks.
	 */
	@Inject(method = "tick", at = @At("RETURN"))
	private void orbitalStasis$onTickReturn(CallbackInfo ci) {
		ItemEntity self = (ItemEntity) (Object) this;
		if (self.isRemoved() || !(self.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		if (!ChamberManager.isBindableGoatHorn(serverLevel.getServer(), self.getItem())) {
			this.orbitalStasis$pendingPlatePos = null;
			this.orbitalStasis$plateContactTicks = 0;
			return;
		}
		boolean requireCrouch = ChamberManager.isCrouchToBindRequired(serverLevel.getServer());
		boolean crouching = false;
		if (requireCrouch) {
			if (!(self.getOwner() instanceof ServerPlayer ownerPlayer)
					|| ownerPlayer.level() != serverLevel
					|| !ChamberManager.isPlayerCrouching(ownerPlayer)) {
				this.orbitalStasis$pendingPlatePos = null;
				this.orbitalStasis$plateContactTicks = 0;
				return;
			}
			crouching = true;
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
				!requireCrouch || crouching
		);
		this.orbitalStasis$pendingPlatePos = currentPos;
		this.orbitalStasis$plateContactTicks = nextTicks;

		if (currentPos != null && ChamberManager.isBindReady(nextTicks)) {
			BlockState state = serverLevel.getBlockState(currentPos);
			if (state.getBlock() instanceof BasePressurePlateBlock plate) {
				ChamberManager.tryBindGoatHornToPlate(serverLevel, currentPos, state, plate, self);
			}
			this.orbitalStasis$pendingPlatePos = null;
			this.orbitalStasis$plateContactTicks = 0;
		}
	}
}
