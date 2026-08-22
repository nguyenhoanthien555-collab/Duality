package com.ember.duality.element.skill.circle;

import com.ember.duality.item.ElementCharmTier;

/**
 * How a Charm's rung reads on the circle it draws: the same figure inscribed harder, never a wider one.
 *
 * <p>{@link ElementCharmTier} moves four gameplay dimensions across the ladder and
 * {@code ElementSkillExecutor} already steps the cast flourish and its sound per rung, but the circle
 * itself was drawn from the {@link SpellCircleDefinition} alone. A Masterwork Charm and a Basic one
 * therefore produced byte-identical geometry, which made the most visible part of a cast the one part
 * that could not tell the player what they had built.
 *
 * <p>Three dimensions move here, and none of them is size. The radius reaching the client is the
 * skill's own area — {@code SpellCircleAnchor} takes it from the skill and {@code SkillTargetSelector}
 * resolves targets against the same anchor — so scaling the circle for a higher rung would draw a
 * promise the spell does not keep. What rises instead is line weight, fringe density and how fast the
 * layers counter-rotate: a heavier, busier, more urgent inscription inside the identical footprint.
 *
 * <p>The steps are deliberately small, for the reason the executor's own per-rung constants give:
 * five rungs have to stay distinguishable from one another while the top rung stays inside the
 * geometry budget the definitions were authored against. Every figure below is the amount added
 * <em>per rung above Basic</em>, so a Basic cast draws exactly what it drew before this existed.
 *
 * <p>Presentation only. Nothing here is read by the server, by target resolution or by any damage,
 * cooldown, mana or application path — deriving a look from a balance number would mean a retune of
 * one silently retuned the other.
 */
public final class SpellCircleRung {

    private SpellCircleRung() {}

    /** Stroke growth per rung: 1.00× at Basic through 1.16× at Masterwork. */
    private static final float STROKE_PER_RUNG = 0.04f;
    /** Fringe growth per rung, in ticks: 24 through 36 at the default authored count. */
    private static final int TICKS_PER_RUNG = 3;
    /** Counter-rotation growth per rung: 1.00× through 1.24×. */
    private static final float SPIN_PER_RUNG = 0.06f;

    /**
     * Rungs above Basic, clamped to the ladder.
     *
     * <p>Zero for a Basic Charm and for every cast carrying no Charm at all — a Sigil, a Ritual, an
     * Elemental Monster's spell — matching {@code ElementSkillContext.getCharmRung}, which reports the
     * bottom of the ladder rather than an absent rung so no caller has to special-case them.
     *
     * <p>The ceiling comes from {@link ElementCharmTier#rungCount()} rather than a literal, so adding a
     * sixth rung to the ladder widens this by itself instead of silently capping the new rung's look at
     * the old top.
     */
    public static int rungsAboveBasic(int rung) {
        int clamped = Math.max(1, Math.min(ElementCharmTier.rungCount(), rung));
        return clamped - 1;
    }

    /** Multiplier on the definition's authored stroke width. At least 1: a rung only ever adds weight. */
    public static float strokeMultiplier(int rung) {
        return 1.0f + STROKE_PER_RUNG * rungsAboveBasic(rung);
    }

    /** Multiplier on every layer's authored spin rate, preserving each layer's authored sign. */
    public static float spinMultiplier(int rung) {
        return 1.0f + SPIN_PER_RUNG * rungsAboveBasic(rung);
    }

    /**
     * Radial fringe count for this rung.
     *
     * <p>A definition that authored no fringe keeps none. The fringe is the one layer whose density can
     * rise without any claim about area — it is drawn inward from the boundary — but inventing one for a
     * circle whose author left it out would change that circle's identity rather than its intensity.
     */
    public static int tickCount(int baseTicks, int rung) {
        if (baseTicks <= 0) {
            return baseTicks;
        }
        return baseTicks + TICKS_PER_RUNG * rungsAboveBasic(rung);
    }
}
