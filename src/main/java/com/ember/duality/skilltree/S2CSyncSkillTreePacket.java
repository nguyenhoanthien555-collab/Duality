package com.ember.duality.skilltree;

import com.ember.duality.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * S2C synchronization packet mirroring the player's authoritative Skill Tree state to
 * {@code ClientSkillTreeState}.
 *
 * <p>Dedicated-server safe: never imports or loads client classes on a dedicated server.</p>
 */
public final class S2CSyncSkillTreePacket {

    public final String chosenBranchId;
    public final int unlockedNodeCount;
    public final int availablePoints;
    public final int totalPointsEarned;
    public final int soulXp;
    public final int soulXpToNextPoint;
    public final int ultCdTicks;
    public final int ultMaxCdTicks;
    public final boolean toggleActive;
    public final float chargingPowerScale;

    public S2CSyncSkillTreePacket(String chosenBranchId,
                                  int unlockedNodeCount,
                                  int availablePoints,
                                  int totalPointsEarned,
                                  int soulXp,
                                  int soulXpToNextPoint,
                                  int ultCdTicks,
                                  int ultMaxCdTicks) {
        this(chosenBranchId, unlockedNodeCount, availablePoints, totalPointsEarned,
                soulXp, soulXpToNextPoint, ultCdTicks, ultMaxCdTicks, false, 0.0f);
    }

    public S2CSyncSkillTreePacket(String chosenBranchId,
                                  int unlockedNodeCount,
                                  int availablePoints,
                                  int totalPointsEarned,
                                  int soulXp,
                                  int soulXpToNextPoint,
                                  int ultCdTicks,
                                  int ultMaxCdTicks,
                                  boolean toggleActive,
                                  float chargingPowerScale) {
        this.chosenBranchId = chosenBranchId != null ? chosenBranchId : "";
        this.unlockedNodeCount = Math.max(0, unlockedNodeCount);
        this.availablePoints = Math.max(0, availablePoints);
        this.totalPointsEarned = Math.max(0, totalPointsEarned);
        this.soulXp = Math.max(0, soulXp);
        this.soulXpToNextPoint = Math.max(1, soulXpToNextPoint);
        this.ultCdTicks = Math.max(0, ultCdTicks);
        this.ultMaxCdTicks = Math.max(0, ultMaxCdTicks);
        this.toggleActive = toggleActive;
        this.chargingPowerScale = Float.isFinite(chargingPowerScale)
                ? Math.max(0.0f, Math.min(4.0f, chargingPowerScale))
                : 0.0f;
    }

    public static void encode(S2CSyncSkillTreePacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.chosenBranchId, 64);
        buf.writeVarInt(msg.unlockedNodeCount);
        buf.writeVarInt(msg.availablePoints);
        buf.writeVarInt(msg.totalPointsEarned);
        buf.writeVarInt(msg.soulXp);
        buf.writeVarInt(msg.soulXpToNextPoint);
        buf.writeVarInt(msg.ultCdTicks);
        buf.writeVarInt(msg.ultMaxCdTicks);
        buf.writeBoolean(msg.toggleActive);
        buf.writeFloat(msg.chargingPowerScale);
    }

    public static S2CSyncSkillTreePacket decode(FriendlyByteBuf buf) {
        return new S2CSyncSkillTreePacket(
                buf.readUtf(64),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readFloat());
    }

    public static void handle(S2CSyncSkillTreePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.ember.duality.skilltree.client.ClientSkillTreeState.updateFromSync(
                        msg.chosenBranchId,
                        msg.unlockedNodeCount,
                        msg.availablePoints,
                        msg.totalPointsEarned,
                        msg.soulXp,
                        msg.soulXpToNextPoint,
                        msg.ultCdTicks,
                        msg.ultMaxCdTicks,
                        msg.toggleActive,
                        msg.chargingPowerScale)));
        ctx.get().setPacketHandled(true);
    }

    public static void send(ServerPlayer player, PlayerSkillTreeData data) {
        if (player == null || data == null) {
            return;
        }
        boolean toggleActive = com.ember.duality.skilltree.skill.AnimeCapstoneExecutor.isToggleActive(player.getUUID());
        float chargingPowerScale = com.ember.duality.skilltree.skill.AnimeCapstoneExecutor.getChargingPowerScale(player.getUUID());
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new S2CSyncSkillTreePacket(
                        data.getChosenBranchId(),
                        data.getUnlockedNodeCount(),
                        data.getAvailablePoints(),
                        data.getTotalPointsEarned(),
                        data.getSoulXp(),
                        data.getSoulXpToNextPoint(),
                        data.getUltimateCooldownTicks(),
                        data.getUltimateMaxCooldownTicks(),
                        toggleActive,
                        chargingPowerScale));
    }
}
