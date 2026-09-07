package com.ember.duality.item;

import com.ember.duality.threat.ThreatTier;

/**
 * Every decision Soulreaper makes, with none of Minecraft in it.
 *
 * <p>The reason this is a class of its own and not private methods on {@link SoulreaperItem}: an execute is the
 * one mechanic in the mod where being off by a rounding error is the difference between a boss dying and a boss
 * living, and an item class cannot be class-initialised in a plain JUnit run -- {@code Registries.<clinit>} needs
 * a game bootstrap that Forge's own {@code NetworkHooks} then fails inside. So the arithmetic that has to be
 * proven lives here, where a test can call it, and {@link SoulreaperItem} holds only the parts that need a
 * server: reading the tag, killing the entity, sending the popup.
 *
 * <h2>Why the threshold is integer permille and not a float</h2>
 * The specified table has to land exactly: five souls is 7.5%, and a target sitting on exactly 7.5% health must
 * die. Written as {@code 0.05f + 0.005f * souls} it does not -- {@code 0.005f} is not representable, five of them
 * sum to 0.074999996, and a target at a computed 0.075000003 survives a threshold it is supposed to be standing
 * on. Storing the threshold as an integer number of thousandths and comparing
 * {@code health * 1000 <= maxHealth * permille} in {@code double} makes every row of the table exact, because
 * both sides are then products of small integers with float-exact healths.
 */
public final class SoulreaperRules {

    /** Soul Reaped stacks the weapon can hold. */
    public static final int MAX_SOULS = 10;

    /** Execute threshold with no souls, in thousandths of the target's own maximum health. */
    public static final int BASE_PERMILLE = 50;

    /** Threshold added per soul, in thousandths -- half a percentage point. */
    public static final int PERMILLE_PER_SOUL = 5;

    /** Threshold at a full board of souls, in thousandths. */
    public static final int MAX_PERMILLE = BASE_PERMILLE + PERMILLE_PER_SOUL * MAX_SOULS;

    /** The lowest threat tier whose death is worth a soul. */
    public static final ThreatTier MINIMUM_SOUL_TIER = ThreatTier.LEGENDARY;

    /** Health the wielder recovers on a successful execute. */
    public static final float SOUL_HEAL = 4f;

    /** What one evaluation of a hit decided. */
    public enum Outcome {
        /** Nothing to execute: already dead, already executed this death, or no health to read. */
        NO_TARGET,
        /** Alive and above the threshold. The hit is an ordinary hit. */
        ABOVE_THRESHOLD,
        /** At or below the threshold. The target dies now. */
        EXECUTE
    }

    /** The one-shot flag that makes an execute unrepeatable, however many times the hook fires. */
    public interface VictimState {

        boolean isExecuted();

        void markExecuted();
    }

    /** What an execute does once it has been decided. Split out so the ordering can be tested. */
    public interface ExecuteSink {

        /** The floating "Executed" text above the target. Called exactly once per execute. */
        void announce();

        /** The kill itself. Called exactly once per execute, and always after {@link #announce()}. */
        void kill();
    }

    private SoulreaperRules() {
    }

    /** {@code souls} brought inside {@code [0, MAX_SOULS]}. */
    public static int clampSouls(int souls) {
        return souls < 0 ? 0 : Math.min(MAX_SOULS, souls);
    }

    /**
     * One kill, one soul.
     *
     * <p>Clamps its input as well as its output, so a tag hand-edited to 400 souls yields 10 rather than 401.
     */
    public static int gainSoul(int souls) {
        return clampSouls(clampSouls(souls) + 1);
    }

    /** The execute threshold at {@code souls}, in thousandths of the target's maximum health. */
    public static int thresholdPermille(int souls) {
        return BASE_PERMILLE + PERMILLE_PER_SOUL * clampSouls(souls);
    }

    /** The execute threshold at {@code souls} as a fraction, for tooltips. */
    public static float threshold(int souls) {
        return thresholdPermille(souls) / 1000f;
    }

    /** The execute threshold at {@code souls} as whole or tenths of a percent, for tooltips. */
    public static String thresholdPercent(int souls) {
        int permille = thresholdPermille(souls);
        return permille % 10 == 0 ? String.valueOf(permille / 10) : String.format("%.1f", permille / 10.0);
    }

    /**
     * Whether a target on {@code currentHealth} of {@code maxHealth} is inside the execute threshold.
     *
     * <p>Current health, never maximum: the numerator is what the target has left at the instant of the swing.
     * Compared with {@code <=} so a target standing exactly on the threshold dies, which is the row of the
     * specified table that a naive {@code <} gets wrong.
     */
    public static boolean isExecutable(float currentHealth, float maxHealth, int souls) {
        if (maxHealth <= 0f || currentHealth <= 0f) {
            return false;
        }
        return (double) currentHealth * 1000.0 <= (double) maxHealth * thresholdPermille(souls);
    }

    /**
     * What this hit does, given the target's live health and the souls on the weapon.
     *
     * <p>{@code alreadyExecuted} is the guard against a duplicated hook: {@code hurtEnemy} is not the only path
     * that can reach a target in a tick, and an execute that ran twice would send two popups for one death.
     */
    public static Outcome evaluate(boolean targetAlive, boolean alreadyExecuted,
                                   float currentHealth, float maxHealth, int souls) {
        if (!targetAlive || alreadyExecuted) {
            return Outcome.NO_TARGET;
        }
        if (maxHealth <= 0f || currentHealth <= 0f) {
            return Outcome.NO_TARGET;
        }
        return isExecutable(currentHealth, maxHealth, souls) ? Outcome.EXECUTE : Outcome.ABOVE_THRESHOLD;
    }

    /**
     * Which of a swing's two decision points executed, if either.
     *
     * <p>A swing is not one moment. The blade arrives before the target's health changes, and the health changes
     * before anything downstream can read the result, so an execute has two chances to fire and the code that
     * drives it has to be able to say which one did.
     */
    public enum Hook {
        /** Neither point fired: above the threshold before the hit, and still above it afterwards. */
        NONE,
        /** The target was already inside the window when the swing started. */
        PRE_HIT,
        /** The target was above the window and this hit's damage brought it inside. */
        POST_HIT
    }

    /** {@code currentHealth} once {@code appliedDamage} has come off it, floored at zero. */
    public static float healthAfter(float currentHealth, float appliedDamage) {
        float remaining = currentHealth - appliedDamage;
        return remaining < 0f ? 0f : remaining;
    }

    /**
     * The whole of one swing, decided in one place.
     *
     * <p>This is the arithmetic half of the fix for "execute only happens sometimes". The bug was never in the
     * threshold: it was that the only execute check in the mod lived in {@code hurtEnemy}, and vanilla's
     * {@code Player.attack} calls {@code hurtEnemy} only inside {@code if (flag5)}, where
     * {@code flag5 = target.hurt(source, amount)}. {@code LivingEntity.hurt} returns {@code false} on four
     * separate paths -- the ten-tick invulnerability gate ({@code invulnerableTime > 10 && amount <= lastHurt}),
     * {@code isInvulnerableTo}, {@code isDeadOrDying}, and a cancelled {@code LivingAttackEvent} -- and on every
     * one of them the execute check was simply never reached. Duality's own damage-over-time, reaction and skill
     * damage all go through {@code hurt} and all set {@code invulnerableTime = 20}, so on a boss that is burning
     * or bleeding a large share of Soulreaper swings landed in the gate and silently skipped the execute. That is
     * the "sometimes".
     *
     * <p>So the decision is taken twice, and this method is the model of both. {@code PRE_HIT} is checked first
     * and answers from the health the target already has, which is what makes it immune to every one of those
     * four paths -- it is decided before {@code hurt} is called at all. {@code POST_HIT} covers the swing that
     * pushes a target from above the window into it, and is only reachable when damage actually landed.
     *
     * <p>A killing blow deliberately yields {@link Hook#NONE}: {@link #healthAfter} floors at zero and
     * {@link #isExecutable} refuses health of zero, so a target the hit simply killed is a normal death with no
     * execute and no popup, not an execute that happened to coincide with one.
     *
     * @param healthBeforeHit the target's health at the moment the swing started
     * @param damageLanded    whether the hit actually reduced health -- false when vanilla swallowed it
     * @param appliedDamage   the final amount, after armour, enchantments and absorption
     */
    public static Hook resolveStrike(boolean targetAlive, boolean alreadyExecuted,
                                     float healthBeforeHit, float maxHealth, int souls,
                                     boolean damageLanded, float appliedDamage) {
        if (!targetAlive || alreadyExecuted) {
            return Hook.NONE;
        }
        if (isExecutable(healthBeforeHit, maxHealth, souls)) {
            return Hook.PRE_HIT;
        }
        if (!damageLanded) {
            return Hook.NONE;
        }
        return isExecutable(healthAfter(healthBeforeHit, appliedDamage), maxHealth, souls)
                ? Hook.POST_HIT
                : Hook.NONE;
    }

    /**
     * Decide, and if the answer is yes, mark the victim and drive the sink once.
     *
     * <p>The flag is set <em>before</em> the sink is touched, not after. Killing the target is a re-entrant act
     * -- it fires {@code LivingDeathEvent}, which the mod listens to in several places -- and a flag written
     * afterwards would be written too late to stop anything that re-entered in between.
     *
     * @return whether the target was executed by this call
     */
    public static boolean tryExecute(VictimState victim, boolean targetAlive,
                                     float currentHealth, float maxHealth, int souls, ExecuteSink sink) {
        Outcome outcome = evaluate(targetAlive, victim.isExecuted(), currentHealth, maxHealth, souls);
        if (outcome != Outcome.EXECUTE) {
            return false;
        }
        victim.markExecuted();
        sink.announce();
        sink.kill();
        return true;
    }

    /**
     * Whether this death is worth a soul.
     *
     * <p>Three gates. {@code alreadyCredited} stops a second invocation of the death hook paying twice for one
     * corpse. {@code killerHoldsSoulreaper} is what makes a kill somebody else landed worth nothing. And the tier
     * gate excludes Epic and below, so only Legendary and Godlike pay.
     *
     * <h2>Why there is no longer a boss gate</h2>
     * There used to be a fourth gate, {@code victimIsBoss}, on the reasoning that an elite mob which rolled
     * Legendary rarity is not a boss and should not pay. The reasoning was sound and the gate was still wrong,
     * because of what it resolved to in practice: {@code BossAPI.isBoss} answers from
     * {@code BossRegistry.byEntityType}, and that map is filled by the two-argument {@code register} at exactly
     * three call sites -- the Ender Dragon, the Warden and the Wither. Content-defined bosses come in through
     * {@code ContentLoader} on the by-id overload, so none of them is {@code isBoss}. Worse,
     * {@code ThreatRegistry.PREDEFINED} rates those same three entities Legendary and nothing anywhere in the mod
     * calls {@code ThreatRegistry.register}, so the conjunction of the two gates was satisfiable by three entities
     * in the game and a Godlike kill could never pay at all. The specification asks for a threat-tier rule --
     * Legendary and Godlike pay one soul, everything below pays nothing -- so the tier is the whole of the rule.
     * If elite rarity ever needs excluding it belongs in {@code ThreatAPI.getTier}, which is the thing that
     * decides the tier, and not in a second unrelated registry consulted alongside it.
     */
    public static boolean grantsSoul(ThreatTier victimTier,
                                     boolean killerHoldsSoulreaper, boolean alreadyCredited) {
        if (alreadyCredited || !killerHoldsSoulreaper) {
            return false;
        }
        return victimTier != null && victimTier.isAtLeast(MINIMUM_SOUL_TIER);
    }
}
