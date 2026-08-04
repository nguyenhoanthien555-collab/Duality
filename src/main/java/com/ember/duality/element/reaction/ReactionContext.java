package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementStorage;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;

/**
 * Immutable execution context passed to {@link ReactionExecutor} during reaction resolution.
 */
public record ReactionContext(
        LivingEntity entity,
        ElementAffliction existingAffliction,
        AfflictionSnapshot incomingAffliction,
        ElementStorage storage,
        long gameTime,
        AfflictionSource source
) {
    public ReactionContext {
        if (entity == null) throw new IllegalArgumentException("Entity cannot be null in ReactionContext");
        if (existingAffliction == null) throw new IllegalArgumentException("Existing affliction cannot be null in ReactionContext");
        if (incomingAffliction == null) throw new IllegalArgumentException("Incoming affliction cannot be null in ReactionContext");
        if (storage == null) throw new IllegalArgumentException("Storage cannot be null in ReactionContext");
    }
}
