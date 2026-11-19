package com.ae2easycraft.network;

import net.minecraft.entity.player.EntityPlayerMP;

import com.ae2easycraft.ghost.GhostCraftingManager;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * C2S packet sent from {@code GuiGhostCraftConfirm} when the player clicks Start or Cancel.
 */
public class PacketConfirmGhostCraft implements IMessage {

    private int windowId;
    private boolean confirm;
    private int selectedCpuIndex;

    public PacketConfirmGhostCraft() {}

    public PacketConfirmGhostCraft(int windowId, boolean confirm, int selectedCpuIndex) {
        this.windowId = windowId;
        this.confirm = confirm;
        this.selectedCpuIndex = selectedCpuIndex;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.windowId = buf.readInt();
        this.confirm = buf.readBoolean();
        this.selectedCpuIndex = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.windowId);
        buf.writeBoolean(this.confirm);
        buf.writeInt(this.selectedCpuIndex);
    }

    public static class Handler implements IMessageHandler<PacketConfirmGhostCraft, IMessage> {

        @Override
        public IMessage onMessage(PacketConfirmGhostCraft message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player != null) {
                if (message.confirm) {
                    GhostCraftingManager.confirmCraftingPlan(player, message.windowId, message.selectedCpuIndex);
                } else {
                    GhostCraftingManager.cancelPendingPlan(player, message.windowId);
                }
            }
            return null;
        }
    }
}
