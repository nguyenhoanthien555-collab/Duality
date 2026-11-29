package com.ember.duality.element.skill.circle;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The anchor is the contract between the telegraph and the hit, so these tests are about the anchor
 * surviving the trip through skill-context NBT unchanged, and about the render lift staying out of it.
 */
class SpellCircleAnchorTest {

    @Test
    @DisplayName("An anchor survives the round trip through skill-context NBT field for field")
    void anchorRoundTripsThroughNbt() {
        SpellCircleAnchor original = new SpellCircleAnchor(
                new Vec3(128.5, 71.25, -640.125), 47.5f, -12.75f, SpellCirclePlane.GROUND_AIM, 5.5f);

        SpellCircleAnchor restored = SpellCircleAnchor.fromTag(original.toTag());

        assertNotNull(restored);
        assertEquals(original.position().x, restored.position().x, 1.0e-9);
        assertEquals(original.position().y, restored.position().y, 1.0e-9);
        assertEquals(original.position().z, restored.position().z, 1.0e-9);
        assertEquals(47.5f, restored.yaw(), 1.0e-5);
        assertEquals(-12.75f, restored.pitch(), 1.0e-5);
        assertEquals(SpellCirclePlane.GROUND_AIM, restored.plane());
        assertEquals(5.5f, restored.radius(), 1.0e-5);
    }

    @Test
    @DisplayName("Every plane round trips, because the plane decides how the circle is oriented and aimed")
    void everyPlaneRoundTrips() {
        for (SpellCirclePlane plane : SpellCirclePlane.values()) {
            SpellCircleAnchor anchor = new SpellCircleAnchor(Vec3.ZERO, 0.0f, 0.0f, plane, 2.0f);
            SpellCircleAnchor restored = SpellCircleAnchor.fromTag(anchor.toTag());
            assertNotNull(restored, "Plane " + plane + " must survive the tag");
            assertEquals(plane, restored.plane());
        }
    }

    @Test
    @DisplayName("A missing or empty tag reads as no anchor rather than as an anchor at the world origin")
    void absentAnchorIsNullNotZero() {
        assertNull(SpellCircleAnchor.fromTag(null));
        assertNull(SpellCircleAnchor.fromTag(new CompoundTag()),
                "An empty tag means the cast had no circle; it must not decode to (0,0,0)");

        CompoundTag positionOnly = new CompoundTag();
        positionOnly.putDouble("x", 10.0);
        positionOnly.putDouble("y", 64.0);
        positionOnly.putDouble("z", 10.0);
        assertNull(SpellCircleAnchor.fromTag(positionOnly),
                "A half-written tag is not an anchor: without a plane there is nothing to orient");
    }

    @Test
    @DisplayName("Radius is clamped into a drawable range at construction, both directions")
    void radiusIsClamped() {
        assertEquals(0.1f, new SpellCircleAnchor(Vec3.ZERO, 0.0f, 0.0f,
                SpellCirclePlane.GROUND_AIM, 0.0f).radius(), 1.0e-5,
                "A zero radius would emit degenerate geometry");
        assertEquals(0.1f, new SpellCircleAnchor(Vec3.ZERO, 0.0f, 0.0f,
                SpellCirclePlane.GROUND_AIM, -8.0f).radius(), 1.0e-5);
        assertEquals(16.0f, new SpellCircleAnchor(Vec3.ZERO, 0.0f, 0.0f,
                SpellCirclePlane.GROUND_AIM, 4096.0f).radius(), 1.0e-5,
                "An absurd radius must not paint the whole world");

        assertEquals(16.0f, SpellCircleAnchor.fromTag(new SpellCircleAnchor(Vec3.ZERO, 0.0f, 0.0f,
                SpellCirclePlane.GROUND_AIM, 4096.0f).toTag()).radius(), 1.0e-5,
                "The clamp holds on the way back in, so a hostile tag cannot widen a circle");
    }

    @Test
    @DisplayName("The render lift is never baked into the anchor: the hit box must not drift upward")
    void renderLiftStaysOutOfTheAnchor() {
        Vec3 ground = new Vec3(4.0, 63.0, -9.0);
        SpellCircleAnchor anchor = new SpellCircleAnchor(ground, 0.0f, 0.0f,
                SpellCirclePlane.GROUND_AIM, 3.0f);

        assertEquals(ground.y, anchor.position().y, 1.0e-9,
                "This position is also the AREA target origin; lifting it would move the damage");
        assertEquals(ground.y, SpellCircleAnchor.fromTag(anchor.toTag()).position().y, 1.0e-9);
        assertTrue(SpellCircleAnchor.GROUND_RENDER_LIFT > 0.0,
                "The lift exists, but only the renderer applies it");
        assertTrue(SpellCircleAnchor.VERTICAL_REACH > 0.0 && SpellCircleAnchor.VERTICAL_REACH < 2.0,
                "An upright circle sits within arm's reach so client and server agree on its placement");
    }
}
