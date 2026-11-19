package com.ae2easycraft.ghost;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

import com.ae2easycraft.ghost.GhostDeliveryPlanner.DeliveryPlan;

public class GhostDeliveryPlannerTest {

    @Test
    public void placesOnePerMatchingSlotAndReturnsExcessToStorage() {
        // Crafting 4 sticks when only 2 ghost slots need sticks -> place 2, return 2
        DeliveryPlan plan = GhostDeliveryPlanner.plan(4L, Arrays.asList(4, 7));
        assertEquals(2, plan.getPlacedCount());
        assertEquals(Arrays.asList(4, 7), plan.getSlotsToPopulate());
        assertEquals(2L, plan.getRemainderForStorage());
    }

    @Test
    public void handlesPartialDeliveryAcrossMultipleBatches() {
        DeliveryPlan plan = GhostDeliveryPlanner.plan(2L, Arrays.asList(0, 1, 2, 3));
        assertEquals(2, plan.getPlacedCount());
        assertEquals(Arrays.asList(0, 1), plan.getSlotsToPopulate());
        assertEquals(0L, plan.getRemainderForStorage());
    }

    @Test
    public void returnsAllToStorageWhenNoMatchingSlotsRemain() {
        DeliveryPlan plan = GhostDeliveryPlanner.plan(3L, Collections.emptyList());
        assertEquals(0, plan.getPlacedCount());
        assertEquals(3L, plan.getRemainderForStorage());
    }
}
