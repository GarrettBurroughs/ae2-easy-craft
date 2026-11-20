package com.ae2easycraft.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import com.ae2easycraft.pattern.ProcessingNEIShiftClickHandler;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * C2S packet carrying a non-crafting (processing) NEI recipe's input candidate lists
 * and output stacks to populate the open ME Pattern Terminal in Processing Mode (Feature F5).
 */
public class PacketNEIProcessingRecipe implements IMessage {

    private static final int MAX_RAW_INPUTS = 27;
    private static final int MAX_CANDIDATES_PER_INPUT = 32;
    private static final int MAX_OUTPUTS = 3;

    private int windowId;
    private boolean switchToProcessingMode;
    private List<ItemStack[]> inputCandidates = new ArrayList<>();
    private List<ItemStack> outputs = new ArrayList<>();

    public PacketNEIProcessingRecipe() {}

    public PacketNEIProcessingRecipe(int windowId, boolean switchToProcessingMode, List<ItemStack[]> inputCandidates,
        List<ItemStack> outputs) {
        this.windowId = windowId;
        this.switchToProcessingMode = switchToProcessingMode;
        this.inputCandidates = inputCandidates != null ? inputCandidates : new ArrayList<>();
        this.outputs = outputs != null ? outputs : new ArrayList<>();
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.windowId = buf.readInt();
        this.switchToProcessingMode = buf.readBoolean();

        int inCount = Math.min(MAX_RAW_INPUTS, Math.max(0, buf.readUnsignedByte()));
        this.inputCandidates = new ArrayList<>(inCount);
        for (int i = 0; i < inCount; i++) {
            int varCount = Math.min(MAX_CANDIDATES_PER_INPUT, Math.max(0, buf.readUnsignedByte()));
            ItemStack[] variants = new ItemStack[varCount];
            for (int v = 0; v < varCount; v++) {
                variants[v] = ByteBufUtils.readItemStack(buf);
            }
            this.inputCandidates.add(variants);
        }

        int outCount = Math.min(MAX_OUTPUTS, Math.max(0, buf.readUnsignedByte()));
        this.outputs = new ArrayList<>(outCount);
        for (int i = 0; i < outCount; i++) {
            ItemStack out = ByteBufUtils.readItemStack(buf);
            if (out != null) {
                this.outputs.add(out);
            }
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.windowId);
        buf.writeBoolean(this.switchToProcessingMode);

        int inCount = Math.min(MAX_RAW_INPUTS, this.inputCandidates.size());
        buf.writeByte(inCount);
        for (int i = 0; i < inCount; i++) {
            ItemStack[] variants = this.inputCandidates.get(i);
            int varCount = variants != null ? Math.min(MAX_CANDIDATES_PER_INPUT, variants.length) : 0;
            buf.writeByte(varCount);
            for (int v = 0; v < varCount; v++) {
                ByteBufUtils.writeItemStack(buf, variants[v]);
            }
        }

        int outCount = Math.min(MAX_OUTPUTS, this.outputs.size());
        buf.writeByte(outCount);
        for (int i = 0; i < outCount; i++) {
            ByteBufUtils.writeItemStack(buf, this.outputs.get(i));
        }
    }

    public static class Handler implements IMessageHandler<PacketNEIProcessingRecipe, IMessage> {

        @Override
        public IMessage onMessage(PacketNEIProcessingRecipe message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player != null) {
                ProcessingNEIShiftClickHandler.handleProcessingTransfer(
                    player,
                    message.windowId,
                    message.switchToProcessingMode,
                    message.inputCandidates,
                    message.outputs);
            }
            return null;
        }
    }
}
