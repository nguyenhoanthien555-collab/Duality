package com.ember.duality.element.reaction.loader;

import com.ember.duality.element.reaction.ReactionDefinition;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionRegistry;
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
 * Data-driven resource reload listener loading elemental reaction definitions from
 * datapacks under data/&lt;namespace&gt;/duality/reactions/*.json.
 */
public final class ReactionLoader extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogManager.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public ReactionLoader() {
        super(GSON, "duality/reactions");
    }

    @Override
    protected void apply(@Nonnull Map<ResourceLocation, JsonElement> objectMap, @Nonnull ResourceManager resourceManager, @Nonnull ProfilerFiller profiler) {
        long startTime = System.currentTimeMillis();

        int loadedCount = 0;
        int skippedCount = 0;
        int duplicateCount = 0;
        int errorCount = 0;

        Set<ResourceLocation> seenIds = new HashSet<>();
        List<ReactionDefinition> loadedDefinitions = new ArrayList<>();

        for (Map.Entry<ResourceLocation, JsonElement> entry : objectMap.entrySet()) {
            ResourceLocation id = entry.getKey();
            try {
                if (!entry.getValue().isJsonObject()) {
                    skippedCount++;
                    continue;
                }

                JsonObject json = entry.getValue().getAsJsonObject();
                ResourceLocation primary = new ResourceLocation(GsonHelper.getAsString(json, "primaryElement"));
                ResourceLocation secondary = new ResourceLocation(GsonHelper.getAsString(json, "secondaryElement"));
                int priority = GsonHelper.getAsInt(json, "priority", 100);
                int cooldownTicks = GsonHelper.getAsInt(json, "cooldownTicks", 0);
                boolean allowReverseOrder = GsonHelper.getAsBoolean(json, "allowReverseOrder", true);
                boolean removePrimary = GsonHelper.getAsBoolean(json, "removePrimary", true);
                boolean removeSecondary = GsonHelper.getAsBoolean(json, "removeSecondary", true);
                String executorType = GsonHelper.getAsString(json, "executorType");

                ReactionJsonDefinition jsonDef = new ReactionJsonDefinition.Builder(id)
                        .primaryElement(primary)
                        .secondaryElement(secondary)
                        .priority(priority)
                        .cooldownTicks(cooldownTicks)
                        .allowReverseOrder(allowReverseOrder)
                        .removePrimary(removePrimary)
                        .removeSecondary(removeSecondary)
                        .executorType(executorType)
                        .build();

                ReactionValidator.ValidationResult validation = ReactionValidator.validate(jsonDef, seenIds);
                if (!validation.valid()) {
                    errorCount++;
                    for (String err : validation.errors()) {
                        LOGGER.warn("Skipping invalid reaction definition {}: {}", id, err);
                    }
                    continue;
                }

                ReactionExecutor executor = ReactionExecutorFactory.create(executorType);
                if (executor == null) {
                    errorCount++;
                    LOGGER.warn("Skipping reaction {}: failed to create executor of type '{}'", id, executorType);
                    continue;
                }

                ReactionDefinition def = new ReactionDefinition.Builder(id)
                        .pair(primary, secondary)
                        .priority(priority)
                        .cooldown(cooldownTicks)
                        .allowReverseOrder(allowReverseOrder)
                        .consumption(removePrimary, removeSecondary)
                        .executor(executor)
                        .build();

                seenIds.add(id);
                loadedDefinitions.add(def);
                loadedCount++;

            } catch (Exception e) {
                errorCount++;
                LOGGER.error("Failed to parse reaction definition JSON from resource {}", id, e);
            }
        }

        // Atomically reload ReactionRegistry
        ReactionRegistry.reload(loadedDefinitions);

        long duration = System.currentTimeMillis() - startTime;
        ReactionLoadReport report = new ReactionLoadReport(loadedCount, skippedCount, duplicateCount, errorCount, duration);
        report.printReport();
    }
}
