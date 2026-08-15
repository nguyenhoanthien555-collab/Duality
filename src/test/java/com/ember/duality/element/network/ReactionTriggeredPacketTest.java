package com.ember.duality.element.network;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ReactionTriggeredPacketTest {

    private static final ResourceLocation STEAM = new ResourceLocation("duality", "steam");
    private static final ResourceLocation FIRE = new ResourceLocation("duality", "fire");
    private static final ResourceLocation WATER = new ResourceLocation("duality", "water");

    @Test
    void testEncodeDecodeWithCoordinates() {
        CompoundTag meta = new CompoundTag();
        meta.putString("status", "vaporized");

        ReactionTriggeredPacket packet = new ReactionTriggeredPacket(
                42, 100.5, 64.0, -200.75, STEAM, FIRE, WATER, meta
        );

        assertEquals(42, packet.entityId());
        assertEquals(100.5, packet.x());
        assertEquals(64.0, packet.y());
        assertEquals(-200.75, packet.z());
        assertEquals(STEAM, packet.reactionId());
        assertEquals(FIRE, packet.primaryElement());
        assertEquals(WATER, packet.secondaryElement());
        assertEquals("vaporized", packet.metadata().getString("status"));

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        packet.encode(buf);

        ReactionTriggeredPacket decoded = ReactionTriggeredPacket.decode(buf);
        assertEquals(42, decoded.entityId());
        assertEquals(100.5, decoded.x(), 1e-6);
        assertEquals(64.0, decoded.y(), 1e-6);
        assertEquals(-200.75, decoded.z(), 1e-6);
        assertEquals(STEAM, decoded.reactionId());
        assertEquals(FIRE, decoded.primaryElement());
        assertEquals(WATER, decoded.secondaryElement());
        assertEquals("vaporized", decoded.metadata().getString("status"));
    }
}
