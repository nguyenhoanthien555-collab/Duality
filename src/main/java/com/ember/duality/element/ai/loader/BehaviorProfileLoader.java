package com.ember.duality.element.ai.loader;

import com.ember.duality.element.ai.behavior.BuiltInBehaviorProfiles;
import com.ember.duality.element.ai.behavior.ElementBehaviorProfile;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.Map;

/**
 * Data-driven JSON loader parsing AI behavior profiles from `data/duality/duality/ai_profiles/`.
 */
public final class BehaviorProfileLoader extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogManager.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public BehaviorProfileLoader() {
        super(GSON, "duality/ai_profiles");
    }

    @Override
    protected void apply(@Nonnull Map<ResourceLocation, JsonElement> objects, @Nonnull ResourceManager resourceManager, @Nonnull ProfilerFiller profiler) {
        LOGGER.info("Loading data-driven AI behavior profiles from datapacks...");
        int count = 0;

        for (Map.Entry<ResourceLocation, JsonElement> entry : objects.entrySet()) {
            ResourceLocation id = entry.getKey();
            try {
                BehaviorProfileJson dto = GSON.fromJson(entry.getValue(), BehaviorProfileJson.class);
                if (BehaviorProfileValidator.validate(id, dto)) {
                    ElementBehaviorProfile profile = dto.toProfile(id);
                    count++;
                }
            } catch (Exception e) {
                LOGGER.error("Failed to parse AI behavior profile JSON for {}", id, e);
            }
        }

        LOGGER.info("Successfully loaded {} data-driven AI behavior profiles", count);
    }
}
