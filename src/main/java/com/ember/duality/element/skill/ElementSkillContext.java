package com.ember.duality.element.skill;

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
}
