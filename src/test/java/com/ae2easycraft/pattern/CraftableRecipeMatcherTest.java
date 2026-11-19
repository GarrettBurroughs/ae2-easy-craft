package com.ae2easycraft.pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class CraftableRecipeMatcherTest {

    private static CraftableRecipeMatcher.CandidateAvailability<String> availability(Set<String> stored,
        Set<String> craftable) {
        return new CraftableRecipeMatcher.CandidateAvailability<String>() {

            @Override
            public boolean isStored(String candidate) {
                return stored.contains(candidate);
            }

            @Override
            public boolean isCraftable(String candidate) {
                return craftable.contains(candidate);
            }
        };
    }

    @Test
    public void storedBeatsCraftableAcrossOreDictVariants() {
        Set<String> stored = new HashSet<>(Collections.singletonList("spruce_planks"));
        Set<String> craftable = new HashSet<>(Arrays.asList("oak_planks", "birch_planks"));

        CraftableRecipeMatcher.MatchResult<String> result = CraftableRecipeMatcher.selectForPattern(
            Arrays.asList("oak_planks", "spruce_planks", "birch_planks"),
            availability(stored, craftable),
            true);

        assertTrue(result.isMatched());
        assertEquals("spruce_planks", result.getSelected());
        assertEquals(CraftableRecipeMatcher.MatchReason.STORED, result.getReason());
    }

    @Test
    public void craftableVariantSelectedWhenNothingIsStored() {
        Set<String> stored = Collections.emptySet();
        Set<String> craftable = new HashSet<>(Collections.singletonList("copper_thermal"));

        CraftableRecipeMatcher.MatchResult<String> result = CraftableRecipeMatcher.selectForPattern(
            Arrays.asList("copper_ic2", "copper_forestry", "copper_thermal"),
            availability(stored, craftable),
            true);

        assertTrue(result.isMatched());
        assertEquals("copper_thermal", result.getSelected());
        assertEquals(CraftableRecipeMatcher.MatchReason.CRAFTABLE, result.getReason());
    }

    @Test
    public void fallbackSelectsFirstNonNullCandidateWhenEnabled() {
        CraftableRecipeMatcher.MatchResult<String> result = CraftableRecipeMatcher.selectForPattern(
            Arrays.asList(null, "iron_gear", "tin_gear"),
            availability(Collections.emptySet(), Collections.emptySet()),
            true);

        assertTrue(result.isMatched());
        assertEquals("iron_gear", result.getSelected());
        assertEquals(CraftableRecipeMatcher.MatchReason.FALLBACK, result.getReason());
    }

    @Test
    public void returnsNoneWhenFallbackDisabledAndNothingStoredOrCraftable() {
        CraftableRecipeMatcher.MatchResult<String> result = CraftableRecipeMatcher.selectForPattern(
            Arrays.asList("iron_gear", "tin_gear"),
            availability(Collections.emptySet(), Collections.emptySet()),
            false);

        assertFalse(result.isMatched());
        assertNull(result.getSelected());
        assertEquals(CraftableRecipeMatcher.MatchReason.NONE, result.getReason());
    }

    @Test
    public void handlesNullOrEmptyCandidateList() {
        CraftableRecipeMatcher.CandidateAvailability<String> empty = availability(
            Collections.emptySet(),
            Collections.emptySet());

        assertEquals(
            CraftableRecipeMatcher.MatchReason.NONE,
            CraftableRecipeMatcher.selectForPattern(null, empty, true)
                .getReason());
        assertEquals(
            CraftableRecipeMatcher.MatchReason.NONE,
            CraftableRecipeMatcher.selectForPattern(Collections.emptyList(), empty, true)
                .getReason());
    }

    @Test
    public void selectCraftableOnlyPicksFirstCraftableAndIgnoresUncraftable() {
        Set<String> craftable = new HashSet<>(Collections.singletonList("birch_planks"));
        String picked = CraftableRecipeMatcher.selectCraftableOnly(
            Arrays.asList("oak_planks", "birch_planks", "jungle_planks"),
            availability(Collections.singleton("oak_planks"), craftable));
        assertEquals("birch_planks", picked);

        assertNull(
            CraftableRecipeMatcher.selectCraftableOnly(
                Arrays.asList("oak_planks", "jungle_planks"),
                availability(Collections.singleton("oak_planks"), Collections.emptySet())));
    }
}
