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
 * S2C packet syncing the wielding player's v3.1.0 Eclipse Blade state (Qi 0..300, combo step,
 * active Hold-RMB charge tier 0..3, charge progress 0..100, cooldown ticks, and Sát Long flag).
 */
public final class EclipseMartialSyncPacket {

    public final int qi;
    public final byte comboStep;
    public final byte activeChargeTier;
    public final byte chargeProgress;
    public final int cooldownRemainingTicks;
    public final int cooldownTotalTicks;
    public final boolean dragonSlayerActive;

    public EclipseMartialSyncPacket(int qi, int comboStep,
                                    int activeChargeTier, int chargeProgress,
                                    int cooldownRemainingTicks, int cooldownTotalTicks,
                                    boolean dragonSlayerActive) {
        this.qi = EclipseMartialState.clampQi(qi);
        this.comboStep = (byte) Math.max(0, Math.min(EclipseMartialState.COMBO_STEPS - 1, comboStep));
        this.activeChargeTier = (byte) Math.max(0, Math.min(EclipseMartialState.MAX_QI_TIERS, activeChargeTier));
        this.chargeProgress = (byte) Math.max(0, Math.min(100, chargeProgress));
        this.cooldownRemainingTicks = Math.max(0, cooldownRemainingTicks);
        this.cooldownTotalTicks = Math.max(0, cooldownTotalTicks);
        this.dragonSlayerActive = dragonSlayerActive;
    }

    public static void encode(EclipseMartialSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.qi);
        buf.writeByte(msg.comboStep);
        buf.writeByte(msg.activeChargeTier);
        buf.writeByte(msg.chargeProgress);
        buf.writeVarInt(msg.cooldownRemainingTicks);
        buf.writeVarInt(msg.cooldownTotalTicks);
        buf.writeBoolean(msg.dragonSlayerActive);
    }

    public static EclipseMartialSyncPacket decode(FriendlyByteBuf buf) {
        return new EclipseMartialSyncPacket(
                buf.readVarInt(),
                buf.readByte(),
                buf.readByte(),
                buf.readByte(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readBoolean());
    }

    public static void handle(EclipseMartialSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                EclipseMartialClientState.update(
                        msg.qi, msg.comboStep,
                        msg.activeChargeTier, msg.chargeProgress,
                        msg.cooldownRemainingTicks, msg.cooldownTotalTicks,
                        msg.dragonSlayerActive)));
        ctx.get().setPacketHandled(true);
    }

    public static void send(ServerPlayer player, int qi, int comboStep,
                            int activeChargeTier, int chargeProgress,
                            int cooldownRemainingTicks, int cooldownTotalTicks,
                            boolean dragonSlayerActive) {
        if (player == null) return;
        ModNetwork.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> player),
                new EclipseMartialSyncPacket(qi, comboStep,
                        activeChargeTier, chargeProgress,
                        cooldownRemainingTicks, cooldownTotalTicks,
                        dragonSlayerActive));
    }

    public static void sendIfChanged(ServerPlayer player, EclipseMartialState state,
                                     long now, int displayedQi,
                                     int activeChargeTier, int chargeProgress) {
        if (player == null) return;
        int cdRem = state.cooldownRemainingTicks(now);
        int cdTot = cdRem > 0 ? state.skillCooldownTotalTicks() : 0;
        boolean dragonSlayer = state.isDragonSlayerActive(now);
        int hash = displayedQi * 31
                ^ (state.comboStep() << 10)
                ^ (activeChargeTier << 13)
                ^ (chargeProgress << 16)
                ^ (cdRem << 23)
                ^ (dragonSlayer ? 1 : 0);
        if (EclipseMartialData.getLastSyncHash(player) == hash) return;
        EclipseMartialData.setLastSyncHash(player, hash);
        send(player, displayedQi, state.comboStep(), activeChargeTier, chargeProgress,
                cdRem, cdTot, dragonSlayer);
    }
}
