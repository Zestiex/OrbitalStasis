package com.zestiex.orbitalstasis.purpur.data;

import com.zestiex.orbitalstasis.purpur.util.CommandTextUtil;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent registry storing all active Purpur stasis chamber bindings, any deferred
 * pressure-plate unlocks awaiting chunk load, and named command pressure plates, serialized to YAML.
 */
public final class ChamberRegistry {
	public static final boolean DEFAULT_CROUCH_TO_BIND = true;

	private final Map<UUID, PurpurChamberData> chambers = new HashMap<>();
	private final Map<PlateLocationKey, Set<UUID>> plateIndex = new HashMap<>();
	private final Set<PlateLocationKey> pendingUnlocks = new HashSet<>();
	private final Map<PlateLocationKey, PurpurCommandPlateData> commandPlatesByPos = new HashMap<>();
	private final Map<String, PurpurCommandPlateData> commandPlatesByName = new HashMap<>();
	private boolean crouchToBind = DEFAULT_CROUCH_TO_BIND;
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
		PurpurCommandPlateData removedCommandPlate = this.commandPlatesByPos.remove(plateKey);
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
			this.dirty = true;
		}
		return removedCount;
	}

	public void addCommandPlate(PurpurCommandPlateData data) {
		indexCommandPlate(data);
		this.dirty = true;
	}

	public @Nullable PurpurCommandPlateData editCommandPlate(String name, String newCommand) {
		PurpurCommandPlateData existing = this.commandPlatesByName.get(CommandTextUtil.nameKey(name));
		if (existing == null) {
			return null;
		}
		PurpurCommandPlateData updated = new PurpurCommandPlateData(
				existing.name(),
				existing.worldKey(),
				existing.worldName(),
				existing.platePos(),
				newCommand
		);
		this.commandPlatesByPos.put(updated.plateKey(), updated);
		this.commandPlatesByName.put(CommandTextUtil.nameKey(updated.name()), updated);
		this.dirty = true;
		return updated;
	}

	public @Nullable PurpurCommandPlateData removeCommandPlateByName(String name) {
		PurpurCommandPlateData removed = this.commandPlatesByName.remove(CommandTextUtil.nameKey(name));
		if (removed != null) {
			this.commandPlatesByPos.remove(removed.plateKey());
			this.dirty = true;
		}
		return removed;
	}

	public @Nullable PurpurCommandPlateData getCommandPlateByName(String name) {
		return this.commandPlatesByName.get(CommandTextUtil.nameKey(name));
	}

	public @Nullable PurpurCommandPlateData getCommandPlateAt(PlateLocationKey plateKey) {
		return this.commandPlatesByPos.get(plateKey);
	}

	public boolean hasCommandPlateAt(PlateLocationKey plateKey) {
		return this.commandPlatesByPos.containsKey(plateKey);
	}

	public List<PurpurCommandPlateData> getCommandPlatesView() {
		if (this.commandPlatesByPos.isEmpty()) {
			return List.of();
		}
		List<PurpurCommandPlateData> sorted = new ArrayList<>(this.commandPlatesByPos.values());
		sorted.sort(Comparator.comparing(PurpurCommandPlateData::name, String.CASE_INSENSITIVE_ORDER));
		return Collections.unmodifiableList(sorted);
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

	public boolean isCrouchToBind() {
		return this.crouchToBind;
	}

	public void setCrouchToBind(boolean crouchToBind) {
		if (this.crouchToBind != crouchToBind) {
			this.crouchToBind = crouchToBind;
			this.dirty = true;
		}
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

		List<PurpurCommandPlateData> sortedPlates = getCommandPlatesView();
		List<Map<String, Object>> commandPlateList = new ArrayList<>(sortedPlates.size());
		for (PurpurCommandPlateData plate : sortedPlates) {
			Map<String, Object> item = new LinkedHashMap<>();
			item.put("name", plate.name());
			item.put("world_key", plate.worldKey());
			item.put("world_name", plate.worldName());
			item.put("x", plate.platePos().x());
			item.put("y", plate.platePos().y());
			item.put("z", plate.platePos().z());
			item.put("command", plate.command());
			commandPlateList.add(item);
		}
		config.set("command_plates", commandPlateList);
		config.set("crouch_to_bind", this.crouchToBind);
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

		List<Map<?, ?>> commandPlateList = config.getMapList("command_plates");
		for (Map<?, ?> entry : commandPlateList) {
			Object rawName = entry.get("name");
			Object rawWorldKey = entry.get("world_key");
			Object rawWorldName = entry.get("world_name");
			Object rawX = entry.get("x");
			Object rawY = entry.get("y");
			Object rawZ = entry.get("z");
			Object rawCommand = entry.get("command");
			if (rawName instanceof String name
					&& rawWorldKey instanceof String worldKey && !worldKey.isEmpty()
					&& rawX instanceof Number x
					&& rawY instanceof Number y
					&& rawZ instanceof Number z
					&& rawCommand instanceof String command) {
				String normalizedName = CommandTextUtil.normalizeBondName(name);
				String normalizedCommand = CommandTextUtil.normalizeCommand(command);
				if (normalizedName == null || normalizedCommand == null) {
					continue;
				}
				String worldName = rawWorldName instanceof String s ? s : "";
				registry.indexCommandPlate(new PurpurCommandPlateData(
						normalizedName,
						worldKey,
						worldName,
						new BlockPosKey(x.intValue(), y.intValue(), z.intValue()),
						normalizedCommand
				));
			}
		}

		registry.crouchToBind = config.getBoolean("crouch_to_bind", DEFAULT_CROUCH_TO_BIND);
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

	private void indexCommandPlate(PurpurCommandPlateData data) {
		PlateLocationKey posKey = data.plateKey();
		PurpurCommandPlateData previousAtPos = this.commandPlatesByPos.put(posKey, data);
		if (previousAtPos != null) {
			this.commandPlatesByName.remove(CommandTextUtil.nameKey(previousAtPos.name()));
		}
		String nameKey = CommandTextUtil.nameKey(data.name());
		PurpurCommandPlateData previousAtName = this.commandPlatesByName.put(nameKey, data);
		if (previousAtName != null && !previousAtName.plateKey().equals(posKey)) {
			this.commandPlatesByPos.remove(previousAtName.plateKey());
		}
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
