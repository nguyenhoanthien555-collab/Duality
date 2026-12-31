package com.ember.duality.dawnseraph;

import com.ember.duality.Duality;
import com.ember.duality.entity.mob.SolarSentinelEntity;
import com.ember.duality.progression.ProgressionManager;
import com.ember.duality.registry.ModItems;
import com.ember.duality.worldgen.ModStructures;
import com.ember.duality.worldgen.spire.CelestialSpireData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Tracks Solariel &amp; Spire Sentinel defeats, marks sanctum defeat reliably via saved
 * {@code sanctumKey}, and awards first-kill Halo + Trophy once per player (including indirect/DoT kills).
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class DawnSeraphBossHandler {

    private static final ResourceLocation ADV_SENTINEL = new ResourceLocation(Duality.MOD_ID, "slay_spire_sentinel");
    private static final ResourceLocation ADV_SOLARIEL = new ResourceLocation(Duality.MOD_ID, "slay_dawn_seraph");

    private DawnSeraphBossHandler() {}

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity().level() instanceof ServerLevel sl)) return;

        if (event.getEntity() instanceof SolarSentinelEntity sentinel
                && event.getSource().getEntity() instanceof ServerPlayer player) {
            Structure spire = sl.registryAccess().registryOrThrow(Registries.STRUCTURE).get(ModStructures.CELESTIAL_SPIRE_KEY);
            if (spire != null) {
                BlockPos sp = sentinel.blockPosition();
                for (var start : sl.structureManager().startsForStructure(SectionPos.of(sp), spire)) {
                    if (start == null || !start.isValid()) continue;
                    for (var piece : start.getPieces()) {
                        if (piece instanceof com.ember.duality.worldgen.spire.CelestialSpirePiece cat
                                && cat.getBoundingBox().isInside(sp)) {
                            var adv = sl.getServer().getAdvancements().getAdvancement(ADV_SENTINEL);
                            if (adv != null) player.getAdvancements().award(adv, "killed");
                            return;
                        }
                    }
                }
            }
            return;
        }

        if (!(event.getEntity() instanceof DawnSeraphEntity boss)) return;

        long sanctumKey = boss.getSanctumKey();
        CelestialSpireData spireData = CelestialSpireData.get(sl);
        if (sanctumKey == 0L) {
            for (long kc : spireData.getKnownCenters()) {
                BlockPos c = BlockPos.of(kc);
                double scx = c.getX() + 0.5;
                double scz = c.getZ() + com.ember.duality.worldgen.spire.CelestialSpireLayout.SANCTUM_CENTER_Z + 0.5;
                if (Math.hypot(boss.getX() - scx, boss.getZ() - scz)
                        <= com.ember.duality.worldgen.spire.CelestialSpireLayout.SANCTUM_RADIUS + 4.0) {
                    sanctumKey = kc;
                    break;
                }
            }
        }
        if (sanctumKey != 0L) {
            if (!spireData.isDefeated(sanctumKey)) {
                com.ember.duality.worldgen.spire.CelestialSpireBossController.unlockApseVault(
                        sl, BlockPos.of(sanctumKey));
            }
            spireData.markDefeated(sanctumKey);
        }

        // Repeatable crafting drops (solariel_feather, gilded_armillary_core, solar_essence)
        // live in data/duality/loot_tables/entities/dawn_seraph.json for JEI transparency.

        // Credit killer + nearby players in the arena (protects against DoT/void/pet kills losing Trophy!)
        Set<ServerPlayer> recipients = new LinkedHashSet<>();
        if (event.getSource().getEntity() instanceof ServerPlayer killer) {
            recipients.add(killer);
        } else if (event.getSource().getDirectEntity() instanceof ServerPlayer direct) {
            recipients.add(direct);
        }
        for (ServerPlayer nearby : sl.getEntitiesOfClass(ServerPlayer.class, boss.getBoundingBox().inflate(48.0))) {
            recipients.add(nearby);
        }

        // Credit permanent boss progression ("duality:dawn_seraph" -> first_solariel_kill milestone).
        // DawnSeraphEntity is not registered in BossManager, so this is the single credit authority.
        Set<UUID> participantIds = new LinkedHashSet<>();
        for (ServerPlayer p : recipients) {
            if (!p.isSpectator()) {
                participantIds.add(p.getUUID());
            }
        }
        ProgressionManager.creditBossKill("duality:dawn_seraph", participantIds);

        var adv = sl.getServer().getAdvancements().getAdvancement(ADV_SOLARIEL);
        for (ServerPlayer p : recipients) {
            if (adv == null) continue;
            boolean first = !p.getAdvancements().getOrStartProgress(adv).isDone();
            p.getAdvancements().award(adv, "killed");
            if (first) {
                boss.spawnAtLocation(new ItemStack(ModItems.ARBITER_HALO_RELIC.get()));
                boss.spawnAtLocation(new ItemStack(ModItems.DAWN_SERAPH_TROPHY.get()));
            }
        }
    }
}
