package com.ember.duality.element.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Immutable network packet notifying clients when an entity begins or releases a spell cast.
 * Triggers element-specific visual effects on client render threads.
 */
public record S2CSpellCastVFXPacket(
        int casterEntityId,
        ResourceLocation elementId,
        ResourceLocation skillId
) {
    public S2CSpellCastVFXPacket {
        Objects.requireNonNull(elementId, "Element ID cannot be null in S2CSpellCastVFXPacket");
        Objects.requireNonNull(skillId, "Skill ID cannot be null in S2CSpellCastVFXPacket");
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(casterEntityId);
        buf.writeResourceLocation(elementId);
        buf.writeResourceLocation(skillId);
    }

    public static S2CSpellCastVFXPacket decode(FriendlyByteBuf buf) {
        int casterId = buf.readVarInt();
        ResourceLocation elementId = buf.readResourceLocation();
        ResourceLocation skillId = buf.readResourceLocation();
        return new S2CSpellCastVFXPacket(casterId, elementId, skillId);
    }

    public static void handle(S2CSpellCastVFXPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientElementNetworkHandler.handleSpellCastVFX(msg)));
        ctx.get().setPacketHandled(true);
    }
}
