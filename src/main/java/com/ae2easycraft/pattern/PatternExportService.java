package com.ae2easycraft.pattern;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.ae2easycraft.Config;
import com.ae2easycraft.bridge.IPatternTerminalSettings;

import appeng.api.config.Settings;
import appeng.api.config.YesNo;
import appeng.api.implementations.ICraftingPatternItem;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.storage.data.IAEItemStack;
import appeng.container.implementations.ContainerPatternTerm;
import appeng.helpers.DualityInterface;
import appeng.helpers.IInterfaceHost;
import appeng.parts.misc.PartInterface;
import appeng.parts.reporting.PartPatternTerminal;
import appeng.tile.crafting.TileMolecularAssembler;
import appeng.tile.inventory.AppEngInternalInventory;
import appeng.tile.misc.TileInterface;

/**
 * Server-side service for Feature F4: automatically exports newly encoded crafting patterns
 * into an active ME Interface adjacent to a Molecular Assembler on the same ME network,
 * with a configurable brief visual delay so the encoded pattern visibly appears in the slot.
 */
public final class PatternExportService {

    private static final int ENCODED_SLOT_INDEX = 1;

    private static final class PendingExport {

        int ticksRemaining;
        final WeakReference<EntityPlayer> playerRef;
        final WeakReference<ContainerPatternTerm> containerRef;

        PendingExport(int ticksRemaining, EntityPlayer player, ContainerPatternTerm container) {
            this.ticksRemaining = ticksRemaining;
            this.playerRef = new WeakReference<>(player);
            this.containerRef = new WeakReference<>(container);
        }
    }

    private static final Map<PartPatternTerminal, PendingExport> PENDING_EXPORTS = new WeakHashMap<>();

    private PatternExportService() {}

    /**
     * Schedules an auto-export after {@link Config#exportDelayTicks} (or runs immediately if delay is 0)
     * so the player visibly sees the encoded pattern in the output slot before it moves to an interface.
     */
    public static void scheduleAutoExportEncodedPattern(ContainerPatternTerm container, EntityPlayer player) {
        if (container == null || player == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        PartPatternTerminal terminal = container.getPatternTerminal();
        if (!(terminal instanceof IPatternTerminalSettings)
            || !((IPatternTerminalSettings) terminal).ae2easycraft$isAutoExportPattern()) {
            return;
        }

        // Only schedule if slot 1 actually holds a valid crafting pattern (never processing patterns)
        AppEngInternalInventory termPatterns = ((IPatternTerminalSettings) terminal).ae2easycraft$getPatternInventory();
        if (termPatterns == null) {
            return;
        }
        ItemStack encoded = termPatterns.getStackInSlot(ENCODED_SLOT_INDEX);
        if (!isCraftablePattern(encoded, player.worldObj)) {
            return;
        }

        int delay = Math.max(0, Config.exportDelayTicks);
        if (delay == 0) {
            PENDING_EXPORTS.remove(terminal);
            exportFromTerminal(terminal, player, container);
        } else {
            PENDING_EXPORTS.put(terminal, new PendingExport(delay, player, container));
        }
    }

    /**
     * Immediately flushes any pending delayed export for this terminal (called right before encoding
     * a new pattern so rapid back-to-back encodes never overwrite a waiting pattern).
     */
    public static void flushPendingExport(PartPatternTerminal terminal, EntityPlayer fallbackPlayer,
        ContainerPatternTerm fallbackContainer) {
        if (terminal == null) {
            return;
        }
        PendingExport pending = PENDING_EXPORTS.remove(terminal);
        if (pending != null) {
            EntityPlayer player = pending.playerRef.get();
            if (player == null) {
                player = fallbackPlayer;
            }
            ContainerPatternTerm container = pending.containerRef.get();
            if (container == null) {
                container = fallbackContainer;
            }
            exportFromTerminal(terminal, player, container);
        }
    }

    public static void onServerTick() {
        if (PENDING_EXPORTS.isEmpty()) {
            return;
        }
        List<PartPatternTerminal> snapshot = new ArrayList<>(PENDING_EXPORTS.keySet());
        for (PartPatternTerminal terminal : snapshot) {
            PendingExport pending = PENDING_EXPORTS.get(terminal);
            if (pending == null) {
                continue;
            }
            if (terminal == null || terminal.getTile() == null
                || terminal.getTile()
                    .isInvalid()) {
                PENDING_EXPORTS.remove(terminal);
                continue;
            }
            pending.ticksRemaining--;
            if (pending.ticksRemaining <= 0) {
                PENDING_EXPORTS.remove(terminal);
                exportFromTerminal(terminal, pending.playerRef.get(), pending.containerRef.get());
            }
        }
    }

    public static void clearAll() {
        PENDING_EXPORTS.clear();
    }

    public static void tryAutoExportEncodedPattern(ContainerPatternTerm container, EntityPlayer player) {
        if (container == null || player == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        exportFromTerminal(container.getPatternTerminal(), player, container);
    }

    private static void exportFromTerminal(PartPatternTerminal terminal, EntityPlayer player,
        ContainerPatternTerm container) {
        if (!(terminal instanceof IPatternTerminalSettings)
            || !((IPatternTerminalSettings) terminal).ae2easycraft$isAutoExportPattern()) {
            return;
        }
        TileEntity hostTile = terminal.getTile();
        if (hostTile == null || hostTile.getWorldObj() == null || hostTile.getWorldObj().isRemote) {
            return;
        }
        World world = hostTile.getWorldObj();

        AppEngInternalInventory termPatterns = ((IPatternTerminalSettings) terminal).ae2easycraft$getPatternInventory();
        if (termPatterns == null) {
            return;
        }
        ItemStack encoded = termPatterns.getStackInSlot(ENCODED_SLOT_INDEX);
        if (!isCraftablePattern(encoded, world)) {
            return;
        }

        ICraftingPatternDetails details = ((ICraftingPatternItem) encoded.getItem()).getPatternForItem(encoded, world);
        if (details == null || !details.isCraftable()) {
            return;
        }

        IGridNode termNode = terminal.getGridNode();
        if (termNode == null || !termNode.isActive()) {
            return;
        }
        IGrid grid = termNode.getGrid();
        if (grid == null) {
            return;
        }

        // Duplicate crafting recipe check
        ICraftingGrid craftingGrid = grid.getCache(ICraftingGrid.class);
        if (craftingGrid != null && Config.exportDuplicatePolicy != Config.DuplicatePolicy.ALLOW) {
            IAEItemStack[] outputs = details.getCondensedOutputs();
            if (outputs != null && outputs.length > 0 && outputs[0] != null) {
                Collection<?> existing = craftingGrid.getCraftingFor(outputs[0], null, 0, world);
                if (existing != null && !existing.isEmpty()) {
                    String displayName = outputs[0].getItemStack()
                        .getDisplayName();
                    if (Config.exportDuplicatePolicy == Config.DuplicatePolicy.BLOCK) {
                        notifyPlayer(player, "chat.ae2easycraft.export.duplicate_blocked", displayName);
                        return;
                    }
                    notifyPlayer(player, "chat.ae2easycraft.export.duplicate_warn", displayName);
                }
            }
        }

        List<InterfaceSelector.InterfaceCandidate<DualityInterface>> candidates = collectCandidates(grid);
        InterfaceSelector.InterfaceCandidate<DualityInterface> best = InterfaceSelector
            .selectBest(candidates, Config.exportStrategy, Config.skipHiddenInterfaces);

        if (best == null) {
            notifyPlayer(player, "chat.ae2easycraft.export.no_interface");
            return;
        }

        DualityInterface targetDuality = best.getHandle();
        IInventory patternInv = targetDuality.getPatterns();
        int targetSlot = best.getFirstEmptySlot();
        if (patternInv == null || targetSlot < 0 || patternInv.getStackInSlot(targetSlot) != null) {
            notifyPlayer(player, "chat.ae2easycraft.export.no_interface");
            return;
        }

        ItemStack toInsert = encoded.copy();
        toInsert.stackSize = 1;
        // AppEngInternalInventory.setInventorySlotContents triggers DualityInterface.onChangeInventory ->
        // updateCraftingList() -> MENetworkCraftingPatternChange automatically.
        patternInv.setInventorySlotContents(targetSlot, toInsert);
        patternInv.markDirty();
        targetDuality.saveChanges();

        if (encoded.stackSize <= 1) {
            termPatterns.setInventorySlotContents(ENCODED_SLOT_INDEX, null);
        } else {
            encoded.stackSize--;
            termPatterns.setInventorySlotContents(ENCODED_SLOT_INDEX, encoded);
        }
        termPatterns.markDirty();
        if (terminal.getHost() != null) {
            terminal.getHost()
                .markForSave();
        }
        if (container != null && player != null && player.openContainer == container) {
            container.detectAndSendChanges();
        }
    }

    private static boolean isCraftablePattern(ItemStack stack, World world) {
        if (stack == null || stack.stackSize <= 0 || !(stack.getItem() instanceof ICraftingPatternItem)) {
            return false;
        }
        ICraftingPatternDetails details = ((ICraftingPatternItem) stack.getItem()).getPatternForItem(stack, world);
        return details != null && details.isCraftable();
    }

    private static void notifyPlayer(EntityPlayer player, String key, Object... args) {
        if (player != null) {
            player.addChatMessage(new ChatComponentTranslation(key, args));
        }
    }

    private static List<InterfaceSelector.InterfaceCandidate<DualityInterface>> collectCandidates(IGrid grid) {
        List<InterfaceSelector.InterfaceCandidate<DualityInterface>> candidates = new ArrayList<>();
        int order = 0;

        order = appendMachines(grid, TileInterface.class, candidates, order);
        appendMachines(grid, PartInterface.class, candidates, order);
        return candidates;
    }

    private static int appendMachines(IGrid grid, Class<? extends appeng.api.networking.IGridHost> machineClass,
        List<InterfaceSelector.InterfaceCandidate<DualityInterface>> out, int startOrder) {
        int order = startOrder;
        for (IGridNode node : grid.getMachines(machineClass)) {
            if (node == null) {
                continue;
            }
            Object machine = node.getMachine();
            if (!(machine instanceof IInterfaceHost)) {
                continue;
            }
            IInterfaceHost host = (IInterfaceHost) machine;
            DualityInterface duality = host.getInterfaceDuality();
            TileEntity te = host.getTileEntity();
            if (duality == null || te == null || te.getWorldObj() == null) {
                continue;
            }

            int adjacentAssemblers = countAdjacentAssemblers(te, host.getTargets());
            boolean hidden = duality.getConfigManager() != null && duality.getConfigManager()
                .getSetting(Settings.INTERFACE_TERMINAL) == YesNo.NO;

            IInventory patterns = duality.getPatterns();
            int totalSlots = patterns != null ? patterns.getSizeInventory() : 0;
            int usedSlots = 0;
            int firstEmpty = -1;
            for (int i = 0; i < totalSlots; i++) {
                if (patterns.getStackInSlot(i) != null) {
                    usedSlots++;
                } else if (firstEmpty < 0) {
                    firstEmpty = i;
                }
            }

            out.add(
                new InterfaceSelector.InterfaceCandidate<>(
                    duality,
                    node.isActive(),
                    hidden,
                    adjacentAssemblers,
                    usedSlots,
                    totalSlots,
                    firstEmpty,
                    order++));
        }
        return order;
    }

    private static int countAdjacentAssemblers(TileEntity interfaceTile, EnumSet<ForgeDirection> targets) {
        if (interfaceTile == null || targets == null || targets.isEmpty()) {
            return 0;
        }
        World world = interfaceTile.getWorldObj();
        if (world == null) {
            return 0;
        }
        int count = 0;
        for (ForgeDirection dir : targets) {
            if (dir == null || dir == ForgeDirection.UNKNOWN) {
                continue;
            }
            int x = interfaceTile.xCoord + dir.offsetX;
            int y = interfaceTile.yCoord + dir.offsetY;
            int z = interfaceTile.zCoord + dir.offsetZ;
            if (!world.blockExists(x, y, z)) {
                continue;
            }
            TileEntity neighbor = world.getTileEntity(x, y, z);
            if (neighbor instanceof TileMolecularAssembler) {
                count++;
            }
        }
        return count;
    }
}
