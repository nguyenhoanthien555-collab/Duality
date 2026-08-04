package com.ember.duality.element.ai.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementDefinition;
import com.ember.duality.element.ElementRegistry;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.ElementStorageManager;
import com.ember.duality.element.reaction.ReactionDefinition;
import com.ember.duality.element.reaction.ReactionRegistry;
import com.ember.duality.element.resistance.ReactionRules;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Strategy evaluator managing elemental stack preservation, combo delays, and high-value reaction prioritization.
 */
public final class ElementComboStrategy {

    private ElementComboStrategy() {}

    public static boolean shouldPreserveForCombo(@Nonnull LivingEntity target, @Nonnull ResourceLocation elementId) {
        if (target == null || elementId == null) return false;
        ElementStorage storage = ElementStorageManager.get(target.getUUID());
        if (storage == null) return false;

        ElementAffliction affliction = storage.getAffliction(elementId);
        if (affliction == null) return false;

        ElementDefinition def = ElementRegistry.get(elementId);
        if (def == null) return false;

        // Preserve stacks if stack count is high and remaining duration is healthy
        return affliction.getStackCount() >= Math.max(1, def.getMaxStacks() - 1) && affliction.getRemainingDuration() > 60;
    }

    public static boolean hasHighValueReactionOpportunity(@Nonnull LivingEntity target, @Nonnull ResourceLocation candidateElement) {
        if (target == null || candidateElement == null) return false;
        ElementStorage storage = ElementStorageManager.get(target.getUUID());
        if (storage == null || storage.isEmpty()) return false;

        for (ElementAffliction existing : storage.getAllAfflictions()) {
            List<ReactionDefinition> reactions = ReactionRegistry.lookup(candidateElement, existing.getElementId());
            for (ReactionDefinition def : reactions) {
                if (ReactionRules.canReact(target, def) && def.getPriority() >= 2) {
                    return true;
                }
            }
        }
        return false;
    }
}
