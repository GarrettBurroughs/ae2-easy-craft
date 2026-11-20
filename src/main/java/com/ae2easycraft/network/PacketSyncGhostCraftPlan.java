package com.ae2easycraft.network;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;

import com.ae2easycraft.AE2EasyCraftMod;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * S2C packet carrying the combined multi-item crafting plan and available CPUs
 * to open {@code GuiGhostCraftConfirm} on the client.
 * Uses GZIP compression + safe entry bounding so deep nested PO2 recipes never
 * exceed Minecraft 1.7.10's 32 KB custom payload packet size limit.
 */
public class PacketSyncGhostCraftPlan implements IMessage {

    private static final int MAX_COMPRESSED_BYTES = 28000;
    private static final int MAX_CPUS = 128;
    private static final int MAX_ENTRIES = 512;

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
        int compressedLen = buf.readInt();
        if (compressedLen <= 0 || compressedLen > 65536) {
            return;
        }
        byte[] compressed = new byte[compressedLen];
        buf.readBytes(compressed);

        try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(compressed)))) {
            this.windowId = in.readInt();
            byte flags = in.readByte();
            this.canStart = (flags & 1) != 0;
            this.requiresSequential = (flags & 2) != 0;
            this.hasMissingMaterials = (flags & 4) != 0;
            this.hasEnoughCpu = (flags & 8) != 0;
            this.totalBytes = in.readLong();
            this.maxSingleJobBytes = in.readLong();
            this.jobCount = in.readInt();

            int cpuCount = Math.min(MAX_CPUS, Math.max(0, in.readInt()));
            this.cpus = new ArrayList<>(cpuCount);
            for (int i = 0; i < cpuCount; i++) {
                String name = in.readUTF();
                long bytes = in.readLong();
                int coProcs = in.readInt();
                this.cpus.add(new CpuOption(name, bytes, coProcs));
            }

            int entryCount = Math.min(MAX_ENTRIES, Math.max(0, in.readInt()));
            this.entries = new ArrayList<>(entryCount);
            for (int i = 0; i < entryCount; i++) {
                ItemStack stack = readItemStack(in);
                long available = in.readLong();
                long toCraft = in.readLong();
                long missing = in.readLong();
                this.entries.add(new PlanEntry(stack, available, toCraft, missing));
            }
        } catch (IOException e) {
            AE2EasyCraftMod.LOG.error("Failed to decode compressed PacketSyncGhostCraftPlan", e);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        int entryLimit = Math.min(MAX_ENTRIES, this.entries.size());
        byte[] compressed = serializeCompressed(entryLimit);

        // If an extraordinarily deep recipe still approaches the 32 KB MC 1.7.10 payload cap,
        // progressively trim the lowest-priority tail entries (missing items are already sorted first).
        while (compressed.length > MAX_COMPRESSED_BYTES && entryLimit > 16) {
            entryLimit = entryLimit / 2;
            compressed = serializeCompressed(entryLimit);
        }

        buf.writeInt(compressed.length);
        buf.writeBytes(compressed);
    }

    private byte[] serializeCompressed(int entryLimit) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(1024);
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(baos))) {
            out.writeInt(this.windowId);
            int flags = 0;
            if (this.canStart) flags |= 1;
            if (this.requiresSequential) flags |= 2;
            if (this.hasMissingMaterials) flags |= 4;
            if (this.hasEnoughCpu) flags |= 8;
            out.writeByte(flags);
            out.writeLong(this.totalBytes);
            out.writeLong(this.maxSingleJobBytes);
            out.writeInt(this.jobCount);

            int cpuLimit = Math.min(MAX_CPUS, this.cpus.size());
            out.writeInt(cpuLimit);
            for (int i = 0; i < cpuLimit; i++) {
                CpuOption cpu = this.cpus.get(i);
                out.writeUTF(cpu.getName());
                out.writeLong(cpu.getStorageBytes());
                out.writeInt(cpu.getCoProcessors());
            }

            out.writeInt(entryLimit);
            for (int i = 0; i < entryLimit; i++) {
                PlanEntry entry = this.entries.get(i);
                writeItemStack(out, entry.getStack());
                out.writeLong(entry.getAvailable());
                out.writeLong(entry.getToCraft());
                out.writeLong(entry.getMissing());
            }
        } catch (IOException e) {
            AE2EasyCraftMod.LOG.error("Failed to compress PacketSyncGhostCraftPlan", e);
        }
        return baos.toByteArray();
    }

    private static void writeItemStack(DataOutputStream out, ItemStack stack) throws IOException {
        if (stack == null) {
            out.writeBoolean(false);
            return;
        }
        out.writeBoolean(true);
        NBTTagCompound tag = new NBTTagCompound();
        stack.writeToNBT(tag);
        CompressedStreamTools.write(tag, out);
    }

    private static ItemStack readItemStack(DataInputStream in) throws IOException {
        if (!in.readBoolean()) {
            return null;
        }
        NBTTagCompound tag = CompressedStreamTools.read(in);
        return tag != null ? ItemStack.loadItemStackFromNBT(tag) : null;
    }

    public static class Handler implements IMessageHandler<PacketSyncGhostCraftPlan, IMessage> {

        @Override
        public IMessage onMessage(PacketSyncGhostCraftPlan message, MessageContext ctx) {
            AE2EasyCraftMod.proxy.handleSyncGhostCraftPlan(message);
            return null;
        }
    }
}
