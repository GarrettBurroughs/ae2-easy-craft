package com.ae2easycraft.ghost;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure aggregation helper for Feature F2: groups all ghost items occupying currently empty
 * 3x3 crafting grid slots into merged craft requests with their target slot indices.
 */
public final class GhostSlotAggregator {

    public interface KeyExtractor<T, K> {

        K extractKey(T item);
    }

    public static final class AggregatedRequest<T, K> {

        private final K key;
        private final T prototype;
        private final List<Integer> targetSlots;

        public AggregatedRequest(K key, T prototype, List<Integer> targetSlots) {
            this.key = key;
            this.prototype = prototype;
            this.targetSlots = Collections.unmodifiableList(new ArrayList<>(targetSlots));
        }

        public K getKey() {
            return key;
        }

        public T getPrototype() {
            return prototype;
        }

        public int getTotalNeeded() {
            return targetSlots.size();
        }

        public List<Integer> getTargetSlots() {
            return targetSlots;
        }
    }

    private GhostSlotAggregator() {}

    /**
     * Aggregates non-null ghost entries at indices where {@code realGrid[i]} is currently null.
     */
    public static <T, K> List<AggregatedRequest<T, K>> aggregate(T[] ghostGrid, T[] realGrid,
        KeyExtractor<T, K> keyExtractor) {
        if (ghostGrid == null || keyExtractor == null) {
            return Collections.emptyList();
        }

        Map<K, T> prototypes = new LinkedHashMap<>();
        Map<K, List<Integer>> slotsByKey = new LinkedHashMap<>();

        int len = ghostGrid.length;
        for (int i = 0; i < len; i++) {
            T ghost = ghostGrid[i];
            if (ghost == null) {
                continue;
            }
            if (realGrid != null && i < realGrid.length && realGrid[i] != null) {
                continue;
            }
            K key = keyExtractor.extractKey(ghost);
            if (key == null) {
                continue;
            }
            if (!prototypes.containsKey(key)) {
                prototypes.put(key, ghost);
                slotsByKey.put(key, new ArrayList<>());
            }
            slotsByKey.get(key)
                .add(i);
        }

        List<AggregatedRequest<T, K>> result = new ArrayList<>(prototypes.size());
        for (Map.Entry<K, T> entry : prototypes.entrySet()) {
            result.add(new AggregatedRequest<>(entry.getKey(), entry.getValue(), slotsByKey.get(entry.getKey())));
        }
        return result;
    }
}
