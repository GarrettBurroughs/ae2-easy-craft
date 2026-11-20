package com.ae2easycraft.pattern;

/**
 * Pure refill/autocraft decision policy for Feature F3 (Auto-Fill Blank Patterns).
 * Supports three modes via {@link BlankFillMode}:
 * <ul>
 * <li>{@link BlankFillMode#DISABLED}: no extraction or crafting.</li>
 * <li>{@link BlankFillMode#STORAGE_ONLY}: refills up to {@code refillTarget} from storage, never crafts.</li>
 * <li>{@link BlankFillMode#STORAGE_AND_CRAFT}: refills from storage, and requests {@code craftBatchSize}
 * when storage is empty and the blank slot has run out.</li>
 * </ul>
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

    public static RefillPlan compute(BlankFillMode mode, int currentBlankCount, int maxSlotStackSize, int refillTarget,
        int craftBatchSize, long availableInStorage, boolean craftable, boolean craftInFlight) {
        if (mode == null || mode == BlankFillMode.DISABLED) {
            return new RefillPlan(0, 0);
        }

        int safeCurrent = Math.max(0, currentBlankCount);
        int safeMax = Math.max(1, maxSlotStackSize);
        int effectiveTarget = Math.min(Math.max(1, refillTarget), safeMax);

        int deficit = Math.max(0, effectiveTarget - safeCurrent);
        long safeAvailable = Math.max(0L, availableInStorage);
        int extract = (int) Math.min(deficit, safeAvailable);

        int countAfterExtract = safeCurrent + extract;
        int craftRequest = 0;
        if (mode.allowsCrafting() && countAfterExtract < 1 && craftable && !craftInFlight) {
            craftRequest = Math.min(Math.max(1, craftBatchSize), safeMax);
        }

        return new RefillPlan(extract, craftRequest);
    }
}
