package com.ae2easycraft.ghost;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;

import com.ae2easycraft.bridge.IGhostGridContainer;

/**
 * Server-side registry managing active {@link GhostCraftingSession} instances across players.
 * Ensures all async crafting calculations are marshalled back to the main server tick thread.
 */
public final class GhostCraftingManager {

    private static final Map<UUID, GhostCraftingSession> ACTIVE_SESSIONS = new HashMap<>();
    // Sessions whose terminal closed while jobs were still running stay referenced until links finish
    // so AE2 can still call injectCraftedItems and deposit outputs cleanly into ME storage.
    private static final List<GhostCraftingSession> DETACHED_SESSIONS = new ArrayList<>();

    private GhostCraftingManager() {}

    public static void requestCraftingPlan(EntityPlayerMP player, IGhostGridContainer ghostContainer) {
        if (player == null || ghostContainer == null || !(ghostContainer instanceof Container)) {
            return;
        }
        Container container = (Container) ghostContainer;
        UUID playerId = player.getUniqueID();

        GhostCraftingSession existing = ACTIVE_SESSIONS.get(playerId);
        if (existing != null) {
            if (existing.matchesContainer(container)) {
                existing.startPlanning();
                return;
            }
            retireSession(existing);
        }

        GhostCraftingSession session = new GhostCraftingSession(player, container, ghostContainer);
        ACTIVE_SESSIONS.put(playerId, session);
        session.startPlanning();
    }

    public static void confirmCraftingPlan(EntityPlayerMP player, int windowId, int selectedCpuIndex) {
        if (player == null) {
            return;
        }
        GhostCraftingSession session = ACTIVE_SESSIONS.get(player.getUniqueID());
        if (session != null && session.getWindowId() == windowId) {
            session.confirmAndSubmit(selectedCpuIndex);
        }
    }

    public static void cancelPendingPlan(EntityPlayerMP player, int windowId) {
        if (player == null) {
            return;
        }
        GhostCraftingSession session = ACTIVE_SESSIONS.get(player.getUniqueID());
        if (session != null && session.getWindowId() == windowId) {
            session.cancelPending();
        }
    }

    public static void onContainerClosed(EntityPlayer player, Container container) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        GhostCraftingSession session = ACTIVE_SESSIONS.get(player.getUniqueID());
        if (session != null && session.matchesContainer(container)) {
            ACTIVE_SESSIONS.remove(player.getUniqueID());
            retireSession(session);
        }
    }

    public static void onPlayerLogout(EntityPlayer player) {
        if (player == null) {
            return;
        }
        GhostCraftingSession session = ACTIVE_SESSIONS.remove(player.getUniqueID());
        if (session != null) {
            retireSession(session);
        }
    }

    public static void onServerTick() {
        if (!ACTIVE_SESSIONS.isEmpty()) {
            List<GhostCraftingSession> snapshot = new ArrayList<>(ACTIVE_SESSIONS.values());
            for (GhostCraftingSession session : snapshot) {
                session.tickServer();
            }
        }
        if (!DETACHED_SESSIONS.isEmpty()) {
            DETACHED_SESSIONS.removeIf(GhostCraftingSession::isIdleAndFinished);
        }
    }

    public static void clearAll() {
        for (GhostCraftingSession session : ACTIVE_SESSIONS.values()) {
            session.detach();
        }
        ACTIVE_SESSIONS.clear();
        for (GhostCraftingSession session : DETACHED_SESSIONS) {
            session.detach();
        }
        DETACHED_SESSIONS.clear();
    }

    private static void retireSession(GhostCraftingSession session) {
        session.detach();
        if (!session.isIdleAndFinished()) {
            DETACHED_SESSIONS.add(session);
        }
    }
}
