package com.ae2easycraft.mixins.ae2;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Container;

import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.client.gui.AEBaseGui;
import appeng.client.gui.widgets.GuiScrollbar;

/**
 * Requires a left-click to actually start on AE2's scrollbar inside this screen before
 * {@code AEBaseGui.drawScreen} drives {@link GuiScrollbar#click}. Prevents a still-held click
 * from a just-closed overlay screen (such as NEI's {@code [?]} button or
 * {@code GuiGhostCraftConfirm}'s Start button, both of which overlap AE2's terminal scrollbar
 * X coordinate) or an accidental drag from another slot from yanking the scrollbar to the bottom.
 */
@Mixin(value = AEBaseGui.class)
public abstract class MixinAEBaseGui extends GuiContainer {

    @Shadow(remap = false)
    private GuiScrollbar scrollBar;

    @Unique
    private boolean ae2easycraft$scrollbarClickArmed;

    protected MixinAEBaseGui(Container container) {
        super(container);
    }

    @Inject(method = "initGui", at = @At("TAIL"))
    private void ae2easycraft$disarmScrollbarOnInit(CallbackInfo ci) {
        this.ae2easycraft$scrollbarClickArmed = false;
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"))
    private void ae2easycraft$armScrollbarOnClick(int xCoord, int yCoord, int btn, CallbackInfo ci) {
        if (btn == 0 && this.scrollBar != null) {
            int relX = xCoord - this.guiLeft;
            int relY = yCoord - this.guiTop;
            if (relX > this.scrollBar.getLeft() && relX <= this.scrollBar.getLeft() + this.scrollBar.getWidth()
                && relY > this.scrollBar.getTop()
                && relY <= this.scrollBar.getTop() + this.scrollBar.getHeight()) {
                this.ae2easycraft$scrollbarClickArmed = true;
            }
        }
    }

    @Inject(method = "drawScreen", at = @At("HEAD"))
    private void ae2easycraft$disarmScrollbarOnRelease(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        if (this.ae2easycraft$scrollbarClickArmed && !Mouse.isButtonDown(0)) {
            this.ae2easycraft$scrollbarClickArmed = false;
        }
    }

    @Redirect(
        method = "drawScreen",
        at = @At(
            value = "INVOKE",
            target = "Lappeng/client/gui/widgets/GuiScrollbar;click(Lappeng/client/gui/AEBaseGui;II)V",
            remap = false))
    private void ae2easycraft$guardScrollbarClick(GuiScrollbar scrollBar, AEBaseGui gui, int x, int y) {
        if (this.ae2easycraft$scrollbarClickArmed) {
            scrollBar.click(gui, x, y);
        }
    }
}
