package com.ember.duality.element.skill;

import com.ember.duality.element.skill.circle.SpellCircleAnchor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Immutable context object capturing all environmental, spatial, and entity state during skill invocation.
 */
public record ElementSkillContext(
        @Nonnull LivingEntity caster,
        @Nullable LivingEntity target,
        @Nonnull Level level,
        @Nonnull Vec3 position,
        long currentTick,
        @Nonnull RandomSource random,
        @Nonnull Difficulty difficulty,
        @Nonnull CompoundTag additionalMetadata
) {
    public static final String APPLICATION_INTENSITY_BONUS_KEY = "duality:application_intensity_bonus";
    public static final String APPLICATION_DURATION_MULTIPLIER_KEY = "duality:application_duration_multiplier";
    public static final String COOLDOWN_MULTIPLIER_KEY = "duality:cooldown_multiplier";
    public static final String MANA_COST_MULTIPLIER_KEY = "duality:mana_cost_multiplier";
    public static final String POWER_MULTIPLIER_KEY = "duality:power_multiplier";
    public static final String CAST_TIME_BONUS_KEY = "duality:cast_time_bonus_ticks";
    public static final String CHARM_RUNG_KEY = "duality:charm_rung";
    public static final String CIRCLE_ANCHOR_KEY = "duality:spell_circle_anchor";
    public static final String FALLOFF_EPICENTRE_KEY = "duality:falloff_epicentre";
    public static final String FALLOFF_RADIUS_KEY = "duality:falloff_radius";
    public ElementSkillContext {
        Objects.requireNonNull(caster, "Caster entity cannot be null");
        Objects.requireNonNull(level, "Level cannot be null");
        Objects.requireNonNull(position, "Position cannot be null");
        Objects.requireNonNull(random, "RandomSource cannot be null");
        Objects.requireNonNull(difficulty, "Difficulty cannot be null");
        additionalMetadata = additionalMetadata == null ? new CompoundTag() : additionalMetadata.copy();
    }

    public static ElementSkillContext of(@Nonnull LivingEntity caster, @Nullable LivingEntity target) {
        Vec3 pos = target != null ? target.position() : caster.position();
        return new ElementSkillContext(
                caster,
                target,
                caster.level(),
                pos,
                caster.level().getGameTime(),
                caster.getRandom(),
                caster.level().getDifficulty(),
                new CompoundTag()
        );
    }

    /**
     * Carries item-originated aura modifiers through the existing skill and projectile pipelines
     * without changing their public execution signatures.
     */
    public ElementSkillContext withElementalApplication(int intensityBonus, double durationMultiplier) {
        CompoundTag metadata = additionalMetadata.copy();
        metadata.putInt(APPLICATION_INTENSITY_BONUS_KEY, Math.max(0, intensityBonus));
        metadata.putDouble(APPLICATION_DURATION_MULTIPLIER_KEY, Math.max(1.0, durationMultiplier));
        return new ElementSkillContext(caster, target, level, position, currentTick, random, difficulty, metadata);
    }

    public int getApplicationIntensityBonus() {
        return Math.max(0, additionalMetadata.getInt(APPLICATION_INTENSITY_BONUS_KEY));
    }

    public double getApplicationDurationMultiplier() {
        double multiplier = additionalMetadata.contains(APPLICATION_DURATION_MULTIPLIER_KEY)
                ? additionalMetadata.getDouble(APPLICATION_DURATION_MULTIPLIER_KEY) : 1.0;
        return Math.max(1.0, multiplier);
    }

    /**
     * Carries the equipped Charm's uptime modifiers through the same metadata channel as the aura
     * modifiers above, for the same reason: no execution signature changes.
     *
     * <p>Kept separate from {@link #withElementalApplication} rather than folded into it. That method is
     * also called by {@code ElementSkillCastManager} to stack the perfect-channel reward on top of
     * whatever the Charm contributed, and it overwrites the two keys it owns; widening it would force
     * that call site to carry and re-state efficiency values it has no opinion about. Distinct keys mean
     * the two can be chained in either order without either clobbering the other.
     *
     * <p>The two are clamped in <em>opposite</em> directions, which is why they cannot share a clamp even
     * though they share a stamping call. A Charm may only ever shorten a cooldown, so the cooldown
     * multiplier is clamped to {@code (0, 1]}. A Charm above Basic always costs <em>more</em> mana, so the
     * mana multiplier is clamped to {@code [1, ∞)}. Sharing one clamp is what previously forced the mana
     * dimension to be a discount: the clamp physically could not express a surcharge, so a Masterwork
     * Charm was better on every axis at once with nothing given up.
     */
    public ElementSkillContext withCharmEfficiency(double cooldownMultiplier, double manaCostMultiplier) {
        CompoundTag metadata = additionalMetadata.copy();
        metadata.putDouble(COOLDOWN_MULTIPLIER_KEY, clampDiscount(cooldownMultiplier));
        metadata.putDouble(MANA_COST_MULTIPLIER_KEY, clampSurcharge(manaCostMultiplier));
        return new ElementSkillContext(caster, target, level, position, currentTick, random, difficulty, metadata);
    }

    /** Cooldown multiplier from the equipped Charm, or 1 for casts that carry none. */
    public double getCooldownMultiplier() {
        return additionalMetadata.contains(COOLDOWN_MULTIPLIER_KEY)
                ? clampDiscount(additionalMetadata.getDouble(COOLDOWN_MULTIPLIER_KEY)) : 1.0;
    }

    /** Mana-cost multiplier from the equipped Charm, or 1 for casts that carry none. */
    public double getManaCostMultiplier() {
        return additionalMetadata.contains(MANA_COST_MULTIPLIER_KEY)
                ? clampSurcharge(additionalMetadata.getDouble(MANA_COST_MULTIPLIER_KEY)) : 1.0;
    }

    /**
     * A skill's cooldown after this cast's Charm discount.
     *
     * <p>Floors at one tick whenever the skill had any cooldown at all: rounding a short cooldown down
     * to zero would turn a discount into a removal, and a zero here reads to
     * {@code ElementSkillCooldownManager} as "no cooldown to set".
     */
    public int scaledCooldownTicks(int baseTicks) {
        return scaleCooldownTicks(baseTicks, getCooldownMultiplier());
    }

    /** A skill's mana cost after this cast's Charm surcharge. */
    public double scaledManaCost(double baseCost) {
        return scaleManaCost(baseCost, getManaCostMultiplier());
    }

    /**
     * The rounding used everywhere a cooldown is discounted, exposed so a tooltip can quote the number
     * the executor will actually set rather than re-deriving it and drifting by a tick.
     */
    public static int scaleCooldownTicks(int baseTicks, double cooldownMultiplier) {
        if (baseTicks <= 0) {
            return baseTicks;
        }
        return Math.max(1, (int) Math.round(baseTicks * clampDiscount(cooldownMultiplier)));
    }

    /** Companion to {@link #scaleCooldownTicks}, for the same reason. */
    public static double scaleManaCost(double baseCost, double manaCostMultiplier) {
        return baseCost <= 0.0 ? baseCost : baseCost * clampSurcharge(manaCostMultiplier);
    }

    /**
     * Carries the equipped Charm's power multiplier on the same metadata channel as everything else the
     * Charm contributes.
     *
     * <p>Kept as its own key beside the efficiency pair rather than folded into
     * {@link #withCharmEfficiency} for the reason given there: the two are stamped by different callers
     * and clamped in opposite directions, and distinct keys mean either can be applied without the other
     * having to restate a value it has no opinion about. {@code ProjectileCollisionHandler} in particular
     * rebuilds a context at impact and re-stamps only what the projectile carried.
     *
     * <p>Clamped to {@code [1, ∞)}. A Charm may make a spell stronger, never weaker: a rung that reduced
     * damage would be an upgrade the player pays materials to regret, and a non-finite multiplier would
     * propagate a NaN into a damage figure.
     */
    public ElementSkillContext withCharmPower(double powerMultiplier) {
        CompoundTag metadata = additionalMetadata.copy();
        metadata.putDouble(POWER_MULTIPLIER_KEY, clampPower(powerMultiplier));
        return new ElementSkillContext(caster, target, level, position, currentTick, random, difficulty, metadata);
    }

    /** Power multiplier from the equipped Charm, or 1 for casts that carry none. */
    public double getPowerMultiplier() {
        return additionalMetadata.contains(POWER_MULTIPLIER_KEY)
                ? clampPower(additionalMetadata.getDouble(POWER_MULTIPLIER_KEY)) : 1.0;
    }

    /**
     * The magnitude an effect should actually resolve for, after this cast's Charm power.
     *
     * <p>The single authority for the Charm ladder reaching a spell's outcome, and deliberately narrow in
     * what it takes: an effect's <em>authored</em> magnitude, meaning the datapack's damage or heal figure
     * before any of the per-hit multipliers a spell already applies. Called at the top of each magnitude
     * calculation rather than applied to the pipeline as a whole, because the pipeline also carries
     * knockback, status and presentation steps — a blanket multiplier there would scale a knockback
     * strength and double-dip the aura intensity that {@link #getApplicationIntensityBonus} already
     * ladders.
     *
     * <p>A Sigil, a Ritual and a monster's spell arrive with no stamp and multiply by exactly 1, so this
     * is inert for every cast that is not a Charm cast.
     */
    public double scaledPower(double baseMagnitude) {
        return scalePower(baseMagnitude, getPowerMultiplier());
    }

    /** Companion to {@link #scaleManaCost}, exposed so a tooltip can quote the figure the effect will use. */
    public static double scalePower(double baseMagnitude, double powerMultiplier) {
        return baseMagnitude <= 0.0 ? baseMagnitude : baseMagnitude * clampPower(powerMultiplier);
    }

    /**
     * Carries the wind-up the equipped Charm's tier adds before its spell resolves.
     *
     * <p>A flat tick count rather than a multiplier, because every skill a Charm can cast is authored with
     * a cast time of zero and an instant flag: a multiplier would resolve to zero on exactly the skills
     * this is meant to slow down. See {@code ElementCharmTier.getCastTimeBonusTicks}.
     *
     * <p>Floored at zero. A negative bonus would let a rung cast faster than the authored skill, which is
     * a different dimension from this one and belongs to the cooldown discount.
     */
    public ElementSkillContext withCharmCastTime(int bonusTicks) {
        CompoundTag metadata = additionalMetadata.copy();
        metadata.putInt(CAST_TIME_BONUS_KEY, Math.max(0, bonusTicks));
        return new ElementSkillContext(caster, target, level, position, currentTick, random, difficulty, metadata);
    }

    /** Wind-up ticks the casting Charm's tier adds, or 0 for every cast that carries none. */
    public int getCastTimeBonusTicks() {
        return Math.max(0, additionalMetadata.getInt(CAST_TIME_BONUS_KEY));
    }

    /**
     * How long this cast actually channels for, given the skill's authored cast time and instant flag.
     *
     * <p>The single authority on whether a cast channels at all. A return of zero means the cast resolves
     * on the tick it is made; anything above zero means it goes through {@code ElementSkillCastManager},
     * telegraphs a circle, and can be interrupted out of.
     */
    public int scaledCastTimeTicks(int baseTicks, boolean instant) {
        return scaleCastTimeTicks(baseTicks, instant, getCastTimeBonusTicks());
    }

    /**
     * Companion to {@link #scaledCastTimeTicks}, exposed so a tooltip can quote the wind-up the executor
     * will actually impose.
     *
     * <p>An authored instant skill contributes no base time at all — the flag is authored intent, and a
     * dash or a reflex counter should not inherit a wind-up from a Ritual's authoring. It can still be
     * given one by a Charm rung, which is the whole point: at Basic the bonus is zero and the skill stays
     * exactly as instant as it shipped, and above Basic the player has bought a bigger spell and pays for
     * it with a window the target can punish.
     *
     * <p>A non-instant skill keeps its authored channel and the bonus is added on top, so a Ritual held at
     * Basic — which every Ritual is, being registered at that rung — channels for precisely the ticks its
     * datapack asked for.
     */
    public static int scaleCastTimeTicks(int baseTicks, boolean instant, int bonusTicks) {
        int bonus = Math.max(0, bonusTicks);
        return instant ? bonus : Math.max(0, baseTicks) + bonus;
    }

    /**
     * Which rung of the Charm ladder cast this, on the same metadata channel as everything else the
     * Charm contributes.
     *
     * <p>Carried separately from the efficiency multipliers because it is not one: the multipliers are
     * what the rung <em>does</em> to the numbers, and this is what the rung <em>is</em>. Presentation
     * needs the ordinal — a Masterwork cast is louder and throws a wider flourish than a Basic one — and
     * deriving it back out of a multiplier would tie the look of a cast to the balance of it, so that
     * retuning a cooldown would silently retune a particle count.
     */
    public ElementSkillContext withCharmRung(int rung) {
        CompoundTag metadata = additionalMetadata.copy();
        metadata.putInt(CHARM_RUNG_KEY, Math.max(1, rung));
        return new ElementSkillContext(caster, target, level, position, currentTick, random, difficulty, metadata);
    }

    /**
     * The casting Charm's rung, or 1 for every cast that carries none.
     *
     * <p>One rather than zero: a Sigil, a Ritual and a monster's spell all arrive here without a Charm,
     * and the bottom of the ladder is the correct presentation for them — not an absent rung that a
     * caller would have to special-case at every use.
     */
    public int getCharmRung() {
        return Math.max(1, additionalMetadata.getInt(CHARM_RUNG_KEY));
    }

    /**
     * Clamp for a multiplier that may only ever fall — currently the cooldown alone.
     *
     * <p>A zero or negative multiplier would erase the cooldown outright, turning a discount into a
     * removal, and a NaN would propagate silently into a tick count.
     */
    private static double clampDiscount(double multiplier) {
        if (!Double.isFinite(multiplier) || multiplier <= 0.0) {
            return 1.0;
        }
        return Math.min(1.0, multiplier);
    }

    /**
     * Mirror of {@link #clampDiscount} for a multiplier that may only ever rise — the mana surcharge.
     *
     * <p>Separate from {@link #clampPower} despite identical arithmetic, because they guard opposite
     * intentions: one stops an upgrade being made free, the other stops it being made weak. Folding them
     * together would mean a future change to what a Charm may do to a cost silently changing what it may
     * do to a damage figure.
     */
    private static double clampSurcharge(double multiplier) {
        if (!Double.isFinite(multiplier)) {
            return 1.0;
        }
        return Math.max(1.0, multiplier);
    }

    /**
     * Mirror of {@link #clampDiscount} for a multiplier that may only ever rise.
     *
     * <p>Below one is clamped up rather than rejected, so a mistuned datapack or a future rung cannot turn
     * an upgrade into a penalty, and a non-finite value reads as the baseline instead of poisoning a
     * damage figure with NaN.
     */
    private static double clampPower(double multiplier) {
        if (!Double.isFinite(multiplier)) {
            return 1.0;
        }
        return Math.max(1.0, multiplier);
    }

    /**
     * Locks where this cast's spell circle sits, resolved once on the server when the cast begins.
     *
     * <p>Threaded through metadata for the same reason as the aura modifiers above: no execution
     * signature changes. {@code SkillTargetSelector} prefers this anchor over a fresh aim raycast for
     * AREA skills, so a channeled spell lands on the ground its circle was drawn on rather than
     * wherever the caster happens to be looking when the channel ends.
     */
    public ElementSkillContext withCircleAnchor(@Nonnull SpellCircleAnchor anchor) {
        Objects.requireNonNull(anchor, "Circle anchor cannot be null");
        CompoundTag metadata = additionalMetadata.copy();
        metadata.put(CIRCLE_ANCHOR_KEY, anchor.toTag());
        return new ElementSkillContext(caster, target, level, position, currentTick, random, difficulty, metadata);
    }

    /** The locked circle anchor, or null for casts that were never anchored. */
    @Nullable
    public SpellCircleAnchor getCircleAnchor() {
        return additionalMetadata.contains(CIRCLE_ANCHOR_KEY)
                ? SpellCircleAnchor.fromTag(additionalMetadata.getCompound(CIRCLE_ANCHOR_KEY))
                : null;
    }

    /**
     * Records the blast this cast resolved as, so damage can fall off from its centre.
     *
     * <p>Stamped by the caller that performed the radial selection, never derived here: the epicentre and
     * the radius have to be the ones the selector used, or a victim it accepted at the rim could measure
     * past the end of the curve. {@code DamageEffect} is the consumer, through {@code RadialFalloff}.
     *
     * <p>Deliberately absent from a lingering field's context. A field is a volume you are standing in and
     * it pulses on everything inside it evenly; only a blast propagating out from a point has a near and a
     * far. Nothing needs to strip this for that to hold — the field is registered with the unstamped
     * context the cast arrived with.
     */
    public ElementSkillContext withRadialFalloff(@Nonnull Vec3 epicentre, double radius) {
        Objects.requireNonNull(epicentre, "Falloff epicentre cannot be null");
        CompoundTag metadata = additionalMetadata.copy();
        CompoundTag point = new CompoundTag();
        point.putDouble("x", epicentre.x);
        point.putDouble("y", epicentre.y);
        point.putDouble("z", epicentre.z);
        metadata.put(FALLOFF_EPICENTRE_KEY, point);
        metadata.putDouble(FALLOFF_RADIUS_KEY, Math.max(0.0, radius));
        return new ElementSkillContext(caster, target, level, position, currentTick, random, difficulty, metadata);
    }

    /** Centre of the blast this cast resolved as, or null for every cast that is not one. */
    @Nullable
    public Vec3 getFalloffEpicentre() {
        if (!additionalMetadata.contains(FALLOFF_EPICENTRE_KEY)) {
            return null;
        }
        CompoundTag point = additionalMetadata.getCompound(FALLOFF_EPICENTRE_KEY);
        return new Vec3(point.getDouble("x"), point.getDouble("y"), point.getDouble("z"));
    }

    /**
     * Radius the falloff runs across, or 0 when this cast carries no blast.
     *
     * <p>Zero is the "no falloff" reading rather than an error: a radius that arrived non-finite or
     * negative must leave damage exactly as it was instead of dividing into it.
     */
    public double getFalloffRadius() {
        double radius = additionalMetadata.getDouble(FALLOFF_RADIUS_KEY);
        return Double.isFinite(radius) && radius > 0.0 ? radius : 0.0;
    }
}
