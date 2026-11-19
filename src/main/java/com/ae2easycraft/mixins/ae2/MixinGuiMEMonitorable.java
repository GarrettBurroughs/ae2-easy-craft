package com.ae2easycraft.mixins.ae2;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.ae2easycraft.bridge.IGhostTerminalScreen;

import appeng.client.gui.implementations.GuiMEMonitorable;

@Mixin(value = GuiMEMonitorable.class)
public abstract class MixinGuiMEMonitorable {

    @Inject(method = "onGuiClosed", at = @At("HEAD"), cancellable = true)
    private void ae2easycraft$guardModalTransition(CallbackInfo ci) {
        if (this instanceof IGhostTerminalScreen
            && ((IGhostTerminalScreen) this).ae2easycraft$isSuppressContainerClose()) {
            ci.cancel();
        }
    }
}
