package com.ae2easycraft.client;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.ae2easycraft.Config;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Shared client-side rendering helper for Feature F2 ghost crafting slots in both
 * AE2's {@code GuiCraftingTerm} and WCT's {@code GuiWirelessCraftingTerminal}.
 */
@SideOnly(Side.CLIENT)
public final class GhostSlotRenderer {

    private static final RenderItem GHOST_ITEM_RENDER = new RenderItem();

    private GhostSlotRenderer() {}

    /**
     * Renders translucent ghost items with subtle highlight overlays inside empty crafting matrix slots.
     * Expected to be called inside {@code drawFG(offsetX, offsetY, mouseX, mouseY)} where OpenGL
     * is already translated by {@code (guiLeft, guiTop)}.
     */
    public static void renderGhostSlots(List<Slot> craftingSlots, ItemStack[] ghostGrid, FontRenderer fontRenderer) {
        if (craftingSlots == null || ghostGrid == null || craftingSlots.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) {
            return;
        }

        int count = Math.min(9, Math.min(craftingSlots.size(), ghostGrid.length));
        boolean anyToDraw = false;
        for (int i = 0; i < count; i++) {
            Slot slot = craftingSlots.get(i);
            if (slot != null && slot.getStack() == null && ghostGrid[i] != null) {
                anyToDraw = true;
                break;
            }
        }
        if (!anyToDraw) {
            return;
        }

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();

        // 1. Background highlight behind craftable ghost slots
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        int bgTint = Config.ghostOverlayColor;
        for (int i = 0; i < count; i++) {
            Slot slot = craftingSlots.get(i);
            if (slot != null && slot.getStack() == null && ghostGrid[i] != null) {
                Gui.drawRect(
                    slot.xDisplayPosition,
                    slot.yDisplayPosition,
                    slot.xDisplayPosition + 16,
                    slot.yDisplayPosition + 16,
                    bgTint);
            }
        }

        // 2. Render ghost item icons
        RenderHelper.enableGUIStandardItemLighting();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GHOST_ITEM_RENDER.zLevel = 100.0F;

        for (int i = 0; i < count; i++) {
            Slot slot = craftingSlots.get(i);
            if (slot != null && slot.getStack() == null && ghostGrid[i] != null) {
                GHOST_ITEM_RENDER.renderItemAndEffectIntoGUI(
                    fontRenderer,
                    mc.getTextureManager(),
                    ghostGrid[i],
                    slot.xDisplayPosition,
                    slot.yDisplayPosition);
            }
        }

        GHOST_ITEM_RENDER.zLevel = 0.0F;
        RenderHelper.disableStandardItemLighting();

        // 3. Draw semi-transparent wash over the item so it reads unmistakably as a ghost slot
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glTranslatef(0.0F, 0.0F, 150.0F);

        for (int i = 0; i < count; i++) {
            Slot slot = craftingSlots.get(i);
            if (slot != null && slot.getStack() == null && ghostGrid[i] != null) {
                Gui.drawRect(
                    slot.xDisplayPosition,
                    slot.yDisplayPosition,
                    slot.xDisplayPosition + 16,
                    slot.yDisplayPosition + 16,
                    0x66A0D8FF);
            }
        }

        GL11.glPopMatrix();
        GL11.glPopAttrib();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * Checks whether the cursor is hovering an empty crafting slot with a ghost item and returns
     * a formatted tooltip string, or {@code null} if not hovering a ghost slot.
     */
    public static String getHoveredGhostTooltip(List<Slot> craftingSlots, ItemStack[] ghostGrid, int offsetX,
        int offsetY, int mouseX, int mouseY) {
        if (craftingSlots == null || ghostGrid == null) {
            return null;
        }
        int relX = mouseX - offsetX;
        int relY = mouseY - offsetY;
        int count = Math.min(9, Math.min(craftingSlots.size(), ghostGrid.length));
        for (int i = 0; i < count; i++) {
            Slot slot = craftingSlots.get(i);
            if (slot != null && slot.getStack() == null && ghostGrid[i] != null) {
                if (relX >= slot.xDisplayPosition && relX < slot.xDisplayPosition + 16
                    && relY >= slot.yDisplayPosition
                    && relY < slot.yDisplayPosition + 16) {
                    return ghostGrid[i].getDisplayName() + "\n"
                        + EnumChatFormatting.AQUA
                        + I18n.format("gui.ae2easycraft.ghost_slot.hint");
                }
            }
        }
        return null;
    }

    /**
     * Builds the dynamic multi-line hover tooltip for the Auto-Craft Missing Ingredients button.
     */
    public static String buildAutoCraftButtonTooltip(List<Slot> craftingSlots, ItemStack[] ghostGrid) {
        StringBuilder sb = new StringBuilder();
        sb.append(I18n.format("gui.ae2easycraft.ghost_craft.button"));

        if (craftingSlots == null || ghostGrid == null) {
            return sb.toString();
        }

        Map<String, Integer> countsByName = new LinkedHashMap<>();
        int count = Math.min(9, Math.min(craftingSlots.size(), ghostGrid.length));
        for (int i = 0; i < count; i++) {
            Slot slot = craftingSlots.get(i);
            if (slot != null && slot.getStack() == null && ghostGrid[i] != null) {
                String name = ghostGrid[i].getDisplayName();
                countsByName.put(name, countsByName.getOrDefault(name, 0) + 1);
            }
        }

        for (Map.Entry<String, Integer> entry : countsByName.entrySet()) {
            sb.append('\n')
                .append(EnumChatFormatting.GRAY)
                .append(" - ")
                .append(entry.getValue())
                .append("x ")
                .append(entry.getKey());
        }
        return sb.toString();
    }

    public static boolean hasVisibleGhostItems(List<Slot> craftingSlots, ItemStack[] ghostGrid) {
        if (craftingSlots == null || ghostGrid == null) {
            return false;
        }
        int count = Math.min(9, Math.min(craftingSlots.size(), ghostGrid.length));
        for (int i = 0; i < count; i++) {
            Slot slot = craftingSlots.get(i);
            if (slot != null && slot.getStack() == null && ghostGrid[i] != null) {
                return true;
            }
        }
        return false;
    }
}
