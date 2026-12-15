package com.zestiex.orbitalstasis.purpur.core;

import com.zestiex.orbitalstasis.purpur.data.BlockPosKey;
import com.zestiex.orbitalstasis.purpur.data.ChamberRegistry;
import com.zestiex.orbitalstasis.purpur.data.PlateLocationKey;
import com.zestiex.orbitalstasis.purpur.data.PurpurChamberData;
import com.zestiex.orbitalstasis.purpur.data.PurpurCommandPlateData;
import com.zestiex.orbitalstasis.purpur.util.ItemTagHelper;
import com.zestiex.orbitalstasis.purpur.util.PlateGeometry;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.AnaloguePowerable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Powerable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import java.util.logging.Level;

/**
 * Coordinates binding fishing rods and goat horns to pressure plates on Purpur/Paper, enforcing
 * locked plate states without marker entities, managing 10-tick on-demand chunk recall tickets,
 * and cleaning up orphaned links.
 */
public final class PurpurChamberManager {
	public static final int BIND_DELAY_TICKS = 25;
	public static final float BIND_CLICK_PITCH = 1.4F;
	public static final int RECALL_TICKET_DURATION_TICKS = 10;
	public static final int RECALL_TICKET_RADIUS = 1;
	private static final UUID NIL_UUID = new UUID(0L, 0L);

	private final Plugin plugin;
	private final ChamberRegistry registry;
	private final ItemTagHelper itemTagHelper;
	private final Path storagePath;

	private final Map<UUID, TrackedHook> trackedHooks = new HashMap<>();
	private final Map<UUID, TrackedHorn> trackedHorns = new HashMap<>();
	private final Set<UUID> pickedUpOrMergedItems = new HashSet<>();
	private final Map<ChunkTicketKey, ActiveRecallTicket> activeTickets = new HashMap<>();
	private final Map<ChunkTicketKey, Integer> ticketRefCounts = new HashMap<>();

	public PurpurChamberManager(
			Plugin plugin,
			ChamberRegistry registry,
			ItemTagHelper itemTagHelper,
			Path storagePath
	) {
		this.plugin = plugin;
		this.registry = registry;
		this.itemTagHelper = itemTagHelper;
		this.storagePath = storagePath;
	}

	public static int nextBindTickCount(
			@Nullable BlockPosKey previousPos,
			int previousTicks,
			@Nullable BlockPosKey currentPos
	) {
		if (currentPos == null) {
			return 0;
		}
		return currentPos.equals(previousPos) ? previousTicks + 1 : 1;
	}

	public static int nextBindTickCount(
			@Nullable BlockPosKey previousPos,
			int previousTicks,
			@Nullable BlockPosKey currentPos,
			boolean sneaking
	) {
		return nextBindTickCount(previousPos, previousTicks, currentPos, true, sneaking);
	}

	public static int nextBindTickCount(
			@Nullable BlockPosKey previousPos,
			int previousTicks,
			@Nullable BlockPosKey currentPos,
			boolean requireCrouch,
			boolean crouching
	) {
		if (requireCrouch && !crouching) {
			return 0;
		}
		return nextBindTickCount(previousPos, previousTicks, currentPos);
	}

	public boolean isCrouchToBindRequired() {
		return this.registry.isCrouchToBind();
	}

	public static boolean isBindReady(int contactTicks) {
		return contactTicks >= BIND_DELAY_TICKS;
	}

	public static boolean isBindableFishingRod(
			@Nullable Material material,
			@Nullable UUID chamberId,
			Predicate<UUID> isChamberActive
	) {
		return material == Material.FISHING_ROD && (chamberId == null || !isChamberActive.test(chamberId));
	}

	public static boolean isBindableGoatHorn(
			@Nullable Material material,
			int amount,
			@Nullable UUID chamberId,
			Predicate<UUID> isChamberActive
	) {
		return material == Material.GOAT_HORN && amount == 1 && (chamberId == null || !isChamberActive.test(chamberId));
	}

	public boolean isBindableFishingRod(@Nullable ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		return isBindableFishingRod(stack.getType(), this.itemTagHelper.getChamberId(stack), this.registry::hasChamber);
	}

	public boolean isBindableGoatHorn(@Nullable ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		return isBindableGoatHorn(
				stack.getType(),
				stack.getAmount(),
				this.itemTagHelper.getChamberId(stack),
				this.registry::hasChamber
		);
	}

	public void trackHook(FishHook hook, UUID ownerUuid, @Nullable EquipmentSlot castHand) {
		this.trackedHooks.put(hook.getUniqueId(), new TrackedHook(ownerUuid, castHand));
	}

	public void untrackHook(UUID hookUuid) {
		this.trackedHooks.remove(hookUuid);
	}

	public static boolean shouldTrackHornItem(boolean dead, @Nullable Material material) {
		return !dead && material == Material.GOAT_HORN;
	}

	public void trackHornItem(Item item) {
		if (shouldTrackHornItem(item.isDead(), item.getItemStack().getType())) {
			this.trackedHorns.putIfAbsent(item.getUniqueId(), new TrackedHorn());
		}
	}

	public void untrackHornItem(UUID itemUuid) {
		this.trackedHorns.remove(itemUuid);
	}

	public void markItemPickedUpOrMerged(UUID itemUuid) {
		this.pickedUpOrMergedItems.add(itemUuid);
	}

	public boolean consumePickedUpOrMerged(UUID itemUuid) {
		return this.pickedUpOrMergedItems.remove(itemUuid);
	}

	public boolean isPlateLocked(Block block) {
		return this.registry.isPlateLocked(plateKey(block));
	}

	public boolean hasCommandPlate(Block block) {
		return this.registry.hasCommandPlateAt(plateKey(block));
	}

	public ChamberRegistry getRegistry() {
		return this.registry;
	}

	public @Nullable Block findStandingPressurePlate(Player player) {
		Block feetBlock = player.getLocation().getBlock();
		if (PlateGeometry.isPressurePlate(feetBlock.getType())) {
			return feetBlock;
		}
		BlockPosKey pos = PlateGeometry.findIntersectingPlate(
				player.getWorld(),
				player.getBoundingBox().expand(0.0D, 0.1D, 0.0D),
				null
		);
		if (pos == null) {
			return null;
		}
		Block block = player.getWorld().getBlockAt(pos.x(), pos.y(), pos.z());
		return PlateGeometry.isPressurePlate(block.getType()) ? block : null;
	}

	public void tick() {
		tickTrackedHooks();
		tickTrackedHorns();
		tickRecallTickets();
		saveIfDirty();
	}

	public void handlePlayerUse(PlayerInteractEvent event) {
		EquipmentSlot hand = event.getHand();
		if (hand != EquipmentSlot.HAND && hand != EquipmentSlot.OFF_HAND) {
			return;
		}
		Player player = event.getPlayer();
		ItemStack stack = player.getInventory().getItem(hand);
		if (stack.isEmpty()) {
			return;
		}

		if (stack.getType() == Material.FISHING_ROD) {
			handleFishingRodUse(event, player, hand, stack);
		} else if (stack.getType() == Material.GOAT_HORN) {
			handleGoatHornUse(player, hand, stack);
		}
	}

	private void handleFishingRodUse(
			PlayerInteractEvent event,
			Player player,
			EquipmentSlot hand,
			ItemStack stack
	) {
		UUID chamberId = this.itemTagHelper.getChamberId(stack);
		if (chamberId == null) {
			return;
		}

		this.itemTagHelper.clearChamberId(stack);
		player.getInventory().setItem(hand, stack);
		player.updateInventory();

		PurpurChamberData chamber = this.registry.removeChamber(chamberId);
		if (chamber == null) {
			player.updateInventory();
			return;
		}

		event.setCancelled(true);
		event.setUseItemInHand(Event.Result.DENY);

		discardMatchingPlayerHooks(player, hand, chamber);

		Location loc = player.getLocation();
		float pitch = 0.4F / (ThreadLocalRandom.current().nextFloat() * 0.4F + 0.8F);
		player.getWorld().playSound(loc, Sound.ENTITY_FISHING_BOBBER_RETRIEVE, SoundCategory.NEUTRAL, 1.0F, pitch);
		player.updateInventory();
		triggerRecall(chamber);
	}

	private void handleGoatHornUse(Player player, EquipmentSlot hand, ItemStack stack) {
		if (player.hasCooldown(Material.GOAT_HORN)) {
			return;
		}
		UUID chamberId = this.itemTagHelper.getChamberId(stack);
		if (chamberId == null) {
			return;
		}

		this.itemTagHelper.clearChamberId(stack);
		player.getInventory().setItem(hand, stack);
		player.updateInventory();

		PurpurChamberData chamber = this.registry.removeChamber(chamberId);
		if (chamber != null) {
			triggerRecall(chamber);
		}
	}

	private void discardMatchingPlayerHooks(Player player, EquipmentSlot hand, PurpurChamberData chamber) {
		UUID playerUuid = player.getUniqueId();
		Iterator<Map.Entry<UUID, TrackedHook>> iterator = this.trackedHooks.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<UUID, TrackedHook> entry = iterator.next();
			TrackedHook tracked = entry.getValue();
			if (!tracked.ownerUuid.equals(playerUuid)) {
				continue;
			}
			Entity entity = Bukkit.getEntity(entry.getKey());
			if (!(entity instanceof FishHook hook) || !hook.isValid()) {
				iterator.remove();
				continue;
			}
			if (tracked.castHand == hand || isHookOnPlate(hook, chamber)) {
				hook.remove();
				iterator.remove();
			}
		}
	}

	private static boolean isHookOnPlate(FishHook hook, PurpurChamberData chamber) {
		World hookWorld = hook.getWorld();
		if (!hookWorld.getKey().toString().equals(chamber.worldKey())) {
			return false;
		}
		BlockPosKey hookBlockPos = BlockPosKey.of(hook.getLocation());
		return hookBlockPos.equals(chamber.platePos())
				|| PlateGeometry.intersectsPlate(hookWorld, chamber.platePos(), hook.getBoundingBox());
	}

	public void triggerRecall(PurpurChamberData chamber) {
		World targetWorld = resolveWorld(chamber.worldKey(), chamber.worldName());
		if (targetWorld == null) {
			return;
		}

		BlockPosKey platePos = chamber.platePos();
		int centerChunkX = platePos.chunkX();
		int centerChunkZ = platePos.chunkZ();
		ChunkTicketKey ticketKey = new ChunkTicketKey(targetWorld.getKey().toString(), targetWorld.getName(), centerChunkX, centerChunkZ);

		ActiveRecallTicket ticket = this.activeTickets.get(ticketKey);
		if (ticket == null) {
			acquireAreaTickets(targetWorld, ticketKey.worldKey, centerChunkX, centerChunkZ);
			ticket = new ActiveRecallTicket(RECALL_TICKET_DURATION_TICKS);
			this.activeTickets.put(ticketKey, ticket);
		} else {
			ticket.remainingTicks = Math.max(ticket.remainingTicks, RECALL_TICKET_DURATION_TICKS);
		}

		if (!this.registry.isPlateLocked(chamber.plateKey())) {
			if (isChunkEntityTicking(targetWorld, centerChunkX, centerChunkZ)) {
				releasePressurePlate(targetWorld, platePos);
			} else {
				ticket.pendingPlateReleases.add(platePos);
			}
		}

		PurpurCommandPlateData commandPlate = this.registry.getCommandPlateAt(chamber.plateKey());
		if (commandPlate != null) {
			if (isChunkEntityTicking(targetWorld, centerChunkX, centerChunkZ)) {
				executeCommandPlate(commandPlate.command());
			} else {
				ticket.pendingCommands.add(new PendingCommand(platePos, commandPlate.command()));
			}
		}
	}

	private void executeCommandPlate(String command) {
		try {
			Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
		} catch (Exception ex) {
			this.plugin.getLogger().log(Level.WARNING, "Failed to execute command plate '" + command + "'", ex);
		}
	}

	public void forcePlatePowered(Block block) {
		if (!PlateGeometry.isPressurePlate(block.getType())) {
			return;
		}
		BlockData data = block.getBlockData();
		if (data instanceof AnaloguePowerable analogue) {
			int oldPower = analogue.getPower();
			int maxPower = Math.min(15, analogue.getMaximumPower());
			if (oldPower != maxPower) {
				analogue.setPower(maxPower);
				block.setBlockData(analogue, true);
				if (oldPower == 0) {
					playPlateSound(block, true);
				}
			}
		} else if (data instanceof Powerable powerable) {
			if (!powerable.isPowered()) {
				powerable.setPowered(true);
				block.setBlockData(powerable, true);
				playPlateSound(block, true);
			}
		}
	}

	public void releasePressurePlate(World world, BlockPosKey pos) {
		PlateLocationKey plateKey = new PlateLocationKey(world.getKey().toString(), pos);
		if (this.registry.isPlateLocked(plateKey)) {
			return;
		}
		Block block = world.getBlockAt(pos.x(), pos.y(), pos.z());
		Material material = block.getType();
		if (!PlateGeometry.isPressurePlate(material)) {
			return;
		}

		int oldSignal = getSignalStrength(block);
		int newSignal = computeEntitySignal(world, pos, material);
		if (newSignal != oldSignal) {
			setSignalStrength(block, newSignal);
			if (oldSignal > 0 && newSignal == 0) {
				playPlateSound(block, false);
			} else if (oldSignal == 0 && newSignal > 0) {
				playPlateSound(block, true);
			}
		}
		if (newSignal > 0) {
			schedulePlateRecheck(world, pos);
		}
	}

	public void onPressurePlateRemoved(Block block) {
		this.registry.removeAllAtPlate(plateKey(block));
	}

	public void onItemDestroyed(UUID chamberId) {
		PurpurChamberData removed = this.registry.removeChamber(chamberId);
		if (removed == null) {
			return;
		}
		PlateLocationKey plateKey = removed.plateKey();
		if (this.registry.isPlateLocked(plateKey)) {
			return;
		}
		World targetWorld = resolveWorld(removed.worldKey(), removed.worldName());
		if (targetWorld == null) {
			return;
		}
		BlockPosKey pos = removed.platePos();
		if (targetWorld.isChunkLoaded(pos.chunkX(), pos.chunkZ())) {
			releasePressurePlate(targetWorld, pos);
		} else {
			this.registry.markPendingUnlock(plateKey);
		}
	}

	public void onChunkLoad(Chunk chunk) {
		World world = chunk.getWorld();
		List<BlockPosKey> pending = this.registry.consumePendingUnlocksInChunk(
				world.getKey().toString(),
				chunk.getX(),
				chunk.getZ()
		);
		for (BlockPosKey pos : pending) {
			releasePressurePlate(world, pos);
		}
		for (Entity entity : chunk.getEntities()) {
			if (entity instanceof Item item) {
				trackHornItem(item);
			}
		}
	}

	public void saveIfDirty() {
		if (!this.registry.isDirty()) {
			return;
		}
		try {
			this.registry.saveToFile(this.storagePath);
		} catch (IOException ex) {
			this.plugin.getLogger().log(Level.WARNING, "Failed to save OrbitalStasis chambers.yml", ex);
		}
	}

	public void shutdown() {
		saveIfDirty();
		for (World world : Bukkit.getWorlds()) {
			world.removePluginChunkTickets(this.plugin);
		}
		this.trackedHooks.clear();
		this.trackedHorns.clear();
		this.pickedUpOrMergedItems.clear();
		this.activeTickets.clear();
		this.ticketRefCounts.clear();
	}

	private void tickTrackedHooks() {
		if (this.trackedHooks.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, TrackedHook>> iterator = this.trackedHooks.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<UUID, TrackedHook> entry = iterator.next();
			Entity entity = Bukkit.getEntity(entry.getKey());
			if (!(entity instanceof FishHook hook) || !hook.isValid()) {
				iterator.remove();
				continue;
			}

			TrackedHook tracked = entry.getValue();
			Player player = Bukkit.getPlayer(tracked.ownerUuid);
			boolean requireCrouch = isCrouchToBindRequired();
			boolean crouching = player != null && player.isSneaking();
			if (player == null
					|| !player.isOnline()
					|| !player.getWorld().equals(hook.getWorld())
					|| (requireCrouch && !crouching)) {
				tracked.pendingPlatePos = null;
				tracked.plateContactTicks = 0;
				continue;
			}

			EquipmentSlot rodHand = findBindableFishingRodHand(player, tracked.castHand);
			if (rodHand == null) {
				tracked.pendingPlatePos = null;
				tracked.plateContactTicks = 0;
				continue;
			}

			BlockPosKey currentPos = PlateGeometry.findPlateForEntity(
					hook.getWorld(),
					BlockPosKey.of(hook.getLocation()),
					hook.getLocation().getY(),
					hook.getBoundingBox(),
					tracked.pendingPlatePos
			);
			int nextTicks = nextBindTickCount(
					tracked.pendingPlatePos,
					tracked.plateContactTicks,
					currentPos,
					requireCrouch,
					crouching
			);
			tracked.pendingPlatePos = currentPos;
			tracked.plateContactTicks = nextTicks;

			if (currentPos != null && isBindReady(nextTicks)) {
				Block block = hook.getWorld().getBlockAt(currentPos.x(), currentPos.y(), currentPos.z());
				if (PlateGeometry.isPressurePlate(block.getType())
						&& tryBindBobberToPlate(block, player, rodHand, hook)) {
					iterator.remove();
				} else {
					tracked.pendingPlatePos = null;
					tracked.plateContactTicks = 0;
				}
			}
		}
	}

	private boolean tryBindBobberToPlate(
			Block plateBlock,
			Player player,
			EquipmentSlot rodHand,
			FishHook hook
	) {
		if (isCrouchToBindRequired() && !player.isSneaking()) {
			return false;
		}
		ItemStack rodStack = player.getInventory().getItem(rodHand);
		if (!isBindableFishingRod(rodStack)) {
			return false;
		}

		UUID chamberId = UUID.randomUUID();
		this.itemTagHelper.setChamberId(rodStack, chamberId);
		player.getInventory().setItem(rodHand, rodStack);

		PurpurChamberData data = new PurpurChamberData(
				plateBlock.getWorld().getKey().toString(),
				plateBlock.getWorld().getName(),
				BlockPosKey.of(plateBlock),
				player.getUniqueId()
		);
		this.registry.putChamber(chamberId, data);

		forcePlatePowered(plateBlock);
		player.getWorld().playSound(
				player.getLocation(),
				Sound.BLOCK_LEVER_CLICK,
				SoundCategory.BLOCKS,
				1.0F,
				BIND_CLICK_PITCH
		);
		hook.remove();
		player.updateInventory();
		return true;
	}

	private void tickTrackedHorns() {
		if (this.trackedHorns.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, TrackedHorn>> iterator = this.trackedHorns.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<UUID, TrackedHorn> entry = iterator.next();
			Entity entity = Bukkit.getEntity(entry.getKey());
			if (!(entity instanceof Item item) || !item.isValid()) {
				iterator.remove();
				continue;
			}
			TrackedHorn tracked = entry.getValue();
			if (!isBindableGoatHorn(item.getItemStack())) {
				tracked.pendingPlatePos = null;
				tracked.plateContactTicks = 0;
				continue;
			}
			boolean requireCrouch = isCrouchToBindRequired();
			boolean crouching = false;
			if (requireCrouch) {
				UUID throwerId = item.getThrower();
				Player thrower = throwerId != null ? Bukkit.getPlayer(throwerId) : null;
				if (thrower == null
						|| !thrower.isOnline()
						|| !thrower.getWorld().equals(item.getWorld())
						|| !thrower.isSneaking()) {
					tracked.pendingPlatePos = null;
					tracked.plateContactTicks = 0;
					continue;
				}
				crouching = true;
			}

			BlockPosKey currentPos = PlateGeometry.findPlateForEntity(
					item.getWorld(),
					BlockPosKey.of(item.getLocation()),
					item.getLocation().getY(),
					item.getBoundingBox(),
					tracked.pendingPlatePos
			);
			int nextTicks = nextBindTickCount(
					tracked.pendingPlatePos,
					tracked.plateContactTicks,
					currentPos,
					requireCrouch,
					!requireCrouch || crouching
			);
			tracked.pendingPlatePos = currentPos;
			tracked.plateContactTicks = nextTicks;

			if (currentPos != null && isBindReady(nextTicks)) {
				Block block = item.getWorld().getBlockAt(currentPos.x(), currentPos.y(), currentPos.z());
				if (PlateGeometry.isPressurePlate(block.getType())) {
					tryBindGoatHornToPlate(block, item);
				}
				tracked.pendingPlatePos = null;
				tracked.plateContactTicks = 0;
			}
		}
	}

	private boolean tryBindGoatHornToPlate(Block plateBlock, Item itemEntity) {
		ItemStack stack = itemEntity.getItemStack();
		if (!itemEntity.isValid() || !isBindableGoatHorn(stack)) {
			return false;
		}
		boolean requireCrouch = isCrouchToBindRequired();
		UUID throwerId = itemEntity.getThrower();
		UUID ownerUuid;
		if (requireCrouch) {
			Player thrower = throwerId != null ? Bukkit.getPlayer(throwerId) : null;
			if (thrower == null
					|| !thrower.isOnline()
					|| !thrower.getWorld().equals(itemEntity.getWorld())
					|| !thrower.isSneaking()) {
				return false;
			}
			ownerUuid = thrower.getUniqueId();
		} else {
			ownerUuid = throwerId != null ? throwerId : NIL_UUID;
		}

		UUID chamberId = UUID.randomUUID();

		ItemStack boundStack = stack.clone();
		this.itemTagHelper.setChamberId(boundStack, chamberId);
		itemEntity.setItemStack(boundStack);

		PurpurChamberData data = new PurpurChamberData(
				plateBlock.getWorld().getKey().toString(),
				plateBlock.getWorld().getName(),
				BlockPosKey.of(plateBlock),
				ownerUuid
		);
		this.registry.putChamber(chamberId, data);

		forcePlatePowered(plateBlock);
		itemEntity.getWorld().playSound(
				itemEntity.getLocation(),
				Sound.BLOCK_LEVER_CLICK,
				SoundCategory.BLOCKS,
				1.0F,
				BIND_CLICK_PITCH
		);
		return true;
	}

	private void tickRecallTickets() {
		if (this.activeTickets.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<ChunkTicketKey, ActiveRecallTicket>> iterator = this.activeTickets.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<ChunkTicketKey, ActiveRecallTicket> entry = iterator.next();
			ChunkTicketKey key = entry.getKey();
			ActiveRecallTicket ticket = entry.getValue();

			World targetWorld = resolveWorld(key.worldKey, key.worldName);
			if (targetWorld == null) {
				releaseAreaTickets(null, key.worldKey, key.chunkX, key.chunkZ);
				iterator.remove();
				continue;
			}

			if (!ticket.pendingPlateReleases.isEmpty()) {
				Iterator<BlockPosKey> posIterator = ticket.pendingPlateReleases.iterator();
				while (posIterator.hasNext()) {
					BlockPosKey platePos = posIterator.next();
					if (isChunkEntityTicking(targetWorld, platePos.chunkX(), platePos.chunkZ())
							|| (ticket.remainingTicks <= RECALL_TICKET_DURATION_TICKS - 2
							&& targetWorld.isChunkLoaded(platePos.chunkX(), platePos.chunkZ()))) {
						releasePressurePlate(targetWorld, platePos);
						posIterator.remove();
					}
				}
			}

			if (!ticket.pendingCommands.isEmpty()) {
				Iterator<PendingCommand> cmdIterator = ticket.pendingCommands.iterator();
				while (cmdIterator.hasNext()) {
					PendingCommand pending = cmdIterator.next();
					if (isChunkEntityTicking(targetWorld, pending.platePos.chunkX(), pending.platePos.chunkZ())
							|| (ticket.remainingTicks <= RECALL_TICKET_DURATION_TICKS - 2
							&& targetWorld.isChunkLoaded(pending.platePos.chunkX(), pending.platePos.chunkZ()))) {
						executeCommandPlate(pending.command);
						cmdIterator.remove();
					}
				}
			}

			ticket.remainingTicks--;
			if (ticket.remainingTicks <= 0) {
				if (!ticket.pendingPlateReleases.isEmpty()) {
					targetWorld.getChunkAt(key.chunkX, key.chunkZ);
					for (BlockPosKey platePos : ticket.pendingPlateReleases) {
						releasePressurePlate(targetWorld, platePos);
					}
					ticket.pendingPlateReleases.clear();
				}
				if (!ticket.pendingCommands.isEmpty()) {
					targetWorld.getChunkAt(key.chunkX, key.chunkZ);
					for (PendingCommand pending : ticket.pendingCommands) {
						executeCommandPlate(pending.command);
					}
					ticket.pendingCommands.clear();
				}
				releaseAreaTickets(targetWorld, key.worldKey, key.chunkX, key.chunkZ);
				iterator.remove();
			}
		}
	}

	private void acquireAreaTickets(World world, String worldKey, int centerChunkX, int centerChunkZ) {
		for (int dx = -RECALL_TICKET_RADIUS; dx <= RECALL_TICKET_RADIUS; dx++) {
			for (int dz = -RECALL_TICKET_RADIUS; dz <= RECALL_TICKET_RADIUS; dz++) {
				int cx = centerChunkX + dx;
				int cz = centerChunkZ + dz;
				ChunkTicketKey chunkKey = new ChunkTicketKey(worldKey, world.getName(), cx, cz);
				int refs = this.ticketRefCounts.getOrDefault(chunkKey, 0);
				if (refs == 0) {
					world.addPluginChunkTicket(cx, cz, this.plugin);
				}
				this.ticketRefCounts.put(chunkKey, refs + 1);
			}
		}
	}

	private void releaseAreaTickets(@Nullable World world, String worldKey, int centerChunkX, int centerChunkZ) {
		for (int dx = -RECALL_TICKET_RADIUS; dx <= RECALL_TICKET_RADIUS; dx++) {
			for (int dz = -RECALL_TICKET_RADIUS; dz <= RECALL_TICKET_RADIUS; dz++) {
				int cx = centerChunkX + dx;
				int cz = centerChunkZ + dz;
				ChunkTicketKey chunkKey = new ChunkTicketKey(worldKey, "", cx, cz);
				Integer refs = this.ticketRefCounts.get(chunkKey);
				if (refs == null) {
					continue;
				}
				if (refs <= 1) {
					this.ticketRefCounts.remove(chunkKey);
					if (world != null) {
						world.removePluginChunkTicket(cx, cz, this.plugin);
					}
				} else {
					this.ticketRefCounts.put(chunkKey, refs - 1);
				}
			}
		}
	}

	private void schedulePlateRecheck(World world, BlockPosKey pos) {
		Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
			if (world.isChunkLoaded(pos.chunkX(), pos.chunkZ())) {
				releasePressurePlate(world, pos);
			}
		}, 20L);
	}

	private @Nullable EquipmentSlot findBindableFishingRodHand(
			Player player,
			@Nullable EquipmentSlot preferredHand
	) {
		if (preferredHand == EquipmentSlot.HAND || preferredHand == EquipmentSlot.OFF_HAND) {
			if (isBindableFishingRod(player.getInventory().getItem(preferredHand))) {
				return preferredHand;
			}
		}
		if (isBindableFishingRod(player.getInventory().getItemInMainHand())) {
			return EquipmentSlot.HAND;
		}
		if (isBindableFishingRod(player.getInventory().getItemInOffHand())) {
			return EquipmentSlot.OFF_HAND;
		}
		return null;
	}

	private static int computeEntitySignal(World world, BlockPosKey pos, Material material) {
		boolean mobOnly = PlateGeometry.isMobOnlyPlate(material);
		int count = 0;
		for (Entity entity : world.getNearbyEntities(PlateGeometry.touchBoundingBox(pos))) {
			if (entity instanceof Player p && p.getGameMode() == GameMode.SPECTATOR) {
				continue;
			}
			if (mobOnly && !(entity instanceof LivingEntity)) {
				continue;
			}
			count++;
		}
		if (count <= 0) {
			return 0;
		}
		if (material == Material.LIGHT_WEIGHTED_PRESSURE_PLATE) {
			return Math.min(15, count);
		}
		if (material == Material.HEAVY_WEIGHTED_PRESSURE_PLATE) {
			return Math.min(15, (count + 9) / 10);
		}
		return 15;
	}

	private static int getSignalStrength(Block block) {
		BlockData data = block.getBlockData();
		if (data instanceof AnaloguePowerable analogue) {
			return analogue.getPower();
		}
		if (data instanceof Powerable powerable) {
			return powerable.isPowered() ? 15 : 0;
		}
		return 0;
	}

	private static void setSignalStrength(Block block, int signal) {
		BlockData data = block.getBlockData();
		if (data instanceof AnaloguePowerable analogue) {
			analogue.setPower(Math.max(0, Math.min(analogue.getMaximumPower(), signal)));
			block.setBlockData(analogue, true);
		} else if (data instanceof Powerable powerable) {
			powerable.setPowered(signal > 0);
			block.setBlockData(powerable, true);
		}
	}

	private static void playPlateSound(Block block, boolean on) {
		Material material = block.getType();
		Sound sound;
		if (PlateGeometry.isWeightedPlate(material)) {
			sound = on ? Sound.BLOCK_METAL_PRESSURE_PLATE_CLICK_ON : Sound.BLOCK_METAL_PRESSURE_PLATE_CLICK_OFF;
		} else if (Tag.WOODEN_PRESSURE_PLATES.isTagged(material)) {
			sound = on ? Sound.BLOCK_WOODEN_PRESSURE_PLATE_CLICK_ON : Sound.BLOCK_WOODEN_PRESSURE_PLATE_CLICK_OFF;
		} else {
			sound = on ? Sound.BLOCK_STONE_PRESSURE_PLATE_CLICK_ON : Sound.BLOCK_STONE_PRESSURE_PLATE_CLICK_OFF;
		}
		block.getWorld().playSound(block.getLocation().add(0.5D, 0.1D, 0.5D), sound, SoundCategory.BLOCKS, 0.3F, on ? 0.8F : 0.7F);
	}

	private static boolean isChunkEntityTicking(World world, int chunkX, int chunkZ) {
		if (!world.isChunkLoaded(chunkX, chunkZ)) {
			return false;
		}
		return world.getChunkAt(chunkX, chunkZ).getLoadLevel() == Chunk.LoadLevel.ENTITY_TICKING;
	}

	private static @Nullable World resolveWorld(String worldKey, String worldName) {
		NamespacedKey key = NamespacedKey.fromString(worldKey);
		if (key != null) {
			World byKey = Bukkit.getWorld(key);
			if (byKey != null) {
				return byKey;
			}
		}
		if (!worldName.isEmpty()) {
			return Bukkit.getWorld(worldName);
		}
		return null;
	}

	private static PlateLocationKey plateKey(Block block) {
		return new PlateLocationKey(block.getWorld().getKey().toString(), BlockPosKey.of(block));
	}

	private static final class TrackedHook {
		final UUID ownerUuid;
		final @Nullable EquipmentSlot castHand;
		@Nullable BlockPosKey pendingPlatePos;
		int plateContactTicks;

		TrackedHook(UUID ownerUuid, @Nullable EquipmentSlot castHand) {
			this.ownerUuid = ownerUuid;
			this.castHand = castHand;
		}
	}

	private static final class TrackedHorn {
		@Nullable BlockPosKey pendingPlatePos;
		int plateContactTicks;
	}

	private static final class ChunkTicketKey {
		final String worldKey;
		final String worldName;
		final int chunkX;
		final int chunkZ;

		ChunkTicketKey(String worldKey, String worldName, int chunkX, int chunkZ) {
			this.worldKey = worldKey;
			this.worldName = worldName;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) {
				return true;
			}
			if (!(obj instanceof ChunkTicketKey other)) {
				return false;
			}
			return this.chunkX == other.chunkX
					&& this.chunkZ == other.chunkZ
					&& this.worldKey.equals(other.worldKey);
		}

		@Override
		public int hashCode() {
			int result = this.worldKey.hashCode();
			result = 31 * result + this.chunkX;
			result = 31 * result + this.chunkZ;
			return result;
		}
	}

	private record PendingCommand(BlockPosKey platePos, String command) {
	}

	private static final class ActiveRecallTicket {
		int remainingTicks;
		final Set<BlockPosKey> pendingPlateReleases = new HashSet<>();
		final List<PendingCommand> pendingCommands = new ArrayList<>();

		ActiveRecallTicket(int remainingTicks) {
			this.remainingTicks = remainingTicks;
		}
	}
}
