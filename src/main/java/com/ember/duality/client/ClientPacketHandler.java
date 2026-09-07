package com.ember.duality.client;

import com.ember.duality.capability.DualityCapability;
import com.ember.duality.client.hud.BalanceClientData;
import com.ember.duality.network.BalanceBreakEffectPacket;
import com.ember.duality.network.RelicWhisperPacket;
import com.ember.duality.network.SyncDualityDataPacket;
import com.ember.duality.network.SyncEnergyPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class ClientPacketHandler {

    private ClientPacketHandler() {}

    public static void handleSyncDualityData(SyncDualityDataPacket packet) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            data.setRelicEquipped(packet.isRelicEquipped());
            data.setActiveState(packet.getActiveState());
        });
    }

    public static void handleSyncEnergy(SyncEnergyPacket packet) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            data.setSoulCorruption(packet.getCorruption());
            data.setHolyHitCount(packet.getHolyHits());
        });
    }

    public static void handleBalanceBreakEffect(BalanceBreakEffectPacket packet) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        if (level.getEntity(packet.getPlayerId()) instanceof Player player) {
            BalanceClientData.triggerBreakEffect();
            for (int i = 0; i < 40; i++) {
                double a = Math.PI * 2 * i / 40;
                double r = 2.5;
                level.addParticle(ParticleTypes.END_ROD,
                        player.getX() + Math.cos(a) * r, player.getY() + 1.0, player.getZ() + Math.sin(a) * r,
                        0, 0.08, 0);
                level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        player.getX() + Math.cos(a) * r, player.getY() + 1.0, player.getZ() + Math.sin(a) * r,
                        0, 0.08, 0);
            }
        }
    }

    public static void handleRelicWhisper(RelicWhisperPacket packet) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;

        mc.player.displayClientMessage(Component.literal(packet.getMessage())
                .withStyle(net.minecraft.ChatFormatting.ITALIC, net.minecraft.ChatFormatting.GRAY), true);

        var level = mc.level;
        var p = mc.player;
        if (level != null) {
            for (int i = 0; i < 6; i++) {
                double ox = (p.getRandom().nextDouble() - 0.5) * 0.5;
                double oy = p.getRandom().nextDouble() * 1.6;
                double oz = (p.getRandom().nextDouble() - 0.5) * 0.5;
                level.addParticle(ParticleTypes.END_ROD,
                        p.getX() + ox, p.getY() + oy, p.getZ() + oz, 0, 0.01, 0);
                level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        p.getX() - ox, p.getY() + oy, p.getZ() - oz, 0, 0.01, 0);
            }
        }
    }

    /**
     * Applies a server alignment sync.
     *
     * <p>The stance is recomputed on this side from the Light and Dark ledger totals the packet already
     * carries, rather than added to the packet as a fourth field. {@code AlignmentStance.of} reads nothing
     * but those two numbers, so the client's answer is identical to the server's by construction — and no
     * protocol change was needed to make the inventory overlay and the tooltips stance-aware.
     */
    public static void handleSyncAlignment(com.ember.duality.network.SyncAlignmentPacket packet) {
        com.ember.duality.alignment.PlayerAlignmentData data = com.ember.duality.alignment.AlignmentManager.get(packet.getPlayerId());
        com.ember.duality.alignment.AlignmentStance stance = com.ember.duality.alignment.AlignmentStance.of(
                packet.getLightScore(), packet.getDarkScore());
        data.setScores(packet.getLightScore(), packet.getDarkScore(), packet.getBalanceScore(),
                packet.getEffectiveDiff(), stance);
        data.setItemCounts(packet.getLightItems(), packet.getDarkItems(), packet.getBalanceItems());
        com.ember.duality.alignment.AlignmentManager.setClientStance(packet.getPlayerId(), stance);
    }
}
