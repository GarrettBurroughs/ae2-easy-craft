package com.ae2easycraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.EntityPlayer;

import com.ae2easycraft.bridge.IGhostGridContainer;
import com.ae2easycraft.bridge.IGhostTerminalScreen;
import com.ae2easycraft.bridge.IPatternTerminalContainer;
import com.ae2easycraft.client.GuiGhostCraftConfirm;
import com.ae2easycraft.network.PacketSyncGhostCraftPlan;
import com.ae2easycraft.network.PacketSyncGhostGrid;
import com.ae2easycraft.network.PacketSyncPatternOptions;

import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

public class ClientProxy extends CommonProxy {

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        super.preInit(event);
    }

    @Override
    public void init(FMLInitializationEvent event) {
        super.init(event);
    }

    @Override
    public void handleSyncPatternOptions(PacketSyncPatternOptions message) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc != null ? mc.thePlayer : null;
        if (player != null && player.openContainer instanceof IPatternTerminalContainer
            && player.openContainer.windowId == message.getWindowId()) {
            ((IPatternTerminalContainer) player.openContainer).ae2easycraft$applySyncedOptions(
                message.isAutoFillBlank(),
                message.isAutoExportPattern(),
                message.isBlankCraftInFlight(),
                message.isBlankCraftable());
        }
    }

    @Override
    public void handleSyncGhostGrid(PacketSyncGhostGrid message) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc != null ? mc.thePlayer : null;
        if (player != null && player.openContainer instanceof IGhostGridContainer
            && player.openContainer.windowId == message.getWindowId()) {
            ((IGhostGridContainer) player.openContainer).ae2easycraft$setGhostGrid(message.getGhostGrid());
        }
    }

    @Override
    public void handleSyncGhostCraftPlan(PacketSyncGhostCraftPlan message) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc != null ? mc.thePlayer : null;
        if (player == null || player.openContainer == null || player.openContainer.windowId != message.getWindowId()) {
            return;
        }

        GuiScreen current = mc.currentScreen;
        if (current instanceof IGhostTerminalScreen) {
            IGhostTerminalScreen guard = (IGhostTerminalScreen) current;
            guard.ae2easycraft$setSuppressContainerClose(true);
            try {
                mc.displayGuiScreen(new GuiGhostCraftConfirm(current, message));
            } finally {
                guard.ae2easycraft$setSuppressContainerClose(false);
            }
        }
    }
}
