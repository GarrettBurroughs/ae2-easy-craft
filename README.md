# AE2 Easy Craft (1.7.10)

Quality-of-life addon mod for **Applied Energistics 2 (`rv3-beta-6`)** targeting **Minecraft 1.7.10** and **Project Ozone 2: Reloaded (`2.4.0`)**, including optional support for p455w0rd's **Wireless Crafting Terminal (`ae2wct`)**.

## Planned Features
- **Craftable-Aware Pattern Shift-Click:** Shift-clicking an NEI recipe into the ME Pattern Terminal prioritizes Stored -> Craftable -> First NEI candidate fallback.
- **Crafting Terminal & WCT Ghost Grid + Confirmation Craft:** Missing craftable ingredients populate as ghost items in the 3x3 crafting grid, with an in-GUI button opening a combined crafting plan confirmation screen (with sequential CPU queueing) that crafts and populates directly into the grid.
- **Pattern Terminal Auto-Fill Blank Patterns Toggle:** Persistent toggle that refills blank patterns up to 64 from ME storage and autocrafts 1 at a time when storage is empty.
- **Pattern Terminal Auto-Export Toggle:** Persistent toggle that load-balances newly encoded crafting patterns into active ME Interfaces adjacent to Molecular Assemblers.

## Build & Test
- `./gradlew test` — Run fast Tier 1 pure-Java unit tests.
- `./gradlew build` — Compile, reobfuscate, and produce release jar in `build/libs/`.
- `./gradlew runServer` — Boot headless Forge 1.7.10 server with UniMixins + PO2's AE2/WCT/NEI stack.
- `./gradlew runClient` — Boot minimal dev client sandbox (local desktop).

## Production Installation (Project Ozone 2 `2.4.0`)
Place both jars into `mods/`:
1. `+unimixins-all-1.7.10-<version>.jar`
2. `ae2easycraft-<version>.jar`
