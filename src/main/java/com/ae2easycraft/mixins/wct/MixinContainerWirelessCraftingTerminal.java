package com.ae2easycraft.mixins.wct;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.p455w0rd.wirelesscraftingterminal.common.container.ContainerWirelessCraftingTerminal;
import net.p455w0rd.wirelesscraftingterminal.common.inventory.WCTInventoryCrafting;
import net.p455w0rd.wirelesscraftingterminal.helpers.WirelessTerminalGuiObject;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.ae2easycraft.bridge.IGhostGridContainer;
import com.ae2easycraft.ghost.GhostCraftingManager;
import com.ae2easycraft.network.NetworkHandler;
import com.ae2easycraft.network.PacketSyncGhostGrid;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.BaseActionSource;
import appeng.util.Platform;

@Mixin(value = ContainerWirelessCraftingTerminal.class)
public abstract class MixinContainerWirelessCraftingTerminal extends Container implements IGhostGridContainer {

    @Shadow(remap = false)
    public WCTInventoryCrafting craftingGrid;

    @Shadow(remap = false)
    @Final
    private WirelessTerminalGuiObject obj;

    @Shadow(remap = false)
    private EntityPlayer player;

    @Shadow(remap = false)
    public abstract IGridNode getNetworkNode();

    @Shadow(remap = false)
    public abstract BaseActionSource getActionSource();

    @Shadow(remap = false)
    public abstract boolean isValidContainer();

    @Shadow(remap = false)
    protected abstract boolean isInRange();

    @Shadow(remap = false)
    protected abstract boolean networkIsPowered();

    @Unique
    private final ItemStack[] ae2easycraft$ghostGrid = new ItemStack[9];

    @Inject(method = "onCraftMatrixChanged", at = @At("TAIL"))
    private void ae2easycraft$onWctCraftMatrixChanged(IInventory inv, CallbackInfo ci) {
        if (this.craftingGrid == null) {
            return;
        }
        boolean changed = false;
        int size = Math.min(9, this.craftingGrid.getSizeInventory());
        for (int i = 0; i < size; i++) {
            if (this.craftingGrid.getStackInSlot(i) != null && this.ae2easycraft$ghostGrid[i] != null) {
                this.ae2easycraft$ghostGrid[i] = null;
                changed = true;
            }
        }
        if (changed && Platform.isServer()) {
            ae2easycraft$syncGhostGridToClient();
        }
    }

    @Inject(method = "onContainerClosed", at = @At("HEAD"))
    private void ae2easycraft$onWctContainerClosed(EntityPlayer closingPlayer, CallbackInfo ci) {
        GhostCraftingManager.onContainerClosed(closingPlayer, (Container) (Object) this);
    }

    @Override
    public ItemStack[] ae2easycraft$getGhostGrid() {
        return this.ae2easycraft$ghostGrid;
    }

    @Override
    public void ae2easycraft$setGhostGrid(ItemStack[] ghosts) {
        for (int i = 0; i < 9; i++) {
            ItemStack candidate = (ghosts != null && i < ghosts.length) ? ghosts[i] : null;
            if (candidate != null && (this.craftingGrid == null || this.craftingGrid.getStackInSlot(i) == null)) {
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
        for (int i = 0; i < 9; i++) {
            if (this.ae2easycraft$ghostGrid[i] != null
                && (this.craftingGrid == null || this.craftingGrid.getStackInSlot(i) == null)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public IInventory ae2easycraft$getGhostCraftingMatrix() {
        return this.craftingGrid;
    }

    @Override
    public IGrid ae2easycraft$getGhostTargetGrid() {
        IGridNode node = ae2easycraft$getGhostActionNode();
        if (node != null && node.getGrid() != null) {
            return node.getGrid();
        }
        return this.obj != null ? this.obj.getTargetGrid() : null;
    }

    @Override
    public IGridNode ae2easycraft$getGhostActionNode() {
        IGridNode node = this.getNetworkNode();
        if (node != null) {
            return node;
        }
        return this.obj != null ? this.obj.getActionableNode(true) : null;
    }

    @Override
    public BaseActionSource ae2easycraft$getGhostActionSource() {
        return this.getActionSource();
    }

    @Override
    public EntityPlayer ae2easycraft$getGhostPlayer() {
        return this.player;
    }

    @Override
    public boolean ae2easycraft$isGhostTerminalUsable() {
        return this.player != null && this.isValidContainer()
            && this.isInRange()
            && this.networkIsPowered()
            && this.canInteractWith(this.player);
    }

    @Override
    public void ae2easycraft$notifyGhostMatrixChanged() {
        if (this.craftingGrid != null) {
            this.onCraftMatrixChanged(this.craftingGrid);
        }
        this.detectAndSendChanges();
    }

    @Override
    public void ae2easycraft$syncGhostGridToClient() {
        if (!Platform.isServer()) {
            return;
        }
        if (this.player instanceof EntityPlayerMP) {
            NetworkHandler.CHANNEL.sendTo(
                new PacketSyncGhostGrid(this.windowId, this.ae2easycraft$ghostGrid),
                (EntityPlayerMP) this.player);
        }
    }
}
