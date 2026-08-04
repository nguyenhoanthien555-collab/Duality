package com.ember.duality.element;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Immutable metadata definition for an element registered in the Duality framework.
 * Use {@link Builder} to construct instances with full compile-time and runtime validation.
 */
public final class ElementDefinition {

    private final ResourceLocation id;
    private final String displayNameKey;
    private final int color;
    @Nullable private final ResourceLocation icon;
    private final int defaultDuration;
    private final int maxStacks;
    private final int maxIntensity;
    private final StackingBehavior stackingBehavior;
    private final int priority;
    private final Set<ResourceLocation> tags;
    private final Map<String, String> customProperties;

    private ElementDefinition(Builder builder) {
        this.id = builder.id;
        this.displayNameKey = builder.displayNameKey;
        this.color = builder.color;
        this.icon = builder.icon;
        this.defaultDuration = builder.defaultDuration;
        this.maxStacks = builder.maxStacks;
        this.maxIntensity = builder.maxIntensity;
        this.stackingBehavior = builder.stackingBehavior;
        this.priority = builder.priority;
        this.tags = Collections.unmodifiableSet(new LinkedHashSet<>(builder.tags));
        this.customProperties = Collections.unmodifiableMap(new LinkedHashMap<>(builder.customProperties));
    }

    public ResourceLocation getId() {
        return id;
    }

    public String getDisplayNameKey() {
        return displayNameKey;
    }

    public int getColor() {
        return color;
    }

    @Nullable
    public ResourceLocation getIcon() {
        return icon;
    }

    public int getDefaultDuration() {
        return defaultDuration;
    }

    public int getMaxStacks() {
        return maxStacks;
    }

    public int getMaxIntensity() {
        return maxIntensity;
    }

    public StackingBehavior getStackingBehavior() {
        return stackingBehavior;
    }

    public int getPriority() {
        return priority;
    }

    public Set<ResourceLocation> getTags() {
        return tags;
    }

    public boolean hasTag(ResourceLocation tag) {
        return tag != null && tags.contains(tag);
    }

    public Map<String, String> getCustomProperties() {
        return customProperties;
    }

    @Nullable
    public String getProperty(String key) {
        return customProperties.get(key);
    }

    public static Builder builder(ResourceLocation id) {
        return new Builder(id);
    }

    public static final class Builder {
        private final ResourceLocation id;
        private String displayNameKey;
        private int color = 0xFFFFFFFF;
        @Nullable private ResourceLocation icon;
        private int defaultDuration = 200; // 10 seconds
        private int maxStacks = 5;
        private int maxIntensity = 10;
        private StackingBehavior stackingBehavior = StackingBehavior.REFRESH;
        private int priority = 0;
        private final Set<ResourceLocation> tags = new LinkedHashSet<>();
        private final Map<String, String> customProperties = new LinkedHashMap<>();

        private Builder(ResourceLocation id) {
            this.id = id;
        }

        public Builder displayNameKey(String key) {
            this.displayNameKey = key;
            return this;
        }

        public Builder color(int argb) {
            this.color = argb;
            return this;
        }

        public Builder icon(@Nullable ResourceLocation icon) {
            this.icon = icon;
            return this;
        }

        public Builder defaultDuration(int ticks) {
            this.defaultDuration = ticks;
            return this;
        }

        public Builder maxStacks(int stacks) {
            this.maxStacks = stacks;
            return this;
        }

        public Builder maxIntensity(int intensity) {
            this.maxIntensity = intensity;
            return this;
        }

        public Builder stackingBehavior(StackingBehavior behavior) {
            this.stackingBehavior = behavior;
            return this;
        }

        public Builder priority(int priority) {
            this.priority = priority;
            return this;
        }

        public Builder addTag(ResourceLocation tag) {
            if (tag != null) {
                this.tags.add(tag);
            }
            return this;
        }

        public Builder addTags(Collection<ResourceLocation> tags) {
            if (tags != null) {
                for (ResourceLocation tag : tags) {
                    if (tag != null) this.tags.add(tag);
                }
            }
            return this;
        }

        public Builder property(String key, String value) {
            if (key != null && value != null) {
                this.customProperties.put(key, value);
            }
            return this;
        }

        /**
         * Validates all required fields before instantiating ElementDefinition.
         * Throws {@link IllegalStateException} if validation fails.
         */
        public ElementDefinition build() {
            if (id == null) {
                throw new IllegalStateException("ElementDefinition ID cannot be null");
            }
            if (displayNameKey == null || displayNameKey.isBlank()) {
                throw new IllegalStateException("ElementDefinition display name key cannot be empty for element: " + id);
            }
            if (defaultDuration <= 0) {
                throw new IllegalStateException("ElementDefinition defaultDuration must be > 0 for element: " + id);
            }
            if (maxStacks < 1) {
                throw new IllegalStateException("ElementDefinition maxStacks must be >= 1 for element: " + id);
            }
            if (maxIntensity < 1) {
                throw new IllegalStateException("ElementDefinition maxIntensity must be >= 1 for element: " + id);
            }
            if (stackingBehavior == null) {
                throw new IllegalStateException("ElementDefinition stackingBehavior cannot be null for element: " + id);
            }

            return new ElementDefinition(this);
        }
    }
}
