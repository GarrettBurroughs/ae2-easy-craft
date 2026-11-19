package com.ae2easycraft.bridge;

import appeng.helpers.MultiCraftingTracker;
import appeng.tile.inventory.AppEngInternalInventory;

/**
 * Duck interface implemented via Mixin on {@code appeng.parts.reporting.PartPatternTerminal}.
 */
public interface IPatternTerminalSettings {

    boolean ae2easycraft$isAutoFillBlank();

    void ae2easycraft$setAutoFillBlank(boolean enabled);

    boolean ae2easycraft$isAutoExportPattern();

    void ae2easycraft$setAutoExportPattern(boolean enabled);

    AppEngInternalInventory ae2easycraft$getPatternInventory();

    MultiCraftingTracker ae2easycraft$getBlankCraftingTracker();

    boolean ae2easycraft$isBlankCraftPending();

    void ae2easycraft$setBlankCraftPending(boolean pending);

    void ae2easycraft$tryRefillBlankPatterns();
}
