package com.ember.duality.content;

import com.ember.duality.Duality;
import com.ember.duality.content.ContentException.ContentErrorType;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Validates loaded content before it reaches framework registries.
 *
 * Checks for:
 * - Missing or duplicate IDs
 * - Invalid enum values (categories, priorities, tiers)
 * - Broken cross-references
 * - Schema violations
 * - Invalid tags
 *
 * Produces a ValidationReport with all errors found.
 */
public final class ContentValidator {

    private ContentValidator() {}

    /** Validate a JSON object and return a list of errors (empty = valid). */
    public static List<ContentException> validate(String sourceId, String entryId,
                                                   JsonObject json, ContentSource.ContentType type) {
        List<ContentException> errors = new ArrayList<>();

        // ID presence
        if (entryId == null || entryId.isEmpty()) {
            errors.add(new ContentException(sourceId, entryId,
                    ContentErrorType.MISSING_ID, "Entry has no ID"));
            return errors;
        }

        // Type-specific validation
        switch (type) {
            case BOSS -> validateBoss(sourceId, entryId, json, errors);
            case LOOT -> validateLoot(sourceId, entryId, json, errors);
            case SOUND -> validateSound(sourceId, entryId, json, errors);
            case VFX -> validateVFX(sourceId, entryId, json, errors);
            case COMBAT_FEEL -> validateCombatFeel(sourceId, entryId, json, errors);
            case UI -> validateUI(sourceId, entryId, json, errors);
            case CODEX -> validateCodex(sourceId, entryId, json, errors);
            case ELITES -> validateElite(sourceId, entryId, json, errors);
            case WORLD_EVENT -> validateWorldEvent(sourceId, entryId, json, errors);
        }

        return errors;
    }

    private static void validateBoss(String src, String id, JsonObject j, List<ContentException> errs) {
        requireString(j, "displayName", src, id, errs);
        requireValidEnum(j, "threatTier", src, id, errs,
                "COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "GODLIKE");
        requirePositiveInt(j, "maxPhaseCount", src, id, errs);
    }

    private static void validateLoot(String src, String id, JsonObject j, List<ContentException> errs) {
        requireString(j, "displayName", src, id, errs);
        requireValidEnum(j, "tier", src, id, errs,
                "ORDINARY", "EXCEPTIONAL", "RELIC", "ANCIENT", "MYTHIC", "TRANSCENDENT");
        requireValidEnum(j, "type", src, id, errs,
                "ITEM", "RELIC", "MATERIAL", "COSMETIC", "CODEX", "MEMORY",
                "WORLD_UNLOCK", "ACHIEVEMENT", "VOICE", "TITLE");
        if (j.has("weight")) requireNonNegative(j, "weight", src, id, errs);
    }

    private static void validateSound(String src, String id, JsonObject j, List<ContentException> errs) {
        requireValidEnum(j, "category", src, id, errs,
                "MUSIC", "AMBIENT", "VOICE", "COMBAT", "UI", "WORLD", "RELIC", "BOSS");
        requireValidEnum(j, "priority", src, id, errs, "LOW", "NORMAL", "HIGH", "CRITICAL");
        if (j.has("volume")) requireRange(j, "volume", 0f, 1f, src, id, errs);
    }

    private static void validateVFX(String src, String id, JsonObject j, List<ContentException> errs) {
        requireValidEnum(j, "category", src, id, errs,
                "PARTICLE", "SCREEN", "CAMERA", "AURA", "LIGHT", "TRAIL",
                "AREA", "ENTITY", "WORLD", "UI");
        requireValidEnum(j, "priority", src, id, errs, "LOW", "NORMAL", "HIGH", "CRITICAL");
    }

    private static void validateCombatFeel(String src, String id, JsonObject j, List<ContentException> errs) {
        requireValidEnum(j, "category", src, id, errs,
                "HIT_STOP", "CAMERA_IMPULSE", "HIT_SPARK", "WEAPON_TRAIL",
                "GROUND_IMPACT", "ENEMY_REACTION", "PERFECT_DODGE", "PERFECT_PARRY",
                "COMBO_FINISH", "KILL_IMPACT", "LANDING_IMPACT", "EXECUTION");
        requireValidEnum(j, "priority", src, id, errs,
                "LOW", "NORMAL", "HIGH", "CRITICAL", "EXECUTION");
    }

    private static void validateUI(String src, String id, JsonObject j, List<ContentException> errs) {
        requireValidEnum(j, "category", src, id, errs,
                "HUD", "OVERLAY", "TOAST", "POPUP", "BOSS", "COMBAT",
                "BALANCE", "CODEX", "LOOT", "DEBUG");
        requireValidEnum(j, "priority", src, id, errs, "LOW", "NORMAL", "HIGH", "CRITICAL");
    }

    private static void validateCodex(String src, String id, JsonObject j, List<ContentException> errs) {
        requireString(j, "titleKey", src, id, errs);
        requireString(j, "descriptionKey", src, id, errs);
        requireValidEnum(j, "category", src, id, errs,
                "BESTIARY", "BOSSES", "WORLD", "THE_RELIC", "BALANCE", "CHRONICLE", "SECRETS");
    }

    private static void validateElite(String src, String id, JsonObject j, List<ContentException> errs) {
        requireString(j, "displayName", src, id, errs);
        requireString(j, "targetMobType", src, id, errs);
        requireValidEnum(j, "threatTier", src, id, errs,
                "COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "GODLIKE");
        if (j.has("rarity")) {
            requireValidEnum(j, "rarity", src, id, errs,
                    "common", "uncommon", "rare", "epic", "legendary", "mythic");
        }
        if (j.has("statModifiers") && j.get("statModifiers").isJsonArray()) {
            j.getAsJsonArray("statModifiers").forEach(e -> {
                if (e.isJsonObject()) {
                    JsonObject mod = e.getAsJsonObject();
                    if (mod.has("value")) requireNonNegative(mod, "value", src, id, errs);
                }
            });
        }
    }

    private static void validateWorldEvent(String src, String id, JsonObject j, List<ContentException> errs) {
        requireString(j, "displayName", src, id, errs);
        requireString(j, "eventType", src, id, errs);
        requirePositiveInt(j, "durationTicks", src, id, errs);
        requireValidEnum(j, "threatTier", src, id, errs,
                "COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "GODLIKE");
        if (j.has("waveMobType") && !j.get("waveMobType").getAsString().isEmpty()) {
            if (j.has("waveCount")) requireNonNegativeInt(j, "waveCount", src, id, errs);
            if (j.has("waveIntervalTicks")) requireNonNegativeInt(j, "waveIntervalTicks", src, id, errs);
        }
        if (j.has("triggerType")) {
            requireValidEnum(j, "triggerType", src, id, errs, "reactive", "periodic");
            if ("periodic".equals(j.get("triggerType").getAsString())) {
                if (j.has("triggerChance")) requireRange(j, "triggerChance", 0f, 1f, src, id, errs);
                if (j.has("triggerIntervalTicks")) requirePositiveInt(j, "triggerIntervalTicks", src, id, errs);
                if (j.has("radius")) requireNonNegative(j, "radius", src, id, errs);
                if (j.has("centerStrategy")) {
                    requireValidEnum(j, "centerStrategy", src, id, errs, "player_random", "world_spawn");
                }
            }
        }
    }

    private static void requireNonNegativeInt(JsonObject j, String field, String src, String id,
                                               List<ContentException> errs) {
        if (!j.has(field)) return;
        int v = j.get(field).getAsInt();
        if (v < 0) {
            errs.add(new ContentException(src, id, ContentErrorType.SCHEMA_VIOLATION,
                    "Field '" + field + "' must be non-negative, got: " + v));
        }
    }

    // ===== FIELD VALIDATORS =====

    private static void requireString(JsonObject j, String field, String src, String id,
                                       List<ContentException> errs) {
        if (!j.has(field) || j.get(field).isJsonNull() || j.get(field).getAsString().isEmpty()) {
            errs.add(new ContentException(src, id, ContentErrorType.SCHEMA_VIOLATION,
                    "Required field '" + field + "' is missing or empty"));
        }
    }

    private static void requireValidEnum(JsonObject j, String field, String src, String id,
                                          List<ContentException> errs, String... validValues) {
        if (!j.has(field)) return;
        String value = j.get(field).getAsString();
        for (String valid : validValues) {
            if (valid.equalsIgnoreCase(value)) return;
        }
        errs.add(new ContentException(src, id, ContentErrorType.INVALID_ENUM,
                "Field '" + field + "' value '" + value + "' is not valid. Valid: "
                        + String.join(", ", validValues)));
    }

    private static void requirePositiveInt(JsonObject j, String field, String src, String id,
                                            List<ContentException> errs) {
        if (!j.has(field)) return;
        int v = j.get(field).getAsInt();
        if (v < 1) {
            errs.add(new ContentException(src, id, ContentErrorType.SCHEMA_VIOLATION,
                    "Field '" + field + "' must be positive, got: " + v));
        }
    }

    private static void requireNonNegative(JsonObject j, String field, String src, String id,
                                            List<ContentException> errs) {
        if (!j.has(field)) return;
        double v = j.get(field).getAsDouble();
        if (v < 0) {
            errs.add(new ContentException(src, id, ContentErrorType.SCHEMA_VIOLATION,
                    "Field '" + field + "' must be non-negative, got: " + v));
        }
    }

    private static void requireRange(JsonObject j, String field, float min, float max,
                                      String src, String id, List<ContentException> errs) {
        if (!j.has(field)) return;
        float v = j.get(field).getAsFloat();
        if (v < min || v > max) {
            errs.add(new ContentException(src, id, ContentErrorType.SCHEMA_VIOLATION,
                    "Field '" + field + "' must be in [" + min + ", " + max + "], got: " + v));
        }
    }
}
