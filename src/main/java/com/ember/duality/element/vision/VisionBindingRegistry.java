package com.ember.duality.element.vision;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry holding Vision-to-Skill slot bindings loaded from datapacks or default fallbacks.
 */
public final class VisionBindingRegistry {

    private static final Map<ResourceLocation, VisionSkillBinding> REGISTRY = new ConcurrentHashMap<>();

    private VisionBindingRegistry() {}

    public static void register(@Nonnull VisionSkillBinding binding) {
        Objects.requireNonNull(binding, "Binding cannot be null");
        REGISTRY.put(binding.visionId(), binding);
        Duality.LOGGER.debug("Registered Vision Skill Binding: {}", binding.visionId());
    }

    @Nullable
    public static VisionSkillBinding lookup(@Nonnull ResourceLocation visionId) {
        return REGISTRY.get(visionId);
    }

    @Nonnull
    public static Collection<VisionSkillBinding> getAll() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    public static void clear() {
        REGISTRY.clear();
    }
}
