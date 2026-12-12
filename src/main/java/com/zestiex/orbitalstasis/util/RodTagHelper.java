package com.zestiex.orbitalstasis.util;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/**
 * Reads, writes, and clears the chamber UUID inside a bindable item's (fishing rod or goat horn)
 * {@link DataComponents#CUSTOM_DATA} without altering vanilla item appearance, lore, or glint.
 */
public final class RodTagHelper {
	public static final String CHAMBER_ID_KEY = "orbital_stasis_chamber_id";
	private static final int MAX_CONTAINER_DEPTH = 8;

	private RodTagHelper() {
	}

	public static @Nullable UUID readChamberIdFromTag(@Nullable CompoundTag tag) {
		if (tag == null) {
			return null;
		}
		Optional<String> raw = tag.getString(CHAMBER_ID_KEY);
		if (raw.isEmpty()) {
			return null;
		}
		try {
			return UUID.fromString(raw.get());
		} catch (IllegalArgumentException ignored) {
			return null;
		}
	}

	public static void writeChamberIdToTag(CompoundTag tag, UUID chamberId) {
		tag.putString(CHAMBER_ID_KEY, chamberId.toString());
	}

	public static void removeChamberIdFromTag(CompoundTag tag) {
		tag.remove(CHAMBER_ID_KEY);
	}

	public static @Nullable UUID getChamberId(ItemStack stack) {
		if (stack.isEmpty()) {
			return null;
		}
		CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
		if (customData == null || customData.isEmpty()) {
			return null;
		}
		return readChamberIdFromTag(customData.copyTag());
	}

	public static boolean hasChamberId(ItemStack stack) {
		return getChamberId(stack) != null;
	}

	public static void setChamberId(ItemStack stack, UUID chamberId) {
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> writeChamberIdToTag(tag, chamberId));
	}

	public static void clearChamberId(ItemStack stack) {
		if (stack.isEmpty() || !stack.has(DataComponents.CUSTOM_DATA)) {
			return;
		}
		CustomData.update(DataComponents.CUSTOM_DATA, stack, RodTagHelper::removeChamberIdFromTag);
	}

	public static boolean isBindableItem(@Nullable Item item) {
		return item == Items.FISHING_ROD || item == Items.GOAT_HORN;
	}

	public static boolean isBindableItem(ItemStack stack) {
		return !stack.isEmpty() && isBindableItem(stack.getItem());
	}

	/**
	 * Collects bound chamber IDs from a bindable item (fishing rod or goat horn) or any nested
	 * container/bundle stack (such as a shulker box or bundle destroyed intact in the void or by despawn).
	 */
	public static void collectChamberIdsRecursive(ItemStack stack, Collection<UUID> out) {
		collectChamberIdsRecursive(stack, out, 0);
	}

	private static void collectChamberIdsRecursive(ItemStack stack, Collection<UUID> out, int depth) {
		if (stack.isEmpty() || depth > MAX_CONTAINER_DEPTH) {
			return;
		}
		if (isBindableItem(stack)) {
			UUID chamberId = getChamberId(stack);
			if (chamberId != null) {
				out.add(chamberId);
			}
			return;
		}
		ItemContainerContents container = stack.get(DataComponents.CONTAINER);
		if (container != null) {
			container.nonEmptyItemCopyStream().forEach(inner -> collectChamberIdsRecursive(inner, out, depth + 1));
		}
		BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
		if (bundle != null && !bundle.isEmpty()) {
			bundle.itemCopies().forEach(inner -> collectChamberIdsRecursive(inner, out, depth + 1));
		}
	}
}
