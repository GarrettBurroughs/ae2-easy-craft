package com.ae2easycraft.ghost;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure delivery math for {@code ICraftingRequester#injectCraftedItems} in Feature F2:
 * determines which empty ghost slots receive 1 crafted item each and how many excess
 * crafted items should be returned to ME storage.
 */
public final class GhostDeliveryPlanner {

    public static final class DeliveryPlan {

        private final List<Integer> slotsToPopulate;
        private final long remainderForStorage;

        public DeliveryPlan(List<Integer> slotsToPopulate, long remainderForStorage) {
            this.slotsToPopulate = Collections.unmodifiableList(slotsToPopulate);
            this.remainderForStorage = Math.max(0L, remainderForStorage);
        }

        public List<Integer> getSlotsToPopulate() {
            return slotsToPopulate;
        }

        public int getPlacedCount() {
            return slotsToPopulate.size();
        }

        public long getRemainderForStorage() {
            return remainderForStorage;
        }
    }

    private GhostDeliveryPlanner() {}

    public static DeliveryPlan plan(long deliveredCount, List<Integer> matchingEmptyGhostSlots) {
        long safeDelivered = Math.max(0L, deliveredCount);
        if (safeDelivered == 0L || matchingEmptyGhostSlots == null || matchingEmptyGhostSlots.isEmpty()) {
            return new DeliveryPlan(Collections.emptyList(), safeDelivered);
        }

        int countToPlace = (int) Math.min(safeDelivered, matchingEmptyGhostSlots.size());
        List<Integer> chosen = new ArrayList<>(countToPlace);
        for (int i = 0; i < countToPlace; i++) {
            chosen.add(matchingEmptyGhostSlots.get(i));
        }

        long remainder = safeDelivered - countToPlace;
        return new DeliveryPlan(chosen, remainder);
    }
}
