package com.ae2easycraft.bridge;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.BaseActionSource;

/**
 * Shared duck interface implemented via Mixin on both AE2's {@code ContainerCraftingTerm}
 * and p455w0rd's {@code ContainerWirelessCraftingTerminal}.
 */
public interface IGhostGridContainer {

    ItemStack[] ae2easycraft$getGhostGrid();

    void ae2easycraft$setGhostGrid(ItemStack[] ghosts);

    void ae2easycraft$setGhostSlot(int index, ItemStack stack);

    void ae2easycraft$clearGhostGrid();

    boolean ae2easycraft$hasAnyGhostItems();

    IInventory ae2easycraft$getGhostCraftingMatrix();

    IGrid ae2easycraft$getGhostTargetGrid();

    IGridNode ae2easycraft$getGhostActionNode();

    BaseActionSource ae2easycraft$getGhostActionSource();

    EntityPlayer ae2easycraft$getGhostPlayer();

    boolean ae2easycraft$isGhostTerminalUsable();

    void ae2easycraft$notifyGhostMatrixChanged();

    void ae2easycraft$syncGhostGridToClient();
}
