package com.ember.duality.saber;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client-to-server swing request — the air-swing half of the saber's trigger.
 *
 * <p>Vanilla only tells the server about a left-click when it resolves to something: an entity
 * ({@code AttackEntityEvent}) or a block. A slash at empty air resolves to nothing, so it never
 * crossed the wire — and until this packet existed, the blade only ignited on a hit, leaving the
 * wielder waving a dark hilt at the sky. The client fires this on {@code LeftClickEmpty} while
 * holding the saber, and the swing that begins is the ordinary swing: the same broadcast drives
 * every client's ribbon and held clip, and the active-window sweep still cuts anything the slash
 * passes through — swinging at air near a mob hits the mob, which is the point of a beam saber.
 *
 * <p>The payload is empty because it can carry no authority: the server re-derives every rule in
 * {@link SaberCombat#beginSwing} (the master switch, the held saber, the cadence law), and a
 * request that fails any of them is dropped exactly like a mid-swing click already is. The two
 * trigger halves cannot double-fire either — an entity click resolves through the server event
 * and never fires {@code LeftClickEmpty}, and the cadence law would refuse the second begin
 * anyway.
 */
public record SaberSwingRequestPacket() {

    public static void encode(SaberSwingRequestPacket pkt, FriendlyByteBuf buf) {
        // Empty by design: the wielder is the sender, the rules are the server's.
    }

    public static SaberSwingRequestPacket decode(FriendlyByteBuf buf) {
        return new SaberSwingRequestPacket();
    }

    public static void handle(SaberSwingRequestPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player != null) SaberCombat.beginSwing(player);
        });
        ctx.setPacketHandled(true);
    }
}
