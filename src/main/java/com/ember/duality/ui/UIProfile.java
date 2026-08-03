package com.ember.duality.ui;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Immutable static definition of a UI element.
 *
 * A UIProfile defines WHAT a UI element looks like — its category,
 * duration, anchor position, fade curves, layering, and whether
 * it's fullscreen or interruptible. It does NOT contain rendering
 * code. It contains CONFIGURATION that client-side widget renderers
 * interpret.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 13_UI_UX.md — UI Elements and Profiles
 * 01_CORE_FRAMEWORK.md §8 — Rendering Separation
 */
public class UIProfile {

    private final ResourceLocation id;
    private final UICategory category;
    private final UIPriority priority;
    private final int durationTicks;
    private final int fadeInTicks;
    private final int fadeOutTicks;
    private final String anchor;
    private final int offsetX;
    private final int offsetY;
    private final int layer;
    private final boolean persistent;
    private final boolean fullscreen;
    private final boolean interruptible;
    private final Set<String> tags;
    private final Map<String, Object> config;

    private UIProfile(Builder builder) {
        this.id = builder.id;
        this.category = builder.category;
        this.priority = builder.priority;
        this.durationTicks = builder.durationTicks;
        this.fadeInTicks = builder.fadeInTicks;
        this.fadeOutTicks = builder.fadeOutTicks;
        this.anchor = builder.anchor;
        this.offsetX = builder.offsetX;
        this.offsetY = builder.offsetY;
        this.layer = builder.layer;
        this.persistent = builder.persistent;
        this.fullscreen = builder.fullscreen;
        this.interruptible = builder.interruptible;
        this.tags = Collections.unmodifiableSet(new HashSet<>(builder.tags));
        this.config = Collections.unmodifiableMap(new HashMap<>(builder.config));
    }

    public ResourceLocation getId() { return id; }
    public UICategory getCategory() { return category; }
    public UIPriority getPriority() { return priority; }
    public int getDurationTicks() { return durationTicks; }
    public int getFadeInTicks() { return fadeInTicks; }
    public int getFadeOutTicks() { return fadeOutTicks; }
    public String getAnchor() { return anchor; }
    public int getOffsetX() { return offsetX; }
    public int getOffsetY() { return offsetY; }
    public int getLayer() { return layer; }
    public boolean isPersistent() { return persistent; }
    public boolean isFullscreen() { return fullscreen; }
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

    public static UIProfile hud(ResourceLocation id, String position) {
        return builder().id(id).category(UICategory.HUD).priority(UIPriority.LOW)
                .anchor(position).persistent(true).layer(0).build();
    }

    public static UIProfile toast(ResourceLocation id, int durationTicks) {
        return builder().id(id).category(UICategory.TOAST).priority(UIPriority.LOW)
                .durationTicks(durationTicks).fadeInTicks(5).fadeOutTicks(15)
                .anchor("top_right").layer(10).build();
    }

    public static UIProfile boss(ResourceLocation id) {
        return builder().id(id).category(UICategory.BOSS).priority(UIPriority.NORMAL)
                .anchor("top_center").persistent(true).layer(5).build();
    }

    public static UIProfile popup(ResourceLocation id, int durationTicks) {
        return builder().id(id).category(UICategory.POPUP).priority(UIPriority.HIGH)
                .durationTicks(durationTicks).anchor("center").layer(20)
                .interruptible(false).build();
    }

    public static UIProfile overlay(ResourceLocation id, int durationTicks) {
        return builder().id(id).category(UICategory.OVERLAY).priority(UIPriority.CRITICAL)
                .durationTicks(durationTicks).fullscreen(true).layer(30)
                .interruptible(false).build();
    }

    // ===== BUILDER =====

    public static class Builder {
        private ResourceLocation id;
        private UICategory category = UICategory.HUD;
        private UIPriority priority = UIPriority.NORMAL;
        private int durationTicks = 60;
        private int fadeInTicks = 5;
        private int fadeOutTicks = 10;
        private String anchor = "top_center";
        private int offsetX;
        private int offsetY;
        private int layer;
        private boolean persistent;
        private boolean fullscreen;
        private boolean interruptible = true;
        private final Set<String> tags = new HashSet<>();
        private final Map<String, Object> config = new HashMap<>();

        public Builder id(ResourceLocation i) { this.id = i; return this; }
        public Builder category(UICategory c) { this.category = c; return this; }
        public Builder priority(UIPriority p) { this.priority = p; return this; }
        public Builder durationTicks(int t) { this.durationTicks = t; return this; }
        public Builder fadeInTicks(int t) { this.fadeInTicks = t; return this; }
        public Builder fadeOutTicks(int t) { this.fadeOutTicks = t; return this; }
        public Builder anchor(String a) { this.anchor = a; return this; }
        public Builder offsetX(int x) { this.offsetX = x; return this; }
        public Builder offsetY(int y) { this.offsetY = y; return this; }
        public Builder layer(int l) { this.layer = l; return this; }
        public Builder persistent(boolean p) { this.persistent = p; return this; }
        public Builder fullscreen(boolean f) { this.fullscreen = f; return this; }
        public Builder interruptible(boolean i) { this.interruptible = i; return this; }
        public Builder addTag(String t) { this.tags.add(t); return this; }
        public Builder putConfig(String k, Object v) { this.config.put(k, v); return this; }

        public UIProfile build() {
            if (id == null) throw new IllegalStateException("id is required");
            return new UIProfile(this);
        }
    }
}
