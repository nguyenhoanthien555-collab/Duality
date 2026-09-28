package com.ember.duality.network;

import com.ember.duality.boss.ArbiterBossHandler;
import com.ember.duality.capability.DualityCapability;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * The Relic ritual — the player-facing verb that manifests the Threshold (doc 09 §5.1).
 *
 * <p>Intent only, like every packet in this mod: the client says "my wielder held the ritual
 * key", and the server decides everything that matters. The Relic gate lives here (the ritual is
 * The Call of God's to perform — the {@code /duality arbiter} debug route deliberately skips this
 * check), and every world-state question — the gate, an attempt already live, the profile — is
 * answered by {@link ArbiterBossHandler#manifest}, which speaks its own denials to the action
 * bar rather than trusting a client to show them.
 */
public class ThresholdRitualPacket {

    public ThresholdRitualPacket() {}

    public static void encode(ThresholdRitualPacket packet, FriendlyByteBuf buf) {}

    public static ThresholdRitualPacket decode(FriendlyByteBuf buf) {
        return new ThresholdRitualPacket();
    }

    public static void handle(ThresholdRitualPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;

            player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
                if (!data.hasRelicEquipped()) return;
                ArbiterBossHandler.manifest(player);
            });
        });
        ctx.get().setPacketHandled(true);
    }
}
