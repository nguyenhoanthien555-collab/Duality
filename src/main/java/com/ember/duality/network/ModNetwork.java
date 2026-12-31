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
    // Bumped from 12 when the Secret Saber's three packets (the S2C slash, the C2S swing request and
    // the S2C plunge-impact — old IDs 27/28/29) were removed along with the saber's custom combat: it
    // is now a plain vanilla sword and sends nothing. They were the last three IDs, so removal shifted
    // nothing below them, but a client on 12 still expects IDs 27-29 and must be refused at handshake.
    // Bumped from 13 when WardenDepthsVfxPacket (ID 27) and SaberHitVfxPacket (ID 28) were appended.
    // Bumped from 14 when dead element packets (Sync/Delta/BatchDelta) were removed and wire formats of
    // S2CPlayerSkillStatePacket ([G]/[H] Charm HUD sync) and SaberHitVfxPacket (fxType) changed.
    // Bumped from 15 when EclipseBurstVfxPacket (ID 26 / index 26 after dead packet removal) was appended.
    // Bumped from 16 when AethernoxVfxPacket (ID 27 / index 27) was appended.
    // Bumped from 17 when v3.0.0 packets (EclipseMartialSyncPacket, EclipseMartialVfxPacket,
    // FactionWeaponVfxPacket, TridentImpactVfxPacket) were appended.
    // Bumped from 18 when EclipseMartialSyncPacket wire format changed for v3.1.0 3-tier Sword Qi.
    // Bumped from 19 when v4.0.0 VFX packets (EquinoxForge, StaffScythe, Solariel) were appended.
    // Bumped from 20 when V4MobVfxPacket (ID 35) was appended for v4.1.0 mob skill VFX.
    // Bumped from 21 when C2SWeaponSkillPacket (ID 36) was appended for v4.5.0 Weapon Skill Wheel.
    // Bumped from 22 when Phantom Flash Dash packets (IDs 37-39) were appended for Wave 2.
    // Bumped from 23 when Wave 3 Skill Tree & Anime Capstone packets (IDs 40-43) were appended.
    // Bumped from 24 when Wave 5 updated wire formats for S2CAnimeAnimPacket (animMode, powerScale)
    // and S2CSyncSkillTreePacket (toggleActive, chargingPowerScale).
    private static final String PROTOCOL_VERSION = "25"; // Increment on packet structure changes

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
        CHANNEL.registerMessage(packetId++, com.ember.duality.worldgen.WardenDepthsVfxPacket.class,
                com.ember.duality.worldgen.WardenDepthsVfxPacket::encode,
                com.ember.duality.worldgen.WardenDepthsVfxPacket::decode,
                com.ember.duality.worldgen.WardenDepthsVfxPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.saber.SaberHitVfxPacket.class,
                com.ember.duality.saber.SaberHitVfxPacket::encode,
                com.ember.duality.saber.SaberHitVfxPacket::decode,
                com.ember.duality.saber.SaberHitVfxPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.eclipse.EclipseBurstVfxPacket.class,
                com.ember.duality.eclipse.EclipseBurstVfxPacket::encode,
                com.ember.duality.eclipse.EclipseBurstVfxPacket::decode,
                com.ember.duality.eclipse.EclipseBurstVfxPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.aethernox.AethernoxVfxPacket.class,
                com.ember.duality.aethernox.AethernoxVfxPacket::encode,
                com.ember.duality.aethernox.AethernoxVfxPacket::decode,
                com.ember.duality.aethernox.AethernoxVfxPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.eclipse.EclipseMartialSyncPacket.class,
                com.ember.duality.eclipse.EclipseMartialSyncPacket::encode,
                com.ember.duality.eclipse.EclipseMartialSyncPacket::decode,
                com.ember.duality.eclipse.EclipseMartialSyncPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.eclipse.EclipseMartialVfxPacket.class,
                com.ember.duality.eclipse.EclipseMartialVfxPacket::encode,
                com.ember.duality.eclipse.EclipseMartialVfxPacket::decode,
                com.ember.duality.eclipse.EclipseMartialVfxPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.weapon3d.FactionWeaponVfxPacket.class,
                com.ember.duality.weapon3d.FactionWeaponVfxPacket::encode,
                com.ember.duality.weapon3d.FactionWeaponVfxPacket::decode,
                com.ember.duality.weapon3d.FactionWeaponVfxPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.trident.TridentImpactVfxPacket.class,
                com.ember.duality.trident.TridentImpactVfxPacket::encode,
                com.ember.duality.trident.TridentImpactVfxPacket::decode,
                com.ember.duality.trident.TridentImpactVfxPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.forge.EquinoxForgeVfxPacket.class,
                com.ember.duality.forge.EquinoxForgeVfxPacket::encode,
                com.ember.duality.forge.EquinoxForgeVfxPacket::decode,
                com.ember.duality.forge.EquinoxForgeVfxPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.staffscythe.StaffScytheVfxPacket.class,
                com.ember.duality.staffscythe.StaffScytheVfxPacket::encode,
                com.ember.duality.staffscythe.StaffScytheVfxPacket::decode,
                com.ember.duality.staffscythe.StaffScytheVfxPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.dawnseraph.SolarielVfxPacket.class,
                com.ember.duality.dawnseraph.SolarielVfxPacket::encode,
                com.ember.duality.dawnseraph.SolarielVfxPacket::decode,
                com.ember.duality.dawnseraph.SolarielVfxPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.entity.mob.V4MobVfxPacket.class,
                com.ember.duality.entity.mob.V4MobVfxPacket::encode,
                com.ember.duality.entity.mob.V4MobVfxPacket::decode,
                com.ember.duality.entity.mob.V4MobVfxPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.weapon.skill.C2SWeaponSkillPacket.class,
                com.ember.duality.weapon.skill.C2SWeaponSkillPacket::encode,
                com.ember.duality.weapon.skill.C2SWeaponSkillPacket::decode,
                com.ember.duality.weapon.skill.C2SWeaponSkillPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.combat.dash.C2SPhantomDashPacket.class,
                com.ember.duality.combat.dash.C2SPhantomDashPacket::encode,
                com.ember.duality.combat.dash.C2SPhantomDashPacket::decode,
                com.ember.duality.combat.dash.C2SPhantomDashPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.combat.dash.S2CPhantomDashVfxPacket.class,
                com.ember.duality.combat.dash.S2CPhantomDashVfxPacket::encode,
                com.ember.duality.combat.dash.S2CPhantomDashVfxPacket::decode,
                com.ember.duality.combat.dash.S2CPhantomDashVfxPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.combat.dash.S2CPhantomDashHudPacket.class,
                com.ember.duality.combat.dash.S2CPhantomDashHudPacket::encode,
                com.ember.duality.combat.dash.S2CPhantomDashHudPacket::decode,
                com.ember.duality.combat.dash.S2CPhantomDashHudPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.skilltree.C2SSkillTreeActionPacket.class,
                com.ember.duality.skilltree.C2SSkillTreeActionPacket::encode,
                com.ember.duality.skilltree.C2SSkillTreeActionPacket::decode,
                com.ember.duality.skilltree.C2SSkillTreeActionPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.skilltree.S2CSyncSkillTreePacket.class,
                com.ember.duality.skilltree.S2CSyncSkillTreePacket::encode,
                com.ember.duality.skilltree.S2CSyncSkillTreePacket::decode,
                com.ember.duality.skilltree.S2CSyncSkillTreePacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.skilltree.S2CAnimeAnimPacket.class,
                com.ember.duality.skilltree.S2CAnimeAnimPacket::encode,
                com.ember.duality.skilltree.S2CAnimeAnimPacket::decode,
                com.ember.duality.skilltree.S2CAnimeAnimPacket::handle);
        CHANNEL.registerMessage(packetId++, com.ember.duality.skilltree.skill.AnimeCapstoneVfxPacket.class,
                com.ember.duality.skilltree.skill.AnimeCapstoneVfxPacket::encode,
                com.ember.duality.skilltree.skill.AnimeCapstoneVfxPacket::decode,
                com.ember.duality.skilltree.skill.AnimeCapstoneVfxPacket::handle);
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
