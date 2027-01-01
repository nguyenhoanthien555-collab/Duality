package com.ember.duality.mob.rarity;

import com.ember.duality.Duality;
import com.ember.duality.elite.EliteManager;
import com.ember.duality.elite.EliteProfile;
import com.ember.duality.elite.EliteRegistry;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.threat.ThreatEvents;
import com.ember.duality.threat.ThreatTier;
import com.ember.duality.worldevent.DualityWorldEvent;
import com.ember.duality.worldevent.WorldEventAPI;
import com.ember.duality.worldevent.WorldEventContext;
import com.ember.duality.worldevent.WorldEventRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Set;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class MobRarityEvents {

    private static final Set<Class<?>> BOSS_TYPES = Set.of(
            EnderDragon.class, WitherBoss.class,
            com.ember.duality.wardendragon.WardenDragonEntity.class,
            com.ember.duality.dawnseraph.DawnSeraphEntity.class,
            com.ember.duality.dawnseraph.SolarPylonEntity.class
    );

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onMobFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        LivingEntity entity = event.getEntity();
        if (!isEligible(entity)) return;
        if (event.getSpawnType() == MobSpawnType.COMMAND) return;

        // Already rolled (chunk reload)
        if (MobRarityManager.hasRarity(entity)) {
            MobRarity rarity = MobRarityManager.getRarity(entity);
            MobRarityApplier.reapplyVisuals(entity, rarity);
            return;
        }

        MobRarity rarity = rollRarity(entity, event.getSpawnType());
        if (rarity == null) return;
        MobRarityManager.setRarity(entity, rarity);
        MobRarityApplier.apply(entity, rarity);

        // Roll for elite status — composes with MobRarity, does not replace it
        rollElite(entity, rarity);
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (!isEligible(entity)) return;

        if (MobRarityManager.hasRarity(entity)) {
            MobRarity rarity = MobRarityManager.getRarity(entity);
            MobRarityApplier.reapplyVisuals(entity, rarity);

            // Fire Threat Framework event & notify nearby on main server thread
            ThreatTier tier = ThreatTier.fromMobRarity(rarity);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new ThreatEvents.Assigned(entity, tier));
            notifyNearby(entity, rarity);
        }

        // Re-check elite status on chunk reload
        if (EliteManager.isElite(entity)) {
            EliteProfile profile = EliteManager.getProfile(entity);
            if (profile != null) {
                // Re-apply stat modifiers (they persist via NBT, but combat AI needs re-init)
                EliteManager.reapply(entity, profile);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) return;
        if (!isEligible(entity)) return;
        if (!MobRarityManager.hasRarity(entity)) return;

        MobRarity rarity = MobRarityManager.getRarity(entity);
        MobRarityRenderer.tickParticles(entity, rarity);
    }

    @SubscribeEvent
    public static void onMobDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!isEligible(event.getEntity())) return;
        if (!MobRarityManager.hasRarity(event.getEntity())) return;

        MobRarity rarity = MobRarityManager.getRarity(event.getEntity());
        int souls = rarity.getSoulValue();
        Entity killer = event.getSource().getEntity();
        if (killer instanceof ServerPlayer player) {
            // Credit the killer, not the corpse. This previously wrote to
            // event.getEntity() — the dying mob — whose persistent data is
            // discarded moments later, so every soul ever earned was lost and
            // the resolved `player` local went unused.
            MobRarityManager.addSouls(player, souls);
            // Future: Duality relic integration for soul absorption
        }
    }

    private static boolean isEligible(LivingEntity entity) {
        if (entity instanceof Player) return false;
        if (!(entity instanceof Enemy)) return false;
        var entityKey = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityKey != null && entityKey.getNamespace().equals("cataclysm")) return false;
        for (Class<?> bossType : BOSS_TYPES) {
            if (bossType.isInstance(entity)) return false;
        }
        return entity.isAlive();
    }

    // ===== ELITE SPAWN HOOK =====

    /**
     * Composes elite selection with the existing MobRarity roll.
     * Only Rare+ mobs are eligible for elite status. The elite
     * chance scales with rarity tier. On success, the EliteProfile
     * is attached via NBT and fires EliteEvents.EliteSpawned.
     */
    private static void rollElite(LivingEntity entity, MobRarity rarity) {
        if (!rarity.isAtLeast(MobRarity.RARE)) return;
        if (!EliteRegistry.isRegistered(entity.getType())) return;

        double chance = switch (rarity) {
            case RARE -> 0.04;
            case EPIC -> 0.10;
            case LEGENDARY -> 0.30;
            case GODLIKE -> 0.55;
            default -> 0.0;
        };

        if (entity.getRandom().nextDouble() >= chance) return;

        EliteProfile profile = EliteRegistry.get(entity.getType());
        if (profile == null) return;

        EliteManager.attach(entity, profile);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new com.ember.duality.elite.EliteEvents.EliteSpawned(entity, profile));
        Duality.LOGGER.debug("Elite rolled: {} → {} (rarity={}, chance={})",
                entity.getType().getDescriptionId(), profile.getEliteId(), rarity, chance);
    }

    private static final Set<String> THREAT_WORLD_EVENTS = Set.of(
            "blood_moon", "eclipse", "corruption_storm"
    );

    private static MobRarity rollRarity(LivingEntity entity, MobSpawnType spawnType) {
        // Warden is always Epic
        if (entity instanceof Warden) return MobRarity.EPIC;

        // Never inflate external Cataclysm bosses with 2.5x-6x Duality rarity multipliers.
        var entityKey = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityKey != null && entityKey.getNamespace().equals("cataclysm")) {
            return null;
        }

        MobRarityRollCalculator.Weights base = new MobRarityRollCalculator.Weights(
                DualityConfig.rarityCommonWeight.get(),
                DualityConfig.rarityUncommonWeight.get(),
                DualityConfig.rarityRareWeight.get(),
                DualityConfig.rarityEpicWeight.get(),
                DualityConfig.rarityLegendaryWeight.get(),
                DualityConfig.rarityGodlikeWeight.get()
        );

        Level level = entity.level();
        double distanceFromSpawn = Math.hypot(entity.getX(), entity.getZ());
        MobRarityRollCalculator.DimensionBand dim = dimensionBandOf(level);
        boolean worldEventActive = isThreatWorldEventActive(level);

        MobRarity rolled = MobRarityRollCalculator.roll(
                base,
                distanceFromSpawn,
                dim,
                entity.getY(),
                worldEventActive,
                spawnType,
                entity.getRandom().nextDouble()
        );
        if (rolled == null) return null;
        if (entity instanceof com.ember.duality.entity.mob.ElementalWispEntity && rolled.ordinal() > MobRarity.EPIC.ordinal()) {
            return MobRarity.EPIC;
        }
        if ((entity instanceof com.ember.duality.entity.mob.UmbralStalkerEntity
                || entity instanceof com.ember.duality.entity.mob.SolarSentinelEntity
                || entity instanceof com.ember.duality.entity.mob.AstralAcolyteEntity)
                && rolled.ordinal() > MobRarity.LEGENDARY.ordinal()) {
            return MobRarity.LEGENDARY;
        }
        return rolled;
    }

    private static MobRarityRollCalculator.DimensionBand dimensionBandOf(Level level) {
        ResourceKey<Level> key = level.dimension();
        if (key == Level.OVERWORLD) return MobRarityRollCalculator.DimensionBand.OVERWORLD;
        if (key == Level.NETHER) return MobRarityRollCalculator.DimensionBand.NETHER;
        if (key == Level.END) return MobRarityRollCalculator.DimensionBand.END;
        return MobRarityRollCalculator.DimensionBand.OTHER;
    }

    private static boolean isThreatWorldEventActive(Level level) {
        ResourceKey<Level> dimKey = level.dimension();
        for (String eventId : THREAT_WORLD_EVENTS) {
            DualityWorldEvent runtime = WorldEventRegistry.getRuntimeEvent(eventId);
            if (runtime != null && runtime.isActive()
                    && (runtime.getLevelKey() == null || dimKey.equals(runtime.getLevelKey()))) {
                return true;
            }
        }
        for (WorldEventContext ctx : WorldEventAPI.getActiveEventsIn(dimKey.location())) {
            if (ctx.getEventType() != null && THREAT_WORLD_EVENTS.contains(ctx.getEventType().getPath())) {
                return true;
            }
        }
        return false;
    }

    private static void notifyNearby(LivingEntity entity, MobRarity rarity) {
        if (!rarity.isAtLeast(MobRarity.LEGENDARY)) return;

        Level level = entity.level();
        if (level.isClientSide()) return;

        // Once per mob, ever. The only caller is onEntityJoin, which fires on every deserialization —
        // so a Godlike mob standing in a chunk the player keeps re-entering re-announced itself, with
        // the Wither death scream, on each return trip. The flag lives in the entity's persistent data
        // alongside the rarity itself, so it survives the reload that caused the repeat.
        if (MobRarityManager.hasAnnounced(entity)) return;

        double range = DualityConfig.rarityNotifyRange.get();

        boolean isGodlike = rarity == MobRarity.GODLIKE;
        Component msg = isGodlike
                ? Component.translatable("duality.notify.godlike").withStyle(rarity.getColor())
                : Component.translatable("duality.notify.legendary").withStyle(rarity.getColor());

        boolean notified = false;
        for (Player p : level.players()) {
            if (p.distanceTo(entity) <= range) {
                p.displayClientMessage(msg, true);
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                        isGodlike ? SoundEvents.WITHER_DEATH : SoundEvents.ENDER_DRAGON_GROWL,
                        SoundSource.HOSTILE, isGodlike ? 0.8f : 0.5f, isGodlike ? 0.3f : 0.6f);
                notified = true;
            }
        }

        // Only spend the flag once someone was actually there to hear it. Mobs usually spawn outside
        // notify range, so marking unconditionally would consume the warning on an empty room and the
        // player who later walks up on a Godlike mob would get no warning at all.
        if (notified) {
            MobRarityManager.markAnnounced(entity);
        }
    }
}
