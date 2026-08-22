package com.ember.duality.element.network;

import com.ember.duality.client.render.ReactionTextRenderer;
import com.ember.duality.element.resistance.ResistanceProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

import com.ember.duality.Duality;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe client-side cache storing entity elemental snapshots and resistance profiles
 * received over the network for visual rendering and HUD UI displays.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ClientElementCache {

    public static final class EntityElementState {
        private long lastServerGameTime;
        private List<AfflictionSnapshot> snapshots = Collections.emptyList();
        private ResistanceProfile resistanceProfile = ResistanceProfile.DEFAULT;

        public EntityElementState(long lastServerGameTime, List<AfflictionSnapshot> snapshots) {
            this.lastServerGameTime = lastServerGameTime;
            this.snapshots = snapshots != null ? Collections.unmodifiableList(new java.util.ArrayList<>(snapshots)) : Collections.emptyList();
        }

        public long getLastServerGameTime() { return lastServerGameTime; }
        public List<AfflictionSnapshot> getSnapshots() { return snapshots; }
        public ResistanceProfile getResistanceProfile() { return resistanceProfile; }
    }

    private static final Map<java.util.UUID, EntityElementState> STATE_BY_UUID = new ConcurrentHashMap<>();
    private static final Map<java.util.UUID, Long> LAST_SEEN_SERVER_TIME = new ConcurrentHashMap<>();
    private static final Map<Integer, java.util.UUID> ENTITY_ID_TO_UUID = new ConcurrentHashMap<>();
    private static final Map<Integer, List<AfflictionSnapshot>> LEGACY_ELEMENT_CACHE = new ConcurrentHashMap<>();
    private static final Map<Integer, ResistanceProfile> RESISTANCE_CACHE = new ConcurrentHashMap<>();

    private ClientElementCache() {}

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clearAll();
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(net.minecraftforge.event.entity.EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() != null) {
            clear(event.getEntity().getUUID());
            clear(event.getEntity().getId());
        }
    }

    public static void updateSnapshot(java.util.UUID entityUuid, int entityId, List<AfflictionSnapshot> snapshots, long serverGameTime) {
        if (entityUuid == null || (entityUuid.getMostSignificantBits() == 0L && entityUuid.getLeastSignificantBits() == 0L)) {
            if (entityId != 0) {
                entityUuid = ENTITY_ID_TO_UUID.get(entityId);
                if (entityUuid == null && Minecraft.getInstance().level != null) {
                    Entity entity = Minecraft.getInstance().level.getEntity(entityId);
                    if (entity != null) {
                        entityUuid = entity.getUUID();
                    }
                }
            }
        }

        if (entityUuid != null && (entityUuid.getMostSignificantBits() != 0L || entityUuid.getLeastSignificantBits() != 0L)) {
            Long lastSeenTime = LAST_SEEN_SERVER_TIME.get(entityUuid);
            if (lastSeenTime != null && serverGameTime > 0 && serverGameTime < lastSeenTime) {
                // Stale/out-of-order packet: discard to protect newer or authoritatively cleared state
                return;
            }

            if (serverGameTime > 0) {
                LAST_SEEN_SERVER_TIME.put(entityUuid, serverGameTime);
            }

            boolean canBindEntityId = true;
            if (entityId != 0) {
                java.util.UUID existingMappedUuid = ENTITY_ID_TO_UUID.get(entityId);
                if (existingMappedUuid != null && !existingMappedUuid.equals(entityUuid)) {
                    Long existingMappedTime = LAST_SEEN_SERVER_TIME.get(existingMappedUuid);
                    if (existingMappedTime != null && serverGameTime > 0 && serverGameTime < existingMappedTime) {
                        canBindEntityId = false;
                    }
                }
            }

            if (snapshots == null || snapshots.isEmpty()) {
                STATE_BY_UUID.remove(entityUuid);
                if (entityId != 0 && canBindEntityId) {
                    ENTITY_ID_TO_UUID.remove(entityId, entityUuid);
                    LEGACY_ELEMENT_CACHE.remove(entityId);
                }
            } else {
                EntityElementState state = STATE_BY_UUID.get(entityUuid);
                if (state == null) {
                    state = new EntityElementState(serverGameTime, snapshots);
                } else {
                    state.lastServerGameTime = serverGameTime;
                    state.snapshots = Collections.unmodifiableList(new java.util.ArrayList<>(snapshots));
                }
                STATE_BY_UUID.put(entityUuid, state);
                if (entityId != 0 && canBindEntityId) {
                    ENTITY_ID_TO_UUID.put(entityId, entityUuid);
                    LEGACY_ELEMENT_CACHE.put(entityId, state.snapshots);
                }
            }
        } else if (entityId != 0) {
            // Fallback for ID-only updates
            if (snapshots == null || snapshots.isEmpty()) {
                LEGACY_ELEMENT_CACHE.remove(entityId);
            } else {
                LEGACY_ELEMENT_CACHE.put(entityId, Collections.unmodifiableList(new java.util.ArrayList<>(snapshots)));
            }
        }
    }

    public static void updateSnapshot(int entityId, List<AfflictionSnapshot> snapshots) {
        updateSnapshot(null, entityId, snapshots, 0L);
    }

    public static void updateResistance(int entityId, ResistanceProfile profile) {
        if (profile == null) {
            RESISTANCE_CACHE.remove(entityId);
        } else {
            RESISTANCE_CACHE.put(entityId, profile);
            java.util.UUID uuid = ENTITY_ID_TO_UUID.get(entityId);
            if (uuid != null) {
                EntityElementState state = STATE_BY_UUID.get(uuid);
                if (state != null) {
                    state.resistanceProfile = profile;
                }
            }
        }
    }

    public static void onReactionVisual(int entityId, ResourceLocation reactionId, ResourceLocation primary, ResourceLocation secondary) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity entity = mc.level.getEntity(entityId);
        double x = entity != null ? entity.getX() : 0.0;
        double y = entity != null ? entity.getY() : 0.0;
        double z = entity != null ? entity.getZ() : 0.0;
        onReactionVisual(entityId, x, y, z, reactionId, primary, secondary);
    }

    public static void onReactionVisual(int entityId, double x, double y, double z, ResourceLocation reactionId, ResourceLocation primary, ResourceLocation secondary) {
        if (reactionId == null) return;
        int color = resolveReactionColor(reactionId);
        ReactionTextRenderer.addReactionText(entityId, x, y, z, reactionId, color);

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Entity entity = mc.level.getEntity(entityId);
        double originX = (entity != null && entity.isAlive()) ? entity.getX() : x;
        double originY = (entity != null && entity.isAlive()) ? entity.getY() + entity.getBbHeight() * 0.5 : y + 0.9;
        double originZ = (entity != null && entity.isAlive()) ? entity.getZ() : z;

        // Rich custom reaction particle burst
        spawnReactionBurst(mc, originX, originY, originZ, reactionId);

        SoundEvent sound = resolveReactionSound(reactionId);
        if (sound != null) {
            mc.level.playLocalSound(originX, originY, originZ, sound,
                    SoundSource.PLAYERS, 0.65f, 1.0f, false);
        }
    }

    private static void spawnReactionBurst(Minecraft mc, double x, double y, double z, ResourceLocation reactionId) {
        if (mc.level == null) return;
        String path = reactionId.getPath();

        switch (path) {
            case "firestorm" -> {
                // Expanding fire vortex + embers
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8.0;
                    mc.level.addParticle(ParticleTypes.FLAME, x, y, z, Math.cos(angle) * 0.15, 0.05, Math.sin(angle) * 0.15);
                    mc.level.addParticle(ParticleTypes.SMALL_FLAME, x, y, z, Math.cos(angle) * 0.08, 0.02, Math.sin(angle) * 0.08);
                }
                mc.level.addParticle(ParticleTypes.LAVA, x, y + 0.2, z, 0, 0.1, 0);
            }
            case "steam" -> {
                // Expanding vapor cloud + water droplet accents
                for (int i = 0; i < 10; i++) {
                    double angle = Math.PI * 2 * i / 10.0;
                    mc.level.addParticle(ParticleTypes.CLOUD, x + Math.cos(angle) * 0.2, y + 0.1, z + Math.sin(angle) * 0.2, Math.cos(angle) * 0.06, 0.08, Math.sin(angle) * 0.06);
                }
                for (int i = 0; i < 4; i++) {
                    mc.level.addParticle(ParticleTypes.DRIPPING_WATER, x + (Math.random() - 0.5) * 0.5, y + 0.5, z + (Math.random() - 0.5) * 0.5, 0, 0, 0);
                }
            }
            case "electro", "electro_charged", "overcharge" -> {
                // Branching electric sparks + flash node
                mc.level.addParticle(ParticleTypes.FLASH, x, y, z, 0, 0, 0);
                for (int i = 0; i < 8; i++) {
                    mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z,
                            (Math.random() - 0.5) * 0.25, (Math.random() - 0.5) * 0.25, (Math.random() - 0.5) * 0.25);
                }
            }
            case "frozen" -> {
                // Hexagonal frost snowflake burst + crystal sparkles
                mc.level.addParticle(ParticleTypes.INSTANT_EFFECT, x, y, z, 0, 0, 0);
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8.0;
                    mc.level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, Math.cos(angle) * 0.12, 0.04, Math.sin(angle) * 0.12);
                }
            }
            case "collapse" -> {
                // Inward-converging void wisps + radiant spark
                mc.level.addParticle(ParticleTypes.END_ROD, x, y, z, 0, 0.05, 0);
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8.0;
                    mc.level.addParticle(ParticleTypes.SOUL, x + Math.cos(angle) * 0.6, y, z + Math.sin(angle) * 0.6, -Math.cos(angle) * 0.08, 0.02, -Math.sin(angle) * 0.08);
                }
            }
            case "melt" -> {
                // Heat flame + dripping water condensation
                for (int i = 0; i < 6; i++) {
                    double angle = Math.PI * 2 * i / 6.0;
                    mc.level.addParticle(ParticleTypes.FLAME, x, y, z, Math.cos(angle) * 0.08, 0.04, Math.sin(angle) * 0.08);
                    mc.level.addParticle(ParticleTypes.DRIPPING_WATER, x + Math.cos(angle) * 0.3, y + 0.3, z + Math.sin(angle) * 0.3, 0, 0, 0);
                }
            }
            case "purify" -> {
                // Radiant ring + gold sparkles
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8.0;
                    mc.level.addParticle(ParticleTypes.END_ROD, x, y, z, Math.cos(angle) * 0.1, 0.05, Math.sin(angle) * 0.1);
                    mc.level.addParticle(ParticleTypes.GLOW, x + Math.cos(angle) * 0.3, y + 0.2, z + Math.sin(angle) * 0.3, 0, 0.03, 0);
                }
            }
            case "magma" -> {
                // Lava burst + stone poofs
                for (int i = 0; i < 4; i++) {
                    mc.level.addParticle(ParticleTypes.LAVA, x, y, z, (Math.random() - 0.5) * 0.1, 0.08, (Math.random() - 0.5) * 0.1);
                    mc.level.addParticle(ParticleTypes.POOF, x, y, z, (Math.random() - 0.5) * 0.05, 0.02, (Math.random() - 0.5) * 0.05);
                }
            }
            case "shatter" -> {
                // Glass/ice shard explosion
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8.0;
                    mc.level.addParticle(ParticleTypes.ITEM_SNOWBALL, x, y, z, Math.cos(angle) * 0.15, 0.06, Math.sin(angle) * 0.15);
                    mc.level.addParticle(ParticleTypes.CRIT, x, y, z, Math.cos(angle) * 0.1, 0.04, Math.sin(angle) * 0.1);
                }
            }
            case "bloom" -> {
                // Seeding only. The Bloom Core entity owns the real visual and bursts ~3s later,
                // so this arm stays deliberately small - it fires long before the burst.
                for (int i = 0; i < 3; i++) {
                    double angle = Math.PI * 2 * i / 3.0;
                    mc.level.addParticle(ParticleTypes.COMPOSTER, x + Math.cos(angle) * 0.15, y + 0.1, z + Math.sin(angle) * 0.15, 0, 0.02, 0);
                }
            }
            case "magnetize" -> {
                // Electric wax motes
                for (int i = 0; i < 6; i++) {
                    mc.level.addParticle(ParticleTypes.WAX_OFF, x, y, z, (Math.random() - 0.5) * 0.1, 0.05, (Math.random() - 0.5) * 0.1);
                    mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z, (Math.random() - 0.5) * 0.15, 0.05, (Math.random() - 0.5) * 0.15);
                }
            }
            case "abyssal_decay" -> {
                // Converging shadow soul motes + squid ink
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8.0;
                    mc.level.addParticle(ParticleTypes.SOUL, x, y, z, Math.cos(angle) * 0.08, 0.03, Math.sin(angle) * 0.08);
                    mc.level.addParticle(ParticleTypes.SQUID_INK, x + Math.cos(angle) * 0.3, y, z + Math.sin(angle) * 0.3, 0, 0.01, 0);
                }
            }
            case "cleanse" -> {
                // Radiant wash: light motes rising through water droplet accents
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8.0;
                    mc.level.addParticle(ParticleTypes.END_ROD, x + Math.cos(angle) * 0.25, y + 0.1, z + Math.sin(angle) * 0.25, 0, 0.08, 0);
                    mc.level.addParticle(ParticleTypes.DRIPPING_WATER, x + Math.cos(angle) * 0.4, y + 0.5, z + Math.sin(angle) * 0.4, 0, 0, 0);
                }
                mc.level.addParticle(ParticleTypes.GLOW, x, y + 0.3, z, 0, 0.04, 0);
            }
            case "aurora" -> {
                // Radiant arc: an outward light sweep with electric fringes
                for (int i = 0; i < 10; i++) {
                    double angle = Math.PI * 2 * i / 10.0;
                    mc.level.addParticle(ParticleTypes.END_ROD, x, y, z, Math.cos(angle) * 0.18, 0.06, Math.sin(angle) * 0.18);
                    mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, x + Math.cos(angle) * 0.3, y + 0.2, z + Math.sin(angle) * 0.3,
                            Math.cos(angle) * 0.1, 0.04, Math.sin(angle) * 0.1);
                }
            }
            case "sanctum" -> {
                // Warded ring: a standing ring of light, no outward force
                for (int i = 0; i < 12; i++) {
                    double angle = Math.PI * 2 * i / 12.0;
                    mc.level.addParticle(ParticleTypes.END_ROD, x + Math.cos(angle) * 0.7, y + 0.1, z + Math.sin(angle) * 0.7, 0, 0.02, 0);
                }
                mc.level.addParticle(ParticleTypes.GLOW, x, y + 0.4, z, 0, 0.03, 0);
            }
            case "verdance" -> {
                // Sustaining bloomlight: green motes lifting on a column of light
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8.0;
                    mc.level.addParticle(ParticleTypes.HAPPY_VILLAGER, x + Math.cos(angle) * 0.35, y + 0.2, z + Math.sin(angle) * 0.35, 0, 0.05, 0);
                    mc.level.addParticle(ParticleTypes.COMPOSTER, x, y, z, Math.cos(angle) * 0.05, 0.04, Math.sin(angle) * 0.05);
                }
            }
            case "eclipse" -> {
                // Polarity collapse: black and white halves fall INWARD to the contact point,
                // hold on a dark centre, then release one thin outward shell.
                // Deliberately not an explosion - no blast particle, no expanding fireball.
                for (int i = 0; i < 10; i++) {
                    double angle = Math.PI * 2 * i / 10.0;
                    double cx = Math.cos(angle);
                    double cz = Math.sin(angle);
                    if (i % 2 == 0) {
                        mc.level.addParticle(ParticleTypes.SQUID_INK, x + cx * 1.1, y + 0.3, z + cz * 1.1, -cx * 0.14, -0.01, -cz * 0.14);
                    } else {
                        mc.level.addParticle(ParticleTypes.END_ROD, x + cx * 1.1, y + 0.3, z + cz * 1.1, -cx * 0.14, -0.01, -cz * 0.14);
                    }
                }
                mc.level.addParticle(ParticleTypes.SOUL, x, y + 0.3, z, 0, 0.01, 0);
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8.0;
                    mc.level.addParticle(ParticleTypes.END_ROD, x, y + 0.3, z, Math.cos(angle) * 0.06, 0.02, Math.sin(angle) * 0.06);
                }
            }
            case "void_current" -> {
                // Dark current: ink smeared along forking electric arcs
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8.0;
                    mc.level.addParticle(ParticleTypes.SQUID_INK, x, y, z, Math.cos(angle) * 0.12, 0.03, Math.sin(angle) * 0.12);
                    mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z,
                            (Math.random() - 0.5) * 0.3, (Math.random() - 0.5) * 0.2, (Math.random() - 0.5) * 0.3);
                }
            }
            case "blight" -> {
                // Rot: green decay sinking into shadow
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8.0;
                    mc.level.addParticle(ParticleTypes.COMPOSTER, x + Math.cos(angle) * 0.3, y + 0.4, z + Math.sin(angle) * 0.3, 0, -0.04, 0);
                    mc.level.addParticle(ParticleTypes.SQUID_INK, x, y + 0.1, z, Math.cos(angle) * 0.07, 0.01, Math.sin(angle) * 0.07);
                }
                mc.level.addParticle(ParticleTypes.SOUL, x, y + 0.2, z, 0, 0.02, 0);
            }
            default -> {
                for (int i = 0; i < 6; i++) {
                    mc.level.addParticle(ParticleTypes.CRIT, x, y, z, (Math.random() - 0.5) * 0.1, 0.05, (Math.random() - 0.5) * 0.1);
                }
            }
        }
    }

    private static int resolveReactionColor(ResourceLocation reactionId) {
        String path = reactionId.getPath();
        return switch (path) {
            case "collapse" -> 0xFF00FF; // Deep Magenta
            case "melt" -> 0xFF9900; // Bright Orange
            case "purify" -> 0xFFFF55; // Gold
            case "abyssal_decay" -> 0xAA00AA; // Dark Purple
            case "steam" -> 0xE0FFFF; // Cyan-White
            case "electro", "electro_charged" -> 0xFFFF33; // Yellow
            case "frozen" -> 0x66FFFF; // Ice Blue
            case "burning" -> 0xFF4500; // Orange-Red
            case "magma" -> 0xFF3300; // Magma Red
            case "firestorm" -> 0xFF6600; // Fire Orange
            case "overcharge" -> 0xFFCC00; // Electric Yellow
            case "magnetize" -> 0xAA5500; // Copper Brown
            case "bloom" -> 0x55FF55; // Green
            case "shatter" -> 0xAACCAA; // Frost Slate
            case "cleanse" -> 0x88FFEE; // Radiant Aqua
            case "aurora" -> 0xCCFFFF; // Pale Sky
            case "sanctum" -> 0xFFF0AA; // Warded Gold
            case "verdance" -> 0x88FF88; // Living Green
            case "eclipse" -> 0xEEEEEE; // Polarity White
            case "void_current" -> 0x6600AA; // Void Violet
            case "blight" -> 0x556B2F; // Rot Olive
            default -> 0xFFFFFF;
        };
    }

    private static ParticleOptions resolveReactionParticle(ResourceLocation reactionId) {
        String path = reactionId.getPath();
        return switch (path) {
            case "collapse", "purify" -> ParticleTypes.END_ROD;
            case "melt", "burning", "firestorm" -> ParticleTypes.FLAME;
            case "abyssal_decay" -> ParticleTypes.SOUL;
            case "steam" -> ParticleTypes.CLOUD;
            case "electro", "electro_charged", "overcharge" -> ParticleTypes.ELECTRIC_SPARK;
            case "frozen" -> ParticleTypes.SNOWFLAKE;
            case "magma" -> ParticleTypes.LAVA;
            case "bloom" -> ParticleTypes.COMPOSTER;
            case "shatter" -> ParticleTypes.ITEM_SNOWBALL;
            case "magnetize" -> ParticleTypes.WAX_OFF;
            case "cleanse", "sanctum", "aurora", "eclipse" -> ParticleTypes.END_ROD;
            case "verdance" -> ParticleTypes.HAPPY_VILLAGER;
            case "void_current", "blight" -> ParticleTypes.SQUID_INK;
            default -> ParticleTypes.CRIT;
        };
    }

    private static SoundEvent resolveReactionSound(ResourceLocation reactionId) {
        return switch (reactionId.getPath()) {
            case "steam" -> SoundEvents.FIRE_EXTINGUISH;
            case "frozen" -> SoundEvents.GLASS_PLACE;
            case "shatter" -> SoundEvents.GLASS_BREAK;
            case "electro_charged", "overcharge", "magnetize" -> SoundEvents.LIGHTNING_BOLT_IMPACT;
            case "firestorm", "magma", "burning" -> SoundEvents.FIRECHARGE_USE;
            case "bloom" -> SoundEvents.BONE_MEAL_USE;
            case "collapse", "abyssal_decay" -> SoundEvents.RESPAWN_ANCHOR_DEPLETE.value();
            case "melt", "purify" -> SoundEvents.AMETHYST_BLOCK_CHIME;
            // New Light / Darkness matrix. Vanilla SoundEvents only - no new ModSounds entries,
            // no sounds.json change, and nothing borrowed from the Eclipse Blade's audio.
            case "cleanse" -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case "aurora" -> SoundEvents.LIGHTNING_BOLT_IMPACT;
            case "sanctum" -> SoundEvents.BEACON_ACTIVATE;
            case "verdance" -> SoundEvents.BONE_MEAL_USE;
            case "eclipse" -> SoundEvents.BEACON_DEACTIVATE;
            case "void_current", "blight" -> SoundEvents.RESPAWN_ANCHOR_DEPLETE.value();
            default -> null;
        };
    }

    public static List<AfflictionSnapshot> getAfflictions(java.util.UUID entityUuid) {
        if (entityUuid == null) return Collections.emptyList();
        EntityElementState state = STATE_BY_UUID.get(entityUuid);
        return state != null ? state.getSnapshots() : Collections.emptyList();
    }

    public static List<AfflictionSnapshot> getAfflictions(int entityId) {
        if (entityId == 0) return Collections.emptyList();
        java.util.UUID uuid = ENTITY_ID_TO_UUID.get(entityId);
        if (uuid != null) {
            EntityElementState state = STATE_BY_UUID.get(uuid);
            if (state != null) return state.getSnapshots();
        }
        return LEGACY_ELEMENT_CACHE.getOrDefault(entityId, Collections.emptyList());
    }

    @javax.annotation.Nullable
    public static AfflictionSnapshot getElement(java.util.UUID entityUuid, ResourceLocation elementId) {
        if (entityUuid == null || elementId == null) return null;
        EntityElementState state = STATE_BY_UUID.get(entityUuid);
        if (state == null) return null;
        for (AfflictionSnapshot snap : state.getSnapshots()) {
            if (elementId.equals(snap.elementId())) {
                return snap;
            }
        }
        return null;
    }

    public static boolean hasElement(java.util.UUID entityUuid, ResourceLocation elementId) {
        return getElement(entityUuid, elementId) != null;
    }

    public static ResistanceProfile getResistance(java.util.UUID entityUuid) {
        if (entityUuid == null) return ResistanceProfile.DEFAULT;
        EntityElementState state = STATE_BY_UUID.get(entityUuid);
        return state != null ? state.getResistanceProfile() : ResistanceProfile.DEFAULT;
    }

    public static ResistanceProfile getResistance(int entityId) {
        if (entityId == 0) return ResistanceProfile.DEFAULT;
        java.util.UUID uuid = ENTITY_ID_TO_UUID.get(entityId);
        if (uuid != null) {
            EntityElementState state = STATE_BY_UUID.get(uuid);
            if (state != null) return state.getResistanceProfile();
        }
        return RESISTANCE_CACHE.getOrDefault(entityId, ResistanceProfile.DEFAULT);
    }

    public static void clear(java.util.UUID entityUuid) {
        if (entityUuid == null) return;
        STATE_BY_UUID.remove(entityUuid);
        LAST_SEEN_SERVER_TIME.remove(entityUuid);
        ENTITY_ID_TO_UUID.values().removeIf(entityUuid::equals);
    }

    public static void clear(int entityId) {
        java.util.UUID uuid = ENTITY_ID_TO_UUID.remove(entityId);
        if (uuid != null) {
            STATE_BY_UUID.remove(uuid);
            LAST_SEEN_SERVER_TIME.remove(uuid);
        }
        LEGACY_ELEMENT_CACHE.remove(entityId);
        RESISTANCE_CACHE.remove(entityId);
    }

    public static void clearAll() {
        STATE_BY_UUID.clear();
        LAST_SEEN_SERVER_TIME.clear();
        ENTITY_ID_TO_UUID.clear();
        LEGACY_ELEMENT_CACHE.clear();
        RESISTANCE_CACHE.clear();
    }
}
