package com.zestiex.orbitalstasis.purpur.listener;

import com.zestiex.orbitalstasis.purpur.core.PurpurChamberManager;
import com.zestiex.orbitalstasis.purpur.util.ItemTagHelper;
import com.zestiex.orbitalstasis.purpur.util.PlateGeometry;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Bukkit/Paper event listener driving fishing-rod and goat-horn binding, wireless recall,
 * pressure plate locking, orphan cleanup, and chunk-load deferred plate unlocks.
 */
public final class StasisEventListener implements Listener {
	private final Plugin plugin;
	private final PurpurChamberManager manager;
	private final ItemTagHelper itemTagHelper;

	public StasisEventListener(Plugin plugin, PurpurChamberManager manager, ItemTagHelper itemTagHelper) {
		this.plugin = plugin;
		this.manager = manager;
		this.itemTagHelper = itemTagHelper;
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onPlayerFish(PlayerFishEvent event) {
		FishHook hook = event.getHook();
		if (event.getState() == PlayerFishEvent.State.FISHING) {
			this.manager.trackHook(hook, event.getPlayer().getUniqueId(), event.getHand());
		} else if (!hook.isValid()) {
			this.manager.untrackHook(hook.getUniqueId());
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onItemSpawn(ItemSpawnEvent event) {
		this.manager.trackHornItem(event.getEntity());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onPlayerDropItem(PlayerDropItemEvent event) {
		this.manager.trackHornItem(event.getItemDrop());
	}

	/**
	 * Note: {@code ignoreCancelled} must remain {@code false} because Bukkit fires
	 * {@link Action#RIGHT_CLICK_AIR} with {@code isCancelled() == true} by default; instead we
	 * check {@code event.useItemInHand() == Event.Result.DENY}.
	 */
	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
	public void onPlayerInteract(PlayerInteractEvent event) {
		Action action = event.getAction();
		if (action == Action.PHYSICAL) {
			Block clicked = event.getClickedBlock();
			if (clicked != null && this.manager.isPlateLocked(clicked)) {
				Bukkit.getScheduler().runTask(this.plugin, () -> {
					if (this.manager.isPlateLocked(clicked)) {
						this.manager.forcePlatePowered(clicked);
					}
				});
			}
			return;
		}
		if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
			return;
		}
		if (event.useItemInHand() == Event.Result.DENY) {
			return;
		}
		if (action == Action.RIGHT_CLICK_BLOCK
				&& event.getClickedBlock() != null
				&& !event.getPlayer().isSneaking()
				&& event.getClickedBlock().getType().isInteractable()) {
			return;
		}
		this.manager.handlePlayerUse(event);
	}

	@EventHandler(priority = EventPriority.HIGHEST)
	public void onBlockRedstone(BlockRedstoneEvent event) {
		Block block = event.getBlock();
		if (PlateGeometry.isPressurePlate(block.getType())
				&& this.manager.isPlateLocked(block)
				&& event.getNewCurrent() < 15) {
			event.setNewCurrent(15);
			Bukkit.getScheduler().runTask(this.plugin, () -> {
				if (this.manager.isPlateLocked(block)) {
					this.manager.forcePlatePowered(block);
				}
			});
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onEntityInteract(EntityInteractEvent event) {
		Block block = event.getBlock();
		if (PlateGeometry.isPressurePlate(block.getType()) && this.manager.isPlateLocked(block)) {
			Bukkit.getScheduler().runTask(this.plugin, () -> {
				if (this.manager.isPlateLocked(block)) {
					this.manager.forcePlatePowered(block);
				}
			});
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBlockBreak(BlockBreakEvent event) {
		handlePotentialPlateRemoval(event.getBlock());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBlockExplode(BlockExplodeEvent event) {
		for (Block block : event.blockList()) {
			handlePotentialPlateRemoval(block);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onEntityExplode(EntityExplodeEvent event) {
		for (Block block : event.blockList()) {
			handlePotentialPlateRemoval(block);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onPistonExtend(BlockPistonExtendEvent event) {
		for (Block block : event.getBlocks()) {
			handlePotentialPlateRemoval(block);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onPistonRetract(BlockPistonRetractEvent event) {
		for (Block block : event.getBlocks()) {
			handlePotentialPlateRemoval(block);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBlockFade(BlockFadeEvent event) {
		handlePotentialPlateRemoval(event.getBlock());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBlockBurn(BlockBurnEvent event) {
		handlePotentialPlateRemoval(event.getBlock());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBlockFromTo(BlockFromToEvent event) {
		handlePotentialPlateRemoval(event.getToBlock());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBlockPhysics(BlockPhysicsEvent event) {
		Block block = event.getBlock();
		if ((this.manager.isPlateLocked(block) || this.manager.hasCommandPlate(block))
				&& !PlateGeometry.isPressurePlate(block.getType())) {
			this.manager.onPressurePlateRemoved(block);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onEntityPickupItem(EntityPickupItemEvent event) {
		this.manager.markItemPickedUpOrMerged(event.getItem().getUniqueId());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onInventoryPickupItem(InventoryPickupItemEvent event) {
		this.manager.markItemPickedUpOrMerged(event.getItem().getUniqueId());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onItemMerge(ItemMergeEvent event) {
		this.manager.markItemPickedUpOrMerged(event.getEntity().getUniqueId());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onEntityRemove(EntityRemoveEvent event) {
		Entity entity = event.getEntity();
		if (entity instanceof FishHook) {
			this.manager.untrackHook(entity.getUniqueId());
			return;
		}
		if (!(entity instanceof Item item)) {
			return;
		}

		UUID itemUuid = item.getUniqueId();
		this.manager.untrackHornItem(itemUuid);
		boolean pickedUpOrMerged = this.manager.consumePickedUpOrMerged(itemUuid);
		if (pickedUpOrMerged) {
			return;
		}

		EntityRemoveEvent.Cause cause = event.getCause();
		if (cause == EntityRemoveEvent.Cause.PICKUP
				|| cause == EntityRemoveEvent.Cause.MERGE
				|| cause == EntityRemoveEvent.Cause.UNLOAD
				|| cause == EntityRemoveEvent.Cause.PLAYER_QUIT
				|| cause == EntityRemoveEvent.Cause.TRANSFORMATION) {
			return;
		}

		ItemStack stack = item.getItemStack();
		if (stack.isEmpty() || stack.getType() == Material.AIR) {
			return;
		}
		List<UUID> chamberIds = new ArrayList<>();
		this.itemTagHelper.collectChamberIdsRecursive(stack, chamberIds);
		for (UUID chamberId : chamberIds) {
			this.manager.onItemDestroyed(chamberId);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onChunkLoad(ChunkLoadEvent event) {
		this.manager.onChunkLoad(event.getChunk());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onWorldSave(WorldSaveEvent event) {
		this.manager.saveIfDirty();
	}

	private void handlePotentialPlateRemoval(Block block) {
		if (PlateGeometry.isPressurePlate(block.getType())
				|| this.manager.isPlateLocked(block)
				|| this.manager.hasCommandPlate(block)) {
			this.manager.onPressurePlateRemoved(block);
		}
	}
}
