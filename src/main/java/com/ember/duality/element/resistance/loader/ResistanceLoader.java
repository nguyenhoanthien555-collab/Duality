package com.ember.duality.element.resistance.loader;

import com.ember.duality.element.resistance.ElementPair;
import com.ember.duality.element.resistance.ResistanceManager;
import com.ember.duality.element.resistance.ResistanceProfile;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nonnull;
import java.util.*;

/**
 * Data-driven resource reload listener loading resistance profiles from datapacks
 * under data/&lt;namespace&gt;/duality/resistance/*.json.
 */
public final class ResistanceLoader extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogManager.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public ResistanceLoader() {
        super(GSON, "duality/resistance");
    }

    @Override
    protected void apply(@Nonnull Map<ResourceLocation, JsonElement> objectMap, @Nonnull ResourceManager resourceManager, @Nonnull ProfilerFiller profiler) {
        long startTime = System.currentTimeMillis();

        int loadedCount = 0;
        int skippedCount = 0;
        int duplicateCount = 0;
        int warningCount = 0;
        int errorCount = 0;

        Set<ResourceLocation> seenIds = new HashSet<>();
        Map<ResourceLocation, ResistanceProfile> entityTypeProfiles = new HashMap<>();

        for (Map.Entry<ResourceLocation, JsonElement> entry : objectMap.entrySet()) {
            ResourceLocation id = entry.getKey();
            try {
                if (!entry.getValue().isJsonObject()) {
                    skippedCount++;
                    continue;
                }

                JsonObject json = entry.getValue().getAsJsonObject();
                ResourceLocation entityType = new ResourceLocation(GsonHelper.getAsString(json, "entityType"));

                ResistanceJsonDefinition.Builder builder = new ResistanceJsonDefinition.Builder(id, entityType);

                if (json.has("genericDamageMultiplier")) {
                    builder.genericDamageMultiplier(GsonHelper.getAsFloat(json, "genericDamageMultiplier"));
                }
                if (json.has("reactionMultiplier")) {
                    builder.reactionMultiplier(GsonHelper.getAsFloat(json, "reactionMultiplier"));
                }
                if (json.has("damageOverTimeMultiplier")) {
                    builder.damageOverTimeMultiplier(GsonHelper.getAsFloat(json, "damageOverTimeMultiplier"));
                }
                if (json.has("healingMultiplier")) {
                    builder.healingMultiplier(GsonHelper.getAsFloat(json, "healingMultiplier"));
                }

                if (json.has("elementMultipliers") && json.get("elementMultipliers").isJsonObject()) {
                    JsonObject mults = json.getAsJsonObject("elementMultipliers");
                    for (Map.Entry<String, JsonElement> multEntry : mults.entrySet()) {
                        builder.resistance(new ResourceLocation(multEntry.getKey()), multEntry.getValue().getAsFloat());
                    }
                }

                if (json.has("vulnerabilities") && json.get("vulnerabilities").isJsonObject()) {
                    JsonObject vulns = json.getAsJsonObject("vulnerabilities");
                    for (Map.Entry<String, JsonElement> vulnEntry : vulns.entrySet()) {
                        builder.vulnerability(new ResourceLocation(vulnEntry.getKey()), vulnEntry.getValue().getAsFloat());
                    }
                }

                if (json.has("immunities") && json.get("immunities").isJsonArray()) {
                    for (JsonElement elem : json.getAsJsonArray("immunities")) {
                        builder.immunity(new ResourceLocation(elem.getAsString()));
                    }
                }

                if (json.has("blockedReactions") && json.get("blockedReactions").isJsonArray()) {
                    for (JsonElement elem : json.getAsJsonArray("blockedReactions")) {
                        builder.blockedReaction(new ResourceLocation(elem.getAsString()));
                    }
                }

                if (json.has("blockedPairs") && json.get("blockedPairs").isJsonArray()) {
                    for (JsonElement elem : json.getAsJsonArray("blockedPairs")) {
                        if (elem.isJsonObject()) {
                            JsonObject pairObj = elem.getAsJsonObject();
                            String p = GsonHelper.getAsString(pairObj, "primary");
                            String s = GsonHelper.getAsString(pairObj, "secondary");
                            builder.blockedPair(new ResourceLocation(p), new ResourceLocation(s));
                        }
                    }
                }

                ResistanceJsonDefinition jsonDef = builder.build();

                ResistanceValidator.ValidationResult validation = ResistanceValidator.validate(jsonDef, seenIds);
                warningCount += validation.warnings().size();

                if (!validation.valid()) {
                    errorCount++;
                    for (String err : validation.errors()) {
                        LOGGER.warn("Skipping invalid resistance profile {}: {}", id, err);
                    }
                    continue;
                }

                // Construct immutable ResistanceProfile
                ResistanceProfile.Builder profileBuilder = new ResistanceProfile.Builder()
                        .genericDamageMultiplier(jsonDef.genericDamageMultiplier())
                        .reactionMultiplier(jsonDef.reactionMultiplier())
                        .damageOverTimeMultiplier(jsonDef.damageOverTimeMultiplier())
                        .healingMultiplier(jsonDef.healingMultiplier());

                for (Map.Entry<ResourceLocation, Float> e : jsonDef.elementMultipliers().entrySet()) {
                    profileBuilder.resistance(e.getKey(), e.getValue());
                }
                for (Map.Entry<ResourceLocation, Float> e : jsonDef.vulnerabilities().entrySet()) {
                    profileBuilder.vulnerability(e.getKey(), e.getValue());
                }
                for (ResourceLocation imm : jsonDef.immunities()) {
                    profileBuilder.immunity(imm);
                }
                for (ResourceLocation bl : jsonDef.blockedReactions()) {
                    profileBuilder.blacklistReaction(bl);
                }
                for (ElementPair pair : jsonDef.blockedPairs()) {
                    profileBuilder.blacklistPair(pair.primary(), pair.secondary());
                }

                ResistanceProfile profile = profileBuilder.build();
                entityTypeProfiles.put(entityType, profile);

                seenIds.add(id);
                loadedCount++;

            } catch (Exception e) {
                errorCount++;
                LOGGER.error("Failed to parse resistance profile JSON from resource {}", id, e);
            }
        }

        // Atomically reload ResistanceManager
        ResistanceManager.reload(entityTypeProfiles);

        long duration = System.currentTimeMillis() - startTime;
        ResistanceLoadReport report = new ResistanceLoadReport(loadedCount, skippedCount, duplicateCount, warningCount, errorCount, duration);
        report.printReport();
    }
}
