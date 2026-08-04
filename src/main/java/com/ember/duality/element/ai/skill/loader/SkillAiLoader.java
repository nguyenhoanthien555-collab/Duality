package com.ember.duality.element.ai.skill.loader;

import com.ember.duality.Duality;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Datapack reload listener parsing Skill AI profiles from `data/namespace/duality/skill_ai`.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class SkillAiLoader extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    public static final SkillAiLoader INSTANCE = new SkillAiLoader();
    private static final Map<ResourceLocation, SkillAiProfile> PROFILES = new ConcurrentHashMap<>();

    private SkillAiLoader() {
        super(GSON, "duality/skill_ai");
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(INSTANCE);
        Duality.LOGGER.info("Registered SkillAiLoader datapack reload listener.");
    }

    @Override
    protected void apply(@Nonnull Map<ResourceLocation, JsonElement> objectMap, @Nonnull ResourceManager resourceManager, @Nonnull ProfilerFiller profiler) {
        Duality.LOGGER.info("Loading datapack Skill AI profiles from data/*/duality/skill_ai/...");
        Map<ResourceLocation, SkillAiProfile> loaded = new HashMap<>();

        objectMap.forEach((fileId, json) -> {
            try {
                SkillAiJson dto = GSON.fromJson(json, SkillAiJson.class);
                if (!SkillAiValidator.validate(dto, fileId)) return;

                ResourceLocation id = new ResourceLocation(dto.id());
                ResourceLocation prefElem = dto.preferredElement() != null ? new ResourceLocation(dto.preferredElement()) : null;

                SkillAiProfile profile = new SkillAiProfile(
                        id,
                        dto.attackWeight() != null ? dto.attackWeight() : 1.0,
                        dto.healWeight() != null ? dto.healWeight() : 1.2,
                        dto.buffWeight() != null ? dto.buffWeight() : 1.0,
                        dto.debuffWeight() != null ? dto.debuffWeight() : 1.0,
                        dto.escapeWeight() != null ? dto.escapeWeight() : 1.5,
                        dto.comboWeight() != null ? dto.comboWeight() : 1.5,
                        dto.ultimateWeight() != null ? dto.ultimateWeight() : 2.0,
                        prefElem,
                        dto.preferredRange() != null ? dto.preferredRange() : 12.0,
                        dto.retreatHp() != null ? dto.retreatHp() : 0.3,
                        dto.aggression() != null ? dto.aggression() : 1.0,
                        dto.randomness() != null ? dto.randomness() : 0.1
                );

                loaded.put(id, profile);
                Duality.LOGGER.debug("Loaded Skill AI profile: {}", id);
            } catch (Exception e) {
                Duality.LOGGER.error("Failed to parse Skill AI JSON profile '{}': {}", fileId, e.getMessage(), e);
            }
        });

        PROFILES.clear();
        PROFILES.putAll(loaded);
        Duality.LOGGER.info("Successfully loaded {} Skill AI profiles from datapacks.", loaded.size());
    }

    @Nonnull
    public static SkillAiProfile getProfile(@Nonnull ResourceLocation id) {
        return PROFILES.getOrDefault(id, SkillAiProfile.DEFAULT);
    }

    @Nonnull
    public static Map<ResourceLocation, SkillAiProfile> getAllProfiles() {
        return Collections.unmodifiableMap(PROFILES);
    }
}
