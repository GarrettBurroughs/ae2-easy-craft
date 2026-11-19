package com.ae2easycraft.pattern;

/**
 * Pure refill/autocraft decision policy for Feature F3 (Auto-Fill Blank Patterns).
 * Refills the blank pattern slot from ME storage up to {@code refillTarget} (default 64),
 * and requests {@code craftBatchSize} (default 1) via autocrafting only when storage is empty
 * and the blank slot has run out.
 */
public final class BlankPatternRefillPolicy {

    public static final class RefillPlan {

        private final int extractFromStorage;
        private final int craftToRequest;

        public RefillPlan(int extractFromStorage, int craftToRequest) {
            this.extractFromStorage = extractFromStorage;
            this.craftToRequest = craftToRequest;
        }

        public int getExtractFromStorage() {
            return extractFromStorage;
        }

        public int getCraftToRequest() {
            return craftToRequest;
        }

        public boolean hasWork() {
            return extractFromStorage > 0 || craftToRequest > 0;
        }
    }

    private BlankPatternRefillPolicy() {}

    public static RefillPlan compute(int currentBlankCount, int maxSlotStackSize, int refillTarget, int craftBatchSize,
        long availableInStorage, boolean craftable, boolean craftInFlight) {
        int safeCurrent = Math.max(0, currentBlankCount);
        int safeMax = Math.max(1, maxSlotStackSize);
        int effectiveTarget = Math.min(Math.max(1, refillTarget), safeMax);

        int deficit = Math.max(0, effectiveTarget - safeCurrent);
        long safeAvailable = Math.max(0L, availableInStorage);
        int extract = (int) Math.min(deficit, safeAvailable);

        int countAfterExtract = safeCurrent + extract;
        int craftRequest = 0;
        if (countAfterExtract < 1 && craftable && !craftInFlight) {
            craftRequest = Math.min(Math.max(1, craftBatchSize), safeMax);
        }

        return new RefillPlan(extract, craftRequest);
    }
}
