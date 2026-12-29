package com.ember.duality.element.resistance;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative manager responsible for maintaining per-entity and entity-type {@link ResistanceProfile} instances,
 * evaluating immunity, element pair blacklists, and calculating layered resistance multipliers.
 */
@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ResistanceManager {

    private static final Map<UUID, ResistanceProfile> PROFILES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, ResistanceProfile> ENTITY_TYPE_PROFILES = new ConcurrentHashMap<>();
    private static volatile boolean frozen = false;

    private ResistanceManager() {}

    @Nonnull
    public static ResistanceProfile getProfile(LivingEntity entity) {
        if (entity == null) return ResistanceProfile.DEFAULT;

        // 1. Entity instance override profile
        ResistanceProfile instanceProfile = PROFILES.get(entity.getUUID());
        if (instanceProfile != null) {
            return instanceProfile;
        }

        // 2. Entity-type default profile loaded from datapacks
        ResourceLocation entityTypeId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityTypeId != null) {
            ResistanceProfile typeProfile = ENTITY_TYPE_PROFILES.get(entityTypeId);
            if (typeProfile != null) {
                return typeProfile;
            }
        }

        return ResistanceProfile.DEFAULT;
    }

    public static void setProfile(LivingEntity entity, ResistanceProfile profile) {
        if (entity == null || (entity.level() != null && entity.level().isClientSide())) return;
        if (profile == null || profile == ResistanceProfile.DEFAULT) {
            PROFILES.remove(entity.getUUID());
        } else {
            PROFILES.put(entity.getUUID(), profile);
        }
        com.ember.duality.element.network.ElementSyncManager.markResistanceDirty(entity);
    }

    public static synchronized void clear() {
        frozen = false;
        PROFILES.clear();
        ENTITY_TYPE_PROFILES.clear();
    }

    public static synchronized void freeze() {
        frozen = true;
    }

    public static boolean isFrozen() {
        return frozen;
    }

    /**
     * Replaces only datapack-loaded entity-type profiles so live per-entity overrides
     * (e.g. distance scaling or boss phase adjustments) survive {@code /reload}.
     */
    public static synchronized void reload(Map<ResourceLocation, ResistanceProfile> newTypeProfiles) {
        frozen = false;
        ENTITY_TYPE_PROFILES.clear();
        if (newTypeProfiles != null) {
            ENTITY_TYPE_PROFILES.putAll(newTypeProfiles);
        }
        freeze();
    }

    public static boolean hasImmunity(LivingEntity entity, ResourceLocation id) {
        if (entity == null || id == null) return false;

        ResistanceEvents.ResistanceCheckEvent event = new ResistanceEvents.ResistanceCheckEvent(entity, id);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return true; // Cancelled check forces immunity
        }

        ResistanceProfile profile = getProfile(entity);
        return profile.isImmune(id);
    }

    public static boolean isReactionBlocked(LivingEntity entity, ResourceLocation reactionId) {
        if (entity == null || reactionId == null) return false;

        ResistanceProfile profile = getProfile(entity);
        boolean blocked = profile.isReactionBlacklisted(reactionId) || profile.isImmune(reactionId);

        MinecraftForge.EVENT_BUS.post(new ResistanceEvents.ReactionResistanceEvent(entity, reactionId, blocked));
        return blocked;
    }

    public static boolean isPairBlacklisted(LivingEntity entity, ResourceLocation primary, ResourceLocation secondary, boolean allowReverse) {
        if (entity == null || primary == null || secondary == null) return false;

        ResistanceProfile profile = getProfile(entity);
        return profile.isPairBlacklisted(primary, secondary, allowReverse);
    }

    /**
     * Calculates the layered <b>element-hit</b> resistance multiplier for an entity and element ID.
     *
     * <p>Layered Multiplier = {@code genericDamageMultiplier * resistanceMultiplier * vulnerabilityMultiplier
     * * equipmentMultiplier * windMultiplier}. Deliberately excludes {@code reactionMultiplier}, which
     * applies exclusively to reactions via {@link #calculateReactionMultiplier(LivingEntity, ResourceLocation)}.
     *
     * <p>The equipment layer is what gives artifact curses ("-10% Light Resistance") real mechanical
     * weight. It is applied here rather than at each damage site because this method is the single
     * funnel every elemental damage path already goes through, so no future damage path can miss it.
     * Non-players contribute nothing and pay only an {@code instanceof}.
     */
    public static float calculateMultiplier(LivingEntity entity, ResourceLocation id) {
        return calculateLayeredMultiplier(entity, id, false);
    }

    /**
     * Calculates the layered <b>reaction-hit</b> resistance multiplier for an entity and reaction or
     * element ID, including {@link ResistanceProfile#getReactionMultiplier()}.
     */
    public static float calculateReactionMultiplier(LivingEntity entity, ResourceLocation id) {
        return calculateLayeredMultiplier(entity, id, true);
    }

    private static float calculateLayeredMultiplier(LivingEntity entity, ResourceLocation id, boolean includeReactionMult) {
        if (entity == null || id == null) return 1.0f;
        long startNanos = System.nanoTime();
        try (var scope = com.ember.duality.element.debug.ElementProfiler.profile(com.ember.duality.element.debug.ElementProfiler.Operation.RESISTANCE_CALCULATION)) {
            if (hasImmunity(entity, id)) return 0.0f;

            ResistanceProfile profile = getProfile(entity);
            float genericMult = profile.getGenericDamageMultiplier();
            float reactionMult = includeReactionMult ? profile.getReactionMultiplier() : 1.0f;
            float resMult = profile.getResistance(id);
            float vulnMult = profile.getVulnerability(id);

            // A negative modifier is lost resistance, so it raises the multiplier: -0.10 yields 1.1.
            double equipmentModifier =
                    com.ember.duality.equipment.EquipmentEffectEngine.resistanceModifier(entity, id);
            float equipmentMult = (float) Math.max(0.0, 1.0 - equipmentModifier);

            // Wind-generated resistance reduction (e.g. 0.40f reduction raises multiplier by +40%)
            float windReduction = WindResistanceManager.getReduction(entity, id, entity.level() != null ? entity.level().getGameTime() : 0L);
            float windMult = 1.0f + windReduction;

            float rawMultiplier = genericMult * reactionMult * resMult * vulnMult * equipmentMult * windMult;
            float clamped = Math.min(10.0f, Math.max(0.0f, rawMultiplier));

            long dur = System.nanoTime() - startNanos;
            com.ember.duality.element.debug.ElementDebugManager.recordTraceStage(entity.getUUID(), "Resistance", "Calculated mult " + clamped + " for " + id, dur);

            MinecraftForge.EVENT_BUS.post(new ResistanceEvents.MultiplierCalculatedEvent(entity, id, rawMultiplier, clamped));
            return clamped;
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity != null && entity.level() != null && !entity.level().isClientSide()) {
            PROFILES.remove(entity.getUUID());
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity entity) {
            PROFILES.remove(entity.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clear();
    }
}
