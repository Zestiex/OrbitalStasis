package com.zestiex.orbitalstasis.mixin;

import com.zestiex.orbitalstasis.bridge.ItemEntityRemovalTracker;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Tracks whether an {@link ItemEntity} was picked up by a living entity before removal so
 * mob/player pickups do not trigger orphan unbinding.
 */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin implements ItemEntityRemovalTracker {
	@Unique
	private boolean orbitalStasis$pickedUp;

	@Override
	public void orbitalStasis$markPickedUp() {
		this.orbitalStasis$pickedUp = true;
	}

	@Override
	public boolean orbitalStasis$wasPickedUp() {
		return this.orbitalStasis$pickedUp;
	}
}
