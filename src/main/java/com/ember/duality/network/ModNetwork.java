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

    // Bumped from 8 when the Threshold ritual packet was appended (the Arbiter's manifestation
    // gesture, client-authorised like the other hold inputs). It took the next free ID and shifted
    // nothing, but a client on 8 has no ID 26 and must be refused at handshake.
    // Bumped from 9 when the Secret Saber's S2C slash packet was appended (ID 27, rendering-only —
    // the same rule: appended, nothing shifted, but a client on 9 has no ID 27).
    // Bumped from 10 when the saber's C2S swing request was appended (ID 28). Vanilla never sends
    // a packet for a left-click that hits nothing, so the air swing rides its own wire; a client
    // on 10 cannot send it and must be refused rather than silently never igniting the blade.
    // Bumped from 11 when the saber's S2C plunge-impact packet was appended (ID 29, rendering-only —
    // the ground shockwave ring). Appended last, nothing shifted, but a client on 11 has no ID 29.
    private static final String PROTOCOL_VERSION = "12"; // Increment on packet structure changes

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
        CHANNEL.registerMessage(packetId++, com.ember.duality.element.network.SyncElementPacket.class,
                com.ember.duality.element.network.SyncElementPacket::encode, com.ember.duality.element.network.SyncElementPacket::decode, com.ember.duality.element.network.SyncElementPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.element.network.DeltaElementPacket.class,
                com.ember.duality.element.network.DeltaElementPacket::encode, com.ember.duality.element.network.DeltaElementPacket::decode, com.ember.duality.element.network.DeltaElementPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.element.network.BatchDeltaElementPacket.class,
                com.ember.duality.element.network.BatchDeltaElementPacket::encode, com.ember.duality.element.network.BatchDeltaElementPacket::decode, com.ember.duality.element.network.BatchDeltaElementPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.element.network.ElementSnapshotPacket.class,
                com.ember.duality.element.network.ElementSnapshotPacket::encode, com.ember.duality.element.network.ElementSnapshotPacket::decode, com.ember.duality.element.network.ElementSnapshotPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.element.network.ResistanceSnapshotPacket.class,
                com.ember.duality.element.network.ResistanceSnapshotPacket::encode, com.ember.duality.element.network.ResistanceSnapshotPacket::decode, com.ember.duality.element.network.ResistanceSnapshotPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.element.network.ReactionTriggeredPacket.class,
                com.ember.duality.element.network.ReactionTriggeredPacket::encode, com.ember.duality.element.network.ReactionTriggeredPacket::decode, com.ember.duality.element.network.ReactionTriggeredPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.element.combat.S2CCombatPopupPacket.class,
                com.ember.duality.element.combat.S2CCombatPopupPacket::encode, com.ember.duality.element.combat.S2CCombatPopupPacket::decode, com.ember.duality.element.combat.S2CCombatPopupPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.element.skill.controller.S2CPlayerSkillStatePacket.class,
                com.ember.duality.element.skill.controller.S2CPlayerSkillStatePacket::encode, com.ember.duality.element.skill.controller.S2CPlayerSkillStatePacket::decode, com.ember.duality.element.skill.controller.S2CPlayerSkillStatePacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.element.skill.network.C2SCastSkillPacket.class,
                com.ember.duality.element.skill.network.C2SCastSkillPacket::encode, com.ember.duality.element.skill.network.C2SCastSkillPacket::decode, com.ember.duality.element.skill.network.C2SCastSkillPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.element.network.S2CSpellCastVFXPacket.class,
                com.ember.duality.element.network.S2CSpellCastVFXPacket::encode, com.ember.duality.element.network.S2CSpellCastVFXPacket::decode, com.ember.duality.element.network.S2CSpellCastVFXPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.element.network.S2CSpellImpactVFXPacket.class,
                com.ember.duality.element.network.S2CSpellImpactVFXPacket::encode, com.ember.duality.element.network.S2CSpellImpactVFXPacket::decode, com.ember.duality.element.network.S2CSpellImpactVFXPacket::handle);
        CHANNEL.registerMessage(packetId++, S2CWorldEventStatePacket.class,
                S2CWorldEventStatePacket::encode, S2CWorldEventStatePacket::decode, S2CWorldEventStatePacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.element.network.S2CSpellCirclePacket.class,
                com.ember.duality.element.network.S2CSpellCirclePacket::encode, com.ember.duality.element.network.S2CSpellCirclePacket::decode, com.ember.duality.element.network.S2CSpellCirclePacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.element.network.ElementalMonsterSnapshotPacket.class,
                com.ember.duality.element.network.ElementalMonsterSnapshotPacket::encode, com.ember.duality.element.network.ElementalMonsterSnapshotPacket::decode, com.ember.duality.element.network.ElementalMonsterSnapshotPacket::handle);
        CHANNEL.registerMessage(packetId++, SyncAlignmentPacket.class,
                SyncAlignmentPacket::encode, SyncAlignmentPacket::decode, SyncAlignmentPacket::handle);
        CHANNEL.registerMessage(packetId++, S2CLegendaryStacksPacket.class,
                S2CLegendaryStacksPacket::encode, S2CLegendaryStacksPacket::decode, S2CLegendaryStacksPacket::handle);
        CHANNEL.registerMessage(packetId++, ThresholdRitualPacket.class,
                ThresholdRitualPacket::encode, ThresholdRitualPacket::decode, ThresholdRitualPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.saber.SaberSlashPacket.class,
                com.ember.duality.saber.SaberSlashPacket::encode, com.ember.duality.saber.SaberSlashPacket::decode,
                com.ember.duality.saber.SaberSlashPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.saber.SaberSwingRequestPacket.class,
                com.ember.duality.saber.SaberSwingRequestPacket::encode, com.ember.duality.saber.SaberSwingRequestPacket::decode,
                com.ember.duality.saber.SaberSwingRequestPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.saber.SaberPlungeImpactPacket.class,
                com.ember.duality.saber.SaberPlungeImpactPacket::encode, com.ember.duality.saber.SaberPlungeImpactPacket::decode,
                com.ember.duality.saber.SaberPlungeImpactPacket::handle);
    }

    public static void syncAlignment(ServerPlayer player, com.ember.duality.alignment.PlayerAlignmentData data, com.ember.duality.alignment.AlignmentManager.Dominance dominance) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new SyncAlignmentPacket(player.getUUID(), data.getLightScore(), data.getDarkScore(), data.getBalanceScore(),
                        data.getEffectiveDiff(), data.getLightItems(), data.getDarkItems(), data.getBalanceItems(),
                        dominance, data.getCurrentPath()));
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

    /**
     * Tell one player which Living World event is active, so their client can render the
     * environmental presentation (fog, sky tint, weather). Pass null to clear.
     *
     * <p>World event effects are entirely client-rendered, but the events themselves run
     * server-side and their Forge events never cross the dist boundary. Without this packet the
     * client has no way to know an event is running, which is why sky, fog and tint never appeared.
     */
    public static void syncWorldEventState(ServerPlayer player, String eventId) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new S2CWorldEventStatePacket(eventId));
    }

    /**
     * Tell one player the legendary stack counters they are carrying, so their item tooltips can show the
     * current number rather than only the rule that produces it.
     *
     * <p>Those boards live on {@code player.getPersistentData()}, which is server state and never synced, so
     * without this the Aegis, Everguard and Bloodfire tooltips have no way to read the count they describe.
     *
     * @see com.ember.duality.item.LegendaryStackSync for the change check that decides when this is called
     */
    public static void syncLegendaryStacks(ServerPlayer player, int astral, int ward, int brace,
                                           int seething, int phantom) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new S2CLegendaryStacksPacket(astral, ward, brace, seething, phantom));
    }
}
