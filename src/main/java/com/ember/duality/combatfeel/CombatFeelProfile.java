package com.ember.duality.combatfeel;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Immutable static definition of a combat feel effect.
 *
 * A CombatFeelProfile defines WHAT kind of sensory feedback
 * should occur — its category, strength, duration, and preset
 * hints. It does NOT contain rendering or gameplay code.
 *
 * Preset strings are hints interpreted by client-side renderers:
 * "heavy_hit", "light_slash", "perfect_dodge", "execution_finish".
 *
 * === DESIGN PATTERN ===
 * Mirrors SoundProfile, VFXProfile, UIProfile.
 * Immutable. Builder. Data-driven.
 */
public class CombatFeelProfile {

    private final ResourceLocation id;
    private final CombatFeelCategory category;
    private final CombatFeelPriority priority;
    private final int durationTicks;
    private final int cooldownTicks;
    private final float strength;
    private final double radius;
    private final boolean followEntity;
    private final boolean persistent;
    private final boolean interruptible;
    private final String preset;
    private final Set<String> tags;
    private final Map<String, Object> metadata;

    private CombatFeelProfile(Builder builder) {
        this.id = builder.id;
        this.category = builder.category;
        this.priority = builder.priority;
        this.durationTicks = builder.durationTicks;
        this.cooldownTicks = builder.cooldownTicks;
        this.strength = builder.strength;
        this.radius = builder.radius;
        this.followEntity = builder.followEntity;
        this.persistent = builder.persistent;
        this.interruptible = builder.interruptible;
        this.preset = builder.preset;
        this.tags = Collections.unmodifiableSet(new HashSet<>(builder.tags));
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public ResourceLocation getId() { return id; }
    public CombatFeelCategory getCategory() { return category; }
    public CombatFeelPriority getPriority() { return priority; }
    public int getDurationTicks() { return durationTicks; }
    public int getCooldownTicks() { return cooldownTicks; }
    public float getStrength() { return strength; }
    public double getRadius() { return radius; }
    public boolean isFollowEntity() { return followEntity; }
    public boolean isPersistent() { return persistent; }
    public boolean isInterruptible() { return interruptible; }
    public String getPreset() { return preset; }
    public Set<String> getTags() { return tags; }

    public boolean hasTag(String tag) { return tags.contains(tag); }

    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object v = metadata.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    // ===== PRESET FACTORIES =====

    public static CombatFeelProfile hitStop(ResourceLocation id, float strength, int duration) {
        return builder().id(id).category(CombatFeelCategory.HIT_STOP)
                .priority(CombatFeelPriority.NORMAL).strength(strength)
                .durationTicks(duration).build();
    }

    public static CombatFeelProfile camera(ResourceLocation id, float strength, int duration) {
        return builder().id(id).category(CombatFeelCategory.CAMERA_IMPULSE)
                .priority(CombatFeelPriority.NORMAL).strength(strength)
                .durationTicks(duration).build();
    }

    public static CombatFeelProfile trail(ResourceLocation id, float strength) {
        return builder().id(id).category(CombatFeelCategory.WEAPON_TRAIL)
                .priority(CombatFeelPriority.LOW).strength(strength)
                .durationTicks(6).followEntity(true).build();
    }

    public static CombatFeelProfile spark(ResourceLocation id, float strength) {
        return builder().id(id).category(CombatFeelCategory.HIT_SPARK)
                .priority(CombatFeelPriority.NORMAL).strength(strength)
                .durationTicks(4).radius(1.5).build();
    }

    public static CombatFeelProfile impact(ResourceLocation id, float strength, double radius) {
        return builder().id(id).category(CombatFeelCategory.GROUND_IMPACT)
                .priority(CombatFeelPriority.HIGH).strength(strength)
                .durationTicks(10).radius(radius).build();
    }

    public static CombatFeelProfile execution(ResourceLocation id, float strength, int duration) {
        return builder().id(id).category(CombatFeelCategory.EXECUTION)
                .priority(CombatFeelPriority.EXECUTION).strength(strength)
                .durationTicks(duration).interruptible(false).build();
    }

    // ===== BUILDER =====

    public static class Builder {
        private ResourceLocation id;
        private CombatFeelCategory category = CombatFeelCategory.HIT_SPARK;
        private CombatFeelPriority priority = CombatFeelPriority.NORMAL;
        private int durationTicks = 6;
        private int cooldownTicks;
        private float strength = 1.0f;
        private double radius = 2.0;
        private boolean followEntity;
        private boolean persistent;
        private boolean interruptible = true;
        private String preset;
        private final Set<String> tags = new HashSet<>();
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder id(ResourceLocation i) { this.id = i; return this; }
        public Builder category(CombatFeelCategory c) { this.category = c; return this; }
        public Builder priority(CombatFeelPriority p) { this.priority = p; return this; }
        public Builder durationTicks(int t) { this.durationTicks = t; return this; }
        public Builder cooldownTicks(int t) { this.cooldownTicks = t; return this; }
        public Builder strength(float s) { this.strength = s; return this; }
        public Builder radius(double r) { this.radius = r; return this; }
        public Builder followEntity(boolean f) { this.followEntity = f; return this; }
        public Builder persistent(boolean p) { this.persistent = p; return this; }
        public Builder interruptible(boolean i) { this.interruptible = i; return this; }
        public Builder preset(String p) { this.preset = p; return this; }
        public Builder addTag(String t) { this.tags.add(t); return this; }
        public Builder putMetadata(String k, Object v) { this.metadata.put(k, v); return this; }

        public CombatFeelProfile build() {
            if (id == null) throw new IllegalStateException("id is required");
            return new CombatFeelProfile(this);
        }
    }
}
