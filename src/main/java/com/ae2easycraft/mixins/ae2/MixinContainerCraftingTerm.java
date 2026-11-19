package com.ae2easycraft.mixins.ae2;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.ae2easycraft.bridge.IGhostGridContainer;
import com.ae2easycraft.network.NetworkHandler;
import com.ae2easycraft.network.PacketSyncGhostGrid;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.storage.ITerminalHost;
import appeng.container.implementations.ContainerCraftingTerm;
import appeng.container.implementations.ContainerMEMonitorable;
import appeng.parts.reporting.PartCraftingTerminal;
import appeng.util.Platform;

@Mixin(value = ContainerCraftingTerm.class)
public abstract class MixinContainerCraftingTerm extends ContainerMEMonitorable implements IGhostGridContainer {

    @Shadow(remap = false)
    @Final
    private PartCraftingTerminal ct;

    @Unique
    private final ItemStack[] ae2easycraft$ghostGrid = new ItemStack[9];

    protected MixinContainerCraftingTerm(InventoryPlayer ip, ITerminalHost monitorable) {
        super(ip, monitorable);
    }

    @Inject(method = "onCraftMatrixChanged", at = @At("TAIL"))
    private void ae2easycraft$onCraftMatrixChanged(IInventory inv, CallbackInfo ci) {
        IInventory matrix = ae2easycraft$getGhostCraftingMatrix();
        if (matrix == null) {
            return;
        }
        boolean changed = false;
        int size = Math.min(9, matrix.getSizeInventory());
        for (int i = 0; i < size; i++) {
            if (matrix.getStackInSlot(i) != null && this.ae2easycraft$ghostGrid[i] != null) {
                this.ae2easycraft$ghostGrid[i] = null;
                changed = true;
            }
        }
        if (changed && Platform.isServer()) {
            ae2easycraft$syncGhostGridToClient();
        }
    }

    @Override
    public ItemStack[] ae2easycraft$getGhostGrid() {
        return this.ae2easycraft$ghostGrid;
    }

    @Override
    public void ae2easycraft$setGhostGrid(ItemStack[] ghosts) {
        IInventory matrix = ae2easycraft$getGhostCraftingMatrix();
        for (int i = 0; i < 9; i++) {
            ItemStack candidate = (ghosts != null && i < ghosts.length) ? ghosts[i] : null;
            if (candidate != null && (matrix == null || matrix.getStackInSlot(i) == null)) {
                ItemStack copy = candidate.copy();
                copy.stackSize = 1;
                this.ae2easycraft$ghostGrid[i] = copy;
            } else {
                this.ae2easycraft$ghostGrid[i] = null;
            }
        }
    }

    @Override
    public void ae2easycraft$setGhostSlot(int index, ItemStack stack) {
        if (index >= 0 && index < 9) {
            if (stack != null) {
                ItemStack copy = stack.copy();
                copy.stackSize = 1;
                this.ae2easycraft$ghostGrid[index] = copy;
            } else {
                this.ae2easycraft$ghostGrid[index] = null;
            }
        }
    }

    @Override
    public void ae2easycraft$clearGhostGrid() {
        for (int i = 0; i < 9; i++) {
            this.ae2easycraft$ghostGrid[i] = null;
        }
    }

    @Override
    public boolean ae2easycraft$hasAnyGhostItems() {
        IInventory matrix = ae2easycraft$getGhostCraftingMatrix();
        for (int i = 0; i < 9; i++) {
            if (this.ae2easycraft$ghostGrid[i] != null && (matrix == null || matrix.getStackInSlot(i) == null)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public IInventory ae2easycraft$getGhostCraftingMatrix() {
        return this.ct != null ? this.ct.getInventoryByName("crafting") : null;
    }

    @Override
    public IGrid ae2easycraft$getGhostTargetGrid() {
        IGridNode node = this.getNetworkNode();
        return node != null ? node.getGrid() : null;
    }

    @Override
    public IGridNode ae2easycraft$getGhostActionNode() {
        return this.getNetworkNode();
    }

    @Override
    public BaseActionSource ae2easycraft$getGhostActionSource() {
        return this.getActionSource();
    }

    @Override
    public EntityPlayer ae2easycraft$getGhostPlayer() {
        return this.getPlayerInv() != null ? this.getPlayerInv().player : null;
    }

    @Override
    public boolean ae2easycraft$isGhostTerminalUsable() {
        EntityPlayer player = ae2easycraft$getGhostPlayer();
        IGridNode node = this.getNetworkNode();
        return player != null && node != null && node.isActive() && this.canInteractWith(player);
    }

    @Override
    public void ae2easycraft$notifyGhostMatrixChanged() {
        IInventory matrix = ae2easycraft$getGhostCraftingMatrix();
        if (matrix != null) {
            this.onCraftMatrixChanged(matrix);
        }
        this.detectAndSendChanges();
    }

    @Override
    public void ae2easycraft$syncGhostGridToClient() {
        if (!Platform.isServer()) {
            return;
        }
        EntityPlayer player = ae2easycraft$getGhostPlayer();
        if (player instanceof EntityPlayerMP) {
            NetworkHandler.CHANNEL
                .sendTo(new PacketSyncGhostGrid(this.windowId, this.ae2easycraft$ghostGrid), (EntityPlayerMP) player);
        }
    }
}
