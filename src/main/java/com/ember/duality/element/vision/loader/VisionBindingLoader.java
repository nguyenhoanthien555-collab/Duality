package com.ember.duality.element.vision.loader;

import com.ember.duality.Duality;
import com.ember.duality.element.vision.VisionBindingRegistry;
import com.ember.duality.element.vision.VisionSkillBinding;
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
import java.util.HashMap;
import java.util.Map;

/**
 * @deprecated Legacy Vision Binding datapack reload listener — retired in favor of Element Charms.
 * Retained as a harmless stub so references to {@link VisionBindingRegistry} keep compiling; no longer
 * registers an {@link AddReloadListenerEvent} listener at startup.
 */
@Deprecated
public final class VisionBindingLoader extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    public static final VisionBindingLoader INSTANCE = new VisionBindingLoader();

    private VisionBindingLoader() {
        super(GSON, "duality/vision_bindings");
    }

    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        // Intentionally disabled: Vision bindings were replaced by Element Charms.
    }

    @Override
    protected void apply(@Nonnull Map<ResourceLocation, JsonElement> objectMap, @Nonnull ResourceManager resourceManager, @Nonnull ProfilerFiller profiler) {
        Duality.LOGGER.info("Loading Vision Skill Bindings from datapacks...");
        VisionBindingRegistry.clear();

        objectMap.forEach((fileId, json) -> {
            try {
                VisionBindingJson dto = GSON.fromJson(json, VisionBindingJson.class);
                if (!VisionBindingValidator.validate(dto, fileId)) return;

                ResourceLocation visionId = new ResourceLocation(dto.visionId());
                ResourceLocation elementId = new ResourceLocation(dto.elementId());
                Map<Integer, ResourceLocation> slots = new HashMap<>();

                if (dto.slots() != null) {
                    dto.slots().forEach((slotStr, skillIdStr) -> {
                        try {
                            int slot = Integer.parseInt(slotStr);
                            slots.put(slot, new ResourceLocation(skillIdStr));
                        } catch (Exception e) {
                            Duality.LOGGER.warn("Invalid slot key '{}' in Vision Binding JSON {}", slotStr, fileId);
                        }
                    });
                }

                VisionSkillBinding binding = new VisionSkillBinding(visionId, elementId, slots);
                VisionBindingRegistry.register(binding);
            } catch (Exception e) {
                Duality.LOGGER.error("Failed to parse Vision Binding JSON '{}': {}", fileId, e.getMessage(), e);
            }
        });

        Duality.LOGGER.info("Loaded {} Vision Skill Bindings.", VisionBindingRegistry.getAll().size());
    }
}
