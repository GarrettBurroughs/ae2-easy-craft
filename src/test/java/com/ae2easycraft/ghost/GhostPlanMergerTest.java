package com.ae2easycraft.ghost;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

import com.ae2easycraft.ghost.GhostPlanMerger.CpuSnapshot;
import com.ae2easycraft.ghost.GhostPlanMerger.ItemRequirement;
import com.ae2easycraft.ghost.GhostPlanMerger.JobPlanInput;
import com.ae2easycraft.ghost.GhostPlanMerger.MergedItemLine;
import com.ae2easycraft.ghost.GhostPlanMerger.MergedPlan;

public class GhostPlanMergerTest {

    @Test
    public void detectsSharedResourceContentionAcrossMultipleDistinctJobs() {
        // Each job individually needs 4 iron (both simulate fine individually against 6 iron in storage),
        // but together they require 8 iron -> 2 missing!
        JobPlanInput<String> jobA = new JobPlanInput<>(
            "iron_gear",
            256,
            false,
            Arrays.asList(new ItemRequirement<>("iron_ingot", 4, 0, 0), new ItemRequirement<>("iron_gear", 0, 1, 0)));
        JobPlanInput<String> jobB = new JobPlanInput<>(
            "piston",
            512,
            false,
            Arrays.asList(new ItemRequirement<>("iron_ingot", 4, 0, 0), new ItemRequirement<>("piston", 0, 1, 0)));

        Map<String, Long> storage = new HashMap<>();
        storage.put("iron_ingot", 6L);

        MergedPlan<String> plan = GhostPlanMerger.merge(
            Arrays.asList(jobA, jobB),
            key -> storage.getOrDefault(key, 0L),
            Arrays.asList(new CpuSnapshot("CPU-1", 4096, 1, false), new CpuSnapshot("CPU-2", 4096, 1, false)),
            true);

        assertTrue(plan.hasMissingMaterials());
        assertFalse(plan.canStart());
        assertEquals(768L, plan.getTotalBytes());
        assertEquals(512L, plan.getMaxSingleJobBytes());

        // Missing item should be sorted first
        MergedItemLine<String> first = plan.getLines()
            .get(0);
        assertEquals("iron_ingot", first.getKey());
        assertEquals(6L, first.getAvailable());
        assertEquals(2L, first.getMissing());
    }

    @Test
    public void enablesSequentialQueueWhenOnlyOneFreeCpuExists() {
        JobPlanInput<String> jobA = new JobPlanInput<>(
            "stick",
            128,
            false,
            Collections.singletonList(new ItemRequirement<>("plank", 2, 0, 0)));
        JobPlanInput<String> jobB = new JobPlanInput<>(
            "torch",
            256,
            false,
            Collections.singletonList(new ItemRequirement<>("coal", 1, 0, 0)));

        Map<String, Long> storage = new HashMap<>();
        storage.put("plank", 64L);
        storage.put("coal", 64L);

        CpuSnapshot busyCpu = new CpuSnapshot("Busy", 65536, 4, true);
        CpuSnapshot freeCpu = new CpuSnapshot("SmallFree", 1024, 0, false);

        MergedPlan<String> seqAllowed = GhostPlanMerger.merge(
            Arrays.asList(jobA, jobB),
            key -> storage.getOrDefault(key, 0L),
            Arrays.asList(busyCpu, freeCpu),
            true);
        assertFalse(seqAllowed.canRunParallel());
        assertTrue(seqAllowed.requiresSequentialQueue());
        assertTrue(seqAllowed.hasEnoughCpu());
        assertTrue(seqAllowed.canStart());

        MergedPlan<String> seqDisallowed = GhostPlanMerger.merge(
            Arrays.asList(jobA, jobB),
            key -> storage.getOrDefault(key, 0L),
            Arrays.asList(busyCpu, freeCpu),
            false);
        assertFalse(seqDisallowed.requiresSequentialQueue());
        assertFalse(seqDisallowed.hasEnoughCpu());
        assertFalse(seqDisallowed.canStart());
    }

    @Test
    public void blocksStartWhenLargestJobExceedsEveryFreeCpuCapacity() {
        JobPlanInput<String> bigJob = new JobPlanInput<>(
            "complex_core",
            8192,
            false,
            Collections.singletonList(new ItemRequirement<>("redstone", 4, 0, 0)));

        MergedPlan<String> plan = GhostPlanMerger.merge(
            Collections.singletonList(bigJob),
            key -> 64L,
            Collections.singletonList(new CpuSnapshot("1k", 1024, 0, false)),
            true);

        assertFalse(plan.hasMissingMaterials());
        assertFalse(plan.hasEnoughCpu());
        assertFalse(plan.canStart());
    }
}
