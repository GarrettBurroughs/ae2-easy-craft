package com.ae2easycraft.mixins.ae2;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.ae2easycraft.bridge.IPatternTerminalContainer;
import com.ae2easycraft.bridge.IPatternTerminalSettings;
import com.ae2easycraft.network.NetworkHandler;
import com.ae2easycraft.network.PacketSyncPatternOptions;
import com.ae2easycraft.pattern.BlankFillMode;
import com.ae2easycraft.pattern.BlankPatternRefillService;
import com.ae2easycraft.pattern.PatternExportService;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.storage.ITerminalHost;
import appeng.container.implementations.ContainerMEMonitorable;
import appeng.container.implementations.ContainerPatternTerm;
import appeng.container.slot.SlotRestrictedInput;
import appeng.parts.reporting.PartPatternTerminal;
import appeng.util.Platform;

@Mixin(value = ContainerPatternTerm.class)
public abstract class MixinContainerPatternTerm extends ContainerMEMonitorable implements IPatternTerminalContainer {

    @Shadow(remap = false)
    @Final
    private PartPatternTerminal patternTerminal;

    @Shadow(remap = false)
    @Final
    private SlotRestrictedInput patternSlotIN;

    @Shadow(remap = false)
    @Final
    private SlotRestrictedInput patternSlotOUT;

    @Shadow(remap = false)
    private ItemStack getAndUpdateOutput() {
        throw new AssertionError();
    }

    @Unique
    private BlankFillMode ae2easycraft$clientBlankFillMode = BlankFillMode.DISABLED;

    @Unique
    private boolean ae2easycraft$clientAutoExportPattern;

    @Unique
    private boolean ae2easycraft$clientBlankCraftInFlight;

    @Unique
    private boolean ae2easycraft$clientBlankCraftable;

    @Unique
    private boolean ae2easycraft$initialSyncSent;

    @Unique
    private BlankFillMode ae2easycraft$lastBlankFillMode = BlankFillMode.DISABLED;

    @Unique
    private boolean ae2easycraft$lastAutoExportPattern;

    @Unique
    private boolean ae2easycraft$lastBlankCraftInFlight;

    @Unique
    private boolean ae2easycraft$lastBlankCraftable;

    @Unique
    private int ae2easycraft$refillTickCounter;

    protected MixinContainerPatternTerm(InventoryPlayer ip, ITerminalHost monitorable) {
        super(ip, monitorable);
    }

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void ae2easycraft$onConstruct(InventoryPlayer ip, ITerminalHost monitorable, CallbackInfo ci) {
        if (Platform.isServer() && this.patternTerminal instanceof IPatternTerminalSettings) {
            IPatternTerminalSettings settings = (IPatternTerminalSettings) this.patternTerminal;
            if (settings.ae2easycraft$getBlankFillMode()
                .isEnabled()) {
                settings.ae2easycraft$tryRefillBlankPatterns();
            }
        }
    }

    @Inject(method = "encode", at = @At("HEAD"), remap = false)
    private void ae2easycraft$beforeEncode(CallbackInfo ci) {
        if (!Platform.isServer() || !(this.patternTerminal instanceof IPatternTerminalSettings)) {
            return;
        }
        EntityPlayer player = this.getPlayerInv() != null ? this.getPlayerInv().player : null;
        ContainerPatternTerm self = (ContainerPatternTerm) (Object) this;

        // If a previous crafting pattern is waiting in the brief auto-export display window,
        // flush it immediately so rapid back-to-back encoding never overwrites it.
        PatternExportService.flushPendingExport(this.patternTerminal, player, self);

        // If blank pattern slot is empty and Auto-Fill is enabled, pull stored blank patterns
        // before AE2 checks whether patternSlotIN has a blank pattern so encoding succeeds on one click.
        IPatternTerminalSettings settings = (IPatternTerminalSettings) this.patternTerminal;
        if (settings.ae2easycraft$getBlankFillMode()
            .isEnabled() && this.patternSlotIN != null
            && this.patternSlotIN.getStack() == null) {
            settings.ae2easycraft$tryRefillBlankPatterns();
        }
    }

    @Inject(method = "encode", at = @At("TAIL"), remap = false)
    private void ae2easycraft$afterEncode(CallbackInfo ci) {
        if (!Platform.isServer()) {
            return;
        }
        ContainerPatternTerm self = (ContainerPatternTerm) (Object) this;
        EntityPlayer player = this.getPlayerInv() != null ? this.getPlayerInv().player : null;

        // Feature F4: Schedule auto-export after brief visual delay so the pattern visibly appears in the slot
        PatternExportService.scheduleAutoExportEncodedPattern(self, player);

        // Feature F3: Refill blank patterns up to 64 (and autocraft 1 when empty if mode is STORAGE_AND_CRAFT)
        if (this.patternTerminal instanceof IPatternTerminalSettings) {
            IPatternTerminalSettings settings = (IPatternTerminalSettings) this.patternTerminal;
            if (settings.ae2easycraft$getBlankFillMode()
                .isEnabled()) {
                settings.ae2easycraft$tryRefillBlankPatterns();
            }
        }
    }

    @Inject(method = "detectAndSendChanges", at = @At("TAIL"))
    private void ae2easycraft$onDetectAndSendChanges(CallbackInfo ci) {
        if (!Platform.isServer() || !(this.patternTerminal instanceof IPatternTerminalSettings)) {
            return;
        }
        EntityPlayer player = this.getPlayerInv() != null ? this.getPlayerInv().player : null;
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }

        IPatternTerminalSettings settings = (IPatternTerminalSettings) this.patternTerminal;
        BlankFillMode fillMode = settings.ae2easycraft$getBlankFillMode();
        boolean autoExport = settings.ae2easycraft$isAutoExportPattern();

        // Advance pending crafting Future immediately; throttle periodic stock top-ups to once per second
        if (fillMode.isEnabled()) {
            if (fillMode.allowsCrafting() && settings.ae2easycraft$isBlankCraftPending()) {
                settings.ae2easycraft$tryRefillBlankPatterns();
            } else if (++this.ae2easycraft$refillTickCounter >= 20) {
                this.ae2easycraft$refillTickCounter = 0;
                ItemStack blankStack = this.patternSlotIN != null ? this.patternSlotIN.getStack() : null;
                int current = blankStack != null ? blankStack.stackSize : 0;
                if (current < com.ae2easycraft.Config.blankRefillTarget) {
                    settings.ae2easycraft$tryRefillBlankPatterns();
                }
            }
        } else {
            this.ae2easycraft$refillTickCounter = 0;
        }

        boolean inFlight = settings.ae2easycraft$isBlankCraftPending()
            || !settings.ae2easycraft$getBlankCraftingTracker()
                .getRequestedJobs()
                .isEmpty();

        IGridNode node = this.getNetworkNode();
        IGrid grid = node != null ? node.getGrid() : null;
        boolean blankCraftable = grid != null
            && BlankPatternRefillService.isBlankPatternCraftable(grid, player.worldObj);

        if (!this.ae2easycraft$initialSyncSent || fillMode != this.ae2easycraft$lastBlankFillMode
            || autoExport != this.ae2easycraft$lastAutoExportPattern
            || inFlight != this.ae2easycraft$lastBlankCraftInFlight
            || blankCraftable != this.ae2easycraft$lastBlankCraftable) {
            this.ae2easycraft$initialSyncSent = true;
            this.ae2easycraft$lastBlankFillMode = fillMode;
            this.ae2easycraft$lastAutoExportPattern = autoExport;
            this.ae2easycraft$lastBlankCraftInFlight = inFlight;
            this.ae2easycraft$lastBlankCraftable = blankCraftable;

            NetworkHandler.CHANNEL.sendTo(
                new PacketSyncPatternOptions(this.windowId, fillMode, autoExport, inFlight, blankCraftable),
                (EntityPlayerMP) player);
        }
    }

    @Override
    public ItemStack ae2easycraft$updateCraftingOutput() {
        return this.getAndUpdateOutput();
    }

    @Override
    public SlotRestrictedInput ae2easycraft$getPatternSlotIN() {
        return this.patternSlotIN;
    }

    @Override
    public SlotRestrictedInput ae2easycraft$getPatternSlotOUT() {
        return this.patternSlotOUT;
    }

    @Override
    public BlankFillMode ae2easycraft$getBlankFillModeClient() {
        return this.ae2easycraft$clientBlankFillMode != null ? this.ae2easycraft$clientBlankFillMode
            : BlankFillMode.DISABLED;
    }

    @Override
    public boolean ae2easycraft$isAutoExportPatternClient() {
        return this.ae2easycraft$clientAutoExportPattern;
    }

    @Override
    public boolean ae2easycraft$isBlankCraftInFlightClient() {
        return this.ae2easycraft$clientBlankCraftInFlight;
    }

    @Override
    public boolean ae2easycraft$isBlankCraftableClient() {
        return this.ae2easycraft$clientBlankCraftable;
    }

    @Override
    public void ae2easycraft$applySyncedOptions(BlankFillMode blankFillMode, boolean autoExportPattern,
        boolean blankCraftInFlight, boolean blankCraftable) {
        this.ae2easycraft$clientBlankFillMode = blankFillMode != null ? blankFillMode : BlankFillMode.DISABLED;
        this.ae2easycraft$clientAutoExportPattern = autoExportPattern;
        this.ae2easycraft$clientBlankCraftInFlight = blankCraftInFlight;
        this.ae2easycraft$clientBlankCraftable = blankCraftable;
    }
}
