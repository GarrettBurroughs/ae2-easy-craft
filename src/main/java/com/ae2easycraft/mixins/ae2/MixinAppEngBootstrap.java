package com.ae2easycraft.mixins.ae2;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.ae2easycraft.AE2EasyCraftMod;

import appeng.core.AppEng;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

@Mixin(value = AppEng.class, remap = false)
public abstract class MixinAppEngBootstrap {

    @Inject(method = "preInit", at = @At("HEAD"))
    private void ae2easycraft$onAppEngPreInit(FMLPreInitializationEvent event, CallbackInfo ci) {
        AE2EasyCraftMod.LOG.info("Late mixin verified on Applied Energistics 2 (AppEng#preInit)");
    }
}
