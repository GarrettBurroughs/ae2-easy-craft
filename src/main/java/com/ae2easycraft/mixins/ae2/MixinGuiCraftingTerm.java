package com.ae2easycraft.mixins.ae2;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.ae2easycraft.bridge.IGhostGridContainer;
import com.ae2easycraft.bridge.IGhostTerminalScreen;
import com.ae2easycraft.client.GhostSlotRenderer;
import com.ae2easycraft.client.GuiIconButton;
import com.ae2easycraft.network.NetworkHandler;
import com.ae2easycraft.network.PacketClearGhostGrid;
import com.ae2easycraft.network.PacketRequestGhostCraftPlan;

import appeng.api.storage.ITerminalHost;
import appeng.client.gui.implementations.GuiCraftingTerm;
import appeng.client.gui.implementations.GuiMEMonitorable;
import appeng.client.gui.widgets.GuiImgButton;
import appeng.container.slot.SlotCraftingMatrix;

@Mixin(value = GuiCraftingTerm.class)
public abstract class MixinGuiCraftingTerm extends GuiMEMonitorable implements IGhostTerminalScreen {

    @Unique
    private static final int BTN_GHOST_CRAFT_ID = 0xAE2010;

    @Shadow(remap = false)
    private GuiImgButton clearBtn;

    @Unique
    private GuiIconButton ae2easycraft$ghostCraftBtn;

    @Unique
    private boolean ae2easycraft$suppressContainerClose;

    protected MixinGuiCraftingTerm(InventoryPlayer inventoryPlayer, ITerminalHost te) {
        super(inventoryPlayer, te);
    }

    @Inject(method = "initGui", at = @At("TAIL"))
    private void ae2easycraft$onInitGui(CallbackInfo ci) {
        int btnX = this.guiLeft + 104;
        int btnY = this.guiTop + this.ySize - 156;
        this.ae2easycraft$ghostCraftBtn = new GuiIconButton(BTN_GHOST_CRAFT_ID, btnX, btnY, 0, 32);
        this.ae2easycraft$ghostCraftBtn.visible = false;
        this.buttonList.add(this.ae2easycraft$ghostCraftBtn);
    }

    @Inject(method = "drawFG", at = @At("TAIL"), remap = false)
    private void ae2easycraft$onDrawFG(int offsetX, int offsetY, int mouseX, int mouseY, CallbackInfo ci) {
        if (!(this.inventorySlots instanceof IGhostGridContainer)) {
            return;
        }
        IGhostGridContainer ghostContainer = (IGhostGridContainer) this.inventorySlots;
        ItemStack[] ghostGrid = ghostContainer.ae2easycraft$getGhostGrid();
        List<Slot> craftingSlots = ae2easycraft$collectCraftingSlots();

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
    private void ae2easycraft$onActionPerformed(GuiButton btn, CallbackInfo ci) {
        if (btn == this.ae2easycraft$ghostCraftBtn && this.inventorySlots != null) {
            NetworkHandler.CHANNEL.sendToServer(new PacketRequestGhostCraftPlan(this.inventorySlots.windowId));
        } else if (btn == this.clearBtn && this.inventorySlots instanceof IGhostGridContainer) {
            ((IGhostGridContainer) this.inventorySlots).ae2easycraft$clearGhostGrid();
            NetworkHandler.CHANNEL.sendToServer(new PacketClearGhostGrid(this.inventorySlots.windowId));
        }
    }

    @Unique
    private List<Slot> ae2easycraft$collectCraftingSlots() {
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
        List<Slot> craftingSlots = ae2easycraft$collectCraftingSlots();
        String hoverTip = GhostSlotRenderer
            .getHoveredGhostTooltip(craftingSlots, ghostGrid, this.guiLeft, this.guiTop, mouseX, mouseY);
        if (hoverTip != null) {
            this.drawTooltip(mouseX, mouseY, 0, hoverTip);
        }
    }
}
