package com.ember.duality.boss;

import net.minecraft.resources.ResourceLocation;

/**
 * Identifies a boss's current gameplay phase.
 *
 * BossPhase is an identifier, not a behavior. It tells other systems
 * what phase the boss is in so they can react — music transitions,
 * arena changes, dialogue triggers, loot tables. The boss entity
 * itself defines what each phase means mechanically.
 *
 * Phases are ResourceLocation-keyed for extensibility. Future bosses
 * can define any number of named phases. The four canonical phases
 * are provided as constants for the standard progression.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §6 — Phase Design
 */
public final class BossPhase {

    private BossPhase() {}

    /** Standard phase progression constants. */
    public static final ResourceLocation PHASE_1 = new ResourceLocation("duality", "phase_1");
    public static final ResourceLocation PHASE_2 = new ResourceLocation("duality", "phase_2");
    public static final ResourceLocation PHASE_3 = new ResourceLocation("duality", "phase_3");
    public static final ResourceLocation FINAL   = new ResourceLocation("duality", "final");

    /** Special phases. */
    public static final ResourceLocation PRE_FIGHT  = new ResourceLocation("duality", "pre_fight");
    public static final ResourceLocation TRANSITION = new ResourceLocation("duality", "transition");
    public static final ResourceLocation DEFEATED   = new ResourceLocation("duality", "defeated");

    /** Returns the next standard phase, or FINAL if already at max. */
    public static ResourceLocation nextStandard(ResourceLocation current) {
        if (PHASE_1.equals(current)) return PHASE_2;
        if (PHASE_2.equals(current)) return PHASE_3;
        if (PHASE_3.equals(current)) return FINAL;
        return FINAL;
    }

    /** Returns true if this is one of the standard numbered phases. */
    public static boolean isStandardPhase(ResourceLocation phase) {
        return PHASE_1.equals(phase) || PHASE_2.equals(phase)
                || PHASE_3.equals(phase) || FINAL.equals(phase);
    }
}
