package com.ae2easycraft.mixins.wct;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.p455w0rd.wirelesscraftingterminal.client.gui.GuiWirelessCraftingTerminal;
import net.p455w0rd.wirelesscraftingterminal.common.container.slot.SlotCraftingMatrix;

import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.ae2easycraft.bridge.IGhostGridContainer;
import com.ae2easycraft.bridge.IGhostTerminalScreen;
import com.ae2easycraft.client.GhostSlotRenderer;
import com.ae2easycraft.client.GuiIconButton;
import com.ae2easycraft.network.NetworkHandler;
import com.ae2easycraft.network.PacketClearGhostGrid;
import com.ae2easycraft.network.PacketRequestGhostCraftPlan;

import appeng.client.gui.widgets.GuiImgButton;

@Mixin(value = GuiWirelessCraftingTerminal.class)
public abstract class MixinGuiWirelessCraftingTerminal extends GuiContainer implements IGhostTerminalScreen {

    @Unique
    private static final int BTN_WCT_GHOST_CRAFT_ID = 0xAE2020;

    @Shadow(remap = false)
    private GuiImgButton clearBtn;

    @Shadow(remap = false)
    private net.p455w0rd.wirelesscraftingterminal.client.gui.widgets.GuiScrollbar scrollBar;

    @Shadow(remap = false)
    public abstract void drawTooltip(int x, int y, int forceWidth, String message);

    @Unique
    private GuiIconButton ae2easycraft$ghostCraftBtn;

    @Unique
    private boolean ae2easycraft$suppressContainerClose;

    @Unique
    private boolean ae2easycraft$scrollbarClickArmed;

    protected MixinGuiWirelessCraftingTerminal(Container container) {
        super(container);
    }

    @Inject(method = "initGui", at = @At("TAIL"))
    private void ae2easycraft$onWctInitGui(CallbackInfo ci) {
        this.ae2easycraft$scrollbarClickArmed = false;
        int btnX = this.guiLeft + 148;
        int btnY = this.guiTop + this.ySize - 160;
        this.ae2easycraft$ghostCraftBtn = new GuiIconButton(BTN_WCT_GHOST_CRAFT_ID, btnX, btnY, 0, 32);
        this.ae2easycraft$ghostCraftBtn.visible = false;
        this.buttonList.add(this.ae2easycraft$ghostCraftBtn);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"))
    private void ae2easycraft$armWctScrollbarOnClick(int xCoord, int yCoord, int btn, CallbackInfo ci) {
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
    private void ae2easycraft$disarmWctScrollbarOnRelease(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        if (this.ae2easycraft$scrollbarClickArmed && !Mouse.isButtonDown(0)) {
            this.ae2easycraft$scrollbarClickArmed = false;
        }
    }

    @Redirect(
        method = "drawScreen",
        at = @At(
            value = "INVOKE",
            target = "Lnet/p455w0rd/wirelesscraftingterminal/client/gui/widgets/GuiScrollbar;click(Lnet/minecraft/client/gui/inventory/GuiContainer;II)V",
            remap = false))
    private void ae2easycraft$guardWctScrollbarClick(
        net.p455w0rd.wirelesscraftingterminal.client.gui.widgets.GuiScrollbar scrollBar, GuiContainer gui, int x,
        int y) {
        if (this.ae2easycraft$scrollbarClickArmed) {
            scrollBar.click(gui, x, y);
        }
    }

    @Inject(method = "drawFG", at = @At("TAIL"), remap = false)
    private void ae2easycraft$onWctDrawFG(int offsetX, int offsetY, int mouseX, int mouseY, CallbackInfo ci) {
        if (!(this.inventorySlots instanceof IGhostGridContainer)) {
            return;
        }
        IGhostGridContainer ghostContainer = (IGhostGridContainer) this.inventorySlots;
        ItemStack[] ghostGrid = ghostContainer.ae2easycraft$getGhostGrid();
        List<Slot> craftingSlots = ae2easycraft$collectWctCraftingSlots();

        GhostSlotRenderer.renderGhostSlots(craftingSlots, ghostGrid, this.fontRendererObj);

        if (this.ae2easycraft$ghostCraftBtn != null) {
            boolean hasGhosts = GhostSlotRenderer.hasVisibleGhostItems(craftingSlots, ghostGrid);
            this.ae2easycraft$ghostCraftBtn.visible = hasGhosts;
            this.ae2easycraft$ghostCraftBtn.enabled = hasGhosts;
            if (hasGhosts) {
                this.ae2easycraft$ghostCraftBtn
                    .setTooltipMessage(GhostSlotRenderer.buildAutoCraftButtonTooltip(craftingSlots, ghostGrid));
            }
        }
    }

    @Inject(method = "actionPerformed", at = @At("TAIL"))
    private void ae2easycraft$onWctActionPerformed(GuiButton btn, CallbackInfo ci) {
        if (btn == this.ae2easycraft$ghostCraftBtn && this.inventorySlots != null) {
            NetworkHandler.CHANNEL.sendToServer(new PacketRequestGhostCraftPlan(this.inventorySlots.windowId));
        } else if (btn == this.clearBtn && this.inventorySlots instanceof IGhostGridContainer) {
            ((IGhostGridContainer) this.inventorySlots).ae2easycraft$clearGhostGrid();
            NetworkHandler.CHANNEL.sendToServer(new PacketClearGhostGrid(this.inventorySlots.windowId));
        }
    }

    @Inject(method = "onGuiClosed", at = @At("HEAD"), cancellable = true)
    private void ae2easycraft$guardWctModalTransition(CallbackInfo ci) {
        if (this.ae2easycraft$suppressContainerClose) {
            ci.cancel();
        }
    }

    @Unique
    private List<Slot> ae2easycraft$collectWctCraftingSlots() {
        List<Slot> slots = new ArrayList<>(9);
        if (this.inventorySlots == null || this.inventorySlots.inventorySlots == null) {
            return slots;
        }
        for (Object obj : this.inventorySlots.inventorySlots) {
            if (obj instanceof SlotCraftingMatrix) {
                slots.add((Slot) obj);
            }
        }
        Collections.sort(slots, new Comparator<Slot>() {

            @Override
            public int compare(Slot a, Slot b) {
                return Integer.compare(a.getSlotIndex(), b.getSlotIndex());
            }
        });
        return slots;
    }

    @Override
    public void ae2easycraft$setSuppressContainerClose(boolean suppress) {
        this.ae2easycraft$suppressContainerClose = suppress;
    }

    @Override
    public boolean ae2easycraft$isSuppressContainerClose() {
        return this.ae2easycraft$suppressContainerClose;
    }

    @Override
    public void ae2easycraft$renderDeferredGhostTooltip(int mouseX, int mouseY) {
        if (!(this.inventorySlots instanceof IGhostGridContainer)) {
            return;
        }
        if (this.mc == null || this.mc.thePlayer == null || this.mc.thePlayer.inventory.getItemStack() != null) {
            return;
        }
        ItemStack[] ghostGrid = ((IGhostGridContainer) this.inventorySlots).ae2easycraft$getGhostGrid();
        List<Slot> craftingSlots = ae2easycraft$collectWctCraftingSlots();
        String hoverTip = GhostSlotRenderer
            .getHoveredGhostTooltip(craftingSlots, ghostGrid, this.guiLeft, this.guiTop, mouseX, mouseY);
        if (hoverTip != null) {
            this.drawTooltip(mouseX, mouseY, 0, hoverTip);
        }
    }
}
