package com.ae2easycraft.network;

import com.ae2easycraft.AE2EasyCraftMod;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;

public final class NetworkHandler {

    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE
            .newSimpleChannel(AE2EasyCraftMod.MODID);

    private static int nextPacketId = 0;

    private NetworkHandler() {}

    public static void init() {
        // Packets for F2 (Ghost Grid & Confirmation Craft) and F3/F4 (Pattern Terminal Toggles)
        // will be registered here as each feature is implemented.
        nextPacketId = 0;
    }

    public static int nextId() {
        return nextPacketId++;
    }
}
