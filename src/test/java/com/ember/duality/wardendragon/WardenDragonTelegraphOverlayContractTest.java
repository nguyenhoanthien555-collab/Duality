package com.ember.duality.wardendragon;

import com.ember.duality.wardendragon.WardenDragonTimings.Clip;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The contract for the AI engagement's answer to "the attacks arrive from nowhere": the telegraph
 * overlay. Three parties have to agree for the warning to be worth reading - the entity that knows
 * when the window is open, the renderer that draws the shape, and the kit's own volumes that decide
 * what actually hurts - and this suite pins all three to one another.
 *
 * <p>WHY SOURCE PINS FOR THE CLIENT HALF. The renderer lives behind Minecraft's client bootstrap:
 * nothing in this source set can construct a render pass, so the overlay is asserted as source
 * tokens - the same discipline the other entity-level suites work under. What the tokens pin is the
 * design's load-bearing rules: the overlay is geometry through the lightning render type (which no
 * particle setting can switch off - the owner's client runs Minimal, where
 * {@code LevelRenderer#addParticleInternal} drops every non-forced particle, which is why the fight's
 * authored warnings were invisible in the first place), it reads only the server's synched
 * publication (never a client-side guess at the animation clock), and the shape it draws is the
 * volume's own numbers (the same {@code acos(arcDot)} width and {@code horizontalReach} the impact
 * resolution and the selection brain use).
 *
 * <p>The kit's half is behavioural: the authored windows are real - every clip that warns opens its
 * warning before its body commits, and closes it on the tick its damage lands - and the two-clip
 * dive publishes its partner's landing zone for the whole of a marker-less rise, because a rise
 * with no markers is a warning that lasts exactly as long as the rise does.
 */
@DisplayName("Warden Dragon telegraph overlay")
class WardenDragonTelegraphOverlayContractTest {
    private static final Path RENDERER = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "client", "WardenDragonRenderer.java");
    private static final Path ROLLBACK_RENDERER = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "client", "WardenDragonRollbackRenderer.java");
    private static final Path VFX = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "client", "WardenDragonVfxRenderer.java");
    private static final Path ENTITY = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonEntity.java");
    private static final Path GOAL = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonAttackGoal.java");
    private static final Path BRAIN = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonBrain.java");

    @Test
    @DisplayName("the overlay is coded geometry through REACTION_GLOW, never particles")
    void theOverlayIsGeometryNotParticles() throws IOException {
        String vfx = Files.readString(VFX);
        String renderer = Files.readString(RENDERER);
        String rollback = Files.readString(ROLLBACK_RENDERER);
        assertTrue(vfx.contains("buffer.getBuffer(WdRenderTypes.WD_GLOW)")
                        && vfx.contains("SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE"),
                "the overlay draws through the alpha-weighted depth-tested additive WD_GLOW render type");
        assertTrue(vfx.contains("ReactionShapes.disc(") && vfx.contains("ReactionShapes.ring(")
                        && vfx.contains("ReactionShapes.arc("),
                "telegraphs reuse the shared ReactionShapes geometry library");
        assertTrue(vfx.contains("WardenDragonHitVolume.mouthOrigin("),
                "mouth-emitted telegraphs and beams originate at mouthOrigin");
        assertTrue(vfx.contains("taperedBeam(") && vfx.contains("hemisphere("),
                "active VFX render volumetric beams, breath cones, and shockwave domes");
        assertTrue(renderer.contains(
                "super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);"));
        assertTrue(renderer.contains(
                "WardenDragonVfxRenderer.render(entity, partialTicks, poseStack, buffer);"));
        assertTrue(rollback.contains(
                "WardenDragonVfxRenderer.render(entity, partialTicks, poseStack, buffer);"));
        assertTrue(renderer.contains(
                "withScale(WardenDragonEntity.RENDER_SCALE, WardenDragonEntity.RENDER_SCALE);"));
        assertFalse(vfx.contains(".sendParticles("));
        assertFalse(vfx.contains(".addParticle("));
    }

    @Test
    @DisplayName("the overlay reads only the server's publication, never the animation clock")
    void theOverlayReadsOnlyTheServersPublication() throws IOException {
        String vfx = Files.readString(VFX);
        assertTrue(vfx.contains("entity.telegraphAttack()"));
        assertTrue(vfx.contains("entity.telegraphAnchor()"));
        assertTrue(vfx.contains("entity.telegraphProgress()"));
        assertTrue(vfx.contains("entity.vfxEventType()"));
        assertTrue(vfx.contains("entity.vfxEventAttack()"));
        assertTrue(vfx.contains("entity.vfxEventStartTick()"));
        assertFalse(vfx.contains("getCombat()"));
        assertFalse(vfx.contains("getAnimator"));

        String entity = Files.readString(ENTITY).replace("\r\n", "\n");
        assertTrue(entity.contains("EntityDataAccessor<Integer> TELEGRAPH_ATTACK ="));
        assertTrue(entity.contains("EntityDataAccessor<Float> TELEGRAPH_PROGRESS ="));
        assertTrue(entity.contains("EntityDataAccessor<Vector3f> TELEGRAPH_ANCHOR ="));
        assertTrue(entity.contains("EntityDataSerializers.VECTOR3"));
        assertTrue(entity.contains("NO_ANCHOR = new Vector3f(Float.NEGATIVE_INFINITY, 0.0F, 0.0F);"));
        assertTrue(entity.contains("this.entityData.define(TELEGRAPH_ATTACK, 0);"));
        assertTrue(entity.contains("this.entityData.define(TELEGRAPH_PROGRESS, 0.0F);"));
        assertTrue(entity.contains("this.entityData.define(TELEGRAPH_ANCHOR, NO_ANCHOR);"));
        assertTrue(entity.contains("this.publishTelegraph(attack);"));
        assertTrue(entity.contains("telegraphing.ordinal() + 1"));
        assertTrue(entity.contains("int open = clip.hasTelegraph() ? clip.telegraph() : 0;"));
        assertTrue(entity.contains("int close = clip.hasImpact() ? clip.impact() : clip.lengthTicks();"));
        assertTrue(entity.contains("return position >= open && position < close;"));
        assertTrue(entity.contains("if (published <= 0 || published > WardenDragonAttack.values().length)"));
        assertTrue(entity.contains("return WardenDragonAttack.values()[published - 1];"));
    }

    @Test
    @DisplayName("the shape drawn is the volume that hurts")
    void theShapeDrawnIsTheVolumeThatHurts() throws IOException {
        String source = Files.readString(VFX);
        assertTrue(source.contains("attack.horizontalReach(entity.getBbWidth())"));
        assertTrue(source.contains("attack.isRadial()"));
        assertTrue(source.contains("attack.secondaryReachScale()"));
        assertTrue(source.contains("Math.acos(Math.min(1.0D, attack.arcDot()))"));
        assertTrue(source.contains("attack.axisOffsetDegrees()"));
        assertTrue(source.contains("Mth.rotLerp(partialTicks, entity.yBodyRotO, entity.yBodyRot)"));
    }

    @Test
    @DisplayName("the wind-up draws its partner's landing zone, at the captured anchor")
    void theWindUpDrawsItsPartnersLandingZone() throws IOException {
        String vfx = Files.readString(VFX);
        assertTrue(vfx.contains("WardenDragonAttack.byClip(telegraph.followUpClip())"));
        assertTrue(vfx.contains("anchor.x - entityX"));

        Clip rise = WardenDragonAttack.DIVE_RISE.clip();
        assertFalse(rise.hasTelegraph());
        assertFalse(rise.hasImpact());
        assertEquals("WD_CHARGE_IMPACT", WardenDragonAttack.DIVE_RISE.followUpClip());
        WardenDragonAttack impact = WardenDragonAttack.byClip(
                WardenDragonAttack.DIVE_RISE.followUpClip());
        assertSame(WardenDragonAttack.DIVE_IMPACT, impact);
        assertTrue(impact.isRadial());
        assertEquals(9.25D, impact.horizontalReach(7.5D), 0.001D,
                "DIVE_IMPACT uses EDGE_OFFSET (3.75 + 5.5 = 9.25) so the shockwave clears the 7.5x7.5 box");
    }

    @Test
    @DisplayName("exactly the anchored casts publish an anchor, and every disarm drops it")
    void exactlyTheAnchoredCastsPublishAnAnchorAndDisarmDropsIt() throws IOException {
        assertEquals(EnumSet.of(WardenDragonAttack.SCULK_TENDRIL_CAST, WardenDragonAttack.CRYSTAL_ERUPTION),
                EnumSet.copyOf(java.util.Arrays.stream(WardenDragonAttack.values())
                        .filter(WardenDragonAttack::isAnchoredVolume)
                        .toList()));

        String entity = Files.readString(ENTITY).replace("\r\n", "\n");
        assertTrue(entity.contains(
                "!(telegraphing.isAnchoredVolume() || telegraphing.followUpClip() != null\n"
                        + "                || telegraphing == WardenDragonAttack.DIVE_IMPACT)"));
        assertTrue(entity.contains("private void clearImpactAnchor()"));
        assertTrue(entity.contains("this.impactAnchor = null;"));
        assertTrue(entity.contains("this.entityData.set(TELEGRAPH_ANCHOR, NO_ANCHOR);\n"
                + "        this.entityData.set(TELEGRAPH_ATTACK, 0);"));
        // enterBossPhase, hurt stagger, poise-break shatter stagger, and die each disarm the anchor.
        int disarms = entity.split("this\\.clearImpactAnchor\\(\\);", -1).length - 1;
        assertEquals(4, disarms);
    }

    @Test
    @DisplayName("every authored warning opens before the body commits and closes on its damage")
    void everyAuthoredWarningIsARealWindow() {
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            Clip clip = attack.clip();
            if (!clip.hasTelegraph()) {
                continue;
            }
            assertTrue(clip.hasCharge(),
                    attack + " warns but never commits: a warning without a commitment is noise");
            assertTrue(clip.telegraph() < clip.charge(),
                    attack + "'s warning must open before the body commits, or it is not a warning "
                            + "- it is a spoiler for damage already locked in");
            if (clip.hasImpact()) {
                assertTrue(clip.telegraph() < clip.impact(),
                        attack + "'s warning window is empty: the close tick would land at or "
                                + "before the open tick");
                assertTrue(clip.impact() <= clip.lengthTicks(),
                        attack + "'s damage marker lands past its own clip");
            }
        }
    }

    @Test
    @DisplayName("the hunt is a ring: stand-off, orbit steps, and the flip per committed clip")
    void theHuntIsARingNotABeeline() throws IOException {
        String goal = Files.readString(GOAL);
        assertTrue(goal.contains("STANDOFF_BLOCKS = 6.75D"),
                "the dragon fights from a named ring radius (bbWidth/2 + 3.0) for the 7.5x7.5 box");
        assertTrue(goal.contains("WardenDragonHitVolume.mouthOrigin("),
                "mouth-emitted decisions evaluate distance and bearing from mouthOrigin");
        assertTrue(goal.contains("ORBIT_STEP_DEGREES = 36.0D"));
        assertTrue(goal.contains("this.orbitDirection = -this.orbitDirection;"),
                "every committed clip flips the circle: strike, then pace the ring the other way");
        assertTrue(goal.contains("standoffPoint"),
                "the approach walks to a point on the ring, never the target's own position");
        assertTrue(goal.contains("targetBearing("),
                "the goal gathers the signed bearing the brain's arc honesty needs");

        String brain = Files.readString(BRAIN);
        assertTrue(brain.contains("REAR_BEARING_DEGREES = 104.5"));
        assertTrue(brain.contains("RECENT_MEMORY = 3"));
        assertTrue(brain.contains("arcCovers"),
                "selection asks the same arc question the impact volume asks, so the dragon never "
                        + "swings at a lane nothing stands in");
    }
}
