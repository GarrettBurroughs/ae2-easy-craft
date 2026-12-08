# Implementation Plan: AE2 Crafting QoL Mod for Project Ozone 2 (1.7.10)

## 1. Goal & Scope

Build a lightweight, standalone Minecraft **1.7.10** Forge addon mod (working name: **AE2 Easy Craft** / `ae2easycraft`) compatible with stock **Project Ozone 2: Reloaded `2.4.0`** (`appliedenergistics2-rv3-beta-6` + p455w0rd's `WirelessCraftingTerminal` + `NotEnoughItems`), implementing four cohesive quality-of-life features without replacing AE2 or breaking existing PO2 mods or saves.

### Core Features

| ID | Feature | Target Terminals | Summary |
| :--- | :--- | :--- | :--- |
| **F1** | **Craftable-Aware Pattern Shift-Click** | ME Pattern Terminal | When shift-clicking `[?]` in NEI into a Pattern Terminal, items with an existing autocrafting pattern in the ME network count as available (priority: Stored -> Craftable -> First NEI candidate fallback). |
| **F2** | **Ghost Grid & Confirmation Craft** | ME Crafting Terminal & Wireless Crafting Terminal | When shift-clicking `[?]` in NEI, missing ingredients that have a crafting pattern populate as semi-transparent ghost items in the 3×3 grid. Clicking the in-GUI button calculates and opens a **unified crafting plan confirmation screen** (queuing sequentially if fewer CPUs are free), then crafts and injects outputs directly into the crafting grid. |
| **F3** | **Auto-Fill Blank Patterns Toggle** | ME Pattern Terminal | Persistent toggle button that refills the Pattern Terminal's blank pattern slot up to **64** from ME storage, and requests an autocraft of **1 at a time** when storage is empty and the blank slot runs out. |
| **F4** | **Auto-Export to Assembler Interface Toggle** | ME Pattern Terminal | Persistent toggle button that automatically moves newly encoded **crafting** patterns into an active ME Interface (full-block or flat cable panel) adjacent to a Molecular Assembler on the same network, **load-balancing** across interfaces by assembler count and free slots. |

### Explicit Non-Goals (Keep Scope Focused)
- No custom blocks, items, or world-gen (100% save-safe to add or remove from an existing PO2 world).
- No custom NEI recipe-processor framework for non-crafting modded machines in Processing Mode (can be evaluated later if desired).
- No dependency on GTNH's `Applied-Energistics-2-Unofficial` or GTNH's `NotEnoughItems` forks.

---

## 2. High-Level Architecture

Because AE2 `rv3-beta-6` and p455w0rd's `WirelessCraftingTerminal` (WCT) are non-coremod Forge mods with private/internal container, GUI, and packet classes, the mod uses **UniMixins (GTNH Late Mixins)** to hook into both mods cleanly, with all business logic isolated in testable service classes and synchronized via a dedicated Forge `SimpleNetworkWrapper` channel.

```mermaid
flowchart TB
    subgraph Loader["Mixin Bootstrap (UniMixins)"]
        LML["LateMixinLoader (ILateMixinLoader)"]
        LML -->|"always (AE2 required)"| AE2M["AE2 Mixins (rv3-beta-6)"]
        LML -->|"if ae2wct loaded"| WCTM["WCT Mixins (optional)"]
    end

    subgraph Client["Client Side"]
        GPT["GuiPatternTerm Mixin<br/>(2 Toggle Buttons + Tooltips)"]
        GCT["GuiCraftingTerm & GuiWCT Mixins<br/>(Ghost Overlay + Craft Button)"]
        GCONF["GuiGhostCraftConfirm<br/>(Combined Plan Preview, CPU Select, Start/Cancel)"]
    end

    subgraph Net["Custom Network Channel (SimpleNetworkWrapper)"]
        P1["C2S TogglePatternOption"]
        P2["S2C SyncGhostGrid"]
        P3["C2S RequestGhostCraftPlan / ConfirmGhostCraft"]
        P4["S2C SyncGhostCraftPlan / GhostCraftStatus"]
    end

    subgraph Server["Server Side Services"]
        F1S["CraftableRecipeMatcher (F1)"]
        F2S["GhostCraftingManager + SessionRequester (F2)"]
        F3S["BlankPatternRefillService + CraftingTracker (F3)"]
        F4S["PatternExportService (F4)"]
    end

    GPT <--> P1
    GCT <--> P2
    GCT --> P3
    GCONF <--> P3
    GCONF <--> P4

    P1 --> F3S
    P1 --> F4S
    P3 --> F2S
    AE2M --> F1S
    AE2M --> F2S
    AE2M --> F3S
    AE2M --> F4S
    WCTM --> F2S
```

### Key Architectural Decisions
1. **Use Late Mixins (`ILateMixinLoader`), never early Mixins or Forge Access Transformers:**
   - Non-coremod mods (AE2, WCT) are not on the classpath during standard early Mixin init. UniMixins's `GTNHMixins` late phase runs after Forge discovers all mods and before mod construction.
   - Avoid Forge Access Transformers (`*_at.cfg`), which break decompiled Minecraft source attachment in RetroFuturaGradle; use Mixin `@Accessor` and `@Invoker` interfaces instead.
2. **Keep WCT integration soft-coupled:** Only register WCT mixins in `LateMixinLoader` when `Loader.isModLoaded("ae2wct")` (checked via the late mixin mod-ID set), so the mod works both with and without WCT.
3. **Never place fake `ItemStack`s into real `SlotCraftingMatrix` slots (F2):** Store ghost items in a parallel `ItemStack[9]` array on the container (via a Mixin duck interface `IGhostGridContainer`) and render them client-side only when the backing slot is empty. This eliminates item-duplication and ghost-crafting bugs.
4. **Use AE2's native `ICraftingRequester` API for direct delivery (F2 & F3):**
   - For **F3**, mix `ICraftingRequester` + AE2's built-in `CraftingTracker` directly onto `PartPatternTerminal` (identical to how AE2's Export Bus/Interface Crafting Cards work), preventing job spam and surviving chunk unloads.
   - For **F2**, submit missing-item jobs via a session-bound `ICraftingRequester`. AE2 invokes `injectCraftedItems(...)` *before* dumping outputs into ME storage, allowing crafted items to populate the open crafting grid directly and safely fall back into ME storage if the player closes the terminal or walks out of wireless range.

---

## 3. Environments Specification

### A. Development Environment
| Component | Specification | Notes |
| :--- | :--- | :--- |
| **OS** | Linux / Windows / macOS | Automated setup in cloud workspace `/home/antigravity/ae2-easy-craft` |
| **Gradle Daemon JDK** | **Eclipse Temurin JDK 25** | Required by `GTNHGradle 2.0.33` + Gradle `9.7.1` (`gradle-daemon-jvm.properties`) |
| **Target / Runtime JDK** | **Eclipse Temurin JDK 8** | Compiles Java 8 bytecode (with `jabel` syntax support) and launches MC 1.7.10 (`runClient` / `runServer`) |
| **Project Template** | **GTNewHorizons `ExampleMod1.7.10` starter** | Uses `RetroFuturaGradle` + `GTNHGradle` (modern Gradle 9 build, avoids defunct ForgeGradle 1.2 endpoints) |
| **Mixin Framework** | **UniMixins** (`com.github.LegacyModdingMC.UniMixins`) | Wired automatically by `usesMixins = true`; provides Mixin 0.8.5+, `MixinExtras`, `GTNHMixins` (`ILateMixinLoader`) |
| **Compile / Runtime Mod Deps** | Exact PO2 `2.4.0` jars fetched automatically via **CurseMaven** + **Covers1624 Maven** wrapped in `rfg.deobf(...)` | Zero manual jar copying; guarantees 100% binary & signature parity with PO2 `2.4.0` |

#### Automated PO2 `2.4.0` Dev Sandbox Dependencies (`dependencies.gradle` via `rfg.deobf`)
1. `curse.maven:applied-energistics-2-223794:2296430` (`appliedenergistics2-rv3-beta-6.jar`) *(compile + runtime)*
2. `curse.maven:wireless-crafting-terminal-244559:2460354` (`WirelessCraftingTerminal-1.7.10-rv3-1.8.7.9b.jar`) *(compile + runtime)*
3. `curse.maven:p455w0rds-library-255232:2359471` (`p455w0rdslib-1.7.10-1.0.4.jar`) *(runtime — WCT dependency)*
4. `curse.maven:notenoughitems-222211:2302312` (`NotEnoughItems-1.7.10-1.0.5.120-universal.jar`) *(compile + runtime)*
5. `curse.maven:codechickencore-222213:2262089` (`CodeChickenCore-1.7.10-1.0.7.47-universal.jar`) *(runtime — NEI dependency)*
6. `codechicken:CodeChickenLib:1.7.10-1.1.3.138:universal` (via `maven.covers1624.net`) *(runtime — avoids defunct CCL DepLoader)*
7. `curse.maven:baubles-227083:2224857` (`Baubles-1.7.10-1.0.1.10.jar`) *(runtime — WCT dependency)*
8. *(Optional compat test deps)* `ae2-stuff-225194:2256440` & `nei-addons-63352:2262120`

### B. Target Production Environment (Project Ozone 2: Reloaded `2.4.0`)
| Component | Requirement |
| :--- | :--- |
| **Minecraft / Forge** | `1.7.10` / Forge `10.13.4.1614` |
| **Required Additions to PO2 `mods/`** | 1. `+unimixins-all-1.7.10-<ver>.jar` *(leading `+` ensures Forge loads it alphabetically first)*<br/>2. `ae2easycraft-<ver>.jar` *(reobfuscated release jar from `build/libs/`)* |
| **Sides Required** | **Client & Server** (for both SP integrated server and MP dedicated servers) |
| **Save Compatibility** | Adds only two optional NBT booleans to `PartPatternTerminal` and transient `CraftingTracker` data; removing the mod cleanly drops those unused tags with zero world corruption. |

---

## 4. Phased Task Breakdown

### Phase 0: Project Setup, Bytecode Inspection & Harness
- [x] **0.1** Initialize project in `/home/antigravity/ae2-easy-craft` from `ExampleMod1.7.10` starter archive; configure `gradle.properties` (`modName = AE2 Easy Craft`, `modId = ae2easycraft`, `modGroup = com.ae2easycraft`, `usesMixins = true`, `mixinsPackage = mixins`, Java 8 bytecode output).
- [x] **0.2** Configure `dependencies.gradle` and `repositories.gradle` with CurseMaven + Covers1624 Maven `rfg.deobf(...)` PO2 `2.4.0` dependencies and JUnit 4 for Tier 1 tests.
- [x] **0.3** Verify `./gradlew build`, `./gradlew test`, and headless `./gradlew runServer` smoke test boot cleanly on Java 8 with UniMixins + AE2 + WCT + NEI active.
- [x] **0.4** Inspect exact bytecode/signatures of PO2's `appliedenergistics2-rv3-beta-6` and `WirelessCraftingTerminal-1.7.10-rv3-1.8.7.9b` jars via `javap -p -s` to lock in Mixin targets before coding:
  - AE2: `PacketNEIRecipe`, `ContainerPatternTerm`, `GuiPatternTerm`, `PartPatternTerminal`, `ContainerCraftingTerm`, `GuiCraftingTerm`, `TileInterface`, `PartInterface`, `DualityInterface`, `TileMolecularAssembler`, `MultiCraftingTracker`, `GuiCraftConfirm`, `ContainerCraftConfirm`.
  - WCT: `ContainerWirelessCraftingTerminal`, `GuiWirelessCraftingTerminal`, WCT's `PacketNEIRecipe`, and `WirelessTerminalGuiObject`.
- [x] **0.5** Implement core mod skeleton:
  - `@Mod` entrypoint (`AE2EasyCraftMod`) + proxies (`CommonProxy`, `ClientProxy`)
  - Forge `Configuration` file (`config/ae2easycraft.cfg`) with all confirmed defaults
  - `SimpleNetworkWrapper` packet registry (`NetworkHandler`)
  - `LateMixinLoader` (`@LateMixin` + `ILateMixinLoader`) loading `mixins.ae2easycraft.late.json` with conditional AE2 & WCT mixin lists
  - Smoke-test Mixin injection log lines (`MixinAppEngBootstrap` + `MixinWCTBootstrap`) verified at runtime + Tier 1 starter JUnit test (`ConfigDefaultsTest`).

---

### Phase 1: Feature F1 — Craftable-Aware Pattern Terminal Shift-Click
- [x] **1.1** Implement `CraftableRecipeMatcher` (pure helper class):
  - Given NEI's list of candidate `ItemStack` variants for a crafting slot, resolve in priority order:
    1. Exact/fuzzy match present in ME storage (`stackSize > 0`) or player inventory (preserves vanilla AE2 preference).
    2. Exact/fuzzy match marked `isCraftable() == true` in `IStorageGrid.getItemInventory().getStorageList()` (or `ICraftingGrid.getCraftingFor(...)`).
    3. **Fallback (enabled by default, `allowUncraftableFallback = true`):** First NEI candidate even if neither stored nor craftable, so the entire recipe still populates cleanly.
- [x] **1.2** Create `MixinPacketNEIRecipe` targeting `appeng.core.sync.packets.PacketNEIRecipe`:
  - Hook the `ContainerPatternTerm` branch (crafting mode) so `CraftableRecipeMatcher` is consulted for each slot.
  - Ensure container slots mark dirty and sync the pattern output slot cleanly (`ContainerPatternTerm.getAndUpdateOutput()`).
- [x] **1.3** Verify OreDict handling (e.g., planks, copper ingots, circuits) selects the specific variant that is stored, else craftable, else first NEI candidate.

---

### Phase 2: Feature F4 — Pattern Terminal Toggle: Auto-Export to Molecular Assembler Interface
- [x] **2.1** Create duck interface `IPatternTerminalSettings` and `MixinPartPatternTerminal` targeting `appeng.parts.reporting.PartPatternTerminal`:
  - Persist `boolean autoExportPattern` (and `boolean autoRefillBlank` for F3) in `readFromNBT` / `writeToNBT`.
- [x] **2.2** Create `PatternExportService`:
  - Guard: only run if the encoded `ItemStack` is a valid **crafting pattern** (`ICraftingPatternDetails.isCraftable() == true`). Never export processing patterns to Molecular Assemblers.
  - Scan active, powered grid nodes for both `TileInterface.class` and `PartInterface.class` on the terminal's `IGrid`.
  - Check adjacency to `TileMolecularAssembler`:
    - `PartInterface`: check only `part.getSide()`.
    - `TileInterface`: respect wrench orientation (`ForgeDirection.UNKNOWN` -> check all 6 sides; otherwise check only the pointed side).
  - Filter to interfaces with at least one empty slot in `duality.getPatterns()` (and optionally skip interfaces hidden from the Interface Terminal if configured).
  - Rank candidates (default **`LOAD_BALANCE`**: maximize adjacent Molecular Assemblers, then minimize used pattern slots; optional `FIRST_FIT` via config).
  - Optionally check if an identical recipe output already exists in `ICraftingGrid` and notify the player (configurable: `WARN` / `ALLOW` / `BLOCK`, default `WARN`).
  - Insert pattern into the empty slot, invoke `markDirty()` / `saveChanges()` (triggering `MENetworkCraftingPatternChange`), and clear the terminal's encoded output slot.
  - If no eligible slot exists, leave the pattern in the output slot and send a localized chat/status message.
- [x] **2.3** Create `MixinContainerPatternTerm`:
  - Sync both toggle booleans to client (`@GuiSync` or `detectAndSendChanges` + custom packet).
  - Hook `@Inject(method = "encode", at = @At("TAIL"))` to invoke `PatternExportService` when `autoExportPattern` is enabled.
- [x] **2.4** Create `MixinGuiPatternTerm` + `PacketTogglePatternOption` (C2S):
  - Render the Auto-Export toggle button (with clear on/off icon & hover tooltip) on the left button column of `GuiPatternTerm` (aligned with AE2's existing Sort/Search/Style buttons so it never overlaps NEI).

---

### Phase 3: Feature F3 — Pattern Terminal Toggle: Auto-Fill & Autocraft Blank Patterns
- [x] **3.1** Extend `MixinPartPatternTerminal` to implement `ICraftingRequester` and hold an AE2 `MultiCraftingTracker`:
  - Implement `getActionableNode()`, `getRequestedJobs()`, `injectCraftedItems(...)`, and `jobStateChange(...)`.
  - Persist `MultiCraftingTracker` state in `PartPatternTerminal` NBT (`readFromNBT` / `writeToNBT`) so in-flight Blank Pattern crafts survive chunk unloads.
- [x] **3.2** Create `BlankPatternRefillService`:
  - **Step 1 (Storage Refill to 64):** While the blank pattern slot count is below `blankRefillTarget` (default **`64`**), extract Blank Patterns (`AEApi.instance().definitions().materials().blankPattern()`) from `IStorageGrid.getItemInventory()` (`Actionable.MODULATE`) to top the slot up to 64 (respecting slot max stack size).
  - **Step 2 (Autocraft 1 at a time when empty):** If after pulling from storage the blank slot is still empty (`count < 1`), verify `ICraftingGrid.isCraftable(blankPattern)` and that `MultiCraftingTracker` does not already have an active request for blank patterns.
  - **Step 3:** Call `MultiCraftingTracker.handleCrafting(...)` for `blankCraftBatchSize` (default **`1`**) with bounded server-tick polling.
  - When the craft finishes, `injectCraftedItems(...)` inserts directly into the Pattern Terminal's blank slot and returns any overflow to AE2 storage.
- [x] **3.3** Hook triggers in `MixinContainerPatternTerm`:
  - Trigger refill check after `encode()`, when the toggle is switched ON, and when a player opens the Pattern Terminal with the toggle ON.
- [x] **3.4** Add the second toggle button (Auto-Fill Blank Patterns) to `MixinGuiPatternTerm` with clear tooltip (showing current state + whether Blank Patterns are craftable if storage is empty).

---

### Phase 4: Feature F2 — Ghost Grid, Confirmation Screen & Auto-Populate via Craft (Crafting Terminal & WCT)
- [x] **4.1** Design shared data structures & packets:
  - `IGhostGridContainer` (duck interface implemented via Mixin on both `ContainerCraftingTerm` and `ContainerWirelessCraftingTerminal`):
    - `ItemStack[] getGhostGrid()` (length 9)
    - `void setGhostSlot(int index, ItemStack stack)` / `void clearGhostGrid()`
    - `IGrid getTargetGrid()`, `IInventory getCraftingMatrix()`, `BaseActionSource getActionSource()`, `boolean isTerminalUsable()`
  - `PacketSyncGhostGrid` (S2C): syncs the 9 ghost slots + craftability status flags to the client.
  - `PacketClearGhostGrid` (C2S): clears ghost slots when the terminal clear button is clicked.
  - `PacketRequestGhostCraftPlan` (C2S): sent when the player clicks the Auto-Populate button to compute crafting plans for all current ghost items.
  - `PacketSyncGhostCraftPlan` (S2C): opens/updates **`GuiGhostCraftConfirm`** with the calculated combined plan (per-target summary, merged available/to-craft/missing ingredients, total bytes needed, free/compatible CPUs, sequential-queue flag if CPUs < distinct targets).
  - `PacketConfirmGhostCraft` (C2S): sent when the player clicks **Start** (with selected CPU preference or Auto) or **Cancel** (discarding pending plans and returning cleanly to the Crafting Terminal / WCT).
- [x] **4.2** Implement `GhostCraftingManager` & `GhostCraftingSession` (`ICraftingRequester`):
  - **Aggregation:** Group all non-null `ghostGrid[i]` entries (where real crafting slot `i` is still empty) into merged `(IAEItemStack, totalNeeded, List<Integer> targetSlots)` requests.
  - **Asynchronous Plan Calculation:**
    - Calculate `ICraftingJob`s via `ICraftingGrid.beginCraftingJob(...)` asynchronously on AE2's crafting thread, marshalling completed `Future<ICraftingJob>`s back to the server tick thread (`TickEvent.ServerTickEvent`) — *never mutate containers/grids off the main server thread!*
    - Merge plan telemetry across all ghost targets: sum required bytes (or max single-job bytes when queued sequentially), combine `toCraft`, `stored` (available), and `missing` items, and validate shared base-item totals against `IStorageGrid` to detect cross-job raw material contention before the user clicks **Start**.
    - Keep the pending `GhostCraftPlan` tied to the player's open session until confirmed, cancelled, or container closed.
  - **Confirmation GUI (`GuiGhostCraftConfirm`):**
    - Styled to match AE2's native `GuiCraftConfirm` (scrollable grid/list of items showing `To Craft`, `Available`, and red-highlighted `Missing` counts; header with total/peak bytes and distinct jobs count; CPU cycle button (`Auto` or specific CPU) plus clear indicator when jobs will run **sequentially** on fewer CPUs; **Start** button disabled when any raw material is missing or no CPU has enough bytes; **Cancel** returns seamlessly to the exact open Crafting Terminal or WCT without clearing ghost slots).
  - **Job execution, Sequential Queue & Direct Grid Population:**
    - When confirmed, submit jobs up to available compatible CPUs; any remaining jobs stay in the session's **sequential queue** and automatically re-plan/submit the next item as each `ICraftingLink` finishes in `jobStateChange(...)` (when `queueSequentialWhenSingleCpu = true`).
    - In `injectCraftedItems(link, items, mode)`:
      - If the player still has the same container open and `isTerminalUsable()` (power + wireless range valid), place 1 item into each matching empty slot that still has that ghost item, clear those ghost slots, call `onCraftMatrixChanged(...)`, send `PacketSyncGhostGrid`, and return any remaining `IAEItemStack` to AE2 (which stores leftovers in ME storage).
      - If the player closed the terminal, disconnected, or moved out of wireless range, return `items` untouched so AE2 deposits them safely into ME storage.
    - Clean up pending plans and active session links safely on `Container.onContainerClosed(...)` and `PlayerLoggedOutEvent`.
- [x] **4.3** Hook **AE2 Crafting Terminal**:
  - `MixinPacketNEIRecipe` (`ContainerCraftingTerm` branch): after vanilla AE2 fills available items from storage/inventory, populate `ghostGrid[i]` for any still-empty recipe slot that matches a craftable item in `storageList` (preferring craftable OreDict variant) and send `PacketSyncGhostGrid`.
  - `MixinContainerCraftingTerm` + `MixinContainerMEMonitorable`: implement `IGhostGridContainer`; clear `ghostGrid[i]` when a real item enters slot `i`, when Clear (`X`) is clicked, or when a craft output is taken; detach session on `onContainerClosed`.
  - `MixinGuiCraftingTerm` + `MixinGuiMEMonitorable`:
    - Render translucent ghost items (with a subtle blue/cyan highlight for craftable ghost slots) inside empty crafting matrix slots.
    - Add an **"Auto-Craft Ghost Items"** button next to the crafting grid (visible/enabled only when at least one ghost slot is populated), with tooltip listing the missing craftable items and opening `GuiGhostCraftConfirm` on click.
- [x] **4.4** Hook **Wireless Crafting Terminal (`ae2wct`)**:
  - `MixinWCTPacketNEIRecipe`: mirror the exact ghost-slot population logic using the shared `GhostRecipePopulator` helper.
  - `MixinContainerWirelessCraftingTerminal`: implement `IGhostGridContainer` (wiring WCT's `IGrid`, wireless power/range validation, crafting matrix inventory, and `onContainerClosed` cleanup).
  - `MixinGuiWirelessCraftingTerminal`: render ghost slots and the Auto-Craft button at WCT's exact GUI coordinates (accounting for WCT's extra armor/trash/magnet slots), and ensure Cancel/Start in `GuiGhostCraftConfirm` returns cleanly to WCT.

---

### Phase 5: Polish, Config & PO2 Compatibility Pass
- [x] **5.1** Add clean 16×16 GUI button icons (`assets/ae2easycraft/textures/gui/buttons.png`) matching AE2's visual aesthetic + `en_US.lang` localization keys.
- [x] **5.2** Expose Forge config options (`config/ae2easycraft.cfg`) with confirmed defaults:
  - `patternTerminal.allowUncraftableFallback` (default **`true`** — Stored -> Craftable -> First NEI candidate)
  - `patternTerminal.blankRefillTarget` (default **`64`**) / `blankCraftBatchSize` (default **`1`**)
  - `patternTerminal.exportStrategy` (`LOAD_BALANCE` | `FIRST_FIT`, default **`LOAD_BALANCE`**)
  - `patternTerminal.exportDuplicatePolicy` (`WARN` | `ALLOW` | `BLOCK`, default **`WARN`**)
  - `craftingTerminal.queueSequentialWhenSingleCpu` (default **`true`**) / `ghostOverlayColor`
- [x] **5.3** Multiplayer & Dedicated Server audit: verified zero `@SideOnly(Side.CLIENT)` / `net.minecraft.client.*` references leak into server code, verified zero `net.p455w0rd.*` references outside `com.ae2easycraft.mixins.wct`, verified all SRG mappings in `mixins.ae2easycraft.refmap.json` against obfuscated PO2 `2.4.0` jars, and verified live Forge `10.13.4.1614` dedicated server boot + `MixinEnvironment.audit()` with zero errors.

---

## 5. Plan for Easy & Fast Testing

Booting full Project Ozone 2 (180+ mods) takes 3–5 minutes per launch—far too slow for inner-loop coding. Use a **4-tier testing pyramid** so 95% of iteration takes seconds:

```mermaid
flowchart LR
    T1["Tier 1: JUnit Unit Tests<br/>(~2 sec, no Minecraft)"] --> T2["Tier 2: Minimal Dev Sandbox<br/>(~25 sec launch + HotSwap)"]
    T2 --> T3["Tier 3: Dev Server + Client<br/>(MP packet/sync checks)"]
    T3 --> T4["Tier 4: Cloned PO2 2.4.0<br/>(Final acceptance & save safety)"]
```

### Tier 1: Pure-Java Unit Tests (`./gradlew test`, ~2 seconds)
Keep core decision logic decoupled from Minecraft classes via thin adapter interfaces so JUnit tests run instantly without launching Forge (and run directly in this cloud workspace!):
- **F1:** `CraftableRecipeMatcherTest` — OreDict priority (Stored beats Craftable; Craftable beats Fallback; Fallback fills first NEI candidate when enabled).
- **F2:** `GhostAggregationTest` & `GhostPlanMergerTest` — merging duplicate ghost slots (e.g., 4× Plank -> 1 request of 4), combining multi-job plans + shared-resource shortage detection, sequential CPU queue scheduling, partial delivery math (craft outputs 4, grid needs 2, remainder 2 returned).
- **F3:** `BlankPatternRefillPolicyTest` — refill-to-64 from storage, only trigger 1-at-a-time craft when storage hits 0 and blank slot is empty, no duplicate craft when job in-flight.
- **F4:** `InterfaceSelectionTest` — filtering full interfaces, directional checks for rotated `TileInterface` vs flat `PartInterface`, `LOAD_BALANCE` vs `FIRST_FIT` ranking, processing-pattern rejection.

### Tier 2: Minimal Dev Sandbox + Pre-Built Creative Test World (`./gradlew runClient`, ~25 seconds)
1. **Minimal modset:** Automated via CurseMaven (`AE2 + WCT + NEI + CCC + CCL + Baubles + p455w0rdslib`), boots in ~20–30 seconds instead of 4 minutes.
2. **Pre-wired Creative Test World (`test-worlds/ae2_sandbox`):**
   - Build once in Creative and save a clean copy (with a Gradle task `resetTestWorld` that copies it fresh into `run/saves/` before any test run).
   - Include **three labeled test rigs** side by side:
     - **Rig 1 (Full Main ME Network):** Creative Energy Cell, ME Controller, ME Drive with pre-loaded items + OreDict duplicates, **4× Crafting CPUs** (64k + Co-Processors), **3× ME Interfaces next to Molecular Assemblers** (one full-block unrotated, one full-block wrenched away from MA as a negative test, one flat `PartInterface` facing an MA), 1× ME Interface next to a Furnace (negative test: must *not* receive auto-exported crafting patterns), Wireless Access Point + Security Terminal + linked WCT in player inventory, Pattern Terminal + Crafting Terminal + Interface Terminal. Pre-loaded patterns for `Planks`, `Sticks`, `Iron Gear`, `Blank Pattern`, and a multi-step item (e.g., `Piston` or `ME Formation Core`).
     - **Rig 2 (Constrained Network — Failure Testing):** 1× small Crafting CPU, low raw resources (e.g., 5 Iron Ingots total), and 1× full Interface (all 9 slots occupied) to test confirmation screen missing-material red highlights, shared-resource contention, single-CPU sequential queueing, and full-interface fallback messages.
     - **Rig 3 (Wireless Range Test):** Teleport command block (`tp` 100 blocks away) to test closing/moving out of WCT range mid-craft and verifying crafted items safely return to ME storage without loss.
3. **IntelliJ Debug HotSwap:** Launch `runClient` in **Debug** mode; for method-body edits (GUI alignment, rendering tints, selection heuristics, tooltips), recompile (`Ctrl+F9`) to HotSwap live without restarting Minecraft.

### Tier 3: Headless Dedicated Server Smoke Test (`./gradlew runServer`)
Run `./gradlew runServer` in this cloud workspace (and alongside `runClient` locally) at the end of every phase to verify:
- Forge `10.13.4.1614` + UniMixins + AE2 + WCT + NEI + `ae2easycraft` boot cleanly with late mixins actively applied.
- Zero `NoClassDefFoundError` on dedicated server (`GuiScreen` / OpenGL client classes strictly isolated).
- Toggle button state persists across disconnects and syncs to a second player viewing the same Pattern Terminal.

### Tier 4: Cloned Project Ozone 2 `2.4.0` Staging Instance
1. **Clone your PO2 instance** in Prism Launcher / MultiMC (e.g., `PO2-2.4.0-ModDev`) — never test dev jars against your main survival save.
2. Drop `+unimixins-all-1.7.10-*.jar` and the release jar from `build/libs/` into `<PO2-ModDev>/minecraft/mods/`.
3. Run the **PO2 Acceptance Checklist**:
   - [ ] Pack boots cleanly with `+unimixins-all` + `ae2easycraft` alongside all 180+ PO2 mods (including `AE2 Stuff`, `NEI Addons`, `Applied Exchange`, `Logistics Pipes`).
   - [ ] **F1:** Shift-clicking a Kappa/Titan MineTweaker recipe in Pattern Terminal populates stored -> craftable -> fallback candidates with the right OreDict variants.
   - [ ] **F2 (Wired & Wireless):** Shift-clicking a multi-step recipe with 2+ missing craftable ingredients shows translucent ghost items; clicking the craft button opens `GuiGhostCraftConfirm` with combined plans; clicking Start crafts (queuing sequentially on 1 CPU if needed) and populates directly into the 3×3 grid; Cancel returns cleanly to the terminal; closing mid-craft safely puts finished items into ME storage.
   - [ ] **F3:** Encoding patterns with Auto-Fill ON tops up blank patterns to 64 from storage, and when storage hits 0 and the blank slot runs empty, crafts 1 at a time (no job spam) and refills the slot.
   - [ ] **F4:** Encoding a *crafting* pattern with Auto-Export ON load-balances it into an MA-adjacent Interface and makes it immediately craftable; encoding a *processing* pattern leaves it in the output slot; full interfaces produce a clean notification.
   - [ ] **Save-removal safety:** Remove `ae2easycraft` jar, reload world backup — no missing-item warnings or crashes.

---

## 6. Confirmed Design Decisions

| # | Area | Confirmed Choice |
| :--- | :--- | :--- |
| **1** | **F1 Uncraftable Fallback** | **Fill in anyway** — priority order: Stored -> Craftable -> First NEI candidate (`allowUncraftableFallback = true`). |
| **2** | **F2 Craft Confirmation** | **Open a confirmation screen (`GuiGhostCraftConfirm`)** displaying combined crafting plans (bytes, available/to-craft/missing materials, CPU selection, Start/Cancel). |
| **3** | **F2 Single-CPU Queueing** | **Yes, queue sequentially** when fewer CPUs are free than distinct missing ghost items (`queueSequentialWhenSingleCpu = true`). |
| **4** | **F3 Blank Pattern Refill & Craft** | **Refill up to 64** from ME storage; when out of stock and blank slot is empty, **craft 1 at a time** (`blankRefillTarget = 64`, `blankCraftBatchSize = 1`). |
| **5** | **F4 Interface Placement Policy** | **Load-balance** across interfaces with the most adjacent Molecular Assemblers / fewest used slots (`exportStrategy = LOAD_BALANCE`). |
| **6** | **Project Setup** | Automated cloud workspace at `/home/antigravity/ae2-easy-craft` using CurseMaven + Covers1624 Maven (`rfg.deobf`). |
