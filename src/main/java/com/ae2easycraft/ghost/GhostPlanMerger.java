package com.ae2easycraft.ghost;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure multi-job crafting plan combiner for Feature F2's unified confirmation screen.
 * Mirrors AE2's native {@code ContainerCraftConfirm} semantics for single/nested jobs
 * (never flagging virtual intermediate reuse or reusable catalysts as missing when AE2
 * already verified {@code !job.isSimulation()}), while still detecting genuine cross-job
 * raw-material contention across multiple concurrent ghost jobs.
 */
public final class GhostPlanMerger {

    public interface StorageLookup<K> {

        long getAvailableInStorage(K key);
    }

    public static final class ItemRequirement<K> {

        private final K key;
        private final long toExtract;
        private final long toCraft;
        private final long reportedMissing;
        private final boolean craftable;

        public ItemRequirement(K key, long toExtract, long toCraft, long reportedMissing) {
            this(key, toExtract, toCraft, reportedMissing, false);
        }

        public ItemRequirement(K key, long toExtract, long toCraft, long reportedMissing, boolean craftable) {
            this.key = key;
            this.toExtract = Math.max(0L, toExtract);
            this.toCraft = Math.max(0L, toCraft);
            this.reportedMissing = Math.max(0L, reportedMissing);
            this.craftable = craftable;
        }

        public K getKey() {
            return key;
        }

        public long getToExtract() {
            return toExtract;
        }

        public long getToCraft() {
            return toCraft;
        }

        public long getReportedMissing() {
            return reportedMissing;
        }

        public boolean isCraftable() {
            return craftable;
        }
    }

    public static final class JobPlanInput<K> {

        private final K targetKey;
        private final long bytesRequired;
        private final boolean simulationIncomplete;
        private final List<ItemRequirement<K>> requirements;

        public JobPlanInput(K targetKey, long bytesRequired, boolean simulationIncomplete,
            List<ItemRequirement<K>> requirements) {
            this.targetKey = targetKey;
            this.bytesRequired = Math.max(0L, bytesRequired);
            this.simulationIncomplete = simulationIncomplete;
            this.requirements = requirements != null ? requirements : Collections.emptyList();
        }

        public K getTargetKey() {
            return targetKey;
        }

        public long getBytesRequired() {
            return bytesRequired;
        }

        public boolean isSimulationIncomplete() {
            return simulationIncomplete;
        }

        public List<ItemRequirement<K>> getRequirements() {
            return requirements;
        }
    }

    public static final class CpuSnapshot {

        private final String name;
        private final long storageBytes;
        private final int coProcessors;
        private final boolean busy;

        public CpuSnapshot(String name, long storageBytes, int coProcessors, boolean busy) {
            this.name = name != null ? name : "";
            this.storageBytes = Math.max(0L, storageBytes);
            this.coProcessors = Math.max(0, coProcessors);
            this.busy = busy;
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

        public boolean isBusy() {
            return busy;
        }
    }

    public static final class MergedItemLine<K> {

        private final K key;
        private final long available;
        private final long toCraft;
        private final long missing;

        public MergedItemLine(K key, long available, long toCraft, long missing) {
            this.key = key;
            this.available = available;
            this.toCraft = toCraft;
            this.missing = missing;
        }

        public K getKey() {
            return key;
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

    public static final class MergedPlan<K> {

        private final List<MergedItemLine<K>> lines;
        private final long totalBytes;
        private final long maxSingleJobBytes;
        private final int jobCount;
        private final boolean hasMissingMaterials;
        private final boolean canRunParallel;
        private final boolean requiresSequentialQueue;
        private final boolean hasEnoughCpu;
        private final boolean canStart;

        public MergedPlan(List<MergedItemLine<K>> lines, long totalBytes, long maxSingleJobBytes, int jobCount,
            boolean hasMissingMaterials, boolean canRunParallel, boolean requiresSequentialQueue, boolean hasEnoughCpu,
            boolean canStart) {
            this.lines = Collections.unmodifiableList(lines);
            this.totalBytes = totalBytes;
            this.maxSingleJobBytes = maxSingleJobBytes;
            this.jobCount = jobCount;
            this.hasMissingMaterials = hasMissingMaterials;
            this.canRunParallel = canRunParallel;
            this.requiresSequentialQueue = requiresSequentialQueue;
            this.hasEnoughCpu = hasEnoughCpu;
            this.canStart = canStart;
        }

        public List<MergedItemLine<K>> getLines() {
            return lines;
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

        public boolean hasMissingMaterials() {
            return hasMissingMaterials;
        }

        public boolean canRunParallel() {
            return canRunParallel;
        }

        public boolean requiresSequentialQueue() {
            return requiresSequentialQueue;
        }

        public boolean hasEnoughCpu() {
            return hasEnoughCpu;
        }

        public boolean canStart() {
            return canStart;
        }
    }

    private static final class Accumulator {

        long totalExtract;
        long totalCraft;
        long reportedMissing;
        // Tracks pure raw-material extractions across jobs (excluding crafted intermediates
        // where AE2's CraftingTreeNode.used includes virtual surplus from sub-crafts).
        long rawOnlyExtractSum;
        int rawOnlyJobCount;
        boolean anySimulationUsed;
        boolean craftableInNetwork;
    }

    private GhostPlanMerger() {}

    public static <K> MergedPlan<K> merge(List<JobPlanInput<K>> jobs, StorageLookup<K> storageLookup,
        List<CpuSnapshot> cpus, boolean allowSequentialQueue) {
        if (jobs == null || jobs.isEmpty()) {
            return new MergedPlan<>(Collections.emptyList(), 0L, 0L, 0, false, false, false, false, false);
        }

        Map<K, Accumulator> merged = new LinkedHashMap<>();
        Map<K, Long> storageCache = new LinkedHashMap<>();
        long totalBytes = 0L;
        long maxJobBytes = 0L;
        boolean anySimulationFailed = false;
        List<Long> jobBytesList = new ArrayList<>(jobs.size());

        for (JobPlanInput<K> job : jobs) {
            if (job == null) {
                continue;
            }
            totalBytes += job.getBytesRequired();
            if (job.getBytesRequired() > maxJobBytes) {
                maxJobBytes = job.getBytesRequired();
            }
            jobBytesList.add(job.getBytesRequired());
            if (job.isSimulationIncomplete()) {
                anySimulationFailed = true;
            }

            for (ItemRequirement<K> req : job.getRequirements()) {
                if (req == null || req.getKey() == null) {
                    continue;
                }
                K key = req.getKey();
                long inStorage = lookupStorage(key, storageLookup, storageCache);

                Accumulator acc = merged.get(key);
                if (acc == null) {
                    acc = new Accumulator();
                    merged.put(key, acc);
                }

                acc.totalExtract += req.getToExtract();
                acc.totalCraft += req.getToCraft();
                acc.reportedMissing += req.getReportedMissing();
                if (req.isCraftable()) {
                    acc.craftableInNetwork = true;
                }

                if (job.isSimulationIncomplete()) {
                    acc.anySimulationUsed = true;
                    // For a failed simulation job, compute per-job shortage directly against storage
                    // (matching AE2's ContainerCraftConfirm) if not already provided in reportedMissing.
                    if (req.getReportedMissing() <= 0L && req.getToExtract() > inStorage && req.getToCraft() == 0L) {
                        acc.reportedMissing += (req.getToExtract() - inStorage);
                    }
                } else if (req.getToCraft() == 0L && req.getToExtract() > 0L) {
                    // For a valid (!isSimulation) job, AE2 already proved this single job fits in storage.
                    // Clamp single-job demand to inStorage so reusable catalysts/tools used multiple times
                    // inside one nested job never falsely exceed real storage.
                    acc.rawOnlyExtractSum += Math.min(req.getToExtract(), inStorage);
                    acc.rawOnlyJobCount++;
                }
            }
        }

        List<MergedItemLine<K>> lines = new ArrayList<>(merged.size());
        boolean hasMissing = anySimulationFailed;

        for (Map.Entry<K, Accumulator> entry : merged.entrySet()) {
            K key = entry.getKey();
            Accumulator acc = entry.getValue();
            long inStorage = lookupStorage(key, storageLookup, storageCache);

            long missing = acc.reportedMissing;
            long toCraft = acc.totalCraft;
            // Only check cross-job raw-material contention when 2+ separate jobs demand the same
            // uncrafted item from ME storage. Never flag crafted intermediates (totalCraft > 0)
            // because AE2's CraftingTreeNode.used counts virtual surplus reused inside nested trees.
            if (acc.totalCraft == 0L && acc.rawOnlyJobCount > 1) {
                long contentionShortage = Math.max(0L, acc.rawOnlyExtractSum - inStorage);
                if (contentionShortage > 0L) {
                    if (acc.craftableInNetwork) {
                        // Two jobs each planned to use the same leftover craftable stock in storage;
                        // when executed, the second job will automatically recalculate and craft more.
                        toCraft += contentionShortage;
                    } else {
                        missing = Math.max(missing, contentionShortage);
                    }
                }
            } else if (acc.anySimulationUsed && acc.totalCraft > 0L && missing == 0L && acc.totalExtract > inStorage) {
                // If an incomplete simulation also tried to extract an item beyond storage, surface it
                // only when simulation failed.
                long simShortage = Math.max(0L, acc.totalExtract - inStorage);
                missing = Math.max(missing, simShortage);
            }

            long available = Math.min(acc.totalExtract, inStorage);

            if (missing > 0L) {
                hasMissing = true;
            }
            lines.add(new MergedItemLine<>(key, available, toCraft, missing));
        }

        // Sort lines with missing items first so shortages immediately stand out in confirmation GUI
        Collections.sort(lines, new Comparator<MergedItemLine<K>>() {

            @Override
            public int compare(MergedItemLine<K> a, MergedItemLine<K> b) {
                boolean aMiss = a.getMissing() > 0L;
                boolean bMiss = b.getMissing() > 0L;
                if (aMiss != bMiss) {
                    return aMiss ? -1 : 1;
                }
                boolean aCraft = a.getToCraft() > 0L;
                boolean bCraft = b.getToCraft() > 0L;
                if (aCraft != bCraft) {
                    return aCraft ? -1 : 1;
                }
                return Long.compare(
                    b.getMissing() + b.getToCraft() + b.getAvailable(),
                    a.getMissing() + a.getToCraft() + a.getAvailable());
            }
        });

        List<Long> freeCpuBytes = new ArrayList<>();
        if (cpus != null) {
            for (CpuSnapshot cpu : cpus) {
                if (cpu != null && !cpu.isBusy()) {
                    freeCpuBytes.add(cpu.getStorageBytes());
                }
            }
        }

        boolean canRunParallel = canAssignParallel(jobBytesList, freeCpuBytes);
        boolean anySingleCpuFitsAllSequentially = hasCpuFittingBytes(freeCpuBytes, maxJobBytes);
        boolean requiresSequential = !canRunParallel && jobBytesList.size() > 1
            && allowSequentialQueue
            && anySingleCpuFitsAllSequentially;
        boolean hasEnoughCpu = canRunParallel || requiresSequential;
        boolean canStart = !hasMissing && hasEnoughCpu && !jobBytesList.isEmpty();

        return new MergedPlan<>(
            lines,
            totalBytes,
            maxJobBytes,
            jobBytesList.size(),
            hasMissing,
            canRunParallel,
            requiresSequential,
            hasEnoughCpu,
            canStart);
    }

    private static <K> long lookupStorage(K key, StorageLookup<K> storageLookup, Map<K, Long> cache) {
        Long cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        long val = storageLookup != null ? Math.max(0L, storageLookup.getAvailableInStorage(key)) : 0L;
        cache.put(key, val);
        return val;
    }

    private static boolean canAssignParallel(List<Long> jobBytes, List<Long> freeCpuBytes) {
        if (jobBytes.isEmpty() || freeCpuBytes.size() < jobBytes.size()) {
            return false;
        }
        List<Long> sortedJobs = new ArrayList<>(jobBytes);
        List<Long> sortedCpus = new ArrayList<>(freeCpuBytes);
        Collections.sort(sortedJobs, Collections.reverseOrder());
        Collections.sort(sortedCpus, Collections.reverseOrder());

        for (int i = 0; i < sortedJobs.size(); i++) {
            if (sortedCpus.get(i) < sortedJobs.get(i)) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasCpuFittingBytes(List<Long> freeCpuBytes, long requiredBytes) {
        for (Long cpuBytes : freeCpuBytes) {
            if (cpuBytes >= requiredBytes) {
                return true;
            }
        }
        return false;
    }
}
