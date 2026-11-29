package com.ember.duality.encounter;

/**
 * The single authority on the hidden hunters' ambush arithmetic — the C1 counterpart of
 * {@code ArbiterRules} and {@code ParryRules}.
 *
 * <p><strong>Why a rules class at all.</strong> The ambush gate is the whole point of this card:
 * "hour-15 players meet them and hour-2 players never do" is a claim about conjunctions of
 * conditions, not about any one system. Those conjunctions live here as pure functions so the
 * gating can be proven headless — the tracker only feeds it live values (milestone state, sky
 * darkness, Y position, stamps) and cannot get the logic wrong in a way the tests cannot see.
 *
 * <p><strong>Minecraft-free on purpose</strong> (the house AD6 pattern): no imports from
 * {@code net.minecraft} — in particular not {@code ThreatTier}, which drags in
 * {@code ChatFormatting}. The hunters' tiers and entity types are therefore strings here; the
 * registration lanes ({@code DefaultProfiles.registerHiddenHunterLore} and
 * {@code DefaultProfiles.registerHiddenHunterElites}) turn them into
 * {@code ThreatTier} and entity-type lookups, and the tests pin both sides of that hand-off.
 *
 * <p>The two hunters (doc 09's mid-game bridge, tasks/plan.md C1):
 * <ul>
 *   <li><strong>Lucen the Dawnblade</strong> — Light, LEGENDARY vindicator. A duel: her guard
 *       rises like the player's own (bone shield) and her blades reach any range (volley), so
 *       fleeing loses and turtling loses; standing and duelling wins — provided the player is not
 *       <em>Overloaded</em>, because the gauge's own penalties (−25% damage dealt, −15% speed)
 *       are exactly what a boosted duelist punishes. She is the mirror of the Arbiter's §7
 *       pressure.</li>
 *   <li><strong>Vesper the Duskbow</strong> — Dark, EPIC pillager. A skirmish that punishes
 *       stillness: her bolts find a stationary target at range, and the rot aura finds a melee
 *   camper up close. There is no safe distance — only motion. She is the mirror of Sacred
 *   Ground's opposite.</li>
 * </ul>
 */
public final class HiddenHunterRules {

    private HiddenHunterRules() {}

    // ===== IDENTITY (strings — Minecraft-free; DefaultProfiles owns the typed forms) =====

    /** The progression milestone that opens the gate: the player's first Legendary-band kill. */
    public static final String GATE_MILESTONE = "first_legendary_kill";

    /** Lucen's elite registry id, codex entry id, and loot-definition subject. */
    public static final String LUCEN_ID = "duality:lucen_the_dawnblade";
    /** Vesper's elite registry id, codex entry id, and loot-definition subject. */
    public static final String VESPER_ID = "duality:vesper_the_duskbow";

    /** Tier names as serialized by the elite/threat enums ({@code ThreatTier.name()}). */
    public static final String LUCEN_TIER = "LEGENDARY";
    public static final String VESPER_TIER = "EPIC";

    /** Entity types the hunters wear (resolved through the vanilla registry at manifest time). */
    public static final String LUCEN_TYPE = "minecraft:vindicator";
    public static final String VESPER_TYPE = "minecraft:pillager";

    /** The signature materials (ModItems registry names). */
    public static final String LUCEN_ITEM = "duality:dawnblade_sigil";
    public static final String VESPER_ITEM = "duality:dusk_fletching";

    /** The loot tag both hunters' definitions carry — {@code EliteProfile.getLootTags()}. */
    public static final String LOOT_TAG = "hidden_hunter";

    /** The encounter type the ambush registers under (data, not a code change — doc 05). */
    public static final String ENCOUNTER_TYPE = "duality:hidden";

    // ===== TUNING (defaults; the live values are config, section "hidden_hunters") =====

    /**
     * How often the tracker re-evaluates each player, in ticks. The ambush is checked on a cadence
     * rather than every tick so the chance below means "per window", not "per tick" — at 100 ticks
     * the default chance resolves to an expected wait of ~17 windows (~14 minutes of eligible play)
     * per player, which reads as an event rather than a schedule.
     */
    public static final int CHECK_INTERVAL_TICKS = 100;

    /** Nearest a hunter manifests from the quarry. Inside this the ambush reads as a teleport. */
    public static final int SPAWN_RING_MIN_BLOCKS = 14;
    /** Farthest a hunter manifests. Beyond this the announce and the first contact decouple. */
    public static final int SPAWN_RING_MAX_BLOCKS = 22;

    /**
     * Default minimum ticks between a player's ambushes. One and a half Minecraft days: long
     * enough that a lost duel does not chain into a second ambush while the player is still
     * bleeding, short enough that both hunters are met inside the card's hours-15–25 window.
     */
    public static final int DEFAULT_MIN_SPACING_TICKS = 36_000;

    /**
     * Default chance an eligible check window actually ambushes. Below 1.0 on purpose: the
     * exploration condition and the spacing are what make the ambush <em>lawful</em>; this roll is
     * what makes it <em>an event</em> rather than a timer the player can predict.
     */
    public static final double DEFAULT_AMBUSH_CHANCE = 0.30;

    /**
     * Default "sufficient depth" (D6): standing below this Y satisfies the exploration condition
     * without any need for nightfall. 0 is the deepslate boundary — a light condition that asks
     * for caves rather than for a specific Y, and that reads as depth in every dimension (the
     * Nether is mostly below it; the surface night branch carries the Overworld).
     */
    public static final int DEFAULT_DEPTH_Y = 0;

    /**
     * The sentinel in a player's spacing stamp meaning "never ambushed". Game time 0 predates any
     * possible ambush — the gate requires a Legendary kill, and no player kills a Legendary mob at
     * world tick 0 — so 0 is safe as "unset" and needs no separate boolean.
     */
    public static final long NEVER_AMBUSHED = 0L;

    // ===== GATE ARITHMETIC (pure — the headless contract) =====

    /**
     * The gate itself: no ambush before the player's first Legendary kill. The milestone is the
     * progression read ({@code ProgressionManager.hasMilestone}); this function exists so the
     * conjunction below has exactly one place to be wrong in.
     */
    public static boolean isGateOpen(boolean firstLegendaryKillEarned) {
        return firstLegendaryKillEarned;
    }

    /**
     * The light exploration condition (D6): the ambush needs either surface night or sufficient
     * depth. Night is the sky's word for "the hunters' hour"; depth below {@code depthY} is the
     * underground's. The two branches keep the ambush from gating on the clock alone — a player
     * who only mines still meets the hunters, one who only sunwalks does not.
     */
    public static boolean isExplorationConditionMet(boolean surfaceNight, double playerY, double depthY) {
        return surfaceNight || playerY < depthY;
    }

    /**
     * Spacing: at least {@code minSpacingTicks} game ticks since the player's last ambush.
     * A stamp of {@link #NEVER_AMBUSHED} always passes — the first ambush owes nothing.
     */
    public static boolean isSpacingRespected(long lastAmbushTick, long nowTick, int minSpacingTicks) {
        if (lastAmbushTick == NEVER_AMBUSHED) return true;
        return nowTick - lastAmbushTick >= minSpacingTicks;
    }

    /**
     * The never-both invariant: both hunters never stalk at once. The tracker enforces this by
     * refusing to manifest while any ambush is live; the function is the invariant the tests pin,
     * so a future change that lets two through fails a rule, not a playtest.
     */
    public static boolean neverBoth(boolean lucenActive, boolean vesperActive) {
        return !(lucenActive && vesperActive);
    }

    /**
     * The full ambush permission — every condition the card names, in one conjunction:
     * the Legendary-kill gate, the exploration condition, the spacing, the player being free
     * (not inside some other encounter), and no hunter already stalking anyone.
     */
    public static boolean canAmbush(boolean gateOpen, boolean explorationMet, boolean spacingRespected,
                                    boolean playerFree, boolean noHunterActive) {
        return gateOpen && explorationMet && spacingRespected && playerFree && noHunterActive;
    }

    /**
     * The chance roll. {@code roll} is the entity random's {@code [0, 1)} draw; chance 0 never
     * ambushes (a server owner's off switch) and chance 1 always does.
     */
    public static boolean passesAmbushRoll(double roll, double chance) {
        return roll < chance;
    }

    /**
     * Which hunter manifests. Defensive by design: if somehow one is already active the answer is
     * always the other — the pick itself cannot violate the never-both invariant even if a caller
     * skipped {@link #canAmbush}. With both free, the roll splits them evenly.
     */
    public static String pickHunter(double roll, boolean lucenActive, boolean vesperActive) {
        if (lucenActive) return VESPER_ID;
        if (vesperActive) return LUCEN_ID;
        return roll < 0.5 ? LUCEN_ID : VESPER_ID;
    }

    // ===== PLACEMENT ARITHMETIC =====

    /** An offset on the spawn ring. Pure trigonometry, pinned so the ring stays a ring. */
    public record RingOffset(double x, double z) {}

    /**
     * The offset from the quarry at {@code angleRadians} and {@code radiusBlocks}. The tracker
     * picks the angle freely; the radius comes from {@link #ringRadius}.
     */
    public static RingOffset ringOffset(double angleRadians, int radiusBlocks) {
        return new RingOffset(Math.cos(angleRadians) * radiusBlocks, Math.sin(angleRadians) * radiusBlocks);
    }

    /**
     * A radius on {@code [min, max]}, both inclusive, from a {@code [0, 1)} roll. Kept here rather
     * than inlined at the call site because the inclusive upper bound is easy to get subtly wrong
     * ({@code % (max - min)} silently never returns {@code max}).
     */
    public static int ringRadius(double roll, int min, int max) {
        if (max <= min) return min;
        return min + (int) (roll * (max - min + 1));
    }
}
