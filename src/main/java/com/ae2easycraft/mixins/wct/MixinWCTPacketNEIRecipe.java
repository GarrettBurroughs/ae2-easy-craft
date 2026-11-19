package com.ae2easycraft.mixins.wct;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.p455w0rd.wirelesscraftingterminal.core.sync.WCTPacket;
import net.p455w0rd.wirelesscraftingterminal.core.sync.network.INetworkInfo;
import net.p455w0rd.wirelesscraftingterminal.core.sync.packets.PacketNEIRecipe;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.ae2easycraft.bridge.IGhostGridContainer;
import com.ae2easycraft.ghost.GhostRecipePopulator;

@Mixin(value = PacketNEIRecipe.class)
public abstract class MixinWCTPacketNEIRecipe {

    @Shadow(remap = false)
    private ItemStack[][] recipe;

    @Inject(
        method = "serverPacketData",
        remap = false,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/inventory/Container;onCraftMatrixChanged(Lnet/minecraft/inventory/IInventory;)V",
            shift = At.Shift.AFTER,
            remap = true))
    private void ae2easycraft$onWctRecipeTransfer(INetworkInfo manager, WCTPacket packet, EntityPlayer player,
        CallbackInfo ci) {
        if (player instanceof EntityPlayerMP && player.openContainer instanceof IGhostGridContainer) {
            GhostRecipePopulator.populateMissingCraftableGhosts(
                (IGhostGridContainer) player.openContainer,
                this.recipe,
                null,
                (EntityPlayerMP) player);
        }
    }
}
