# OrbitalStasis

A **server-side** Fabric mod & Purpur/Paper plugin for **Minecraft 26.3** (Fabric, Java 25), **Minecraft 1.21.11** (Fabric, Java 21), and **Minecraft 1.21.11** (Purpur/Paper, Java 21) that makes wireless fishing-rod and goat-horn ender pearl stasis chambers work reliably across dimension changes, chunk unloads, item storage, and server restarts — working seamlessly in **both Singleplayer (integrated server / LAN) and Dedicated Servers**, with **zero client-side installation required** for multiplayer players.

---

## Design Philosophy

- **Server-Side Only in Multiplayer, Ready for Singleplayer Too:** Declared with `"environment": "*"` and a `main` entrypoint in [`fabric.mod.json`](versions/26.3/src/main/resources/fabric.mod.json) while compiling strictly against `loom.serverOnlyMinecraftJar()` and guarding every Mixin with `ServerLevel` checks. Dedicated servers run it without requiring clients to install any mod, and singleplayer/LAN hosts get the exact same server-side mechanics out of the box.
- **Zero Custom Item Lore or Glint Overrides:** Vanilla ender pearl chunk loading remains untouched and bound fishing rods/goat horns stay completely vanilla-looking (no custom lore or glint overrides).
- **Zero Marker Entities:** Pressure plates are locked directly at the block-state level without spawning invisible armor stands or marker entities.
- **Zero Idle Chunk Loading:** Chamber chunks are never kept force-loaded by OrbitalStasis while waiting; they load on demand for 10 server ticks only when a recall is triggered.

---

## Requirements & Installation

| Target | Java | Platform / Loader | Dependency | JAR | Client Mod Required (Multiplayer)? |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Fabric 26.3** | `25` | Fabric Loader `>= 0.20.1` | Fabric API `0.169.0+26.3` | `orbital_stasis-0.4.1+mc26.3.jar` | **No** (unmodded vanilla clients can join) |
| **Fabric 1.21.11** | `21` | Fabric Loader `>= 0.20.1` | Fabric API `0.141.7+1.21.11` | `orbital_stasis-0.4.1+mc1.21.11.jar` | **No** (unmodded vanilla clients can join) |
| **Purpur 1.21.11** | `21` | Purpur / Paper `1.21.11` | None | `orbital_stasis-0.4.1+purpur1.21.11.jar` | **No** (unmodded vanilla clients can join) |

### Dedicated Server (Fabric)
1. Install **Fabric Loader** (`>= 0.20.1`) for your Minecraft version (`26.3` with Java 25, or `1.21.11` with Java 21).
2. Place the matching **Fabric API** and `orbital_stasis-0.4.1+mc<mc_version>.jar` into your server's `mods/` directory.
3. Start the server normally. Unmodded vanilla clients can connect and use stasis chambers immediately.

### Dedicated Server (Purpur / Paper 1.21.11)
1. Run **Purpur 1.21.11** (or Paper 1.21.11) on Java 21.
2. Place `orbital_stasis-0.4.1+purpur1.21.11.jar` into your server's `plugins/` directory.
3. Start the server normally. Bindings persist in `plugins/OrbitalStasis/chambers.yml`, and unmodded vanilla clients can connect immediately.

### Singleplayer / Open to LAN (Fabric)
1. Install **Fabric Loader** (`>= 0.20.1`) for your Minecraft version (`26.3` or `1.21.11`) on your client.
2. Place the matching **Fabric API** and `orbital_stasis-0.4.1+mc<mc_version>.jar` into your `.minecraft/mods/` directory.
3. Launch Minecraft and load any Singleplayer world (LAN guests still need zero mods).

---

## Player Guide (How It Works)

### 1. Build a Vanilla Stasis Chamber
Build any standard ender pearl stasis chamber:
- Water column (e.g., soul sand bubble column) holding a thrown ender pearl.
- A trapdoor positioned to collide with the pearl when closed, held open by a redstone signal from any pressure plate (`PressurePlateBlock` or `WeightedPressurePlateBlock` — wood, stone, polished blackstone, gold, or iron).

### 2. Bind a Fishing Rod or Goat Horn
Hold crouch (`Shift`) while casting an unbound fishing rod so its bobber lands on the pressure plate, **or** hold crouch (`Shift`) and throw (`Q`) an unbound Goat Horn onto the pressure plate (crouching is required by default, and admins can toggle it with `/orbitalstasis crouch [true|false]`):
- Keep crouching (when crouch-to-bind is enabled) for the entire **~1.25 seconds (25 ticks)** while the bobber or dropped Goat Horn rests on the pressure plate. Once complete, a crisp click sound (`SoundEvents.LEVER_CLICK`) plays and the item connects. (Fishing bobbers disappear cleanly; bound Goat Horns stay on the plate for you to pick up.) Reeling in, picking up the item, or uncrouching (when required) before 1.25 seconds cancels binding.
- Once bound, you can uncrouch and use the fishing rod or Goat Horn normally to trigger recalls.
- The pressure plate remains locked in its full powered state (`POWERED = true` or `POWER = 15`), keeping the trapdoor open without spawning any armor stands or marker entities.
- A unique `UUID` (`chamberId`) is stored inside the item's `minecraft:custom_data` component (`orbital_stasis_chamber_id`).
- If you are dual-wielding two fishing rods, OrbitalStasis tracks the exact hand that cast the bobber and tags only that rod.

Once bound, your link remains intact across:
- **Dimension travel** (Overworld ↔ Nether ↔ End ↔ custom dimensions)
- **Chunk unloads** (walk away anywhere; the chamber chunk does not need to stay loaded)
- **Item storage & transfers** (chests, barrels, hoppers, shulker boxes, bundles, ender chests, item frames, dropped-and-picked-up items)
- **Server restarts** (bindings are saved to world data)

### 3. Trigger a Wireless Recall
Right-click (`use`) the bound fishing rod or Goat Horn anywhere, in any dimension:
- The `chamberId` is consumed from both the item and the server registry.
- A bound fishing rod plays the vanilla fishing rod retrieve sound at your position; a bound Goat Horn plays its normal default horn sound and cooldown.
- The chamber's chunk in its target dimension is ticketed to entity-ticking (`level 31`) for **10 server ticks**.
- **Once entity-ticking**, the pressure plate unpowers, the adjacent trapdoor closes, and the suspended ender pearl collides and teleports you back to the chamber. If the plate is configured as a special command plate, its server command also executes.

### 4. Special Command Pressure Plates (OP Only)
Admins (permission level `2` on Fabric / `orbitalstasis.admin` on Purpur) can turn any pressure plate into a special command-executing stasis pressure plate that works identically to a normal bonded pressure plate while also running a server command whenever recalled via a bound fishing rod or goat horn:

- `/orbitalstasis add <name> <command>` — Run while standing on a pressure plate to give that plate a unique `<name>` and `<command>` (supports `"quoted names"` and commands with or without a leading `/`).
- `/orbitalstasis edit <name> <command>` — Update the command executed by `<name>` (also applies to any rods or goat horns already bound to that plate).
- `/orbitalstasis delete <name>` — Remove the special command entry for `<name>` (existing bound rods/horns continue working as normal stasis chambers).
- `/orbitalstasis list` — List all special command pressure plates along with their dimension/world, `(x, y, z)` coordinates, and configured commands.
- `/orbitalstasis crouch [true|false]` — View or toggle whether players must crouch while binding fishing rods and goat horns (defaults to `true`, persisted in world/plugin data).

Special command plates stay active across repeated recalls until deleted with `/orbitalstasis delete <name>` or until the pressure plate block is broken/destroyed.

### Edge-Case Behavior

| Scenario | Behavior |
| :--- | :--- |
| **Stale, duplicated, or broken-chamber rod / horn** | Right-clicking strips the invalid tag and casts/uses normally; casting or dropping a stale-tagged item on a pressure plate also re-binds it cleanly. |
| **Bound pressure plate broken, mined, exploded, piston-pushed, or detached** | All chamber bindings at that `BlockPos` are immediately removed from the registry. |
| **Dropped bound rod destroyed** (lava, fire, cactus, explosion, void, 5-minute despawn) | The chamber binding is removed and the pressure plate unlocks immediately (or upon next chunk load if the chamber's chunk is currently unloaded). |
| **Shulker box / bundle containing a bound rod** | Picking up, storing, or breaking open (explosion/lava spilling items) preserves links; destroying the container intact (void or 5-minute despawn) unbinds all contained rods. |
| **Dropped rod picked up** (by a player, hopper, hopper minecart, allay, villager, fox, dolphin, or piglin) | Preserves the binding cleanly without unbinding the chamber. |
| **Multiple rods bound to the same pressure plate** | Plate remains locked until **all** bound rods for that `BlockPos` are consumed or destroyed. |

---

## Technical Architecture

### 1. Zero-Entity Pressure Plate Locking
- **Fabric** ([`BasePressurePlateBlockMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/BasePressurePlateBlockMixin.java), [`WeightedPressurePlateBlockMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/WeightedPressurePlateBlockMixin.java), [`FishingHookMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/FishingHookMixin.java), & [`ItemEntityMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/ItemEntityMixin.java)):
  - Checks `TOUCH_AABB.move(pos)` intersection directly on every server tick for active `FishingHook` and dropped `GOAT_HORN` `ItemEntity` instances, advancing a 25-tick (`1.25s`) settle timer before calling `ChamberManager#tryBindBobberToPlate` or `tryBindGoatHornToPlate`, tagging the item, forcing signal `15`, playing `SoundEvents.LEVER_CLICK` (pitch `1.4F`), discarding the bobber (clearing `player.fishing` and syncing inventory immediately), and allowing stale-tagged items to re-bind.
  - Injects into `BasePressurePlateBlock#tick` / `#checkPressed` and `WeightedPressurePlateBlock#getSignalStrength` while [`ChamberManager#isPlateLocked`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/core/ChamberManager.java) is `true`, keeping the plate locked at signal `15` without idle block ticks.
- **Purpur 1.21.11** ([`PurpurChamberManager`](versions/purpur-1.21.11/src/main/java/com/zestiex/orbitalstasis/purpur/core/PurpurChamberManager.java), [`PlateGeometry`](versions/purpur-1.21.11/src/main/java/com/zestiex/orbitalstasis/purpur/util/PlateGeometry.java), & [`StasisEventListener`](versions/purpur-1.21.11/src/main/java/com/zestiex/orbitalstasis/purpur/listener/StasisEventListener.java)):
  - Tracks active `FishHook` and dropped `GOAT_HORN` entities via events, runs the exact same 25-tick `TOUCH_AABB` settle timer in a 1-tick Bukkit task, stores the UUID in `PersistentDataContainer`, locks plates via `Powerable`/`AnaloguePowerable` + `BlockRedstoneEvent`, and handles 10-tick chunk recall tickets using `World#addPluginChunkTicket` across a 3×3 chunk area (`ENTITY_TICKING`).

### 2. On-Demand Chunk Ticketing & Recall Sequence
- [`FishingRodItemMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/FishingRodItemMixin.java):
  - At `@At("HEAD")` of `FishingRodItem#use`: inspects `DataComponents.CUSTOM_DATA` via [`RodTagHelper`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/util/RodTagHelper.java). If a valid active chamber exists, removes the tag and registry entry, plays `SoundEvents.FISHING_BOBBER_RETRIEVE` and emits `GameEvent.ITEM_INTERACT_FINISH`, triggers recall, and returns `InteractionResult.SUCCESS`. Stale tags are cleared and fall through to vanilla casting.
  - At `@At("RETURN")` of `FishingRodItem#use`: records the casting hand on `player.fishing`.
- [`InstrumentItemMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/InstrumentItemMixin.java):
  - At `@At("HEAD")` of `InstrumentItem#use`: inspects `DataComponents.CUSTOM_DATA` on Goat Horns via [`RodTagHelper`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/util/RodTagHelper.java), consumes any active chamber and triggers recall while letting vanilla `InstrumentItem#use` play the default horn sound and cooldown.
- [`ChamberManager`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/core/ChamberManager.java):
  - Uses a non-persistent `TicketType`:
    ```java
    new TicketType(
        TicketType.NO_TIMEOUT,
        TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE
    )
    ```
    so `persist() == false` and no custom entry is added to `BuiltInRegistries.TICKET_TYPE` (maintaining 100% vanilla client registry compatibility).
  - Calls `targetLevel.resetEmptyTime()` and adds `STASIS_TICKET_TYPE` with `RECALL_TICKET_RADIUS = 2` (`ChunkLevel.byStatus(FullChunkStatus.FULL) - 2 == 31`, entity-ticking level) for `RECALL_TICKET_DURATION_TICKS = 10` ticks.
  - If the plate is already entity-ticking, releases it immediately; otherwise queues `pendingPlateReleases` until the chunk reaches entity-ticking status so the pearl and trapdoor tick together cleanly.
  - Decrements active ticket timers on `ServerTickEvents.END_SERVER_TICK` and calls `removeTicketWithRadius` after 10 ticks.

### 3. World Persistence & Data Format
- [`StasisSavedData`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/data/StasisSavedData.java):
  - Extends `SavedData` (`SavedDataType` id `orbital_stasis:chambers` on 26.3 / `orbital_stasis_chambers` on 1.21.11) attached to the Overworld's `SavedDataStorage` (`server.overworld().getDataStorage().computeIfAbsent(TYPE)`).
  - Serializes via Mojang `Codec`:
    - `chambers`: `Map<UUID, ChamberData>` where [`ChamberData`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/data/ChamberData.java) stores `dimension` (`ResourceKey<Level>`), `plate_pos` (`BlockPos`), and `owner_uuid` (`UUID`).
    - `pending_unlocks`: `List<PlateKey>` (`dimension` + `pos`) for plates whose rods were destroyed while unloaded.
  - Maintains an in-memory `Map<PlateKey, Set<UUID>>` reverse index for `O(1)` plate lock lookups.
- [`RodTagHelper`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/util/RodTagHelper.java):
  - Reads/writes `"orbital_stasis_chamber_id"` inside `DataComponents.CUSTOM_DATA` via `CustomData.update(...)`, automatically removing the component if empty while preserving any unrelated custom data tags.

### 4. Orphan Prevention
- [`ServerLevelMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/ServerLevelMixin.java):
  - Injects into `ServerLevel#updatePOIOnBlockStateChange` (invoked by `Level#setBlock` on every server-side block state change) and removes all bindings at `pos` whenever a `BasePressurePlateBlock` is replaced by a different block (ignoring property updates such as `POWERED`/`POWER`).
- [`EntityMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/EntityMixin.java), [`ItemEntityMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/ItemEntityMixin.java), [`LivingEntityMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/LivingEntityMixin.java), & [`ItemEntityRemovalTracker`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/bridge/ItemEntityRemovalTracker.java):
  - Injects into `Entity#remove(Entity.RemovalReason)` at `@At("HEAD")` for `ItemEntity` instances where `reason.shouldDestroy()` is `true` (excluding chunk unloads and dimension transitions).
  - Distinguishes destruction/despawn from pickups by checking both `stack.isEmpty()` (player/hopper/merge) and `LivingEntity#take` via `ItemEntityRemovalTracker` (mobs such as allays, villagers, foxes, dolphins, and piglins that discard the `ItemEntity` without emptying its stack).
  - Recursively scans `DataComponents.CONTAINER` and `DataComponents.BUNDLE_CONTENTS` (up to depth 8) for bound rods when containers are destroyed intact (void/despawn).
  - Unlocks loaded plates immediately or records a `pending_unlock` applied on `ServerChunkEvents.CHUNK_LOAD` without force-loading unloaded chunks.

### Thread Safety & Performance
- All mutations to `StasisSavedData` and `ServerChunkCache` tickets execute strictly on the main server thread.
- Zero per-tick global iteration over world entities or loaded blocks; `ServerTickEvents.END_SERVER_TICK` performs an `O(1)` empty check when no recalls are active.

---

## Project Layout

```text
.
├── .github/workflows/
│   ├── build.yml
│   └── release.yml
├── build.gradle
├── gradle.properties
├── settings.gradle
├── versions/
│   ├── 26.3/
│   │   ├── build.gradle
│   │   └── src/ ... (Java 25, Fabric Loom)
│   ├── 1.21.11/
│   │   ├── build.gradle
│   │   └── src/ ... (Java 21, Fabric Loom Remap)
│   └── purpur-1.21.11/
│       ├── build.gradle
│       └── src/ ... (Java 21, Purpur/Paper API)
└── LICENSE
```

---

## Building & Testing

```bash
# Build, test, and collect Fabric 26.3, Fabric 1.21.11, and Purpur 1.21.11 JARs into build/libs/
./gradlew build

# Build and test a single target
./gradlew :mc26_3:build collectMc26_3Jars
./gradlew :mc1_21_11:build collectMc1_21_11Jars
./gradlew :purpur1_21_11:build collectPurpur1_21_11Jars

# Launch a local Fabric dedicated server for manual testing
./gradlew :mc26_3:runServer
./gradlew :mc1_21_11:runServer
```

The built JARs are collected into `build/libs/`:
- `orbital_stasis-0.4.1+mc26.3.jar`
- `orbital_stasis-0.4.1+mc1.21.11.jar`
- `orbital_stasis-0.4.1+purpur1.21.11.jar`

### Test Suites
- [`CommandPlateTest`](versions/26.3/src/test/java/com/zestiex/orbitalstasis/CommandPlateTest.java) & [`CommandPlateTest` (Purpur)](versions/purpur-1.21.11/src/test/java/com/zestiex/orbitalstasis/purpur/CommandPlateTest.java): Verifies `/orbitalstasis` name/command normalization, quoted parsing, CRUD, plate-removal cleanup, and backward-compatible Codec/YAML round-trips.
- [`BindDelayTest`](versions/26.3/src/test/java/com/zestiex/orbitalstasis/BindDelayTest.java) & [`BindDelayTest` (Purpur)](versions/purpur-1.21.11/src/test/java/com/zestiex/orbitalstasis/purpur/BindDelayTest.java): Verifies the 25-tick (`1.25s`) settle threshold and resets when leaving or switching pressure plates.
- [`StasisSavedDataTest`](versions/26.3/src/test/java/com/zestiex/orbitalstasis/StasisSavedDataTest.java) & [`ChamberRegistryTest`](versions/purpur-1.21.11/src/test/java/com/zestiex/orbitalstasis/purpur/ChamberRegistryTest.java): Serialization round-trips across Overworld/Nether/End, multi-item plate lock reference counting, `removeAllAtPlate`, `hasChamber`, and chunk-scoped `pending_unlocks`.
- [`RodTagHelperTest`](versions/26.3/src/test/java/com/zestiex/orbitalstasis/RodTagHelperTest.java) & [`ItemTagHelperTest`](versions/purpur-1.21.11/src/test/java/com/zestiex/orbitalstasis/purpur/ItemTagHelperTest.java): Tag read/write/clear lifecycle, malformed UUID handling, bindable item / goat-horn eligibility checks, and re-binding stale-tagged items.
- [`ChamberTicketConfigTest`](versions/26.3/src/test/java/com/zestiex/orbitalstasis/ChamberTicketConfigTest.java) & [`PlateGeometryTest`](versions/purpur-1.21.11/src/test/java/com/zestiex/orbitalstasis/purpur/PlateGeometryTest.java): Verifies recall ticket configuration (`level 31`, `10` ticks) and `TOUCH_AABB` intersection geometry.
- [`ModMetadataTest`](versions/26.3/src/test/java/com/zestiex/orbitalstasis/ModMetadataTest.java) & [`PluginMetadataTest`](versions/purpur-1.21.11/src/test/java/com/zestiex/orbitalstasis/purpur/PluginMetadataTest.java): Verifies `fabric.mod.json`, `orbital_stasis.mixins.json`, and `plugin.yml` metadata.

### Creating a Release

The [Release workflow](.github/workflows/release.yml) automatically compiles, tests, and publishes a GitHub Release with attached JARs:

- **Combined release (all 3 JARs):** Push a tag `v0.4.1` (or run **Actions → Release → Run workflow** with `target: all`).
- **Single-version release:** Push `v0.4.1+mc26.3`, `v0.4.1+mc1.21.11`, or `v0.4.1+purpur1.21.11` (or select `target` in **Actions → Release → Run workflow**).

---

## License

MIT — see [LICENSE](LICENSE).