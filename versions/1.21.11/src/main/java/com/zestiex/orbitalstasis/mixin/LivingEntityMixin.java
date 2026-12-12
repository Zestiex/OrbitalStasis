package com.zestiex.orbitalstasis.mixin;

import com.zestiex.orbitalstasis.bridge.ItemEntityRemovalTracker;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Marks {@link net.minecraft.world.entity.item.ItemEntity} instances as picked up whenever
 * {@link LivingEntity#take(Entity, int)} runs (covering players as well as allays, dolphins,
 * foxes, piglins, and villagers that discard the {@code ItemEntity} without emptying its stack).
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	/**
	 * Flags the target {@code ItemEntity} before {@code discard()} runs so {@code EntityMixin}
	 * knows the stack entered an inventory rather than being destroyed.
	 */
	@Inject(method = "take", at = @At("HEAD"))
	private void orbitalStasis$onTakeItem(Entity entity, int amount, CallbackInfo ci) {
		if (entity instanceof ItemEntityRemovalTracker tracker) {
			tracker.orbitalStasis$markPickedUp();
		}
	}
}
