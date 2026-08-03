package com.ember.duality.network;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.capability.PlayerDualityData;
import com.ember.duality.state.DualityState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetwork {

    private static final String PROTOCOL_VERSION = "2"; // Increment on packet structure changes

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Duality.MOD_ID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static int packetId = 0;

    public static void register() {
        CHANNEL.registerMessage(packetId++, StateSwitchPacket.class,
                StateSwitchPacket::encode, StateSwitchPacket::decode, StateSwitchPacket::handle);
        CHANNEL.registerMessage(packetId++, SyncDualityDataPacket.class,
                SyncDualityDataPacket::encode, SyncDualityDataPacket::decode, SyncDualityDataPacket::handle);
        CHANNEL.registerMessage(packetId++, SyncEnergyPacket.class,
                SyncEnergyPacket::encode, SyncEnergyPacket::decode, SyncEnergyPacket::handle);
        CHANNEL.registerMessage(packetId++, BladeMarksSyncPacket.class,
                BladeMarksSyncPacket::encode, BladeMarksSyncPacket::decode, BladeMarksSyncPacket::handle);
        CHANNEL.registerMessage(packetId++, SyncBalancePacket.class,
                SyncBalancePacket::encode, SyncBalancePacket::decode, SyncBalancePacket::handle);
        CHANNEL.registerMessage(packetId++, EquinoxSlashPacket.class,
                EquinoxSlashPacket::encode, EquinoxSlashPacket::decode, EquinoxSlashPacket::handle);
        CHANNEL.registerMessage(packetId++, BalanceBreakEffectPacket.class,
                BalanceBreakEffectPacket::encode, BalanceBreakEffectPacket::decode, BalanceBreakEffectPacket::handle);
        CHANNEL.registerMessage(packetId++, RelicWhisperPacket.class,
                RelicWhisperPacket::encode, RelicWhisperPacket::decode, RelicWhisperPacket::handle);
        CHANNEL.registerMessage(packetId++, S2CDiscoveryNotificationPacket.class,
                S2CDiscoveryNotificationPacket::encode, S2CDiscoveryNotificationPacket::decode, S2CDiscoveryNotificationPacket::handle);
        CHANNEL.registerMessage(packetId++, S2CSyncWorldMemoryPacket.class,
                S2CSyncWorldMemoryPacket::encode, S2CSyncWorldMemoryPacket::decode, S2CSyncWorldMemoryPacket::handle);
    }

    public static void syncDualityData(ServerPlayer player) {
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data ->
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                        new SyncDualityDataPacket(data.hasRelicEquipped(), data.getActiveState())));
    }

    public static void syncState(ServerPlayer player, PlayerDualityData data) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new SyncEnergyPacket(data.getSoulCorruption(), data.getHolyHitCount()));
    }

    public static void syncBalance(ServerPlayer player, PlayerDualityData data, boolean inCombat) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new SyncBalancePacket(data.getBalance(), data.getBalanceBreakTimer(),
                        data.isBalanceBreakActive(), data.getEquinoxCooldownEnd(), inCombat));
    }

    public static void sendWhisper(ServerPlayer player, String message) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new RelicWhisperPacket(message));
    }

    public static void sendNotification(ServerPlayer player, String title, String subtitle, int color) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new S2CDiscoveryNotificationPacket(title, subtitle, color));
    }
}
