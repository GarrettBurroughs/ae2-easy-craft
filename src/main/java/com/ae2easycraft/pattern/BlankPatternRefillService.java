package com.ae2easycraft.pattern;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import com.ae2easycraft.Config;
import com.ae2easycraft.bridge.IPatternTerminalSettings;
import com.google.common.base.Optional;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.security.MachineSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEItemStack;
import appeng.helpers.MultiCraftingTracker;
import appeng.parts.reporting.PartPatternTerminal;
import appeng.tile.inventory.AppEngInternalInventory;
import appeng.util.InventoryAdaptor;
import appeng.util.Platform;
import appeng.util.inv.WrapperInventoryRange;
import appeng.util.item.AEItemStack;

/**
 * Server-side service for Feature F3: refills blank patterns from ME storage up to
 * {@link Config#blankRefillTarget} (default 64) and autocrafts {@link Config#blankCraftBatchSize}
 * (default 1) via AE2's {@link MultiCraftingTracker} when empty.
 */
public final class BlankPatternRefillService {

    private static final int BLANK_SLOT_INDEX = 0;
    private static final int MAX_PENDING_POLL_TICKS = 20;

    // Tracks pattern terminals with a pending Future<ICraftingJob> and remaining poll ticks so
    // MultiCraftingTracker finishes submitting the job without spinning indefinitely if materials
    // or crafting CPUs are unavailable.
    private static final Map<PartPatternTerminal, Integer> PENDING_CRAFT_POLLS = new WeakHashMap<>();

    private BlankPatternRefillService() {}

    public static void tryRefill(PartPatternTerminal terminal) {
        if (terminal == null || !(terminal instanceof IPatternTerminalSettings)) {
            return;
        }
        IPatternTerminalSettings settings = (IPatternTerminalSettings) terminal;
        BlankFillMode fillMode = settings.ae2easycraft$getBlankFillMode();
        if (!fillMode.isEnabled()) {
            settings.ae2easycraft$setBlankCraftPending(false);
            PENDING_CRAFT_POLLS.remove(terminal);
            return;
        }

        TileEntity hostTile = terminal.getTile();
        if (hostTile == null || hostTile.getWorldObj() == null || hostTile.getWorldObj().isRemote) {
            return;
        }
        World world = hostTile.getWorldObj();

        IGridNode node = terminal.getGridNode();
        if (node == null || !node.isActive()) {
            return;
        }
        IGrid grid = node.getGrid();
        if (grid == null) {
            return;
        }

        ItemStack blankTemplate = getBlankPatternTemplate();
        if (blankTemplate == null) {
            return;
        }
        IAEItemStack blankAe = AEItemStack.create(blankTemplate);
        if (blankAe == null) {
            return;
        }

        AppEngInternalInventory patternInv = settings.ae2easycraft$getPatternInventory();
        if (patternInv == null) {
            return;
        }

        ItemStack currentSlot = patternInv.getStackInSlot(BLANK_SLOT_INDEX);
        if (currentSlot != null && !isBlankPattern(currentSlot)) {
            return;
        }
        int currentCount = currentSlot != null ? currentSlot.stackSize : 0;
        int maxStack = Math.min(blankTemplate.getMaxStackSize(), patternInv.getInventoryStackLimit());

        IStorageGrid storageGrid = grid.getCache(IStorageGrid.class);
        IEnergyGrid energyGrid = grid.getCache(IEnergyGrid.class);
        ICraftingGrid craftingGrid = grid.getCache(ICraftingGrid.class);
        if (storageGrid == null || energyGrid == null) {
            return;
        }

        IMEMonitor<IAEItemStack> itemMonitor = storageGrid.getItemInventory();
        if (itemMonitor == null) {
            return;
        }

        IAEItemStack storedEntry = itemMonitor.getStorageList()
            .findPrecise(blankAe);
        long availableInStorage = storedEntry != null ? storedEntry.getStackSize() : 0L;

        MultiCraftingTracker tracker = settings.ae2easycraft$getBlankCraftingTracker();
        boolean hasActiveLink = tracker != null && !tracker.getRequestedJobs()
            .isEmpty();
        boolean pendingFuture = settings.ae2easycraft$isBlankCraftPending();
        boolean craftable = isBlankPatternCraftable(grid, world);

        BlankPatternRefillPolicy.RefillPlan plan = BlankPatternRefillPolicy.compute(
            fillMode,
            currentCount,
            maxStack,
            Config.blankRefillTarget,
            Config.blankCraftBatchSize,
            availableInStorage,
            craftable,
            hasActiveLink);

        MachineSource source = new MachineSource(terminal);

        // Step 1: Pull stored blank patterns up to target (64)
        if (plan.getExtractFromStorage() > 0) {
            IAEItemStack request = blankAe.copy();
            request.setStackSize(plan.getExtractFromStorage());
            IAEItemStack extracted = Platform.poweredExtraction(energyGrid, itemMonitor, request, source);
            if (extracted != null && extracted.getStackSize() > 0) {
                int added = (int) extracted.getStackSize();
                if (currentSlot == null) {
                    ItemStack newStack = blankTemplate.copy();
                    newStack.stackSize = added;
                    patternInv.setInventorySlotContents(BLANK_SLOT_INDEX, newStack);
                } else {
                    currentSlot.stackSize += added;
                    patternInv.setInventorySlotContents(BLANK_SLOT_INDEX, currentSlot);
                }
                if (terminal.getHost() != null) {
                    terminal.getHost()
                        .markForSave();
                }
                currentCount += added;
            }
        }

        // Step 2: Poll pending crafting job or start a new 1-at-a-time craft only in STORAGE_AND_CRAFT mode
        if (!fillMode.allowsCrafting()) {
            settings.ae2easycraft$setBlankCraftPending(false);
            PENDING_CRAFT_POLLS.remove(terminal);
            return;
        }

        if (tracker != null && craftingGrid != null
            && (pendingFuture || (currentCount < 1 && plan.getCraftToRequest() > 0))) {
            int craftQty = Math.min(Math.max(1, Config.blankCraftBatchSize), maxStack);
            IAEItemStack toCraft = blankAe.copy();
            toCraft.setStackSize(craftQty);

            InventoryAdaptor blankSlotAdaptor = InventoryAdaptor.getAdaptor(
                new WrapperInventoryRange(patternInv, BLANK_SLOT_INDEX, 1, true),
                net.minecraftforge.common.util.ForgeDirection.UNKNOWN);

            boolean submitted = tracker
                .handleCrafting(0, craftQty, toCraft, blankSlotAdaptor, world, grid, craftingGrid, source);
            boolean nowHasLink = !tracker.getRequestedJobs()
                .isEmpty();

            if (submitted || nowHasLink) {
                settings.ae2easycraft$setBlankCraftPending(false);
                PENDING_CRAFT_POLLS.remove(terminal);
            } else if (currentCount < 1 && craftable) {
                int polls = PENDING_CRAFT_POLLS.getOrDefault(terminal, 0) + 1;
                if (polls <= MAX_PENDING_POLL_TICKS) {
                    // handleCrafting started the async Future<ICraftingJob>; poll briefly until submitted
                    settings.ae2easycraft$setBlankCraftPending(true);
                    PENDING_CRAFT_POLLS.put(terminal, polls);
                } else {
                    // Timed out (missing raw materials or no free CPU); stop per-tick polling
                    settings.ae2easycraft$setBlankCraftPending(false);
                    PENDING_CRAFT_POLLS.remove(terminal);
                }
            } else {
                settings.ae2easycraft$setBlankCraftPending(false);
                PENDING_CRAFT_POLLS.remove(terminal);
            }
        }
    }

    /**
     * Direct delivery callback from {@code ICraftingRequester#injectCraftedItems} on {@code PartPatternTerminal}.
     */
    public static IAEItemStack injectCraftedBlankPatterns(PartPatternTerminal terminal, IAEItemStack items,
        Actionable mode) {
        if (terminal == null || items == null
            || items.getStackSize() <= 0
            || !(terminal instanceof IPatternTerminalSettings)) {
            return items;
        }
        ItemStack deliveredStack = items.getItemStack();
        if (!isBlankPattern(deliveredStack)) {
            return items;
        }

        IPatternTerminalSettings settings = (IPatternTerminalSettings) terminal;
        AppEngInternalInventory patternInv = settings.ae2easycraft$getPatternInventory();
        if (patternInv == null) {
            return items;
        }

        ItemStack existing = patternInv.getStackInSlot(BLANK_SLOT_INDEX);
        if (existing != null && !isBlankPattern(existing)) {
            return items;
        }

        int current = existing != null ? existing.stackSize : 0;
        int maxAllowed = Math.min(
            Math.min(deliveredStack.getMaxStackSize(), patternInv.getInventoryStackLimit()),
            Math.max(1, Config.blankRefillTarget));
        int space = Math.max(0, maxAllowed - current);
        if (space <= 0) {
            return items;
        }

        long toInsert = Math.min(space, items.getStackSize());
        if (mode == Actionable.MODULATE) {
            if (existing == null) {
                ItemStack placed = deliveredStack.copy();
                placed.stackSize = (int) toInsert;
                patternInv.setInventorySlotContents(BLANK_SLOT_INDEX, placed);
            } else {
                existing.stackSize += (int) toInsert;
                patternInv.setInventorySlotContents(BLANK_SLOT_INDEX, existing);
            }
            if (terminal.getHost() != null) {
                terminal.getHost()
                    .markForSave();
            }
        }

        long remainder = items.getStackSize() - toInsert;
        if (remainder <= 0) {
            return null;
        }
        IAEItemStack leftover = items.copy();
        leftover.setStackSize(remainder);
        return leftover;
    }

    public static void onServerTick() {
        if (PENDING_CRAFT_POLLS.isEmpty()) {
            return;
        }
        List<PartPatternTerminal> snapshot = new ArrayList<>(PENDING_CRAFT_POLLS.keySet());
        for (PartPatternTerminal term : snapshot) {
            if (term == null || term.getTile() == null
                || term.getTile()
                    .isInvalid()) {
                PENDING_CRAFT_POLLS.remove(term);
                continue;
            }
            tryRefill(term);
        }
    }

    public static void clearAll() {
        PENDING_CRAFT_POLLS.clear();
    }

    public static boolean isBlankPatternCraftable(IGrid grid, World world) {
        if (grid == null || world == null) {
            return false;
        }
        ItemStack blank = getBlankPatternTemplate();
        if (blank == null) {
            return false;
        }
        IAEItemStack blankAe = AEItemStack.create(blank);
        if (blankAe == null) {
            return false;
        }
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        if (storage != null && storage.getItemInventory() != null) {
            IAEItemStack entry = storage.getItemInventory()
                .getStorageList()
                .findPrecise(blankAe);
            if (entry != null && entry.isCraftable()) {
                return true;
            }
        }
        ICraftingGrid crafting = grid.getCache(ICraftingGrid.class);
        if (crafting != null) {
            Collection<?> patterns = crafting.getCraftingFor(blankAe, null, 0, world);
            return patterns != null && !patterns.isEmpty();
        }
        return false;
    }

    public static boolean isBlankPattern(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        return AEApi.instance()
            .definitions()
            .materials()
            .blankPattern()
            .isSameAs(stack);
    }

    public static ItemStack getBlankPatternTemplate() {
        Optional<ItemStack> maybe = AEApi.instance()
            .definitions()
            .materials()
            .blankPattern()
            .maybeStack(1);
        return maybe.isPresent() ? maybe.get() : null;
    }
}
