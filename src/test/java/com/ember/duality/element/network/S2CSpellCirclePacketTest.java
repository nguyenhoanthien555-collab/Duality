package com.ember.duality.element.network;

import com.ember.duality.element.skill.circle.SpellCircleAnchor;
import com.ember.duality.element.skill.circle.SpellCirclePhase;
import com.ember.duality.element.skill.circle.SpellCirclePlane;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Codec coverage for the one packet the circle feature adds.
 *
 * <p>The window carried here is the only thing keeping a long channel's visual in step with the cast, so
 * a tick stamp that survived encoding as a truncated int would desynchronise every circle on a
 * long-running world. These tests read the buffer back rather than trusting the record.
 */
class S2CSpellCirclePacketTest {

    private static final ResourceLocation CIRCLE = new ResourceLocation("duality", "circle/fire_meteor");

    private static S2CSpellCirclePacket roundTrip(S2CSpellCirclePacket packet) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        packet.encode(buf);
        S2CSpellCirclePacket decoded = S2CSpellCirclePacket.decode(buf);
        assertEquals(0, buf.readableBytes(), "decode must consume exactly what encode wrote");
        return decoded;
    }

    @Test
    @DisplayName("Every field of a charge packet survives the wire, tick stamps included")
    void chargePacketRoundTrips() {
        S2CSpellCirclePacket packet = new S2CSpellCirclePacket(
                4711, CIRCLE, SpellCirclePhase.CHARGING, SpellCirclePlane.GROUND_AIM,
                new Vec3(1024.5, 71.75, -2048.25), 137.5f, -33.25f, 6.5f,
                123_456_789L, 123_456_809L, 4);

        S2CSpellCirclePacket decoded = roundTrip(packet);

        assertEquals(4711, decoded.casterEntityId());
        assertEquals(CIRCLE, decoded.circleId());
        assertEquals(SpellCirclePhase.CHARGING, decoded.phase());
        assertEquals(SpellCirclePlane.GROUND_AIM, decoded.plane());
        assertEquals(1024.5, decoded.position().x, 1.0e-9);
        assertEquals(71.75, decoded.position().y, 1.0e-9);
        assertEquals(-2048.25, decoded.position().z, 1.0e-9);
        assertEquals(137.5f, decoded.yaw(), 1.0e-5);
        assertEquals(-33.25f, decoded.pitch(), 1.0e-5);
        assertEquals(6.5f, decoded.radius(), 1.0e-5);
        assertEquals(123_456_789L, decoded.startTick(), "A long-lived world's game time must not truncate");
        assertEquals(123_456_809L, decoded.endTick());
        assertEquals(4, decoded.charmRung(),
                "The rung decides how the inscription is drawn, so it has to survive the wire like the rest");
    }

    @Test
    @DisplayName("The rung rides along from the cast, and a malformed one degrades to Basic")
    void rungTravelsAndFloorsAtBasic() {
        SpellCircleAnchor anchor = new SpellCircleAnchor(
                Vec3.ZERO, 0.0f, 0.0f, SpellCirclePlane.VERTICAL_AIM, 3.0f);

        for (int rung = 1; rung <= 5; rung++) {
            assertEquals(rung, roundTrip(S2CSpellCirclePacket.of(
                            1, CIRCLE, SpellCirclePhase.RELEASE, anchor, 0L, 0L, rung)).charmRung(),
                    "Rung " + rung + " must reach the renderer as itself");
        }

        // Floored rather than refused: a circle is the only telegraph an active cast has, and dropping it
        // over a presentation value would hide the cast entirely.
        assertEquals(1, roundTrip(S2CSpellCirclePacket.of(
                        1, CIRCLE, SpellCirclePhase.RELEASE, anchor, 0L, 0L, 0)).charmRung(),
                "A zero rung must read as Basic");
        assertEquals(1, roundTrip(S2CSpellCirclePacket.of(
                        1, CIRCLE, SpellCirclePhase.RELEASE, anchor, 0L, 0L, -7)).charmRung(),
                "A negative rung must not reach a varint write, which cannot encode it");
    }

    @Test
    @DisplayName("Every phase and plane pairing decodes back to itself")
    void everyPhaseAndPlaneRoundTrips() {
        for (SpellCirclePhase phase : SpellCirclePhase.values()) {
            for (SpellCirclePlane plane : SpellCirclePlane.values()) {
                S2CSpellCirclePacket decoded = roundTrip(new S2CSpellCirclePacket(
                        1, CIRCLE, phase, plane, Vec3.ZERO, 0.0f, 0.0f, 2.0f, 40L, 60L, 3));
                assertEquals(phase, decoded.phase(), "Phase " + phase + " must survive the wire");
                assertEquals(plane, decoded.plane(), "Plane " + plane + " must survive the wire");
            }
        }
    }

    @Test
    @DisplayName("A packet built from an anchor carries the anchor's placement, not a re-derived one")
    void packetFromAnchorCarriesTheAnchor() {
        SpellCircleAnchor anchor = new SpellCircleAnchor(
                new Vec3(12.5, 64.0, 30.25), 90.0f, 15.0f, SpellCirclePlane.GROUND_AIM, 4.0f);

        S2CSpellCirclePacket packet = S2CSpellCirclePacket.of(
                9, CIRCLE, SpellCirclePhase.CHARGING, anchor, 200L, 220L, 5);

        assertEquals(anchor.position(), packet.position(),
                "The client must draw where the server locked the cast, to the block");
        assertEquals(anchor.yaw(), packet.yaw(), 1.0e-5);
        assertEquals(anchor.pitch(), packet.pitch(), 1.0e-5);
        assertEquals(anchor.plane(), packet.plane());
        assertEquals(anchor.radius(), packet.radius(), 1.0e-5,
                "Circle size is the skill's area, so it comes from the anchor rather than from the renderer");

        S2CSpellCirclePacket decoded = roundTrip(packet);
        assertEquals(anchor.position().x, decoded.position().x, 1.0e-9);
        assertEquals(anchor.radius(), decoded.radius(), 1.0e-5);
    }

    @Test
    @DisplayName("A packet with a missing id, phase, plane or position is refused at construction")
    void incompletePacketsAreRefused() {
        assertThrows(NullPointerException.class, () -> new S2CSpellCirclePacket(
                1, null, SpellCirclePhase.RELEASE, SpellCirclePlane.GROUND_AIM,
                Vec3.ZERO, 0.0f, 0.0f, 1.0f, 0L, 0L, 1));
        assertThrows(NullPointerException.class, () -> new S2CSpellCirclePacket(
                1, CIRCLE, null, SpellCirclePlane.GROUND_AIM,
                Vec3.ZERO, 0.0f, 0.0f, 1.0f, 0L, 0L, 1));
        assertThrows(NullPointerException.class, () -> new S2CSpellCirclePacket(
                1, CIRCLE, SpellCirclePhase.RELEASE, null,
                Vec3.ZERO, 0.0f, 0.0f, 1.0f, 0L, 0L, 1));
        assertThrows(NullPointerException.class, () -> new S2CSpellCirclePacket(
                1, CIRCLE, SpellCirclePhase.RELEASE, SpellCirclePlane.GROUND_AIM,
                null, 0.0f, 0.0f, 1.0f, 0L, 0L, 1));
        assertThrows(NullPointerException.class, () -> S2CSpellCirclePacket.of(
                1, CIRCLE, SpellCirclePhase.RELEASE, null, 0L, 0L, 1));
    }
}
