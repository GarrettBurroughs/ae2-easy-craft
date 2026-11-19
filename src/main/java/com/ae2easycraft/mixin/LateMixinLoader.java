package com.ae2easycraft.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.ae2easycraft.AE2EasyCraftMod;
import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

import cpw.mods.fml.relauncher.FMLLaunchHandler;

@LateMixin
public class LateMixinLoader implements ILateMixinLoader {

    @Override
    public String getMixinConfig() {
        return "mixins.ae2easycraft.late.json";
    }

    @Override
    public List<String> getMixins(Set<String> loadedMods) {
        List<String> mixins = new ArrayList<>();
        boolean ae2Loaded = loadedMods.contains("appliedenergistics2");
        boolean wctLoaded = loadedMods.contains("ae2wct");
        boolean isClient = FMLLaunchHandler.side()
            .isClient();

        AE2EasyCraftMod.LOG.info(
            "LateMixinLoader discovering mixins (appliedenergistics2={}, ae2wct={}, client={})",
            ae2Loaded,
            wctLoaded,
            isClient);

        if (ae2Loaded) {
            mixins.add("ae2.MixinAppEngBootstrap");
            mixins.add("ae2.MixinPacketNEIRecipe");
            mixins.add("ae2.MixinPartPatternTerminal");
            mixins.add("ae2.MixinContainerPatternTerm");
            mixins.add("ae2.MixinContainerMEMonitorable");
            mixins.add("ae2.MixinContainerCraftingTerm");
            if (isClient) {
                mixins.add("ae2.MixinGuiPatternTerm");
                mixins.add("ae2.MixinGuiMEMonitorable");
                mixins.add("ae2.MixinGuiCraftingTerm");
            }
        }

        if (wctLoaded) {
            mixins.add("wct.MixinWCTBootstrap");
            mixins.add("wct.MixinWCTPacketNEIRecipe");
            mixins.add("wct.MixinContainerWirelessCraftingTerminal");
            if (isClient) {
                mixins.add("wct.MixinGuiWirelessCraftingTerminal");
            }
        }

        return mixins;
    }
}
