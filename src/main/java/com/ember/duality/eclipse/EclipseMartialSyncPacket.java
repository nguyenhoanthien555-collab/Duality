package com.ember.duality.eclipse;

import com.ember.duality.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * S2C packet syncing the wielding player's Eclipse Blade martial arts state (Kiếm Ý, stance,
 * combo step, Hòa Khí, Sát Long, and effective charge ticks) for the minimalist crosshair HUD
 * and dynamic blade visual palette.
 */
public final class EclipseMartialSyncPacket {

    public final int qi;
    public final byte stance;
    public final byte comboStep;
    public final boolean harmonyActive;
    public final boolean dragonSlayerActive;
    public final int chargeTicks;

    public EclipseMartialSyncPacket(int qi, int stance, int comboStep,
                                    boolean harmonyActive, boolean dragonSlayerActive,
                                    int chargeTicks) {
        this.qi = EclipseMartialState.clampQi(qi);
        this.stance = (byte) (stance == EclipseMartialState.STANCE_LUNAR
                ? EclipseMartialState.STANCE_LUNAR
                : EclipseMartialState.STANCE_SOLAR);
        this.comboStep = (byte) Math.max(0, Math.min(EclipseMartialState.COMBO_STEPS - 1, comboStep));
        this.harmonyActive = harmonyActive;
        this.dragonSlayerActive = dragonSlayerActive;
        this.chargeTicks = Math.max(0, chargeTicks);
    }

    public static void encode(EclipseMartialSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.qi);
        buf.writeByte(msg.stance);
        buf.writeByte(msg.comboStep);
        buf.writeBoolean(msg.harmonyActive);
        buf.writeBoolean(msg.dragonSlayerActive);
        buf.writeVarInt(msg.chargeTicks);
    }

    public static EclipseMartialSyncPacket decode(FriendlyByteBuf buf) {
        return new EclipseMartialSyncPacket(
                buf.readVarInt(),
                buf.readByte(),
                buf.readByte(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readVarInt());
    }

    public static void handle(EclipseMartialSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                EclipseMartialClientState.update(
                        msg.qi, msg.stance, msg.comboStep,
                        msg.harmonyActive, msg.dragonSlayerActive, msg.chargeTicks)));
        ctx.get().setPacketHandled(true);
    }

    public static void send(ServerPlayer player, int qi, int stance, int comboStep,
                            boolean harmonyActive, boolean dragonSlayerActive, int chargeTicks) {
        if (player == null) return;
        ModNetwork.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> player),
                new EclipseMartialSyncPacket(qi, stance, comboStep,
                        harmonyActive, dragonSlayerActive, chargeTicks));
    }

    /**
     * Syncs only when the packed state differs from the last value sent to {@code player}.
     */
    public static void sendIfChanged(ServerPlayer player, EclipseMartialState state,
                                     long now, int chargeTicks) {
        if (player == null) return;
        boolean harmony = state.isHarmonyActive(now);
        boolean dragonSlayer = state.isDragonSlayerActive(now);
        int hash = state.qi()
                | (state.stance() << 9)
                | (state.comboStep() << 11)
                | (harmony ? (1 << 14) : 0)
                | (dragonSlayer ? (1 << 15) : 0)
                | (Math.min(chargeTicks, 255) << 16);
        if (EclipseMartialData.getLastSyncHash(player) == hash) return;
        EclipseMartialData.setLastSyncHash(player, hash);
        send(player, state.qi(), state.stance(), state.comboStep(), harmony, dragonSlayer, chargeTicks);
    }
}
