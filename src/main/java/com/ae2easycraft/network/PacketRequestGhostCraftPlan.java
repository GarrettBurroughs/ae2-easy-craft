package com.ae2easycraft.network;

import net.minecraft.entity.player.EntityPlayerMP;

import com.ae2easycraft.bridge.IGhostGridContainer;
import com.ae2easycraft.ghost.GhostCraftingManager;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * C2S packet sent when the player clicks the Auto-Craft Missing Ingredients button
 * in a Crafting Terminal or Wireless Crafting Terminal.
 */
public class PacketRequestGhostCraftPlan implements IMessage {

    private int windowId;

    public PacketRequestGhostCraftPlan() {}

    public PacketRequestGhostCraftPlan(int windowId) {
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

    public static class Handler implements IMessageHandler<PacketRequestGhostCraftPlan, IMessage> {

        @Override
        public IMessage onMessage(PacketRequestGhostCraftPlan message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player != null && player.openContainer instanceof IGhostGridContainer
                && player.openContainer.windowId == message.windowId) {
                GhostCraftingManager.requestCraftingPlan(player, (IGhostGridContainer) player.openContainer);
            }
            return null;
        }
    }
}
