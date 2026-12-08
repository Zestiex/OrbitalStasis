package com.zestiex.orbitalstasis.mixin;

import com.zestiex.orbitalstasis.bridge.ItemEntityRemovalTracker;
import com.zestiex.orbitalstasis.core.ChamberManager;
import com.zestiex.orbitalstasis.util.RodTagHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Intercepts {@link Entity#remove(Entity.RemovalReason)} at {@code HEAD} to unbind stasis chambers
 * when an {@link ItemEntity} carrying a bound fishing rod (or a container/bundle holding one) is
 * destroyed by lava, fire, cactus, explosions, the void, or 5-minute despawn.
 */
@Mixin(Entity.class)
public abstract class EntityMixin {
	/**
	 * Ignores chunk unloads, dimension changes, hopper/player pickups (which empty the stack before
	 * {@code discard()}), and mob pickups (tracked via {@link LivingEntityMixin}). For genuine item
	 * destruction, extracts any bound chamber IDs and releases the corresponding pressure plates.
	 */
	@Inject(method = "remove", at = @At("HEAD"))
	private void orbitalStasis$onEntityRemove(Entity.RemovalReason reason, CallbackInfo ci) {
		if (!((Object) this instanceof ItemEntity itemEntity)) {
			return;
		}
		if (itemEntity.isRemoved() || !reason.shouldDestroy()) {
			return;
		}
		if (!(itemEntity.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		if (((ItemEntityRemovalTracker) itemEntity).orbitalStasis$wasPickedUp()) {
			return;
		}

		ItemStack stack = itemEntity.getItem();
		if (stack.isEmpty()) {
			return;
		}

		List<UUID> chamberIds = new ArrayList<>();
		RodTagHelper.collectChamberIdsRecursive(stack, chamberIds);
		for (UUID chamberId : chamberIds) {
			ChamberManager.onRodDestroyed(serverLevel.getServer(), chamberId);
		}
	}
}
