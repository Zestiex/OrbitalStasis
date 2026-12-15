package com.zestiex.orbitalstasis.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.zestiex.orbitalstasis.OrbitalStasisMod;
import com.zestiex.orbitalstasis.util.CommandTextUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Overworld-attached {@link SavedData} storing all active stasis chamber bindings, any deferred
 * pressure-plate unlocks awaiting chunk load, and named command pressure plates.
 */
public final class StasisSavedData extends SavedData {
	public static final boolean DEFAULT_CROUCH_TO_BIND = true;

	public static final Codec<StasisSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, ChamberData.CODEC)
					.optionalFieldOf("chambers", Map.of())
					.forGetter(data -> data.chambers),
			PlateKey.CODEC.listOf()
					.optionalFieldOf("pending_unlocks", List.of())
					.forGetter(data -> List.copyOf(data.pendingUnlocks)),
			CommandPlateData.CODEC.listOf()
					.optionalFieldOf("command_plates", List.of())
					.forGetter(data -> List.copyOf(data.commandPlatesByPos.values())),
			Codec.BOOL
					.optionalFieldOf("crouch_to_bind", DEFAULT_CROUCH_TO_BIND)
					.forGetter(StasisSavedData::isCrouchToBind)
	).apply(instance, StasisSavedData::new));

	public static final SavedDataType<StasisSavedData> TYPE = new SavedDataType<>(
			OrbitalStasisMod.MOD_ID + "_chambers",
			StasisSavedData::new,
			CODEC,
			null
	);

	private final Map<UUID, ChamberData> chambers = new HashMap<>();
	private final Map<PlateKey, Set<UUID>> plateIndex = new HashMap<>();
	private final Set<PlateKey> pendingUnlocks = new HashSet<>();
	private final Map<PlateKey, CommandPlateData> commandPlatesByPos = new HashMap<>();
	private final Map<String, CommandPlateData> commandPlatesByName = new HashMap<>();
	private boolean crouchToBind = DEFAULT_CROUCH_TO_BIND;

	public StasisSavedData() {
	}

	private StasisSavedData(
			Map<UUID, ChamberData> chambers,
			List<PlateKey> pendingUnlocks,
			List<CommandPlateData> commandPlates,
			boolean crouchToBind
	) {
		for (Map.Entry<UUID, ChamberData> entry : chambers.entrySet()) {
			UUID chamberId = entry.getKey();
			ChamberData data = entry.getValue();
			this.chambers.put(chamberId, data);
			this.plateIndex.computeIfAbsent(data.plateKey(), ignored -> new HashSet<>()).add(chamberId);
		}
		this.pendingUnlocks.addAll(pendingUnlocks);
		for (CommandPlateData commandPlate : commandPlates) {
			indexCommandPlate(commandPlate);
		}
		this.crouchToBind = crouchToBind;
	}

	public static StasisSavedData get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	public void putChamber(UUID chamberId, ChamberData data) {
		ChamberData previous = this.chambers.put(chamberId, data);
		if (previous != null) {
			removeFromPlateIndex(previous.plateKey(), chamberId);
		}
		PlateKey key = data.plateKey();
		this.plateIndex.computeIfAbsent(key, ignored -> new HashSet<>()).add(chamberId);
		this.pendingUnlocks.remove(key);
		setDirty();
	}

	public @Nullable ChamberData getChamber(UUID chamberId) {
		return this.chambers.get(chamberId);
	}

	public boolean hasChamber(@Nullable UUID chamberId) {
		return chamberId != null && this.chambers.containsKey(chamberId);
	}

	public @Nullable ChamberData removeChamber(UUID chamberId) {
		ChamberData removed = this.chambers.remove(chamberId);
		if (removed != null) {
			removeFromPlateIndex(removed.plateKey(), chamberId);
			setDirty();
		}
		return removed;
	}

	public int removeAllAtPlate(PlateKey plateKey) {
		boolean changed = this.pendingUnlocks.remove(plateKey);
		CommandPlateData removedCommandPlate = this.commandPlatesByPos.remove(plateKey);
		if (removedCommandPlate != null) {
			this.commandPlatesByName.remove(CommandTextUtil.nameKey(removedCommandPlate.name()));
			changed = true;
		}
		Set<UUID> boundIds = this.plateIndex.remove(plateKey);
		int removedCount = 0;
		if (boundIds != null) {
			for (UUID id : boundIds) {
				if (this.chambers.remove(id) != null) {
					removedCount++;
				}
			}
			changed = true;
		}
		if (changed) {
			setDirty();
		}
		return removedCount;
	}

	public void addCommandPlate(CommandPlateData data) {
		indexCommandPlate(data);
		setDirty();
	}

	public @Nullable CommandPlateData editCommandPlate(String name, String newCommand) {
		CommandPlateData existing = this.commandPlatesByName.get(CommandTextUtil.nameKey(name));
		if (existing == null) {
			return null;
		}
		CommandPlateData updated = new CommandPlateData(
				existing.name(),
				existing.dimension(),
				existing.platePos(),
				newCommand
		);
		this.commandPlatesByPos.put(updated.plateKey(), updated);
		this.commandPlatesByName.put(CommandTextUtil.nameKey(updated.name()), updated);
		setDirty();
		return updated;
	}

	public @Nullable CommandPlateData removeCommandPlateByName(String name) {
		CommandPlateData removed = this.commandPlatesByName.remove(CommandTextUtil.nameKey(name));
		if (removed != null) {
			this.commandPlatesByPos.remove(removed.plateKey());
			setDirty();
		}
		return removed;
	}

	public @Nullable CommandPlateData getCommandPlateByName(String name) {
		return this.commandPlatesByName.get(CommandTextUtil.nameKey(name));
	}

	public @Nullable CommandPlateData getCommandPlateAt(PlateKey plateKey) {
		return this.commandPlatesByPos.get(plateKey);
	}

	public boolean hasCommandPlateAt(PlateKey plateKey) {
		return this.commandPlatesByPos.containsKey(plateKey);
	}

	public List<CommandPlateData> getCommandPlatesView() {
		if (this.commandPlatesByPos.isEmpty()) {
			return List.of();
		}
		List<CommandPlateData> sorted = new ArrayList<>(this.commandPlatesByPos.values());
		sorted.sort(Comparator.comparing(CommandPlateData::name, String.CASE_INSENSITIVE_ORDER));
		return Collections.unmodifiableList(sorted);
	}

	public boolean isPlateLocked(PlateKey plateKey) {
		Set<UUID> boundIds = this.plateIndex.get(plateKey);
		return boundIds != null && !boundIds.isEmpty();
	}

	public void markPendingUnlock(PlateKey plateKey) {
		if (!isPlateLocked(plateKey) && this.pendingUnlocks.add(plateKey)) {
			setDirty();
		}
	}

	public List<BlockPos> consumePendingUnlocksInChunk(ResourceKey<Level> dimension, ChunkPos chunkPos) {
		if (this.pendingUnlocks.isEmpty()) {
			return List.of();
		}
		List<BlockPos> matched = new ArrayList<>();
		Iterator<PlateKey> iterator = this.pendingUnlocks.iterator();
		while (iterator.hasNext()) {
			PlateKey key = iterator.next();
			if (key.dimension().equals(dimension)
					&& (key.pos().getX() >> 4) == chunkPos.x
					&& (key.pos().getZ() >> 4) == chunkPos.z) {
				iterator.remove();
				matched.add(key.pos());
			}
		}
		if (!matched.isEmpty()) {
			setDirty();
		}
		return matched;
	}

	public Map<UUID, ChamberData> getChambersView() {
		return Collections.unmodifiableMap(this.chambers);
	}

	public int pendingUnlockCount() {
		return this.pendingUnlocks.size();
	}

	public boolean isCrouchToBind() {
		return this.crouchToBind;
	}

	public void setCrouchToBind(boolean crouchToBind) {
		if (this.crouchToBind != crouchToBind) {
			this.crouchToBind = crouchToBind;
			setDirty();
		}
	}

	private void indexCommandPlate(CommandPlateData data) {
		PlateKey posKey = data.plateKey();
		CommandPlateData previousAtPos = this.commandPlatesByPos.put(posKey, data);
		if (previousAtPos != null) {
			this.commandPlatesByName.remove(CommandTextUtil.nameKey(previousAtPos.name()));
		}
		String nameKey = CommandTextUtil.nameKey(data.name());
		CommandPlateData previousAtName = this.commandPlatesByName.put(nameKey, data);
		if (previousAtName != null && !previousAtName.plateKey().equals(posKey)) {
			this.commandPlatesByPos.remove(previousAtName.plateKey());
		}
	}

	private void removeFromPlateIndex(PlateKey plateKey, UUID chamberId) {
		Set<UUID> boundIds = this.plateIndex.get(plateKey);
		if (boundIds != null) {
			boundIds.remove(chamberId);
			if (boundIds.isEmpty()) {
				this.plateIndex.remove(plateKey);
			}
		}
	}
}
