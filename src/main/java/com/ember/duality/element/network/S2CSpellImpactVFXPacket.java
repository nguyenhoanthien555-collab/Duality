package com.ember.duality.element.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Immutable network packet notifying clients when a spell projectile or instant skill impacts.
 * Triggers element-specific impact visual effects at the specified world position.
 */
public record S2CSpellImpactVFXPacket(
        double x,
        double y,
        double z,
        ResourceLocation elementId,
        ResourceLocation skillId
) {
    public S2CSpellImpactVFXPacket {
        Objects.requireNonNull(elementId, "Element ID cannot be null in S2CSpellImpactVFXPacket");
        Objects.requireNonNull(skillId, "Skill ID cannot be null in S2CSpellImpactVFXPacket");
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeResourceLocation(elementId);
        buf.writeResourceLocation(skillId);
    }

    public static S2CSpellImpactVFXPacket decode(FriendlyByteBuf buf) {
        double x = buf.readDouble();
        double y = buf.readDouble();
        double z = buf.readDouble();
        ResourceLocation elementId = buf.readResourceLocation();
        ResourceLocation skillId = buf.readResourceLocation();
        return new S2CSpellImpactVFXPacket(x, y, z, elementId, skillId);
    }

    public static void handle(S2CSpellImpactVFXPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientElementNetworkHandler.handleSpellImpactVFX(msg)));
        ctx.get().setPacketHandled(true);
    }
}
