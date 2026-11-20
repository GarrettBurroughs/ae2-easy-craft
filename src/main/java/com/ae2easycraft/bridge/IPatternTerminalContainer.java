package com.ae2easycraft.bridge;

import net.minecraft.item.ItemStack;

import com.ae2easycraft.pattern.BlankFillMode;

import appeng.container.slot.SlotRestrictedInput;

/**
 * Duck interface implemented via Mixin on {@code appeng.container.implementations.ContainerPatternTerm}.
 */
public interface IPatternTerminalContainer {

    ItemStack ae2easycraft$updateCraftingOutput();

    SlotRestrictedInput ae2easycraft$getPatternSlotIN();

    SlotRestrictedInput ae2easycraft$getPatternSlotOUT();

    BlankFillMode ae2easycraft$getBlankFillModeClient();

    boolean ae2easycraft$isAutoExportPatternClient();

    boolean ae2easycraft$isBlankCraftInFlightClient();

    boolean ae2easycraft$isBlankCraftableClient();

    void ae2easycraft$applySyncedOptions(BlankFillMode blankFillMode, boolean autoExportPattern,
        boolean blankCraftInFlight, boolean blankCraftable);
}
