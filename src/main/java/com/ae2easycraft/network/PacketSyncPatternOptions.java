package com.ae2easycraft.network;

import com.ae2easycraft.AE2EasyCraftMod;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * S2C packet synchronizing Pattern Terminal toggle states and blank-pattern craft status.
 */
public class PacketSyncPatternOptions implements IMessage {

    private int windowId;
    private boolean autoFillBlank;
    private boolean autoExportPattern;
    private boolean blankCraftInFlight;
    private boolean blankCraftable;

    public PacketSyncPatternOptions() {}

    public PacketSyncPatternOptions(int windowId, boolean autoFillBlank, boolean autoExportPattern,
        boolean blankCraftInFlight, boolean blankCraftable) {
        this.windowId = windowId;
        this.autoFillBlank = autoFillBlank;
        this.autoExportPattern = autoExportPattern;
        this.blankCraftInFlight = blankCraftInFlight;
        this.blankCraftable = blankCraftable;
    }

    public int getWindowId() {
        return windowId;
    }

    public boolean isAutoFillBlank() {
        return autoFillBlank;
    }

    public boolean isAutoExportPattern() {
        return autoExportPattern;
    }

    public boolean isBlankCraftInFlight() {
        return blankCraftInFlight;
    }

    public boolean isBlankCraftable() {
        return blankCraftable;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.windowId = buf.readInt();
        byte flags = buf.readByte();
        this.autoFillBlank = (flags & 1) != 0;
        this.autoExportPattern = (flags & 2) != 0;
        this.blankCraftInFlight = (flags & 4) != 0;
        this.blankCraftable = (flags & 8) != 0;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.windowId);
        int flags = 0;
        if (this.autoFillBlank) flags |= 1;
        if (this.autoExportPattern) flags |= 2;
        if (this.blankCraftInFlight) flags |= 4;
        if (this.blankCraftable) flags |= 8;
        buf.writeByte(flags);
    }

    public static class Handler implements IMessageHandler<PacketSyncPatternOptions, IMessage> {

        @Override
        public IMessage onMessage(PacketSyncPatternOptions message, MessageContext ctx) {
            AE2EasyCraftMod.proxy.handleSyncPatternOptions(message);
            return null;
        }
    }
}
