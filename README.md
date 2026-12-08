# OrbitalStasis

A strictly **server-side** Fabric mod for **Minecraft 26.3** (Java 25) that makes wireless fishing-rod ender pearl stasis chambers work reliably across dimension changes, chunk unloads, item storage, and server restarts — with **zero client-side installation required**.

## How It Works (Vanilla UX)

1. Build a normal ender pearl stasis chamber with any pressure plate (wooden, stone, polished blackstone, or weighted gold/iron) holding open an adjacent trapdoor above a bubble column with your thrown ender pearl.
2. Cast a fishing rod so its bobber lands on the pressure plate:
   - The plate locks in its powered state (no armor stands or marker entities).
   - The bobber is cleanly discarded and its unique `chamberId` UUID is written into the fishing rod's `minecraft:custom_data` component.
   - You can travel to other dimensions, unload chunks, store the rod in chests/bundles/shulker boxes/ender chests, or restart the server.
3. Right-click the bound fishing rod anywhere, in any dimension:
   - The `chamberId` is consumed, the vanilla fishing rod retrieve sound plays, and the target chunk receives a temporary entity-ticking (`level 31`) ticket for **10 server ticks**.
   - The pressure plate unpowers, the trapdoor closes, and your suspended ender pearl collides and teleports you home.
   - If the chamber was broken or the rod was duplicated/stale, the tag is stripped and the rod casts normally.

## Architecture

- **Zero-Entity Pressure Plate Locking**:
  - [`BasePressurePlateBlockMixin`](src/main/java/com/zestiex/orbitalstasis/mixin/BasePressurePlateBlockMixin.java) & [`WeightedPressurePlateBlockMixin`](src/main/java/com/zestiex/orbitalstasis/mixin/WeightedPressurePlateBlockMixin.java) intercept bobber collisions (`entityInside`) and cancel scheduled unpower ticks (`tick` / `checkPressed`) for locked plates without spawning entities or scheduling idle ticks.
- **On-Demand Chunk Loading**:
  - [`FishingRodItemMixin`](src/main/java/com/zestiex/orbitalstasis/mixin/FishingRodItemMixin.java) & [`ChamberManager`](src/main/java/com/zestiex/orbitalstasis/core/ChamberManager.java) add a non-persistent `TicketType` (`radius = 2` -> chunk level `31`, entity-ticking) for `10` server ticks and remove it cleanly via `ServerTickEvents.END_SERVER_TICK`.
- **World Persistence & Orphan Cleanup**:
  - [`StasisSavedData`](src/main/java/com/zestiex/orbitalstasis/data/StasisSavedData.java) persists active bindings (`UUID -> ChamberData`) and deferred unlocks to the Overworld's `SavedDataStorage` via Mojang `Codec`.
  - [`ServerLevelMixin`](src/main/java/com/zestiex/orbitalstasis/mixin/ServerLevelMixin.java) immediately removes bindings when a pressure plate is broken or replaced.
  - [`EntityMixin`](src/main/java/com/zestiex/orbitalstasis/mixin/EntityMixin.java), [`ItemEntityMixin`](src/main/java/com/zestiex/orbitalstasis/mixin/ItemEntityMixin.java), and [`LivingEntityMixin`](src/main/java/com/zestiex/orbitalstasis/mixin/LivingEntityMixin.java) unbind chambers when dropped bound fishing rods (or containers holding them) are destroyed or despawn, while ignoring chunk unloads and player/hopper/mob pickups.

## Building & Testing

```bash
./gradlew build
```

The server mod jar is output to `build/libs/orbital_stasis-0.1.0.jar`.

## License

MIT — see [LICENSE](LICENSE).