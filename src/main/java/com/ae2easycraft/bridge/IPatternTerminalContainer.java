package com.ae2easycraft.bridge;

import net.minecraft.item.ItemStack;

import appeng.container.slot.SlotRestrictedInput;

/**
 * Duck interface implemented via Mixin on {@code appeng.container.implementations.ContainerPatternTerm}.
 */
public interface IPatternTerminalContainer {

    ItemStack ae2easycraft$updateCraftingOutput();

    SlotRestrictedInput ae2easycraft$getPatternSlotIN();

    SlotRestrictedInput ae2easycraft$getPatternSlotOUT();

    boolean ae2easycraft$isAutoFillBlankClient();

    boolean ae2easycraft$isAutoExportPatternClient();

    boolean ae2easycraft$isBlankCraftInFlightClient();

    boolean ae2easycraft$isBlankCraftableClient();

    void ae2easycraft$applySyncedOptions(boolean autoFillBlank, boolean autoExportPattern, boolean blankCraftInFlight,
        boolean blankCraftable);
}
