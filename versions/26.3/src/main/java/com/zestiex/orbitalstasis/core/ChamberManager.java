package com.zestiex.orbitalstasis.core;

import com.zestiex.orbitalstasis.OrbitalStasisMod;
import com.zestiex.orbitalstasis.bridge.FishingHookHandTracker;
import com.zestiex.orbitalstasis.bridge.PressurePlateAccess;
import com.zestiex.orbitalstasis.data.ChamberData;
import com.zestiex.orbitalstasis.data.CommandPlateData;
import com.zestiex.orbitalstasis.data.PlateKey;
import com.zestiex.orbitalstasis.data.StasisSavedData;
import com.zestiex.orbitalstasis.util.RodTagHelper;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Coordinates binding fishing rods to pressure plates, enforcing locked plate states without
 * marker entities, managing 10-tick on-demand chunk recall tickets, and cleaning up orphaned links.
 *
 * <p>All public methods must run on the main server thread.
 */
public final class ChamberManager {
	/**
	 * Number of consecutive server ticks (25 ticks = 1.25s) a bobber must remain on a pressure
	 * plate before locking the plate, playing the connect click, and discarding the bobber.
	 */
	public static final int BIND_DELAY_TICKS = 25;

	public static final float BIND_CLICK_PITCH = 1.4F;

	public static final int RECALL_TICKET_DURATION_TICKS = 10;

	/**
	 * Radius 2 gives {@code ChunkLevel.byStatus(FullChunkStatus.FULL) - 2 == 31} (entity-ticking level),
	 * matching vanilla's {@code ServerPlayer.placeEnderPearlTicket} so the chamber chunk, adjacent
	 * trapdoor, and suspended ender pearl all tick together.
	 */
	public static final int RECALL_TICKET_RADIUS = 2;

	/**
	 * Non-persistent simulation/loading ticket type ({@code persist() == false}) so no custom entry
	 * needs to be registered into {@code BuiltInRegistries.TICKET_TYPE}.
	 */
	public static final TicketType STASIS_TICKET_TYPE = new TicketType(
			TicketType.NO_TIMEOUT,
			TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE
	);

	private static final UUID NIL_UUID = new UUID(0L, 0L);

	private static final Map<ChunkTicketKey, ActiveRecallTicket> ACTIVE_TICKETS = new HashMap<>();

	private ChamberManager() {
	}

	public static void registerEvents() {
		ServerTickEvents.END_SERVER_TICK.register(ChamberManager::onServerTick);
		ServerChunkEvents.CHUNK_LOAD.register(ChamberManager::onChunkLoad);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> clearRuntimeState());
	}

	public static int nextBindTickCount(
			@Nullable BlockPos previousPos,
			int previousTicks,
			@Nullable BlockPos currentPos
	) {
		if (currentPos == null) {
			return 0;
		}
		return currentPos.equals(previousPos) ? previousTicks + 1 : 1;
	}

	public static int nextBindTickCount(
			@Nullable BlockPos previousPos,
			int previousTicks,
			@Nullable BlockPos currentPos,
			boolean sneaking
	) {
		return nextBindTickCount(previousPos, previousTicks, currentPos, true, sneaking);
	}

	public static int nextBindTickCount(
			@Nullable BlockPos previousPos,
			int previousTicks,
			@Nullable BlockPos currentPos,
			boolean requireCrouch,
			boolean crouching
	) {
		if (requireCrouch && !crouching) {
			return 0;
		}
		return nextBindTickCount(previousPos, previousTicks, currentPos);
	}

	public static boolean isCrouchToBindRequired(MinecraftServer server) {
		return StasisSavedData.get(server).isCrouchToBind();
	}

	public static boolean isPlayerCrouching(ServerPlayer player) {
		return player.isShiftKeyDown() || player.isCrouching();
	}

	public static boolean isBindReady(int contactTicks) {
		return contactTicks >= BIND_DELAY_TICKS;
	}

	public static @Nullable BlockPos findIntersectingPlate(
			ServerLevel level,
			AABB bb,
			@Nullable BlockPos preferredPos
	) {
		if (preferredPos != null && intersectsPlate(level, preferredPos, bb)) {
			return preferredPos;
		}
		for (BlockPos candidate : BlockPos.betweenClosed(
				Mth.floor(bb.minX),
				Mth.floor(bb.minY),
				Mth.floor(bb.minZ),
				Mth.floor(bb.maxX),
				Mth.floor(bb.maxY),
				Mth.floor(bb.maxZ)
		)) {
			if (intersectsPlate(level, candidate, bb)) {
				return candidate.immutable();
			}
		}
		return null;
	}

	public static @Nullable BlockPos findPlateForEntity(
			ServerLevel level,
			BlockPos entityBlockPos,
			double entityY,
			AABB bb,
			@Nullable BlockPos preferredPos
	) {
		BlockPos intersecting = findIntersectingPlate(level, bb, preferredPos);
		if (intersecting != null) {
			return intersecting;
		}
		if (entityY <= entityBlockPos.getY() + 0.35D
				&& level.getBlockState(entityBlockPos).getBlock() instanceof BasePressurePlateBlock) {
			return entityBlockPos.immutable();
		}
		return null;
	}

	public static boolean intersectsPlate(ServerLevel level, BlockPos pos, AABB bb) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof BasePressurePlateBlock plate)) {
			return false;
		}
		return bb.intersects(((PressurePlateAccess) plate).orbitalStasis$getTouchAabb().move(pos));
	}

	public static @Nullable BlockPos findStandingPressurePlate(ServerLevel level, ServerPlayer player) {
		BlockPos feetPos = player.blockPosition();
		if (level.getBlockState(feetPos).getBlock() instanceof BasePressurePlateBlock) {
			return feetPos.immutable();
		}
		return findIntersectingPlate(level, player.getBoundingBox().inflate(0.0, 0.1, 0.0), null);
	}

	public static boolean isHookOnPlate(FishingHook hook, ChamberData chamber) {
		if (hook.isRemoved() || !(hook.level() instanceof ServerLevel serverLevel)) {
			return false;
		}
		if (!serverLevel.dimension().equals(chamber.dimension())) {
			return false;
		}
		return hook.blockPosition().equals(chamber.platePos())
				|| intersectsPlate(serverLevel, chamber.platePos(), hook.getBoundingBox());
	}

	public static boolean tryBindBobberToPlate(
			ServerLevel level,
			BlockPos pos,
			BlockState state,
			BasePressurePlateBlock plate,
			FishingHook hook
	) {
		if (hook.isRemoved()) {
			return false;
		}
		if (!(hook.getPlayerOwner() instanceof ServerPlayer player)) {
			return false;
		}
		boolean requireCrouch = isCrouchToBindRequired(level.getServer());
		if (hook.level() != player.level() || (requireCrouch && !isPlayerCrouching(player))) {
			return false;
		}

		InteractionHand castHand = ((FishingHookHandTracker) hook).orbitalStasis$getCastHand();
		ItemStack rodStack = findBindableFishingRod(level.getServer(), player, castHand);
		if (rodStack == null) {
			return false;
		}

		UUID chamberId = UUID.randomUUID();
		BlockPos immutablePos = pos.immutable();
		RodTagHelper.setChamberId(rodStack, chamberId);

		ChamberData data = new ChamberData(level.dimension(), immutablePos, player.getUUID());
		StasisSavedData.get(level.getServer()).putChamber(chamberId, data);

		forcePlatePowered(level, immutablePos, state, plate);
		level.playSound(
				null,
				player.getX(),
				player.getY(),
				player.getZ(),
				SoundEvents.LEVER_CLICK,
				SoundSource.BLOCKS,
				1.0F,
				BIND_CLICK_PITCH
		);
		hook.discard();
		if (player.fishing == hook) {
			player.fishing = null;
		}
		player.containerMenu.broadcastChanges();
		return true;
	}

	public static boolean isBindableFishingRod(
			@Nullable Item item,
			@Nullable UUID chamberId,
			Predicate<UUID> isChamberActive
	) {
		return item == Items.FISHING_ROD && (chamberId == null || !isChamberActive.test(chamberId));
	}

	public static boolean isBindableGoatHorn(
			@Nullable Item item,
			int count,
			@Nullable UUID chamberId,
			Predicate<UUID> isChamberActive
	) {
		return item == Items.GOAT_HORN && count == 1 && (chamberId == null || !isChamberActive.test(chamberId));
	}

	public static boolean isBindableFishingRod(MinecraftServer server, ItemStack stack) {
		if (stack.isEmpty()) {
			return false;
		}
		StasisSavedData data = StasisSavedData.get(server);
		return isBindableFishingRod(stack.getItem(), RodTagHelper.getChamberId(stack), data::hasChamber);
	}

	public static boolean isBindableGoatHorn(MinecraftServer server, ItemStack stack) {
		if (stack.isEmpty()) {
			return false;
		}
		StasisSavedData data = StasisSavedData.get(server);
		return isBindableGoatHorn(stack.getItem(), stack.getCount(), RodTagHelper.getChamberId(stack), data::hasChamber);
	}

	public static boolean hasBindableFishingRod(
			MinecraftServer server,
			ServerPlayer player,
			@Nullable InteractionHand preferredHand
	) {
		return findBindableFishingRod(server, player, preferredHand) != null;
	}

	public static boolean isUnboundGoatHorn(@Nullable Item item, int count, boolean hasChamberId) {
		return item == Items.GOAT_HORN && count == 1 && !hasChamberId;
	}

	public static boolean isUnboundGoatHorn(ItemStack stack) {
		return !stack.isEmpty()
				&& isUnboundGoatHorn(stack.getItem(), stack.getCount(), RodTagHelper.hasChamberId(stack));
	}

	public static boolean tryBindGoatHornToPlate(
			ServerLevel level,
			BlockPos pos,
			BlockState state,
			BasePressurePlateBlock plate,
			ItemEntity itemEntity
	) {
		if (itemEntity.isRemoved() || !isBindableGoatHorn(level.getServer(), itemEntity.getItem())) {
			return false;
		}
		boolean requireCrouch = isCrouchToBindRequired(level.getServer());
		UUID ownerUuid;
		if (requireCrouch) {
			if (!(itemEntity.getOwner() instanceof ServerPlayer ownerPlayer)
					|| ownerPlayer.level() != level
					|| !isPlayerCrouching(ownerPlayer)) {
				return false;
			}
			ownerUuid = ownerPlayer.getUUID();
		} else {
			Entity owner = itemEntity.getOwner();
			ownerUuid = owner != null ? owner.getUUID() : NIL_UUID;
		}

		UUID chamberId = UUID.randomUUID();
		BlockPos immutablePos = pos.immutable();

		ItemStack boundStack = itemEntity.getItem().copy();
		RodTagHelper.setChamberId(boundStack, chamberId);
		itemEntity.setItem(boundStack);

		ChamberData data = new ChamberData(level.dimension(), immutablePos, ownerUuid);
		StasisSavedData.get(level.getServer()).putChamber(chamberId, data);

		forcePlatePowered(level, immutablePos, state, plate);
		level.playSound(
				null,
				itemEntity.getX(),
				itemEntity.getY(),
				itemEntity.getZ(),
				SoundEvents.LEVER_CLICK,
				SoundSource.BLOCKS,
				1.0F,
				BIND_CLICK_PITCH
		);
		return true;
	}

	public static boolean isPlateLocked(ServerLevel level, BlockPos pos) {
		return StasisSavedData.get(level.getServer()).isPlateLocked(new PlateKey(level.dimension(), pos));
	}

	public static void forcePlatePowered(
			ServerLevel level,
			BlockPos pos,
			BlockState state,
			BasePressurePlateBlock plate
	) {
		PressurePlateAccess access = (PressurePlateAccess) plate;
		int oldSignal = access.orbitalStasis$getSignalForState(state);
		if (oldSignal != 15) {
			BlockState poweredState = access.orbitalStasis$setSignalForState(state, 15);
			level.setBlock(pos, poweredState, Block.UPDATE_CLIENTS);
			access.orbitalStasis$updateNeighbours(level, pos);
			level.setBlocksDirty(pos, state, poweredState);
			if (oldSignal == 0) {
				level.playSound(
						null,
						pos,
						access.orbitalStasis$getBlockSetType().pressurePlateClickOn(),
						SoundSource.BLOCKS
				);
				level.gameEvent(null, GameEvent.BLOCK_ACTIVATE, pos);
			}
		}
	}

	public static @Nullable ChamberData consumeChamber(MinecraftServer server, UUID chamberId) {
		return StasisSavedData.get(server).removeChamber(chamberId);
	}

	public static void triggerRecall(MinecraftServer server, ChamberData chamber) {
		ServerLevel targetLevel = server.getLevel(chamber.dimension());
		if (targetLevel == null) {
			return;
		}

		BlockPos platePos = chamber.platePos();
		ChunkPos chunkPos = ChunkPos.containing(platePos);

		// Ensure dimensions with zero active players still tick during the recall window.
		targetLevel.resetEmptyTime();

		ChunkTicketKey ticketKey = new ChunkTicketKey(chamber.dimension(), chunkPos);
		ActiveRecallTicket ticket = ACTIVE_TICKETS.get(ticketKey);
		if (ticket == null) {
			targetLevel.getChunkSource().addTicketWithRadius(STASIS_TICKET_TYPE, chunkPos, RECALL_TICKET_RADIUS);
			ticket = new ActiveRecallTicket(RECALL_TICKET_DURATION_TICKS);
			ACTIVE_TICKETS.put(ticketKey, ticket);
		} else {
			ticket.remainingTicks = Math.max(ticket.remainingTicks, RECALL_TICKET_DURATION_TICKS);
		}

		if (!isPlateLocked(targetLevel, platePos)) {
			if (targetLevel.isPositionEntityTicking(platePos)) {
				releasePressurePlate(targetLevel, platePos);
			} else {
				ticket.pendingPlateReleases.add(platePos);
			}
		}

		CommandPlateData commandPlate = StasisSavedData.get(server).getCommandPlateAt(chamber.plateKey());
		if (commandPlate != null) {
			if (targetLevel.isPositionEntityTicking(platePos)) {
				executeCommandPlate(server, targetLevel, platePos, commandPlate.command());
			} else {
				ticket.pendingCommands.add(new PendingCommand(platePos.immutable(), commandPlate.command()));
			}
		}
	}

	private static void executeCommandPlate(
			MinecraftServer server,
			ServerLevel targetLevel,
			BlockPos platePos,
			String command
	) {
		try {
			server.getCommands().performPrefixedCommand(
					server.createCommandSourceStack()
							.withLevel(targetLevel)
							.withPosition(Vec3.atCenterOf(platePos))
							.withSuppressedOutput(),
					command
			);
		} catch (Exception ex) {
			OrbitalStasisMod.LOGGER.warn("Failed to execute command plate '{}' at {}", command, platePos, ex);
		}
	}

	public static void releasePressurePlate(ServerLevel level, BlockPos pos) {
		if (isPlateLocked(level, pos)) {
			return;
		}
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof BasePressurePlateBlock plate) {
			((PressurePlateAccess) plate).orbitalStasis$refreshPlateState(level, pos, state);
		}
	}

	public static void onPressurePlateRemoved(ServerLevel level, BlockPos pos) {
		StasisSavedData.get(level.getServer()).removeAllAtPlate(new PlateKey(level.dimension(), pos));
	}

	public static void onRodDestroyed(MinecraftServer server, UUID chamberId) {
		StasisSavedData data = StasisSavedData.get(server);
		ChamberData removed = data.removeChamber(chamberId);
		if (removed == null) {
			return;
		}
		PlateKey plateKey = removed.plateKey();
		if (data.isPlateLocked(plateKey)) {
			return;
		}
		ServerLevel targetLevel = server.getLevel(removed.dimension());
		if (targetLevel == null) {
			return;
		}
		if (targetLevel.isLoaded(removed.platePos())) {
			releasePressurePlate(targetLevel, removed.platePos());
		} else {
			data.markPendingUnlock(plateKey);
		}
	}

	public static void clearRuntimeState() {
		ACTIVE_TICKETS.clear();
	}

	private static void onServerTick(MinecraftServer server) {
		if (ACTIVE_TICKETS.isEmpty()) {
			return;
		}

		Iterator<Map.Entry<ChunkTicketKey, ActiveRecallTicket>> iterator = ACTIVE_TICKETS.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<ChunkTicketKey, ActiveRecallTicket> entry = iterator.next();
			ChunkTicketKey key = entry.getKey();
			ActiveRecallTicket ticket = entry.getValue();

			ServerLevel targetLevel = server.getLevel(key.dimension());
			if (targetLevel == null) {
				iterator.remove();
				continue;
			}

			if (!ticket.pendingPlateReleases.isEmpty()) {
				Iterator<BlockPos> posIterator = ticket.pendingPlateReleases.iterator();
				while (posIterator.hasNext()) {
					BlockPos platePos = posIterator.next();
					if (targetLevel.isPositionEntityTicking(platePos)
							|| (ticket.remainingTicks <= RECALL_TICKET_DURATION_TICKS - 2 && targetLevel.isLoaded(platePos))) {
						releasePressurePlate(targetLevel, platePos);
						posIterator.remove();
					}
				}
			}

			if (!ticket.pendingCommands.isEmpty()) {
				Iterator<PendingCommand> cmdIterator = ticket.pendingCommands.iterator();
				while (cmdIterator.hasNext()) {
					PendingCommand pending = cmdIterator.next();
					if (targetLevel.isPositionEntityTicking(pending.platePos())
							|| (ticket.remainingTicks <= RECALL_TICKET_DURATION_TICKS - 2
							&& targetLevel.isLoaded(pending.platePos()))) {
						executeCommandPlate(server, targetLevel, pending.platePos(), pending.command());
						cmdIterator.remove();
					}
				}
			}

			ticket.remainingTicks--;
			if (ticket.remainingTicks <= 0) {
				if (!ticket.pendingPlateReleases.isEmpty()) {
					targetLevel.getChunk(key.chunkPos().x(), key.chunkPos().z());
					for (BlockPos platePos : ticket.pendingPlateReleases) {
						releasePressurePlate(targetLevel, platePos);
					}
					ticket.pendingPlateReleases.clear();
				}
				if (!ticket.pendingCommands.isEmpty()) {
					targetLevel.getChunk(key.chunkPos().x(), key.chunkPos().z());
					for (PendingCommand pending : ticket.pendingCommands) {
						executeCommandPlate(server, targetLevel, pending.platePos(), pending.command());
					}
					ticket.pendingCommands.clear();
				}
				targetLevel.getChunkSource().removeTicketWithRadius(
						STASIS_TICKET_TYPE,
						key.chunkPos(),
						RECALL_TICKET_RADIUS
				);
				iterator.remove();
			}
		}
	}

	private static void onChunkLoad(ServerLevel level, LevelChunk chunk, boolean generated) {
		List<BlockPos> pending = StasisSavedData.get(level.getServer())
				.consumePendingUnlocksInChunk(level.dimension(), chunk.getPos());
		for (BlockPos pos : pending) {
			releasePressurePlate(level, pos);
		}
	}

	private static @Nullable ItemStack findBindableFishingRod(
			MinecraftServer server,
			ServerPlayer player,
			@Nullable InteractionHand preferredHand
	) {
		if (preferredHand != null) {
			ItemStack preferred = player.getItemInHand(preferredHand);
			if (isBindableFishingRod(server, preferred)) {
				return preferred;
			}
		}
		ItemStack mainHand = player.getItemInHand(InteractionHand.MAIN_HAND);
		if (isBindableFishingRod(server, mainHand)) {
			return mainHand;
		}
		ItemStack offHand = player.getItemInHand(InteractionHand.OFF_HAND);
		if (isBindableFishingRod(server, offHand)) {
			return offHand;
		}
		return null;
	}

	private record PendingCommand(BlockPos platePos, String command) {
	}

	private record ChunkTicketKey(ResourceKey<Level> dimension, ChunkPos chunkPos) {
	}

	private static final class ActiveRecallTicket {
		int remainingTicks;
		final Set<BlockPos> pendingPlateReleases = new HashSet<>();
		final List<PendingCommand> pendingCommands = new ArrayList<>();

		ActiveRecallTicket(int remainingTicks) {
			this.remainingTicks = remainingTicks;
		}
	}
}
