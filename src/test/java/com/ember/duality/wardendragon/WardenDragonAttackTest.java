package com.ember.duality.wardendragon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

/**
 * The kit contract: every attack bound to the generated timing table, every boss identity the Kit
 * record carries declared coherently, and the reaches the volumes are calibrated against.
 *
 * <p>Selection itself is not tested here anymore - it moved from a static walk to the stateful
 * {@link WardenDragonBrain}, and {@code WardenDragonBrainTest} owns it now. What stayed is what this
 * file always settled: the numbers an attack declares must describe an attack that can actually
 * happen, with its clip, its phase, its windows and its reach.
 */
class WardenDragonAttackTest {
    private static final double BB_WIDTH = 7.5;

    @Test
    void attacksRemainBoundToTheGeneratedTimingTable() {
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            WardenDragonTimings.Clip clip = attack.clip();
            assertEquals(attack.clipName(), clip.name());
            assertFalse(clip.loop(), attack + " cannot use a looping clip");
            assertSame(attack, WardenDragonAttack.byClip(clip.name()));
            assertEquals(clip.lengthTicks() + 1 + attack.cooldownGapTicks(),
                    attack.cooldownTicks());
            assertEquals(clip.hasSecondaryImpact(), attack.hasSecondaryImpact());
        }
        // The dive wind-up is the one deliberate exception to "every attack hurts somebody": it exists
        // to promise its own second half, and its clip carries no markers at all.
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            if (attack == WardenDragonAttack.DIVE_RISE) {
                continue;
            }
            assertTrue(attack.clip().hasImpact(),
                    attack + " must have an impact marker");
        }
        assertFalse(WardenDragonAttack.DIVE_RISE.clip().hasImpact());

        assertNull(WardenDragonAttack.byClip("WD_HIT_LIGHT"));
        assertNull(WardenDragonAttack.byClip("unknown"));
    }

    @Test
    void theKitIsTheFullEscalationFromMeleeToUltimate() {
        assertEquals(21, WardenDragonAttack.values().length,
                "Nine Phase I skills, five Wrath, six Warden's Fury, one ultimate");

        assertEquals(Set.of(WardenDragonAttack.BITE, WardenDragonAttack.CLAW_L,
                        WardenDragonAttack.CLAW_R, WardenDragonAttack.HIND_CLAW_L,
                        WardenDragonAttack.HIND_CLAW_R, WardenDragonAttack.TAIL_SWEEP_L,
                        WardenDragonAttack.TAIL_SWEEP_R, WardenDragonAttack.GROUND_POUND,
                        WardenDragonAttack.SONIC_ROAR),
                byPhase(WardenDragonBossPhase.AWAKENED));
        assertEquals(Set.of(WardenDragonAttack.PUNISHMENT_SWEEP, WardenDragonAttack.ELEMENTAL_BREATH,
                        WardenDragonAttack.DASH, WardenDragonAttack.DIVE_RISE,
                        WardenDragonAttack.DIVE_IMPACT),
                byPhase(WardenDragonBossPhase.WRATH));
        assertEquals(Set.of(WardenDragonAttack.SCULK_BURST, WardenDragonAttack.ELEMENTAL_POUND,
                        WardenDragonAttack.SCULK_TENDRIL_CAST, WardenDragonAttack.CRYSTAL_ERUPTION,
                        WardenDragonAttack.STONE_GRAB, WardenDragonAttack.CORE_VENT),
                byPhase(WardenDragonBossPhase.WARDENS_FURY));
        assertEquals(Set.of(WardenDragonAttack.WORLD_BREAK),
                byPhase(WardenDragonBossPhase.ENRAGED));

        // Declaration order is the rotation, and the escalation is the declaration order: every
        // Phase I skill is declared before every Wrath skill, and the ultimate is declared last.
        WardenDragonBossPhase previous = WardenDragonBossPhase.AWAKENED;
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            assertTrue(attack.minPhase().ordinal() >= previous.ordinal(),
                    attack + " breaks the escalation order of the declaration");
            previous = attack.minPhase();
        }
        assertSame(WardenDragonAttack.WORLD_BREAK,
                WardenDragonAttack.values()[WardenDragonAttack.values().length - 1],
                "The signature ultimate closes the kit");
    }

    @Test
    void theDiveIsOneSkillInTwoClipsAndOnlyItsFirstHalfIsSelected() {
        // The wind-up: no impact of its own, but it arms a real second half.
        assertFalse(WardenDragonAttack.DIVE_RISE.clip().hasImpact());
        assertTrue(WardenDragonAttack.DIVE_RISE.capturesTarget(),
                "The rise captures where the dive will land");
        assertEquals("WD_CHARGE_IMPACT", WardenDragonAttack.DIVE_RISE.followUpClip());
        assertSame(WardenDragonAttack.DIVE_IMPACT,
                WardenDragonAttack.byClip(WardenDragonAttack.DIVE_RISE.followUpClip()));

        // The impact: a real attack, launched only by its own wind-up.
        assertTrue(WardenDragonAttack.DIVE_IMPACT.clip().hasImpact());
        assertTrue(WardenDragonAttack.DIVE_IMPACT.hasSecondaryImpact());
        assertFalse(WardenDragonAttack.DIVE_IMPACT.capturesTarget(),
                "The rise captured; the impact reads the same anchor rather than re-acquiring");
        assertFalse(WardenDragonAttack.DIVE_IMPACT.isAnchoredVolume());
        assertTrue(WardenDragonAttack.DIVE_IMPACT.dashSpeed() > 0.0,
                "The impact half closes the last distance itself");

        // And the follow-up declaration is the only one in the kit: a second two-clip skill that
        // forgot its wiring would fail here rather than strand a clip nothing plays.
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            if (attack == WardenDragonAttack.DIVE_RISE) {
                continue;
            }
            assertNull(attack.followUpClip(), attack + " declares an unexpected follow-up");
        }
    }

    @Test
    void anchoredAndDashingSkillsSelectFromFartherThanTheyLand() {
        // Capture is the contract of the four skills that commit to a position: the gap-closers and
        // the anchored casts. Everything else never re-acquires because it never acquired.
        Set<WardenDragonAttack> capturing = EnumSet.of(WardenDragonAttack.DASH,
                WardenDragonAttack.DIVE_RISE, WardenDragonAttack.SCULK_TENDRIL_CAST,
                WardenDragonAttack.CRYSTAL_ERUPTION);
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            assertEquals(capturing.contains(attack), attack.capturesTarget(),
                    attack + " disagrees about capturing its target");
        }

        Set<WardenDragonAttack> anchored = EnumSet.of(WardenDragonAttack.SCULK_TENDRIL_CAST,
                WardenDragonAttack.CRYSTAL_ERUPTION);
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            assertEquals(anchored.contains(attack), attack.isAnchoredVolume(),
                    attack + " disagrees about where its volume is measured");
            if (capturing.contains(attack)) {
                assertTrue(attack.selectionReach(BB_WIDTH) > attack.horizontalReach(BB_WIDTH),
                        attack + " selects from beyond where it lands, or it has nowhere to close");
            } else {
                assertEquals(attack.horizontalReach(BB_WIDTH), attack.selectionReach(BB_WIDTH),
                        1.0e-9, attack + " is chosen only where it can land");
            }
        }
        assertEquals(18.0, WardenDragonAttack.DASH.selectionReach(BB_WIDTH), 1.0e-9);
        assertEquals(18.0, WardenDragonAttack.DIVE_RISE.selectionReach(BB_WIDTH), 1.0e-9);
        assertEquals(28.0, WardenDragonAttack.SCULK_TENDRIL_CAST.selectionReach(BB_WIDTH), 1.0e-9);
        assertEquals(24.0, WardenDragonAttack.CRYSTAL_ERUPTION.selectionReach(BB_WIDTH), 1.0e-9);
    }

    @Test
    void sustainedStreamsPulseInsideTheAuthoredWindow() {
        Set<WardenDragonAttack> sustained = EnumSet.of(WardenDragonAttack.ELEMENTAL_BREATH,
                WardenDragonAttack.CORE_VENT);
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            assertEquals(sustained.contains(attack), attack.sustainIntervalTicks() > 0,
                    attack + " disagrees about having a sustain window");
            if (sustained.contains(attack)) {
                assertTrue(attack.sustainDamage() > 0.0F, attack + " must pulse real damage");
                assertSame(WardenDragonAttack.DamageKind.SONIC, attack.damageKind(),
                        attack + " pulses through the flat sonic source");

                WardenDragonTimings.Clip clip = attack.clip();
                assertTrue(clip.hasImpact() && clip.hasRecovery(),
                        attack + " needs both markers to bound its window");
                int pulses = 0;
                for (int position = clip.impact() + attack.sustainIntervalTicks();
                        position < clip.recovery();
                        position += attack.sustainIntervalTicks()) {
                    pulses++;
                }
                assertTrue(pulses >= 1, attack + " must fit at least one pulse in its window");
                // And the opening blast the window belongs to is a real impact of the same attack.
                assertTrue(attack.hasSecondaryImpact() || clip.hasImpact());
            }
        }
        assertEquals(6, WardenDragonAttack.ELEMENTAL_BREATH.sustainIntervalTicks());
        assertEquals(4.0F, WardenDragonAttack.ELEMENTAL_BREATH.sustainDamage());
        assertEquals(10, WardenDragonAttack.CORE_VENT.sustainIntervalTicks());
        assertEquals(6.0F, WardenDragonAttack.CORE_VENT.sustainDamage());
    }

    @Test
    void expandingRingsScaleTheSecondMarkerAndHoleTheFirst() {
        Set<WardenDragonAttack> expanding = EnumSet.of(WardenDragonAttack.ELEMENTAL_POUND,
                WardenDragonAttack.CRYSTAL_ERUPTION, WardenDragonAttack.WORLD_BREAK);
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            assertTrue(attack.secondaryReachScale() >= 1.0,
                    attack + " never shrinks its own second marker");
            assertEquals(expanding.contains(attack), attack.secondaryReachScale() > 1.0,
                    attack + " disagrees about having an expanding ring");
            if (attack.secondaryReachScale() > 1.0) {
                assertTrue(attack.hasSecondaryImpact(),
                        attack + " scales a second marker its clip does not carry");
            }
            if (attack.impactEffect() != WardenDragonAttack.ImpactEffect.NONE
                    || attack.secondaryEffect() != WardenDragonAttack.ImpactEffect.NONE) {
                assertTrue(attack.clip().hasImpact(), attack + " applies an effect with no impact");
            }
            if (attack.secondaryEffect() != WardenDragonAttack.ImpactEffect.NONE) {
                assertTrue(attack.hasSecondaryImpact(),
                        attack + " declares a second-marker effect with no second marker");
            }
        }
        assertEquals(1.5, WardenDragonAttack.ELEMENTAL_POUND.secondaryReachScale());
        assertEquals(1.4, WardenDragonAttack.CRYSTAL_ERUPTION.secondaryReachScale());
        assertEquals(2.0, WardenDragonAttack.WORLD_BREAK.secondaryReachScale());

        // The grab's identity: pulled in, then thrown out.
        assertSame(WardenDragonAttack.ImpactEffect.PULL, WardenDragonAttack.STONE_GRAB.impactEffect());
        assertSame(WardenDragonAttack.ImpactEffect.LAUNCH,
                WardenDragonAttack.STONE_GRAB.secondaryEffect());
        // The snare's identity: the tendril cast slows rather than locks.
        assertSame(WardenDragonAttack.ImpactEffect.SNARE,
                WardenDragonAttack.SCULK_TENDRIL_CAST.impactEffect());
        // The wing slam and the dive launch on both markers; the ultimate launches on both.
        for (WardenDragonAttack attack : EnumSet.of(WardenDragonAttack.PUNISHMENT_SWEEP,
                WardenDragonAttack.DIVE_IMPACT, WardenDragonAttack.WORLD_BREAK)) {
            assertSame(WardenDragonAttack.ImpactEffect.LAUNCH, attack.impactEffect(), attack.name());
            assertSame(WardenDragonAttack.ImpactEffect.LAUNCH, attack.secondaryEffect(), attack.name());
        }
    }

    @Test
    void declaredReachesStayIntentional() {
        assertEquals(5.95, WardenDragonAttack.BITE.horizontalReach(BB_WIDTH), 1.0e-9);
        assertEquals(7.15, WardenDragonAttack.CLAW_L.horizontalReach(BB_WIDTH), 1.0e-9);
        assertEquals(7.15, WardenDragonAttack.CLAW_R.horizontalReach(BB_WIDTH), 1.0e-9);
        assertEquals(7.75, WardenDragonAttack.GROUND_POUND.horizontalReach(BB_WIDTH));
        assertEquals(9.25, WardenDragonAttack.DIVE_IMPACT.horizontalReach(BB_WIDTH));
        assertEquals(15.0, WardenDragonAttack.SONIC_ROAR.horizontalReach(BB_WIDTH));
        assertEquals(18.0, WardenDragonAttack.ELEMENTAL_BREATH.horizontalReach(BB_WIDTH));
        assertEquals(10.0, WardenDragonAttack.DASH.horizontalReach(BB_WIDTH));
        assertEquals(10.0, WardenDragonAttack.WORLD_BREAK.horizontalReach(BB_WIDTH));
        assertEquals(9.75, WardenDragonAttack.CORE_VENT.horizontalReach(BB_WIDTH));
        assertEquals(5.2, WardenDragonAttack.MOUTH_FORWARD, 1.0e-9);

        double widest = 0.0;
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            widest = Math.max(widest, attack.horizontalReach(BB_WIDTH));
        }
        assertEquals(18.0, widest, "The breath stream is the widest volume in the kit");
    }

    @Test
    void sonicAndDisplacementNumbersStayVanillaOrNamed() {
        assertEquals(13.0F, WardenDragonAttack.SONIC_DAMAGE);
        assertEquals(5.0F, WardenDragonAttack.SONIC_SECONDARY_DAMAGE);
        assertEquals(1.2, WardenDragonAttack.SONIC_PUSH_HORIZONTAL);
        assertEquals(0.4, WardenDragonAttack.SONIC_SECONDARY_PUSH_HORIZONTAL);
        assertEquals(0.5, WardenDragonAttack.SONIC_PUSH_VERTICAL);
        assertEquals(0.25, WardenDragonAttack.SONIC_SECONDARY_PUSH_VERTICAL);
        assertEquals(1.2, WardenDragonAttack.EFFECT_PULL_HORIZONTAL);
        assertEquals(0.3, WardenDragonAttack.EFFECT_PULL_VERTICAL);
        assertEquals(1.5, WardenDragonAttack.EFFECT_LAUNCH_HORIZONTAL);
        assertEquals(0.6, WardenDragonAttack.EFFECT_LAUNCH_VERTICAL);
        assertEquals(60, WardenDragonAttack.EFFECT_SNARE_TICKS);
        assertEquals(1, WardenDragonAttack.EFFECT_SNARE_AMPLIFIER);
    }

    private static Set<WardenDragonAttack> byPhase(WardenDragonBossPhase phase) {
        return java.util.Arrays.stream(WardenDragonAttack.values())
                .filter(attack -> attack.minPhase() == phase)
                .collect(Collectors.toSet());
    }
}
