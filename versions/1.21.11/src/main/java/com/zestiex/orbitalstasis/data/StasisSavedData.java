package com.zestiex.orbitalstasis.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.zestiex.orbitalstasis.OrbitalStasisMod;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Overworld-attached {@link SavedData} storing all active stasis chamber bindings and any
 * deferred pressure-plate unlocks awaiting chunk load.
 */
public final class StasisSavedData extends SavedData {
	public static final Codec<StasisSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, ChamberData.CODEC)
					.optionalFieldOf("chambers", Map.of())
					.forGetter(data -> data.chambers),
			PlateKey.CODEC.listOf()
					.optionalFieldOf("pending_unlocks", List.of())
					.forGetter(data -> List.copyOf(data.pendingUnlocks))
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

	public StasisSavedData() {
	}

	private StasisSavedData(Map<UUID, ChamberData> chambers, List<PlateKey> pendingUnlocks) {
		for (Map.Entry<UUID, ChamberData> entry : chambers.entrySet()) {
			UUID chamberId = entry.getKey();
			ChamberData data = entry.getValue();
			this.chambers.put(chamberId, data);
			this.plateIndex.computeIfAbsent(data.plateKey(), ignored -> new HashSet<>()).add(chamberId);
		}
		this.pendingUnlocks.addAll(pendingUnlocks);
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
