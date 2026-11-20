package com.ae2easycraft.mixins.ae2;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.ae2easycraft.bridge.IPatternTerminalSettings;
import com.ae2easycraft.pattern.BlankFillMode;
import com.ae2easycraft.pattern.BlankPatternRefillService;
import com.google.common.collect.ImmutableSet;

import appeng.api.config.Actionable;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.storage.data.IAEItemStack;
import appeng.helpers.MultiCraftingTracker;
import appeng.parts.reporting.PartPatternTerminal;
import appeng.tile.inventory.AppEngInternalInventory;

@Mixin(value = PartPatternTerminal.class, remap = false)
public abstract class MixinPartPatternTerminal implements IPatternTerminalSettings, ICraftingRequester {

    @Unique
    private static final String AE2EASYCRAFT_NBT_KEY = "ae2easycraft";

    @Shadow
    @Final
    private AppEngInternalInventory pattern;

    @Unique
    private BlankFillMode ae2easycraft$blankFillMode = BlankFillMode.DISABLED;

    @Unique
    private boolean ae2easycraft$autoExportPattern;

    @Unique
    private boolean ae2easycraft$blankCraftPending;

    @Unique
    private MultiCraftingTracker ae2easycraft$blankTracker;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void ae2easycraft$onConstruct(ItemStack is, CallbackInfo ci) {
        this.ae2easycraft$blankTracker = new MultiCraftingTracker(this, 1);
    }

    @Inject(method = "readFromNBT", at = @At("TAIL"))
    private void ae2easycraft$onReadFromNBT(NBTTagCompound data, CallbackInfo ci) {
        if (data != null && data.hasKey(AE2EASYCRAFT_NBT_KEY)) {
            NBTTagCompound tag = data.getCompoundTag(AE2EASYCRAFT_NBT_KEY);
            if (tag.hasKey("blankFillMode")) {
                this.ae2easycraft$blankFillMode = BlankFillMode.fromOrdinal(tag.getByte("blankFillMode"));
            } else if (tag.getBoolean("autoFillBlank")) {
                // Save-safe migration from earlier 2-state boolean toggle
                this.ae2easycraft$blankFillMode = BlankFillMode.STORAGE_AND_CRAFT;
            } else {
                this.ae2easycraft$blankFillMode = BlankFillMode.DISABLED;
            }
            this.ae2easycraft$autoExportPattern = tag.getBoolean("autoExportPattern");
            if (this.ae2easycraft$blankTracker != null) {
                this.ae2easycraft$blankTracker.readFromNBT(tag);
            }
        }
    }

    @Inject(method = "writeToNBT", at = @At("TAIL"))
    private void ae2easycraft$onWriteToNBT(NBTTagCompound data, CallbackInfo ci) {
        if (data != null) {
            NBTTagCompound tag = new NBTTagCompound();
            BlankFillMode mode = this.ae2easycraft$blankFillMode != null ? this.ae2easycraft$blankFillMode
                : BlankFillMode.DISABLED;
            tag.setByte("blankFillMode", (byte) mode.ordinal());
            tag.setBoolean("autoFillBlank", mode.isEnabled());
            tag.setBoolean("autoExportPattern", this.ae2easycraft$autoExportPattern);
            if (this.ae2easycraft$blankTracker != null) {
                this.ae2easycraft$blankTracker.writeToNBT(tag);
            }
            data.setTag(AE2EASYCRAFT_NBT_KEY, tag);
        }
    }

    @Override
    public BlankFillMode ae2easycraft$getBlankFillMode() {
        return this.ae2easycraft$blankFillMode != null ? this.ae2easycraft$blankFillMode : BlankFillMode.DISABLED;
    }

    @Override
    public void ae2easycraft$setBlankFillMode(BlankFillMode mode) {
        this.ae2easycraft$blankFillMode = mode != null ? mode : BlankFillMode.DISABLED;
    }

    @Override
    public boolean ae2easycraft$isAutoExportPattern() {
        return this.ae2easycraft$autoExportPattern;
    }

    @Override
    public void ae2easycraft$setAutoExportPattern(boolean enabled) {
        this.ae2easycraft$autoExportPattern = enabled;
    }

    @Override
    public AppEngInternalInventory ae2easycraft$getPatternInventory() {
        return this.pattern;
    }

    @Override
    public MultiCraftingTracker ae2easycraft$getBlankCraftingTracker() {
        if (this.ae2easycraft$blankTracker == null) {
            this.ae2easycraft$blankTracker = new MultiCraftingTracker(this, 1);
        }
        return this.ae2easycraft$blankTracker;
    }

    @Override
    public boolean ae2easycraft$isBlankCraftPending() {
        return this.ae2easycraft$blankCraftPending;
    }

    @Override
    public void ae2easycraft$setBlankCraftPending(boolean pending) {
        this.ae2easycraft$blankCraftPending = pending;
    }

    @Override
    public void ae2easycraft$tryRefillBlankPatterns() {
        BlankPatternRefillService.tryRefill((PartPatternTerminal) (Object) this);
    }

    @Override
    public ImmutableSet<ICraftingLink> getRequestedJobs() {
        return ae2easycraft$getBlankCraftingTracker().getRequestedJobs();
    }

    @Override
    public IAEItemStack injectCraftedItems(ICraftingLink link, IAEItemStack items, Actionable mode) {
        return BlankPatternRefillService.injectCraftedBlankPatterns((PartPatternTerminal) (Object) this, items, mode);
    }

    @Override
    public void jobStateChange(ICraftingLink link) {
        ae2easycraft$getBlankCraftingTracker().jobStateChange(link);
    }
}
