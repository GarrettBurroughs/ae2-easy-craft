package com.ae2easycraft;

import com.ae2easycraft.network.NetworkHandler;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;

public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        Config.synchronizeConfiguration(event.getSuggestedConfigurationFile());
        NetworkHandler.init();

        AE2EasyCraftMod.LOG.info(
                "Initializing {} {} (WCT loaded: {}, NEI loaded: {})",
                AE2EasyCraftMod.NAME,
                Tags.VERSION,
                Loader.isModLoaded("ae2wct"),
                Loader.isModLoaded("NotEnoughItems"));
    }

    public void init(FMLInitializationEvent event) {}

    public void postInit(FMLPostInitializationEvent event) {}

    public void serverStarting(FMLServerStartingEvent event) {}
}
