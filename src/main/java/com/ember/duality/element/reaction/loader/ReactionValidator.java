package com.ember.duality.element.reaction.loader;

import com.ember.duality.element.ElementRegistry;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Validates reaction JSON definitions for duplicate IDs, missing elements, unknown executors, and negative bounds.
 */
public final class ReactionValidator {

    public record ValidationResult(boolean valid, List<String> errors) {}

    private ReactionValidator() {}

    @Nonnull
    public static ValidationResult validate(@Nonnull ReactionJsonDefinition def, @Nonnull Set<ResourceLocation> seenIds) {
        List<String> errors = new ArrayList<>();

        if (def.id() == null) {
            errors.add("Reaction ID is missing or null");
            return new ValidationResult(false, errors);
        }

        if (seenIds.contains(def.id())) {
            errors.add("Duplicate reaction ID detected: " + def.id());
        }

        if (def.primaryElement() == null || ElementRegistry.get(def.primaryElement()) == null) {
            errors.add("Unknown primary element ID: " + def.primaryElement());
        }

        if (def.secondaryElement() == null || ElementRegistry.get(def.secondaryElement()) == null) {
            errors.add("Unknown secondary element ID: " + def.secondaryElement());
        }

        if (def.primaryElement() != null && def.primaryElement().equals(def.secondaryElement())) {
            errors.add("Self reaction is invalid (primary and secondary element cannot be identical): " + def.primaryElement());
        }

        if (!ReactionExecutorFactory.hasExecutor(def.executorType())) {
            errors.add("Unknown reaction executor type: " + def.executorType());
        }

        if (def.cooldownTicks() < 0) {
            errors.add("Cooldown ticks cannot be negative: " + def.cooldownTicks());
        }

        if (def.priority() < 0) {
            errors.add("Priority cannot be negative: " + def.priority());
        }

        return new ValidationResult(errors.isEmpty(), errors);
    }
}
