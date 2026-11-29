package com.ember.duality.relic.memory;

import com.ember.duality.relic.DialogueDB;

/**
 * C2's memory-revelation arithmetic, proven headless — the contract {@code HiddenHunterRules},
 * {@code ArbiterRules} and {@code ParryRules} already have, extended to the Relic's memories.
 *
 * <p>The card's central promise is a conjunction of vetoes: a memory revelation is rare (a
 * per-player spacing between beats), never spoken mid-combat (it waits for the quiet after),
 * and never the first voice in a session (it lets the framework's own login lines settle).
 * Every one of those lives here as a pure function, so the promise is testable without a
 * world — the driver ({@code RelicMemoryWhisper}) can only be wrong about <em>feeding</em>
 * these functions (that wiring is pinned in {@code RelicMemoryWiringTest}), never about the
 * logic itself.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 03_RELIC_PERSONALITY.md §7 (what the Relic remembers), §8 (the Four Ages the affinity
 * beats climb), §10.2 (the world-place memories) and the Law of Silence: the beats are rare
 * or they are nothing.
 * tasks/plan.md C2 — thresholds 40/60/80, the 6000-tick spacing, never in combat, never
 * displacing a higher-priority line.
 */
public final class RelicMemoryRules {

    private RelicMemoryRules() {}

    /**
     * The affinity thresholds whose crossings owe a revelation, ascending. Doc 03 §8: they sit
     * between the voice framework's own 25/50/75/100 milestones, so a revelation is always a
     * second, quieter voice on the bond — never the milestone's own line.
     */
    public static final int[] MEMORY_THRESHOLDS = {40, 60, 80};

    /**
     * Default ticks between memory beats — the Law of Silence made numeric. Config-driven
     * ({@code relic_memory.cooldown_ticks}); 0 keeps the beats but drops the spacing.
     */
    public static final int DEFAULT_MEMORY_COOLDOWN_TICKS = 6000;

    /**
     * A hurt counts as "recent combat" while its age is inside this window. 100 ticks = 5
     * seconds — long enough that the boss the player just felled counts, short enough that
     * walking away ends the fight.
     */
    public static final int DEFAULT_COMBAT_WINDOW_TICKS = 100;

    /**
     * A session's first ticks belong to the framework's own login lines (the affinity
     * milestone bracket fires on tick one). A revelation waits out the grace so it never lands
     * in the same breath — or dies unseen on the milestone's category cooldown.
     */
    public static final int DEFAULT_LOGIN_GRACE_TICKS = 100;

    /**
     * Sentinels for "no memory spoken yet" / "never hurt". Compared by identity BEFORE any
     * arithmetic, because {@code now - Long.MIN_VALUE} overflows into nonsense.
     */
    public static final long NEVER_BEAT = Long.MIN_VALUE;
    public static final long NEVER_HURT = Long.MIN_VALUE;

    /** The Nether moment's worldmemory event id — world-persistent, recorded only when the
     *  revelation is actually spoken. */
    public static final String NETHER_EVENT_ID = "relic_memory_nether";

    /** The boss-victory moments' worldmemory event ids, one per caliber. Same contract as the
     *  Nether id: recorded only when the line is spoken. */
    public static final String BOSS_EASY_EVENT_ID = "relic_memory_boss_easy";
    public static final String BOSS_HARD_EVENT_ID = "relic_memory_boss_hard";
    public static final String BOSS_EXTREME_EVENT_ID = "relic_memory_boss_extreme";

    /** The boss band boundaries mirror {@code RelicWhisper}'s own kill lane (strictly greater
     *  at both floors), so a memory beat lands on exactly the kills the victory commentary
     *  already speaks of. */
    public static final float BOSS_EASY_HP_FLOOR = 0.7f;
    public static final float BOSS_HARD_HP_FLOOR = 0.3f;

    /**
     * The threshold whose crossing owes a revelation: the highest one the affinity has reached
     * that the mark has not already covered. 0 means nothing is owed. The mark advances only
     * when a beat actually fires, so a revelation deferred by combat is a revelation delayed,
     * never lost.
     */
    public static int crossedThreshold(int affinity, int mark) {
        int highest = 0;
        for (int threshold : MEMORY_THRESHOLDS) {
            if (affinity >= threshold && mark < threshold) {
                highest = Math.max(highest, threshold);
            }
        }
        return highest;
    }

    /**
     * The revelation owed by a threshold. An unknown threshold is a wiring bug — fail loudly
     * rather than silently speak the wrong memory.
     */
    public static DialogueDB.Trigger triggerForThreshold(int threshold) {
        return switch (threshold) {
            case 40 -> DialogueDB.Trigger.RELIC_MEMORY_AFFINITY_40;
            case 60 -> DialogueDB.Trigger.RELIC_MEMORY_AFFINITY_60;
            case 80 -> DialogueDB.Trigger.RELIC_MEMORY_AFFINITY_80;
            default -> throw new IllegalArgumentException("no memory threshold " + threshold);
        };
    }

    /**
     * A hurt stamp is "recent" while its age sits in {@code [0, window)}. A stamp from the
     * future is a clock running backwards — not consent, same ruling as the hunters' spacing.
     */
    public static boolean isRecentHurt(long stamp, long now) {
        if (stamp == NEVER_HURT) return false;
        long age = now - stamp;
        return age >= 0 && age < DEFAULT_COMBAT_WINDOW_TICKS;
    }

    /**
     * In combat while either side of the last exchange is still recent — hurt by a mob, or the
     * mob the player hurt. Felling the boss counts; walking away for five seconds does not.
     */
    public static boolean isInCombat(long hurtByStamp, long hurtAtStamp, long now) {
        return isRecentHurt(hurtByStamp, now) || isRecentHurt(hurtAtStamp, now);
    }

    /**
     * The beat spacing has elapsed at exactly the interval, not one tick before. NEVER_BEAT
     * owes nothing, and a clock running backwards does not count as elapsed.
     */
    public static boolean isCooldownElapsed(long lastBeatAt, long now, int cooldownTicks) {
        if (lastBeatAt == NEVER_BEAT) return true;
        long gap = now - lastBeatAt;
        return gap >= 0 && gap >= cooldownTicks;
    }

    /** The session has settled once the login grace has passed. */
    public static boolean isSessionSettled(long sessionStart, long now) {
        long age = now - sessionStart;
        return age >= 0 && age >= DEFAULT_LOGIN_GRACE_TICKS;
    }

    /** The conjunction: every condition can veto the revelation on its own. */
    public static boolean shouldFireMemoryBeat(boolean pending, boolean inCombat,
                                               boolean cooldownElapsed, boolean sessionSettled) {
        return pending && !inCombat && cooldownElapsed && sessionSettled;
    }

    /**
     * The boss-victory band of a kill: above 70% health left is EASY, above 30% is HARD, the
     * rest is EXTREME — {@code RelicWhisper}'s own lane, so the memory speaks of the same
     * calibers the victory commentary names.
     */
    public static DialogueDB.Trigger bossMomentTrigger(float killerHpPct) {
        if (killerHpPct > BOSS_EASY_HP_FLOOR) return DialogueDB.Trigger.RELIC_MEMORY_BOSS_EASY;
        if (killerHpPct > BOSS_HARD_HP_FLOOR) return DialogueDB.Trigger.RELIC_MEMORY_BOSS_HARD;
        return DialogueDB.Trigger.RELIC_MEMORY_BOSS_EXTREME;
    }

    /** The worldmemory event id of a boss-victory band. Recorded only when the revelation is
     *  actually spoken, so a beat that never finds a quiet moment is still owed by the next
     *  kill of that band. */
    public static String bossMomentEventId(float killerHpPct) {
        if (killerHpPct > BOSS_EASY_HP_FLOOR) return BOSS_EASY_EVENT_ID;
        if (killerHpPct > BOSS_HARD_HP_FLOOR) return BOSS_HARD_EVENT_ID;
        return BOSS_EXTREME_EVENT_ID;
    }
}
