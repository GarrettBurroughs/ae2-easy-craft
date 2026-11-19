package com.ae2easycraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.ae2easycraft.AE2EasyCraftMod;

import appeng.client.gui.widgets.ITooltip;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * AE2-styled 16x16 icon button supporting AE2's native {@link ITooltip} rendering
 * in both {@code AEBaseGui} and {@code GuiWirelessCraftingTerminal}.
 */
@SideOnly(Side.CLIENT)
public class GuiIconButton extends GuiButton implements ITooltip {

    public static final ResourceLocation BUTTON_TEXTURE = new ResourceLocation(
        AE2EasyCraftMod.MODID,
        "textures/gui/buttons.png");

    // Icon grid positions inside 64x64 buttons.png (each tile 16x16):
    // Row 0: (0,0) background normal, (16,0) background hovered/active, (32,0) background disabled
    // Row 1: (0,16) auto-fill OFF, (16,16) auto-fill ON, (32,16) auto-export OFF, (48,16) auto-export ON
    // Row 2: (0,32) ghost auto-craft icon, (16,32) ghost auto-craft active/hover
    private int iconU;
    private int iconV;
    private boolean toggled;
    private String tooltipMessage = "";

    public GuiIconButton(int id, int x, int y, int iconU, int iconV) {
        super(id, x, y, 16, 16, "");
        this.iconU = iconU;
        this.iconV = iconV;
    }

    public void setIcon(int iconU, int iconV) {
        this.iconU = iconU;
        this.iconV = iconV;
    }

    public void setToggled(boolean toggled) {
        this.toggled = toggled;
    }

    public void setTooltipMessage(String tooltipMessage) {
        this.tooltipMessage = tooltipMessage != null ? tooltipMessage : "";
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!this.visible) {
            return;
        }
        this.field_146123_n = mouseX >= this.xPosition && mouseY >= this.yPosition
            && mouseX < this.xPosition + this.width
            && mouseY < this.yPosition + this.height;

        mc.getTextureManager()
            .bindTexture(BUTTON_TEXTURE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        int bgU = 0;
        if (!this.enabled) {
            bgU = 32;
        } else if (this.field_146123_n || this.toggled) {
            bgU = 16;
        }

        // Draw 16x16 button background tile from 64x64 texture atlas
        drawTexturedQuad(this.xPosition, this.yPosition, bgU, 0, 16, 16, 64.0F, 64.0F);
        // Draw 16x16 foreground icon tile
        if (!this.enabled) {
            GL11.glColor4f(0.6F, 0.6F, 0.6F, 0.85F);
        }
        drawTexturedQuad(this.xPosition, this.yPosition, this.iconU, this.iconV, 16, 16, 64.0F, 64.0F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawTexturedQuad(int x, int y, int u, int v, int w, int h, float texW, float texH) {
        func_146110_a(x, y, u, v, w, h, texW, texH);
    }

    @Override
    public String getMessage() {
        return this.tooltipMessage;
    }

    @Override
    public int xPos() {
        return this.xPosition;
    }

    @Override
    public int yPos() {
        return this.yPosition;
    }

    @Override
    public int getWidth() {
        return this.width;
    }

    @Override
    public int getHeight() {
        return this.height;
    }

    @Override
    public boolean isVisible() {
        return this.visible;
    }
}
