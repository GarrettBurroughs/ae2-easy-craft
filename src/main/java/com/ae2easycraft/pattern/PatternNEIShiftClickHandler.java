package com.ae2easycraft.pattern;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;

import com.ae2easycraft.Config;
import com.ae2easycraft.bridge.IPatternTerminalContainer;

import appeng.api.config.SecurityPermissions;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.container.ContainerNull;
import appeng.container.implementations.ContainerPatternTerm;
import appeng.items.storage.ItemViewCell;
import appeng.util.Platform;
import appeng.util.prioitylist.IPartitionList;

/**
 * Handles Feature F1: NEI recipe shift-click into the ME Pattern Terminal,
 * prioritizing Stored -> Craftable -> First NEI candidate fallback without ever
 * extracting real items from ME storage or player inventory.
 */
public final class PatternNEIShiftClickHandler {

    private PatternNEIShiftClickHandler() {}

    public static void handlePatternTerminalTransfer(ContainerPatternTerm container, ItemStack[][] recipe,
        EntityPlayerMP player) {
        if (container == null || recipe == null || player == null) {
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
        IInventory craftMatrix = container.getInventoryByName("crafting");

        if (storageGrid == null || securityGrid == null || craftMatrix == null) {
            return;
        }
        if (!securityGrid.hasPermission(player, SecurityPermissions.EXTRACT)) {
            return;
        }

        // Validate that NEI transferred a valid crafting recipe, matching vanilla AE2 behavior
        InventoryCrafting testInv = new InventoryCrafting(new ContainerNull(), 3, 3);
        for (int i = 0; i < 9 && i < recipe.length; i++) {
            if (recipe[i] != null) {
                for (ItemStack candidate : recipe[i]) {
                    if (candidate != null) {
                        testInv.setInventorySlotContents(i, AE2CraftableLookup.normalizeFallback(candidate));
                        break;
                    }
                }
            }
        }

        IRecipe matchedRecipe = Platform.findMatchingRecipe(testInv, player.worldObj);
        if (matchedRecipe == null) {
            return;
        }
        ItemStack expectedOutput = matchedRecipe.getCraftingResult(testInv);
        if (expectedOutput == null) {
            return;
        }

        IMEMonitor<IAEItemStack> itemMonitor = storageGrid.getItemInventory();
        IItemList<IAEItemStack> storageList = itemMonitor != null ? itemMonitor.getStorageList() : null;
        IPartitionList<IAEItemStack> viewFilter = ItemViewCell.createFilter(container.getViewCells());

        int size = Math.min(9, craftMatrix.getSizeInventory());
        for (int slot = 0; slot < size; slot++) {
            ItemStack[] rawCandidates = slot < recipe.length ? recipe[slot] : null;
            if (rawCandidates == null || rawCandidates.length == 0) {
                craftMatrix.setInventorySlotContents(slot, null);
                continue;
            }

            ItemStack resolved = resolveSlotCandidate(
                rawCandidates,
                slot,
                testInv,
                matchedRecipe,
                expectedOutput,
                storageList,
                craftingGrid,
                viewFilter,
                player);

            craftMatrix.setInventorySlotContents(slot, resolved);
            // Keep testInv consistent with resolved candidate for subsequent slots if valid
            if (resolved != null) {
                testInv.setInventorySlotContents(slot, resolved);
            }
        }

        container.onCraftMatrixChanged(craftMatrix);
        if (container instanceof IPatternTerminalContainer) {
            ((IPatternTerminalContainer) container).ae2easycraft$updateCraftingOutput();
        }
        container.detectAndSendChanges();
    }

    private static ItemStack resolveSlotCandidate(ItemStack[] rawCandidates, int slot, InventoryCrafting testInv,
        IRecipe matchedRecipe, ItemStack expectedOutput, IItemList<IAEItemStack> storageList,
        ICraftingGrid craftingGrid, IPartitionList<IAEItemStack> viewFilter, EntityPlayerMP player) {
        List<ItemStack> candidates = Arrays.asList(rawCandidates);
        Map<ItemStack, ItemStack> storedResolved = new HashMap<>();
        Map<ItemStack, ItemStack> craftableResolved = new HashMap<>();

        CraftableRecipeMatcher.CandidateAvailability<ItemStack> availability = new CraftableRecipeMatcher.CandidateAvailability<ItemStack>() {

            @Override
            public boolean isStored(ItemStack candidate) {
                ItemStack found = AE2CraftableLookup.findStoredVariant(candidate, storageList, viewFilter, player);
                if (found != null && matchesRecipeAtSlot(found, slot, testInv, matchedRecipe, expectedOutput, player)) {
                    storedResolved.put(candidate, found);
                    return true;
                }
                return false;
            }

            @Override
            public boolean isCraftable(ItemStack candidate) {
                ItemStack found = AE2CraftableLookup
                    .findCraftableVariant(candidate, storageList, craftingGrid, viewFilter, player.worldObj);
                if (found != null && matchesRecipeAtSlot(found, slot, testInv, matchedRecipe, expectedOutput, player)) {
                    craftableResolved.put(candidate, found);
                    return true;
                }
                return false;
            }
        };

        CraftableRecipeMatcher.MatchResult<ItemStack> match = CraftableRecipeMatcher
            .selectForPattern(candidates, availability, Config.allowUncraftableFallback);

        if (!match.isMatched()) {
            return null;
        }

        switch (match.getReason()) {
            case STORED:
                return storedResolved.get(match.getSelected());
            case CRAFTABLE:
                return craftableResolved.get(match.getSelected());
            case FALLBACK:
                return AE2CraftableLookup.normalizeFallback(match.getSelected());
            default:
                return null;
        }
    }

    private static boolean matchesRecipeAtSlot(ItemStack replacement, int slot, InventoryCrafting testInv,
        IRecipe recipe, ItemStack expectedOutput, EntityPlayerMP player) {
        ItemStack previous = testInv.getStackInSlot(slot);
        try {
            testInv.setInventorySlotContents(slot, replacement);
            if (!recipe.matches(testInv, player.worldObj)) {
                return false;
            }
            ItemStack newResult = recipe.getCraftingResult(testInv);
            return newResult != null && Platform.isSameItemPrecise(newResult, expectedOutput);
        } finally {
            testInv.setInventorySlotContents(slot, previous);
        }
    }
}
