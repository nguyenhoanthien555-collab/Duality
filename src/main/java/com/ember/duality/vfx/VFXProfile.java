package com.ember.duality.vfx;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Immutable static definition of a visual effect.
 *
 * A VFXProfile defines WHAT an effect looks like — its category,
 * duration, radius, preset hints, looping behavior, and priority.
 * It does NOT contain rendering code. It contains CONFIGURATION
 * that client-side renderers interpret.
 *
 * Preset fields (particlePreset, screenPreset, etc.) are hints —
 * string identifiers that client renderers map to actual Minecraft
 * particle types, shader programs, or camera animation curves.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 12_VFX_GUIDELINES.md §2-4 — Visual Languages, Threat Visuals, Screen Effects
 */
public class VFXProfile {

    private final ResourceLocation id;
    private final VFXCategory category;
    private final VFXPriority priority;
    private final int durationTicks;
    private final int cooldownTicks;
    private final double radius;
    private final boolean followEntity;
    private final boolean loop;
    private final boolean persistent;
    private final String particlePreset;
    private final String screenPreset;
    private final String cameraPreset;
    private final String lightPreset;
    private final String shaderPreset;
    private final Set<String> tags;
    private final Map<String, Object> config;

    private VFXProfile(Builder builder) {
        this.id = builder.id;
        this.category = builder.category;
        this.priority = builder.priority;
        this.durationTicks = builder.durationTicks;
        this.cooldownTicks = builder.cooldownTicks;
        this.radius = builder.radius;
        this.followEntity = builder.followEntity;
        this.loop = builder.loop;
        this.persistent = builder.persistent;
        this.particlePreset = builder.particlePreset;
        this.screenPreset = builder.screenPreset;
        this.cameraPreset = builder.cameraPreset;
        this.lightPreset = builder.lightPreset;
        this.shaderPreset = builder.shaderPreset;
        this.tags = Collections.unmodifiableSet(new HashSet<>(builder.tags));
        this.config = Collections.unmodifiableMap(new HashMap<>(builder.config));
    }

    public ResourceLocation getId() { return id; }
    public VFXCategory getCategory() { return category; }
    public VFXPriority getPriority() { return priority; }
    public int getDurationTicks() { return durationTicks; }
    public int getCooldownTicks() { return cooldownTicks; }
    public double getRadius() { return radius; }
    public boolean isFollowEntity() { return followEntity; }
    public boolean isLoop() { return loop; }
    public boolean isPersistent() { return persistent; }
    public String getParticlePreset() { return particlePreset; }
    public String getScreenPreset() { return screenPreset; }
    public String getCameraPreset() { return cameraPreset; }
    public String getLightPreset() { return lightPreset; }
    public String getShaderPreset() { return shaderPreset; }
    public Set<String> getTags() { return tags; }

    public boolean hasTag(String tag) { return tags.contains(tag); }

    @SuppressWarnings("unchecked")
    public <T> T getConfig(String key, Class<T> type) {
        Object v = config.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    // ===== PRESET FACTORIES =====

    public static VFXProfile particle(ResourceLocation id, String preset, double radius) {
        return builder().id(id).category(VFXCategory.PARTICLE).priority(VFXPriority.NORMAL)
                .particlePreset(preset).radius(radius).durationTicks(20).build();
    }

    public static VFXProfile screen(ResourceLocation id, String preset, int durationTicks) {
        return builder().id(id).category(VFXCategory.SCREEN).priority(VFXPriority.HIGH)
                .screenPreset(preset).durationTicks(durationTicks).build();
    }

    public static VFXProfile camera(ResourceLocation id, String preset, int durationTicks) {
        return builder().id(id).category(VFXCategory.CAMERA).priority(VFXPriority.HIGH)
                .cameraPreset(preset).durationTicks(durationTicks).build();
    }

    public static VFXProfile aura(ResourceLocation id, String particlePreset, double radius) {
        return builder().id(id).category(VFXCategory.AURA).priority(VFXPriority.NORMAL)
                .particlePreset(particlePreset).radius(radius).loop(true).followEntity(true).build();
    }

    public static VFXProfile world(ResourceLocation id, String particlePreset, double radius) {
        return builder().id(id).category(VFXCategory.WORLD).priority(VFXPriority.LOW)
                .particlePreset(particlePreset).radius(radius).loop(true).durationTicks(200).build();
    }

    // ===== BUILDER =====

    public static class Builder {
        private ResourceLocation id;
        private VFXCategory category = VFXCategory.PARTICLE;
        private VFXPriority priority = VFXPriority.NORMAL;
        private int durationTicks = 20;
        private int cooldownTicks;
        private double radius = 8.0;
        private boolean followEntity;
        private boolean loop;
        private boolean persistent;
        private String particlePreset;
        private String screenPreset;
        private String cameraPreset;
        private String lightPreset;
        private String shaderPreset;
        private final Set<String> tags = new HashSet<>();
        private final Map<String, Object> config = new HashMap<>();

        public Builder id(ResourceLocation i) { this.id = i; return this; }
        public Builder category(VFXCategory c) { this.category = c; return this; }
        public Builder priority(VFXPriority p) { this.priority = p; return this; }
        public Builder durationTicks(int t) { this.durationTicks = t; return this; }
        public Builder cooldownTicks(int t) { this.cooldownTicks = t; return this; }
        public Builder radius(double r) { this.radius = r; return this; }
        public Builder followEntity(boolean f) { this.followEntity = f; return this; }
        public Builder loop(boolean l) { this.loop = l; return this; }
        public Builder persistent(boolean p) { this.persistent = p; return this; }
        public Builder particlePreset(String p) { this.particlePreset = p; return this; }
        public Builder screenPreset(String p) { this.screenPreset = p; return this; }
        public Builder cameraPreset(String p) { this.cameraPreset = p; return this; }
        public Builder lightPreset(String p) { this.lightPreset = p; return this; }
        public Builder shaderPreset(String p) { this.shaderPreset = p; return this; }
        public Builder addTag(String t) { this.tags.add(t); return this; }
        public Builder putConfig(String k, Object v) { this.config.put(k, v); return this; }

        public VFXProfile build() {
            if (id == null) throw new IllegalStateException("id is required");
            return new VFXProfile(this);
        }
    }
}
