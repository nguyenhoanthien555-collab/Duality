package com.ember.duality.client.spellcircle;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.skill.circle.SpellCircleAnchor;
import com.ember.duality.element.skill.circle.SpellCircleDefinition;
import com.ember.duality.element.skill.circle.SpellCirclePhase;
import com.ember.duality.element.skill.circle.SpellCirclePlane;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Proves the client circle only interpolates inside the window the server gave it.
 *
 * <p>The point of these tests is what the client is <em>not</em> allowed to do: advance a phase, outlive
 * its window without a grace, or move a ground circle off the position target selection will use.
 */
class ActiveSpellCircleTest {

    private static final Vec3 ANCHOR = new Vec3(12.5, 64.0, -8.25);

    private static SpellCircleDefinition definition() {
        return SpellCircleDefinition.builder(
                        new ResourceLocation("duality", "circle/test"), ElementIds.FIRE)
                .glyphRing(0.78f, -0.2f, 0.11f, 0, 1, 2, 3)
                .build();
    }

    private static ActiveSpellCircle circle(SpellCirclePlane plane) {
        return new ActiveSpellCircle(7, definition(), plane, ANCHOR, 90.0f, 12.0f, 4.0f, 1);
    }

    @Test
    @DisplayName("A circle keeps the rung it was created with, and floors a malformed one at Basic")
    void rungIsHeldAndFloored() {
        assertEquals(1, circle(SpellCirclePlane.GROUND_AIM).charmRung,
                "A cast carrying no Charm draws at the bottom of the ladder, not at an absent rung");
        assertEquals(5, new ActiveSpellCircle(7, definition(), SpellCirclePlane.GROUND_AIM,
                ANCHOR, 0.0f, 0.0f, 4.0f, 5).charmRung);
        assertEquals(1, new ActiveSpellCircle(7, definition(), SpellCirclePlane.GROUND_AIM,
                        ANCHOR, 0.0f, 0.0f, 4.0f, 0).charmRung,
                "A zero rung must degrade to Basic rather than reach the renderer as one");
    }

    @Test
    @DisplayName("Charge progress interpolates across the server's window and clamps at both ends")
    void chargeProgressFollowsServerWindow() {
        ActiveSpellCircle circle = circle(SpellCirclePlane.GROUND_AIM);
        circle.enterPhase(SpellCirclePhase.CHARGING, 100L, 120L);

        assertEquals(0.0f, circle.chargeProgress(100L, 0.0f), 1.0e-5);
        assertEquals(0.5f, circle.chargeProgress(110L, 0.0f), 1.0e-5);
        assertEquals(0.525f, circle.chargeProgress(110L, 0.5f), 1.0e-5, "Partial ticks interpolate too");
        assertEquals(1.0f, circle.chargeProgress(120L, 0.0f), 1.0e-5);
        assertEquals(1.0f, circle.chargeProgress(400L, 0.0f), 1.0e-5, "Progress must clamp, not overrun");
        assertEquals(0.0f, circle.chargeProgress(50L, 0.0f), 1.0e-5, "A window not yet open reads as zero");
    }

    @Test
    @DisplayName("A window with no span cannot divide by zero")
    void degenerateWindowIsSurvivable() {
        ActiveSpellCircle circle = circle(SpellCirclePlane.VERTICAL_AIM);
        circle.enterPhase(SpellCirclePhase.CHARGING, 100L, 100L);

        assertEquals(0.0f, circle.chargeProgress(100L, 0.0f), 1.0e-5);
        assertEquals(1.0f, circle.chargeProgress(101L, 0.0f), 1.0e-5);
    }

    @Test
    @DisplayName("The client never advances a phase on its own, however long the window has been over")
    void clientNeverAdvancesPhase() {
        ActiveSpellCircle circle = circle(SpellCirclePlane.GROUND_AIM);
        circle.enterPhase(SpellCirclePhase.CHARGING, 100L, 120L);

        assertEquals(SpellCirclePhase.CHARGING, circle.phase());
        assertEquals(1.0f, circle.chargeProgress(500L, 0.0f), 1.0e-5);
        assertTrue(circle.expired(500L), "A stale visual may be pruned");
        assertEquals(SpellCirclePhase.CHARGING, circle.phase(),
                "Pruning removes the visual; it must never invent a release the server did not report");
    }

    @Test
    @DisplayName("An unanswered charge is pruned only after its grace, a finished phase right after its fade")
    void expiryFollowsPhase() {
        ActiveSpellCircle charging = circle(SpellCirclePlane.GROUND_AIM);
        charging.enterPhase(SpellCirclePhase.CHARGING, 100L, 120L);
        assertFalse(charging.expired(120L), "Still inside the charge window");
        assertFalse(charging.expired(120L + ActiveSpellCircle.CHARGE_GRACE_TICKS),
                "The grace exists so a late release packet still lands");
        assertTrue(charging.expired(121L + ActiveSpellCircle.CHARGE_GRACE_TICKS));

        ActiveSpellCircle released = circle(SpellCirclePlane.GROUND_AIM);
        released.enterPhase(SpellCirclePhase.RELEASE, 200L, 0L);
        assertFalse(released.expired(200L + ActiveSpellCircle.RELEASE_FADE_TICKS));
        assertTrue(released.expired(201L + ActiveSpellCircle.RELEASE_FADE_TICKS));

        ActiveSpellCircle cancelled = circle(SpellCirclePlane.GROUND_AIM);
        cancelled.enterPhase(SpellCirclePhase.CANCELLED, 300L, 0L);
        assertTrue(cancelled.expired(301L + ActiveSpellCircle.CANCEL_FADE_TICKS));
        assertTrue(ActiveSpellCircle.CANCEL_FADE_TICKS < ActiveSpellCircle.RELEASE_FADE_TICKS,
                "A failed cast collapses faster than a successful one flares");
    }

    @Test
    @DisplayName("A released or cancelled circle keeps whatever it had drawn instead of snapping back")
    void finishedCirclesReportFullCharge() {
        ActiveSpellCircle released = circle(SpellCirclePlane.VERTICAL_AIM);
        released.enterPhase(SpellCirclePhase.RELEASE, 200L, 0L);
        assertEquals(1.0f, released.chargeProgress(200L, 0.0f), 1.0e-5);

        ActiveSpellCircle cancelled = circle(SpellCirclePlane.GROUND_CASTER);
        cancelled.enterPhase(SpellCirclePhase.CANCELLED, 300L, 0L);
        assertEquals(1.0f, cancelled.chargeProgress(300L, 0.0f), 1.0e-5);
    }

    @Test
    @DisplayName("A ground circle is drawn over its anchor: lifted to clear the surface, never moved off it")
    void groundCircleStaysOverItsAnchor() {
        ActiveSpellCircle circle = circle(SpellCirclePlane.GROUND_AIM);
        circle.enterPhase(SpellCirclePhase.CHARGING, 100L, 120L);

        Vec3 drawn = circle.renderPosition(null, 0.0f);
        assertEquals(ANCHOR.x, drawn.x, 1.0e-9, "The telegraph must sit on the ground the skill will hit");
        assertEquals(ANCHOR.z, drawn.z, 1.0e-9);
        assertEquals(ANCHOR.y + SpellCircleAnchor.GROUND_RENDER_LIFT, drawn.y, 1.0e-9);
        assertTrue(SpellCircleAnchor.GROUND_RENDER_LIFT > 0.0 && SpellCircleAnchor.GROUND_RENDER_LIFT < 0.25,
                "The lift clears z-fighting without reading as a floating disc");

        assertEquals(90.0f, circle.renderYaw(null, 0.0f), 1.0e-5, "Ground circles keep the server's angles");
        assertEquals(12.0f, circle.renderPitch(null, 0.0f), 1.0e-5);
    }

    @Test
    @DisplayName("An upright circle with no live caster falls back to the server's anchor")
    void uprightCircleFallsBackToAnchor() {
        ActiveSpellCircle circle = circle(SpellCirclePlane.VERTICAL_AIM);
        circle.enterPhase(SpellCirclePhase.CHARGING, 100L, 120L);

        assertEquals(ANCHOR, circle.renderPosition(null, 0.0f),
                "With no entity to track, the packet's position is the only truth available");
        assertEquals(90.0f, circle.renderYaw(null, 0.0f), 1.0e-5);
        assertEquals(12.0f, circle.renderPitch(null, 0.0f), 1.0e-5);
    }
}
