package com.ae2easycraft.mixins.ae2;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.ae2easycraft.bridge.IGhostGridContainer;
import com.ae2easycraft.ghost.GhostCraftingManager;

import appeng.container.implementations.ContainerMEMonitorable;

@Mixin(value = ContainerMEMonitorable.class)
public abstract class MixinContainerMEMonitorable {

    @Inject(method = "onContainerClosed", at = @At("HEAD"))
    private void ae2easycraft$onContainerClosed(EntityPlayer player, CallbackInfo ci) {
        if (this instanceof IGhostGridContainer) {
            GhostCraftingManager.onContainerClosed(player, (Container) (Object) this);
        }
    }
}
