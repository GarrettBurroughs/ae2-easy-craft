package com.ae2easycraft.mixins.wct;

import net.p455w0rd.wirelesscraftingterminal.common.WirelessCraftingTerminal;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.ae2easycraft.AE2EasyCraftMod;

import cpw.mods.fml.common.event.FMLPreInitializationEvent;

@Mixin(value = WirelessCraftingTerminal.class, remap = false)
public abstract class MixinWCTBootstrap {

    @Inject(method = "preInit", at = @At("HEAD"))
    private void ae2easycraft$onWctPreInit(FMLPreInitializationEvent event, CallbackInfo ci) {
        AE2EasyCraftMod.LOG
            .info("Late mixin verified on Wireless Crafting Terminal (WirelessCraftingTerminal#preInit)");
    }
}
