package com.ae2easycraft.pattern;

import java.util.Collection;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;

import appeng.api.config.FuzzyMode;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.util.item.AEItemStack;
import appeng.util.prioitylist.IPartitionList;

/**
 * Adapter bridging AE2 storage, autocrafting grid, view-cell filters, and player inventory
 * to concrete stored/craftable ItemStack resolution.
 */
public final class AE2CraftableLookup {

    private AE2CraftableLookup() {}

    /**
     * Finds a concrete ItemStack of size 1 that is physically stored in the ME network
     * (respecting optional view-cell filter) or in the player's inventory.
     */
    public static ItemStack findStoredVariant(ItemStack candidate, IItemList<IAEItemStack> storageList,
        IPartitionList<IAEItemStack> filter, EntityPlayer player) {
        if (candidate == null) {
            return null;
        }

        IAEItemStack aeReq = AEItemStack.create(candidate);
        if (aeReq == null) {
            return null;
        }

        if (storageList != null) {
            if (candidate.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                Collection<IAEItemStack> fuzzy = storageList.findFuzzy(aeReq, FuzzyMode.IGNORE_ALL);
                if (fuzzy != null) {
                    for (IAEItemStack entry : fuzzy) {
                        if (entry != null && entry.getStackSize() > 0 && isAllowedByFilter(entry, filter)) {
                            return singleCopy(entry.getItemStack());
                        }
                    }
                }
            } else {
                IAEItemStack exact = storageList.findPrecise(aeReq);
                if (exact != null && exact.getStackSize() > 0 && isAllowedByFilter(exact, filter)) {
                    return singleCopy(exact.getItemStack());
                }
            }
        }

        if (player != null && player.inventory != null) {
            ItemStack inPlayer = findInPlayerInventory(candidate, player);
            if (inPlayer != null) {
                return singleCopy(inPlayer);
            }
        }

        return null;
    }

    /**
     * Finds a concrete ItemStack of size 1 that has an autocrafting pattern on the ME network
     * (respecting optional view-cell filter).
     */
    public static ItemStack findCraftableVariant(ItemStack candidate, IItemList<IAEItemStack> storageList,
        ICraftingGrid craftingGrid, IPartitionList<IAEItemStack> filter, World world) {
        if (candidate == null) {
            return null;
        }

        IAEItemStack aeReq = AEItemStack.create(candidate);
        if (aeReq == null) {
            return null;
        }

        if (candidate.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
            if (storageList != null) {
                Collection<IAEItemStack> fuzzy = storageList.findFuzzy(aeReq, FuzzyMode.IGNORE_ALL);
                if (fuzzy != null) {
                    for (IAEItemStack entry : fuzzy) {
                        if (entry != null && isAllowedByFilter(entry, filter)
                            && isEntryCraftable(entry, craftingGrid, world)) {
                            return singleCopy(entry.getItemStack());
                        }
                    }
                }
            }
            return null;
        }

        if (storageList != null) {
            IAEItemStack exact = storageList.findPrecise(aeReq);
            if (exact != null && isAllowedByFilter(exact, filter) && exact.isCraftable()) {
                return singleCopy(exact.getItemStack());
            }
        }

        if (craftingGrid != null && isAllowedByFilter(aeReq, filter)) {
            Collection<?> patterns = craftingGrid.getCraftingFor(aeReq, null, 0, world);
            if (patterns != null && !patterns.isEmpty()) {
                return singleCopy(candidate);
            }
        }

        return null;
    }

    /**
     * Produces a safe concrete fallback stack of size 1 (normalizing WILDCARD_VALUE damage to 0).
     */
    public static ItemStack normalizeFallback(ItemStack candidate) {
        if (candidate == null || candidate.getItem() == null) {
            return null;
        }
        ItemStack copy = candidate.copy();
        copy.stackSize = 1;
        if (copy.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
            copy.setItemDamage(0);
        }
        return copy;
    }

    private static boolean isEntryCraftable(IAEItemStack entry, ICraftingGrid craftingGrid, World world) {
        if (entry.isCraftable()) {
            return true;
        }
        if (craftingGrid != null) {
            Collection<?> patterns = craftingGrid.getCraftingFor(entry, null, 0, world);
            return patterns != null && !patterns.isEmpty();
        }
        return false;
    }

    private static boolean isAllowedByFilter(IAEItemStack stack, IPartitionList<IAEItemStack> filter) {
        return filter == null || filter.isListed(stack);
    }

    private static ItemStack findInPlayerInventory(ItemStack target, EntityPlayer player) {
        boolean wildcard = target.getItemDamage() == OreDictionary.WILDCARD_VALUE;
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            ItemStack slotStack = player.inventory.mainInventory[i];
            if (slotStack == null || slotStack.stackSize <= 0) {
                continue;
            }
            if (slotStack.getItem() != target.getItem()) {
                continue;
            }
            if (!wildcard && slotStack.getItemDamage() != target.getItemDamage()) {
                continue;
            }
            if (!wildcard && !ItemStack.areItemStackTagsEqual(slotStack, target)) {
                continue;
            }
            return slotStack;
        }
        return null;
    }

    private static ItemStack singleCopy(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        return copy;
    }
}
