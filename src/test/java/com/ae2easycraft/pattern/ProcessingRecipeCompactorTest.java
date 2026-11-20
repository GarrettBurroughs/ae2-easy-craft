package com.ae2easycraft.pattern;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import com.ae2easycraft.pattern.ProcessingRecipeCompactor.CompactedRecipe;
import com.ae2easycraft.pattern.ProcessingRecipeCompactor.RawIngredient;
import com.ae2easycraft.pattern.ProcessingRecipeCompactor.ResolvedSlot;

public class ProcessingRecipeCompactorTest {

    @Test
    public void preservesExactInductionSmelterCountsAndOutputs() {
        // Example: Induction Smelter 4x Sand + 1x Iron Ore -> 2x Iron Ingot
        List<RawIngredient<String>> inputs = Arrays.asList(
            new RawIngredient<>(Arrays.asList("sand", "red_sand"), 4),
            new RawIngredient<>(Collections.singletonList("iron_ore"), 1));
        List<ResolvedSlot<String>> outputs = Collections.singletonList(new ResolvedSlot<>("iron_ingot", 2));

        CompactedRecipe<String> compacted = ProcessingRecipeCompactor
            .compact(inputs, outputs, list -> list.get(0), String::equals, s -> 64, true, 9, 3);

        assertEquals(
            2,
            compacted.getInputs()
                .size());
        assertEquals(
            "sand",
            compacted.getInputs()
                .get(0)
                .getItem());
        assertEquals(
            4,
            compacted.getInputs()
                .get(0)
                .getCount());
        assertEquals(
            "iron_ore",
            compacted.getInputs()
                .get(1)
                .getItem());
        assertEquals(
            1,
            compacted.getInputs()
                .get(1)
                .getCount());

        assertEquals(
            1,
            compacted.getOutputs()
                .size());
        assertEquals(
            "iron_ingot",
            compacted.getOutputs()
                .get(0)
                .getItem());
        assertEquals(
            2,
            compacted.getOutputs()
                .get(0)
                .getCount());
    }

    @Test
    public void mergesIdenticalInputsAfterOreDictResolution() {
        // Two separate OreDict slots that both resolve to "tf_copper" should merge into 1 stacked slot (count = 3)
        Map<String, String> preferred = new HashMap<>();
        preferred.put("ic2_copper", "tf_copper");
        preferred.put("tf_copper", "tf_copper");

        List<RawIngredient<String>> inputs = Arrays.asList(
            new RawIngredient<>(Arrays.asList("ic2_copper", "tf_copper"), 1),
            new RawIngredient<>(Collections.singletonList("redstone"), 4),
            new RawIngredient<>(Arrays.asList("tf_copper", "ic2_copper"), 2));
        List<ResolvedSlot<String>> outputs = Collections.singletonList(new ResolvedSlot<>("signalum_blend", 4));

        CompactedRecipe<String> compacted = ProcessingRecipeCompactor.compact(
            inputs,
            outputs,
            list -> preferred.getOrDefault(list.get(0), list.get(0)),
            String::equals,
            s -> 64,
            true,
            9,
            3);

        assertEquals(
            2,
            compacted.getInputs()
                .size());
        assertEquals(
            "tf_copper",
            compacted.getInputs()
                .get(0)
                .getItem());
        assertEquals(
            3,
            compacted.getInputs()
                .get(0)
                .getCount());
        assertEquals(
            "redstone",
            compacted.getInputs()
                .get(1)
                .getItem());
        assertEquals(
            4,
            compacted.getInputs()
                .get(1)
                .getCount());
    }

    @Test
    public void keepsDuplicateSlotsSeparateWhenMergeDisabled() {
        List<RawIngredient<String>> inputs = Arrays.asList(
            new RawIngredient<>(Collections.singletonList("iron_ingot"), 1),
            new RawIngredient<>(Collections.singletonList("iron_ingot"), 1));
        List<ResolvedSlot<String>> outputs = Collections.singletonList(new ResolvedSlot<>("steel_ingot", 2));

        CompactedRecipe<String> compacted = ProcessingRecipeCompactor
            .compact(inputs, outputs, list -> list.get(0), String::equals, s -> 64, false, 9, 3);

        assertEquals(
            2,
            compacted.getInputs()
                .size());
        assertEquals(
            1,
            compacted.getInputs()
                .get(0)
                .getCount());
        assertEquals(
            1,
            compacted.getInputs()
                .get(1)
                .getCount());
    }

    @Test
    public void splitsMergedCountsAcrossSlotsWhenExceedingMaxStackSize() {
        List<RawIngredient<String>> inputs = Arrays.asList(
            new RawIngredient<>(Collections.singletonList("ender_pearl"), 12),
            new RawIngredient<>(Collections.singletonList("ender_pearl"), 10));
        List<ResolvedSlot<String>> outputs = Collections.singletonList(new ResolvedSlot<>("resonant_ender", 1));

        CompactedRecipe<String> compacted = ProcessingRecipeCompactor
            .compact(inputs, outputs, list -> list.get(0), String::equals, s -> 16, true, 9, 3);

        assertEquals(
            2,
            compacted.getInputs()
                .size());
        assertEquals(
            "ender_pearl",
            compacted.getInputs()
                .get(0)
                .getItem());
        assertEquals(
            16,
            compacted.getInputs()
                .get(0)
                .getCount());
        assertEquals(
            "ender_pearl",
            compacted.getInputs()
                .get(1)
                .getItem());
        assertEquals(
            6,
            compacted.getInputs()
                .get(1)
                .getCount());
    }

    @Test
    public void respectsNineInputAndThreeOutputBoundsAndSkipsInvalidEntries() {
        List<RawIngredient<String>> inputs = Arrays.asList(
            null,
            new RawIngredient<>(Collections.emptyList(), 2),
            new RawIngredient<>(Collections.singletonList("a"), 0),
            new RawIngredient<>(Collections.singletonList("i1"), 1),
            new RawIngredient<>(Collections.singletonList("i2"), 1),
            new RawIngredient<>(Collections.singletonList("i3"), 1),
            new RawIngredient<>(Collections.singletonList("i4"), 1),
            new RawIngredient<>(Collections.singletonList("i5"), 1),
            new RawIngredient<>(Collections.singletonList("i6"), 1),
            new RawIngredient<>(Collections.singletonList("i7"), 1),
            new RawIngredient<>(Collections.singletonList("i8"), 1),
            new RawIngredient<>(Collections.singletonList("i9"), 1),
            new RawIngredient<>(Collections.singletonList("i10"), 1));
        List<ResolvedSlot<String>> outputs = Arrays.asList(
            new ResolvedSlot<>("o1", 1),
            new ResolvedSlot<>("o2", 1),
            new ResolvedSlot<>("o3", 1),
            new ResolvedSlot<>("o4", 1));

        CompactedRecipe<String> compacted = ProcessingRecipeCompactor
            .compact(inputs, outputs, list -> list.get(0), String::equals, s -> 64, true, 9, 3);

        assertEquals(
            9,
            compacted.getInputs()
                .size());
        assertEquals(
            "i1",
            compacted.getInputs()
                .get(0)
                .getItem());
        assertEquals(
            "i9",
            compacted.getInputs()
                .get(8)
                .getItem());

        assertEquals(
            3,
            compacted.getOutputs()
                .size());
        assertEquals(
            "o1",
            compacted.getOutputs()
                .get(0)
                .getItem());
        assertEquals(
            "o3",
            compacted.getOutputs()
                .get(2)
                .getItem());
    }
}
