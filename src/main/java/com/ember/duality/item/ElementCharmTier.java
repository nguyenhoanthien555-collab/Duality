package com.ember.duality.item;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * The Element Charm upgrade ladder: Basic, Improved, Advanced, Superior, Masterwork.
 *
 * <p>Six dimensions move, and each one moves on every single rung. That is the point of the shape.
 * The ladder used to advance on two dimensions, one of which plateaued in pairs — {@code PLUS} and
 * {@code GREATER} shared an intensity bonus, as did {@code SUPERIOR} and {@code MASTERWORK} — so half
 * the upgrades bought nothing but a longer aura and a different name, and the top of the ladder felt
 * like the middle of it. The old test even asserted non-decreasing rather than increasing, which let
 * the plateau pass as intentional.
 *
 * <p>Three of the six are what the rung buys: how hard the elemental aura lands
 * ({@link #getIntensityBonus}), how long it persists ({@link #getDurationMultiplier}), and how big the
 * spell itself is ({@link #getPowerMultiplier}). One is uptime: {@link #getCooldownMultiplier}, the only
 * discount on the ladder. The remaining two are what the rung <em>costs</em>:
 * {@link #getManaCostMultiplier} and {@link #getCastTimeBonusTicks}.
 *
 * <p>{@link #getPowerMultiplier} exists because uptime and application were not enough. This ladder
 * deliberately omitted power for a while, on the reasoning that a damage multiplier would make the
 * Masterwork rung mandatory rather than desirable. In play that reasoning inverted: aura intensity and
 * duration are only legible on targets that survive long enough to wear the aura, and a cheaper, faster
 * cast of an identically-sized spell reads as no upgrade at all. All five rungs landed for the same
 * damage, so the ladder was four rungs of bookkeeping. Power is therefore a first-class dimension now —
 * modest per rung, compounding across the ladder, and applied to the skill's own authored magnitude
 * rather than to the resolved hit, so every existing per-spell multiplier (resistance, element matchup,
 * aura vulnerability, radial falloff) still composes on top of it exactly as it did before. See
 * {@code ElementSkillContext.scaledPower}, which is the single authority.
 *
 * <p>The two costs are what stop that power from being free, and they are the dimensions that most
 * recently changed direction. Mana used to be a <em>discount</em> that deepened with the rung, so a
 * Masterwork Charm hit 75% harder for 20% less mana — strictly better on every axis at once, which is
 * the definition of a mandatory upgrade rather than a desirable one. It is now a surcharge, and the
 * wind-up in {@link #getCastTimeBonusTicks} is its companion: a bigger spell asks for a bigger
 * commitment up front, and above Basic that commitment is long enough to be knocked out of.
 *
 * <p>The surcharge is deliberately shallower than the power gain, so the ratio
 * {@code power / mana} still rises on every rung — 1.000, 1.045, 1.082, 1.134, 1.207. An upgrade
 * therefore costs more per cast <em>and</em> buys more damage per point of mana, which is the shape the
 * ladder needs: each rung is a heavier, better-value commitment rather than a strictly cheaper one. A
 * rung that raised cost faster than power would be an upgrade the player pays materials to regret, so
 * that ratio is asserted in {@code ElementCharmTierTest} rather than left to inspection.
 *
 * <p>Tiers carry translation keys rather than display text. A prefix concatenated onto a base name
 * is only correct in languages that happen to put the adjective first, so each tier names a key that
 * takes the base Charm name as an argument and lets the translator decide the word order.
 */
public enum ElementCharmTier {
    BASIC(0, 1.00, 1.00, 1.00, 1.00, 0),
    IMPROVED(1, 1.15, 0.94, 1.10, 1.15, 4),
    ADVANCED(2, 1.30, 0.88, 1.22, 1.32, 8),
    SUPERIOR(3, 1.45, 0.82, 1.34, 1.52, 12),
    MASTERWORK(4, 1.60, 0.75, 1.45, 1.75, 16);

    private final int intensityBonus;
    private final double durationMultiplier;
    private final double cooldownMultiplier;
    private final double manaCostMultiplier;
    private final double powerMultiplier;
    private final int castTimeBonusTicks;

    ElementCharmTier(int intensityBonus, double durationMultiplier,
                     double cooldownMultiplier, double manaCostMultiplier,
                     double powerMultiplier, int castTimeBonusTicks) {
        this.intensityBonus = intensityBonus;
        this.durationMultiplier = durationMultiplier;
        this.cooldownMultiplier = cooldownMultiplier;
        this.manaCostMultiplier = manaCostMultiplier;
        this.powerMultiplier = powerMultiplier;
        this.castTimeBonusTicks = castTimeBonusTicks;
    }

    /**
     * Translation key for this tier's item name, taking the base Charm name as {@code %s}.
     *
     * @return the key, or null for {@link #BASIC}, which shows the base name unchanged
     */
    @Nullable
    public String getNameKey() {
        return this == BASIC ? null : "item.duality.charm.tier." + name().toLowerCase(Locale.ROOT);
    }

    /**
     * Translation key for this tier's elemental-application tooltip line.
     *
     * @return the key, or null for {@link #BASIC}, whose aura is the unmodified baseline
     */
    @Nullable
    public String getApplicationKey() {
        return this == BASIC ? null : "tooltip.duality.charm.application." + name().toLowerCase(Locale.ROOT);
    }

    /** Translation key for this tier's own name, used on the tooltip's rung line. Never null. */
    public String getTierNameKey() {
        return "tooltip.duality.charm.rung." + name().toLowerCase(Locale.ROOT);
    }

    /** This tier's position on the ladder, counting from 1. */
    public int getRung() {
        return ordinal() + 1;
    }

    /** How many rungs the ladder has. */
    public static int rungCount() {
        return values().length;
    }

    /**
     * Absolute probability that a single chest roll lands <em>above</em> Basic, whichever rung it picks.
     *
     * <p>A slice of the roll rather than a rate of its own, which is what stops it multiplying: the
     * above-Basic outcomes divide these 2.5 percentage points between them by weight, so adding a rung to
     * the ladder redistributes this budget instead of enlarging it.
     */
    public static final float ABOVE_BASIC_CHEST_CHANCE = 0.025F;

    /**
     * Relative weight of this rung inside the above-Basic slice of a chest roll.
     *
     * <p>Deliberately not a constructor field alongside the six combat dimensions. Those six describe what
     * a rung <em>is</em> once a player holds it; this describes how a player comes to hold it, and folding
     * an acquisition rate into the same tuple would invite {@code ElementCharmTierTest}'s
     * every-dimension-advances walk to read it as a seventh dimension that has to rise with the rung —
     * when the entire point is that it falls.
     *
     * <p>{@link #BASIC} weighs nothing here because it is not in this slice at all: it is the remainder of
     * the roll, below the above-Basic cut. {@link #MASTERWORK} weighs nothing because it is craft-only —
     * {@code ElementCharmUpgradeRecipe} is its sole route, and a chest that could hand one over would make
     * the top of the ladder findable rather than earned. Every other weight is strictly less than the rung
     * below it, so the absolute probability of a rung falls monotonically all the way up:
     * 5% Basic, 1.5% Improved, 0.75% Advanced, 0.25% Superior, 0% Masterwork at the shipped 7.5% budget.
     */
    public int getChestLootWeight() {
        return switch (this) {
            case BASIC -> 0;
            case IMPROVED -> 60;
            case ADVANCED -> 30;
            case SUPERIOR -> 10;
            case MASTERWORK -> 0;
        };
    }

    /** Sum of {@link #getChestLootWeight()} across the ladder, i.e. the above-Basic slice's denominator. */
    public static int chestLootWeightTotal() {
        int total = 0;
        for (ElementCharmTier tier : values()) {
            total += tier.getChestLootWeight();
        }
        return total;
    }

    /**
     * Resolves one chest roll into the single Charm rung it yields, or null when it yields none.
     *
     * <p>This is the whole of the Charm chest distribution, and it is here rather than in
     * {@code AddElementCharmsModifier} for one reason: that class extends a Forge {@code LootModifier} and
     * needs a {@code LootContext} and a live item registry, so nothing headless can execute it. This enum
     * carries no Forge types, so the numbers a player actually experiences are under test rather than
     * restated in a test's own copy of the arithmetic.
     *
     * <p>{@code roll} is one {@code nextFloat()} in {@code [0, 1)} and it decides everything, which is what
     * makes two Charms out of one chest unrepresentable rather than merely unlikely:
     * <ul>
     *   <li>{@code roll >= totalChance} — no Charm;</li>
     *   <li>{@code roll < }{@link #ABOVE_BASIC_CHEST_CHANCE} — an above-Basic rung, chosen by where the
     *       roll sits inside that slice against {@link #getChestLootWeight()};</li>
     *   <li>otherwise — {@link #BASIC}.</li>
     * </ul>
     * The three cases partition the roll, so the per-rung probabilities sum to exactly the aggregate
     * rather than to more than it — the arithmetic that seven independent per-element rolls got wrong.
     *
     * @param roll        a uniform value in {@code [0, 1)}
     * @param totalChance total probability that this roll yields a Charm of any rung
     * @return the rung to drop, or null for no Charm
     */
    @Nullable
    public static ElementCharmTier chestLootTier(float roll, float totalChance) {
        // NaN-safe by construction: a NaN roll fails both comparisons and drops nothing, rather than
        // sliding into the above-Basic slice the way a bare "roll < cut" test would.
        if (!(roll >= 0.0F) || !(roll < totalChance)) {
            return null;
        }

        float aboveBasicCut = Math.min(ABOVE_BASIC_CHEST_CHANCE, totalChance);
        if (roll >= aboveBasicCut) {
            return BASIC;
        }

        int total = chestLootWeightTotal();
        if (total <= 0) {
            // No upper rung is obtainable at all; the slice collapses into Basic rather than dropping
            // nothing, so a zeroed weight table cannot silently delete part of the drop rate.
            return BASIC;
        }

        // The same roll, rescaled onto the weight table. Double arithmetic because the slice is small
        // enough that a float division would quantise the rung boundaries visibly.
        double scaled = (double) roll / aboveBasicCut * total;
        int cumulative = 0;
        ElementCharmTier last = BASIC;
        for (ElementCharmTier tier : values()) {
            int weight = tier.getChestLootWeight();
            if (weight <= 0) {
                continue;
            }
            cumulative += weight;
            last = tier;
            if (scaled < cumulative) {
                return tier;
            }
        }
        // Only reachable if float rounding puts scaled exactly at the top of the table.
        return last;
    }

    /** Extra elemental-application intensity this tier adds on top of the skill's own. */
    public int getIntensityBonus() {
        return intensityBonus;
    }

    /** Multiplier on how long the elemental application persists. Always at least 1. */
    public double getDurationMultiplier() {
        return durationMultiplier;
    }

    /**
     * Multiplier on the cast skill's cooldown. At most 1, so a Charm can only ever shorten a cooldown.
     *
     * <p>Applied where the cooldown is actually set rather than where the cast is accepted, so a
     * channelled skill is scaled on the tick it resolves and an interrupted channel is not scaled at all.
     */
    public double getCooldownMultiplier() {
        return cooldownMultiplier;
    }

    /**
     * Multiplier on the cast skill's mana cost. At least 1, so a Charm above Basic always costs more.
     *
     * <p>A surcharge, not a discount, and that direction is the whole balance of the upper ladder. While
     * this was a discount a Masterwork Charm hit 75% harder, applied a deeper aura for longer, came back
     * off cooldown a quarter sooner <em>and</em> cost a fifth less mana: better on every axis with nothing
     * given up, which makes the top rung mandatory rather than desirable and leaves nothing for the tiers
     * below it to be good at.
     *
     * <p>The surcharge rises more slowly than {@link #getPowerMultiplier}, so damage per point of mana
     * still improves on every rung. An upgrade is therefore a heavier commitment per cast that pays
     * better for the mana it spends — not a strictly more expensive way to cast the same spell.
     *
     * <p>The surcharged figure is what gets charged, and it is also what gets refunded when a channel ends
     * without resolving. Charging a surcharge and refunding the list price would silently drain a player
     * every time a Ritual was interrupted, which is why the refund path keys off the amount actually
     * recorded rather than off {@code skill.getManaCost()}.
     */
    public double getManaCostMultiplier() {
        return manaCostMultiplier;
    }

    /**
     * Multiplier on the magnitude a cast skill actually resolves for. At least 1, so a Charm can only
     * ever make a spell stronger.
     *
     * <p>This is the dimension that makes the ladder felt rather than merely read. It is applied to the
     * skill's <em>authored</em> magnitude — the datapack's damage or heal figure — and not to the number
     * that finally reaches {@code hurt()}. Everything a spell already scales by afterwards (equipment
     * bonus, target resistance, the element-pair matchup, aura vulnerability, radial falloff) therefore
     * composes on top unchanged, so no spell-specific behaviour is overridden and a target immune to the
     * element stays immune at Masterwork.
     *
     * <p>The steps are ~15% per rung and compound to +75% at the top. Small enough per rung that no
     * single upgrade trivialises an encounter, large enough that each one is measurable on a health bar,
     * which is the failure the flat ladder had: five rungs that all hit for the same number.
     */
    public double getPowerMultiplier() {
        return powerMultiplier;
    }

    /**
     * Extra ticks of wind-up this tier adds before the spell it casts resolves. Never negative.
     *
     * <p>Additive rather than a multiplier, and that is forced by the data rather than a preference. Every
     * one of the nine skills a Charm can cast is authored {@code "cast_time_ticks": 0} and
     * {@code "is_instant": true}, so a multiplier on the authored cast time would resolve to zero on
     * precisely the skills this ladder governs — the dimension would exist on paper and be unobservable in
     * play. A flat tick count is the only form that can be felt here.
     *
     * <p>Zero at {@link #BASIC}, which is what keeps the shipped baseline exactly as it was: a Basic Charm
     * stays instant, and so does every Sigil and Ritual, since those are registered at BASIC and the
     * ladder does not apply to them. Only the rungs the player pays materials for take on a wind-up, and
     * at 4 ticks per rung the top of the ladder commits for 0.8 seconds.
     *
     * <p>A wind-up is not merely a delay: above Basic a Charm cast becomes a real channel, which means it
     * telegraphs with a spell circle and can be interrupted out of. That is the intended cost — the
     * bigger the spell, the more of a window the target gets to punish it — and it is why the mana
     * charged for an above-Basic cast has to come back cleanly when the channel breaks. See
     * {@code ElementSkillContext.scaleCastTimeTicks} for how the flag and the bonus combine.
     */
    public int getCastTimeBonusTicks() {
        return castTimeBonusTicks;
    }

    @Nullable
    public ElementCharmTier next() {
        int nextOrdinal = ordinal() + 1;
        return nextOrdinal < values().length ? values()[nextOrdinal] : null;
    }
}
