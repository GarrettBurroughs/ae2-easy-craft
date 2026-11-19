package com.ae2easycraft.network;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;

import com.ae2easycraft.AE2EasyCraftMod;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * S2C packet carrying the combined multi-item crafting plan and available CPUs
 * to open {@code GuiGhostCraftConfirm} on the client.
 */
public class PacketSyncGhostCraftPlan implements IMessage {

    public static final class CpuOption {

        private final String name;
        private final long storageBytes;
        private final int coProcessors;

        public CpuOption(String name, long storageBytes, int coProcessors) {
            this.name = name != null ? name : "";
            this.storageBytes = storageBytes;
            this.coProcessors = coProcessors;
        }

        public String getName() {
            return name;
        }

        public long getStorageBytes() {
            return storageBytes;
        }

        public int getCoProcessors() {
            return coProcessors;
        }
    }

    public static final class PlanEntry {

        private final ItemStack stack;
        private final long available;
        private final long toCraft;
        private final long missing;

        public PlanEntry(ItemStack stack, long available, long toCraft, long missing) {
            this.stack = stack;
            this.available = available;
            this.toCraft = toCraft;
            this.missing = missing;
        }

        public ItemStack getStack() {
            return stack;
        }

        public long getAvailable() {
            return available;
        }

        public long getToCraft() {
            return toCraft;
        }

        public long getMissing() {
            return missing;
        }
    }

    private int windowId;
    private boolean canStart;
    private boolean requiresSequential;
    private boolean hasMissingMaterials;
    private boolean hasEnoughCpu;
    private long totalBytes;
    private long maxSingleJobBytes;
    private int jobCount;
    private List<CpuOption> cpus = new ArrayList<>();
    private List<PlanEntry> entries = new ArrayList<>();

    public PacketSyncGhostCraftPlan() {}

    public PacketSyncGhostCraftPlan(int windowId, boolean canStart, boolean requiresSequential,
        boolean hasMissingMaterials, boolean hasEnoughCpu, long totalBytes, long maxSingleJobBytes, int jobCount,
        List<CpuOption> cpus, List<PlanEntry> entries) {
        this.windowId = windowId;
        this.canStart = canStart;
        this.requiresSequential = requiresSequential;
        this.hasMissingMaterials = hasMissingMaterials;
        this.hasEnoughCpu = hasEnoughCpu;
        this.totalBytes = totalBytes;
        this.maxSingleJobBytes = maxSingleJobBytes;
        this.jobCount = jobCount;
        this.cpus = cpus != null ? new ArrayList<>(cpus) : new ArrayList<>();
        this.entries = entries != null ? new ArrayList<>(entries) : new ArrayList<>();
    }

    public int getWindowId() {
        return windowId;
    }

    public boolean canStart() {
        return canStart;
    }

    public boolean requiresSequential() {
        return requiresSequential;
    }

    public boolean hasMissingMaterials() {
        return hasMissingMaterials;
    }

    public boolean hasEnoughCpu() {
        return hasEnoughCpu;
    }

    public long getTotalBytes() {
        return totalBytes;
    }

    public long getMaxSingleJobBytes() {
        return maxSingleJobBytes;
    }

    public int getJobCount() {
        return jobCount;
    }

    public List<CpuOption> getCpus() {
        return Collections.unmodifiableList(cpus);
    }

    public List<PlanEntry> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.windowId = buf.readInt();
        byte flags = buf.readByte();
        this.canStart = (flags & 1) != 0;
        this.requiresSequential = (flags & 2) != 0;
        this.hasMissingMaterials = (flags & 4) != 0;
        this.hasEnoughCpu = (flags & 8) != 0;
        this.totalBytes = buf.readLong();
        this.maxSingleJobBytes = buf.readLong();
        this.jobCount = buf.readInt();

        int cpuCount = buf.readInt();
        this.cpus = new ArrayList<>(Math.max(0, cpuCount));
        for (int i = 0; i < cpuCount; i++) {
            String name = ByteBufUtils.readUTF8String(buf);
            long bytes = buf.readLong();
            int coProcs = buf.readInt();
            this.cpus.add(new CpuOption(name, bytes, coProcs));
        }

        int entryCount = buf.readInt();
        this.entries = new ArrayList<>(Math.max(0, entryCount));
        for (int i = 0; i < entryCount; i++) {
            ItemStack stack = ByteBufUtils.readItemStack(buf);
            long available = buf.readLong();
            long toCraft = buf.readLong();
            long missing = buf.readLong();
            this.entries.add(new PlanEntry(stack, available, toCraft, missing));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.windowId);
        int flags = 0;
        if (this.canStart) flags |= 1;
        if (this.requiresSequential) flags |= 2;
        if (this.hasMissingMaterials) flags |= 4;
        if (this.hasEnoughCpu) flags |= 8;
        buf.writeByte(flags);
        buf.writeLong(this.totalBytes);
        buf.writeLong(this.maxSingleJobBytes);
        buf.writeInt(this.jobCount);

        buf.writeInt(this.cpus.size());
        for (CpuOption cpu : this.cpus) {
            ByteBufUtils.writeUTF8String(buf, cpu.getName());
            buf.writeLong(cpu.getStorageBytes());
            buf.writeInt(cpu.getCoProcessors());
        }

        buf.writeInt(this.entries.size());
        for (PlanEntry entry : this.entries) {
            ByteBufUtils.writeItemStack(buf, entry.getStack());
            buf.writeLong(entry.getAvailable());
            buf.writeLong(entry.getToCraft());
            buf.writeLong(entry.getMissing());
        }
    }

    public static class Handler implements IMessageHandler<PacketSyncGhostCraftPlan, IMessage> {

        @Override
        public IMessage onMessage(PacketSyncGhostCraftPlan message, MessageContext ctx) {
            AE2EasyCraftMod.proxy.handleSyncGhostCraftPlan(message);
            return null;
        }
    }
}
