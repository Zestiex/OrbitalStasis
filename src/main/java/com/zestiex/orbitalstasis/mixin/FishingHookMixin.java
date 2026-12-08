package com.zestiex.orbitalstasis.mixin;

import com.zestiex.orbitalstasis.bridge.FishingHookHandTracker;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FishingHook;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Stores which {@link InteractionHand} cast a {@link FishingHook}.
 */
@Mixin(FishingHook.class)
public abstract class FishingHookMixin implements FishingHookHandTracker {
	@Unique
	private @Nullable InteractionHand orbitalStasis$castHand;

	@Override
	public @Nullable InteractionHand orbitalStasis$getCastHand() {
		return this.orbitalStasis$castHand;
	}

	@Override
	public void orbitalStasis$setCastHand(@Nullable InteractionHand hand) {
		this.orbitalStasis$castHand = hand;
	}
}
