# Special Command Pressure Plates Design (`v0.4.0`)

## Intent & Goal
Allow OP admins to turn any pressure plate into a special command-executing stasis pressure plate by standing on it and running `/orbitalstasis add <name> <command>`. Once configured, the pressure plate works identically to a normal bonded stasis pressure plate (players crouch-bind fishing rods or goat horns for 25 ticks, and recalls chunk-load and unpower the plate), with the added ability to execute the configured server command whenever a bound fishing rod or goat horn triggers recall on that plate.

## Non-Goals & Anti-Goals
- No non-OP access to `/orbitalstasis` management commands.
- No custom player placeholders (e.g., `{player}`) in executed commands; commands run verbatim as entered (with any leading `/` stripped).
- No custom lore, glint overrides, or item appearance changes on bound fishing rods or goat horns.
- No changes to the normal 25-tick crouch-to-bind workflow.

## Approaches Considered
1. **Extend existing persistence (`StasisSavedData` on Fabric / `chambers.yml` on Purpur) and look up special plates at recall time (Chosen):**
   - Store `command_plates` (`name`, `dimension`, `plate_pos`, `command`) alongside `chambers` and `pending_unlocks`.
   - Maintain reverse indexes by lowercase name and by plate position so `edit`, `delete`, `list`, plate-break cleanup, and recall lookup are immediate and consistent.
   - Trade-off: Adds an optional `command_plates` field to existing save files, remaining backward-compatible with `v0.3.x` worlds.
2. **Separate standalone storage file & manager:** Extra serialization boilerplate and synchronization risk on plate removal without meaningful benefit.
3. **Copy command onto bound items at bind time:** Would prevent `edit` and `delete` from taking effect on already-bound fishing rods or goat horns.

## Commands (OP-Only)
- **Permissions:** Permission level 2 (`Commands.LEVEL_GAMEMASTERS`) on Fabric; `orbitalstasis.admin` (default: `op`) on Purpur.
- **`/orbitalstasis add <name> <command>`:** Must be executed by a player standing on a pressure plate. Accepts unquoted or `"quoted"` names and commands, strips any leading `/`, rejects duplicate names or already-bound plates, and registers the special command plate.
- **`/orbitalstasis edit <name> <command>`:** Updates the command for an existing named plate from anywhere, tab-completing existing bond names.
- **`/orbitalstasis delete <name>`:** Removes the special command entry for `<name>` while leaving any active rod/horn stasis links intact as normal chambers. Tab-completes existing bond names.
- **`/orbitalstasis list`:** Lists all special command plates sorted by name with their bond name, dimension/world, coordinates (`x, y, z`), and command.

## Lifecycle & Execution
- **Execution:** When a bound fishing rod or goat horn triggers recall for a plate registered in `command_plates`, normal recall runs and the command executes with server/console privileges (immediately if the plate's chunk is already entity-ticking, or as soon as the recall ticket brings the chunk to entity-ticking/loaded state).
- **Reusability & Cleanup:** Special command plates remain active across recalls so players can bind new rods or horns repeatedly, until deleted via `/orbitalstasis delete <name>` or automatically cleaned up when the pressure plate block is broken/destroyed.

## Targets & Versioning
- Implemented identically across **Fabric `1.21.11`**, **Fabric `26.3`**, and **Purpur `1.21.11`**.
- Version bumped from `0.3.1` to `0.4.0`.
