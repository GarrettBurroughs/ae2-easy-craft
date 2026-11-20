package com.ae2easycraft;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ConfigDefaultsTest {

    @Test
    public void confirmedDesignDefaultsMatchSpecification() {
        assertTrue(Config.allowUncraftableFallback);
        assertTrue(Config.enableProcessingNeiTransfer);
        assertTrue(Config.autoSwitchToProcessingMode);
        assertTrue(Config.mergeDuplicateProcessingInputs);
        assertTrue(Config.queueSequentialWhenSingleCpu);
        assertEquals(64, Config.blankRefillTarget);
        assertEquals(1, Config.blankCraftBatchSize);
        assertEquals(12, Config.exportDelayTicks);
        assertEquals(Config.ExportStrategy.LOAD_BALANCE, Config.exportStrategy);
        assertEquals(Config.DuplicatePolicy.WARN, Config.exportDuplicatePolicy);
    }

    @Test
    public void parseHelpersHandleValidAndInvalidInputs() {
        assertEquals(
            Config.ExportStrategy.FIRST_FIT,
            Config.parseEnum("first_fit", Config.ExportStrategy.class, Config.ExportStrategy.LOAD_BALANCE));
        assertEquals(
            Config.ExportStrategy.LOAD_BALANCE,
            Config.parseEnum("invalid", Config.ExportStrategy.class, Config.ExportStrategy.LOAD_BALANCE));
        assertEquals(0x5540B0FF, Config.parseHexColor("0x5540B0FF", 0));
        assertEquals(0x11223344, Config.parseHexColor("#11223344", 0));
        assertEquals(0xCAFEBABE, Config.parseHexColor("not-a-hex", 0xCAFEBABE));
    }
}
