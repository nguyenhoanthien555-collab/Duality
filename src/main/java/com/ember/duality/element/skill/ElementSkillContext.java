package com.ember.duality.element.skill;

import com.ember.duality.element.skill.circle.SpellCircleAnchor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Immutable context object capturing all environmental, spatial, and entity state during skill invocation.
 */
public record ElementSkillContext(
        @Nonnull LivingEntity caster,
        @Nullable LivingEntity target,
        @Nonnull Level level,
        @Nonnull Vec3 position,
        long currentTick,
        @Nonnull RandomSource random,
        @Nonnull Difficulty difficulty,
        @Nonnull CompoundTag additionalMetadata
) {
    public static final String APPLICATION_INTENSITY_BONUS_KEY = "duality:application_intensity_bonus";
    public static final String APPLICATION_DURATION_MULTIPLIER_KEY = "duality:application_duration_multiplier";
    public static final String CIRCLE_ANCHOR_KEY = "duality:spell_circle_anchor";
    public ElementSkillContext {
        Objects.requireNonNull(caster, "Caster entity cannot be null");
        Objects.requireNonNull(level, "Level cannot be null");
        Objects.requireNonNull(position, "Position cannot be null");
        Objects.requireNonNull(random, "RandomSource cannot be null");
        Objects.requireNonNull(difficulty, "Difficulty cannot be null");
        additionalMetadata = additionalMetadata == null ? new CompoundTag() : additionalMetadata.copy();
    }

    public static ElementSkillContext of(@Nonnull LivingEntity caster, @Nullable LivingEntity target) {
        Vec3 pos = target != null ? target.position() : caster.position();
        return new ElementSkillContext(
                caster,
                target,
                caster.level(),
                pos,
                caster.level().getGameTime(),
                caster.getRandom(),
                caster.level().getDifficulty(),
                new CompoundTag()
        );
    }

    /**
     * Carries item-originated aura modifiers through the existing skill and projectile pipelines
     * without changing their public execution signatures.
     */
    public ElementSkillContext withElementalApplication(int intensityBonus, double durationMultiplier) {
        CompoundTag metadata = additionalMetadata.copy();
        metadata.putInt(APPLICATION_INTENSITY_BONUS_KEY, Math.max(0, intensityBonus));
        metadata.putDouble(APPLICATION_DURATION_MULTIPLIER_KEY, Math.max(1.0, durationMultiplier));
        return new ElementSkillContext(caster, target, level, position, currentTick, random, difficulty, metadata);
    }

    public int getApplicationIntensityBonus() {
        return Math.max(0, additionalMetadata.getInt(APPLICATION_INTENSITY_BONUS_KEY));
    }

    public double getApplicationDurationMultiplier() {
        double multiplier = additionalMetadata.contains(APPLICATION_DURATION_MULTIPLIER_KEY)
                ? additionalMetadata.getDouble(APPLICATION_DURATION_MULTIPLIER_KEY) : 1.0;
        return Math.max(1.0, multiplier);
    }

    /**
     * Locks where this cast's spell circle sits, resolved once on the server when the cast begins.
     *
     * <p>Threaded through metadata for the same reason as the aura modifiers above: no execution
     * signature changes. {@code SkillTargetSelector} prefers this anchor over a fresh aim raycast for
     * AREA skills, so a channeled spell lands on the ground its circle was drawn on rather than
     * wherever the caster happens to be looking when the channel ends.
     */
    public ElementSkillContext withCircleAnchor(@Nonnull SpellCircleAnchor anchor) {
        Objects.requireNonNull(anchor, "Circle anchor cannot be null");
        CompoundTag metadata = additionalMetadata.copy();
        metadata.put(CIRCLE_ANCHOR_KEY, anchor.toTag());
        return new ElementSkillContext(caster, target, level, position, currentTick, random, difficulty, metadata);
    }

    /** The locked circle anchor, or null for casts that were never anchored. */
    @Nullable
    public SpellCircleAnchor getCircleAnchor() {
        return additionalMetadata.contains(CIRCLE_ANCHOR_KEY)
                ? SpellCircleAnchor.fromTag(additionalMetadata.getCompound(CIRCLE_ANCHOR_KEY))
                : null;
    }
}
