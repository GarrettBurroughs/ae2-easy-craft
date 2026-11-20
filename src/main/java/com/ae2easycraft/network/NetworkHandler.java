package com.ae2easycraft.network;

import com.ae2easycraft.AE2EasyCraftMod;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

public final class NetworkHandler {

    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(AE2EasyCraftMod.MODID);

    private static int nextPacketId = 0;

    private NetworkHandler() {}

    public static void init() {
        nextPacketId = 0;

        // Feature F3 & F4: Pattern Terminal toggles
        CHANNEL.registerMessage(
            PacketTogglePatternOption.Handler.class,
            PacketTogglePatternOption.class,
            nextId(),
            Side.SERVER);
        CHANNEL.registerMessage(
            PacketSyncPatternOptions.Handler.class,
            PacketSyncPatternOptions.class,
            nextId(),
            Side.CLIENT);

        // Feature F2: Crafting Terminal & WCT ghost grid + confirmation craft
        CHANNEL.registerMessage(PacketSyncGhostGrid.Handler.class, PacketSyncGhostGrid.class, nextId(), Side.CLIENT);
        CHANNEL.registerMessage(PacketClearGhostGrid.Handler.class, PacketClearGhostGrid.class, nextId(), Side.SERVER);
        CHANNEL.registerMessage(
            PacketRequestGhostCraftPlan.Handler.class,
            PacketRequestGhostCraftPlan.class,
            nextId(),
            Side.SERVER);
        CHANNEL.registerMessage(
            PacketSyncGhostCraftPlan.Handler.class,
            PacketSyncGhostCraftPlan.class,
            nextId(),
            Side.CLIENT);
        CHANNEL.registerMessage(
            PacketConfirmGhostCraft.Handler.class,
            PacketConfirmGhostCraft.class,
            nextId(),
            Side.SERVER);

        // Feature F5: Non-crafting (processing) NEI recipe transfer to Pattern Terminal
        CHANNEL.registerMessage(
            PacketNEIProcessingRecipe.Handler.class,
            PacketNEIProcessingRecipe.class,
            nextId(),
            Side.SERVER);
    }

    public static int nextId() {
        return nextPacketId++;
    }
}
