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
    private static final Path ENTITY = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonEntity.java");
    private static final Path GOAL = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonAttackGoal.java");
    private static final Path BRAIN = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonBrain.java");

    @Test
    @DisplayName("the overlay is geometry through the lightning render type, never particles")
    void theOverlayIsGeometryNotParticles() throws IOException {
        String source = Files.readString(RENDERER);
        // The coded path: untextured, full-bright, additive quads - the same primitive library the
        // reaction visuals moved to when the particle setting was found to be eating them.
        assertTrue(source.contains("buffer.getBuffer(RenderType.lightning())"),
                "the overlay draws through the lightning render type, which no options-screen "
                        + "setting can switch off");
        assertTrue(source.contains("ReactionShapes.disc(") && source.contains("ReactionShapes.ring(")
                        && source.contains("ReactionShapes.arc("),
                "radials draw a filled footprint with a rim ring and directionals draw arc bands, "
                        + "through the shared shape library rather than a private copy of it");
        // The mesh first: the overlay is drawn after the dragon, on the entry pose, or it would
        // inherit whatever frame super.render leaves unbalanced.
        assertTrue(source.contains(
                "super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);"));
        // And the pin the boss contract already owns survives the new render body.
        assertTrue(source.contains(
                "withScale(WardenDragonEntity.RENDER_SCALE, WardenDragonEntity.RENDER_SCALE);"));

        // What must never come back: the particle path this overlay exists to replace. Pinned as
        // call forms, not bare words - the class javadoc names the particle internals it replaced,
        // and prose is allowed to mention what the code must not do.
        assertFalse(source.contains(".sendParticles("),
                "the overlay is not a server particle burst");
        assertFalse(source.contains(".addParticle("),
                "the overlay is not a client particle either - the owner's Minimal setting drops "
                        + "those before they are created");
    }

    @Test
    @DisplayName("the overlay reads only the server's publication, never the animation clock")
    void theOverlayReadsOnlyTheServersPublication() throws IOException {
        String renderer = Files.readString(RENDERER);
        // The two synched reads, and nothing else about the dragon's intentions.
        assertTrue(renderer.contains("entity.telegraphAttack()"));
        assertTrue(renderer.contains("entity.telegraphAnchor()"));
        assertFalse(renderer.contains("getCombat()"),
                "the client never touches the combat machine: the window is the server's to "
                        + "compute, or the warning the player sees and the damage the server deals "
                        + "could disagree about timing");
        assertFalse(renderer.contains("getAnimator"),
                "the overlay never introspects the animation the way a client-side guess would");

        String entity = Files.readString(ENTITY);
        // The publication itself: ordinal-plus-one so zero can mean nothing, the vector slot for
        // the anchor, and the one writer called from the tick the machine position is read.
        assertTrue(entity.contains("EntityDataAccessor<Integer> TELEGRAPH_ATTACK ="));
        assertTrue(entity.contains("EntityDataAccessor<Vector3f> TELEGRAPH_ANCHOR ="));
        assertTrue(entity.contains("EntityDataSerializers.VECTOR3"));
        assertTrue(entity.contains("NO_ANCHOR = new Vector3f(Float.NEGATIVE_INFINITY, 0.0F, 0.0F);"),
                "the vector slot carries a bare Vector3f in 1.20.1, so \"no anchor\" is an "
                        + "unambiguous sentinel rather than an Optional the serializer cannot take");
        assertTrue(entity.contains("this.entityData.define(TELEGRAPH_ATTACK, 0);"));
        assertTrue(entity.contains("this.entityData.define(TELEGRAPH_ANCHOR, NO_ANCHOR);"));
        assertTrue(entity.contains("this.publishTelegraph(attack);"));
        assertTrue(entity.contains("telegraphing.ordinal() + 1"));
        // The window is the clip's own markers, closing on the tick the damage lands.
        assertTrue(entity.contains("int open = clip.hasTelegraph() ? clip.telegraph() : 0;"));
        assertTrue(entity.contains("int close = clip.hasImpact() ? clip.impact() : clip.lengthTicks();"));
        assertTrue(entity.contains("return position >= open && position < close;"));
        // A value that does not resolve to an attack reads as nothing, not as an arbitrary one.
        assertTrue(entity.contains("if (published <= 0 || published > WardenDragonAttack.values().length)"));
        assertTrue(entity.contains("return WardenDragonAttack.values()[published - 1];"));
    }

    @Test
    @DisplayName("the shape drawn is the volume that hurts")
    void theShapeDrawnIsTheVolumeThatHurts() throws IOException {
        String source = Files.readString(RENDERER);
        // The reach, the radial/directional split and the scaled second marker are the volume's own.
        assertTrue(source.contains("attack.horizontalReach(entity.getBbWidth())"));
        assertTrue(source.contains("attack.isRadial()"));
        assertTrue(source.contains("attack.secondaryReachScale()"));
        // The width is the impact volume's own arc rule, restated - not a decorative sector.
        assertTrue(source.contains("Math.acos(Math.min(1.0D, attack.arcDot()))"));
        assertTrue(source.contains("attack.axisOffsetDegrees()"),
                "the arc's heading carries the kit's own axis offset, so the band points where the "
                        + "damage points however the body is turned");
    }

    @Test
    @DisplayName("the wind-up draws its partner's landing zone, at the captured anchor")
    void theWindUpDrawsItsPartnersLandingZone() throws IOException {
        // The renderer resolves the partner clip rather than drawing the marker-less rise itself.
        String renderer = Files.readString(RENDERER);
        assertTrue(renderer.contains("WardenDragonAttack.byClip(telegraph.followUpClip())"),
                "a wind-up's promise is its partner's landing zone: the dive rise draws the impact "
                        + "half's volume at the anchor");
        assertTrue(renderer.contains("anchor.x - Mth.lerp(partialTicks, entity.xOld, entity.getX())"),
                "anchored shapes are translated from the entity's pose to the anchor's ground");

        // And the dive really is a two-clip sequence whose rise has no markers of its own: the
        // whole rise is the warning, and the impact half is a radial whose edge the overlay draws.
        Clip rise = WardenDragonAttack.DIVE_RISE.clip();
        assertFalse(rise.hasTelegraph(),
                "the rise's clip has no TELEGRAPH marker: the rise IS the telegraph");
        assertFalse(rise.hasImpact(),
                "the rise deals no damage of its own; the impact half does");
        assertEquals("WD_CHARGE_IMPACT", WardenDragonAttack.DIVE_RISE.followUpClip());
        WardenDragonAttack impact = WardenDragonAttack.byClip(
                WardenDragonAttack.DIVE_RISE.followUpClip());
        assertSame(WardenDragonAttack.DIVE_IMPACT, impact);
        assertTrue(impact.isRadial());
        assertEquals(6.0D, impact.horizontalReach(6.0D), 0.001D,
                "the landing zone's edge is the impact half's own reach, entity-centred");
    }

    @Test
    @DisplayName("exactly the anchored casts publish an anchor, and every disarm drops it")
    void exactlyTheAnchoredCastsPublishAnAnchorAndDisarmDropsIt() throws IOException {
        // The publication rule: the anchor travels only with the attacks that use one.
        assertEquals(EnumSet.of(WardenDragonAttack.SCULK_TENDRIL_CAST, WardenDragonAttack.CRYSTAL_ERUPTION),
                EnumSet.copyOf(java.util.Arrays.stream(WardenDragonAttack.values())
                        .filter(WardenDragonAttack::isAnchoredVolume)
                        .toList()),
                "the anchored casts are exactly the two ground-zone skills, and nothing else "
                        + "pretends to land away from the dragon");

        String entity = Files.readString(ENTITY);
        assertTrue(entity.contains(
                "!(telegraphing.isAnchoredVolume() || telegraphing.followUpClip() != null)"));
        // The one disarm every early end of a sequence runs, and it drops the publication with the
        // anchor so the overlay can never go on promising a zone that is no longer coming.
        assertTrue(entity.contains("private void clearImpactAnchor()"));
        assertTrue(entity.contains("this.impactAnchor = null;"));
        assertTrue(entity.contains("this.entityData.set(TELEGRAPH_ANCHOR, NO_ANCHOR);\n"
                + "        this.entityData.set(TELEGRAPH_ATTACK, 0);"));
        int disarms = entity.split("this\\.clearImpactAnchor\\(\\);", -1).length - 1;
        assertEquals(3, disarms,
                "the stagger, the phase transition and death - the three things that end a sequence "
                        + "early - all disarm through the one helper");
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
        assertTrue(goal.contains("STANDOFF_BLOCKS = 4.5D"),
                "the dragon fights from a named ring radius, inside every melee selection reach "
                        + "and outside its own box's shove range");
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
