package com.ember.duality.skilltree.client;

import com.ember.duality.skilltree.AnimeBranchId;
import com.ember.duality.skilltree.PlayerSkillTreeData;
import com.ember.duality.skilltree.SkillTreeCatalog;

/**
 * Client-side mirror of the local player's Skill Tree state, populated by
 * {@code S2CSyncSkillTreePacket} and read by the Skill Tree UI screen and HUD widgets.
 */
public final class ClientSkillTreeState {

    private static volatile String chosenBranchId = "";
    private static volatile int unlockedNodeCount = 0;
    private static volatile int availablePoints = 0;
    private static volatile int totalPointsEarned = 0;
    private static volatile int soulXp = 0;
    private static volatile int soulXpToNextPoint = PlayerSkillTreeData.BASE_XP_PER_POINT;
    private static volatile int ultimateCooldownTicks = 0;
    private static volatile int ultimateMaxCooldownTicks = 0;
    private static volatile boolean toggleActive = false;
    private static volatile float chargingPowerScale = 0.0f;

    private ClientSkillTreeState() {}

    public static String getChosenBranchId() {
        return chosenBranchId;
    }

    public static int getUnlockedNodeCount() {
        return unlockedNodeCount;
    }

    public static int getAvailablePoints() {
        return availablePoints;
    }

    public static int getTotalPointsEarned() {
        return totalPointsEarned;
    }

    public static int getSoulXp() {
        return soulXp;
    }

    public static int getSoulXpToNextPoint() {
        return soulXpToNextPoint;
    }

    public static int getUltimateCooldownTicks() {
        return ultimateCooldownTicks;
    }

    public static int getUltimateMaxCooldownTicks() {
        return ultimateMaxCooldownTicks;
    }

    public static boolean isToggleActive() {
        return toggleActive;
    }

    public static float getChargingPowerScale() {
        return chargingPowerScale;
    }

    public static boolean isCharging() {
        return chargingPowerScale > 0.01f;
    }

    /** Returns {@code true} when another branch is already committed, locking {@code branchId}. */
    public static boolean isBranchLocked(String branchId) {
        String chosen = chosenBranchId;
        if (chosen == null || chosen.isEmpty()) {
            return false;
        }
        return !chosen.equals(branchId);
    }

    /** Returns {@code true} when {@code nodeIndex} on {@code branchId} is currently unlocked. */
    public static boolean isNodeUnlocked(String branchId, int nodeIndex) {
        String chosen = chosenBranchId;
        return branchId != null
                && !branchId.isEmpty()
                && branchId.equals(chosen)
                && nodeIndex >= 0
                && nodeIndex < unlockedNodeCount;
    }

    /** Returns {@code true} when the local player can legally unlock {@code nodeIndex} on {@code branchId}. */
    public static boolean canUnlockNode(String branchId, int nodeIndex) {
        AnimeBranchId branch = AnimeBranchId.byId(branchId);
        if (branch == null) {
            return false;
        }
        int unlocked = unlockedNodeCount;
        if (nodeIndex < 0 || nodeIndex >= SkillTreeCatalog.NODES_PER_BRANCH) {
            return false;
        }
        if (unlocked >= SkillTreeCatalog.NODES_PER_BRANCH || nodeIndex != unlocked) {
            return false;
        }
        if (isBranchLocked(branchId)) {
            return false;
        }
        return availablePoints >= SkillTreeCatalog.nodeCost(branch, nodeIndex);
    }

    /** Returns {@code true} when the player has unlocked Node 5 (Capstone Ultimate) on their committed branch. */
    public static boolean hasUnlockedCapstone() {
        String chosen = chosenBranchId;
        return chosen != null && !chosen.isEmpty() && unlockedNodeCount >= SkillTreeCatalog.NODES_PER_BRANCH;
    }

    /** Returns the committed Capstone branch ID when unlocked, or {@code ""} otherwise. */
    public static String getUnlockedCapstoneBranchId() {
        return hasUnlockedCapstone() ? chosenBranchId : "";
    }

    public static void updateFromSync(String chosenBranchId,
                                      int unlockedNodeCount,
                                      int availablePoints,
                                      int totalPointsEarned,
                                      int soulXp,
                                      int soulXpToNextPoint,
                                      int ultCdTicks,
                                      int ultMaxCdTicks) {
        updateFromSync(chosenBranchId, unlockedNodeCount, availablePoints, totalPointsEarned,
                soulXp, soulXpToNextPoint, ultCdTicks, ultMaxCdTicks, false, 0.0f);
    }

    public static void updateFromSync(String chosenBranchId,
                                      int unlockedNodeCount,
                                      int availablePoints,
                                      int totalPointsEarned,
                                      int soulXp,
                                      int soulXpToNextPoint,
                                      int ultCdTicks,
                                      int ultMaxCdTicks,
                                      boolean toggleActive,
                                      float chargingPowerScale) {
        String sanitizedBranch = chosenBranchId != null ? chosenBranchId : "";
        int clampedNodes = Math.max(0, Math.min(SkillTreeCatalog.NODES_PER_BRANCH, unlockedNodeCount));
        if (AnimeBranchId.byId(sanitizedBranch) == null || clampedNodes == 0) {
            sanitizedBranch = "";
            clampedNodes = 0;
        }
        ClientSkillTreeState.chosenBranchId = sanitizedBranch;
        ClientSkillTreeState.unlockedNodeCount = clampedNodes;
        ClientSkillTreeState.availablePoints = Math.max(0, availablePoints);
        ClientSkillTreeState.totalPointsEarned = Math.max(0, totalPointsEarned);
        ClientSkillTreeState.soulXp = Math.max(0, soulXp);
        ClientSkillTreeState.soulXpToNextPoint = Math.max(1, soulXpToNextPoint);
        ClientSkillTreeState.ultimateCooldownTicks = Math.max(0, ultCdTicks);
        ClientSkillTreeState.ultimateMaxCooldownTicks = Math.max(0, ultMaxCdTicks);
        ClientSkillTreeState.toggleActive = toggleActive;
        ClientSkillTreeState.chargingPowerScale = Float.isFinite(chargingPowerScale)
                ? Math.max(0.0f, Math.min(4.0f, chargingPowerScale))
                : 0.0f;
    }

    public static void clear() {
        chosenBranchId = "";
        unlockedNodeCount = 0;
        availablePoints = 0;
        totalPointsEarned = 0;
        soulXp = 0;
        soulXpToNextPoint = PlayerSkillTreeData.BASE_XP_PER_POINT;
        ultimateCooldownTicks = 0;
        ultimateMaxCooldownTicks = 0;
        toggleActive = false;
        chargingPowerScale = 0.0f;
    }
}
