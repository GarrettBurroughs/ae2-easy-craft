package com.ae2easycraft.ghost;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.ae2easycraft.ghost.GhostSlotAggregator.AggregatedRequest;

public class GhostAggregationTest {

    @Test
    public void aggregatesDuplicateGhostSlotsAndSkipsFilledRealSlots() {
        String[] ghostGrid = new String[] { "plank", "plank", "plank", "cobble", "iron_ingot", "cobble", "cobble",
            "redstone", "cobble" };
        // Suppose slots 0 (plank) and 4 (iron_ingot) already got filled by real items
        String[] realGrid = new String[] { "plank", null, null, null, "iron_ingot", null, null, null, null };

        List<AggregatedRequest<String, String>> result = GhostSlotAggregator
            .aggregate(ghostGrid, realGrid, item -> item);

        assertEquals(3, result.size());

        assertEquals(
            "plank",
            result.get(0)
                .getKey());
        assertEquals(
            2,
            result.get(0)
                .getTotalNeeded());
        assertEquals(
            Arrays.asList(1, 2),
            result.get(0)
                .getTargetSlots());

        assertEquals(
            "cobble",
            result.get(1)
                .getKey());
        assertEquals(
            4,
            result.get(1)
                .getTotalNeeded());
        assertEquals(
            Arrays.asList(3, 5, 6, 8),
            result.get(1)
                .getTargetSlots());

        assertEquals(
            "redstone",
            result.get(2)
                .getKey());
        assertEquals(
            1,
            result.get(2)
                .getTotalNeeded());
        assertEquals(
            Arrays.asList(7),
            result.get(2)
                .getTargetSlots());
    }

    @Test
    public void returnsEmptyWhenAllSlotsFilledOrNoGhosts() {
        String[] ghostGrid = new String[] { "stick", null, null, null, null, null, null, null, null };
        String[] realGrid = new String[] { "stick", null, null, null, null, null, null, null, null };

        assertTrue(
            GhostSlotAggregator.aggregate(ghostGrid, realGrid, item -> item)
                .isEmpty());
        assertTrue(
            GhostSlotAggregator.aggregate(null, realGrid, item -> item)
                .isEmpty());
    }
}
