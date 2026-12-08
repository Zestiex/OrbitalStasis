package com.zestiex.orbitalstasis.bridge;

import net.minecraft.world.InteractionHand;
import org.jspecify.annotations.Nullable;

/**
 * Bridge interface implemented by {@code FishingHookMixin} to remember which hand cast the bobber,
 * avoiding ambiguity when a player holds fishing rods in both mainhand and offhand.
 */
public interface FishingHookHandTracker {
	@Nullable InteractionHand orbitalStasis$getCastHand();

	void orbitalStasis$setCastHand(@Nullable InteractionHand hand);
}
