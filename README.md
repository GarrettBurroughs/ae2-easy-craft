# AE2 Easy Craft (1.7.10)

Quality-of-life addon mod for **Applied Energistics 2 (`rv3-beta-6`)** targeting **Minecraft 1.7.10** and **Project Ozone 2: Reloaded (`2.4.0`)**, with optional integration for p455w0rd's **Wireless Crafting Terminal (`ae2wct`)**.

## Features
- **Craftable-Aware Pattern Shift-Click (F1):** Shift-clicking an NEI recipe into the ME Pattern Terminal prioritizes **Stored -> Craftable -> First NEI candidate fallback** (respecting OreDict variants) without pulling real items from ME storage or player inventory.
- **Crafting Terminal & WCT Ghost Grid + Confirmation Craft (F2):** Shift-clicking an NEI recipe fills missing-but-craftable slots with translucent ghost items. Clicking the in-GUI craft button computes combined crafting plans asynchronously and opens an AE2-styled confirmation modal (`GuiGhostCraftConfirm`) showing total bytes, available/to-craft/missing breakdown (including cross-job shared-material contention), CPU selector, and sequential CPU queueing. Crafted items inject directly into the open 3x3 grid and safely deposit into ME storage if the terminal closes or goes out of wireless range.
- **Pattern Terminal Auto-Fill Blank Patterns Toggle (F3):** Persistent 3-state NBT cycle button on the ME Pattern Terminal: **Disabled** → **Fill from Storage** (refills up to 64, never crafts) → **Fill from Storage + Craft** (refills up to 64 and autocrafts 1 at a time via AE2's `ICraftingRequester` + `MultiCraftingTracker` when storage is empty).
- **Pattern Terminal Auto-Export Toggle (F4):** Persistent NBT toggle button on the ME Pattern Terminal that automatically exports newly encoded **crafting** patterns (never processing patterns) to an active ME Interface (`TileInterface` or `PartInterface`) adjacent to a Molecular Assembler, **load-balancing** across interfaces by adjacent assembler count and fewest used slots, after a brief configurable visual delay (`exportDelayTicks = 12`, ~0.6s) so you see the pattern appear in the slot before it exports.
- **Generic Non-Crafting (Processing) NEI Pattern Population (F5):** Enables NEI's `[?]` button on all non-crafting machine recipe tabs (Thermal Expansion Induction Smelter / Pulverizer / Redstone Furnace, Ender IO Alloy Smelter, AE2 Inscriber, vanilla Furnace, etc.) when the ME Pattern Terminal is open. Clicking `[?]` auto-switches to Processing Mode, merges duplicate inputs, preserves exact input/output stack sizes, and applies F1's Stored -> Craftable -> Fallback OreDict priority.

## Configuration (`config/ae2easycraft.cfg`)
- `pattern_terminal.allowUncraftableFallback` (default: `true`)
- `pattern_terminal.enableProcessingNeiTransfer` (default: `true`)
- `pattern_terminal.autoSwitchToProcessingMode` (default: `true`)
- `pattern_terminal.mergeDuplicateProcessingInputs` (default: `true`)
- `pattern_terminal.blankRefillTarget` (default: `64`)
- `pattern_terminal.blankCraftBatchSize` (default: `1`)
- `pattern_terminal.exportStrategy` (`LOAD_BALANCE` | `FIRST_FIT`, default: `LOAD_BALANCE`)
- `pattern_terminal.exportDuplicatePolicy` (`WARN` | `ALLOW` | `BLOCK`, default: `WARN`)
- `pattern_terminal.exportDelayTicks` (default: `12`, range `0..60`)
- `crafting_terminal.queueSequentialWhenSingleCpu` (default: `true`)
- `crafting_terminal.ghostOverlayColor` (default: `0x5540B0FF`)

## Build & Verification
- `./gradlew test` — Run fast Tier 1 pure-Java unit tests (34 tests across 8 suites).
- `./gradlew spotlessApply check build` — Format, lint (Checkstyle), test, compile, reobfuscate, and produce release jar in `build/libs/`.
- `./gradlew runServer -PauditMixins=true` — Boot headless Forge 1.7.10 server with UniMixins + PO2's AE2/WCT/NEI stack and run `MixinEnvironment.audit()`.
- `./gradlew runClient` — Boot minimal dev client sandbox on a local desktop.

## Production Installation (Project Ozone 2 `2.4.0`)
Place both jars into `mods/` (required on both client and server; 100% save-safe to add or remove):
1. `+unimixins-all-1.7.10-<version>.jar` *(leading `+` ensures Forge loads UniMixins first)*
2. `ae2easycraft-<version>.jar` *(reobfuscated release jar from `build/libs/`)*
