package com.ae2easycraft.pattern;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Pure-Java helper for Feature F5: resolves OreDict candidate lists for non-crafting
 * (processing) NEI recipes, preserves exact stack counts, optionally merges identical
 * items across slots (splitting cleanly when exceeding stack limits), and bounds outputs
 * to AE2's Pattern Terminal processing grid (9 input slots, 3 output slots).
 */
public final class ProcessingRecipeCompactor {

    public static final class RawIngredient<T> {

        private final List<T> candidates;
        private final int count;

        public RawIngredient(List<T> candidates, int count) {
            this.candidates = candidates != null ? candidates : Collections.emptyList();
            this.count = count;
        }

        public List<T> getCandidates() {
            return candidates;
        }

        public int getCount() {
            return count;
        }
    }

    public static final class ResolvedSlot<T> {

        private final T item;
        private final int count;

        public ResolvedSlot(T item, int count) {
            this.item = item;
            this.count = count;
        }

        public T getItem() {
            return item;
        }

        public int getCount() {
            return count;
        }
    }

    public static final class CompactedRecipe<T> {

        private final List<ResolvedSlot<T>> inputs;
        private final List<ResolvedSlot<T>> outputs;

        public CompactedRecipe(List<ResolvedSlot<T>> inputs, List<ResolvedSlot<T>> outputs) {
            this.inputs = Collections.unmodifiableList(inputs);
            this.outputs = Collections.unmodifiableList(outputs);
        }

        public List<ResolvedSlot<T>> getInputs() {
            return inputs;
        }

        public List<ResolvedSlot<T>> getOutputs() {
            return outputs;
        }
    }

    private ProcessingRecipeCompactor() {}

    /**
     * Resolves and compacts raw NEI processing inputs and outputs into bounded AE2 pattern slots.
     */
    public static <T> CompactedRecipe<T> compact(List<RawIngredient<T>> rawInputs, List<ResolvedSlot<T>> rawOutputs,
        Function<List<T>, T> candidateResolver, BiPredicate<T, T> sameItem, ToIntFunction<T> maxStackSizeFn,
        boolean mergeDuplicateInputs, int maxInputSlots, int maxOutputSlots) {

        List<ResolvedSlot<T>> resolvedInputs = new ArrayList<>();
        if (rawInputs != null && maxInputSlots > 0) {
            for (RawIngredient<T> raw : rawInputs) {
                if (raw == null || raw.getCount() <= 0
                    || raw.getCandidates()
                        .isEmpty()) {
                    continue;
                }
                T chosen = candidateResolver.apply(raw.getCandidates());
                if (chosen == null) {
                    continue;
                }
                appendOrMerge(
                    resolvedInputs,
                    chosen,
                    raw.getCount(),
                    sameItem,
                    maxStackSizeFn,
                    mergeDuplicateInputs,
                    maxInputSlots);
            }
        }

        List<ResolvedSlot<T>> resolvedOutputs = new ArrayList<>();
        if (rawOutputs != null && maxOutputSlots > 0) {
            for (ResolvedSlot<T> rawOut : rawOutputs) {
                if (rawOut == null || rawOut.getItem() == null || rawOut.getCount() <= 0) {
                    continue;
                }
                appendOrMerge(
                    resolvedOutputs,
                    rawOut.getItem(),
                    rawOut.getCount(),
                    sameItem,
                    maxStackSizeFn,
                    true,
                    maxOutputSlots);
            }
        }

        return new CompactedRecipe<>(resolvedInputs, resolvedOutputs);
    }

    private static <T> void appendOrMerge(List<ResolvedSlot<T>> target, T item, int count, BiPredicate<T, T> sameItem,
        ToIntFunction<T> maxStackSizeFn, boolean mergeDuplicates, int maxSlots) {
        int remaining = count;
        int limit = Math.max(1, maxStackSizeFn.applyAsInt(item));

        if (mergeDuplicates) {
            for (int i = 0; i < target.size() && remaining > 0; i++) {
                ResolvedSlot<T> existing = target.get(i);
                if (sameItem.test(existing.getItem(), item) && existing.getCount() < limit) {
                    int space = limit - existing.getCount();
                    int add = Math.min(space, remaining);
                    target.set(i, new ResolvedSlot<>(existing.getItem(), existing.getCount() + add));
                    remaining -= add;
                }
            }
        }

        while (remaining > 0 && target.size() < maxSlots) {
            int placed = Math.min(limit, remaining);
            target.add(new ResolvedSlot<>(item, placed));
            remaining -= placed;
        }
    }
}
