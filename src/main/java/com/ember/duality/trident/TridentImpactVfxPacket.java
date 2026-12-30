package com.ember.duality.trident;

import com.ember.duality.network.ModNetwork;
import com.ember.duality.trident.client.TridentImpactVfxRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * Purely cosmetic S2C packet spawning coded-geometry 3D elemental impact rings and pillars
 * for the nine Primordial Tridents (amplified when Awakened Tier 2).
 */
public final class TridentImpactVfxPacket {

    public static final byte STYLE_RING = 0;
    public static final byte STYLE_PILLAR = 1;
    public static final byte STYLE_MOLTEN = 2;
    public static final byte STYLE_UPDRAFT = 3;

    // v3.2.0 — 9 distinct elemental impact silhouettes (one per Aspect).
    public static final byte STYLE_WATER = 10;
    public static final byte STYLE_FIRE = 11;
    public static final byte STYLE_EARTH = 12;
    public static final byte STYLE_LIGHTNING = 13;
    public static final byte STYLE_ICE = 14;
    public static final byte STYLE_NATURE = 15;
    public static final byte STYLE_LIGHT = 16;
    public static final byte STYLE_DARKNESS = 17;
    public static final byte STYLE_WIND = 18;

    public final double x;
    public final double y;
    public final double z;
    public final int accentColor;
    public final byte style;
    public final boolean awakened;

    public TridentImpactVfxPacket(double x, double y, double z, int accentColor,
                                  byte style, boolean awakened) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.accentColor = accentColor;
        this.style = style;
        this.awakened = awakened;
    }

    public static void send(ServerLevel level, double x, double y, double z,
                            int accentColor, byte style, boolean awakened) {
        ModNetwork.CHANNEL.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, 64.0D, level.dimension())),
                new TridentImpactVfxPacket(x, y, z, accentColor, style, awakened));
    }

    public static void encode(TridentImpactVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeInt(msg.accentColor);
        buf.writeByte(msg.style);
        buf.writeBoolean(msg.awakened);
    }

    public static TridentImpactVfxPacket decode(FriendlyByteBuf buf) {
        return new TridentImpactVfxPacket(
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readInt(),
                buf.readByte(),
                buf.readBoolean());
    }

    public static void handle(TridentImpactVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                TridentImpactVfxRenderer.enqueue(msg.x, msg.y, msg.z,
                        msg.accentColor, msg.style, msg.awakened)));
        ctx.get().setPacketHandled(true);
    }
}
