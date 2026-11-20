package com.ae2easycraft.pattern;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import com.ae2easycraft.Config;
import com.ae2easycraft.pattern.ProcessingRecipeCompactor.CompactedRecipe;
import com.ae2easycraft.pattern.ProcessingRecipeCompactor.RawIngredient;
import com.ae2easycraft.pattern.ProcessingRecipeCompactor.ResolvedSlot;

import appeng.api.config.SecurityPermissions;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.container.implementations.ContainerPatternTerm;
import appeng.items.storage.ItemViewCell;
import appeng.parts.reporting.PartPatternTerminal;
import appeng.util.Platform;
import appeng.util.prioitylist.IPartitionList;

/**
 * Server-side handler for Feature F5: populates the ME Pattern Terminal's Processing Mode
 * 9 input slots and 3 output slots from any non-crafting NEI machine recipe, auto-switching
 * to Processing Mode when configured and applying F1's Stored -> Craftable -> Fallback matcher.
 */
public final class ProcessingNEIShiftClickHandler {

    private static final int MAX_INPUT_SLOTS = 9;
    private static final int MAX_OUTPUT_SLOTS = 3;

    private ProcessingNEIShiftClickHandler() {}

    public static void handleProcessingTransfer(EntityPlayerMP player, int windowId, boolean switchToProcessingMode,
        List<ItemStack[]> rawInputCandidates, List<ItemStack> rawOutputs) {
        if (!Config.enableProcessingNeiTransfer || player == null || rawInputCandidates == null || rawOutputs == null) {
            return;
        }
        if (!(player.openContainer instanceof ContainerPatternTerm) || player.openContainer.windowId != windowId) {
            return;
        }

        ContainerPatternTerm container = (ContainerPatternTerm) player.openContainer;
        PartPatternTerminal patternTerminal = container.getPatternTerminal();
        if (patternTerminal == null) {
            return;
        }

        IGridNode node = container.getNetworkNode();
        if (node == null) {
            return;
        }
        IGrid grid = node.getGrid();
        if (grid == null) {
            return;
        }

        IStorageGrid storageGrid = grid.getCache(IStorageGrid.class);
        ICraftingGrid craftingGrid = grid.getCache(ICraftingGrid.class);
        ISecurityGrid securityGrid = grid.getCache(ISecurityGrid.class);
        if (storageGrid == null || securityGrid == null) {
            return;
        }
        if (!securityGrid.hasPermission(player, SecurityPermissions.EXTRACT)) {
            return;
        }

        if (patternTerminal.isCraftingRecipe()) {
            if (!Config.autoSwitchToProcessingMode || !switchToProcessingMode) {
                return;
            }
            patternTerminal.setCraftingRecipe(false);
        }

        IInventory inputInv = patternTerminal.getInventoryByName("crafting");
        IInventory outputInv = patternTerminal.getInventoryByName("output");
        if (inputInv == null || outputInv == null) {
            return;
        }

        IMEMonitor<IAEItemStack> itemMonitor = storageGrid.getItemInventory();
        final IItemList<IAEItemStack> storageList = itemMonitor != null ? itemMonitor.getStorageList() : null;
        final IPartitionList<IAEItemStack> viewFilter = ItemViewCell.createFilter(container.getViewCells());

        List<RawIngredient<ItemStack>> rawInputs = new ArrayList<>(rawInputCandidates.size());
        for (ItemStack[] variants : rawInputCandidates) {
            if (variants == null || variants.length == 0) {
                continue;
            }
            int count = extractRecipeCount(variants);
            List<ItemStack> cleaned = new ArrayList<>(variants.length);
            for (ItemStack v : variants) {
                if (v != null && v.getItem() != null) {
                    cleaned.add(v);
                }
            }
            if (!cleaned.isEmpty() && count > 0) {
                rawInputs.add(new RawIngredient<>(cleaned, count));
            }
        }

        List<ResolvedSlot<ItemStack>> rawOutSlots = new ArrayList<>(rawOutputs.size());
        for (ItemStack out : rawOutputs) {
            if (out != null && out.getItem() != null && out.stackSize > 0) {
                ItemStack normalized = AE2CraftableLookup.normalizeFallback(out);
                if (normalized != null) {
                    rawOutSlots.add(new ResolvedSlot<>(normalized, out.stackSize));
                }
            }
        }

        if (rawInputs.isEmpty() || rawOutSlots.isEmpty()) {
            return;
        }

        final int invStackLimit = Math.max(1, inputInv.getInventoryStackLimit());

        CompactedRecipe<ItemStack> compacted = ProcessingRecipeCompactor.compact(rawInputs, rawOutSlots, candidates -> {
            final java.util.Map<ItemStack, ItemStack> storedVariants = new java.util.IdentityHashMap<>();
            final java.util.Map<ItemStack, ItemStack> craftableVariants = new java.util.IdentityHashMap<>();

            CraftableRecipeMatcher.MatchResult<ItemStack> match = CraftableRecipeMatcher
                .selectForPattern(candidates, new CraftableRecipeMatcher.CandidateAvailability<ItemStack>() {

                    @Override
                    public boolean isStored(ItemStack cand) {
                        ItemStack concrete = AE2CraftableLookup
                            .findStoredVariant(cand, storageList, viewFilter, player);
                        if (concrete != null) {
                            storedVariants.put(cand, concrete);
                            return true;
                        }
                        return false;
                    }

                    @Override
                    public boolean isCraftable(ItemStack cand) {
                        ItemStack concrete = AE2CraftableLookup
                            .findCraftableVariant(cand, storageList, craftingGrid, viewFilter, player.worldObj);
                        if (concrete != null) {
                            craftableVariants.put(cand, concrete);
                            return true;
                        }
                        return false;
                    }
                }, Config.allowUncraftableFallback);

            if (!match.isMatched()) {
                return candidates.isEmpty() ? null : AE2CraftableLookup.normalizeFallback(candidates.get(0));
            }
            ItemStack selected = match.getSelected();
            if (match.getReason() == CraftableRecipeMatcher.MatchReason.STORED) {
                return storedVariants.get(selected);
            }
            if (match.getReason() == CraftableRecipeMatcher.MatchReason.CRAFTABLE) {
                return craftableVariants.get(selected);
            }
            return AE2CraftableLookup.normalizeFallback(selected);
        },
            Platform::isSameItemPrecise,
            stack -> Math.min(invStackLimit, Math.max(1, stack.getMaxStackSize())),
            Config.mergeDuplicateProcessingInputs,
            Math.min(MAX_INPUT_SLOTS, inputInv.getSizeInventory()),
            Math.min(MAX_OUTPUT_SLOTS, outputInv.getSizeInventory()));

        if (compacted.getInputs()
            .isEmpty()
            || compacted.getOutputs()
                .isEmpty()) {
            return;
        }

        // Clear all 9 input slots and write compacted inputs
        int inSize = Math.min(MAX_INPUT_SLOTS, inputInv.getSizeInventory());
        for (int i = 0; i < inSize; i++) {
            if (i < compacted.getInputs()
                .size()) {
                ResolvedSlot<ItemStack> slot = compacted.getInputs()
                    .get(i);
                ItemStack placed = slot.getItem()
                    .copy();
                placed.stackSize = slot.getCount();
                inputInv.setInventorySlotContents(i, placed);
            } else {
                inputInv.setInventorySlotContents(i, null);
            }
        }

        // Clear all 3 output slots and write compacted outputs
        int outSize = Math.min(MAX_OUTPUT_SLOTS, outputInv.getSizeInventory());
        for (int i = 0; i < outSize; i++) {
            if (i < compacted.getOutputs()
                .size()) {
                ResolvedSlot<ItemStack> slot = compacted.getOutputs()
                    .get(i);
                ItemStack placed = slot.getItem()
                    .copy();
                placed.stackSize = slot.getCount();
                outputInv.setInventorySlotContents(i, placed);
            } else {
                outputInv.setInventorySlotContents(i, null);
            }
        }

        inputInv.markDirty();
        outputInv.markDirty();
        if (patternTerminal.getHost() != null) {
            patternTerminal.getHost()
                .markForSave();
        }
        container.detectAndSendChanges();
    }

    private static int extractRecipeCount(ItemStack[] variants) {
        for (ItemStack v : Arrays.asList(variants)) {
            if (v != null && v.stackSize > 0) {
                return v.stackSize;
            }
        }
        return 1;
    }
}
