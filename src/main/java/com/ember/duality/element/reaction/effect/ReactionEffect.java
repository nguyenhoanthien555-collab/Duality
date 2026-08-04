package com.ember.duality.element.reaction.effect;

import net.minecraft.resources.ResourceLocation;

/**
 * Immutable descriptor representing a discrete gameplay effect produced by a reaction.
 */
public final class ReactionEffect {

    public enum Type {
        DIRECT_DAMAGE,
        HEAL,
        SET_FIRE,
        FREEZE,
        SLOW,
        KNOCKBACK,
        LIGHTNING_STRIKE,
        PLAY_SOUND,
        SPAWN_PARTICLE,
        SCREEN_SHAKE,
        CUSTOM_METADATA
    }

    private final Type type;
    private final ResourceLocation sourceElement;
    private final float floatParam;
    private final double doubleParam;
    private final int intParam;
    private final String stringParam;
    private final ResourceLocation resourceParam;
    private final boolean booleanParam;

    private ReactionEffect(Builder builder) {
        this.type = builder.type;
        this.sourceElement = builder.sourceElement;
        this.floatParam = builder.floatParam;
        this.doubleParam = builder.doubleParam;
        this.intParam = builder.intParam;
        this.stringParam = builder.stringParam;
        this.resourceParam = builder.resourceParam;
        this.booleanParam = builder.booleanParam;
    }

    public Type getType() {
        return type;
    }

    public ResourceLocation getSourceElement() {
        return sourceElement;
    }

    public float getFloatParam() {
        return floatParam;
    }

    public double getDoubleParam() {
        return doubleParam;
    }

    public int getIntParam() {
        return intParam;
    }

    public String getStringParam() {
        return stringParam;
    }

    public ResourceLocation getResourceParam() {
        return resourceParam;
    }

    public boolean isBooleanParam() {
        return booleanParam;
    }

    public static class Builder {
        private final Type type;
        private ResourceLocation sourceElement;
        private float floatParam;
        private double doubleParam;
        private int intParam;
        private String stringParam;
        private ResourceLocation resourceParam;
        private boolean booleanParam;

        public Builder(Type type) {
            if (type == null) throw new IllegalArgumentException("ReactionEffect Type cannot be null");
            this.type = type;
        }

        public Builder sourceElement(ResourceLocation sourceElement) {
            this.sourceElement = sourceElement;
            return this;
        }

        public Builder floatValue(float val) {
            this.floatParam = Math.max(0.0f, val);
            return this;
        }

        public Builder doubleValue(double val) {
            this.doubleParam = val;
            return this;
        }

        public Builder intValue(int val) {
            this.intParam = Math.max(0, val);
            return this;
        }

        public Builder stringValue(String val) {
            this.stringParam = val;
            return this;
        }

        public Builder resource(ResourceLocation loc) {
            this.resourceParam = loc;
            return this;
        }

        public Builder boolValue(boolean val) {
            this.booleanParam = val;
            return this;
        }

        public ReactionEffect build() {
            return new ReactionEffect(this);
        }
    }
}
