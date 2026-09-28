package com.ember.duality.content;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossProfile;
import com.ember.duality.boss.BossRegistry;
import com.ember.duality.combatfeel.CombatFeelCategory;
import com.ember.duality.combatfeel.CombatFeelPriority;
import com.ember.duality.combatfeel.CombatFeelProfile;
import com.ember.duality.combatfeel.CombatFeelRegistry;
import com.ember.duality.elite.EliteProfile;
import com.ember.duality.elite.EliteRegistry;
import com.ember.duality.worldevent.WorldEventProfile;
import com.ember.duality.worldevent.WorldEventRegistry;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.resources.ResourceLocation;
import com.ember.duality.sound.*;
import com.ember.duality.threat.ThreatTier;
import com.ember.duality.ui.*;
import com.ember.duality.vfx.*;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.util.*;

/**
 * Parses JSON content files into immutable framework profiles.
 *
 * Each load method reads a JSON object and constructs the
 * corresponding profile via its Builder. Valid profiles are
 * registered into the appropriate framework registry.
 *
 * This is the ONLY class that knows about JSON format.
 * Frameworks never see JSON — they only see profiles.
 */
public final class ContentLoader {

    private ContentLoader() {}

    // ===== PARSE =====

    /** Parse a JSON reader into a JsonObject, or null on failure. */
    public static JsonObject parse(Reader reader, String sourceId) {
        try {
            JsonElement el = JsonParser.parseReader(reader);
            return el.isJsonObject() ? el.getAsJsonObject() : null;
        } catch (Exception e) {
            ContentRegistry.addError(new ContentException(sourceId, "",
                    ContentException.ContentErrorType.PARSE_ERROR, e.getMessage()));
            return null;
        }
    }

    // ===== LOAD BY TYPE =====

    /** Load and register content by type. Returns count of loaded entries. */
    public static int load(String sourceId, ContentSource.ContentType type,
                           Map<String, JsonObject> entries) {
        int loaded = 0;
        for (Map.Entry<String, JsonObject> e : expandNestedEntries(entries).entrySet()) {
            String entryId = e.getKey();
            JsonObject json = e.getValue();

            List<ContentException> errors = ContentValidator.validate(sourceId, entryId, json, type);
            if (!errors.isEmpty()) {
                for (ContentException err : errors) ContentRegistry.addError(err);
                continue;
            }

            try {
                switch (type) {
                    case BOSS -> loadBoss(sourceId, entryId, json);
                    case SOUND -> loadSound(sourceId, entryId, json);
                    case VFX -> loadVFX(sourceId, entryId, json);
                    case COMBAT_FEEL -> loadCombatFeel(sourceId, entryId, json);
                    case UI -> loadUI(sourceId, entryId, json);
                    case CODEX -> loadCodex(sourceId, entryId, json);
                    case ELITES -> loadElite(sourceId, entryId, json);
                    case WORLD_EVENT -> loadWorldEvent(sourceId, entryId, json);
                }
                loaded++;
            } catch (Exception ex) {
                ContentRegistry.addError(new ContentException(sourceId, entryId,
                        ContentException.ContentErrorType.PARSE_ERROR, ex.getMessage()));
            }
        }
        return loaded;
    }

    /**
     * Expand any file that wraps a top-level {@code "entries":[...]} array into one logical entry
     * per element, keyed by that element's own {@code "id"}.
     *
     * <p>The boss codex files ship this shape so a single file can own several codex records (a
     * bestiary page plus a first-kill chronicle). The flat one-def-per-file path never matched them,
     * so they were rejected at validation (missing the top-level {@code titleKey} the flat schema
     * requires) and registered nothing. Files without an {@code entries} array pass through
     * untouched, so every existing flat content file is unaffected.
     *
     * <p>The child key is each element's own {@code id}, verbatim — for codex that is exactly the
     * entry id {@code VanillaIntegration} points bosses at ({@code "warden_bestiary"}), and
     * namespacing it would break that match, since {@code loadCodex} uses the key as the registry
     * string directly. Children that declare no {@code id} fall back to a parent-derived key so a
     * malformed entry can still be diagnosed rather than silently dropped.
     */
    private static Map<String, JsonObject> expandNestedEntries(Map<String, JsonObject> entries) {
        boolean anyNested = entries.values().stream()
                .anyMatch(j -> j.has("entries") && j.get("entries").isJsonArray());
        if (!anyNested) return entries; // Fast path: nothing to expand.

        Map<String, JsonObject> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonObject> e : entries.entrySet()) {
            String parentId = e.getKey();
            JsonObject json = e.getValue();
            if (!json.has("entries") || !json.get("entries").isJsonArray()) {
                out.put(parentId, json); // Flat file — keep as-is.
                continue;
            }
            int anon = 0;
            for (JsonElement child : json.getAsJsonArray("entries")) {
                if (!child.isJsonObject()) continue;
                JsonObject childObj = child.getAsJsonObject();
                String rawId = getStr(childObj, "id", "");
                String childId = rawId.isEmpty() ? parentId + "_" + (anon++) : rawId;
                out.put(childId, childObj);
            }
        }
        return out;
    }

    // ===== BOSS =====

    private static void loadBoss(String src, String id, JsonObject j) {
        BossProfile.Builder b = BossProfile.builder()
                .bossId(new ResourceLocation(id))
                .displayName(getStr(j, "displayName", "Unknown"))
                .maxPhaseCount(getInt(j, "maxPhaseCount", 3));
        if (j.has("threatTier")) b.threatTier(ThreatTier.valueOf(getStr(j, "threatTier", "LEGENDARY").toUpperCase()));
        if (j.has("defaultPresence")) b.defaultPresence(com.ember.duality.presence.PresenceLevel.valueOf(getStr(j, "defaultPresence", "DANGER").toUpperCase()));
        if (j.has("musicId")) b.musicId(new ResourceLocation(getStr(j, "musicId", "")));
        if (j.has("dialogueSet")) b.dialogueSet(getStr(j, "dialogueSet", "default"));
        if (j.has("arenaType")) b.arenaType(new ResourceLocation(getStr(j, "arenaType", "")));
        if (j.has("lootTableId")) b.lootTableId(new ResourceLocation(getStr(j, "lootTableId", "")));
        if (j.has("tags") && j.get("tags").isJsonArray()) {
            j.getAsJsonArray("tags").forEach(t -> b.addTag(t.getAsString()));
        }
        if (j.has("capabilities") && j.get("capabilities").isJsonArray()) {
            j.getAsJsonArray("capabilities").forEach(c -> b.addCapability(c.getAsString()));
        }
        // Parse phase data from JSON
        if (j.has("phases") && j.get("phases").isJsonObject()) {
            JsonObject phasesObj = j.getAsJsonObject("phases");
            for (String phaseKey : phasesObj.keySet()) {
                JsonObject phaseJson = phasesObj.getAsJsonObject(phaseKey);
                b.addPhase(new BossProfile.PhaseData(
                        phaseKey,
                        phaseJson.has("triggerHp") ? phaseJson.get("triggerHp").getAsDouble() : 1.0,
                        getStr(phaseJson, "music", ""),
                        getStr(phaseJson, "aura", ""),
                        getStr(phaseJson, "combatFeel", ""),
                        phaseJson.has("attackModifier") ? phaseJson.get("attackModifier").getAsDouble() : 1.0
                ));
            }
        }
        b.putConfig("source", src);
        BossRegistry.register(b.build());
        Duality.LOGGER.debug("ContentLoader: loaded boss {}", id);
    }

    // ===== SOUND =====

    private static void loadSound(String src, String id, JsonObject j) {
        SoundProfile.Builder b = SoundProfile.builder()
                .id(new ResourceLocation(id))
                .category(SoundCategory.valueOf(getStr(j, "category", "AMBIENT").toUpperCase()))
                .priority(SoundPriority.valueOf(getStr(j, "priority", "NORMAL").toUpperCase()))
                .volume(getFloat(j, "volume", 1.0f))
                .pitch(getFloat(j, "pitch", 1.0f))
                .loop(getBool(j, "loop", false))
                .cooldownTicks(getInt(j, "cooldownTicks", 0))
                .fadeInTicks(getInt(j, "fadeInTicks", 5))
                .fadeOutTicks(getInt(j, "fadeOutTicks", 10))
                .radius(getFloat(j, "radius", 16f));
        if (j.has("tags") && j.get("tags").isJsonArray()) {
            j.getAsJsonArray("tags").forEach(t -> b.addTag(t.getAsString()));
        }
        SoundRegistry.register(b.build());
        Duality.LOGGER.debug("ContentLoader: loaded sound {}", id);
    }

    // ===== VFX =====

    private static void loadVFX(String src, String id, JsonObject j) {
        VFXProfile.Builder b = VFXProfile.builder()
                .id(new ResourceLocation(id))
                .category(VFXCategory.valueOf(getStr(j, "category", "PARTICLE").toUpperCase()))
                .priority(VFXPriority.valueOf(getStr(j, "priority", "NORMAL").toUpperCase()))
                .durationTicks(getInt(j, "durationTicks", 20))
                .cooldownTicks(getInt(j, "cooldownTicks", 0))
                .radius(getFloat(j, "radius", 8f))
                .loop(getBool(j, "loop", false))
                .followEntity(getBool(j, "followEntity", false));
        if (j.has("particlePreset")) b.particlePreset(getStr(j, "particlePreset", null));
        if (j.has("screenPreset")) b.screenPreset(getStr(j, "screenPreset", null));
        if (j.has("cameraPreset")) b.cameraPreset(getStr(j, "cameraPreset", null));
        if (j.has("shaderPreset")) b.shaderPreset(getStr(j, "shaderPreset", null));
        if (j.has("tags") && j.get("tags").isJsonArray()) {
            j.getAsJsonArray("tags").forEach(t -> b.addTag(t.getAsString()));
        }
        VFXRegistry.register(b.build());
        Duality.LOGGER.debug("ContentLoader: loaded vfx {}", id);
    }

    // ===== COMBAT FEEL =====

    private static void loadCombatFeel(String src, String id, JsonObject j) {
        CombatFeelProfile.Builder b = CombatFeelProfile.builder()
                .id(new ResourceLocation(id))
                .category(CombatFeelCategory.valueOf(getStr(j, "category", "HIT_SPARK").toUpperCase()))
                .priority(CombatFeelPriority.valueOf(getStr(j, "priority", "NORMAL").toUpperCase()))
                .durationTicks(getInt(j, "durationTicks", 6))
                .cooldownTicks(getInt(j, "cooldownTicks", 0))
                .strength(getFloat(j, "strength", 1.0f))
                .radius((double) getFloat(j, "radius", 2.0f))
                .followEntity(getBool(j, "followEntity", false));
        if (j.has("preset")) b.preset(getStr(j, "preset", null));
        if (j.has("tags") && j.get("tags").isJsonArray()) {
            j.getAsJsonArray("tags").forEach(t -> b.addTag(t.getAsString()));
        }
        CombatFeelRegistry.register(b.build());
        Duality.LOGGER.debug("ContentLoader: loaded combatFeel {}", id);
    }

    // ===== UI =====

    private static void loadUI(String src, String id, JsonObject j) {
        UIProfile.Builder b = UIProfile.builder()
                .id(new ResourceLocation(id))
                .category(UICategory.valueOf(getStr(j, "category", "HUD").toUpperCase()))
                .priority(UIPriority.valueOf(getStr(j, "priority", "NORMAL").toUpperCase()))
                .durationTicks(getInt(j, "durationTicks", 60))
                .anchor(getStr(j, "anchor", "top_center"))
                .layer(getInt(j, "layer", 0))
                .persistent(getBool(j, "persistent", false))
                .fullscreen(getBool(j, "fullscreen", false));
        if (j.has("tags") && j.get("tags").isJsonArray()) {
            j.getAsJsonArray("tags").forEach(t -> b.addTag(t.getAsString()));
        }
        UIRegistry.register(b.build());
        Duality.LOGGER.debug("ContentLoader: loaded ui {}", id);
    }

    // ===== CODEX =====

    private static void loadCodex(String src, String id, JsonObject j) {
        com.ember.duality.codex.CodexRegistry.Definition.Builder b =
                com.ember.duality.codex.CodexRegistry.Definition.builder()
                        .entryId(id)
                        .titleKey(getStr(j, "titleKey", id + ".title"))
                        .descriptionKey(getStr(j, "descriptionKey", id + ".desc"))
                        .priority(getInt(j, "priority", 0))
                        .isHidden(getBool(j, "isHidden", false));
        String catStr = getStr(j, "category", "CHRONICLE").toUpperCase();
        b.category(switch (catStr) {
            case "BESTIARY" -> com.ember.duality.codex.CodexCategory.BESTIARY;
            case "BOSSES" -> com.ember.duality.codex.CodexCategory.BOSSES;
            case "WORLD" -> com.ember.duality.codex.CodexCategory.WORLD;
            case "THE_RELIC" -> com.ember.duality.codex.CodexCategory.THE_RELIC;
            case "BALANCE" -> com.ember.duality.codex.CodexCategory.BALANCE;
            case "SECRETS" -> com.ember.duality.codex.CodexCategory.SECRETS;
            default -> com.ember.duality.codex.CodexCategory.CHRONICLE;
        });
        com.ember.duality.codex.CodexRegistry.register(b.build());
        Duality.LOGGER.debug("ContentLoader: loaded codex {}", id);
    }

    // ===== ELITES =====

    private static void loadElite(String src, String id, JsonObject j) {
        EliteProfile.AiModifiers ai = new EliteProfile.AiModifiers(
                getStr(j, "aggression", "normal"),
                getStr(j, "combatRole", "bruiser"),
                getStr(j, "preferredDistance", "melee"),
                getStr(j, "movementStyle", "default"));

        EliteProfile.VfxRefs vfx = new EliteProfile.VfxRefs(
                getStr(j, "vfxSpawn", ""), getStr(j, "vfxAbility", ""), getStr(j, "vfxDeath", ""));
        EliteProfile.SoundRefs sfx = new EliteProfile.SoundRefs(
                getStr(j, "soundSpawn", ""), getStr(j, "soundAttack", ""),
                getStr(j, "soundAbility", ""), getStr(j, "soundDeath", ""), getStr(j, "soundAmbient", ""));
        EliteProfile.UiHints ui = new EliteProfile.UiHints(
                getStr(j, "indicatorColor", "#888888"), getBool(j, "showMiniBossBar", false));

        EliteProfile.Builder b = EliteProfile.builder()
                .eliteId(new ResourceLocation(id))
                .displayName(getStr(j, "displayName", "Unknown Elite"))
                .title(getStr(j, "title", ""))
                .rarity(getStr(j, "rarity", "rare"))
                .threatTier(ThreatTier.valueOf(getStr(j, "threatTier", "RARE").toUpperCase()))
                .targetMobType(getStr(j, "targetMobType", "minecraft:zombie"))
                .aiModifiers(ai).vfxRefs(vfx).soundRefs(sfx).uiHints(ui);

        if (j.has("codexEntryId")) b.codexEntryId(getStr(j, "codexEntryId", ""));

        if (j.has("tags") && j.get("tags").isJsonArray())
            j.getAsJsonArray("tags").forEach(t -> b.addTag(t.getAsString()));

        if (j.has("lootTags") && j.get("lootTags").isJsonArray())
            j.getAsJsonArray("lootTags").forEach(t -> b.addLootTag(t.getAsString()));

        if (j.has("statModifiers") && j.get("statModifiers").isJsonArray())
            j.getAsJsonArray("statModifiers").forEach(e -> {
                if (e.isJsonObject()) {
                    JsonObject mod = e.getAsJsonObject();
                    b.addStatModifier(
                            getStr(mod, "attribute", ""),
                            getStr(mod, "operation", "multiply"),
                            getFloat(mod, "value", 1.0f));
                }
            });

        if (j.has("abilities") && j.get("abilities").isJsonArray())
            j.getAsJsonArray("abilities").forEach(e -> {
                if (e.isJsonObject()) {
                    JsonObject ab = e.getAsJsonObject();
                    b.addAbility(
                            getStr(ab, "id", ""),
                            getInt(ab, "cooldownTicks", 100),
                            (double) getFloat(ab, "magnitude", 1.0f));
                }
            });

        b.putConfig("source", src);
        EliteProfile built = b.build();
        EliteRegistry.register(built);

        // Register entity type mapping so spawn hook can find this profile
        ResourceLocation mobTypeRl = new ResourceLocation(getStr(j, "targetMobType", "minecraft:zombie"));
        EntityType<?> entityType = ForgeRegistries.ENTITY_TYPES.getValue(mobTypeRl);
        if (entityType != null) {
            EliteRegistry.register(built, entityType);
        }

        Duality.LOGGER.debug("ContentLoader: loaded elite {}", id);
    }

    // ===== WORLD EVENTS =====

    private static void loadWorldEvent(String src, String id, JsonObject j) {
        WorldEventProfile.WaveConfig waves = new WorldEventProfile.WaveConfig(
                getStr(j, "waveMobType", ""),
                getInt(j, "waveMobCount", 0),
                getInt(j, "waveIntervalTicks", 0),
                getInt(j, "waveCount", 0));
        WorldEventProfile.VfxRefs vfx = new WorldEventProfile.VfxRefs(
                getStr(j, "vfxStart", ""), getStr(j, "vfxActive", ""), getStr(j, "vfxEnd", ""));
        WorldEventProfile.SoundRefs sfx = new WorldEventProfile.SoundRefs(
                getStr(j, "soundStart", ""), getStr(j, "soundActive", ""), getStr(j, "soundEnd", ""));
        WorldEventProfile.UiHints ui = new WorldEventProfile.UiHints(
                getStr(j, "bannerText", ""), getStr(j, "indicatorColor", "#FFFFFF"));

        WorldEventProfile.Builder b = WorldEventProfile.builder()
                .eventId(new ResourceLocation(id))
                .displayName(getStr(j, "displayName", "Unknown Event"))
                .eventType(getStr(j, "eventType", "environmental"))
                .durationTicks(getInt(j, "durationTicks", 6000))
                .threatTier(ThreatTier.valueOf(getStr(j, "threatTier", "EPIC").toUpperCase()))
                .waveConfig(waves).vfxRefs(vfx).soundRefs(sfx).uiHints(ui)
                .triggerType(getStr(j, "triggerType", "reactive"))
                .triggerChance(j.has("triggerChance") ? j.get("triggerChance").getAsDouble() : 0.0)
                .triggerIntervalTicks(getInt(j, "triggerIntervalTicks", 0))
                .radius(j.has("radius") ? j.get("radius").getAsDouble() : 0.0)
                .centerStrategy(getStr(j, "centerStrategy", "player_random"));

        if (j.has("codexEntryId")) b.codexEntryId(getStr(j, "codexEntryId", ""));
        if (j.has("tags") && j.get("tags").isJsonArray())
            j.getAsJsonArray("tags").forEach(t -> b.addTag(t.getAsString()));
        if (j.has("lootTags") && j.get("lootTags").isJsonArray())
            j.getAsJsonArray("lootTags").forEach(t -> b.addLootTag(t.getAsString()));

        b.putConfig("source", src);
        WorldEventRegistry.register(b.build());
        Duality.LOGGER.debug("ContentLoader: loaded world event {}", id);
    }

    // ===== JSON HELPERS =====

    private static String getStr(JsonObject j, String key, String def) {
        return j.has(key) && !j.get(key).isJsonNull() ? j.get(key).getAsString() : def;
    }

    private static int getInt(JsonObject j, String key, int def) {
        return j.has(key) && !j.get(key).isJsonNull() ? j.get(key).getAsInt() : def;
    }

    private static float getFloat(JsonObject j, String key, float def) {
        return j.has(key) && !j.get(key).isJsonNull() ? j.get(key).getAsFloat() : def;
    }

    private static boolean getBool(JsonObject j, String key, boolean def) {
        return j.has(key) && !j.get(key).isJsonNull() ? j.get(key).getAsBoolean() : def;
    }
}
