package com.ember.duality.element.network;

import com.ember.duality.client.render.reaction.ReactionVfxCatalog;
import com.ember.duality.element.resistance.ResistanceProfile;
import com.ember.duality.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

import com.ember.duality.Duality;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegistryObject;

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
        @javax.annotation.Nullable
        private ResistanceProfile resistanceProfile = null;

        public EntityElementState(long lastServerGameTime, List<AfflictionSnapshot> snapshots) {
            this.lastServerGameTime = lastServerGameTime;
            this.snapshots = snapshots != null ? Collections.unmodifiableList(new java.util.ArrayList<>(snapshots)) : Collections.emptyList();
        }

        public long getLastServerGameTime() { return lastServerGameTime; }
        public List<AfflictionSnapshot> getSnapshots() { return snapshots; }
        public ResistanceProfile getResistanceProfile() {
            return resistanceProfile != null ? resistanceProfile : ResistanceProfile.DEFAULT;
        }
    }

    private static final Map<java.util.UUID, EntityElementState> STATE_BY_UUID = new ConcurrentHashMap<>();
    private static final Map<java.util.UUID, Long> LAST_SEEN_SERVER_TIME = new ConcurrentHashMap<>();
    private static final Map<Integer, java.util.UUID> ENTITY_ID_TO_UUID = new ConcurrentHashMap<>();
    private static final Map<Integer, List<AfflictionSnapshot>> LEGACY_ELEMENT_CACHE = new ConcurrentHashMap<>();
    private static final Map<Integer, ResistanceProfile> RESISTANCE_CACHE = new ConcurrentHashMap<>();
    private static final Map<java.util.UUID, ResistanceProfile> RESISTANCE_BY_UUID = new ConcurrentHashMap<>();
    private static final Map<String, Long> LAST_REACTION_SOUND_MS = new ConcurrentHashMap<>();
    private static final long REACTION_SOUND_COOLDOWN_MS = 120L;

    private ClientElementCache() {}

    public static boolean hasAnyAfflictions() {
        return !STATE_BY_UUID.isEmpty() || !LEGACY_ELEMENT_CACHE.isEmpty();
    }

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
                // Keep RESISTANCE_BY_UUID / RESISTANCE_CACHE intact when afflictions expire;
                // resistance belongs to the entity itself, not to a transient affliction.
                STATE_BY_UUID.remove(entityUuid);
                if (entityId != 0 && canBindEntityId) {
                    ENTITY_ID_TO_UUID.remove(entityId, entityUuid);
                    LEGACY_ELEMENT_CACHE.remove(entityId);
                }
            } else {
                EntityElementState state = STATE_BY_UUID.get(entityUuid);
                if (state == null) {
                    state = new EntityElementState(serverGameTime, snapshots);
                    ResistanceProfile cachedRes = entityId != 0
                            ? RESISTANCE_CACHE.get(entityId)
                            : RESISTANCE_BY_UUID.get(entityUuid);
                    if (cachedRes != null) {
                        state.resistanceProfile = cachedRes;
                        RESISTANCE_BY_UUID.put(entityUuid, cachedRes);
                    }
                } else {
                    state.lastServerGameTime = serverGameTime;
                    state.snapshots = Collections.unmodifiableList(new java.util.ArrayList<>(snapshots));
                }
                STATE_BY_UUID.put(entityUuid, state);
                if (entityId != 0 && canBindEntityId) {
                    ENTITY_ID_TO_UUID.put(entityId, entityUuid);
                    LEGACY_ELEMENT_CACHE.put(entityId, state.snapshots);
                    ResistanceProfile cachedRes = RESISTANCE_CACHE.get(entityId);
                    if (cachedRes != null) {
                        state.resistanceProfile = cachedRes;
                        RESISTANCE_BY_UUID.put(entityUuid, cachedRes);
                    }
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
        java.util.UUID uuid = ENTITY_ID_TO_UUID.get(entityId);
        if (profile == null) {
            RESISTANCE_CACHE.remove(entityId);
            if (uuid != null) {
                RESISTANCE_BY_UUID.remove(uuid);
                EntityElementState state = STATE_BY_UUID.get(uuid);
                if (state != null) {
                    state.resistanceProfile = null;
                }
            }
        } else {
            RESISTANCE_CACHE.put(entityId, profile);
            if (uuid != null) {
                RESISTANCE_BY_UUID.put(uuid, profile);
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
        // No reaction-name text: removed 2026-09-14 at the owner's request (a clean screen —
        // the floating "STEAM"/"BLOOM" labels popped on every elemental reaction). The rest of
        // the reaction visual pipeline below is untouched.

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Entity entity = mc.level.getEntity(entityId);
        double originX = (entity != null && entity.isAlive()) ? entity.getX() : x;
        double originY = (entity != null && entity.isAlive()) ? entity.getY() + entity.getBbHeight() * 0.5 : y + 0.9;
        double originZ = (entity != null && entity.isAlive()) ? entity.getZ() : z;

        // The coded visual: a shockwave ring and core flash drawn as additive geometry, owned by
        // the catalog. Not particles - the client's particle setting cannot switch it off.
        ReactionVfxCatalog.enqueue(originX, originY, originZ, reactionId);

        SoundEvent sound = resolveReactionSound(reactionId);
        if (sound != null) {
            long nowMs = System.currentTimeMillis();
            String soundKey = reactionId.getPath();
            Long lastMs = LAST_REACTION_SOUND_MS.get(soundKey);
            if (lastMs == null || nowMs - lastMs >= REACTION_SOUND_COOLDOWN_MS || nowMs < lastMs) {
                LAST_REACTION_SOUND_MS.put(soundKey, nowMs);
                // 2026-09-15 global tone-down: the flash and the sound both came down - a reaction is
                // a cue, not an event.
                float pitch = 0.93f + mc.level.random.nextFloat() * 0.14f;
                mc.level.playLocalSound(originX, originY, originZ, sound,
                        SoundSource.PLAYERS, 0.45f, pitch, false);
            }
        }
    }

    /**
     * Reaction id → the layered family event it resolves to, in a lazy holder on purpose. The
     * map's values are {@link RegistryObject} references and merely naming {@code ModSounds}
     * initializes the registry class - which headless tests of this cache's sync logic must not
     * be forced to do, because the sound registry is not bootstrapped there and the whole cache
     * class would fail to load. The holder initializes on the first
     * {@link #resolveReactionSound} call, which only ever happens on the client, long after the
     * sound registry has fired.
     *
     * <p>The families follow each reaction's <em>verb</em> element - the element whose character the
     * reaction expresses - not merely the pair it was built from. Steam is a fire-family sound (a
     * quench is fire's story), overcharge and superconductor are lightning-family (the electricity
     * is the verb even when ice or fire feeds it), collapse is earth-family (the ground caving in,
     * with the anchor-deplete layer carrying the dark). Eclipse stands alone in the signature
     * family: light and darkness colliding is the matrix's marquee pair and earns its own cue.
     */
    private static final class ReactionFamilyMap {
        private static final Map<String, RegistryObject<SoundEvent>> BY_ID = Map.ofEntries(
                // Fire family - the hot verbs: fuelled fires, melts, ash.
                Map.entry("firestorm", ModSounds.REACTION_FIRE),
                Map.entry("magma", ModSounds.REACTION_FIRE),
                Map.entry("burning", ModSounds.REACTION_FIRE),
                Map.entry("melt", ModSounds.REACTION_FIRE),
                Map.entry("steam", ModSounds.REACTION_WATER_STEAM),
                Map.entry("ashen_blight", ModSounds.REACTION_FIRE),
                // Ice family - the cold verbs: freezes, shatters, frosts, creeping spores.
                Map.entry("frozen", ModSounds.REACTION_ICE),
                Map.entry("shatter", ModSounds.REACTION_ICE),
                Map.entry("rime_gale", ModSounds.REACTION_ICE),
                Map.entry("hoarfrost_curse", ModSounds.REACTION_ICE),
                Map.entry("frost_spore", ModSounds.REACTION_ICE),
                // Lightning family - the electric verbs, whatever feeds the charge.
                Map.entry("electro_charged", ModSounds.REACTION_LIGHTNING),
                Map.entry("overcharge", ModSounds.REACTION_LIGHTNING),
                Map.entry("magnetize", ModSounds.REACTION_LIGHTNING),
                Map.entry("storm_cell", ModSounds.REACTION_LIGHTNING),
                Map.entry("superconductor", ModSounds.REACTION_LIGHTNING),
                // Earth family - the heavy verbs: mud, grit, the ground caving in.
                Map.entry("mudslide", ModSounds.REACTION_EARTH),
                Map.entry("sandstorm", ModSounds.REACTION_EARTH),
                Map.entry("collapse", ModSounds.REACTION_EARTH),
                // Wind family - the two reactions whose verb is the gale itself.
                Map.entry("squall", ModSounds.REACTION_WIND),
                Map.entry("radiant_gale", ModSounds.REACTION_WIND),
                // Nature family - the green verbs: seeds, blooms, overgrowth.
                Map.entry("bloom", ModSounds.REACTION_NATURE),
                Map.entry("verdance", ModSounds.REACTION_NATURE),
                Map.entry("pollen_burst", ModSounds.REACTION_NATURE),
                Map.entry("overgrowth", ModSounds.REACTION_NATURE),
                Map.entry("galvanic_growth", ModSounds.REACTION_NATURE),
                // Light family - the radiant verbs: cleansing, wards, refraction, aurora.
                Map.entry("purify", ModSounds.REACTION_LIGHT),
                Map.entry("cleanse", ModSounds.REACTION_LIGHT),
                Map.entry("sanctum", ModSounds.REACTION_LIGHT),
                Map.entry("prism", ModSounds.REACTION_LIGHT),
                Map.entry("aurora", ModSounds.REACTION_LIGHT),
                // Darkness family - the void verbs: decay, blight, devouring winds.
                Map.entry("abyssal_decay", ModSounds.REACTION_DARKNESS),
                Map.entry("void_current", ModSounds.REACTION_DARKNESS),
                Map.entry("blight", ModSounds.REACTION_DARKNESS),
                Map.entry("umbral_maw", ModSounds.REACTION_DARKNESS),
                // Signature - the one marquee pair.
                Map.entry("eclipse", ModSounds.REACTION_SIGNATURE));
    }

    private static SoundEvent resolveReactionSound(ResourceLocation reactionId) {
        RegistryObject<SoundEvent> family = ReactionFamilyMap.BY_ID.get(reactionId.getPath());
        return family != null ? family.get() : null;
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
        ResistanceProfile byUuid = RESISTANCE_BY_UUID.get(entityUuid);
        if (byUuid != null) return byUuid;
        EntityElementState state = STATE_BY_UUID.get(entityUuid);
        return state != null ? state.getResistanceProfile() : ResistanceProfile.DEFAULT;
    }

    public static ResistanceProfile getResistance(int entityId) {
        if (entityId == 0) return ResistanceProfile.DEFAULT;
        ResistanceProfile cached = RESISTANCE_CACHE.get(entityId);
        if (cached != null) return cached;
        java.util.UUID uuid = ENTITY_ID_TO_UUID.get(entityId);
        if (uuid != null) {
            ResistanceProfile byUuid = RESISTANCE_BY_UUID.get(uuid);
            if (byUuid != null) return byUuid;
            EntityElementState state = STATE_BY_UUID.get(uuid);
            if (state != null) return state.getResistanceProfile();
        }
        return ResistanceProfile.DEFAULT;
    }

    public static void clear(java.util.UUID entityUuid) {
        if (entityUuid == null) return;
        STATE_BY_UUID.remove(entityUuid);
        LAST_SEEN_SERVER_TIME.remove(entityUuid);
        RESISTANCE_BY_UUID.remove(entityUuid);
        ENTITY_ID_TO_UUID.values().removeIf(entityUuid::equals);
    }

    public static void clear(int entityId) {
        java.util.UUID uuid = ENTITY_ID_TO_UUID.remove(entityId);
        if (uuid != null) {
            STATE_BY_UUID.remove(uuid);
            LAST_SEEN_SERVER_TIME.remove(uuid);
            RESISTANCE_BY_UUID.remove(uuid);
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
        RESISTANCE_BY_UUID.clear();
        LAST_REACTION_SOUND_MS.clear();
    }
}
