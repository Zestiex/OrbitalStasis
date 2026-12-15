package com.zestiex.orbitalstasis.purpur.data;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent registry storing all active Purpur stasis chamber bindings and any deferred
 * pressure-plate unlocks awaiting chunk load, serialized to YAML.
 */
public final class ChamberRegistry {
	private final Map<UUID, PurpurChamberData> chambers = new HashMap<>();
	private final Map<PlateLocationKey, Set<UUID>> plateIndex = new HashMap<>();
	private final Set<PlateLocationKey> pendingUnlocks = new HashSet<>();
	private boolean dirty;

	public void putChamber(UUID chamberId, PurpurChamberData data) {
		PurpurChamberData previous = this.chambers.put(chamberId, data);
		if (previous != null) {
			removeFromPlateIndex(previous.plateKey(), chamberId);
		}
		PlateLocationKey key = data.plateKey();
		this.plateIndex.computeIfAbsent(key, ignored -> new HashSet<>()).add(chamberId);
		this.pendingUnlocks.remove(key);
		this.dirty = true;
	}

	public @Nullable PurpurChamberData getChamber(UUID chamberId) {
		return this.chambers.get(chamberId);
	}

	public boolean hasChamber(@Nullable UUID chamberId) {
		return chamberId != null && this.chambers.containsKey(chamberId);
	}

	public @Nullable PurpurChamberData removeChamber(UUID chamberId) {
		PurpurChamberData removed = this.chambers.remove(chamberId);
		if (removed != null) {
			removeFromPlateIndex(removed.plateKey(), chamberId);
			this.dirty = true;
		}
		return removed;
	}

	public int removeAllAtPlate(PlateLocationKey plateKey) {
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
			this.dirty = true;
		}
		return removedCount;
	}

	public boolean isPlateLocked(PlateLocationKey plateKey) {
		Set<UUID> boundIds = this.plateIndex.get(plateKey);
		return boundIds != null && !boundIds.isEmpty();
	}

	public void markPendingUnlock(PlateLocationKey plateKey) {
		if (!isPlateLocked(plateKey) && this.pendingUnlocks.add(plateKey)) {
			this.dirty = true;
		}
	}

	public List<BlockPosKey> consumePendingUnlocksInChunk(String worldKey, int chunkX, int chunkZ) {
		if (this.pendingUnlocks.isEmpty()) {
			return List.of();
		}
		List<BlockPosKey> matched = new ArrayList<>();
		Iterator<PlateLocationKey> iterator = this.pendingUnlocks.iterator();
		while (iterator.hasNext()) {
			PlateLocationKey key = iterator.next();
			if (key.worldKey().equals(worldKey)
					&& key.pos().chunkX() == chunkX
					&& key.pos().chunkZ() == chunkZ) {
				iterator.remove();
				matched.add(key.pos());
			}
		}
		if (!matched.isEmpty()) {
			this.dirty = true;
		}
		return matched;
	}

	public Map<UUID, PurpurChamberData> getChambersView() {
		return Collections.unmodifiableMap(this.chambers);
	}

	public int pendingUnlockCount() {
		return this.pendingUnlocks.size();
	}

	public boolean isDirty() {
		return this.dirty;
	}

	public void markClean() {
		this.dirty = false;
	}

	public String saveToString() {
		YamlConfiguration config = new YamlConfiguration();
		ConfigurationSection chambersSection = config.createSection("chambers");
		for (Map.Entry<UUID, PurpurChamberData> entry : this.chambers.entrySet()) {
			PurpurChamberData data = entry.getValue();
			ConfigurationSection section = chambersSection.createSection(entry.getKey().toString());
			section.set("world_key", data.worldKey());
			section.set("world_name", data.worldName());
			section.set("x", data.platePos().x());
			section.set("y", data.platePos().y());
			section.set("z", data.platePos().z());
			section.set("owner_uuid", data.ownerUuid().toString());
		}

		List<Map<String, Object>> pendingList = new ArrayList<>(this.pendingUnlocks.size());
		for (PlateLocationKey key : this.pendingUnlocks) {
			Map<String, Object> item = new LinkedHashMap<>();
			item.put("world_key", key.worldKey());
			item.put("x", key.pos().x());
			item.put("y", key.pos().y());
			item.put("z", key.pos().z());
			pendingList.add(item);
		}
		config.set("pending_unlocks", pendingList);
		return config.saveToString();
	}

	public static ChamberRegistry loadFromString(String yamlText) {
		ChamberRegistry registry = new ChamberRegistry();
		if (yamlText == null || yamlText.isBlank()) {
			return registry;
		}
		YamlConfiguration config = YamlConfiguration.loadConfiguration(new StringReader(yamlText));

		ConfigurationSection chambersSection = config.getConfigurationSection("chambers");
		if (chambersSection != null) {
			for (String rawId : chambersSection.getKeys(false)) {
				ConfigurationSection section = chambersSection.getConfigurationSection(rawId);
				if (section == null) {
					continue;
				}
				UUID chamberId = parseUuid(rawId);
				UUID ownerUuid = parseUuid(section.getString("owner_uuid"));
				String worldKey = section.getString("world_key");
				String worldName = section.getString("world_name", "");
				if (chamberId == null || ownerUuid == null || worldKey == null || worldKey.isEmpty()) {
					continue;
				}
				if (!section.contains("x") || !section.contains("y") || !section.contains("z")) {
					continue;
				}
				BlockPosKey pos = new BlockPosKey(
						section.getInt("x"),
						section.getInt("y"),
						section.getInt("z")
				);
				PurpurChamberData data = new PurpurChamberData(worldKey, worldName, pos, ownerUuid);
				registry.chambers.put(chamberId, data);
				registry.plateIndex.computeIfAbsent(data.plateKey(), ignored -> new HashSet<>()).add(chamberId);
			}
		}

		List<Map<?, ?>> pendingList = config.getMapList("pending_unlocks");
		for (Map<?, ?> entry : pendingList) {
			Object rawWorldKey = entry.get("world_key");
			Object rawX = entry.get("x");
			Object rawY = entry.get("y");
			Object rawZ = entry.get("z");
			if (rawWorldKey instanceof String worldKey && !worldKey.isEmpty()
					&& rawX instanceof Number x
					&& rawY instanceof Number y
					&& rawZ instanceof Number z) {
				registry.pendingUnlocks.add(new PlateLocationKey(
						worldKey,
						new BlockPosKey(x.intValue(), y.intValue(), z.intValue())
				));
			}
		}
		registry.dirty = false;
		return registry;
	}

	public static ChamberRegistry loadFromFile(Path path) throws IOException {
		if (!Files.exists(path)) {
			return new ChamberRegistry();
		}
		return loadFromString(Files.readString(path, StandardCharsets.UTF_8));
	}

	public void saveToFile(Path path) throws IOException {
		Path parent = path.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		String serialized = saveToString();
		Path tempFile = path.resolveSibling(path.getFileName().toString() + ".tmp");
		Files.writeString(tempFile, serialized, StandardCharsets.UTF_8);
		try {
			Files.move(tempFile, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException ignored) {
			Files.move(tempFile, path, StandardCopyOption.REPLACE_EXISTING);
		}
		this.dirty = false;
	}

	private void removeFromPlateIndex(PlateLocationKey plateKey, UUID chamberId) {
		Set<UUID> boundIds = this.plateIndex.get(plateKey);
		if (boundIds != null) {
			boundIds.remove(chamberId);
			if (boundIds.isEmpty()) {
				this.plateIndex.remove(plateKey);
			}
		}
	}

	private static @Nullable UUID parseUuid(@Nullable String raw) {
		if (raw == null || raw.isEmpty()) {
			return null;
		}
		try {
			return UUID.fromString(raw);
		} catch (IllegalArgumentException ignored) {
			return null;
		}
	}
}
