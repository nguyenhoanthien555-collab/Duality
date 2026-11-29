package com.ember.duality.network;

import com.ember.duality.client.ClientWorldEventState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server-to-Client packet syncing active world event state.
 *
 * <p>Tells clients which Living World event is active so they can render
 * environmental effects (fog, sky tint, weather parameters) via WorldEffectRenderer.
 *
 * <p>Sent when an event starts or ends. A null/empty event ID clears the active state.
 */
public class S2CWorldEventStatePacket {

    private final String eventId;  // null or empty = clear active event

    public S2CWorldEventStatePacket(String eventId) {
        this.eventId = eventId;
    }

    public static void encode(S2CWorldEventStatePacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.eventId != null ? msg.eventId : "");
    }

    public static S2CWorldEventStatePacket decode(FriendlyByteBuf buf) {
        String id = buf.readUtf();
        return new S2CWorldEventStatePacket(id.isEmpty() ? null : id);
    }

    public static void handle(S2CWorldEventStatePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                    ClientWorldEventState.setActiveEvent(msg.eventId)
            );
        });
        ctx.get().setPacketHandled(true);
    }
}
