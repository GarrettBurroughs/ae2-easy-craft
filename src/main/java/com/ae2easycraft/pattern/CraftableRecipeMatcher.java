package com.ae2easycraft.pattern;

import java.util.List;

/**
 * Pure, side-effect-free selector for NEI recipe ingredient candidates.
 * Decoupled from Minecraft/AE2 types so selection priority rules can be unit tested directly.
 */
public final class CraftableRecipeMatcher {

    public enum MatchReason {
        STORED,
        CRAFTABLE,
        FALLBACK,
        NONE
    }

    public interface CandidateAvailability<T> {

        boolean isStored(T candidate);

        boolean isCraftable(T candidate);
    }

    public static final class MatchResult<T> {

        private final T selected;
        private final MatchReason reason;

        public MatchResult(T selected, MatchReason reason) {
            this.selected = selected;
            this.reason = reason;
        }

        public T getSelected() {
            return selected;
        }

        public MatchReason getReason() {
            return reason;
        }

        public boolean isMatched() {
            return selected != null;
        }
    }

    private CraftableRecipeMatcher() {}

    /**
     * Resolves the best candidate for a Pattern Terminal slot in priority order:
     * <ol>
     * <li>First candidate physically stored (ME network or player inventory).</li>
     * <li>First candidate craftable in the ME autocrafting network.</li>
     * <li>If {@code allowUncraftableFallback} is true, the first non-null NEI candidate.</li>
     * </ol>
     */
    public static <T> MatchResult<T> selectForPattern(List<T> candidates, CandidateAvailability<T> availability,
        boolean allowUncraftableFallback) {
        if (candidates == null || candidates.isEmpty()) {
            return new MatchResult<>(null, MatchReason.NONE);
        }

        for (T candidate : candidates) {
            if (candidate != null && availability.isStored(candidate)) {
                return new MatchResult<>(candidate, MatchReason.STORED);
            }
        }

        for (T candidate : candidates) {
            if (candidate != null && availability.isCraftable(candidate)) {
                return new MatchResult<>(candidate, MatchReason.CRAFTABLE);
            }
        }

        if (allowUncraftableFallback) {
            for (T candidate : candidates) {
                if (candidate != null) {
                    return new MatchResult<>(candidate, MatchReason.FALLBACK);
                }
            }
        }

        return new MatchResult<>(null, MatchReason.NONE);
    }

    /**
     * Resolves the first craftable candidate for a missing Crafting Terminal / WCT ghost slot.
     */
    public static <T> T selectCraftableOnly(List<T> candidates, CandidateAvailability<T> availability) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        for (T candidate : candidates) {
            if (candidate != null && availability.isCraftable(candidate)) {
                return candidate;
            }
        }
        return null;
    }
}
