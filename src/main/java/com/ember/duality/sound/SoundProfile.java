package com.ember.duality.sound;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Immutable static definition of a sound event.
 *
 * A SoundProfile defines HOW a sound should play — its volume,
 * pitch, category, priority, cooldown, looping behavior, fade
 * curve, spatial radius, and interruptibility.
 *
 * It does NOT contain a direct reference to an audio file.
 * Sound assets are resolved later via ResourceLocation + category.
 * This decouples sound DESIGN from sound ASSETS.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 11_SOUND_DESIGN.md §2-6 — Mixing, Music, Voice, Combat, Balance
 */
public class SoundProfile {

    private final ResourceLocation id;
    private final SoundCategory category;
    private final SoundPriority priority;
    private final int cooldownTicks;
    private final float volume;
    private final float pitch;
    private final boolean loop;
    private final int fadeInTicks;
    private final int fadeOutTicks;
    private final double radius;
    private final boolean interruptible;
    private final Set<String> tags;
    private final Map<String, Object> config;

    private SoundProfile(Builder builder) {
        this.id = builder.id;
        this.category = builder.category;
        this.priority = builder.priority;
        this.cooldownTicks = builder.cooldownTicks;
        this.volume = builder.volume;
        this.pitch = builder.pitch;
        this.loop = builder.loop;
        this.fadeInTicks = builder.fadeInTicks;
        this.fadeOutTicks = builder.fadeOutTicks;
        this.radius = builder.radius;
        this.interruptible = builder.interruptible;
        this.tags = Collections.unmodifiableSet(new HashSet<>(builder.tags));
        this.config = Collections.unmodifiableMap(new HashMap<>(builder.config));
    }

    public ResourceLocation getId() { return id; }
    public SoundCategory getCategory() { return category; }
    public SoundPriority getPriority() { return priority; }
    public int getCooldownTicks() { return cooldownTicks; }
    public float getVolume() { return volume; }
    public float getPitch() { return pitch; }
    public boolean isLoop() { return loop; }
    public int getFadeInTicks() { return fadeInTicks; }
    public int getFadeOutTicks() { return fadeOutTicks; }
    public double getRadius() { return radius; }
    public boolean isInterruptible() { return interruptible; }
    public Set<String> getTags() { return tags; }

    public boolean hasTag(String tag) { return tags.contains(tag); }

    @SuppressWarnings("unchecked")
    public <T> T getConfig(String key, Class<T> type) {
        Object v = config.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    // ===== PRESET FACTORIES =====

    public static SoundProfile music(ResourceLocation id, float volume) {
        return builder().id(id).category(SoundCategory.MUSIC).priority(SoundPriority.LOW)
                .volume(volume).loop(true).fadeInTicks(40).fadeOutTicks(60)
                .cooldownTicks(0).interruptible(true).build();
    }

    public static SoundProfile voice(ResourceLocation id) {
        return builder().id(id).category(SoundCategory.VOICE).priority(SoundPriority.CRITICAL)
                .volume(0.9f).pitch(1.0f).loop(false).fadeInTicks(5).fadeOutTicks(10)
                .cooldownTicks(20).interruptible(false).addTag("voice").build();
    }

    public static SoundProfile combat(ResourceLocation id, float volume) {
        return builder().id(id).category(SoundCategory.COMBAT).priority(SoundPriority.NORMAL)
                .volume(volume).loop(false).cooldownTicks(5).radius(24.0).build();
    }

    public static SoundProfile ambient(ResourceLocation id, float volume) {
        return builder().id(id).category(SoundCategory.AMBIENT).priority(SoundPriority.LOW)
                .volume(volume).loop(true).fadeInTicks(60).fadeOutTicks(40)
                .cooldownTicks(0).radius(48.0).build();
    }

    public static SoundProfile ui(ResourceLocation id) {
        return builder().id(id).category(SoundCategory.UI).priority(SoundPriority.NORMAL)
                .volume(0.7f).loop(false).cooldownTicks(2).radius(0).build();
    }

    // ===== BUILDER =====

    public static class Builder {
        private ResourceLocation id;
        private SoundCategory category = SoundCategory.AMBIENT;
        private SoundPriority priority = SoundPriority.NORMAL;
        private int cooldownTicks;
        private float volume = 1.0f;
        private float pitch = 1.0f;
        private boolean loop;
        private int fadeInTicks;
        private int fadeOutTicks;
        private double radius = 16.0;
        private boolean interruptible = true;
        private final Set<String> tags = new HashSet<>();
        private final Map<String, Object> config = new HashMap<>();

        public Builder id(ResourceLocation i) { this.id = i; return this; }
        public Builder category(SoundCategory c) { this.category = c; return this; }
        public Builder priority(SoundPriority p) { this.priority = p; return this; }
        public Builder cooldownTicks(int t) { this.cooldownTicks = t; return this; }
        public Builder volume(float v) { this.volume = v; return this; }
        public Builder pitch(float p) { this.pitch = p; return this; }
        public Builder loop(boolean l) { this.loop = l; return this; }
        public Builder fadeInTicks(int t) { this.fadeInTicks = t; return this; }
        public Builder fadeOutTicks(int t) { this.fadeOutTicks = t; return this; }
        public Builder radius(double r) { this.radius = r; return this; }
        public Builder interruptible(boolean i) { this.interruptible = i; return this; }
        public Builder addTag(String t) { this.tags.add(t); return this; }
        public Builder putConfig(String k, Object v) { this.config.put(k, v); return this; }

        public SoundProfile build() {
            if (id == null) throw new IllegalStateException("id is required");
            return new SoundProfile(this);
        }
    }
}
