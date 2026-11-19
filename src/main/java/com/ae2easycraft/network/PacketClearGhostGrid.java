package com.ae2easycraft.network;

import net.minecraft.entity.player.EntityPlayerMP;

import com.ae2easycraft.bridge.IGhostGridContainer;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * C2S packet clearing ghost slots when the player clicks the Clear (X) button in Crafting Terminal or WCT.
 */
public class PacketClearGhostGrid implements IMessage {

    private int windowId;

    public PacketClearGhostGrid() {}

    public PacketClearGhostGrid(int windowId) {
        this.windowId = windowId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.windowId = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.windowId);
    }

    public static class Handler implements IMessageHandler<PacketClearGhostGrid, IMessage> {

        @Override
        public IMessage onMessage(PacketClearGhostGrid message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player != null && player.openContainer instanceof IGhostGridContainer
                && player.openContainer.windowId == message.windowId) {
                IGhostGridContainer ghostContainer = (IGhostGridContainer) player.openContainer;
                ghostContainer.ae2easycraft$clearGhostGrid();
                ghostContainer.ae2easycraft$syncGhostGridToClient();
            }
            return null;
        }
    }
}
