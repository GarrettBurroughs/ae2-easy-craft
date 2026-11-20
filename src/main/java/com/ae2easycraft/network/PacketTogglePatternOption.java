package com.ae2easycraft.network;

import net.minecraft.entity.player.EntityPlayerMP;

import com.ae2easycraft.bridge.IPatternTerminalSettings;
import com.ae2easycraft.pattern.BlankFillMode;

import appeng.container.implementations.ContainerPatternTerm;
import appeng.parts.reporting.PartPatternTerminal;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * C2S packet cycling Auto-Fill Blank Patterns mode (F3: Disabled -> Fill from Storage ->
 * Fill from Storage + Craft) or toggling Auto-Export Crafting Patterns (F4) on the open Pattern Terminal.
 */
public class PacketTogglePatternOption implements IMessage {

    public static final byte OPTION_AUTO_FILL_BLANK = 0;
    public static final byte OPTION_AUTO_EXPORT_PATTERN = 1;

    private byte optionId;

    public PacketTogglePatternOption() {}

    public PacketTogglePatternOption(byte optionId) {
        this.optionId = optionId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.optionId = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(this.optionId);
    }

    public static class Handler implements IMessageHandler<PacketTogglePatternOption, IMessage> {

        @Override
        public IMessage onMessage(PacketTogglePatternOption message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null || !(player.openContainer instanceof ContainerPatternTerm)) {
                return null;
            }
            ContainerPatternTerm container = (ContainerPatternTerm) player.openContainer;
            PartPatternTerminal term = container.getPatternTerminal();
            if (!(term instanceof IPatternTerminalSettings)) {
                return null;
            }

            IPatternTerminalSettings settings = (IPatternTerminalSettings) term;
            if (message.optionId == OPTION_AUTO_FILL_BLANK) {
                BlankFillMode next = settings.ae2easycraft$getBlankFillMode()
                    .next();
                settings.ae2easycraft$setBlankFillMode(next);
                if (next.isEnabled()) {
                    settings.ae2easycraft$tryRefillBlankPatterns();
                } else {
                    settings.ae2easycraft$setBlankCraftPending(false);
                }
            } else if (message.optionId == OPTION_AUTO_EXPORT_PATTERN) {
                settings.ae2easycraft$setAutoExportPattern(!settings.ae2easycraft$isAutoExportPattern());
            }

            if (term.getHost() != null) {
                term.getHost()
                    .markForSave();
            }
            container.detectAndSendChanges();
            return null;
        }
    }
}
