package com.ae2easycraft.network;

import net.minecraft.item.ItemStack;

import com.ae2easycraft.AE2EasyCraftMod;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * S2C packet synchronizing the 9 ghost items of an open Crafting Terminal or WCT.
 */
public class PacketSyncGhostGrid implements IMessage {

    private int windowId;
    private ItemStack[] ghostGrid = new ItemStack[9];

    public PacketSyncGhostGrid() {}

    public PacketSyncGhostGrid(int windowId, ItemStack[] ghostGrid) {
        this.windowId = windowId;
        this.ghostGrid = new ItemStack[9];
        if (ghostGrid != null) {
            for (int i = 0; i < 9 && i < ghostGrid.length; i++) {
                this.ghostGrid[i] = ghostGrid[i] != null ? ghostGrid[i].copy() : null;
            }
        }
    }

    public int getWindowId() {
        return windowId;
    }

    public ItemStack[] getGhostGrid() {
        return ghostGrid;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.windowId = buf.readInt();
        this.ghostGrid = new ItemStack[9];
        for (int i = 0; i < 9; i++) {
            boolean present = buf.readBoolean();
            if (present) {
                this.ghostGrid[i] = ByteBufUtils.readItemStack(buf);
            }
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.windowId);
        for (int i = 0; i < 9; i++) {
            ItemStack stack = this.ghostGrid[i];
            if (stack != null) {
                buf.writeBoolean(true);
                ByteBufUtils.writeItemStack(buf, stack);
            } else {
                buf.writeBoolean(false);
            }
        }
    }

    public static class Handler implements IMessageHandler<PacketSyncGhostGrid, IMessage> {

        @Override
        public IMessage onMessage(PacketSyncGhostGrid message, MessageContext ctx) {
            AE2EasyCraftMod.proxy.handleSyncGhostGrid(message);
            return null;
        }
    }
}
