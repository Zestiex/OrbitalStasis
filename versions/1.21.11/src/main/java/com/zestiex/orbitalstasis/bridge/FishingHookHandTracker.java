package com.zestiex.orbitalstasis.bridge;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import org.jspecify.annotations.Nullable;

/**
 * Bridge interface implemented by {@code FishingHookMixin} to remember which hand cast the bobber
 * and record per-tick contact with pressure plates while waiting for the bind delay.
 */
public interface FishingHookHandTracker {
	@Nullable InteractionHand orbitalStasis$getCastHand();

	void orbitalStasis$setCastHand(@Nullable InteractionHand hand);

	void orbitalStasis$recordPlateContact(BlockPos pos);
}
