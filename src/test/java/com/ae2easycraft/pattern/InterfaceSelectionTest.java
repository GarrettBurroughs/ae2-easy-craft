package com.ae2easycraft.pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

import com.ae2easycraft.Config;
import com.ae2easycraft.pattern.InterfaceSelector.InterfaceCandidate;

public class InterfaceSelectionTest {

    @Test
    public void loadBalancePrefersMostAdjacentAssemblersThenFewestUsedSlots() {
        List<InterfaceCandidate<String>> candidates = Arrays.asList(
            new InterfaceCandidate<>("one_ma_empty", true, false, 1, 0, 9, 0, 0),
            new InterfaceCandidate<>("four_ma_busy", true, false, 4, 6, 9, 6, 1),
            new InterfaceCandidate<>("four_ma_light", true, false, 4, 2, 9, 2, 2),
            new InterfaceCandidate<>("six_ma_full", true, false, 6, 9, 9, -1, 3));

        InterfaceCandidate<String> chosen = InterfaceSelector
            .selectBest(candidates, Config.ExportStrategy.LOAD_BALANCE, false);

        assertNotNull(chosen);
        assertEquals("four_ma_light", chosen.getHandle());
        assertEquals(2, chosen.getFirstEmptySlot());
    }

    @Test
    public void firstFitSelectsEarliestEligibleInterfaceRegardlessOfAssemblers() {
        List<InterfaceCandidate<String>> candidates = Arrays.asList(
            new InterfaceCandidate<>("no_ma_furnace", true, false, 0, 0, 9, 0, 0),
            new InterfaceCandidate<>("inactive_ma", false, false, 6, 0, 9, 0, 1),
            new InterfaceCandidate<>("first_valid", true, false, 1, 5, 9, 5, 2),
            new InterfaceCandidate<>("more_assemblers", true, false, 6, 0, 9, 0, 3));

        InterfaceCandidate<String> chosen = InterfaceSelector
            .selectBest(candidates, Config.ExportStrategy.FIRST_FIT, false);

        assertNotNull(chosen);
        assertEquals("first_valid", chosen.getHandle());
    }

    @Test
    public void skipHiddenInterfacesFiltersHiddenTargetsWhenConfigured() {
        List<InterfaceCandidate<String>> candidates = Arrays.asList(
            new InterfaceCandidate<>("hidden_six_ma", true, true, 6, 0, 9, 0, 0),
            new InterfaceCandidate<>("visible_two_ma", true, false, 2, 3, 9, 3, 1));

        InterfaceCandidate<String> skipped = InterfaceSelector
            .selectBest(candidates, Config.ExportStrategy.LOAD_BALANCE, true);
        assertNotNull(skipped);
        assertEquals("visible_two_ma", skipped.getHandle());

        InterfaceCandidate<String> allowed = InterfaceSelector
            .selectBest(candidates, Config.ExportStrategy.LOAD_BALANCE, false);
        assertNotNull(allowed);
        assertEquals("hidden_six_ma", allowed.getHandle());
    }

    @Test
    public void returnsNullWhenNoEligibleInterfaceExists() {
        List<InterfaceCandidate<String>> ineligible = Arrays.asList(
            new InterfaceCandidate<>("full", true, false, 4, 9, 9, -1, 0),
            new InterfaceCandidate<>("furnace_only", true, false, 0, 0, 9, 0, 1),
            new InterfaceCandidate<>("offline", false, false, 4, 0, 9, 0, 2));

        assertNull(InterfaceSelector.selectBest(ineligible, Config.ExportStrategy.LOAD_BALANCE, false));
        assertNull(InterfaceSelector.selectBest(Collections.emptyList(), Config.ExportStrategy.LOAD_BALANCE, false));
    }
}
