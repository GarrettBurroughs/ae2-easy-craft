package com.ae2easycraft.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.ae2easycraft.network.NetworkHandler;
import com.ae2easycraft.network.PacketConfirmGhostCraft;
import com.ae2easycraft.network.PacketSyncGhostCraftPlan;
import com.ae2easycraft.network.PacketSyncGhostCraftPlan.CpuOption;
import com.ae2easycraft.network.PacketSyncGhostCraftPlan.PlanEntry;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * AE2-styled multi-item crafting confirmation modal for Feature F2.
 * Displays combined crafting plans across all missing ghost items (bytes, available,
 * to-craft, missing materials, CPU selector, sequential queue notice) and returns
 * cleanly to the open Crafting Terminal or Wireless Crafting Terminal on Start or Cancel.
 */
@SideOnly(Side.CLIENT)
public class GuiGhostCraftConfirm extends GuiScreen {

    private static final int PANEL_WIDTH = 248;
    private static final int PANEL_HEIGHT = 216;
    private static final int COLS = 3;
    private static final int VISIBLE_ROWS = 5;
    private static final int CELL_WIDTH = 74;
    private static final int CELL_HEIGHT = 26;
    private static final int CELL_GAP_X = 3;
    private static final int CELL_GAP_Y = 2;

    private static final int BTN_CANCEL_ID = 1;
    private static final int BTN_CPU_ID = 2;
    private static final int BTN_START_ID = 3;

    private static final RenderItem PLAN_ITEM_RENDER = new RenderItem();

    private final GuiScreen parentScreen;
    private final PacketSyncGhostCraftPlan plan;

    private int panelLeft;
    private int panelTop;
    private int scrollRow;
    // -1 = Auto CPU assignment; >= 0 = specific CPU index in plan.getCpus()
    private int selectedCpuIndex = -1;

    private GuiButton cancelBtn;
    private GuiButton cpuBtn;
    private GuiButton startBtn;
    private boolean handledAction;

    public GuiGhostCraftConfirm(GuiScreen parentScreen, PacketSyncGhostCraftPlan plan) {
        this.parentScreen = parentScreen;
        this.plan = plan;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        this.panelLeft = (this.width - PANEL_WIDTH) / 2;
        this.panelTop = (this.height - PANEL_HEIGHT) / 2;

        int btnY = this.panelTop + PANEL_HEIGHT - 26;
        this.cancelBtn = new GuiButton(
            BTN_CANCEL_ID,
            this.panelLeft + 8,
            btnY,
            56,
            20,
            I18n.format("gui.ae2easycraft.ghost_craft.confirm.cancel"));
        this.cpuBtn = new GuiButton(BTN_CPU_ID, this.panelLeft + 68, btnY, 112, 20, "");
        this.startBtn = new GuiButton(
            BTN_START_ID,
            this.panelLeft + 184,
            btnY,
            56,
            20,
            I18n.format("gui.ae2easycraft.ghost_craft.confirm.start"));

        this.buttonList.clear();
        this.buttonList.add(this.cancelBtn);
        this.buttonList.add(this.cpuBtn);
        this.buttonList.add(this.startBtn);

        refreshButtons();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private void refreshButtons() {
        List<CpuOption> cpus = this.plan.getCpus();
        if (this.selectedCpuIndex >= cpus.size()) {
            this.selectedCpuIndex = -1;
        }

        boolean cpuFits;
        if (this.selectedCpuIndex < 0) {
            this.cpuBtn.displayString = I18n.format("gui.ae2easycraft.ghost_craft.confirm.cpu_auto");
            cpuFits = this.plan.hasEnoughCpu();
        } else {
            CpuOption cpu = cpus.get(this.selectedCpuIndex);
            String label = cpu.getName()
                .isEmpty() ? ("#" + (this.selectedCpuIndex + 1)) : cpu.getName();
            this.cpuBtn.displayString = label + " (" + formatBytes(cpu.getStorageBytes()) + ")";
            cpuFits = cpu.getStorageBytes() >= this.plan.getMaxSingleJobBytes();
        }

        this.cpuBtn.enabled = !cpus.isEmpty();
        this.startBtn.enabled = this.plan.canStart() && cpuFits && !this.plan.hasMissingMaterials();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button == this.cancelBtn) {
            cancelAndReturn();
        } else if (button == this.cpuBtn) {
            List<CpuOption> cpus = this.plan.getCpus();
            if (!cpus.isEmpty()) {
                this.selectedCpuIndex++;
                if (this.selectedCpuIndex >= cpus.size()) {
                    this.selectedCpuIndex = -1;
                }
                refreshButtons();
            }
        } else if (button == this.startBtn && this.startBtn.enabled) {
            this.handledAction = true;
            NetworkHandler.CHANNEL
                .sendToServer(new PacketConfirmGhostCraft(this.plan.getWindowId(), true, this.selectedCpuIndex));
            this.mc.displayGuiScreen(this.parentScreen);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            cancelAndReturn();
        } else if ((keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) && this.startBtn != null
            && this.startBtn.enabled) {
                actionPerformed(this.startBtn);
            }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int maxScroll = getMaxScrollRow();
            if (wheel > 0 && this.scrollRow > 0) {
                this.scrollRow--;
            } else if (wheel < 0 && this.scrollRow < maxScroll) {
                this.scrollRow++;
            }
        }
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        if (!this.handledAction) {
            NetworkHandler.CHANNEL.sendToServer(new PacketConfirmGhostCraft(this.plan.getWindowId(), false, -1));
        }
    }

    private void cancelAndReturn() {
        this.handledAction = true;
        NetworkHandler.CHANNEL.sendToServer(new PacketConfirmGhostCraft(this.plan.getWindowId(), false, -1));
        this.mc.displayGuiScreen(this.parentScreen);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawBeveledPanel(this.panelLeft, this.panelTop, PANEL_WIDTH, PANEL_HEIGHT);

        // Title and summary header
        String title = I18n.format("gui.ae2easycraft.ghost_craft.confirm.title");
        this.fontRendererObj.drawString(title, this.panelLeft + 8, this.panelTop + 7, 0x404040);

        String bytesLabel = I18n.format(
            "gui.ae2easycraft.ghost_craft.confirm.summary",
            this.plan.getJobCount(),
            formatBytes(this.plan.getTotalBytes()));
        this.fontRendererObj.drawString(bytesLabel, this.panelLeft + 8, this.panelTop + 19, 0x404040);

        // Status indicator on right side of header
        if (this.plan.hasMissingMaterials()) {
            String warn = I18n.format("gui.ae2easycraft.ghost_craft.confirm.missing_header");
            int w = this.fontRendererObj.getStringWidth(warn);
            this.fontRendererObj.drawString(warn, this.panelLeft + PANEL_WIDTH - 8 - w, this.panelTop + 19, 0xAA0000);
        } else if (!this.plan.hasEnoughCpu()) {
            String warn = I18n.format("gui.ae2easycraft.ghost_craft.confirm.no_cpu_header");
            int w = this.fontRendererObj.getStringWidth(warn);
            this.fontRendererObj.drawString(warn, this.panelLeft + PANEL_WIDTH - 8 - w, this.panelTop + 19, 0xAA0000);
        } else if (this.plan.requiresSequential() || (this.selectedCpuIndex >= 0 && this.plan.getJobCount() > 1)) {
            String seq = I18n.format("gui.ae2easycraft.ghost_craft.confirm.sequential_badge");
            int w = this.fontRendererObj.getStringWidth(seq);
            this.fontRendererObj.drawString(seq, this.panelLeft + PANEL_WIDTH - 8 - w, this.panelTop + 19, 0x006688);
        }

        // Scrollable plan grid well
        int gridX = this.panelLeft + 8;
        int gridY = this.panelTop + 32;
        int gridW = PANEL_WIDTH - 22;
        int gridH = VISIBLE_ROWS * (CELL_HEIGHT + CELL_GAP_Y) + 4;
        drawRect(gridX - 1, gridY - 1, gridX + gridW + 1, gridY + gridH + 1, 0xFF373737);
        drawRect(gridX, gridY, gridX + gridW, gridY + gridH, 0xFF8B8B8B);

        PlanEntry hoveredEntry = drawPlanEntries(gridX + 2, gridY + 2, mouseX, mouseY);
        drawScrollbar(gridX + gridW + 3, gridY, 6, gridH);

        // Footer note if sequential queueing will be used
        if (this.plan.requiresSequential() || (this.selectedCpuIndex >= 0 && this.plan.getJobCount() > 1)) {
            String seqNote = I18n.format("gui.ae2easycraft.ghost_craft.confirm.sequential");
            this.fontRendererObj.drawString(seqNote, this.panelLeft + 8, this.panelTop + PANEL_HEIGHT - 38, 0x305060);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);

        if (hoveredEntry != null) {
            drawEntryTooltip(hoveredEntry, mouseX, mouseY);
        }
    }

    private PlanEntry drawPlanEntries(int startX, int startY, int mouseX, int mouseY) {
        List<PlanEntry> entries = this.plan.getEntries();
        PlanEntry hovered = null;
        int startIndex = this.scrollRow * COLS;

        for (int row = 0; row < VISIBLE_ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                int idx = startIndex + row * COLS + col;
                if (idx >= entries.size()) {
                    continue;
                }
                PlanEntry entry = entries.get(idx);
                int cx = startX + col * (CELL_WIDTH + CELL_GAP_X);
                int cy = startY + row * (CELL_HEIGHT + CELL_GAP_Y);

                boolean isMissing = entry.getMissing() > 0L;
                int bg = isMissing ? 0xFF7A3535 : 0xFFAFAFAF;
                drawRect(cx, cy, cx + CELL_WIDTH, cy + CELL_HEIGHT, bg);
                drawRect(cx, cy, cx + CELL_WIDTH, cy + 1, 0xFF555555);
                drawRect(cx, cy, cx + 1, cy + CELL_HEIGHT, 0xFF555555);

                if (mouseX >= cx && mouseX < cx + CELL_WIDTH && mouseY >= cy && mouseY < cy + CELL_HEIGHT) {
                    hovered = entry;
                    drawRect(cx + 1, cy + 1, cx + CELL_WIDTH - 1, cy + CELL_HEIGHT - 1, 0x33FFFFFF);
                }

                // Draw item icon on left of cell
                ItemStack stack = entry.getStack();
                if (stack != null) {
                    GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
                    RenderHelper.enableGUIStandardItemLighting();
                    GL11.glEnable(GL12.GL_RESCALE_NORMAL);
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                    PLAN_ITEM_RENDER.zLevel = 100.0F;
                    PLAN_ITEM_RENDER.renderItemAndEffectIntoGUI(
                        this.fontRendererObj,
                        this.mc.getTextureManager(),
                        stack,
                        cx + 3,
                        cy + 5);
                    PLAN_ITEM_RENDER.zLevel = 0.0F;
                    RenderHelper.disableStandardItemLighting();
                    GL11.glPopAttrib();
                }

                // Draw compact numeric breakdown on right of cell (0.75x scale to fit cleanly)
                drawCompactLines(entry, cx + 22, cy + 3);
            }
        }
        return hovered;
    }

    private void drawCompactLines(PlanEntry entry, int x, int y) {
        List<String> lines = new ArrayList<>(3);
        List<Integer> colors = new ArrayList<>(3);

        if (entry.getMissing() > 0L) {
            lines.add("Miss: " + formatCount(entry.getMissing()));
            colors.add(0xFFFFCCCC);
        }
        if (entry.getToCraft() > 0L) {
            lines.add("Craft: " + formatCount(entry.getToCraft()));
            colors.add(entry.getMissing() > 0L ? 0xFFE0E0E0 : 0xFF003388);
        }
        if (entry.getAvailable() > 0L) {
            lines.add("Avail: " + formatCount(entry.getAvailable()));
            colors.add(entry.getMissing() > 0L ? 0xFFCCCCCC : 0xFF1F5F1F);
        }

        GL11.glPushMatrix();
        float scale = 0.72F;
        GL11.glScalef(scale, scale, 1.0F);
        int sx = Math.round(x / scale);
        int sy = Math.round(y / scale);
        int lineH = 9;
        for (int i = 0; i < lines.size() && i < 3; i++) {
            this.fontRendererObj.drawString(lines.get(i), sx, sy + i * lineH, colors.get(i));
        }
        GL11.glPopMatrix();
    }

    private void drawScrollbar(int x, int y, int w, int h) {
        drawRect(x, y, x + w, y + h, 0xFF555555);
        int maxScroll = getMaxScrollRow();
        if (maxScroll <= 0) {
            drawRect(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF999999);
            return;
        }
        int totalRows = (this.plan.getEntries()
            .size() + COLS - 1) / COLS;
        int thumbH = Math.max(16, (h * VISIBLE_ROWS) / Math.max(1, totalRows));
        int thumbY = y + ((h - thumbH) * this.scrollRow) / maxScroll;
        drawRect(x + 1, thumbY, x + w - 1, thumbY + thumbH, 0xFFDDDDDD);
    }

    private void drawEntryTooltip(PlanEntry entry, int mouseX, int mouseY) {
        List<String> lines = new ArrayList<>();
        ItemStack stack = entry.getStack();
        lines.add(stack != null ? stack.getDisplayName() : "Unknown");
        if (entry.getAvailable() > 0L) {
            lines.add(EnumChatFormatting.GREEN + "Available: " + entry.getAvailable());
        }
        if (entry.getToCraft() > 0L) {
            lines.add(EnumChatFormatting.AQUA + "To Craft: " + entry.getToCraft());
        }
        if (entry.getMissing() > 0L) {
            lines.add(EnumChatFormatting.RED + "Missing: " + entry.getMissing());
        }
        drawHoveringText(lines, mouseX, mouseY, this.fontRendererObj);
    }

    private int getMaxScrollRow() {
        int totalRows = (this.plan.getEntries()
            .size() + COLS - 1) / COLS;
        return Math.max(0, totalRows - VISIBLE_ROWS);
    }

    private void drawBeveledPanel(int x, int y, int w, int h) {
        drawRect(x, y, x + w, y + h, 0xFFC6C6C6);
        // Outer dark border
        drawRect(x - 1, y - 1, x + w + 1, y, 0xFF000000);
        drawRect(x - 1, y + h, x + w + 1, y + h + 1, 0xFF000000);
        drawRect(x - 1, y, x, y + h, 0xFF000000);
        drawRect(x + w, y, x + w + 1, y + h, 0xFF000000);
        // 3D bevel highlights
        drawRect(x, y, x + w - 1, y + 2, 0xFFFFFFFF);
        drawRect(x, y, x + 2, y + h - 1, 0xFFFFFFFF);
        drawRect(x + 2, y + h - 2, x + w, y + h, 0xFF555555);
        drawRect(x + w - 2, y + 2, x + w, y + h, 0xFF555555);
    }

    private static String formatBytes(long bytes) {
        if (bytes >= 1024L * 1024L) {
            return String.format("%.1fM", bytes / (1024.0 * 1024.0));
        }
        if (bytes >= 1024L) {
            return String.format("%.1fK", bytes / 1024.0);
        }
        return bytes + "B";
    }

    private static String formatCount(long count) {
        if (count >= 1_000_000L) {
            return String.format("%.1fM", count / 1_000_000.0);
        }
        if (count >= 10_000L) {
            return String.format("%.1fK", count / 1_000.0);
        }
        return Long.toString(count);
    }
}
