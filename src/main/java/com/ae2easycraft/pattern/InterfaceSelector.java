package com.ae2easycraft.pattern;

import java.util.List;

import com.ae2easycraft.Config;

/**
 * Pure interface ranking logic for Feature F4 (Auto-Export Crafting Patterns).
 */
public final class InterfaceSelector {

    public static final class InterfaceCandidate<T> {

        private final T handle;
        private final boolean active;
        private final boolean hiddenFromTerminal;
        private final int adjacentAssemblers;
        private final int usedSlots;
        private final int totalSlots;
        private final int firstEmptySlot;
        private final int order;

        public InterfaceCandidate(T handle, boolean active, boolean hiddenFromTerminal, int adjacentAssemblers,
            int usedSlots, int totalSlots, int firstEmptySlot, int order) {
            this.handle = handle;
            this.active = active;
            this.hiddenFromTerminal = hiddenFromTerminal;
            this.adjacentAssemblers = adjacentAssemblers;
            this.usedSlots = usedSlots;
            this.totalSlots = totalSlots;
            this.firstEmptySlot = firstEmptySlot;
            this.order = order;
        }

        public T getHandle() {
            return handle;
        }

        public boolean isActive() {
            return active;
        }

        public boolean isHiddenFromTerminal() {
            return hiddenFromTerminal;
        }

        public int getAdjacentAssemblers() {
            return adjacentAssemblers;
        }

        public int getUsedSlots() {
            return usedSlots;
        }

        public int getTotalSlots() {
            return totalSlots;
        }

        public int getFirstEmptySlot() {
            return firstEmptySlot;
        }

        public int getOrder() {
            return order;
        }

        public boolean isEligible(boolean skipHiddenInterfaces) {
            if (!active || adjacentAssemblers <= 0 || firstEmptySlot < 0 || usedSlots >= totalSlots) {
                return false;
            }
            return !skipHiddenInterfaces || !hiddenFromTerminal;
        }
    }

    private InterfaceSelector() {}

    /**
     * Picks the best eligible ME Interface candidate for inserting an encoded crafting pattern.
     * Under {@link Config.ExportStrategy#LOAD_BALANCE}, prefers interfaces with the most adjacent
     * Molecular Assemblers and then the fewest occupied pattern slots.
     */
    public static <T> InterfaceCandidate<T> selectBest(List<InterfaceCandidate<T>> candidates,
        Config.ExportStrategy strategy, boolean skipHiddenInterfaces) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }

        Config.ExportStrategy effectiveStrategy = strategy != null ? strategy : Config.ExportStrategy.LOAD_BALANCE;
        InterfaceCandidate<T> best = null;

        for (InterfaceCandidate<T> candidate : candidates) {
            if (candidate == null || !candidate.isEligible(skipHiddenInterfaces)) {
                continue;
            }
            if (best == null || isBetter(candidate, best, effectiveStrategy)) {
                best = candidate;
            }
        }

        return best;
    }

    private static <T> boolean isBetter(InterfaceCandidate<T> a, InterfaceCandidate<T> b,
        Config.ExportStrategy strategy) {
        if (strategy == Config.ExportStrategy.FIRST_FIT) {
            return a.order < b.order;
        }

        // LOAD_BALANCE: prefer more adjacent Molecular Assemblers, then fewer used pattern slots,
        // then deterministic discovery order.
        if (a.adjacentAssemblers != b.adjacentAssemblers) {
            return a.adjacentAssemblers > b.adjacentAssemblers;
        }
        if (a.usedSlots != b.usedSlots) {
            return a.usedSlots < b.usedSlots;
        }
        return a.order < b.order;
    }
}
