package com.ae2easycraft.pattern;

/**
 * Three-state toggle mode for Feature F3 (Pattern Terminal Auto-Fill Blank Patterns).
 */
public enum BlankFillMode {

    /** Disabled — never pulls or autocrafts blank patterns. */
    DISABLED,
    /** Refills blank patterns from ME storage up to the configured target (default 64), never autocrafting. */
    STORAGE_ONLY,
    /** Refills from ME storage up to target, and autocrafts blank patterns when storage is empty and slot runs out. */
    STORAGE_AND_CRAFT;

    private static final BlankFillMode[] VALUES = values();

    public boolean isEnabled() {
        return this != DISABLED;
    }

    public boolean allowsCrafting() {
        return this == STORAGE_AND_CRAFT;
    }

    public BlankFillMode next() {
        return VALUES[(this.ordinal() + 1) % VALUES.length];
    }

    public static BlankFillMode fromOrdinal(int ordinal) {
        if (ordinal < 0 || ordinal >= VALUES.length) {
            return DISABLED;
        }
        return VALUES[ordinal];
    }
}
