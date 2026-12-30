package com.ember.duality.worldgen.spire;

import com.ember.duality.Duality;
import com.ember.duality.dawnseraph.DawnSeraphEntity;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.worldgen.ModStructures;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Runtime controller for Celestial Spire:
 * - Overworld-only check (zero Nether/End tick overhead)
 * - Open-sky updraft columns: center (Y=166..193) and south bridge pad (Y=191..210)
 * - One-time Dawn Seraph (Solariel) Sanctum spawn with Peaceful/removal recovery
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class CelestialSpireBossController {

    private static final ResourceLocation ADV_ENTER = new ResourceLocation(Duality.MOD_ID, "enter_celestial_spire");

    private CelestialSpireBossController() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % 10 != 0) return;
        ServerLevel level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD) return;
        if (player.getY() < CelestialSpireLayout.BASE_ISLAND_Y - 6) return;

        Structure spire = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(ModStructures.CELESTIAL_SPIRE_KEY);
        if (spire == null) return;

        BlockPos pos = player.blockPosition();
        List<StructureStart> starts = level.structureManager().startsForStructure(SectionPos.of(pos), spire);
        for (StructureStart start : starts) {
            if (start == null || !start.isValid()) continue;
            for (StructurePiece piece : start.getPieces()) {
                if (!(piece instanceof CelestialSpirePiece spirePiece)) continue;
                BlockPos center = spirePiece.getCenter();
                double horiz = Math.hypot(player.getX() - center.getX(), player.getZ() - center.getZ());
                double southPadDist = Math.hypot(player.getX() - center.getX(),
                        player.getZ() - (center.getZ() + CelestialSpirePiece.SOUTH_PAD_OFFSET_Z));
                if (horiz > CelestialSpireLayout.SANCTUM_RADIUS + 8 && southPadDist > 6.0) continue;

                // Grant enter_celestial_spire advancement
                var adv = level.getServer().getAdvancements().getAdvancement(ADV_ENTER);
                if (adv != null) {
                    player.getAdvancements().award(adv, "entered");
                }

                // Column 1: Central open shaft Base (166) -> Courtyard (176, open) -> Cloister (192, open)
                if (horiz <= 4.5 && player.getY() >= CelestialSpireLayout.BASE_ISLAND_Y - 1
                        && player.getY() < CelestialSpireLayout.CLOISTER_Y + 1.5) {
                    player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 22, 5, false, false, false));
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, false, false, false));
                    level.sendParticles(ParticleTypes.END_ROD, center.getX() + 0.5, player.getY() + 0.2,
                            center.getZ() + 0.5, 4, 0.7, 0.25, 0.7, 0.06);
                }

                // Column 2: Exterior South Sky-Pad lifting from Cloister (192) straight onto Sanctum (208)
                if (southPadDist <= 3.6 && player.getY() >= CelestialSpireLayout.CLOISTER_Y - 1
                        && player.getY() < CelestialSpireLayout.SANCTUM_Y + 2.0) {
                    player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 22, 5, false, false, false));
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, false, false, false));
                    level.sendParticles(ParticleTypes.END_ROD, center.getX() + 0.5, player.getY() + 0.2,
                            center.getZ() + CelestialSpirePiece.SOUTH_PAD_OFFSET_Z + 0.5, 4, 0.6, 0.25, 0.6, 0.06);
                }

                // Spawn Solariel once player ascends to Sanctum of the Arbiter
                if (player.getY() >= CelestialSpireLayout.SANCTUM_Y - 3 && horiz <= CelestialSpireLayout.SANCTUM_RADIUS) {
                    long key = center.asLong();
                    CelestialSpireData data = CelestialSpireData.get(level);
                    // Recover from Peaceful/non-death discard if spawned flag is set with no boss nearby
                    if (data.isSpawned(key) && !data.isDefeated(key)) {
                        AABB search = new AABB(center).inflate(72.0);
                        if (level.getEntitiesOfClass(DawnSeraphEntity.class, search).isEmpty()) {
                            data.clearForRematch(key);
                        }
                    }
                    if (!data.isSpawned(key) && !data.isDefeated(key)) {
                        data.markSpawned(key);
                        DawnSeraphEntity boss = ModEntities.DAWN_SERAPH.get().create(level);
                        if (boss != null) {
                            boss.moveTo(center.getX() + 0.5, CelestialSpireLayout.SANCTUM_Y + 3.0, center.getZ() + 0.5, 0, 0);
                            boss.setSanctumKey(key);
                            boss.setPersistenceRequired();
                            level.addFreshEntity(boss);
                            level.playSound(null, center, ModSounds.SOLARIEL_PHASE.get(), SoundSource.HOSTILE, 1.8F, 1.0F);
                            player.displayClientMessage(Component.translatable("message.duality.solariel.awaken")
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
                        }
                    }
                }
            }
        }
    }
}
