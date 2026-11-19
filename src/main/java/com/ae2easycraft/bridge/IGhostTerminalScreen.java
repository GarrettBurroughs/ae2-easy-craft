package com.ae2easycraft.bridge;

/**
 * Client-side duck interface implemented via Mixin on {@code GuiCraftingTerm} and
 * {@code GuiWirelessCraftingTerminal} to allow opening {@code GuiGhostCraftConfirm}
 * cleanly without tearing down the open terminal container.
 */
public interface IGhostTerminalScreen {

    void ae2easycraft$setSuppressContainerClose(boolean suppress);

    boolean ae2easycraft$isSuppressContainerClose();

    void ae2easycraft$renderDeferredGhostTooltip(int mouseX, int mouseY);
}
