package com.ember.duality.wardendragon;

import com.ember.duality.element.ElementIds;
import com.ember.duality.wardendragon.WardenDragonTimings.Clip;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The regression suite for the hostile-combat engagement: the health the boss enters the world with,
 * the targeting that must notice an enemy at all, the retaliation that must answer being hit, and the
 * seams that carry every skill's damage and effects to real gameplay results.
 *
 * <p>WHY THIS FILE EXISTS ALONGSIDE THE OLDER SUITES. {@code WardenDragonAttackTest} pins the kit's
 * numbers, {@code WardenDragonCombatTest} drives the state machine, and
 * {@code WardenDragonBossContractTest} pins the boss-bar and phase wiring. None of them pin the
 * engagement's own guarantees: that the dragon is {@code Monster}-hostile and acquires targets through
 * vanilla's own goals, that being hit both delegates to {@code super.hurt} (so retaliation targeting
 * sees the attacker) and plays the authored stagger, that the damage a marker announces is spent
 * through vanilla's own melee and sonic paths on the server, and that the stagger which disarms a
 * sequence can never disarm the kit. Those are the seams a refactor - or a health re-tune - is most
 * likely to silently break, and they are what the two player-observed failures were reported against.
 *
 * <p>STILL SOURCE-PINNED WHERE MINECRAFT IS INVOLVED. The same constraint the other entity-level
 * suites work under: nothing in this source set can construct a {@code Level} or a
 * {@code LivingEntity}, so the runtime wiring is asserted as source tokens and the pure decision and
 * machine classes are driven directly as objects.
 */
@DisplayName("Warden Dragon hostile combat engagement")
class WardenDragonHostileCombatRegressionTest {
    private static final Path ENTITY = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonEntity.java");
    private static final Path IMPACT = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonImpact.java");
    private static final Path GOAL = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonAttackGoal.java");
    private static final Path ATTRIBUTES = Path.of("src", "main", "java", "com",
            "ember", "duality", "registry", "ModEntityAttributes.java");

    /** A short clip with a real CHARGE marker, so a stagger can land inside its wind-up. */
    private static final String CLAW_L = "WD_CLAW_L";
    /** The authored light-hit stagger. */
    private static final String STAGGER = "WD_HIT_LIGHT";

    @Test
    @DisplayName("health is authored at 10,000, lives at the vanilla read clamp, and phases stay fractions")
    void maxHealthIsExactlyTenThousandAndPhasesStayFractionBased() throws IOException {
        String source = Files.readString(ENTITY);
        assertTrue(source.contains(".add(Attributes.MAX_HEALTH, 10000.0D)"),
                "the authored raid-boss health is 10,000 at the attribute level; vanilla's read clamp "
                        + "still hands the spawned dragon its 1024 ceiling, which the javadoc on the "
                        + "attribute builder is contract-bound to say out loud");
        assertFalse(source.contains("Attributes.MAX_HEALTH, 500.0D"),
                "the old Warden-parity health is gone");
        assertTrue(source.contains("ceiling of 1024"),
                "the clamp is not a footnote: the pool a spawned dragon carries is 1024, and the "
                        + "javadoc saying so is what stops the next reader from re-discovering the "
                        + "10x gap between the authored number and the live one at runtime");

        // Endgame boss XP reward (v3.0.0 rebalance: 2500 XP).
        assertTrue(source.contains("this.xpReward = 2500"));

        // The neighbours of the edit are the encounter's parity numbers and updated weighty traversal/armor stats.
        assertTrue(source.contains(".add(Attributes.MOVEMENT_SPEED, 0.23D)"));
        assertTrue(source.contains(".add(Attributes.ATTACK_DAMAGE, 42.0D)"));
        assertTrue(source.contains(".add(Attributes.ATTACK_KNOCKBACK, 1.5D)"));
        assertTrue(source.contains(".add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)"));
        assertTrue(source.contains(".add(Attributes.ARMOR, 14.0D)"));
        assertTrue(source.contains(".add(Attributes.ARMOR_TOUGHNESS, 10.0D)"));
        assertTrue(source.contains(".add(Attributes.FOLLOW_RANGE, 110.0D)"));
        assertTrue(source.contains(".add(ForgeMod.STEP_HEIGHT_ADDITION.get(), 1.5D)"));
        assertTrue(source.contains("protected float getJumpPower()"));
        assertTrue(source.contains("return 0.62F;"));
        assertTrue(source.contains("protected void jumpInLiquid(TagKey<Fluid> fluidTag)"));
        assertTrue(source.contains("protected float getStandingEyeHeight(Pose pose, EntityDimensions dimensions)"));
        assertTrue(source.contains("return 3.2F;"));
        assertTrue(source.contains("public boolean fireImmune()"));
        assertTrue(source.contains("public boolean causeFallDamage("));
        assertTrue(source.contains("public boolean canBeAffected(MobEffectInstance effect)"));

        // The phase ladder reads fractions of whatever the maximum is, so the 10,000 re-tune moves
        // the thresholds with it: 6,600 / 3,300 / 1,500 at the new maximum, and no absolute number
        // anywhere in the ladder to fall out of step.
        assertTrue(source.contains("float healthFraction = this.getHealth() / this.getMaxHealth();"));
        assertTrue(source.contains("HEAVY_PHASE_HEALTH_FRACTION = 0.66F"));
        assertTrue(source.contains("ENRAGED_PHASE_HEALTH_FRACTION = 0.33F"));
        assertTrue(source.contains("FINAL_PHASE_HEALTH_FRACTION = 0.15F"));
        assertEquals(0.66F, WardenDragonEntity.HEAVY_PHASE_HEALTH_FRACTION);
        assertEquals(0.33F, WardenDragonEntity.ENRAGED_PHASE_HEALTH_FRACTION);
        assertEquals(0.15F, WardenDragonEntity.FINAL_PHASE_HEALTH_FRACTION);
        assertEquals(6600.0F, 10000.0F * WardenDragonEntity.HEAVY_PHASE_HEALTH_FRACTION, 0.01F);
        assertEquals(3300.0F, 10000.0F * WardenDragonEntity.ENRAGED_PHASE_HEALTH_FRACTION, 0.01F);
        assertEquals(1500.0F, 10000.0F * WardenDragonEntity.FINAL_PHASE_HEALTH_FRACTION, 0.01F);

        // And the supplier this all lives in is the one the registry event installs, so the number
        // reaches the spawned entity rather than sitting in an unused builder.
        assertTrue(Files.readString(ATTRIBUTES).contains(
                "WardenDragonEntity.createAttributes().build()"));
    }

    @Test
    @DisplayName("the dragon acquires targets through vanilla's own hostile goals")
    void hostileTargetingAcquisitionIsWired() throws IOException {
        String source = Files.readString(ENTITY);
        assertTrue(source.contains("public class WardenDragonEntity extends Monster"),
                "the boss is a Monster, so the game treats it as hostile from the first tick");
        assertTrue(source.contains("this.targetSelector.addGoal(1, new HurtByTargetGoal(this))"),
                "being hit acquires the attacker as a target, on vanilla's own rules");
        assertTrue(source.contains(
                "this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false))"),
                "a player anywhere in the arena (even behind piers) is acquired without line-of-sight freeze");
        assertTrue(source.contains("this.goalSelector.addGoal(2, new WardenDragonAttackGoal(this))"),
                "the acquired target is handed to the one goal that closes distance and begins attacks");
        assertTrue(source.contains("this.goalSelector.addGoal(0, new FloatGoal(this))"));

        // The goal is a MOVE+LOOK goal that reads the vanilla target and refuses to act on a dead
        // dragon: acquisition, approach and aiming are one chain, not three.
        String goal = Files.readString(GOAL);
        assertTrue(goal.contains("this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK))"));
        assertTrue(goal.contains("return isValid(this.dragon.getTarget())"));
        assertTrue(goal.contains("LivingEntity target = this.dragon.getTarget();"));
    }

    @Test
    @DisplayName("being hit delegates to vanilla, plays the authored stagger, and disarms the sequence")
    void retaliationDelegatesStaggersAndDisarms() throws IOException {
        String source = Files.readString(ENTITY);
        // Delegation first: super.hurt is what records lastHurtByMob, and without it neither
        // HurtByTargetGoal nor the boss bar would ever see the hit.
        assertTrue(source.contains("boolean landed = super.hurt(source, amount);"));
        // The stagger replaces what the machine was playing, on exactly the ticks the machine's own
        // interruptibility rule allows - never by force.
        assertTrue(source.contains("this.combat.beginHitReaction(CLIP_HIT_LIGHT)"));
        assertTrue(source.contains("this.triggerAnim(CONTROLLER_MAIN, TRIGGER_HIT)"));
        // The disarm that accompanies it: the armed follow-up and the captured anchor must not
        // outlive the clip they belonged to.
        assertTrue(source.contains("this.brain.clearPendingFollowUp();"));
        assertTrue(source.contains("this.impactAnchor = null;"));
        // And the same disarm runs on the other two things that end a sequence early.
        assertTrue(source.contains("beginPhaseTransition("));
        assertTrue(source.contains("this.combat.die()"));
    }

    @Test
    @DisplayName("a marker's damage is spent through vanilla's own paths, on the server only")
    void damageMarkersDispatchRealServerDamage() throws IOException {
        String source = Files.readString(IMPACT).replace("\r\n", "\n");
        // Melee differentiates WORLD_BREAK (shield-disable + sonic shockwave) and slams from base bites/claws.
        assertTrue(source.contains("case MELEE ->"));
        assertTrue(source.contains("dragon.doHurtTarget(victim);"));
        assertTrue(source.contains("WardenDragonAttack.WORLD_BREAK"));
        // Sonic uses primary/secondary constants (10F/1.2 vs 5F/0.4) to break knockback treadmill.
        assertTrue(source.contains("damageSources().sonicBoom(dragon), damage"));
        assertTrue(source.contains("WardenDragonAttack.SONIC_SECONDARY_DAMAGE"));
        assertTrue(source.contains("WardenDragonAttack.SONIC_SECONDARY_PUSH_HORIZONTAL"));
        // Mouth-emitted rays check solid block occlusion so arena piers block breath/sonic streams.
        assertTrue(source.contains("isOccluded(level, dragon, origin, victim.getEyePosition())"));
        assertTrue(source.contains("ClipContext.Block.COLLIDER"));
        // Single yaw authority in impact resolution.
        assertTrue(source.contains("dragon.yBodyRot"));
        assertFalse(source.contains("dragon.getYRot()"));
        // Both apply paths refuse the client side: the client's copy of a clip is presentation only.
        assertTrue(source.contains("if (level.isClientSide) {\n            return 0;\n        }"));
        assertTrue(source.contains("if (level.isClientSide || attack.sustainIntervalTicks() <= 0)"));

        // And the entity refuses to start an attack from the client side at the single entry point
        // every attack begins through, which is what keeps client-side "damage-looking" states
        // impossible rather than merely discouraged.
        String entity = Files.readString(ENTITY).replace("\r\n", "\n");
        assertTrue(entity.contains("if (this.level().isClientSide\n"
                + "                || !this.combat.beginAttack(attack.clipName(), attack.cooldownTicks()))"));
        // Full NBT persistence prevents relog resetting cooldowns or resurrecting a 0-HP boss bar.
        assertTrue(entity.contains("TAG_COMBAT_AGE"));
        assertTrue(entity.contains("TAG_COMBAT_DEAD"));
        assertTrue(entity.contains("TAG_COOLDOWNS"));
        assertTrue(entity.contains("TAG_BRAIN_LAST"));
        assertTrue(entity.contains("TAG_BRAIN_RECENT"));
        assertTrue(entity.contains("TAG_BRAIN_NEXT_DECISION"));
        assertTrue(entity.contains("this.combat.restoreState("));
        assertTrue(entity.contains("this.brain.restore("));
    }

    @Test
    @DisplayName("every effect a marker can carry reaches vanilla's own application path")
    void effectsReachVanillaApplication() throws IOException {
        String source = Files.readString(IMPACT).replace("\r\n", "\n");
        // The snare is a vanilla effect instance with the dragon as its source, so cleansing and
        // immunity behave as they already do.
        assertTrue(source.contains("victim.addEffect(new MobEffectInstance(\n"
                + "                    MobEffects.MOVEMENT_SLOWDOWN,\n"
                + "                    WardenDragonAttack.EFFECT_SNARE_TICKS,\n"
                + "                    WardenDragonAttack.EFFECT_SNARE_AMPLIFIER), dragon);"));
        // Displacement is spent through the entity's own push, scaled down by the victim's knockback
        // resistance exactly as the sonic push is.
        assertTrue(source.contains("1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)"));
        assertTrue(source.contains("victim.push(dx / length * horizontal * resisted"));

        // The switch over the kit's effect enum is exhaustive by hand, so every effect the kit can
        // declare has a real consequence here: a new ImpactEffect constant compiles only by adding a
        // case, and these tokens are the ones that keep the existing three from going missing.
        assertTrue(source.contains("case PULL -> push("));
        assertTrue(source.contains("case LAUNCH -> push("));
        assertTrue(source.contains("case SNARE -> victim.addEffect("));
        assertTrue(source.contains("case NONE -> { }"));
    }

    @Test
    @DisplayName("the elemental skills afflict through the authoritative element system")
    void elementalSkillsReachTheAuthoritativeElementSystem() throws IOException {
        // Exactly the two attacks whose names declare elementality carry an element, and it is the
        // sculk dragon's own darkness - the Warden's identity, not a second element invented for the
        // boss. Nothing else in the kit pretends to be elemental.
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            boolean elemental = attack == WardenDragonAttack.ELEMENTAL_BREATH
                    || attack == WardenDragonAttack.ELEMENTAL_POUND;
            assertEquals(elemental, attack.elementId() != null,
                    attack + " disagrees about being elemental");
            if (elemental) {
                assertEquals(ElementIds.DARKNESS, attack.elementId(),
                        attack + " carries the boss element");
                assertTrue(attack.clip().hasImpact(),
                        attack + " must have a marker to ride its element on");
            }
        }
        // The pound's second marker is authored "elemental @S", and the pound really carries one.
        assertTrue(WardenDragonAttack.ELEMENTAL_POUND.hasSecondaryImpact());

        // And the execution is the authoritative path with the boss seam, never a parallel system:
        // the manager owns stacking and capacity, and the kit passes the system's own defaults.
        String source = Files.readString(IMPACT).replace("\r\n", "\n");
        assertTrue(source.contains("ElementManager.applyElement(victim, attack.elementId(), 0, 1,"));
        assertTrue(source.contains("AfflictionSource.boss(dragon.getUUID(),"));
        // The pound's element rides its second marker only; the breath's rides every pulse. Exactly
        // the two authored application points, and nowhere else.
        int callSites = source.split("afflict\\(dragon, attack, victim\\)", -1).length - 1;
        assertEquals(2, callSites,
                "the element is spent at exactly the two authored points: the second marker and the pulse");
    }

    @Test
    @DisplayName("World Break recurs on its own authored 320-tick schedule")
    void worldBreakRecursOnItsAuthoredSchedule() {
        assertEquals(320, WardenDragonAttack.Gap.ULTIMATE);
        Clip clip = WardenDragonAttack.WORLD_BREAK.clip();
        assertNotNull(clip);
        assertEquals("WD_WORLD_BREAK", clip.name());
        // The per-clip cooldown the machine holds: clip, the closing tick, and the idle gap.
        assertEquals(clip.lengthTicks() + 1 + 320, WardenDragonAttack.WORLD_BREAK.cooldownTicks());
        assertTrue(clip.hasImpact() && clip.hasSecondaryImpact(),
                "the ultimate hurts on both its markers");
    }

    @Test
    @DisplayName("the stagger that disarms a sequence never disarms the kit")
    void aStaggerNeverLocksTheKitOut() {
        Clip stagger = WardenDragonTimings.of(STAGGER);
        Clip claw = WardenDragonTimings.of(CLAW_L);
        assertNotNull(stagger);
        assertNotNull(claw);
        assertTrue(claw.hasCharge(), CLAW_L + " needs a wind-up the stagger can interrupt");

        WardenDragonCombat combat = new WardenDragonCombat();
        WardenDragonBrain brain = new WardenDragonBrain();

        // A wind-up in flight, with its cadence and rotation state armed the way onAttackBegan
        // arms them.
        assertTrue(combat.beginAttack(CLAW_L, WardenDragonAttack.CLAW_L.cooldownTicks()));
        brain.onAttackBegan(WardenDragonAttack.CLAW_L, combat.age(),
                WardenDragonBossPhase.AWAKENED);
        for (int i = 0; i < claw.charge() - 2; i++) {
            combat.tick();
        }
        assertTrue(combat.isInterruptible(), "still inside the wind-up, so a hit may land");

        // The hit: the entity's own sequence, minus the Minecraft - the stagger replaces the
        // wind-up, and the entity's disarm clears whatever the replaced clip had armed.
        assertTrue(combat.beginHitReaction(STAGGER));
        assertSame(WardenDragonState.HIT, combat.state());
        brain.clearPendingFollowUp();

        // The stagger pays its own authored length and releases to locomotion - and from locomotion
        // the dragon can decide and begin again. This is the "no permanent lockout" guarantee: the
        // disarm ends one sequence, never the kit.
        while (!combat.state().isLocomotion()) {
            combat.tick();
        }
        assertTrue(combat.isInterruptible());

        WardenDragonAttack next = brain.decide(WardenDragonBossPhase.AWAKENED,
                0.0, 6.0, 0, 0.0, combat.age(), attack -> true);
        assertNotNull(next, "the brain still reaches for something after being staggered");
        assertTrue(combat.beginAttack(next.clipName(), next.cooldownTicks()),
                "and the machine still accepts it: the kit is live again");
    }

    @Test
    @DisplayName("the armed follow-up is cleared by the disarm, not merely postponed")
    void theArmedFollowUpIsClearedNotPostponed() {
        WardenDragonBrain brain = new WardenDragonBrain();
        // The dive wind-up is the one attack that arms a second clip, and onAttackBegan is the only
        // thing that arms it.
        brain.onAttackBegan(WardenDragonAttack.DIVE_RISE, 0, WardenDragonBossPhase.AWAKENED);
        assertEquals("WD_CHARGE_IMPACT", brain.pendingFollowUpClip());
        assertFalse(brain.mayDecideOrChain(0),
                "while a two-clip sequence is in flight the brain does not decide at all");

        // The entity's disarm - run by a stagger, a phase transition and death alike - clears it,
        // and a cleared follow-up neither blocks the next decision nor fires later on its own.
        brain.clearPendingFollowUp();
        assertNull(brain.pendingFollowUpClip());
        int cadenceElapsed = 30 /* WD_CHARGE_START's length */ + 1 + 90 /* Gap.DIVE */;
        assertTrue(brain.mayDecideOrChain(cadenceElapsed),
                "with the follow-up cleared, the cadence is the only thing left to wait out");
        assertNotNull(brain.decide(WardenDragonBossPhase.AWAKENED, 0.0, 6.0,
                0, 0.0, cadenceElapsed, attack -> true));
    }
}
