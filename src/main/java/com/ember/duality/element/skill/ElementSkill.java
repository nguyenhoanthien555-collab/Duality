package com.ember.duality.element.skill;

import com.ember.duality.element.skill.effect.SkillEffectPipeline;
import com.ember.duality.element.skill.field.SkillField;
import com.ember.duality.element.skill.target.TargetMode;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Immutable definition of an elemental skill that can be cast by living entities in the game.
 */
public final class ElementSkill {

    private final ResourceLocation id;
    private final Component displayName;
    private final Component description;
    private final ResourceLocation elementId;
    private final int cooldownTicks;
    private final int castTimeTicks;
    private final double manaCost;
    private final double staminaCost;
    private final double range;
    private final double radius;
    private final double baseDamage;
    private final boolean isProjectile;
    private final boolean isInstant;
    private final boolean friendlyFire;
    private final boolean interruptible;
    private final ResourceLocation animationId;
    private final ResourceLocation soundId;
    private final ResourceLocation particleId;
    private final TargetMode targetMode;
    private final SkillEffectPipeline pipeline;
    private final List<String> tags;
    private final CompoundTag metadata;
    private final SkillField field;

    ElementSkill(
            @Nonnull ResourceLocation id,
            @Nonnull Component displayName,
            @Nonnull Component description,
            @Nonnull ResourceLocation elementId,
            int cooldownTicks,
            int castTimeTicks,
            double manaCost,
            double staminaCost,
            double range,
            double radius,
            double baseDamage,
            boolean isProjectile,
            boolean isInstant,
            boolean friendlyFire,
            boolean interruptible,
            @Nullable ResourceLocation animationId,
            @Nullable ResourceLocation soundId,
            @Nullable ResourceLocation particleId,
            @Nullable TargetMode targetMode,
            @Nullable SkillEffectPipeline pipeline,
            @Nullable List<String> tags,
            @Nullable CompoundTag metadata,
            @Nullable SkillField field
    ) {
        this.id = Objects.requireNonNull(id, "Skill ID cannot be null");
        this.displayName = Objects.requireNonNull(displayName, "Display Name cannot be null");
        this.description = Objects.requireNonNull(description, "Description cannot be null");
        this.elementId = Objects.requireNonNull(elementId, "Element ID cannot be null");
        this.cooldownTicks = Math.max(0, cooldownTicks);
        this.castTimeTicks = Math.max(0, castTimeTicks);
        this.manaCost = Math.max(0.0, manaCost);
        this.staminaCost = Math.max(0.0, staminaCost);
        this.range = Math.max(0.0, range);
        this.radius = Math.max(0.0, radius);
        this.baseDamage = Math.max(0.0, baseDamage);
        this.isProjectile = isProjectile;
        this.isInstant = isInstant;
        this.friendlyFire = friendlyFire;
        this.interruptible = interruptible;
        this.animationId = animationId;
        this.soundId = soundId;
        this.particleId = particleId;
        this.targetMode = targetMode == null ? TargetMode.SINGLE : targetMode;
        this.pipeline = pipeline == null ? new SkillEffectPipeline(Collections.emptyList()) : pipeline;
        this.tags = tags == null ? Collections.emptyList() : Collections.unmodifiableList(tags);
        this.metadata = metadata == null ? new CompoundTag() : metadata.copy();
        // Null is the norm: only a skill that authored a "field" block leaves anything behind, so every
        // existing skill keeps resolving in a single instant with no extra branch on its path.
        this.field = field != null && !field.isEmpty() ? field : null;
    }

    public ResourceLocation getId() { return id; }
    public Component getDisplayName() { return displayName; }
    public Component getDescription() { return description; }
    public ResourceLocation getElementId() { return elementId; }
    public int getCooldownTicks() { return cooldownTicks; }
    public int getCastTimeTicks() { return castTimeTicks; }
    public double getManaCost() { return manaCost; }
    public double getStaminaCost() { return staminaCost; }
    public double getRange() { return range; }
    public double getRadius() { return radius; }
    public double getBaseDamage() { return baseDamage; }
    public boolean isProjectile() { return isProjectile; }
    public boolean isInstant() { return isInstant; }
    public boolean isFriendlyFire() { return friendlyFire; }
    public boolean isInterruptible() { return interruptible; }
    public ResourceLocation getAnimationId() { return animationId; }
    public ResourceLocation getSoundId() { return soundId; }
    public ResourceLocation getParticleId() { return particleId; }
    public TargetMode getTargetMode() { return targetMode; }
    public SkillEffectPipeline getPipeline() { return pipeline; }
    public List<String> getTags() { return tags; }
    public CompoundTag getMetadata() { return metadata.copy(); }

    /** The lingering area this skill leaves on release, or null when it resolves in one instant. */
    @Nullable
    public SkillField getField() { return field; }

    public boolean hasField() { return field != null; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ElementSkill that = (ElementSkill) o;
        return id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
