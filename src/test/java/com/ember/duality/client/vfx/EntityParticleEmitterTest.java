package com.ember.duality.client.vfx;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Section H — the aura particle ghost on moving mobs.
 *
 * <p>The bug was that entity-attached auras spawned world-anchored particles at the entity's current position
 * with no inherited motion and a default thirty-tick lifetime, so a moving mob dragged a stationary smear
 * behind it. The fix is centralised in {@link EntityParticleEmitter}; these tests hold both halves of it —
 * the clamp that keeps a teleport from firing the aura across the world, and the rule that the renderers must
 * not go around the emitter and reintroduce the bug.
 */
class EntityParticleEmitterTest {

    private static String source(String... pathParts) throws IOException {
        return Files.readString(Path.of("src", "main", "java", "com", "ember", "duality")
                .resolve(Path.of(String.join("/", pathParts))));
    }

    // ═══════════════════════════════════════════
    // INHERITED MOTION CLAMP
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Ordinary movement passes through untouched")
    void normalSpeedIsNotClamped() {
        // A sprinting player covers roughly 0.28 blocks a tick; nothing in the normal range should be altered.
        assertEquals(0.0, EntityParticleEmitter.clamp(0.0));
        assertEquals(0.28, EntityParticleEmitter.clamp(0.28), 1.0e-9);
        assertEquals(-0.28, EntityParticleEmitter.clamp(-0.28), 1.0e-9);
        assertEquals(0.9, EntityParticleEmitter.clamp(0.9), 1.0e-9);
    }

    @Test
    @DisplayName("A teleport-sized delta is clamped instead of launching the aura")
    void teleportsAreClamped() {
        double far = EntityParticleEmitter.clamp(5000.0);
        double back = EntityParticleEmitter.clamp(-5000.0);
        assertTrue(far <= 1.0 && far > 0.0, "a huge positive delta must be clamped, got " + far);
        assertTrue(back >= -1.0 && back < 0.0, "a huge negative delta must be clamped, got " + back);
        assertEquals(-far, back, 1.0e-9, "the clamp must be symmetric");
    }

    @Test
    @DisplayName("A non-finite delta becomes no motion at all")
    void nonFiniteBecomesZero() {
        // NaN velocity does not clamp — it propagates into the particle's position and it renders nowhere.
        assertEquals(0.0, EntityParticleEmitter.clamp(Double.NaN));
        assertEquals(0.0, EntityParticleEmitter.clamp(Double.POSITIVE_INFINITY));
        assertEquals(0.0, EntityParticleEmitter.clamp(Double.NEGATIVE_INFINITY));
    }

    // ═══════════════════════════════════════════
    // LIFETIME
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("The aura lifetime is short enough that no ghost can form")
    void lifetimeIsShort() {
        // A vanilla flame lives around thirty ticks. At a sprint that is several blocks of tail; the point of
        // the constant is to be well under it.
        assertTrue(EntityParticleEmitter.DEFAULT_LIFETIME > 0, "a zero lifetime would render nothing");
        assertTrue(EntityParticleEmitter.DEFAULT_LIFETIME <= 12,
                "lifetime " + EntityParticleEmitter.DEFAULT_LIFETIME + " is long enough to smear again");
    }

    @Test
    @DisplayName("A lifetime is always set, and never to zero")
    void everyEmissionClampsLifetime() throws IOException {
        String src = source("client", "vfx", "EntityParticleEmitter.java");
        assertTrue(src.contains("particle.setLifetime("), "the emitter must set a lifetime");
        assertTrue(src.contains("setLifetime(Math.max(1, lifetime))"),
                "a caller passing zero or less would make the particle vanish on its first tick");
    }

    // ═══════════════════════════════════════════
    // WHERE THE MOTION COMES FROM
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Motion is read from the tick's position delta, not from getDeltaMovement")
    void motionComesFromThePositionDelta() throws IOException {
        // getDeltaMovement is the trap here: on the client a mob is moved by interpolating server position
        // packets, so its delta-movement vector does not reflect the motion that is actually being drawn, and
        // the aura would smear exactly as before on every entity except the local player.
        String src = source("client", "vfx", "EntityParticleEmitter.java");
        assertTrue(src.contains("anchor.xOld") && src.contains("anchor.yOld") && src.contains("anchor.zOld"),
                "inheritedMotion must read the old-position fields");
        assertFalse(src.contains("anchor.getDeltaMovement()"),
                "getDeltaMovement is unreliable for client-side mobs; use the position delta");
    }

    @Test
    @DisplayName("Emission is suppressed while paused and on minimal particles")
    void suppressionCoversPauseAndSettings() throws IOException {
        String src = source("client", "vfx", "EntityParticleEmitter.java");
        assertTrue(src.contains("mc.isPaused()"),
                "a paused tick freezes tickCount, so cadence gates stick and particles pile onto one point");
        assertTrue(src.contains("ParticleStatus.MINIMAL"), "the player's particle setting must be honoured");
        assertTrue(src.contains("ParticleStatus.DECREASED"),
                "reaching the particle engine directly bypasses vanilla's thinning; it has to be reproduced");
    }

    @Test
    @DisplayName("Going direct to the particle engine still culls by distance")
    void distanceCullIsPreserved() throws IOException {
        // Level.addParticle culls past 32 blocks from the camera. The emitter skips that method to get a
        // lifetime handle, so it owes the same cull.
        String src = source("client", "vfx", "EntityParticleEmitter.java");
        assertTrue(src.contains("getMainCamera().getPosition().distanceToSqr"),
                "the emitter must reproduce the camera distance cull it bypassed");
        assertTrue(src.contains("1024.0"), "the cull radius should stay at vanilla's 32 blocks squared");
    }

    // ═══════════════════════════════════════════
    // NO RENDERER MAY GO AROUND THE EMITTER
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("The elemental aura renderer emits only through the emitter")
    void elementAuraRendererUsesTheEmitter() throws IOException {
        String src = source("element", "client", "ElementAuraRenderer.java");
        assertTrue(src.contains("EntityParticleEmitter"), "the renderer must route through the emitter");
        assertFalse(src.contains("level.addParticle") || src.contains("addAlwaysVisibleParticle"),
                "a direct addParticle call reintroduces the ghost for that element");
    }

    @Test
    @DisplayName("The VFX aura renderer emits only through the emitter")
    void vfxAuraRendererUsesTheEmitter() throws IOException {
        String src = source("client", "vfx", "AuraRenderer.java");
        assertTrue(src.contains("EntityParticleEmitter.emit"), "the renderer must route through the emitter");
        assertFalse(src.contains("addParticle"),
                "a direct addParticle call reintroduces the ghost for VFX auras");
    }

    @Test
    @DisplayName("Motion is resolved once per entity, not once per particle")
    void motionIsResolvedPerEntity() throws IOException {
        // Both renderers emit several particles per entity per tick. Resolving the same vector inside the inner
        // loop would be wasted work on the hottest path either renderer has.
        for (String[] file : new String[][] {
                {"element", "client", "ElementAuraRenderer.java"},
                {"client", "vfx", "AuraRenderer.java"}}) {
            String src = source(file);
            assertTrue(src.contains("EntityParticleEmitter.inheritedMotion"),
                    String.join("/", file) + " should hoist the motion vector out of its particle loop");
        }
    }
}
