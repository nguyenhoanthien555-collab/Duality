package com.ember.duality.skilltree;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Pure, Minecraft-free per-player Skill Tree state container.
 *
 * <p>Enforces the 12-Branch Committed Path rules:
 * <ul>
 *   <li>Players begin with {@value #STARTER_SKILL_POINTS} starter Skill Point so they can inspect
 *       and commit early.</li>
 *   <li>Unlocking Node 0 of any branch commits {@code chosenBranchId} to that branch and strictly
 *       locks the other 11 branches.</li>
 *   <li>Nodes must be unlocked sequentially ({@code 0 -> 1 -> 2 -> 3 -> 4 -> 5}).</li>
 *   <li>Shattering a {@code Reincarnation Seal} refunds 100% of {@code totalPointsEarned} into
 *       {@code availablePoints}, unlocks all 12 branches, resets node progress and capstone
 *       cooldown, and preserves {@code soulXp}, {@code totalPointsEarned}, and deduplicated
 *       milestone records.</li>
 * </ul>
 */
public final class PlayerSkillTreeData {

    /** Root persistent NBT tag key stored on {@code player.getPersistentData()}. */
    public static final String NBT_KEY = "duality_skill_tree";

    /** Starter SP granted on initial profile creation. */
    public static final int STARTER_SKILL_POINTS = 1;

    /** Generous lifetime SP cap so players always reach Capstone without infinite stat exploits. */
    public static final int MAX_TOTAL_POINTS = 30;

    /** Base Soul XP required for the next Skill Point. */
    public static final int BASE_XP_PER_POINT = 100;

    /** Linear scaling added per already-earned Skill Point ({@code 100 + totalPointsEarned * 35}). */
    public static final int XP_SCALING_PER_POINT = 35;

    private String chosenBranchId;
    private int unlockedNodeCount;
    private int availablePoints;
    private int totalPointsEarned;
    private int soulXp;
    private int ultimateCooldownTicks;
    private final Set<String> grantedMilestones;

    public PlayerSkillTreeData() {
        this.chosenBranchId = "";
        this.unlockedNodeCount = 0;
        this.availablePoints = STARTER_SKILL_POINTS;
        this.totalPointsEarned = STARTER_SKILL_POINTS;
        this.soulXp = 0;
        this.ultimateCooldownTicks = 0;
        this.grantedMilestones = new LinkedHashSet<>();
    }

    private PlayerSkillTreeData(String chosenBranchId,
                                int unlockedNodeCount,
                                int availablePoints,
                                int totalPointsEarned,
                                int soulXp,
                                int ultimateCooldownTicks,
                                Collection<String> grantedMilestones) {
        AnimeBranchId validBranch = AnimeBranchId.byId(chosenBranchId);
        int clampedNodes = Math.max(0, Math.min(SkillTreeCatalog.NODES_PER_BRANCH, unlockedNodeCount));
        if (validBranch == null || clampedNodes == 0) {
            this.chosenBranchId = "";
            this.unlockedNodeCount = 0;
        } else {
            this.chosenBranchId = validBranch.id();
            this.unlockedNodeCount = clampedNodes;
        }

        int clampedTotal = Math.max(STARTER_SKILL_POINTS, Math.min(MAX_TOTAL_POINTS, totalPointsEarned));
        int spent = computeSpentPoints(validBranch, this.unlockedNodeCount);
        if (clampedTotal < spent) {
            clampedTotal = Math.min(MAX_TOTAL_POINTS, spent);
        }
        this.totalPointsEarned = clampedTotal;
        this.availablePoints = Math.max(0, Math.min(clampedTotal, availablePoints));
        this.soulXp = clampedTotal >= MAX_TOTAL_POINTS ? 0 : Math.max(0, soulXp);
        this.ultimateCooldownTicks = Math.max(0, ultimateCooldownTicks);
        this.grantedMilestones = new LinkedHashSet<>();
        if (grantedMilestones != null) {
            for (String key : grantedMilestones) {
                if (key != null && !key.isBlank()) {
                    this.grantedMilestones.add(key);
                }
            }
        }
    }

    /** Restores a defensively clamped snapshot (used by NBT deserialization and tests). */
    public static PlayerSkillTreeData restore(String chosenBranchId,
                                              int unlockedNodeCount,
                                              int availablePoints,
                                              int totalPointsEarned,
                                              int soulXp,
                                              int ultimateCooldownTicks,
                                              Collection<String> grantedMilestones) {
        return new PlayerSkillTreeData(
                chosenBranchId,
                unlockedNodeCount,
                availablePoints,
                totalPointsEarned,
                soulXp,
                ultimateCooldownTicks,
                grantedMilestones);
    }

    /** Pure XP threshold formula for earning the next Skill Point. */
    public static int xpRequiredForNextPoint(int currentTotalPoints) {
        return BASE_XP_PER_POINT + Math.max(0, currentTotalPoints) * XP_SCALING_PER_POINT;
    }

    private static int computeSpentPoints(AnimeBranchId branch, int unlockedCount) {
        if (branch == null || unlockedCount <= 0) {
            return 0;
        }
        int spent = 0;
        int limit = Math.min(unlockedCount, SkillTreeCatalog.NODES_PER_BRANCH);
        for (int i = 0; i < limit; i++) {
            spent += SkillTreeCatalog.nodeCost(branch, i);
        }
        return spent;
    }

    // ===== QUERIES =====

    public String getChosenBranchId() {
        return chosenBranchId;
    }

    public AnimeBranchId getChosenBranch() {
        return AnimeBranchId.byId(chosenBranchId);
    }

    public boolean hasCommittedBranch() {
        return !chosenBranchId.isEmpty();
    }

    public int getUnlockedNodeCount() {
        return unlockedNodeCount;
    }

    public int getAvailablePoints() {
        return availablePoints;
    }

    public int getTotalPointsEarned() {
        return totalPointsEarned;
    }

    public int getSoulXp() {
        return soulXp;
    }

    public int getSoulXpToNextPoint() {
        return xpRequiredForNextPoint(totalPointsEarned);
    }

    public int getUltimateCooldownTicks() {
        return ultimateCooldownTicks;
    }

    public int getUltimateMaxCooldownTicks() {
        AnimeBranchId branch = getChosenBranch();
        return branch != null ? branch.cooldownTicks() : 0;
    }

    public boolean isBranchLocked(AnimeBranchId branch) {
        return branch != null && isBranchLocked(branch.id());
    }

    public boolean isBranchLocked(String branchId) {
        if (chosenBranchId.isEmpty()) {
            return false;
        }
        return !chosenBranchId.equals(branchId);
    }

    public boolean isNodeUnlocked(AnimeBranchId branch, int nodeIndex) {
        return branch != null
                && !chosenBranchId.isEmpty()
                && chosenBranchId.equals(branch.id())
                && nodeIndex >= 0
                && nodeIndex < unlockedNodeCount;
    }

    public boolean hasUnlockedCapstone() {
        return !chosenBranchId.isEmpty() && unlockedNodeCount >= SkillTreeCatalog.NODES_PER_BRANCH;
    }

    public boolean canUnlockNode(AnimeBranchId branch, int nodeIndex) {
        if (branch == null) {
            return false;
        }
        if (nodeIndex < 0 || nodeIndex >= SkillTreeCatalog.NODES_PER_BRANCH) {
            return false;
        }
        if (unlockedNodeCount >= SkillTreeCatalog.NODES_PER_BRANCH) {
            return false;
        }
        if (nodeIndex != unlockedNodeCount) {
            return false;
        }
        if (isBranchLocked(branch)) {
            return false;
        }
        int cost = SkillTreeCatalog.nodeCost(branch, nodeIndex);
        return availablePoints >= cost;
    }

    public Set<String> getGrantedMilestones() {
        return Collections.unmodifiableSet(grantedMilestones);
    }

    public boolean hasGrantedMilestone(String onceKey) {
        return onceKey != null && grantedMilestones.contains(onceKey);
    }

    // ===== MUTATIONS =====

    /**
     * Attempts to unlock {@code nodeIndex} on {@code branch}.
     *
     * <p>Enforces the Strict Commitment Lock (if another branch is already committed, returns
     * {@code false}), sequential node order ({@code nodeIndex == unlockedNodeCount}), and
     * sufficient available Skill Points. Unlocking Node 0 commits {@code chosenBranchId}.</p>
     */
    public boolean unlockNode(AnimeBranchId branch, int nodeIndex) {
        if (!canUnlockNode(branch, nodeIndex)) {
            return false;
        }
        int cost = SkillTreeCatalog.nodeCost(branch, nodeIndex);
        availablePoints -= cost;
        if (nodeIndex == 0) {
            chosenBranchId = branch.id();
        }
        unlockedNodeCount = nodeIndex + 1;
        return true;
    }

    /**
     * Executes a Reincarnation Seal reset: refunds 100% of {@code totalPointsEarned} into
     * {@code availablePoints}, unlocks all 12 branches, resets {@code unlockedNodeCount} and
     * {@code ultimateCooldownTicks} to {@code 0}, and preserves {@code soulXp},
     * {@code totalPointsEarned}, and {@code grantedMilestones}.
     *
     * @return total Skill Points now available after refund
     */
    public int resetWithReincarnationSeal() {
        this.availablePoints = this.totalPointsEarned;
        this.chosenBranchId = "";
        this.unlockedNodeCount = 0;
        this.ultimateCooldownTicks = 0;
        return this.availablePoints;
    }

    /**
     * Adds Soul XP and converts overflow into Skill Points along the
     * {@code 100 + totalPointsEarned * 35} curve up to {@value #MAX_TOTAL_POINTS} total SP.
     *
     * @return {@code true} if at least one new Skill Point was earned from this XP grant
     */
    public boolean addSoulXp(int amount) {
        if (amount <= 0 || totalPointsEarned >= MAX_TOTAL_POINTS) {
            return false;
        }
        long accumulated = (long) this.soulXp + (long) amount;
        boolean earnedPoint = false;
        while (totalPointsEarned < MAX_TOTAL_POINTS) {
            int required = getSoulXpToNextPoint();
            if (accumulated < required) {
                break;
            }
            accumulated -= required;
            totalPointsEarned++;
            availablePoints++;
            earnedPoint = true;
        }
        if (totalPointsEarned >= MAX_TOTAL_POINTS) {
            this.soulXp = 0;
        } else {
            this.soulXp = (int) Math.min(Integer.MAX_VALUE, accumulated);
        }
        return earnedPoint;
    }

    /**
     * Grants deduplicated bonus Skill Points keyed by {@code onceKey} (for first-time Rare/Epic/
     * Legendary/Godlike kills, Boss Milestones, and Mastery completions).
     *
     * <p>Survives Reincarnation Seal resets so milestones cannot be farmed repeatedly.</p>
     */
    public void grantBonusPoints(int amount, String onceKey) {
        if (amount <= 0 || onceKey == null || onceKey.isBlank()) {
            return;
        }
        if (!grantedMilestones.add(onceKey)) {
            return;
        }
        int headroom = Math.max(0, MAX_TOTAL_POINTS - totalPointsEarned);
        int granted = Math.min(amount, headroom);
        if (granted > 0) {
            totalPointsEarned += granted;
            availablePoints += granted;
        }
        if (totalPointsEarned >= MAX_TOTAL_POINTS) {
            soulXp = 0;
        }
    }

    public void setUltimateCooldownTicks(int ticks) {
        this.ultimateCooldownTicks = Math.max(0, ticks);
    }

    /** Decrements the Capstone cooldown by 1 tick when active. Returns {@code true} if changed. */
    public boolean tickUltimateCooldown() {
        if (ultimateCooldownTicks <= 0) {
            return false;
        }
        ultimateCooldownTicks--;
        return true;
    }
}
