package com.ember.duality.dawnseraph;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SolarielVfxPacketTest {

    @Test
    void roundTripsCasterIdAndPayload() {
        SolarielVfxPacket out = new SolarielVfxPacket(
                42, SolarielVfxPacket.KIND_RAIN_FOLLOWUP,
                1.5, 64.0, -3.25, 1.5, 88.0, -3.25, 3.8F);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        SolarielVfxPacket.encode(out, buf);
        SolarielVfxPacket in = SolarielVfxPacket.decode(buf);

        assertEquals(42, in.casterId);
        assertEquals(SolarielVfxPacket.KIND_RAIN_FOLLOWUP, in.kind);
        assertEquals(1.5, in.x, 1e-6);
        assertEquals(64.0, in.y, 1e-6);
        assertEquals(-3.25, in.z, 1e-6);
        assertEquals(88.0, in.ty, 1e-6);
        assertEquals(3.8F, in.param, 1e-6);
    }

    @Test
    void decodesLegacyBufferWithoutCasterIdAsMinusOne() {
        FriendlyByteBuf legacy = new FriendlyByteBuf(Unpooled.buffer());
        legacy.writeByte(SolarielVfxPacket.KIND_SWEEP);
        legacy.writeDouble(10.0); legacy.writeDouble(70.0); legacy.writeDouble(20.0);
        legacy.writeDouble(15.0); legacy.writeDouble(70.0); legacy.writeDouble(25.0);
        legacy.writeFloat(7.5F);

        SolarielVfxPacket in = SolarielVfxPacket.decode(legacy);
        assertEquals(-1, in.casterId);
        assertEquals(SolarielVfxPacket.KIND_SWEEP, in.kind);
        assertEquals(7.5F, in.param, 1e-6);
    }
}
