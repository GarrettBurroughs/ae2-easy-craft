package com.ae2easycraft.pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.ae2easycraft.pattern.BlankPatternRefillPolicy.RefillPlan;

public class BlankPatternRefillPolicyTest {

    @Test
    public void disabledModeDoesNothing() {
        RefillPlan plan = BlankPatternRefillPolicy.compute(BlankFillMode.DISABLED, 0, 64, 64, 1, 200, true, false);
        assertEquals(0, plan.getExtractFromStorage());
        assertEquals(0, plan.getCraftToRequest());
        assertFalse(plan.hasWork());
    }

    @Test
    public void storageOnlyModeRefillsFromStorageAndNeverAutocrafts() {
        RefillPlan withStock = BlankPatternRefillPolicy
            .compute(BlankFillMode.STORAGE_ONLY, 10, 64, 64, 1, 200, true, false);
        assertEquals(54, withStock.getExtractFromStorage());
        assertEquals(0, withStock.getCraftToRequest());
        assertTrue(withStock.hasWork());

        // Even when slot is empty, storage is empty, and blank patterns are craftable, STORAGE_ONLY never crafts
        RefillPlan empty = BlankPatternRefillPolicy.compute(BlankFillMode.STORAGE_ONLY, 0, 64, 64, 1, 0, true, false);
        assertEquals(0, empty.getExtractFromStorage());
        assertEquals(0, empty.getCraftToRequest());
        assertFalse(empty.hasWork());
    }

    @Test
    public void storageAndCraftModeUsesRemainingStorageBeforeTriggeringAutocraft() {
        RefillPlan plan = BlankPatternRefillPolicy
            .compute(BlankFillMode.STORAGE_AND_CRAFT, 0, 64, 64, 1, 5, true, false);
        assertEquals(5, plan.getExtractFromStorage());
        assertEquals(0, plan.getCraftToRequest());
    }

    @Test
    public void storageAndCraftModeCraftsOneAtATimeOnlyWhenSlotEmptyAndStorageEmpty() {
        RefillPlan empty = BlankPatternRefillPolicy
            .compute(BlankFillMode.STORAGE_AND_CRAFT, 0, 64, 64, 1, 0, true, false);
        assertEquals(0, empty.getExtractFromStorage());
        assertEquals(1, empty.getCraftToRequest());

        // Still has 3 patterns in slot -> wait until empty before crafting 1
        RefillPlan hasSome = BlankPatternRefillPolicy
            .compute(BlankFillMode.STORAGE_AND_CRAFT, 3, 64, 64, 1, 0, true, false);
        assertEquals(0, hasSome.getExtractFromStorage());
        assertEquals(0, hasSome.getCraftToRequest());
        assertFalse(hasSome.hasWork());
    }

    @Test
    public void doesNotSpamCraftsWhenAlreadyInFlightOrUncraftable() {
        RefillPlan inFlight = BlankPatternRefillPolicy
            .compute(BlankFillMode.STORAGE_AND_CRAFT, 0, 64, 64, 1, 0, true, true);
        assertEquals(0, inFlight.getCraftToRequest());
        assertFalse(inFlight.hasWork());

        RefillPlan uncraftable = BlankPatternRefillPolicy
            .compute(BlankFillMode.STORAGE_AND_CRAFT, 0, 64, 64, 1, 0, false, false);
        assertEquals(0, uncraftable.getCraftToRequest());
        assertFalse(uncraftable.hasWork());
    }

    @Test
    public void respectsSlotMaxStackSizeCapAndCyclesCleanly() {
        RefillPlan plan = BlankPatternRefillPolicy
            .compute(BlankFillMode.STORAGE_AND_CRAFT, 4, 16, 64, 1, 100, true, false);
        assertEquals(12, plan.getExtractFromStorage());
        assertEquals(0, plan.getCraftToRequest());

        assertEquals(BlankFillMode.STORAGE_ONLY, BlankFillMode.DISABLED.next());
        assertEquals(BlankFillMode.STORAGE_AND_CRAFT, BlankFillMode.STORAGE_ONLY.next());
        assertEquals(BlankFillMode.DISABLED, BlankFillMode.STORAGE_AND_CRAFT.next());
    }
}
