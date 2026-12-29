package com.ember.duality.element.resistance;

import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative manager for Wind-generated elemental resistance reductions.
 * Wind resistance reductions are NOT elemental auras and do not occupy aura capacity slots.
 * Each element receives an independent modifier with its own duration, UUID, and lifecycle.
 */
@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class WindResistanceManager {

    public static final float DEFAULT_WIND_RES_REDUCTION = 0.40f; // 40% resistance reduction
    public static final int DEFAULT_WIND_RES_DURATION_TICKS = 200; // 10.0 seconds

    // Deterministic UUIDs for each element's Wind RES Down modifier
    public static final UUID WIND_FIRE_RES_UUID = UUID.fromString("1a2b3c4d-0001-4000-8000-000000000001");
    public static final UUID WIND_WATER_RES_UUID = UUID.fromString("1a2b3c4d-0002-4000-8000-000000000002");
    public static final UUID WIND_ICE_RES_UUID = UUID.fromString("1a2b3c4d-0003-4000-8000-000000000003");
    public static final UUID WIND_LIGHTNING_RES_UUID = UUID.fromString("1a2b3c4d-0004-4000-8000-000000000004");
    public static final UUID WIND_NATURE_RES_UUID = UUID.fromString("1a2b3c4d-0005-4000-8000-000000000005");
    public static final UUID WIND_EARTH_RES_UUID = UUID.fromString("1a2b3c4d-0006-4000-8000-000000000006");
    public static final UUID WIND_LIGHT_RES_UUID = UUID.fromString("1a2b3c4d-0007-4000-8000-000000000007");
    public static final UUID WIND_DARKNESS_RES_UUID = UUID.fromString("1a2b3c4d-0008-4000-8000-000000000008");

    public record ActiveResReduction(float reduction, long expireGameTime) {}

    private static final Map<UUID, Map<ResourceLocation, ActiveResReduction>> MODIFIERS = new ConcurrentHashMap<>();

    private WindResistanceManager() {}

    /**
     * Applies a Wind-generated resistance reduction for a specific element on the entity.
     * Refreshing resets only this specific modifier's duration without affecting other elements.
     */
    public static void applyReduction(@Nullable LivingEntity entity, @Nonnull ResourceLocation elementId, float reduction, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive() || elementId == null) return;

        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
        long expireTime = now + Math.max(20, durationTicks);
        float finalReduction = Math.max(0.0f, Math.min(1.0f, reduction));

        Map<ResourceLocation, ActiveResReduction> entityMods =
                MODIFIERS.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>());
        ActiveResReduction existing = entityMods.get(elementId);
        // Never allow a weaker active ambient Wind shred to downgrade a stronger reaction shred (e.g. Firestorm).
        if (existing != null && now <= existing.expireGameTime() && finalReduction < existing.reduction()) {
            return;
        }
        long nextExpire = (existing != null && now <= existing.expireGameTime()
                && Float.compare(finalReduction, existing.reduction()) == 0)
                ? Math.max(existing.expireGameTime(), expireTime)
                : expireTime;

        entityMods.put(elementId, new ActiveResReduction(finalReduction, nextExpire));
        com.ember.duality.element.network.ElementSyncManager.markResistanceDirty(entity);

        com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=WIND_RES_DOWN target={} element={} reduction={} duration={}",
                uuid, elementId, finalReduction, durationTicks);
    }

    public static void applyDefaultReduction(@Nullable LivingEntity entity, @Nonnull ResourceLocation elementId) {
        applyReduction(entity, elementId, DEFAULT_WIND_RES_REDUCTION, DEFAULT_WIND_RES_DURATION_TICKS);
    }

    /**
     * Returns the active resistance reduction fraction for the given element, or 0.0 if none active.
     */
    public static float getReduction(@Nullable LivingEntity entity, @Nonnull ResourceLocation elementId, long currentGameTime) {
        if (entity == null || elementId == null) return 0.0f;

        Map<ResourceLocation, ActiveResReduction> entityMods = MODIFIERS.get(entity.getUUID());
        if (entityMods == null) return 0.0f;

        ActiveResReduction mod = entityMods.get(elementId);
        if (mod == null) return 0.0f;

        if (currentGameTime > mod.expireGameTime()) {
            entityMods.remove(elementId);
            if (entityMods.isEmpty()) {
                MODIFIERS.remove(entity.getUUID(), entityMods);
            }
            return 0.0f;
        }

        return mod.reduction();
    }

    public static boolean hasReduction(@Nullable LivingEntity entity, @Nonnull ResourceLocation elementId, long currentGameTime) {
        return getReduction(entity, elementId, currentGameTime) > 0.0f;
    }

    public static void removeReduction(@Nullable LivingEntity entity, @Nonnull ResourceLocation elementId) {
        if (entity == null || elementId == null) return;
        Map<ResourceLocation, ActiveResReduction> entityMods = MODIFIERS.get(entity.getUUID());
        if (entityMods != null) {
            entityMods.remove(elementId);
            if (entityMods.isEmpty()) {
                MODIFIERS.remove(entity.getUUID(), entityMods);
            }
            if (entity.level() != null && !entity.level().isClientSide()) {
                com.ember.duality.element.network.ElementSyncManager.markResistanceDirty(entity);
            }
        }
    }

    public static void clearAllForEntity(@Nullable UUID entityUuid) {
        if (entityUuid != null) {
            MODIFIERS.remove(entityUuid);
        }
    }

    public static void clearAll() {
        MODIFIERS.clear();
    }

    public static UUID getModifierUuidForElement(@Nonnull ResourceLocation elementId) {
        if (ElementIds.FIRE.equals(elementId)) return WIND_FIRE_RES_UUID;
        if (ElementIds.WATER.equals(elementId)) return WIND_WATER_RES_UUID;
        if (ElementIds.ICE.equals(elementId)) return WIND_ICE_RES_UUID;
        if (ElementIds.LIGHTNING.equals(elementId)) return WIND_LIGHTNING_RES_UUID;
        if (ElementIds.NATURE.equals(elementId)) return WIND_NATURE_RES_UUID;
        if (ElementIds.EARTH.equals(elementId)) return WIND_EARTH_RES_UUID;
        if (ElementIds.LIGHT.equals(elementId)) return WIND_LIGHT_RES_UUID;
        if (ElementIds.DARKNESS.equals(elementId)) return WIND_DARKNESS_RES_UUID;
        return UUID.nameUUIDFromBytes(("duality:wind_res_" + elementId).getBytes());
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity != null && entity.level() != null && !entity.level().isClientSide()) {
            clearAllForEntity(entity.getUUID());
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity entity) {
            clearAllForEntity(entity.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clearAll();
    }
}
