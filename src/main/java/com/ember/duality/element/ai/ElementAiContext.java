package com.ember.duality.element.ai;

import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.resistance.ResistanceProfile;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Immutable context object capturing entity state, target afflictions, target resistance, and environment settings
 * for elemental AI decision evaluations.
 */
public record ElementAiContext(
        @Nonnull LivingEntity self,
        @Nullable LivingEntity target,
        @Nullable ElementStorage selfStorage,
        @Nullable ElementStorage targetStorage,
        @Nonnull ResistanceProfile targetResistance,
        @Nonnull Difficulty difficulty,
        @Nonnull RandomSource random,
        long gameTime
) {
    public ElementAiContext {
        Objects.requireNonNull(self, "Self entity cannot be null in ElementAiContext");
        Objects.requireNonNull(targetResistance, "Target resistance profile cannot be null in ElementAiContext");
        Objects.requireNonNull(difficulty, "Difficulty cannot be null in ElementAiContext");
        Objects.requireNonNull(random, "RandomSource cannot be null in ElementAiContext");
    }
}
