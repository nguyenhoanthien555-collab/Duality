package com.ember.duality.element.skill;

import com.ember.duality.element.skill.effect.SkillEffect;
import com.ember.duality.element.skill.effect.SkillEffectPipeline;
import com.ember.duality.element.skill.target.TargetMode;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Fluent builder for creating immutable {@link ElementSkill} instances with strict validation.
 */
public final class ElementSkillBuilder {

    private final ResourceLocation id;
    private Component displayName;
    private Component description;
    private ResourceLocation elementId;
    private int cooldownTicks = 0;
    private int castTimeTicks = 0;
    private double manaCost = 0.0;
    private double staminaCost = 0.0;
    private double range = 10.0;
    private double radius = 0.0;
    private double baseDamage = 0.0;
    private boolean isProjectile = false;
    private boolean isInstant = true;
    private boolean friendlyFire = false;
    private boolean interruptible = true;
    private ResourceLocation animationId;
    private ResourceLocation soundId;
    private ResourceLocation particleId;
    private TargetMode targetMode = TargetMode.SINGLE;
    private final List<SkillEffect> effects = new ArrayList<>();
    private final List<String> tags = new ArrayList<>();
    private CompoundTag metadata = new CompoundTag();
    private com.ember.duality.element.skill.field.SkillField field;

    public ElementSkillBuilder(@Nonnull ResourceLocation id) {
        this.id = Objects.requireNonNull(id, "Skill ID cannot be null");
        this.displayName = Component.literal(id.getPath());
        this.description = Component.literal("Elemental Skill " + id.getPath());
    }

    public ElementSkillBuilder displayName(@Nonnull Component displayName) {
        this.displayName = Objects.requireNonNull(displayName);
        return this;
    }

    public ElementSkillBuilder description(@Nonnull Component description) {
        this.description = Objects.requireNonNull(description);
        return this;
    }

    public ElementSkillBuilder elementId(@Nonnull ResourceLocation elementId) {
        this.elementId = Objects.requireNonNull(elementId);
        return this;
    }

    public ElementSkillBuilder cooldownTicks(int cooldownTicks) {
        this.cooldownTicks = Math.max(0, cooldownTicks);
        return this;
    }

    public ElementSkillBuilder castTimeTicks(int castTimeTicks) {
        this.castTimeTicks = Math.max(0, castTimeTicks);
        this.isInstant = castTimeTicks <= 0;
        return this;
    }

    public ElementSkillBuilder manaCost(double manaCost) {
        this.manaCost = Math.max(0.0, manaCost);
        return this;
    }

    public ElementSkillBuilder staminaCost(double staminaCost) {
        this.staminaCost = Math.max(0.0, staminaCost);
        return this;
    }

    public ElementSkillBuilder range(double range) {
        this.range = Math.max(0.0, range);
        return this;
    }

    public ElementSkillBuilder radius(double radius) {
        this.radius = Math.max(0.0, radius);
        return this;
    }

    public ElementSkillBuilder baseDamage(double baseDamage) {
        this.baseDamage = Math.max(0.0, baseDamage);
        return this;
    }

    public ElementSkillBuilder projectile(boolean isProjectile) {
        this.isProjectile = isProjectile;
        return this;
    }

    public ElementSkillBuilder instant(boolean isInstant) {
        this.isInstant = isInstant;
        if (isInstant) this.castTimeTicks = 0;
        return this;
    }

    public ElementSkillBuilder friendlyFire(boolean friendlyFire) {
        this.friendlyFire = friendlyFire;
        return this;
    }

    public ElementSkillBuilder interruptible(boolean interruptible) {
        this.interruptible = interruptible;
        return this;
    }

    public ElementSkillBuilder animationId(@Nullable ResourceLocation animationId) {
        this.animationId = animationId;
        return this;
    }

    public ElementSkillBuilder soundId(@Nullable ResourceLocation soundId) {
        this.soundId = soundId;
        return this;
    }

    public ElementSkillBuilder particleId(@Nullable ResourceLocation particleId) {
        this.particleId = particleId;
        return this;
    }

    public ElementSkillBuilder targetMode(@Nonnull TargetMode targetMode) {
        this.targetMode = Objects.requireNonNull(targetMode);
        return this;
    }

    public ElementSkillBuilder addEffect(@Nonnull SkillEffect effect) {
        if (effect != null) this.effects.add(effect);
        return this;
    }

    public ElementSkillBuilder addTag(@Nonnull String tag) {
        if (tag != null && !tag.isBlank()) this.tags.add(tag);
        return this;
    }

    public ElementSkillBuilder metadata(@Nullable CompoundTag metadata) {
        this.metadata = metadata == null ? new CompoundTag() : metadata.copy();
        return this;
    }

    /** The lingering area this skill leaves on release. Null keeps the skill a single-instant cast. */
    public ElementSkillBuilder field(@Nullable com.ember.duality.element.skill.field.SkillField field) {
        this.field = field;
        return this;
    }

    public ElementSkill build() {
        if (elementId == null) {
            throw new IllegalStateException("Element ID must be set on ElementSkillBuilder for skill: " + id);
        }
        SkillEffectPipeline pipeline = new SkillEffectPipeline(effects);
        return new ElementSkill(
                id, displayName, description, elementId, cooldownTicks, castTimeTicks,
                manaCost, staminaCost, range, radius, baseDamage, isProjectile, isInstant,
                friendlyFire, interruptible, animationId, soundId, particleId, targetMode, pipeline, tags, metadata,
                field
        );
    }
}
