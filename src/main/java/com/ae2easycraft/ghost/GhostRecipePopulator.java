package com.ae2easycraft.ghost;

import java.util.Arrays;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import com.ae2easycraft.bridge.IGhostGridContainer;
import com.ae2easycraft.pattern.AE2CraftableLookup;

import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.items.storage.ItemViewCell;
import appeng.util.prioitylist.IPartitionList;

/**
 * Shared Feature F2 helper invoked after NEI recipe shift-click completes on either
 * AE2's {@code ContainerCraftingTerm} or WCT's {@code ContainerWirelessCraftingTerminal}.
 * Populates ghost slots for any remaining empty recipe slots whose ingredients have
 * an autocrafting pattern on the ME network.
 */
public final class GhostRecipePopulator {

    private GhostRecipePopulator() {}

    public static void populateMissingCraftableGhosts(IGhostGridContainer container, ItemStack[][] recipe,
        ItemStack[] viewCells, EntityPlayerMP player) {
        if (container == null || recipe == null || player == null) {
            return;
        }

        IGrid grid = container.ae2easycraft$getGhostTargetGrid();
        IInventory craftMatrix = container.ae2easycraft$getGhostCraftingMatrix();
        if (grid == null || craftMatrix == null) {
            container.ae2easycraft$clearGhostGrid();
            container.ae2easycraft$syncGhostGridToClient();
            return;
        }

        IStorageGrid storageGrid = grid.getCache(IStorageGrid.class);
        ICraftingGrid craftingGrid = grid.getCache(ICraftingGrid.class);
        IMEMonitor<IAEItemStack> monitor = storageGrid != null ? storageGrid.getItemInventory() : null;
        IItemList<IAEItemStack> storageList = monitor != null ? monitor.getStorageList() : null;
        IPartitionList<IAEItemStack> viewFilter = viewCells != null && viewCells.length > 0
            ? ItemViewCell.createFilter(viewCells)
            : null;

        ItemStack[] ghosts = new ItemStack[9];
        int size = Math.min(9, craftMatrix.getSizeInventory());

        for (int slot = 0; slot < size; slot++) {
            // If vanilla AE2/WCT already placed a real item here, no ghost needed
            if (craftMatrix.getStackInSlot(slot) != null) {
                ghosts[slot] = null;
                continue;
            }

            ItemStack[] candidates = slot < recipe.length ? recipe[slot] : null;
            if (candidates == null || candidates.length == 0) {
                ghosts[slot] = null;
                continue;
            }

            ItemStack craftable = findFirstCraftableCandidate(
                candidates,
                storageList,
                craftingGrid,
                viewFilter,
                player);
            ghosts[slot] = craftable;
        }

        container.ae2easycraft$setGhostGrid(ghosts);
        container.ae2easycraft$syncGhostGridToClient();
    }

    private static ItemStack findFirstCraftableCandidate(ItemStack[] candidates, IItemList<IAEItemStack> storageList,
        ICraftingGrid craftingGrid, IPartitionList<IAEItemStack> viewFilter, EntityPlayerMP player) {
        for (ItemStack candidate : Arrays.asList(candidates)) {
            if (candidate == null) {
                continue;
            }
            ItemStack found = AE2CraftableLookup
                .findCraftableVariant(candidate, storageList, craftingGrid, viewFilter, player.worldObj);
            if (found != null) {
                return found;
            }
        }
        return null;
    }
}
