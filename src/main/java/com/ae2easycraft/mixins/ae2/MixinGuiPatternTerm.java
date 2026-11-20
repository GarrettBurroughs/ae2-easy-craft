package com.ae2easycraft.mixins.ae2;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.ae2easycraft.Config;
import com.ae2easycraft.bridge.IPatternTerminalContainer;
import com.ae2easycraft.client.GuiIconButton;
import com.ae2easycraft.network.NetworkHandler;
import com.ae2easycraft.network.PacketTogglePatternOption;

import appeng.api.storage.ITerminalHost;
import appeng.client.gui.implementations.GuiMEMonitorable;
import appeng.client.gui.implementations.GuiPatternTerm;
import appeng.container.implementations.ContainerPatternTerm;

@Mixin(value = GuiPatternTerm.class)
public abstract class MixinGuiPatternTerm extends GuiMEMonitorable {

    @Unique
    private static final int BTN_AUTO_FILL_ID = 0xAE2001;

    @Unique
    private static final int BTN_AUTO_EXPORT_ID = 0xAE2002;

    @Shadow(remap = false)
    @Final
    private ContainerPatternTerm container;

    @Unique
    private GuiIconButton ae2easycraft$autoFillBtn;

    @Unique
    private GuiIconButton ae2easycraft$autoExportBtn;

    protected MixinGuiPatternTerm(InventoryPlayer inventoryPlayer, ITerminalHost te) {
        super(inventoryPlayer, te);
    }

    @Inject(method = "initGui", at = @At("TAIL"))
    private void ae2easycraft$onInitGui(CallbackInfo ci) {
        int leftX = this.guiLeft - 18;
        int maxLeftY = this.guiTop + 8;

        for (Object obj : this.buttonList) {
            if (obj instanceof GuiButton) {
                GuiButton btn = (GuiButton) obj;
                if (Math.abs(btn.xPosition - leftX) <= 2 && btn.yPosition >= maxLeftY) {
                    maxLeftY = btn.yPosition;
                }
            }
        }

        int autoFillY = maxLeftY + 20;
        int autoExportY = autoFillY + 20;

        this.ae2easycraft$autoFillBtn = new GuiIconButton(BTN_AUTO_FILL_ID, leftX, autoFillY, 0, 16);
        this.ae2easycraft$autoExportBtn = new GuiIconButton(BTN_AUTO_EXPORT_ID, leftX, autoExportY, 32, 16);

        this.buttonList.add(this.ae2easycraft$autoFillBtn);
        this.buttonList.add(this.ae2easycraft$autoExportBtn);

        ae2easycraft$refreshButtonState();
    }

    @Inject(method = "drawFG", at = @At("HEAD"), remap = false)
    private void ae2easycraft$onDrawFG(int offsetX, int offsetY, int mouseX, int mouseY, CallbackInfo ci) {
        ae2easycraft$refreshButtonState();
    }

    @Inject(method = "actionPerformed", at = @At("TAIL"))
    private void ae2easycraft$onActionPerformed(GuiButton btn, CallbackInfo ci) {
        if (btn == this.ae2easycraft$autoFillBtn) {
            NetworkHandler.CHANNEL
                .sendToServer(new PacketTogglePatternOption(PacketTogglePatternOption.OPTION_AUTO_FILL_BLANK));
        } else if (btn == this.ae2easycraft$autoExportBtn) {
            NetworkHandler.CHANNEL
                .sendToServer(new PacketTogglePatternOption(PacketTogglePatternOption.OPTION_AUTO_EXPORT_PATTERN));
        }
    }

    @Unique
    private void ae2easycraft$refreshButtonState() {
        if (!(this.container instanceof IPatternTerminalContainer)) {
            return;
        }
        IPatternTerminalContainer bridge = (IPatternTerminalContainer) this.container;

        if (this.ae2easycraft$autoFillBtn != null) {
            com.ae2easycraft.pattern.BlankFillMode mode = bridge.ae2easycraft$getBlankFillModeClient();
            boolean inFlight = bridge.ae2easycraft$isBlankCraftInFlightClient();
            boolean craftable = bridge.ae2easycraft$isBlankCraftableClient();

            this.ae2easycraft$autoFillBtn.setToggled(mode.isEnabled());
            if (mode == com.ae2easycraft.pattern.BlankFillMode.STORAGE_AND_CRAFT) {
                // Row 2, Col 2 (32, 32): cyan pattern with golden autocraft badge
                this.ae2easycraft$autoFillBtn.setIcon(32, 32);
            } else if (mode == com.ae2easycraft.pattern.BlankFillMode.STORAGE_ONLY) {
                // Row 1, Col 1 (16, 16): cyan storage-fill pattern icon
                this.ae2easycraft$autoFillBtn.setIcon(16, 16);
            } else {
                // Row 1, Col 0 (0, 16): disabled gray pattern icon
                this.ae2easycraft$autoFillBtn.setIcon(0, 16);
            }

            StringBuilder tip = new StringBuilder();
            tip.append(I18n.format("gui.ae2easycraft.auto_fill.title"))
                .append('\n');
            if (mode == com.ae2easycraft.pattern.BlankFillMode.STORAGE_AND_CRAFT) {
                tip.append(
                    I18n.format(
                        "gui.ae2easycraft.auto_fill.storage_and_craft",
                        Config.blankRefillTarget,
                        Config.blankCraftBatchSize));
                if (inFlight) {
                    tip.append('\n')
                        .append(I18n.format("gui.ae2easycraft.auto_fill.crafting"));
                } else if (!craftable) {
                    tip.append('\n')
                        .append(I18n.format("gui.ae2easycraft.auto_fill.not_craftable"));
                }
            } else if (mode == com.ae2easycraft.pattern.BlankFillMode.STORAGE_ONLY) {
                tip.append(I18n.format("gui.ae2easycraft.auto_fill.storage_only", Config.blankRefillTarget));
            } else {
                tip.append(I18n.format("gui.ae2easycraft.auto_fill.off"));
            }
            this.ae2easycraft$autoFillBtn.setTooltipMessage(tip.toString());
        }

        if (this.ae2easycraft$autoExportBtn != null) {
            boolean on = bridge.ae2easycraft$isAutoExportPatternClient();
            this.ae2easycraft$autoExportBtn.setToggled(on);
            this.ae2easycraft$autoExportBtn.setIcon(on ? 48 : 32, 16);

            String tip = I18n.format("gui.ae2easycraft.auto_export.title") + "\n"
                + I18n.format(on ? "gui.ae2easycraft.auto_export.on" : "gui.ae2easycraft.auto_export.off");
            this.ae2easycraft$autoExportBtn.setTooltipMessage(tip);
        }
    }
}
