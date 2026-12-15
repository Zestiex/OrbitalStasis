package com.zestiex.orbitalstasis.purpur.util;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.BlockState;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Objects;
import java.util.UUID;

/**
 * Reads, writes, and clears the chamber UUID inside a bindable item's (fishing rod or goat horn)
 * {@link PersistentDataContainer} without altering vanilla item appearance, lore, or glint.
 */
public final class ItemTagHelper {
	public static final String CHAMBER_ID_KEY = "orbital_stasis_chamber_id";
	private static final int MAX_CONTAINER_DEPTH = 8;

	private final NamespacedKey chamberIdKey;

	public ItemTagHelper(NamespacedKey chamberIdKey) {
		this.chamberIdKey = Objects.requireNonNull(chamberIdKey, "chamberIdKey");
	}

	public static @Nullable UUID parseChamberId(@Nullable String raw) {
		if (raw == null || raw.isEmpty()) {
			return null;
		}
		try {
			return UUID.fromString(raw);
		} catch (IllegalArgumentException ignored) {
			return null;
		}
	}

	public static boolean isBindableMaterial(@Nullable Material material) {
		return material == Material.FISHING_ROD || material == Material.GOAT_HORN;
	}

	public static boolean isBindableItem(@Nullable ItemStack stack) {
		return stack != null && !stack.isEmpty() && isBindableMaterial(stack.getType());
	}

	public NamespacedKey chamberIdKey() {
		return this.chamberIdKey;
	}

	public @Nullable UUID getChamberId(@Nullable ItemStack stack) {
		if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
			return null;
		}
		ItemMeta meta = stack.getItemMeta();
		if (meta == null) {
			return null;
		}
		String raw = meta.getPersistentDataContainer().get(this.chamberIdKey, PersistentDataType.STRING);
		return parseChamberId(raw);
	}

	public boolean hasChamberId(@Nullable ItemStack stack) {
		return getChamberId(stack) != null;
	}

	public void setChamberId(ItemStack stack, UUID chamberId) {
		if (stack.isEmpty()) {
			return;
		}
		ItemMeta meta = stack.getItemMeta();
		if (meta == null) {
			return;
		}
		meta.getPersistentDataContainer().set(this.chamberIdKey, PersistentDataType.STRING, chamberId.toString());
		stack.setItemMeta(meta);
	}

	public void clearChamberId(@Nullable ItemStack stack) {
		if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
			return;
		}
		ItemMeta meta = stack.getItemMeta();
		if (meta == null) {
			return;
		}
		PersistentDataContainer container = meta.getPersistentDataContainer();
		if (!container.has(this.chamberIdKey, PersistentDataType.STRING)) {
			return;
		}
		container.remove(this.chamberIdKey);
		stack.setItemMeta(meta);
	}

	/**
	 * Collects bound chamber IDs from a bindable item (fishing rod or goat horn) or any nested
	 * container/bundle stack (such as a shulker box or bundle destroyed intact in the void or by despawn).
	 */
	public void collectChamberIdsRecursive(@Nullable ItemStack stack, Collection<UUID> out) {
		collectChamberIdsRecursive(stack, out, 0);
	}

	private void collectChamberIdsRecursive(@Nullable ItemStack stack, Collection<UUID> out, int depth) {
		if (stack == null || stack.isEmpty() || depth > MAX_CONTAINER_DEPTH) {
			return;
		}
		if (isBindableItem(stack)) {
			UUID chamberId = getChamberId(stack);
			if (chamberId != null) {
				out.add(chamberId);
			}
			return;
		}
		if (!stack.hasItemMeta()) {
			return;
		}
		ItemMeta meta = stack.getItemMeta();
		if (meta instanceof BlockStateMeta blockStateMeta) {
			BlockState blockState = blockStateMeta.getBlockState();
			if (blockState instanceof InventoryHolder holder) {
				for (ItemStack inner : holder.getInventory().getContents()) {
					collectChamberIdsRecursive(inner, out, depth + 1);
				}
			}
		}
		if (meta instanceof BundleMeta bundleMeta && bundleMeta.hasItems()) {
			for (ItemStack inner : bundleMeta.getItems()) {
				collectChamberIdsRecursive(inner, out, depth + 1);
			}
		}
	}
}
