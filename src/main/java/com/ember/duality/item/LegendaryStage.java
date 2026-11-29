package com.ember.duality.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Upgrade stage for the two Legendary weapons, stored on the weapon's own stack NBT.
 *
 * <p>An <em>absent</em> tag reads as Stage 1, which is the point: every Eclipse Blade and Aethernox
 * Bow already crafted before this existed keeps working and keeps its Stage 1 behaviour without any
 * migration step. Upgrading writes the tag onto a copy of the original stack, so durability,
 * enchantments and a custom name all survive the forge.
 *
 * <p>Stage lives on the item rather than in a side table because the weapon is the thing that was
 * upgraded — it can be dropped, traded, stored in a shulker and put in an ender chest, and the stage
 * has to travel with it. The Design Bible is explicit that these weapons are upgraded, not replaced
 * by a second better item, so there is one registered id per weapon and the stage rides along.
 */
public final class LegendaryStage {

    /** As crafted. Also what an untagged stack reports. */
    public static final int STAGE_BASE = 1;
    /** Second forge: Eclipse takes a branch, Aethernox becomes Resonant. */
    public static final int STAGE_ADVANCED = 2;
    /** Final forge: Eclipse Absolute / Aethernox Eternal. */
    public static final int STAGE_ABSOLUTE = 3;

    /** Eclipse Stage 2 branches. The bow has no branch and leaves this empty. */
    public static final String BRANCH_HOLY = "holy";
    public static final String BRANCH_UNHOLY = "unholy";

    private static final String TAG_STAGE = "DualityStage";
    private static final String TAG_BRANCH = "DualityBranch";

    private LegendaryStage() {}

    /** Clamped to the known range so a hand-edited or future tag cannot select behaviour that does not exist. */
    public static int of(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return STAGE_BASE;
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG_STAGE)) return STAGE_BASE;
        int stage = tag.getInt(TAG_STAGE);
        if (stage < STAGE_BASE) return STAGE_BASE;
        return Math.min(stage, STAGE_ABSOLUTE);
    }

    /** {@link #BRANCH_HOLY}, {@link #BRANCH_UNHOLY}, or empty for unbranched stacks. */
    public static String branchOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        CompoundTag tag = stack.getTag();
        return tag == null ? "" : tag.getString(TAG_BRANCH);
    }

    public static boolean isHolyBranch(@Nullable ItemStack stack) {
        return BRANCH_HOLY.equals(branchOf(stack));
    }

    public static boolean isUnholyBranch(@Nullable ItemStack stack) {
        return BRANCH_UNHOLY.equals(branchOf(stack));
    }

    /**
     * A single-count copy of {@code base} carrying the new stage.
     *
     * @param branch the branch to write, or {@code null} to keep whatever branch {@code base} already
     *               carries — Stage 3 inherits the branch it was forged from rather than discarding it.
     */
    public static ItemStack upgrade(ItemStack base, int stage, @Nullable String branch) {
        ItemStack out = base.copy();
        out.setCount(1);
        CompoundTag tag = out.getOrCreateTag();
        tag.putInt(TAG_STAGE, stage);
        if (branch != null && !branch.isEmpty()) {
            tag.putString(TAG_BRANCH, branch);
        }
        return out;
    }
}
