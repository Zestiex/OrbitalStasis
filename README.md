# OrbitalStasis

A **server-side** Fabric mod for **Minecraft 26.3** (Java 25) and **Minecraft 1.21.11** (Java 21) that makes wireless fishing-rod and goat-horn ender pearl stasis chambers work reliably across dimension changes, chunk unloads, item storage, and server restarts — working seamlessly in **both Singleplayer (integrated server / LAN) and Dedicated Servers**, with **zero client-side installation required** for multiplayer players.

---

## Design Philosophy

- **Server-Side Only in Multiplayer, Ready for Singleplayer Too:** Declared with `"environment": "*"` and a `main` entrypoint in [`fabric.mod.json`](versions/26.3/src/main/resources/fabric.mod.json) while compiling strictly against `loom.serverOnlyMinecraftJar()` and guarding every Mixin with `ServerLevel` checks. Dedicated servers run it without requiring clients to install any mod, and singleplayer/LAN hosts get the exact same server-side mechanics out of the box.
- **Pure Vanilla Mechanics:** No cooldowns, combat tags, warm-up delays, per-player chamber caps, custom lore, custom glint overrides, or custom commands. Vanilla ender pearl chunk loading remains untouched.
- **Zero Marker Entities:** Pressure plates are locked directly at the block-state level without spawning invisible armor stands or marker entities.
- **Zero Idle Chunk Loading:** Chamber chunks are never kept force-loaded by OrbitalStasis while waiting; they load on demand for 10 server ticks only when a recall is triggered.

---

## Requirements & Installation

| Target | Java | Fabric Loader | Fabric API | Mod JAR | Client Mod Required (Multiplayer)? |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Minecraft 26.3** | `25` | `>= 0.20.1` | `0.169.0+26.3` | `orbital_stasis-0.1.2+mc26.3.jar` | **No** (unmodded vanilla clients can join) |
| **Minecraft 1.21.11** | `21` | `>= 0.20.1` | `0.141.7+1.21.11` | `orbital_stasis-0.1.2+mc1.21.11.jar` | **No** (unmodded vanilla clients can join) |

### Dedicated Server
1. Install **Fabric Loader** (`>= 0.20.1`) for your Minecraft version (`26.3` with Java 25, or `1.21.11` with Java 21).
2. Place the matching **Fabric API** and `orbital_stasis-0.1.2+mc<mc_version>.jar` into your server's `mods/` directory.
3. Start the server normally. Unmodded vanilla clients can connect and use stasis chambers immediately.

### Singleplayer / Open to LAN
1. Install **Fabric Loader** (`>= 0.20.1`) for your Minecraft version (`26.3` or `1.21.11`) on your client.
2. Place the matching **Fabric API** and `orbital_stasis-0.1.2+mc<mc_version>.jar` into your `.minecraft/mods/` directory.
3. Launch Minecraft and load any Singleplayer world (LAN guests still need zero mods).

---

## Player Guide (How It Works)

### 1. Build a Vanilla Stasis Chamber
Build any standard ender pearl stasis chamber:
- Water column (e.g., soul sand bubble column) holding a thrown ender pearl.
- A trapdoor positioned to collide with the pearl when closed, held open by a redstone signal from any pressure plate (`PressurePlateBlock` or `WeightedPressurePlateBlock` — wood, stone, polished blackstone, gold, or iron).

### 2. Bind a Fishing Rod or Goat Horn
Cast an unbound fishing rod so its bobber lands on the pressure plate, **or** throw (`Q`) an unbound Goat Horn onto the pressure plate:
- Once the bobber or dropped Goat Horn rests on the pressure plate for **~1.25 seconds (25 ticks)**, a crisp click sound (`SoundEvents.LEVER_CLICK`) plays and the item connects. (Fishing bobbers disappear cleanly; bound Goat Horns stay on the plate for you to pick up.) Reeling in or picking up the item before 1.25 seconds cancels binding.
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
- Once entity-ticking, the pressure plate unpowers, the adjacent trapdoor closes, and the suspended ender pearl collides and teleports you back to the chamber.

### Edge-Case Behavior

| Scenario | Behavior |
| :--- | :--- |
| **Stale, duplicated, or broken-chamber rod** | Right-clicking strips the invalid tag from the rod and casts a normal bobber. |
| **Bound pressure plate broken, mined, exploded, piston-pushed, or detached** | All chamber bindings at that `BlockPos` are immediately removed from the registry. |
| **Dropped bound rod destroyed** (lava, fire, cactus, explosion, void, 5-minute despawn) | The chamber binding is removed and the pressure plate unlocks immediately (or upon next chunk load if the chamber's chunk is currently unloaded). |
| **Shulker box / bundle containing a bound rod** | Picking up, storing, or breaking open (explosion/lava spilling items) preserves links; destroying the container intact (void or 5-minute despawn) unbinds all contained rods. |
| **Dropped rod picked up** (by a player, hopper, hopper minecart, allay, villager, fox, dolphin, or piglin) | Preserves the binding cleanly without unbinding the chamber. |
| **Multiple rods bound to the same pressure plate** | Plate remains locked until **all** bound rods for that `BlockPos` are consumed or destroyed. |

---

## Technical Architecture

### 1. Zero-Entity Pressure Plate Locking
- [`BasePressurePlateBlockMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/BasePressurePlateBlockMixin.java) & [`PressurePlateAccess`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/bridge/PressurePlateAccess.java):
  - Injects into `BasePressurePlateBlock#entityInside` at `@At("HEAD")`: when a `FishingHook` intersects `TOUCH_AABB.move(pos)` on a `ServerLevel`, records per-tick plate contact via [`FishingHookHandTracker`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/bridge/FishingHookHandTracker.java) while allowing vanilla plate behavior until settled.
  - Injects into `BasePressurePlateBlock#tick` and `#checkPressed` at `@At("HEAD")`: while [`ChamberManager#isPlateLocked`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/core/ChamberManager.java) is `true`, ensures signal `15` and cancels unpowering without scheduling idle block ticks.
- [`WeightedPressurePlateBlockMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/WeightedPressurePlateBlockMixin.java):
  - Injects into `WeightedPressurePlateBlock#getSignalStrength` at `@At("HEAD")` to return `15` while the plate is locked.
- [`FishingHookMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/FishingHookMixin.java) & [`FishingHookHandTracker`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/bridge/FishingHookHandTracker.java):
  - Stores the `InteractionHand` that spawned each `FishingHook` and runs a 25-tick (`1.25s`) settle timer across `FishingHook#tick()`, invoking [`ChamberManager#tryBindBobberToPlate`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/core/ChamberManager.java) to tag the rod, lock the plate, play `SoundEvents.LEVER_CLICK` (pitch `1.4F`), and discard the bobber.
- [`ItemEntityMixin`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/mixin/ItemEntityMixin.java):
  - Also runs a 25-tick (`1.25s`) settle timer across `ItemEntity#tick()` for dropped unbound Goat Horns intersecting a pressure plate's `TOUCH_AABB`, invoking [`ChamberManager#tryBindGoatHornToPlate`](versions/26.3/src/main/java/com/zestiex/orbitalstasis/core/ChamberManager.java) to tag the horn, lock the plate, and play `SoundEvents.LEVER_CLICK` (pitch `1.4F`).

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
│   └── 1.21.11/
│       ├── build.gradle
│       └── src/ ... (Java 21, Fabric Loom Remap)
└── LICENSE
```

---

## Building & Testing

```bash
# Build, test, and collect both 26.3 and 1.21.11 mod JARs into build/libs/
./gradlew build

# Build and test a single Minecraft target
./gradlew :mc26_3:build collectMc26_3Jars
./gradlew :mc1_21_11:build collectMc1_21_11Jars

# Launch a local dedicated server for manual testing
./gradlew :mc26_3:runServer
./gradlew :mc1_21_11:runServer
```

The built mod JARs are collected into `build/libs/`:
- `orbital_stasis-0.1.2+mc26.3.jar`
- `orbital_stasis-0.1.2+mc1.21.11.jar`

### Test Suites (Run for Each Target)
- [`BindDelayTest`](versions/26.3/src/test/java/com/zestiex/orbitalstasis/BindDelayTest.java): Verifies the 25-tick (`1.25s`) settle threshold and resets when leaving or switching pressure plates.
- [`StasisSavedDataTest`](versions/26.3/src/test/java/com/zestiex/orbitalstasis/StasisSavedDataTest.java): `Codec` / `NbtOps` serialization round-trips across Overworld/Nether/End, multi-item plate lock reference counting, `removeAllAtPlate`, and chunk-scoped `pending_unlocks`.
- [`RodTagHelperTest`](versions/26.3/src/test/java/com/zestiex/orbitalstasis/RodTagHelperTest.java): NBT tag read/write/clear lifecycle, malformed UUID handling, `CustomData` preservation of unrelated keys, and bindable item / goat-horn eligibility checks.
- [`ChamberTicketConfigTest`](versions/26.3/src/test/java/com/zestiex/orbitalstasis/ChamberTicketConfigTest.java): Verifies `RECALL_TICKET_RADIUS == 2` resolves to chunk level `31` (`ChunkLevel.isEntityTicking(31)`), `RECALL_TICKET_DURATION_TICKS == 10`, and `STASIS_TICKET_TYPE` flags (`doesLoad`, `doesSimulate`, `shouldKeepDimensionActive`, non-persistent).
- [`ModMetadataTest`](versions/26.3/src/test/java/com/zestiex/orbitalstasis/ModMetadataTest.java): Verifies `fabric.mod.json` uses `"environment": "*"` with the `main` entrypoint and target-specific `minecraft`/`java` bounds, and `orbital_stasis.mixins.json` registers all 9 mixins under `"mixins"` so both Singleplayer and Dedicated Servers load the mod.

### Creating a Release

The [Release workflow](.github/workflows/release.yml) automatically compiles, tests, and publishes a GitHub Release with attached mod JARs:

- **Combined release (both 26.3 & 1.21.11 JARs):** Push a tag `v0.1.2` (or run **Actions → Release → Run workflow** with `target: all`).
- **Single-version release:** Push `v0.1.2+mc26.3` or `v0.1.2+mc1.21.11` (or select `target: 26.3` / `target: 1.21.11` in **Actions → Release → Run workflow**).

---

## License

MIT — see [LICENSE](LICENSE).