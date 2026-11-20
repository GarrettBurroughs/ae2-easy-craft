package com.ae2easycraft.ghost;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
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

    @Test
    public void nestedRecipeReusingCraftedIntermediateSurplusDoesNotReportMissing() {
        // Reproduces AE2's CraftingTreeNode.getPlan() for nested recipes (e.g., Log -> 4 Planks ->
        // 4 Sticks + Torch/Piston): storage has 0 Planks and 0 Sticks, AE2 sets isSimulation=false,
        // and populates Planks with BOTH stackSize=3 (reused inside virtual tree!) and toCraft=4.
        JobPlanInput<String> nestedJob = new JobPlanInput<>(
            "redstone_repeater",
            512,
            false,
            Arrays.asList(
                new ItemRequirement<>("oak_log", 1, 0, 0),
                new ItemRequirement<>("oak_planks", 3, 4, 0),
                new ItemRequirement<>("stick", 2, 4, 0),
                new ItemRequirement<>("redstone", 3, 0, 0),
                new ItemRequirement<>("stone", 3, 0, 0),
                new ItemRequirement<>("redstone_torch", 2, 2, 0),
                new ItemRequirement<>("redstone_repeater", 0, 1, 0)));

        Map<String, Long> storage = new HashMap<>();
        storage.put("oak_log", 16L);
        storage.put("redstone", 32L);
        storage.put("stone", 32L);
        // Note: 0 oak_planks, 0 stick, 0 redstone_torch in ME storage!

        MergedPlan<String> plan = GhostPlanMerger.merge(
            Collections.singletonList(nestedJob),
            key -> storage.getOrDefault(key, 0L),
            Collections.singletonList(new CpuSnapshot("64k", 65536, 1, false)),
            true);

        assertFalse("Nested job verified by AE2 (!isSimulation) must NOT report missing", plan.hasMissingMaterials());
        assertTrue("Nested job must be startable", plan.canStart());
        for (MergedItemLine<String> line : plan.getLines()) {
            assertEquals("No line should show missing for " + line.getKey(), 0L, line.getMissing());
        }
    }

    @Test
    public void reusableCatalystToolUsedMultipleTimesInOneNestedJobDoesNotReportMissing() {
        // E.g. Engineer's Hammer / Infusion Crystal used 3 times in one nested craft with 1 in storage
        JobPlanInput<String> toolJob = new JobPlanInput<>(
            "steel_plate_block",
            256,
            false,
            Arrays.asList(
                new ItemRequirement<>("engineers_hammer", 3, 0, 0),
                new ItemRequirement<>("steel_ingot", 9, 0, 0),
                new ItemRequirement<>("steel_plate_block", 0, 1, 0)));

        Map<String, Long> storage = new HashMap<>();
        storage.put("engineers_hammer", 1L);
        storage.put("steel_ingot", 32L);

        MergedPlan<String> plan = GhostPlanMerger.merge(
            Collections.singletonList(toolJob),
            key -> storage.getOrDefault(key, 0L),
            Collections.singletonList(new CpuSnapshot("64k", 65536, 1, false)),
            true);

        assertFalse(plan.hasMissingMaterials());
        assertTrue(plan.canStart());
    }

    @Test
    public void singleSimulationJobWithMissingRawMaterialStillReportsMissing() {
        JobPlanInput<String> simJob = new JobPlanInput<>(
            "chest",
            64,
            true,
            Arrays.asList(new ItemRequirement<>("oak_planks", 8, 0, 8), new ItemRequirement<>("chest", 0, 1, 0)));

        MergedPlan<String> plan = GhostPlanMerger.merge(
            Collections.singletonList(simJob),
            key -> 0L,
            Collections.singletonList(new CpuSnapshot("64k", 65536, 1, false)),
            true);

        assertTrue(plan.hasMissingMaterials());
        assertFalse(plan.canStart());
        assertEquals(
            "oak_planks",
            plan.getLines()
                .get(0)
                .getKey());
        assertEquals(
            8L,
            plan.getLines()
                .get(0)
                .getMissing());
    }

    @Test
    public void crossJobContentionOnCraftableIntermediateDoesNotBlockStart() {
        // 1 stick sits in ME storage, and stick is craftable via pattern; 2 jobs each want 1 stick
        JobPlanInput<String> torchJob = new JobPlanInput<>(
            "torch",
            32,
            false,
            Arrays.asList(
                new ItemRequirement<>("stick", 1, 0, 0, true),
                new ItemRequirement<>("coal", 1, 0, 0, false),
                new ItemRequirement<>("torch", 0, 1, 0, true)));
        JobPlanInput<String> redstoneTorchJob = new JobPlanInput<>(
            "redstone_torch",
            32,
            false,
            Arrays.asList(
                new ItemRequirement<>("stick", 1, 0, 0, true),
                new ItemRequirement<>("redstone", 1, 0, 0, false),
                new ItemRequirement<>("redstone_torch", 0, 1, 0, true)));

        Map<String, Long> storage = new HashMap<>();
        storage.put("stick", 1L);
        storage.put("coal", 16L);
        storage.put("redstone", 16L);

        MergedPlan<String> plan = GhostPlanMerger.merge(
            Arrays.asList(torchJob, redstoneTorchJob),
            key -> storage.getOrDefault(key, 0L),
            Arrays.asList(new CpuSnapshot("c1", 1024, 0, false), new CpuSnapshot("c2", 1024, 0, false)),
            true);

        assertFalse("Craftable shared intermediate must not be flagged missing", plan.hasMissingMaterials());
        assertTrue("Start must stay enabled when shared intermediate is craftable", plan.canStart());
        MergedItemLine<String> stickLine = null;
        for (MergedItemLine<String> line : plan.getLines()) {
            if ("stick".equals(line.getKey())) {
                stickLine = line;
                break;
            }
        }
        assertNotNull(stickLine);
        assertEquals(1L, stickLine.getAvailable());
        assertEquals(1L, stickLine.getToCraft());
        assertEquals(0L, stickLine.getMissing());
    }
}
