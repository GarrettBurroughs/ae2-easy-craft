package com.ae2easycraft;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

public final class Config {

    public static final String CATEGORY_PATTERN_TERMINAL = "pattern_terminal";
    public static final String CATEGORY_CRAFTING_TERMINAL = "crafting_terminal";

    public enum ExportStrategy {
        LOAD_BALANCE,
        FIRST_FIT
    }

    public enum DuplicatePolicy {
        WARN,
        ALLOW,
        BLOCK
    }

    // F1: Pattern Terminal NEI shift-click
    public static boolean allowUncraftableFallback = true;

    // F5: Pattern Terminal non-crafting (processing) NEI recipe transfer
    public static boolean enableProcessingNeiTransfer = true;
    public static boolean autoSwitchToProcessingMode = true;
    public static boolean mergeDuplicateProcessingInputs = true;

    // F3: Pattern Terminal Blank Pattern Auto-Fill
    public static int blankRefillTarget = 64;
    public static int blankCraftBatchSize = 1;

    // F4: Pattern Terminal Auto-Export to Assembler Interface
    public static ExportStrategy exportStrategy = ExportStrategy.LOAD_BALANCE;
    public static DuplicatePolicy exportDuplicatePolicy = DuplicatePolicy.WARN;
    public static boolean skipHiddenInterfaces = false;
    public static int exportDelayTicks = 12;

    // F2: Crafting Terminal & WCT Ghost Grid & Confirmation Craft
    public static boolean queueSequentialWhenSingleCpu = true;
    public static int ghostOverlayColor = 0x5540B0FF;

    private Config() {}

    public static void synchronizeConfiguration(File configFile) {
        Configuration cfg = new Configuration(configFile);

        allowUncraftableFallback = cfg.getBoolean(
            "allowUncraftableFallback",
            CATEGORY_PATTERN_TERMINAL,
            allowUncraftableFallback,
            "When shift-clicking an NEI recipe into the Pattern Terminal, fall back to the first NEI candidate "
                + "if no candidate is stored or craftable in the ME network.");

        enableProcessingNeiTransfer = cfg.getBoolean(
            "enableProcessingNeiTransfer",
            CATEGORY_PATTERN_TERMINAL,
            enableProcessingNeiTransfer,
            "Enable NEI [?] population of non-crafting machine recipes (e.g. Induction Smelter, Furnace, Inscriber) "
                + "into the Pattern Terminal's Processing Mode.");

        autoSwitchToProcessingMode = cfg.getBoolean(
            "autoSwitchToProcessingMode",
            CATEGORY_PATTERN_TERMINAL,
            autoSwitchToProcessingMode,
            "Automatically switch the Pattern Terminal from Crafting Mode to Processing Mode when transferring "
                + "a non-crafting NEI machine recipe.");

        mergeDuplicateProcessingInputs = cfg.getBoolean(
            "mergeDuplicateProcessingInputs",
            CATEGORY_PATTERN_TERMINAL,
            mergeDuplicateProcessingInputs,
            "Merge identical input ingredients into stacked slots when populating processing patterns from NEI.");

        blankRefillTarget = cfg.getInt(
            "blankRefillTarget",
            CATEGORY_PATTERN_TERMINAL,
            blankRefillTarget,
            1,
            64,
            "Target stack size to refill into the Pattern Terminal blank pattern slot from ME storage.");

        blankCraftBatchSize = cfg.getInt(
            "blankCraftBatchSize",
            CATEGORY_PATTERN_TERMINAL,
            blankCraftBatchSize,
            1,
            64,
            "Number of blank patterns to autocraft at a time when ME storage has none and the blank slot is empty.");

        String strategyStr = cfg.getString(
            "exportStrategy",
            CATEGORY_PATTERN_TERMINAL,
            exportStrategy.name(),
            "Interface selection strategy when auto-exporting crafting patterns: LOAD_BALANCE or FIRST_FIT.",
            new String[] { ExportStrategy.LOAD_BALANCE.name(), ExportStrategy.FIRST_FIT.name() });
        exportStrategy = parseEnum(strategyStr, ExportStrategy.class, ExportStrategy.LOAD_BALANCE);

        String dupStr = cfg.getString(
            "exportDuplicatePolicy",
            CATEGORY_PATTERN_TERMINAL,
            exportDuplicatePolicy.name(),
            "Behavior when auto-exporting a crafting pattern whose output is already craftable on the network: "
                + "WARN, ALLOW, or BLOCK.",
            new String[] { DuplicatePolicy.WARN.name(), DuplicatePolicy.ALLOW.name(), DuplicatePolicy.BLOCK.name() });
        exportDuplicatePolicy = parseEnum(dupStr, DuplicatePolicy.class, DuplicatePolicy.WARN);

        skipHiddenInterfaces = cfg.getBoolean(
            "skipHiddenInterfaces",
            CATEGORY_PATTERN_TERMINAL,
            skipHiddenInterfaces,
            "Skip ME Interfaces configured to be hidden from the ME Interface Terminal when auto-exporting patterns.");

        exportDelayTicks = cfg.getInt(
            "exportDelayTicks",
            CATEGORY_PATTERN_TERMINAL,
            exportDelayTicks,
            0,
            60,
            "Delay in server ticks (20 ticks = 1 second) before auto-exporting a newly encoded crafting pattern "
                + "so the pattern briefly appears in the output slot (0 = instant).");

        queueSequentialWhenSingleCpu = cfg.getBoolean(
            "queueSequentialWhenSingleCpu",
            CATEGORY_CRAFTING_TERMINAL,
            queueSequentialWhenSingleCpu,
            "When crafting multiple distinct missing ghost items with fewer free Crafting CPUs than items, "
                + "queue remaining items sequentially as CPUs become free.");

        String colorHex = cfg.getString(
            "ghostOverlayColor",
            CATEGORY_CRAFTING_TERMINAL,
            String.format("0x%08X", ghostOverlayColor),
            "ARGB hex highlight color drawn behind craftable ghost items in Crafting Terminal / WCT slots.");
        ghostOverlayColor = parseHexColor(colorHex, 0x5540B0FF);

        if (cfg.hasChanged()) {
            cfg.save();
        }
    }

    static <E extends Enum<E>> E parseEnum(String value, Class<E> enumClass, E fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Enum.valueOf(
                enumClass,
                value.trim()
                    .toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    static int parseHexColor(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        String trimmed = value.trim();
        if (trimmed.startsWith("0x") || trimmed.startsWith("0X")) {
            trimmed = trimmed.substring(2);
        } else if (trimmed.startsWith("#")) {
            trimmed = trimmed.substring(1);
        }
        try {
            return (int) Long.parseLong(trimmed, 16);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
