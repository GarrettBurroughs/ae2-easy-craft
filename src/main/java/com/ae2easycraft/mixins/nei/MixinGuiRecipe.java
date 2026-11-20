package com.ae2easycraft.mixins.nei;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.oredict.OreDictionary;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.ae2easycraft.Config;
import com.ae2easycraft.network.NetworkHandler;
import com.ae2easycraft.network.PacketNEIProcessingRecipe;

import appeng.client.gui.implementations.GuiPatternTerm;
import appeng.container.implementations.ContainerPatternTerm;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.FurnaceRecipeHandler;
import codechicken.nei.recipe.GuiRecipe;
import codechicken.nei.recipe.IRecipeHandler;
import codechicken.nei.recipe.ShapedRecipeHandler;
import codechicken.nei.recipe.ShapelessRecipeHandler;
import codechicken.nei.recipe.TemplateRecipeHandler;

/**
 * Client-only late Mixin on NEI's {@link GuiRecipe} enabling Feature F5:
 * displays NEI's {@code [?]} transfer button on all non-crafting machine recipes
 * (Induction Smelter, Furnace, Pulverizer, Alloy Smelter, Inscriber, etc.) when opened
 * from AE2's {@link GuiPatternTerm}, and populates the Pattern Terminal's Processing Mode
 * inputs and outputs with exact stack sizes and F1 OreDict craftable resolution.
 */
@Mixin(value = GuiRecipe.class, remap = false)
public abstract class MixinGuiRecipe extends GuiContainer {

    @Unique
    private static final int MAX_CANDIDATES_PER_SLOT = 32;

    @Shadow(remap = false)
    public ArrayList<? extends IRecipeHandler> currenthandlers;

    @Shadow(remap = false)
    public int page;

    @Shadow(remap = false)
    public int recipetype;

    @Shadow(remap = false)
    public GuiContainer firstGui;

    @Shadow(remap = false)
    public GuiButton overlay1;

    @Shadow(remap = false)
    public GuiButton overlay2;

    protected MixinGuiRecipe(Container container) {
        super(container);
    }

    @Inject(method = "refreshPage", at = @At("TAIL"), remap = false)
    private void ae2easycraft$enableProcessingOverlayButtons(CallbackInfo ci) {
        if (!Config.enableProcessingNeiTransfer || !ae2easycraft$isPatternTermEligible()) {
            return;
        }
        IRecipeHandler handler = ae2easycraft$getCurrentHandler();
        if (handler == null || ae2easycraft$isCraftingHandler(handler)) {
            return;
        }

        int perPage = handler.recipiesPerPage();
        int numRecipes = handler.numRecipes();
        int firstIdx = this.page * perPage;

        if (this.overlay1 != null && !this.overlay1.visible
            && firstIdx < numRecipes
            && ae2easycraft$hasTransferableProcessingRecipe(handler, firstIdx)) {
            this.overlay1.visible = true;
        }

        if (this.overlay2 != null && !this.overlay2.visible
            && perPage == 2
            && firstIdx + 1 < numRecipes
            && ae2easycraft$hasTransferableProcessingRecipe(handler, firstIdx + 1)) {
            this.overlay2.visible = true;
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, remap = true)
    private void ae2easycraft$prioritizeProcessingOverlayClick(int mouseX, int mouseY, int button, CallbackInfo ci) {
        if (button != 0 || !Config.enableProcessingNeiTransfer || !ae2easycraft$isPatternTermEligible()) {
            return;
        }
        IRecipeHandler handler = ae2easycraft$getCurrentHandler();
        if (handler == null || ae2easycraft$isCraftingHandler(handler)) {
            return;
        }

        int perPage = handler.recipiesPerPage();
        int baseIdx = this.page * perPage;

        if (ae2easycraft$isHoveringClickableButton(this.overlay1, mouseX, mouseY)) {
            if (ae2easycraft$transferProcessingRecipe(handler, baseIdx)) {
                this.overlay1.func_146113_a(this.mc.getSoundHandler());
                ci.cancel();
            }
            return;
        }

        if (perPage == 2 && ae2easycraft$isHoveringClickableButton(this.overlay2, mouseX, mouseY)) {
            if (ae2easycraft$transferProcessingRecipe(handler, baseIdx + 1)) {
                this.overlay2.func_146113_a(this.mc.getSoundHandler());
                ci.cancel();
            }
        }
    }

    @Inject(method = "handleTooltip", at = @At("HEAD"), cancellable = true, remap = false)
    private void ae2easycraft$prioritizeProcessingOverlayTooltip(GuiContainer gui, int mouseX, int mouseY,
        List<String> currenttip, CallbackInfoReturnable<List<String>> cir) {
        if (currenttip == null || !Config.enableProcessingNeiTransfer || !ae2easycraft$isPatternTermEligible()) {
            return;
        }
        IRecipeHandler handler = ae2easycraft$getCurrentHandler();
        if (handler == null || ae2easycraft$isCraftingHandler(handler)) {
            return;
        }
        if (ae2easycraft$isHoveringVisibleButton(this.overlay1, mouseX, mouseY)
            || ae2easycraft$isHoveringVisibleButton(this.overlay2, mouseX, mouseY)) {
            currenttip.clear();
            currenttip.add(EnumChatFormatting.AQUA + I18n.format("gui.ae2easycraft.nei.populate_processing"));
            cir.setReturnValue(currenttip);
        }
    }

    @Unique
    private boolean ae2easycraft$isHoveringVisibleButton(GuiButton btn, int mouseX, int mouseY) {
        return btn != null && btn.visible
            && mouseX >= btn.xPosition
            && mouseX < btn.xPosition + btn.width
            && mouseY >= btn.yPosition
            && mouseY < btn.yPosition + btn.height;
    }

    @Unique
    private boolean ae2easycraft$isHoveringClickableButton(GuiButton btn, int mouseX, int mouseY) {
        return btn != null && btn.enabled && ae2easycraft$isHoveringVisibleButton(btn, mouseX, mouseY);
    }

    @Inject(method = "overlayRecipe", at = @At("HEAD"), cancellable = true, remap = false)
    private void ae2easycraft$handleProcessingOverlay(int recipeIndex, CallbackInfo ci) {
        if (!Config.enableProcessingNeiTransfer || !ae2easycraft$isPatternTermEligible()) {
            return;
        }
        IRecipeHandler handler = ae2easycraft$getCurrentHandler();
        if (handler == null || ae2easycraft$isCraftingHandler(handler)) {
            return;
        }
        if (ae2easycraft$transferProcessingRecipe(handler, recipeIndex)) {
            ci.cancel();
        }
    }

    @Unique
    private boolean ae2easycraft$transferProcessingRecipe(IRecipeHandler handler, int recipeIndex) {
        if (recipeIndex < 0 || recipeIndex >= handler.numRecipes()) {
            return false;
        }
        List<ItemStack[]> inputs = ae2easycraft$extractInputs(handler, recipeIndex);
        List<ItemStack> outputs = ae2easycraft$extractOutputs(handler, recipeIndex);
        if (inputs.isEmpty() || outputs.isEmpty()) {
            return false;
        }

        if (this.firstGui.inventorySlots == null) {
            return false;
        }

        int windowId = this.firstGui.inventorySlots.windowId;
        this.mc.displayGuiScreen(this.firstGui);
        NetworkHandler.CHANNEL
            .sendToServer(new PacketNEIProcessingRecipe(windowId, Config.autoSwitchToProcessingMode, inputs, outputs));
        return true;
    }

    @Unique
    private boolean ae2easycraft$isPatternTermEligible() {
        if (!(this.firstGui instanceof GuiPatternTerm)) {
            return false;
        }
        if (!(this.firstGui.inventorySlots instanceof ContainerPatternTerm)) {
            return false;
        }
        ContainerPatternTerm container = (ContainerPatternTerm) this.firstGui.inventorySlots;
        return Config.autoSwitchToProcessingMode || !container.isCraftingMode();
    }

    @Unique
    private IRecipeHandler ae2easycraft$getCurrentHandler() {
        if (this.currenthandlers == null || this.recipetype < 0 || this.recipetype >= this.currenthandlers.size()) {
            return null;
        }
        return this.currenthandlers.get(this.recipetype);
    }

    @Unique
    private boolean ae2easycraft$isCraftingHandler(IRecipeHandler handler) {
        if (handler instanceof ShapedRecipeHandler || handler instanceof ShapelessRecipeHandler) {
            return true;
        }
        if (handler instanceof TemplateRecipeHandler) {
            String overlayId = ((TemplateRecipeHandler) handler).getOverlayIdentifier();
            if ("crafting".equals(overlayId) || "crafting2x2".equals(overlayId)) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private boolean ae2easycraft$hasTransferableProcessingRecipe(IRecipeHandler handler, int recipeIndex) {
        return !ae2easycraft$extractInputs(handler, recipeIndex).isEmpty()
            && !ae2easycraft$extractOutputs(handler, recipeIndex).isEmpty();
    }

    @Unique
    private List<ItemStack[]> ae2easycraft$extractInputs(IRecipeHandler handler, int recipeIndex) {
        List<ItemStack[]> result = new ArrayList<>();
        List<PositionedStack> ingredients;
        try {
            ingredients = handler.getIngredientStacks(recipeIndex);
        } catch (Throwable t) {
            return result;
        }
        if (ingredients == null) {
            return result;
        }
        for (PositionedStack ps : ingredients) {
            ItemStack[] variants = ae2easycraft$extractCandidates(ps);
            if (variants != null && variants.length > 0) {
                result.add(variants);
            }
        }
        return result;
    }

    @Unique
    private List<ItemStack> ae2easycraft$extractOutputs(IRecipeHandler handler, int recipeIndex) {
        List<ItemStack> outputs = new ArrayList<>();
        try {
            PositionedStack primary = handler.getResultStack(recipeIndex);
            ItemStack primaryStack = ae2easycraft$extractPrimaryStack(primary);
            if (primaryStack != null) {
                outputs.add(primaryStack);
                return outputs;
            }
            // Fallback ONLY for multi-output machine handlers that leave getResultStack() null
            // and place guaranteed outputs in getOtherStacks() (never FurnaceRecipeHandler, whose
            // getOtherStacks() contains fuel like Coal/Planks).
            if (!(handler instanceof FurnaceRecipeHandler)) {
                List<PositionedStack> others = handler.getOtherStacks(recipeIndex);
                if (others != null) {
                    for (PositionedStack ps : others) {
                        ItemStack s = ae2easycraft$extractPrimaryStack(ps);
                        if (s != null) {
                            outputs.add(s);
                            if (outputs.size() >= 3) {
                                break;
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            // Defensive against buggy third-party NEI recipe handlers
        }
        return outputs;
    }

    @Unique
    private ItemStack[] ae2easycraft$extractCandidates(PositionedStack ps) {
        if (ps == null) {
            return null;
        }
        List<ItemStack> cleaned = new ArrayList<>();
        ItemStack[] rawItems = ps.items;
        if (rawItems != null && rawItems.length > 0) {
            for (ItemStack stack : rawItems) {
                if (cleaned.size() >= MAX_CANDIDATES_PER_SLOT) {
                    break;
                }
                ItemStack safe = ae2easycraft$sanitizeStack(stack);
                if (safe != null) {
                    cleaned.add(safe);
                }
            }
        }
        if (cleaned.isEmpty() && ps.item != null) {
            ItemStack safe = ae2easycraft$sanitizeStack(ps.item);
            if (safe != null) {
                cleaned.add(safe);
            }
        }
        return cleaned.isEmpty() ? null : cleaned.toArray(new ItemStack[0]);
    }

    @Unique
    private ItemStack ae2easycraft$extractPrimaryStack(PositionedStack ps) {
        if (ps == null) {
            return null;
        }
        if (ps.item != null) {
            ItemStack safe = ae2easycraft$sanitizeStack(ps.item);
            if (safe != null) {
                return safe;
            }
        }
        if (ps.items != null) {
            for (ItemStack stack : ps.items) {
                ItemStack safe = ae2easycraft$sanitizeStack(stack);
                if (safe != null) {
                    return safe;
                }
            }
        }
        return null;
    }

    @Unique
    private ItemStack ae2easycraft$sanitizeStack(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        ItemStack copy = stack.copy();
        if (copy.stackSize <= 0) {
            copy.stackSize = 1;
        }
        if (copy.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
            copy.setItemDamage(0);
        }
        return copy;
    }
}
