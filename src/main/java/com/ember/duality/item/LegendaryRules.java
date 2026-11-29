package com.ember.duality.item;

/**
 * The tuned numbers and the arithmetic on them for the eight Legendaries that are not Soulreaper.
 *
 * <p>Same reason {@link SoulreaperRules} exists: an item class drags {@code Registries} in behind it and cannot
 * be class-initialised in a plain JUnit run, so a passive whose only home is an item class can be read but never
 * exercised. Everything here is arithmetic over primitives, which means every buff below is a number a test can
 * call rather than a number a test can grep for. The item classes keep their public constants as aliases of these
 * so tooltips, other systems and the existing benchmarks keep compiling, but this file is the single place any of
 * them is actually written down.
 *
 * <h2>What the balance pass held fixed</h2>
 * Base damage, attack speed, attack range and rarity are untouched on all eight -- they are what the tier ladder
 * is priced against, and moving them would move every comparison at once. Every buff here is to a passive: how
 * often it fires, how much it pays, how long it lasts, or how many targets it reaches.
 */
public final class LegendaryRules {

    private LegendaryRules() {
    }

    /**
     * Leviathan Fang -- repeated attacks on one target, and a payout that scales with how big the target is.
     *
     * <p>The old shape was eight hits for a flat 18 true damage on a 8-second cooldown, which is 18 damage
     * whether the thing being ground down is a chicken or a Godlike boss. That is backwards for a weapon whose
     * whole identity is outlasting something durable: against the chicken the 18 is overkill it never needed,
     * and against the boss it is a rounding error on a health bar in the hundreds.
     *
     * <p>So the payout is now a floor plus a slice of the target's own maximum health, capped. Six hits instead
     * of eight and a 6-second cooldown instead of 8 mean the cycle actually completes inside a real fight; the
     * cap is what stops the slice from turning a thousand-health boss into a two-swing kill. It is still true
     * damage delivered periodically -- not a damage multiplier on the weapon, which is the thing this weapon is
     * explicitly not.
     */
    public static final class Leviathan {

        /** Hits on one target, by one wielder, before the strike lands. */
        public static final int HITS_TO_PROC = 6;

        /** Floor of the strike, in true damage. */
        public static final float TRUE_DAMAGE_BASE = 18f;

        /** Slice of the target's maximum health added to the floor. */
        public static final float MAX_HEALTH_FRACTION = 0.06f;

        /**
         * Ceiling on the whole strike.
         *
         * <p>60, which is where a 700-health target stops paying more. Without it the slice is an execute in
         * disguise against the mod's own scaled bosses, and Soulreaper is the weapon that executes.
         */
        public static final float TRUE_DAMAGE_CAP = 60f;

        /** Ticks before the strike can land again, per wielder. */
        public static final int COOLDOWN_TICKS = 120;

        /**
         * Ticks a hit counter survives without being added to.
         *
         * <p>Must stay shorter than {@link #COOLDOWN_TICKS}. That inequality is what makes the count the real
         * requirement: if the window outlasted the cooldown, hits would bank through the lockout and the strike
         * would land on the first swing after it every time, with nothing sustained about it.
         */
        public static final int WINDOW_TICKS = 100;

        private Leviathan() {
        }

        /** True damage the strike deals against a target whose maximum health is {@code targetMaxHealth}. */
        public static float deepWound(float targetMaxHealth) {
            float scaled = TRUE_DAMAGE_BASE + MAX_HEALTH_FRACTION * Math.max(0f, targetMaxHealth);
            return Math.min(TRUE_DAMAGE_CAP, scaled);
        }

        /**
         * Whether the swing that produced {@code hits} spends the count.
         *
         * <p>Both halves, in the order the item asks them: the count has to be full <em>and</em> the wielder's
         * lockout has to be up. A hit that fills the count while the lockout is still running deliberately
         * does not proc and deliberately does not clear -- see {@link #COOLDOWN_TICKS}.
         */
        public static boolean procs(int hits, boolean cooldownReady) {
            return hits >= HITS_TO_PROC && cooldownReady;
        }

        /** Whether the swing that produced {@code hits} is the one before the payoff, and so tells. */
        public static boolean readyTell(int hits) {
            return hits == HITS_TO_PROC - 1;
        }
    }

    /**
     * Stormchain -- charge saved across hits, spent as one arc through a crowd.
     *
     * <p>The old chain was four targets at 8 damage falling off 30% a jump: 20.3 total spread over four mobs,
     * for five or six hits of charge and a 5-second lockout. Two mobs of that is 13.6, which is one ordinary
     * swing. A weapon that saves up for six hits has to pay more than a swing.
     *
     * <p>Six targets, 12 a jump, 20% falloff instead of 30%, a wider jump so the chain does not die on the
     * second link, and a 4-second lockout. That is 44.3 across a full chain -- meaningful crowd pressure, and
     * still worth less than Thunderheart's single-target payoff, which is the line that keeps the two apart.
     * Charge gain per hit is deliberately unchanged: how long the weapon takes to arm is its identity.
     */
    public static final class Stormchain {

        /** Charge a full bar holds. */
        public static final int CHARGE_FULL = 100;

        /** Charge gained per hit, low end. */
        public static final int CHARGE_PER_HIT_MIN = 10;

        /** Charge gained per hit, high end. */
        public static final int CHARGE_PER_HIT_MAX = 25;

        /** Ticks after a discharge in which no charge is banked. */
        public static final int COOLDOWN_TICKS = 80;

        /** Links in the chain, the struck target included. */
        public static final int MAX_TARGETS = 6;

        /** Damage the first link takes. */
        public static final float CHAIN_BASE_DAMAGE = 12f;

        /** What each further link keeps of the link before it. */
        public static final float CHAIN_FALLOFF = 0.8f;

        /** How far the arc will reach for its next link, in blocks. */
        public static final double CHAIN_JUMP_RANGE = 6.5;

        private Stormchain() {
        }

        /** Damage the link at index {@code link} takes, counting the struck target as link 0. */
        public static float linkDamage(int link) {
            if (link < 0) {
                return 0f;
            }
            float damage = CHAIN_BASE_DAMAGE;
            for (int i = 0; i < link; i++) {
                damage *= CHAIN_FALLOFF;
            }
            return damage;
        }
    }

    /**
     * Thunderheart -- charge to full, then one strike that is worth having waited for.
     *
     * <p>Charge gain, the 100-point bar, the reset on release, the range and the swing timing are all left
     * exactly as they were: that architecture is the weapon. What was wrong was only the payoff. Twelve damage
     * after five hits of build-up is less than one ordinary swing of the same weapon, so the correct play with
     * the old numbers was to ignore the mechanic and keep swinging.
     *
     * <p>22 instead of 12, and the Light it leaves behind lasts 5 seconds instead of 3. Intensity is untouched,
     * because that feeds the element reaction system and is not this item's number to move.
     */
    public static final class Thunderheart {

        /** Energize a full bar holds. */
        public static final int ENERGIZE_FULL = 100;

        /** Energize gained per hit, low end. */
        public static final int ENERGIZE_PER_HIT_MIN = 10;

        /** Energize gained per hit, high end. */
        public static final int ENERGIZE_PER_HIT_MAX = 25;

        /** Damage the armed strike deals through the swing's own invulnerability window. */
        public static final float ENERGIZED_DAMAGE = 22f;

        /** Ticks of Light the armed strike leaves on the target. */
        public static final int LIGHT_DURATION = 100;

        /** Light intensity applied by the armed strike. Not this item's number to change. */
        public static final int LIGHT_INTENSITY = 1;

        private Thunderheart() {
        }

        /** Fewest hits that can fill a bar, at the top of the gain range. */
        public static int fastestHitsToFull() {
            return (ENERGIZE_FULL + ENERGIZE_PER_HIT_MAX - 1) / ENERGIZE_PER_HIT_MAX;
        }

        /** Most hits a bar can take, at the bottom of the gain range. */
        public static int slowestHitsToFull() {
            return (ENERGIZE_FULL + ENERGIZE_PER_HIT_MIN - 1) / ENERGIZE_PER_HIT_MIN;
        }

        /** The bar a hit leaves, from the one it found, clamped to the range the stack can hold. */
        public static int energizeAfterHit(int before, int gained) {
            return clamp(Math.max(0, before) + Math.max(0, gained));
        }

        /** Whether a bar reading {@code energize} is armed -- full is armed, and stays armed. */
        public static boolean armed(int energize) {
            return energize >= ENERGIZE_FULL;
        }

        /**
         * The bar a spend leaves.
         *
         * <p>Zero, not {@code before - ENERGIZE_FULL}. Filling the bar past 100 banks nothing: the overflow
         * from the hit that armed it is spent along with the rest, so the ramp is the same length every time
         * regardless of how the last hit rolled.
         */
        public static int energizeAfterSpend() {
            return 0;
        }

        /**
         * Whether the hit that moved the bar from {@code before} to {@code after} is the one that arms it.
         *
         * <p>The tell fires on the transition, once. A bar that was already full stays armed and does not
         * re-announce itself on every subsequent charge hit -- which is why {@code before} is a parameter and
         * not just {@code after}: {@link #armed(int)} alone cannot tell the arming hit from the ones after it.
         */
        public static boolean armedTell(int before, int after) {
            return armed(after) && !armed(before);
        }

        /**
         * Whether the spend applies its Light.
         *
         * <p>Read after the strike lands, so a killing blow is the normal case rather than the exception. An
         * effect applied to something that is already dead is silently dropped by the element system, but it
         * still costs a capability lookup and, more to the point, an element on a corpse is a state no other
         * part of the mod produces.
         */
        public static boolean appliesLight(boolean targetAlive) {
            return targetAlive;
        }

        /** The bar clamped to {@code 0..}{@link #ENERGIZE_FULL}. */
        private static int clamp(int energize) {
            return Math.max(0, Math.min(ENERGIZE_FULL, energize));
        }
    }

    /**
     * Astral Fang -- the sustained-damage Light weapon, paid for by how much Light the wielder is carrying.
     *
     * <p>Its stacks are not earned in the fight; they are how many active Light items the wielder has equipped,
     * which makes it the one Legendary that rewards committing to a faction rather than to a rotation. The old
     * rates made that commitment nearly free to ignore: five Light items bought +25% attack speed and +17.5%
     * damage, and the on-hit Light was a single point.
     *
     * <p>+40% speed and +25% physical at a full board, and an on-hit Light worth 3.25 instead of 1. All of it
     * continuous -- no window, no cooldown, nothing to burst with -- which is what keeps it distinct from the
     * three Light weapons that all pay out in one moment.
     */
    public static final class AstralFang {

        /** Active Light items that count. */
        public static final int MAX_STACKS = 5;

        /** Attack speed added per stack. */
        public static final float SPEED_PER_STACK = 0.08f;

        /** Attack damage added per stack. */
        public static final float PHYSICAL_PER_STACK = 0.05f;

        /** How much each stack adds to the on-hit Light damage. */
        public static final float LIGHT_PER_STACK = 0.06f;

        /** On-hit Light damage before stacks. */
        public static final float LIGHT_ON_HIT = 2.5f;

        /** Ticks of Light left on the target by every hit. */
        public static final int LIGHT_DURATION = 60;

        /** Light intensity applied on hit. */
        public static final int LIGHT_INTENSITY = 1;

        private AstralFang() {
        }

        /** {@code stacks} brought inside the board. */
        public static int clampStacks(int stacks) {
            return Math.max(0, Math.min(MAX_STACKS, stacks));
        }

        /** Attack speed bonus at {@code stacks}, as a fraction. */
        public static float speedBonus(int stacks) {
            return SPEED_PER_STACK * clampStacks(stacks);
        }

        /** Attack damage bonus at {@code stacks}, as a fraction. */
        public static float physicalBonus(int stacks) {
            return PHYSICAL_PER_STACK * clampStacks(stacks);
        }

        /** On-hit Light damage at {@code stacks}. */
        public static float lightOnHit(int stacks) {
            return LIGHT_ON_HIT * (1f + LIGHT_PER_STACK * clampStacks(stacks));
        }
    }

    /**
     * Umbral Edge -- a Darkness strike that is worth more the closer the target is to finished.
     *
     * <p>The scaling shape is kept, because it is the assassination fantasy: the bonus is a function of health
     * the target has already lost, so the weapon is at its weakest opening a fight and at its strongest closing
     * one. What changes is that closing a fight is now worth something. 4-to-14 on a 4-second cooldown was a
     * strike the wielder could not feel; 7-to-25 on a 3-second cooldown is one they can.
     *
     * <p>Deliberately still conditional. There is no floor bonus that applies at full health, so this never
     * becomes an unconditional damage multiplier on a weapon that already swings fast.
     */
    public static final class Umbral {

        /** Strike damage against a target at full health. */
        public static final float BASE = 7f;

        /** Extra strike damage at the moment the target has nothing left. */
        public static final float MAX_BONUS = 18f;

        /** Ticks before the strike can land again, per wielder. */
        public static final int COOLDOWN_TICKS = 60;

        /** Ticks of concealment a kill grants. */
        public static final int CONCEAL_TICKS = 50;

        /** Ticks a wielder's claim on a target survives, for kill credit on concealment. */
        public static final int RECENT_TICKS = 100;

        private Umbral() {
        }

        /** Strike damage against a target missing {@code missingFraction} of its health. */
        public static float strikeDamage(float missingFraction) {
            float clamped = Math.max(0f, Math.min(1f, missingFraction));
            return BASE + MAX_BONUS * clamped;
        }

        /**
         * Whether a death pays this wielder their conceal.
         *
         * <p>Two ways to have a claim on a corpse, because {@code SwordItem.hurtEnemy} runs <em>after</em> the
         * swing's own damage has resolved. A wielder who softened the target on an earlier swing left a mark
         * and is found by the reverse lookup; a wielder who killed a full-health target in one blow never got
         * to write a mark at all, because {@code LivingDeathEvent} fires inside {@code hurt} and so precedes
         * the {@code hurtEnemy} that would have written it. Marking pre-damage instead was rejected: it would
         * mark on swings the target's invulnerability window absorbs, which is not what a mark means.
         *
         * <p>{@code alreadyRewarded} is what keeps the two paths from paying twice. A wielder who marked the
         * target <em>and</em> landed the killing blow is the common case, not the corner one, and concealing
         * them twice would restamp the window and double its length.
         */
        public static boolean grantsConceal(boolean holdsEdge, boolean withinAssistRange,
                                            boolean claimedVictim, boolean dealtKillingBlow,
                                            boolean alreadyRewarded) {
            if (alreadyRewarded || !holdsEdge || !withinAssistRange) {
                return false;
            }
            return claimedVictim || dealtKillingBlow;
        }
    }

    /**
     * Abyssal Cleaver -- Abyssal Shred: one window, opened by a hit, in which the target simply takes more.
     *
     * <p>This replaces a five-stack armour shred, and the reason is in the old implementation's own notes:
     * vanilla resolves armour through {@code CombatRules.getDamageAfterAbsorb}, most mobs in the game have an
     * armour value of 0, and a percentage off zero is zero. A ramp that has to be rebuilt on every new target,
     * to strip a stat most targets do not have, is a mechanic that reads as broken however correctly it is
     * implemented.
     *
     * <p>A window does not have that problem. One hit opens it, it lasts 5 seconds, and while it is open every
     * blow that lands on the target is worth 50% more. It cannot stack -- there is one expiry stamp per target,
     * not a count, so a second opening never adds to the first.
     *
     * <p>What the two constants below <em>do</em> guarantee is narrower than it first looks, and the tooltip is
     * worded to match. The cooldown is per wielder and the window is per target, so 240 against 100 means one
     * wielder's own lockout always outlasts the window they opened and they cannot extend their own. It says
     * nothing about a second Cleaver: two wielders on one target each have their own lockout, and the second to
     * hit restamps the target's expiry. That is a co-operative overlap rather than a stack -- the target still
     * takes 50% more and no more -- but it is a refresh, so nothing here promises it cannot happen.
     */
    public static final class Abyssal {

        /** Ticks the window stays open. */
        public static final int SHRED_DURATION = 100;

        /**
         * Ticks before a wielder can open another window.
         *
         * <p>Must stay longer than {@link #SHRED_DURATION}. That inequality is the whole of the guarantee that
         * a wielder cannot extend their own window, and there is a test that fails if it is ever inverted. It
         * is per wielder, so it does not bind a second Cleaver on the same target -- see the class javadoc.
         */
        public static final int SHRED_COOLDOWN = 240;

        /**
         * How much more a shredded target takes, as a fraction.
         *
         * <p>Fifty. Five seconds out of twelve is 41.7% uptime, so on the wielder alone it is +20.8% sustained --
         * one full cycle's bonus is 42 damage, against the 55 Thunderheart delivers in the same twelve seconds.
         * It is priced there and not higher because the window is not the wielder's alone: it multiplies every
         * source that lands on the target, so a party spends it several times over.
         */
        public static final float SHRED_AMPLIFY = 0.50f;

        private Abyssal() {
        }

        /** Whether a window stamped to close at {@code expiresAt} is still open at {@code now}. */
        public static boolean active(long now, long expiresAt) {
            return now < expiresAt;
        }

        /**
         * Whether Abyssal Shred amplifies a hit with these properties.
         *
         * <p>Two gates. It has to be a blow somebody landed -- a living attacker -- because a vulnerability
         * window is about being open to attack, not about drowning faster. And it must not be the unstoppable
         * kind: {@code bypasses_invulnerability} covers {@code /kill} and the void, and multiplying those is
         * either meaningless or a way to turn a command into a different command.
         *
         * <p>Everything else lands: physical swings and the mod's own elemental and true-damage procs alike.
         * Deliberately not narrowed to Darkness sources only, because there is no per-element damage type to
         * narrow on -- the mod's Darkness procs go out as ordinary indirect magic -- and a window that
         * silently ignored two thirds of what hit the target would be a worse promise than the honest one the
         * tooltip makes.
         */
        public static boolean amplifies(boolean hasLivingAttacker, boolean bypassesInvulnerability) {
            return hasLivingAttacker && !bypassesInvulnerability;
        }

        /** {@code amount} after the window, if the window applies to it. */
        public static float amplify(float amount, boolean windowOpen, boolean applies) {
            if (amount <= 0f || !windowOpen || !applies) {
                return amount;
            }
            return amount * (1f + SHRED_AMPLIFY);
        }
    }

    /**
     * Bloodfire Reaver -- momentum, and the thing the specification says makes it: kills.
     *
     * <p>The old weapon built Seething off hits and spent it on a Phantom strike, and never once looked at
     * whether anything died. That is the gap: an aggressive-play weapon that pays the same for flailing at a
     * boss as for cutting through a pack. Hits still build -- taking that away would gut the weapon against
     * single targets -- but a kill is now worth two stacks and a Phantom charge outright, so clearing a room
     * snowballs and standing still does not.
     *
     * <p>Everything is capped and everything lapses: five Seething, three Phantom, both on windows. Kill credit
     * is claimed once per corpse by the killer, so two players cannot both bank the same death and one death
     * cannot pay twice if the hook fires twice.
     */
    public static final class Bloodfire {

        /** Seething stacks the wielder can hold. */
        public static final int SEETHING_MAX = 5;

        /** Attack speed added per Seething stack. */
        public static final float SEETHING_PER_STACK = 0.10f;

        /** Ticks a Seething board survives without being added to. */
        public static final int SEETHING_DURATION = 100;

        /** Seething stacks a kill is worth. */
        public static final int SEETHING_ON_KILL = 2;

        /** Phantom charges needed to fire. */
        public static final int PHANTOM_MAX = 3;

        /** Phantom charges a kill is worth. */
        public static final int PHANTOM_ON_KILL = 1;

        /** Ticks a Phantom board survives without being added to. */
        public static final int PHANTOM_DURATION = 160;

        /** Ticks between the swing that fires Phantom and the strike landing. */
        public static final int PHANTOM_DELAY = 3;

        /** True damage the Phantom strike deals. */
        public static final float PHANTOM_DAMAGE = 7.0f;

        /** Fire intensity the Phantom strike applies. */
        public static final int PHANTOM_ELEMENT_INTENSITY = 1;

        /** Ticks of Fire the Phantom strike applies. */
        public static final int PHANTOM_ELEMENT_DURATION = 60;

        /** How far the Phantom strike will still reach when it lands, in blocks. */
        public static final double PHANTOM_RANGE = 8.0;

        private Bloodfire() {
        }

        /** Attack speed bonus at {@code stacks}, as a fraction. */
        public static float attackSpeedBonus(int stacks) {
            return SEETHING_PER_STACK * Math.max(0, Math.min(SEETHING_MAX, stacks));
        }

        /** Whether {@code seething} is a full board. */
        public static boolean seethingFull(int seething) {
            return seething >= SEETHING_MAX;
        }

        /** Whether {@code phantom} charges are enough to fire. */
        public static boolean phantomReady(int phantom) {
            return phantom >= PHANTOM_MAX;
        }

        /**
         * Whether a death pays this weapon's kill momentum.
         *
         * <p>Three facts and no more. {@code killerHeldReaver} is <em>either</em> hand, matching the retention
         * check the ramp itself uses, and the two have to agree or the weapon contradicts itself: an off-hand
         * Reaver whose board stays alive between swings but can never be added to on a kill is a state no
         * tooltip describes. The narrower main-hand gate this used to carry was aimed at a player carrying the
         * Reaver as a battery for whatever they were really swinging, but it never closed that door -- the
         * retention check was always either-hand, so the battery kept its ramp regardless and the gate only
         * removed the kill bonus from it. {@code victimIsKiller} rejects a wielder who killed themselves.
         * {@code credited} is the per-corpse flag, so one death pays once however many times the hook fires and
         * two wielders cannot both bank the same kill.
         */
        public static boolean grantsMomentum(boolean killerHeldReaver, boolean victimIsKiller,
                                             boolean credited) {
            return killerHeldReaver && !victimIsKiller && !credited;
        }

        /** The Seething board a kill leaves, from the one it found. */
        public static int seethingAfterKill(int seething) {
            return Math.min(SEETHING_MAX, Math.max(0, seething) + SEETHING_ON_KILL);
        }

        /**
         * The Phantom board a kill leaves, given the Seething board that same kill produced.
         *
         * <p>Gated on a full Seething board exactly as a swing is. Phantom has never been able to exist
         * without full Seething and this does not become the exception -- a kill mid-ramp is worth two
         * Seething and nothing else, and a kill that tops the board off is the first one that also banks a
         * charge. Keeping the single gate is what stops "kills grant Phantom" from being a second,
         * parallel way into the proc that the recursion audit would then have to cover twice.
         */
        public static int phantomAfterKill(int phantom, int seethingAfter) {
            int held = Math.max(0, Math.min(PHANTOM_MAX, phantom));
            if (!seethingFull(seethingAfter)) return held;
            return Math.min(PHANTOM_MAX, held + PHANTOM_ON_KILL);
        }
    }

    /**
     * Everguard -- the Balance weapon that gets harder to kill the more it is being hit.
     *
     * <p>Kept conditional in both directions: stacks are only ever gained by actually taking a hit, and the
     * whole board is dropped the moment the wielder leaves combat or puts the weapon away. So this is never
     * flat damage reduction a player walks around with, which is the failure mode a defensive passive falls
     * into if it is made unconditional.
     *
     * <p>Six stacks of 8% instead of five of 5%: +48% armour, toughness and knockback resistance at a full
     * board, up from +25%. Armour is a percentage of a number the wielder brought, so on a real armour set the
     * old 25% was a couple of points -- inside the noise of the vanilla absorption curve, and invisible in the
     * fight it was supposed to be surviving.
     */
    public static final class Everguard {

        /** Brace stacks the wielder can hold. */
        public static final int MAX_STACKS = 6;

        /** Armour, toughness and knockback resistance added per stack, as a fraction. */
        public static final float PER_STACK = 0.08f;

        /** Ticks a brace board survives without being added to. */
        public static final int STACK_DURATION = 240;

        /**
         * Brace stacks a perfect parry grants while the weapon is held, in either hand.
         *
         * <p>Two, and both through the same {@code WeaponStacks.add} the ramp uses, so the cap and the
         * window refresh apply to a parry exactly as they do to a hit eaten. Two rather than one
         * because a parry is a hit the wielder <em>read</em>, which is worth more than a hit they
         * merely survived -- and a fully negated hit never reaches the damage event Brace normally
         * feeds on, so without this grant a parry would be worth less to this weapon than standing
         * still and taking the swing. The one inversion a defensive Balance weapon cannot carry.
         */
        public static final int PARRY_STACKS = 2;

        private Everguard() {
        }

        /** Bonus fraction at {@code stacks}. */
        public static float bonusFraction(int stacks) {
            return PER_STACK * Math.max(0, Math.min(MAX_STACKS, stacks));
        }
    }

    /**
     * Voidforged Aegis -- Void Ward, earned by blocking, spent as damage reduction.
     *
     * <p>The Shielding rework this item just went through is untouched here. It still declares
     * {@code UseAnim.BLOCK}, still holds a real 72000-tick use state, still answers {@code SHIELD_BLOCK}, and
     * Void Ward is still fed by {@code ShieldBlockEvent} and spent in {@code LivingDamageEvent}. The only thing
     * that moved is what a stack is worth and how long the wielder keeps it.
     *
     * <p>Six stacks of 7% instead of five of 6%, on a 5-second window instead of 3. The old window was the real
     * problem: 3 seconds means a board built against a fast attacker is gone before a slow one swings, so the
     * ward could not carry between the two halves of a fight it was built for.
     */
    public static final class Aegis {

        /** Ward stacks the wielder can hold. */
        public static final int MAX_STACKS = 6;

        /** Physical damage reduction per stack, as a fraction. */
        public static final float ARMOR_PER_STACK = 0.07f;

        /** Magic damage reduction per stack, as a fraction. */
        public static final float MAGIC_PER_STACK = 0.07f;

        /** Ticks a ward board survives without another block. */
        public static final int STACK_DURATION = 100;

        /**
         * Extra ward stacks a perfect parry banks on top of the one every block earns.
         *
         * <p>One, which is the doubling: the parry rides the block it already is, so block +1 and
         * parry +2 total. Stated as the <em>extra</em> rather than the total so that the block grant
         * in {@code VoidforgedAegisEvents.onShieldBlock} stays the single definition of a normal
         * block's rate -- retune it and the parry rate follows at twice whatever it became, which is
         * the whole promise the tooltip makes.
         */
        public static final int PARRY_BONUS_STACKS = 1;

        private Aegis() {
        }

        /** {@code stacks} brought inside the board. */
        public static int clampStacks(int stacks) {
            return Math.max(0, Math.min(MAX_STACKS, stacks));
        }

        /** Physical reduction at {@code stacks}, as a fraction. */
        public static float physicalReduction(int stacks) {
            return ARMOR_PER_STACK * clampStacks(stacks);
        }

        /** Magic reduction at {@code stacks}, as a fraction. */
        public static float magicReduction(int stacks) {
            return MAGIC_PER_STACK * clampStacks(stacks);
        }

        /** Reduction for a hit that either does or does not bypass armour. */
        public static float reductionFor(boolean bypassesArmor, int stacks) {
            return bypassesArmor ? magicReduction(stacks) : physicalReduction(stacks);
        }

        /** {@code amount} after the ward, never below zero and never above what came in. */
        public static float reduce(float amount, boolean bypassesArmor, int stacks) {
            if (amount <= 0f) {
                return amount;
            }
            return Math.max(0f, amount * (1f - reductionFor(bypassesArmor, stacks)));
        }
    }
}
