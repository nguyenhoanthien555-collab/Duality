package com.ember.duality.network;

import com.ember.duality.client.hud.LegendaryStacksClientData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * The wielder-side legendary stack counters, sent to the one player they belong to.
 *
 * <p>All five ride in one packet rather than one packet each because they are read in one place -- a tooltip --
 * and are produced by one tick pass. Five var-ints is smaller than five packet headers, and one message means
 * one change check instead of five.
 *
 * @see LegendaryStacksClientData for why these counters cannot be read from the client without this
 */
public class S2CLegendaryStacksPacket {

    private final int astral;
    private final int ward;
    private final int brace;
    private final int seething;
    private final int phantom;

    public S2CLegendaryStacksPacket(int astral, int ward, int brace, int seething, int phantom) {
        this.astral = astral;
        this.ward = ward;
        this.brace = brace;
        this.seething = seething;
        this.phantom = phantom;
    }

    int astral() {
        return astral;
    }

    int ward() {
        return ward;
    }

    int brace() {
        return brace;
    }

    int seething() {
        return seething;
    }

    int phantom() {
        return phantom;
    }

    public static void encode(S2CLegendaryStacksPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.astral);
        buf.writeVarInt(packet.ward);
        buf.writeVarInt(packet.brace);
        buf.writeVarInt(packet.seething);
        buf.writeVarInt(packet.phantom);
    }

    public static S2CLegendaryStacksPacket decode(FriendlyByteBuf buf) {
        return new S2CLegendaryStacksPacket(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(S2CLegendaryStacksPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> LegendaryStacksClientData.set(packet.astral, packet.ward, packet.brace,
                packet.seething, packet.phantom));
        ctx.get().setPacketHandled(true);
    }
}
