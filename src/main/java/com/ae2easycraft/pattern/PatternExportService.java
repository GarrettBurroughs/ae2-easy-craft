package com.ae2easycraft.pattern;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.ae2easycraft.Config;
import com.ae2easycraft.bridge.IPatternTerminalContainer;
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
import appeng.container.slot.SlotRestrictedInput;
import appeng.helpers.DualityInterface;
import appeng.helpers.IInterfaceHost;
import appeng.parts.misc.PartInterface;
import appeng.parts.reporting.PartPatternTerminal;
import appeng.tile.crafting.TileMolecularAssembler;
import appeng.tile.misc.TileInterface;

/**
 * Server-side service for Feature F4: automatically exports newly encoded crafting patterns
 * into an active ME Interface adjacent to a Molecular Assembler on the same ME network.
 */
public final class PatternExportService {

    private PatternExportService() {}

    public static void tryAutoExportEncodedPattern(ContainerPatternTerm container, EntityPlayer player) {
        if (container == null || player == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }

        PartPatternTerminal terminal = container.getPatternTerminal();
        if (!(terminal instanceof IPatternTerminalSettings)
            || !((IPatternTerminalSettings) terminal).ae2easycraft$isAutoExportPattern()) {
            return;
        }
        if (!(container instanceof IPatternTerminalContainer)) {
            return;
        }

        SlotRestrictedInput outSlot = ((IPatternTerminalContainer) container).ae2easycraft$getPatternSlotOUT();
        if (outSlot == null) {
            return;
        }
        ItemStack encoded = outSlot.getStack();
        if (encoded == null || encoded.stackSize <= 0 || !(encoded.getItem() instanceof ICraftingPatternItem)) {
            return;
        }

        World world = player.worldObj;
        ICraftingPatternDetails details = ((ICraftingPatternItem) encoded.getItem()).getPatternForItem(encoded, world);
        // Never export processing patterns to Molecular Assemblers
        if (details == null || !details.isCraftable()) {
            return;
        }

        IGridNode termNode = container.getNetworkNode();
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
                        player.addChatMessage(
                            new ChatComponentTranslation("chat.ae2easycraft.export.duplicate_blocked", displayName));
                        return;
                    }
                    player.addChatMessage(
                        new ChatComponentTranslation("chat.ae2easycraft.export.duplicate_warn", displayName));
                }
            }
        }

        List<InterfaceSelector.InterfaceCandidate<DualityInterface>> candidates = collectCandidates(grid);
        InterfaceSelector.InterfaceCandidate<DualityInterface> best = InterfaceSelector
            .selectBest(candidates, Config.exportStrategy, Config.skipHiddenInterfaces);

        if (best == null) {
            player.addChatMessage(new ChatComponentTranslation("chat.ae2easycraft.export.no_interface"));
            return;
        }

        DualityInterface targetDuality = best.getHandle();
        IInventory patternInv = targetDuality.getPatterns();
        int targetSlot = best.getFirstEmptySlot();
        if (patternInv == null || targetSlot < 0 || patternInv.getStackInSlot(targetSlot) != null) {
            player.addChatMessage(new ChatComponentTranslation("chat.ae2easycraft.export.no_interface"));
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
            outSlot.putStack(null);
        } else {
            encoded.stackSize--;
            outSlot.onSlotChanged();
        }
        container.detectAndSendChanges();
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
