package com.ae2easycraft.mixins.ae2;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.ae2easycraft.bridge.IGhostGridContainer;
import com.ae2easycraft.ghost.GhostRecipePopulator;
import com.ae2easycraft.pattern.PatternNEIShiftClickHandler;

import appeng.container.implementations.ContainerCraftingTerm;
import appeng.container.implementations.ContainerPatternTerm;
import appeng.core.sync.AppEngPacket;
import appeng.core.sync.network.INetworkInfo;
import appeng.core.sync.packets.PacketNEIRecipe;

@Mixin(value = PacketNEIRecipe.class)
public abstract class MixinPacketNEIRecipe {

    @Shadow(remap = false)
    private ItemStack[][] recipe;

    @Inject(method = "serverPacketData", at = @At("HEAD"), cancellable = true, remap = false)
    private void ae2easycraft$onPatternTermRecipeTransfer(INetworkInfo manager, AppEngPacket packet,
        EntityPlayer player, CallbackInfo ci) {
        if (player instanceof EntityPlayerMP && player.openContainer instanceof ContainerPatternTerm) {
            PatternNEIShiftClickHandler.handlePatternTerminalTransfer(
                (ContainerPatternTerm) player.openContainer,
                this.recipe,
                (EntityPlayerMP) player);
            ci.cancel();
        }
    }

    @Inject(
        method = "serverPacketData",
        remap = false,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/inventory/Container;onCraftMatrixChanged(Lnet/minecraft/inventory/IInventory;)V",
            shift = At.Shift.AFTER,
            remap = true))
    private void ae2easycraft$onCraftingTermRecipeTransfer(INetworkInfo manager, AppEngPacket packet,
        EntityPlayer player, CallbackInfo ci) {
        if (player instanceof EntityPlayerMP && player.openContainer instanceof ContainerCraftingTerm
            && player.openContainer instanceof IGhostGridContainer) {
            ContainerCraftingTerm term = (ContainerCraftingTerm) player.openContainer;
            GhostRecipePopulator.populateMissingCraftableGhosts(
                (IGhostGridContainer) term,
                this.recipe,
                term.getViewCells(),
                (EntityPlayerMP) player);
        }
    }
}
