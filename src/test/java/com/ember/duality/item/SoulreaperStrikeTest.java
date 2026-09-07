package com.ember.duality.item;

import com.ember.duality.item.SoulreaperRules.Hook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The bug this suite exists for: "the execute only happens sometimes".
 *
 * <p>{@link SoulreaperExecuteContractTest} already proves the threshold arithmetic, and it always did -- which is
 * exactly why the arithmetic was never the problem. The problem was reachability. The only execute check in the mod
 * lived in {@code SoulreaperItem.hurtEnemy}, and vanilla's {@code Player.attack} calls {@code hurtEnemy} only
 * inside {@code if (flag5)}, where {@code flag5 = target.hurt(source, amount)}. {@code LivingEntity.hurt} returns
 * false on four separate paths, and the loudest of them is the ten-tick invulnerability gate:
 *
 * <pre>
 *   if (invulnerableTime &gt; 10 &amp;&amp; !source.is(BYPASSES_COOLDOWN)) {
 *      if (amount &lt;= lastHurt) return false;          // &lt;-- swing swallowed whole
 *      actuallyHurt(amount - lastHurt); lastHurt = amount;
 *   } else {
 *      lastHurt = amount; invulnerableTime = 20; actuallyHurt(amount);
 *   }
 * </pre>
 *
 * <p>Every source of damage in the mod that goes through {@code hurt} sets {@code invulnerableTime = 20}, so on a
 * boss that is burning, bleeding or standing in a reaction the gate is armed most of the time, and a swing worth
 * less than the last one that landed never reaches {@code hurtEnemy} at all. Perfectly deterministic, and
 * indistinguishable from randomness at the keyboard.
 *
 * <p>So this suite does not test the threshold. It runs {@link Arena}, a transcription of the parts of
 * {@code Player.attack} and {@code LivingEntity.hurt} the execute interacts with, and asserts two things: that a
 * target inside the window dies from a swing vanilla would have thrown away, and that
 * {@link SoulreaperRules#resolveStrike} predicts the engine's answer on every state the engine can be in.
 */
@DisplayName("Soulreaper - the swing")
class SoulreaperStrikeTest {

    private static final String EVENTS = "item/SoulreaperEvents.java";
    private static final String ITEM = "item/SoulreaperItem.java";

    // ----------------------------------------------------------------------------------------------------
    // A working model of the engine
    // ----------------------------------------------------------------------------------------------------

    /**
     * Vanilla's damage path, and Soulreaper's three hooks hanging off it in the order the game fires them.
     *
     * <p>Faithful where it matters and no further: the invulnerability gate, the subtraction, and the three points
     * at which an execute can be decided or carried out. Everything about it that could be wrong in the same way
     * the real thing was wrong is present.
     */
    private static final class Arena {

        final float maxHealth;
        float health;
        int invulnerableTime;
        float lastHurt;
        boolean dead;
        boolean executed;

        /** Whether the Soulreaper is in the hand vanilla hands to {@code hurtEnemy}. */
        boolean mainHand = true;

        /** Pending execute recorded by the {@code LivingDamageEvent} hook, as an NBT mark would be. */
        boolean pending;
        int pendingSouls;

        final List<String> notices = new ArrayList<>();

        Arena(float maxHealth, float health) {
            this.maxHealth = maxHealth;
            this.health = health;
        }

        /** {@code SoulreaperItem.tryExecute}: live health, the one-shot flag, announce then kill. */
        boolean tryExecute(int souls) {
            SoulreaperRules.VictimState victim = new SoulreaperRules.VictimState() {
                @Override
                public boolean isExecuted() {
                    return executed;
                }

                @Override
                public void markExecuted() {
                    executed = true;
                }
            };
            return SoulreaperRules.tryExecute(victim, !dead && health > 0f, health, maxHealth, souls,
                    new SoulreaperRules.ExecuteSink() {
                        @Override
                        public void announce() {
                            notices.add("Executed");
                        }

                        @Override
                        public void kill() {
                            health = 0f;
                            dead = true;
                        }
                    });
        }

        /** One tick of {@code LivingEntity.tick}: the pending hook first, then the invulnerability countdown. */
        void tick() {
            if (pending) {
                // Cleared unconditionally, before the attempt. A mark that survived a failed completion would be
                // retried every tick for the life of the entity, which is an aura and not a swing.
                pending = false;
                int souls = pendingSouls;
                pendingSouls = 0;
                tryExecute(souls);
            }
            if (invulnerableTime > 0) {
                invulnerableTime--;
            }
        }

        /**
         * One left-click, all the way through.
         *
         * @return which hook executed, if either
         */
        Hook swing(int souls, float amount) {
            float healthBefore = health;
            boolean aliveBefore = !dead && health > 0f;
            boolean executedBefore = executed;

            // --- AttackEntityEvent @HIGHEST, fired on the first line of Player.attack -------------------
            if (tryExecute(souls)) {
                assertAgrees(Hook.PRE_HIT, aliveBefore, executedBefore, healthBefore, souls, false, 0f);
                return Hook.PRE_HIT;
            }

            // --- LivingEntity.hurt ----------------------------------------------------------------------
            if (dead || health <= 0f) {
                assertAgrees(Hook.NONE, aliveBefore, executedBefore, healthBefore, souls, false, 0f);
                return Hook.NONE;
            }
            float applied;
            if (invulnerableTime > 10) {
                if (amount <= lastHurt) {
                    // The swing vanilla throws away, and the whole of the reported bug: hurt() returns false, so
                    // Player.attack never enters `if (flag5)` and the old execute check was never reached.
                    assertAgrees(Hook.NONE, aliveBefore, executedBefore, healthBefore, souls, false, 0f);
                    return Hook.NONE;
                }
                applied = amount - lastHurt;
                lastHurt = amount;
            } else {
                applied = amount;
                lastHurt = amount;
                invulnerableTime = 20;
            }

            // --- LivingDamageEvent @LOWEST: decide against the exact post-hit health, mark, do not kill --
            if (!executed && SoulreaperRules.isExecutable(
                    SoulreaperRules.healthAfter(health, applied), maxHealth, souls)) {
                pending = true;
                pendingSouls = souls;
            }

            // --- actuallyHurt's subtraction --------------------------------------------------------------
            health = SoulreaperRules.healthAfter(health, applied);
            if (health <= 0f) {
                dead = true;
            }

            // --- hurtEnemy, same tick, and only for the hand vanilla passes it ---------------------------
            if (mainHand && tryExecute(souls)) {
                pending = false;
                pendingSouls = 0;
                assertAgrees(Hook.POST_HIT, aliveBefore, executedBefore, healthBefore, souls, true, applied);
                return Hook.POST_HIT;
            }

            // --- LivingTickEvent @HIGHEST, next tick ----------------------------------------------------
            int noticesBefore = notices.size();
            boolean wasPending = pending;
            tick();
            Hook hook = wasPending && notices.size() > noticesBefore ? Hook.POST_HIT : Hook.NONE;

            assertAgrees(hook, aliveBefore, executedBefore, healthBefore, souls, true, applied);
            return hook;
        }

        /**
         * The same swing under the pre-fix architecture: no {@code AttackEntityEvent} hook, no
         * {@code LivingDamageEvent} mark, no pending completion. Just {@code hurt()} and, if and only if it
         * returned true, {@code hurtEnemy} with the main-hand stack.
         *
         * <p>This exists so the tests above have something to fail against. An Arena that only models the fixed
         * behaviour proves the model self-consistent; it does not prove a bug was fixed. This models the bug.
         */
        Hook legacySwing(int souls, float amount) {
            if (dead || health <= 0f) {
                return Hook.NONE;
            }
            float applied;
            if (invulnerableTime > 10) {
                if (amount <= lastHurt) {
                    return Hook.NONE; // hurt() returned false, so Player.attack never entered `if (flag5)`
                }
                applied = amount - lastHurt;
                lastHurt = amount;
            } else {
                applied = amount;
                lastHurt = amount;
                invulnerableTime = 20;
            }
            health = SoulreaperRules.healthAfter(health, applied);
            if (health <= 0f) {
                dead = true;
            }
            return mainHand && tryExecute(souls) ? Hook.POST_HIT : Hook.NONE;
        }

        /** The pure model has to predict what the engine just did. If it cannot, one of the two is wrong. */
        private void assertAgrees(Hook engine, boolean aliveBefore, boolean executedBefore, float healthBefore,
                                  int souls, boolean damageLanded, float applied) {
            Hook predicted = SoulreaperRules.resolveStrike(aliveBefore, executedBefore, healthBefore, maxHealth,
                    souls, damageLanded, applied);
            assertEquals(predicted, engine,
                    "resolveStrike predicted " + predicted + " but the simulated engine did " + engine
                            + " (alive=" + aliveBefore + ", executed=" + executedBefore + ", health="
                            + healthBefore + "/" + maxHealth + ", souls=" + souls + ", landed=" + damageLanded
                            + ", applied=" + applied + ")");
        }
    }

    /** A target on {@code health} of 100, already inside its ten-tick invulnerability window. */
    private static Arena warmedUp(float health, float lastHurt) {
        Arena arena = new Arena(100f, health);
        arena.invulnerableTime = 20;
        arena.lastHurt = lastHurt;
        return arena;
    }

    // ----------------------------------------------------------------------------------------------------
    // The bug
    // ----------------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("The swing vanilla throws away")
    class Swallowed {

        @Test
        @DisplayName("(1) a target inside the window dies from a swing the invulnerability gate rejects")
        void insideWindowDiesThroughTheGate() {
            // 4 of 100 health is inside the 5% window at no souls. The target was hit for 12 a moment ago, so a
            // swing worth 6 is swallowed whole: hurt() returns false and hurtEnemy is never called. Under the old
            // implementation this swing did nothing at all.
            Arena arena = warmedUp(4f, 12f);

            assertSame(Hook.PRE_HIT, arena.swing(0, 6f),
                    "The execute has to be decided before hurt() gets a chance to reject the swing");
            assertTrue(arena.dead, "The target survived a swing it was inside the execute window for");
            assertEquals(0f, arena.health, 0f);
            assertEquals(List.of("Executed"), arena.notices);
        }

        @Test
        @DisplayName("(2) the pre-fix architecture loses that swing entirely -- which is the reported bug")
        void theOldArchitectureLosesIt() {
            Arena legacy = warmedUp(4f, 12f);

            assertSame(Hook.NONE, legacy.legacySwing(0, 6f));
            assertFalse(legacy.dead,
                    "If the old path had killed it, the bug would have been somewhere else. It does not: "
                            + "hurt() rejects the swing on the invulnerability gate, Player.attack skips its "
                            + "`if (flag5)` block, hurtEnemy is never called, and the only execute check in the "
                            + "mod was inside hurtEnemy");
            assertEquals(4f, legacy.health, 0f, "no damage either -- the swing simply did not happen");
            assertTrue(legacy.notices.isEmpty());

            // Same target, same swing, current architecture.
            Arena fixed = warmedUp(4f, 12f);
            assertSame(Hook.PRE_HIT, fixed.swing(0, 6f));
            assertTrue(fixed.dead);
        }

        @Test
        @DisplayName("(3) the old path also missed the off hand, on a swing nothing else rejected")
        void theOldArchitectureIgnoredTheOffHand() {
            Arena legacy = new Arena(100f, 11f);
            legacy.mainHand = false; // vanilla hands hurtEnemy getMainHandItem(), so this Soulreaper is invisible

            assertSame(Hook.NONE, legacy.legacySwing(0, 6f));
            assertEquals(5f, legacy.health, 0.0001f, "the hit landed and brought it inside the window...");
            assertFalse(legacy.dead, "...and nothing executed it, because hurtEnemy never saw the weapon");

            Arena fixed = new Arena(100f, 11f);
            fixed.mainHand = false;
            assertSame(Hook.POST_HIT, fixed.swing(0, 6f));
            assertTrue(fixed.dead);
        }

        @Test
        @DisplayName("(4) the same swing, on the same target, with the gate closed -- identical outcome")
        void gateStateDoesNotChangeTheOutcome() {
            Arena open = new Arena(100f, 4f);
            Arena closed = warmedUp(4f, 12f);

            assertSame(open.swing(0, 6f), closed.swing(0, 6f),
                    "Whether the target happens to be mid-invulnerability is not a property of the execute, and "
                            + "an execute that depends on it is the bug");
            assertTrue(open.dead && closed.dead);
        }

        @Test
        @DisplayName("(5) a target above the window is untouched by the pre-hit hook")
        void aboveWindowIsNotExecutedEarly() {
            Arena arena = warmedUp(40f, 12f);

            assertSame(Hook.NONE, arena.swing(0, 6f),
                    "A swallowed swing on a healthy target must do nothing, not execute it");
            assertFalse(arena.dead);
            assertEquals(40f, arena.health, 0f, "and must not have taken damage vanilla refused");
            assertTrue(arena.notices.isEmpty(), "no notice for a target that was merely swung at");
        }

        @Test
        @DisplayName("(6) every invulnerability state gives the same answer for the same health")
        void deterministicAcrossEveryGateState() {
            for (int souls = 0; souls <= SoulreaperRules.MAX_SOULS; souls++) {
                for (float health = 0.5f; health <= 30f; health += 0.5f) {
                    for (int invulnerable = 0; invulnerable <= 20; invulnerable++) {
                        for (float lastHurt : new float[]{0f, 3f, 12f, 40f}) {
                            Arena arena = new Arena(100f, health);
                            arena.invulnerableTime = invulnerable;
                            arena.lastHurt = lastHurt;

                            Hook hook = arena.swing(souls, 6f);
                            boolean inWindow = SoulreaperRules.isExecutable(health, 100f, souls);

                            if (inWindow) {
                                assertSame(Hook.PRE_HIT, hook,
                                        "souls=" + souls + " health=" + health + " invulnerableTime="
                                                + invulnerable + " lastHurt=" + lastHurt
                                                + ": a target inside the window has to die whatever state the "
                                                + "damage system is in");
                                assertTrue(arena.dead);
                                assertEquals(1, arena.notices.size(), "and exactly one notice");
                            }
                        }
                    }
                }
            }
        }

        @Test
        @DisplayName("(7) old and new differ only on swings the old one could not see")
        void theFixChangesNothingElse() {
            int diverged = 0;
            for (int souls = 0; souls <= SoulreaperRules.MAX_SOULS; souls++) {
                for (float health = 0.5f; health <= 30f; health += 0.5f) {
                    for (int invulnerable = 0; invulnerable <= 20; invulnerable++) {
                        for (float lastHurt : new float[]{0f, 3f, 12f, 40f}) {
                            Arena now = new Arena(100f, health);
                            now.invulnerableTime = invulnerable;
                            now.lastHurt = lastHurt;
                            Arena before = new Arena(100f, health);
                            before.invulnerableTime = invulnerable;
                            before.lastHurt = lastHurt;

                            boolean nowDead = now.swing(souls, 6f) != Hook.NONE;
                            boolean beforeDead = before.legacySwing(souls, 6f) != Hook.NONE;

                            if (nowDead == beforeDead) {
                                continue;
                            }
                            diverged++;
                            assertTrue(nowDead,
                                    "souls=" + souls + " health=" + health + ": the fix stopped an execute the "
                                            + "old code performed, which is a regression and not a fix");
                            assertTrue(SoulreaperRules.isExecutable(health, 100f, souls),
                                    "souls=" + souls + " health=" + health + " invulnerableTime=" + invulnerable
                                            + " lastHurt=" + lastHurt + ": the fix executed a target that was "
                                            + "not inside the window before the swing, so it is doing more than "
                                            + "closing the reachability gap");
                        }
                    }
                }
            }
            assertTrue(diverged > 0,
                    "The two architectures agreed everywhere, which would mean this suite is not reaching the "
                            + "bug at all");
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // The hit that brings a target into the window
    // ----------------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("The hit that brings a target in")
    class BroughtIn {

        @Test
        @DisplayName("(5) a hit landing a target on the threshold executes it after the damage resolves")
        void postHitExecute() {
            Arena arena = new Arena(100f, 11f);

            // 11 - 6 = 5, exactly the 5% threshold at no souls.
            assertSame(Hook.POST_HIT, arena.swing(0, 6f));
            assertTrue(arena.dead);
            assertEquals(List.of("Executed"), arena.notices);
        }

        @Test
        @DisplayName("(6) an off-hand Soulreaper executes too, one tick later")
        void offHandStillExecutes() {
            Arena arena = new Arena(100f, 11f);
            arena.mainHand = false;

            assertSame(Hook.POST_HIT, arena.swing(0, 6f),
                    "vanilla hands hurtEnemy the main-hand stack, so the off hand has to be reached by an event "
                            + "-- and the passive accepts either hand, so it must be");
            assertTrue(arena.dead);
            assertEquals(List.of("Executed"), arena.notices);
        }

        @Test
        @DisplayName("(7) a hit that leaves the target above the threshold executes nothing")
        void aboveThresholdSurvivesTheHit() {
            Arena arena = new Arena(100f, 40f);

            assertSame(Hook.NONE, arena.swing(0, 6f));
            assertFalse(arena.dead);
            assertEquals(34f, arena.health, 0.0001f);
            assertTrue(arena.notices.isEmpty(),
                    "The notice must not appear for a target that was merely damaged");
        }

        @Test
        @DisplayName("(8) a hit that simply kills is an ordinary death, not an execute")
        void lethalHitIsNotAnExecute() {
            // Above the window before the swing, and past zero after it. Neither decision point can fire:
            // the pre-hit check sees 40 of 100, and the post-hit check sees healthAfter() floored at zero.
            Arena arena = new Arena(100f, 40f);

            assertSame(Hook.NONE, arena.swing(0, 60f));
            assertTrue(arena.dead, "it still died -- of the damage");
            assertTrue(arena.notices.isEmpty(),
                    "An execute notice on a death the swing caused outright would be claiming a kill the "
                            + "threshold did not make");
        }

        @Test
        @DisplayName("(9) the widening threshold reaches further, one soul at a time")
        void thresholdWidensWithSouls() {
            for (int souls = 0; souls <= SoulreaperRules.MAX_SOULS; souls++) {
                float onThreshold = SoulreaperRules.thresholdPermille(souls) / 10f;

                Arena exact = new Arena(100f, onThreshold);
                assertSame(Hook.PRE_HIT, exact.swing(souls, 1f),
                        souls + " souls: a target standing exactly on the threshold has to die");

                Arena justAbove = new Arena(100f, onThreshold + 0.1f);
                assertSame(Hook.NONE, justAbove.swing(souls, 0.05f),
                        souls + " souls: a target above the threshold, hit for less than the gap, must live");
                assertFalse(justAbove.dead);
            }
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // Exactly once
    // ----------------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("Exactly once")
    class Once {

        @Test
        @DisplayName("(10) three hooks, one death, one notice")
        void oneNoticePerExecute() {
            Arena arena = new Arena(100f, 11f);
            arena.swing(0, 6f);

            // Everything that could fire again: the remaining ticks of the death animation, and another swing.
            for (int i = 0; i < 40; i++) {
                arena.tick();
            }
            arena.swing(0, 6f);

            assertEquals(1, arena.notices.size(),
                    "One execute is one notice. Three hooks share the one-shot flag on the victim precisely so "
                            + "that however many of them fire for one swing, this stays 1");
        }

        @Test
        @DisplayName("(11) a pending execute is attempted once and then forgotten")
        void pendingIsNotAnAura() {
            Arena arena = new Arena(100f, 11f);
            arena.mainHand = false;
            arena.pending = true;
            arena.pendingSouls = 0;
            arena.executed = true; // refuse the completion, to see whether the mark survives it

            arena.tick();
            assertFalse(arena.pending,
                    "The mark survived a refused completion. It would then be retried every tick for the life "
                            + "of the entity, which is a passive aura and not a swing");
            assertTrue(arena.notices.isEmpty());
        }

        @Test
        @DisplayName("(12) a target healed back out of the window between decision and completion is spared")
        void healedOutOfTheWindowSurvives() {
            Arena arena = new Arena(100f, 60f);
            arena.mainHand = false;
            arena.pending = true;
            arena.pendingSouls = 10;

            arena.tick();

            assertFalse(arena.dead,
                    "The completion re-reads live health for exactly this case. The snapshot is the souls, "
                            + "never the health");
            assertTrue(arena.notices.isEmpty());
        }

        @Test
        @DisplayName("(13) a dead target cannot be executed")
        void deadTargetIsNotExecutable() {
            Arena arena = new Arena(100f, 0f);
            arena.dead = true;

            assertSame(Hook.NONE, arena.swing(10, 6f));
            assertTrue(arena.notices.isEmpty());
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // The arithmetic the hooks share
    // ----------------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("The shared arithmetic")
    class Arithmetic {

        @Test
        @DisplayName("(14) healthAfter floors at zero rather than going negative")
        void healthAfterFloors() {
            assertEquals(0f, SoulreaperRules.healthAfter(4f, 40f), 0f);
            assertEquals(0f, SoulreaperRules.healthAfter(0f, 0f), 0f);
            assertEquals(6f, SoulreaperRules.healthAfter(10f, 4f), 0f);
        }

        @Test
        @DisplayName("(15) zero health is never executable, which is what makes a lethal hit an ordinary death")
        void zeroHealthIsNotExecutable() {
            assertFalse(SoulreaperRules.isExecutable(0f, 100f, 10));
            assertSame(Hook.NONE, SoulreaperRules.resolveStrike(true, false, 40f, 100f, 10, true, 40f));
        }

        @Test
        @DisplayName("(16) resolveStrike checks the pre-hit window first, so a swallowed swing still executes")
        void preHitBeatsDamageLanded() {
            assertSame(Hook.PRE_HIT, SoulreaperRules.resolveStrike(true, false, 4f, 100f, 0, false, 0f));
            assertSame(Hook.NONE, SoulreaperRules.resolveStrike(true, false, 40f, 100f, 0, false, 0f));
            assertSame(Hook.POST_HIT, SoulreaperRules.resolveStrike(true, false, 11f, 100f, 0, true, 6f));
            assertSame(Hook.NONE, SoulreaperRules.resolveStrike(true, true, 4f, 100f, 0, false, 0f));
            assertSame(Hook.NONE, SoulreaperRules.resolveStrike(false, false, 4f, 100f, 0, false, 0f));
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // That the handlers are wired the way the model assumes
    // ----------------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("The wiring the model assumes")
    class Wiring {

        @Test
        @DisplayName("(17) the pre-hit hook is AttackEntityEvent at HIGHEST, and reads either hand")
        void preHitHookIsOnAttackEntityEvent() throws IOException {
            String onAttack = method(source(EVENTS), "public static void onAttack(AttackEntityEvent event)");

            assertTrue(source(EVENTS).contains("@SubscribeEvent(priority = EventPriority.HIGHEST)\n"
                            + "    public static void onAttack(AttackEntityEvent event)"),
                    "The pre-hit hook has to be HIGHEST, so the decision is taken against the state the player "
                            + "swung at rather than whatever a later handler left behind");
            assertTrue(onAttack.contains("SoulreaperItem.held(player)"),
                    "AttackEntityEvent is the only hook that can see the off hand before the swing resolves, so "
                            + "reading one specific hand here would put the original bug back");
            assertTrue(onAttack.contains("SoulreaperItem.tryExecute("),
                    "Executing from here is the whole reason this hook exists: it runs before hurt() has had "
                            + "the chance to reject the swing");
            assertTrue(onAttack.contains("isInvulnerableTo("),
                    "A target that genuinely cannot be hurt by this player must not be executable either, or "
                            + "the execute is a way round the damage rules rather than part of them");
            assertFalse(onAttack.contains("setCanceled"),
                    "Cancelling the attack would skip vanilla's cooldown reset and food exhaustion, which is a "
                            + "wider behaviour change than the bug being fixed");
        }

        @Test
        @DisplayName("(18) the post-hit decision is LivingDamageEvent at LOWEST, and never kills from there")
        void postHitDecisionIsLast() throws IOException {
            String events = source(EVENTS);
            String onDamage = method(events, "public static void onDamage(LivingDamageEvent event)");

            assertTrue(events.contains("@SubscribeEvent(priority = EventPriority.LOWEST)\n"
                            + "    public static void onDamage(LivingDamageEvent event)"),
                    "LOWEST or the amount is not final: Duality's own handlers modify damage at LOW and NORMAL, "
                            + "and the post-hit health is only exact once they have all had their say");
            assertTrue(onDamage.contains("SoulreaperRules.healthAfter(victim.getHealth(), event.getAmount())"),
                    "The post-hit health is arithmetic on the final amount, not a prediction -- which is why "
                            + "this hook and not LivingHurtEvent, where the amount is still provisional");
            assertFalse(onDamage.contains("tryExecute("),
                    "Killing from inside LivingEntity.hurt fires LivingDeathEvent twice for one death, because "
                            + "die() fires it before its own !dead guard and vanilla calls die() again at the "
                            + "end of hurt(). It can also strand a totem-protected entity dead at 1 HP");
            assertTrue(onDamage.contains("data.putInt(KEY_PENDING_SOULS, souls)"),
                    "so the decision is recorded and carried out later");
            assertTrue(onDamage.contains("event.getSource().getDirectEntity() != player"),
                    "An arrow from a player carrying a Soulreaper is not a Soulreaper swing");
        }

        @Test
        @DisplayName("(19) the pending execute is completed from LivingTickEvent, outside hurt()")
        void completionIsOutsideHurt() throws IOException {
            String events = source(EVENTS);
            String onTick = method(events, "public static void onTick(LivingEvent.LivingTickEvent event)");

            assertTrue(events.contains("@SubscribeEvent(priority = EventPriority.HIGHEST)\n"
                            + "    public static void onTick(LivingEvent.LivingTickEvent event)"),
                    "The completion hook moved off LivingTickEvent, which is the only place left that is both "
                            + "outside hurt() and reached on the same target within a tick");

            int clearSouls = onTick.indexOf("data.remove(KEY_PENDING_SOULS)");
            int clearBy = onTick.indexOf("data.remove(KEY_PENDING_BY)");
            int execute = onTick.indexOf("SoulreaperItem.tryExecute(");
            assertTrue(clearSouls > 0 && clearBy > 0 && execute > 0, "The completion hook lost a step");
            assertTrue(clearSouls < execute && clearBy < execute,
                    "The mark has to be cleared before the attempt, unconditionally. Clearing it only on "
                            + "success turns a refused completion into an execute that retries every tick");
        }

        @Test
        @DisplayName("(20) all three hooks execute through the one entry point, and it re-reads live health")
        void oneEntryPoint() throws IOException {
            String item = source(ITEM);
            String tryExecute = method(item,
                    "public static boolean tryExecute(ServerPlayer player, LivingEntity target, int souls)");

            assertTrue(tryExecute.contains("target.getHealth(), target.getMaxHealth(), souls"),
                    "tryExecute stopped reading health live. A caller that decided an execute a moment ago is "
                            + "asserting the target was inside the window, not that it still is");
            assertTrue(tryExecute.contains("victimState(target)"),
                    "and it has to go through the one-shot flag, or the hooks can each execute the same target");

            String events = source(EVENTS);
            assertEquals(2, count(events, "SoulreaperItem.tryExecute("),
                    "Two of the three callers are here -- the pre-hit hook and the pending completion -- and "
                            + "the third is hurtEnemy, inside SoulreaperItem itself. A hook holding its own copy "
                            + "of the ordering is how announce-then-kill drifts apart");
            assertFalse(events.contains("setHealth(0f)"),
                    "The kill itself belongs to SoulreaperItem, where the ordering is written down once");
        }

        @Test
        @DisplayName("(21) hurtEnemy is kept as the same-tick path, and is not the only path")
        void hurtEnemyIsNoLongerAlone() throws IOException {
            String item = source(ITEM);

            assertTrue(item.contains("public boolean hurtEnemy(ItemStack stack, LivingEntity target, "
                            + "LivingEntity attacker)"),
                    "hurtEnemy is still worth keeping: it is the difference between an immediate execute and a "
                            + "one-tick-late one for the ordinary main-hand swing");
            assertTrue(item.contains("tryExecute(player, target, souls(stack));"),
                    "and it goes through the same entry point as the events");

            assertNotEquals(0, count(source(EVENTS), "@SubscribeEvent(priority = EventPriority.HIGHEST)"),
                    "If the events stop executing, hurtEnemy is alone again -- and hurtEnemy is only reached on "
                            + "the swings vanilla's hurt() accepted, which was the bug");
        }

        private String source(String relative) throws IOException {
            Path path = Path.of("src", "main", "java", "com", "ember", "duality").resolve(relative);
            assertTrue(Files.isRegularFile(path), "No such file: " + path.toAbsolutePath());
            return Files.readString(path, StandardCharsets.UTF_8).replace("\r\n", "\n");
        }

        private String method(String source, String signature) {
            int start = source.indexOf(signature);
            assertTrue(start > 0, "No such method: " + signature);
            int end = source.indexOf("\n    }", start);
            assertTrue(end > start, "Unterminated method: " + signature);
            return source.substring(start, end);
        }

        private int count(String haystack, String needle) {
            int found = 0;
            for (int at = haystack.indexOf(needle); at >= 0; at = haystack.indexOf(needle, at + 1)) {
                found++;
            }
            return found;
        }
    }
}
