package com.ae2easycraft;

import com.ae2easycraft.ghost.GhostCraftingManager;
import com.ae2easycraft.network.NetworkHandler;
import com.ae2easycraft.network.PacketSyncGhostCraftPlan;
import com.ae2easycraft.network.PacketSyncGhostGrid;
import com.ae2easycraft.network.PacketSyncPatternOptions;
import com.ae2easycraft.pattern.BlankPatternRefillService;
import com.ae2easycraft.pattern.PatternExportService;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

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

    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    public void postInit(FMLPostInitializationEvent event) {}

    public void serverStarting(FMLServerStartingEvent event) {
        if (Boolean.getBoolean("ae2easycraft.auditMixins")) {
            AE2EasyCraftMod.LOG.info("Running opt-in MixinEnvironment audit...");
            org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment()
                .audit();
            AE2EasyCraftMod.LOG.info("MixinEnvironment audit completed with zero errors.");
        }
    }

    public void serverStopping(FMLServerStoppingEvent event) {
        BlankPatternRefillService.clearAll();
        PatternExportService.clearAll();
        GhostCraftingManager.clearAll();
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            BlankPatternRefillService.onServerTick();
            PatternExportService.onServerTick();
            GhostCraftingManager.onServerTick();
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        GhostCraftingManager.onPlayerLogout(event.player);
    }

    public void handleSyncPatternOptions(PacketSyncPatternOptions message) {
        // Client-only; overridden in ClientProxy
    }

    public void handleSyncGhostGrid(PacketSyncGhostGrid message) {
        // Client-only; overridden in ClientProxy
    }

    public void handleSyncGhostCraftPlan(PacketSyncGhostCraftPlan message) {
        // Client-only; overridden in ClientProxy
    }
}
