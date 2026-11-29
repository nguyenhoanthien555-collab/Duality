package com.ember.duality.client.particle;

import com.ember.duality.balance.BalanceZone;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Section J — The Call of God's Light/Dark Overload ambience was unreadable.
 *
 * <p>The relic's balance gauge is what drives the Overload zones, and {@link BalanceParticleHandler} is their
 * only sustained emitter. It filled the player's own volume — including eye height, a few centimetres from a
 * first-person camera — with particles that never expired and never moved with the player. Dark Overload was the
 * worst of it: wide {@code SMOKE} puffs across the viewport in the zone where the player takes the most damage.
 *
 * <p>These tests hold the geometry that keeps the crosshair clear, and hold the emitter routing so a later edit
 * cannot quietly restore the long-lived, camera-filling version.
 */
class BalanceParticleHandlerTest {

    private static String source(String... pathParts) throws IOException {
        return Files.readString(Path.of("src", "main", "java", "com", "ember", "duality")
                .resolve(Path.of(String.join("/", pathParts))));
    }

    private static String handler() throws IOException {
        return source("client", "particle", "BalanceParticleHandler.java");
    }

    // A default adult player: 1.8 blocks tall, eyes at 1.62.
    private static final double STANDING_HEIGHT = 1.8;
    private static final double STANDING_EYES = 1.62;

    // ═══════════════════════════════════════════
    // THE CROSSHAIR STAYS CLEAR
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("In first person the band ends below eye level")
    void firstPersonStopsBelowTheCamera() {
        double top = BalanceParticleHandler.BAND_BOTTOM
                + BalanceParticleHandler.bandTop(true, STANDING_HEIGHT, STANDING_EYES);
        assertTrue(top < STANDING_EYES,
                "band reaches " + top + " but the camera is at " + STANDING_EYES);
        assertTrue(STANDING_EYES - top >= BalanceParticleHandler.EYE_CLEARANCE - 1.0e-9,
                "the gap below the camera is " + (STANDING_EYES - top)
                        + ", less than the " + BalanceParticleHandler.EYE_CLEARANCE + " clearance");
    }

    @Test
    @DisplayName("Crouching and shrinking never push the band into the camera")
    void theClearanceHoldsAtEveryHeight() {
        // Sneaking is 1.5/1.27, crawling 0.6/0.4, and a shrink effect from another mod can go lower still.
        // Whatever the hitbox, a first-person particle must not end up at the camera.
        for (double eyes = 0.2; eyes <= 2.4; eyes += 0.05) {
            double bbHeight = eyes / 0.9;
            double top = BalanceParticleHandler.BAND_BOTTOM
                    + BalanceParticleHandler.bandTop(true, bbHeight, eyes);
            if (eyes - BalanceParticleHandler.EYE_CLEARANCE - BalanceParticleHandler.BAND_BOTTOM
                    > BalanceParticleHandler.MIN_BAND) {
                assertTrue(top < eyes, "at eye height " + eyes + " the band reached " + top);
            }
        }
    }

    @Test
    @DisplayName("A tiny hitbox still gets a band rather than nothing")
    void theBandNeverCollapses() {
        // Clamping to MIN_BAND can put a very short player's band at the camera, which is the right trade:
        // an invisible aura is a worse bug than a brief overlap on a 0.4-block-tall entity.
        assertEquals(BalanceParticleHandler.MIN_BAND,
                BalanceParticleHandler.bandTop(true, 0.1, 0.05), 1.0e-9);
        assertEquals(BalanceParticleHandler.MIN_BAND,
                BalanceParticleHandler.bandTop(false, 0.1, 0.05), 1.0e-9);
    }

    @Test
    @DisplayName("Third person uses the whole silhouette")
    void thirdPersonIsNotRestricted() {
        double firstPerson = BalanceParticleHandler.bandTop(true, STANDING_HEIGHT, STANDING_EYES);
        double thirdPerson = BalanceParticleHandler.bandTop(false, STANDING_HEIGHT, STANDING_EYES);
        assertTrue(thirdPerson > firstPerson,
                "the camera is outside the player in third person; the band should not be cut short");
        assertTrue(BalanceParticleHandler.BAND_BOTTOM + thirdPerson >= STANDING_HEIGHT,
                "third person should cover the player's full height");
    }

    @Test
    @DisplayName("The ring is far enough out to not be drawn on the lens")
    void theRingClearsTheCamera() {
        // A player's own hitbox is 0.6 wide, so anything under 0.3 is inside it. The camera's near plane is
        // 0.05; a particle spawned at the camera renders as a full-screen wash whatever its size.
        assertTrue(BalanceParticleHandler.RING_RADIUS > 0.3,
                "a radius of " + BalanceParticleHandler.RING_RADIUS + " is inside the player's own hitbox");
    }

    // ═══════════════════════════════════════════
    // PARTICLES EXPIRE AND TRAVEL WITH THE PLAYER
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Emission goes through the entity emitter, never straight to the level")
    void emissionRoutesThroughTheEmitter() throws IOException {
        String src = handler();
        assertTrue(src.contains("EntityParticleEmitter.emit"),
                "the ambience must emit through EntityParticleEmitter");
        assertFalse(src.contains("addParticle"),
                "level().addParticle leaves the default lifetime and no inherited motion in place, "
                        + "which is the bug this section fixed");
    }

    @Test
    @DisplayName("A lifetime is always supplied")
    void lifetimeIsClamped() throws IOException {
        assertTrue(handler().contains("EntityParticleEmitter.DEFAULT_LIFETIME"),
                "vanilla's own default is around sixty ticks, which is what let the ambience accumulate");
    }

    @Test
    @DisplayName("The player's movement is inherited, and resolved once per tick")
    void motionIsInheritedOnce() throws IOException {
        String src = handler();
        assertTrue(src.contains("EntityParticleEmitter.inheritedMotion"),
                "world-anchored particles smear behind a moving player");
        assertEquals(1, src.split("EntityParticleEmitter\\.inheritedMotion", -1).length - 1,
                "the motion is the same for every particle this tick; resolve it once");
    }

    @Test
    @DisplayName("Nothing is emitted while the game is paused")
    void pausingFreezesTheAmbience() throws IOException {
        String src = handler();
        assertTrue(src.contains("mc.isPaused()"),
                "ClientTickEvent keeps firing on the pause screen, stacking particles on a frozen position");
        assertTrue(src.contains("EntityParticleEmitter.suppressed(mc)"),
                "the player's particle setting must be honoured");
    }

    @Test
    @DisplayName("The balance-break fade still ticks before any particle gate")
    void theHudFadeIsNotStarved() throws IOException {
        // tickBreakEffect drives the balance-break screen flash, not a particle. Moving it behind the
        // particle-setting check would freeze that flash on screen for anyone playing on Minimal particles.
        String src = handler();
        int fade = src.indexOf("BalanceClientData.tickBreakEffect()");
        int gate = src.indexOf("EntityParticleEmitter.suppressed(mc)");
        assertTrue(fade > 0, "the fade tick must still happen here");
        assertTrue(gate > fade, "the fade must tick before the particle suppression check, not after");
    }

    // ═══════════════════════════════════════════
    // ZONE IDENTITY IS UNCHANGED
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Each zone keeps the particle types it always had")
    void theVisualLanguageIsPreserved() throws IOException {
        String src = handler();
        for (String expected : new String[] {
                "LIGHT_OVERLOAD", "ParticleTypes.END_ROD",
                "DARK_OVERLOAD", "ParticleTypes.SMOKE", "ParticleTypes.SOUL",
                "PERFECT_BALANCE", "ParticleTypes.SOUL_FIRE_FLAME",
                "ParticleTypes.FIREWORK"}) {
            assertTrue(src.contains(expected), "readability fix must not restyle the zones; missing " + expected);
        }
    }

    @Test
    @DisplayName("Exactly one zone visual can run per tick")
    void theZonesAreMutuallyExclusive() throws IOException {
        // The old firework test was abs(balance) <= 20, a superset of Perfect Balance's abs(balance) <= 10,
        // so in combat at perfect balance both the sparkle and the firework fired.
        String src = handler();
        assertTrue(src.contains("switch (zone)"),
                "the zone visuals should be a single switch so two cannot overlap");
        assertFalse(src.contains("Math.abs(balance)"),
                "the overlapping numeric band test must be gone; BalanceZone already defines the bands");
    }

    @Test
    @DisplayName("Every zone the enum defines is accounted for")
    void noZoneIsForgotten() throws IOException {
        String src = handler();
        for (BalanceZone zone : BalanceZone.values()) {
            assertTrue(src.contains(zone.name()),
                    "zone " + zone + " has no branch, so it would silently have no ambience");
        }
    }

    // ═══════════════════════════════════════════
    // THE DENSITY CONTROL IS REAL
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("The density option is declared and actually read")
    void densityIsWiredUp() throws IOException {
        // The renderer config block already carries several values that are declared and never read by
        // anything; a readability control that did nothing would be worse than none at all.
        String config = source("registry", "DualityConfig.java");
        assertTrue(config.contains("balance_particle_density"), "the option must be defined");
        assertTrue(config.contains("balance_particles_enabled"), "the on/off switch must be defined");

        String src = handler();
        assertTrue(src.contains("DualityConfig.balanceParticleDensity"), "the density must be read");
        assertTrue(src.contains("DualityConfig.balanceParticlesEnabled"), "the switch must be read");
        assertTrue(src.contains("balanceParticlesEnabled == null") && src.contains("balanceParticleDensity != null"),
                "a HUD-rate read must survive a config spec that has not loaded yet");
    }
}
