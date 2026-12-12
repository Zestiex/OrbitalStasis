package com.zestiex.orbitalstasis.mixin;

import com.zestiex.orbitalstasis.bridge.ItemEntityRemovalTracker;
import com.zestiex.orbitalstasis.bridge.PressurePlateAccess;
import com.zestiex.orbitalstasis.core.ChamberManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tracks whether an {@link ItemEntity} was picked up by a living entity before removal so
 * mob/player pickups do not trigger orphan unbinding, and drives the 25-tick (1.25s) settle timer
 * when an unbound goat horn rests on a pressure plate.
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
	 * tick) and binds an unbound goat horn after {@link ChamberManager#BIND_DELAY_TICKS} ticks.
	 */
	@Inject(method = "tick", at = @At("RETURN"))
	private void orbitalStasis$onTickReturn(CallbackInfo ci) {
		ItemEntity self = (ItemEntity) (Object) this;
		if (self.isRemoved() || !(self.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		if (!ChamberManager.isUnboundGoatHorn(self.getItem())) {
			this.orbitalStasis$pendingPlatePos = null;
			this.orbitalStasis$plateContactTicks = 0;
			return;
		}

		BlockPos currentPos = orbitalStasis$findIntersectingPlate(serverLevel, self.getBoundingBox());
		int nextTicks = ChamberManager.nextBindTickCount(
				this.orbitalStasis$pendingPlatePos,
				this.orbitalStasis$plateContactTicks,
				currentPos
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

	@Unique
	private @Nullable BlockPos orbitalStasis$findIntersectingPlate(ServerLevel level, AABB bb) {
		BlockPos pending = this.orbitalStasis$pendingPlatePos;
		if (pending != null && orbitalStasis$intersectsPlate(level, pending, bb)) {
			return pending;
		}
		for (BlockPos candidate : BlockPos.betweenClosed(
				Mth.floor(bb.minX),
				Mth.floor(bb.minY),
				Mth.floor(bb.minZ),
				Mth.floor(bb.maxX),
				Mth.floor(bb.maxY),
				Mth.floor(bb.maxZ)
		)) {
			if (orbitalStasis$intersectsPlate(level, candidate, bb)) {
				return candidate.immutable();
			}
		}
		return null;
	}

	@Unique
	private static boolean orbitalStasis$intersectsPlate(ServerLevel level, BlockPos pos, AABB bb) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof BasePressurePlateBlock plate)) {
			return false;
		}
		return bb.intersects(((PressurePlateAccess) plate).orbitalStasis$getTouchAabb().move(pos));
	}
}
