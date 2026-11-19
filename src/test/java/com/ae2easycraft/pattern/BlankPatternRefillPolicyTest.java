package com.ae2easycraft.pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.ae2easycraft.pattern.BlankPatternRefillPolicy.RefillPlan;

public class BlankPatternRefillPolicyTest {

    @Test
    public void refillsFromStorageUpTo64WithoutCrafting() {
        RefillPlan plan = BlankPatternRefillPolicy.compute(10, 64, 64, 1, 200, true, false);
        assertEquals(54, plan.getExtractFromStorage());
        assertEquals(0, plan.getCraftToRequest());
        assertTrue(plan.hasWork());
    }

    @Test
    public void usesRemainingStorageBeforeTriggeringAutocraft() {
        RefillPlan plan = BlankPatternRefillPolicy.compute(0, 64, 64, 1, 5, true, false);
        assertEquals(5, plan.getExtractFromStorage());
        assertEquals(0, plan.getCraftToRequest());
    }

    @Test
    public void craftsOneAtATimeOnlyWhenSlotEmptyAndStorageEmpty() {
        RefillPlan empty = BlankPatternRefillPolicy.compute(0, 64, 64, 1, 0, true, false);
        assertEquals(0, empty.getExtractFromStorage());
        assertEquals(1, empty.getCraftToRequest());

        // Still has 3 patterns in slot -> wait until empty before crafting 1
        RefillPlan hasSome = BlankPatternRefillPolicy.compute(3, 64, 64, 1, 0, true, false);
        assertEquals(0, hasSome.getExtractFromStorage());
        assertEquals(0, hasSome.getCraftToRequest());
        assertFalse(hasSome.hasWork());
    }

    @Test
    public void doesNotSpamCraftsWhenAlreadyInFlightOrUncraftable() {
        RefillPlan inFlight = BlankPatternRefillPolicy.compute(0, 64, 64, 1, 0, true, true);
        assertEquals(0, inFlight.getCraftToRequest());
        assertFalse(inFlight.hasWork());

        RefillPlan uncraftable = BlankPatternRefillPolicy.compute(0, 64, 64, 1, 0, false, false);
        assertEquals(0, uncraftable.getCraftToRequest());
        assertFalse(uncraftable.hasWork());
    }

    @Test
    public void respectsSlotMaxStackSizeCap() {
        RefillPlan plan = BlankPatternRefillPolicy.compute(4, 16, 64, 1, 100, true, false);
        assertEquals(12, plan.getExtractFromStorage());
        assertEquals(0, plan.getCraftToRequest());
    }
}
