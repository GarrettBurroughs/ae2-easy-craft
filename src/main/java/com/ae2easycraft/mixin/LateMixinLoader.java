package com.ae2easycraft.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.ae2easycraft.AE2EasyCraftMod;
import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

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

        AE2EasyCraftMod.LOG
            .info("LateMixinLoader discovering mixins (appliedenergistics2={}, ae2wct={})", ae2Loaded, wctLoaded);

        if (ae2Loaded) {
            mixins.add("ae2.MixinAppEngBootstrap");
        }

        if (wctLoaded) {
            mixins.add("wct.MixinWCTBootstrap");
        }

        return mixins;
    }
}
