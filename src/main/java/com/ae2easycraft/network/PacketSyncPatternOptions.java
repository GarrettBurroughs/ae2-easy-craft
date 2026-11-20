package com.ae2easycraft.network;

import com.ae2easycraft.AE2EasyCraftMod;
import com.ae2easycraft.pattern.BlankFillMode;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * S2C packet synchronizing Pattern Terminal 3-state BlankFillMode, Auto-Export state,
 * and blank-pattern craft status.
 */
public class PacketSyncPatternOptions implements IMessage {

    private int windowId;
    private BlankFillMode blankFillMode = BlankFillMode.DISABLED;
    private boolean autoExportPattern;
    private boolean blankCraftInFlight;
    private boolean blankCraftable;

    public PacketSyncPatternOptions() {}

    public PacketSyncPatternOptions(int windowId, BlankFillMode blankFillMode, boolean autoExportPattern,
        boolean blankCraftInFlight, boolean blankCraftable) {
        this.windowId = windowId;
        this.blankFillMode = blankFillMode != null ? blankFillMode : BlankFillMode.DISABLED;
        this.autoExportPattern = autoExportPattern;
        this.blankCraftInFlight = blankCraftInFlight;
        this.blankCraftable = blankCraftable;
    }

    public int getWindowId() {
        return windowId;
    }

    public BlankFillMode getBlankFillMode() {
        return blankFillMode;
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
        this.blankFillMode = BlankFillMode.fromOrdinal(buf.readUnsignedByte());
        byte flags = buf.readByte();
        this.autoExportPattern = (flags & 1) != 0;
        this.blankCraftInFlight = (flags & 2) != 0;
        this.blankCraftable = (flags & 4) != 0;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.windowId);
        buf.writeByte(this.blankFillMode.ordinal());
        int flags = 0;
        if (this.autoExportPattern) flags |= 1;
        if (this.blankCraftInFlight) flags |= 2;
        if (this.blankCraftable) flags |= 4;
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
