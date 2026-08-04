package com.ember.duality.element.resistance.loader;

import com.ember.duality.element.ElementRegistry;
import com.ember.duality.element.reaction.ReactionRegistry;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validator checking resistance JSON definitions for duplicate IDs, invalid entity IDs,
 * unknown element/reaction IDs, multiplier range violations, and malformed metadata.
 */
public final class ResistanceValidator {

    public record ValidationResult(boolean valid, List<String> errors, List<String> warnings) {}

    private ResistanceValidator() {}

    @Nonnull
    public static ValidationResult validate(@Nonnull ResistanceJsonDefinition def, @Nonnull Set<ResourceLocation> seenIds) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        if (def.id() == null) {
            errors.add("Profile ID is missing or null");
            return new ValidationResult(false, errors, warnings);
        }

        if (seenIds.contains(def.id())) {
            errors.add("Duplicate resistance profile ID: " + def.id());
        }

        if (def.entityType() == null || !ForgeRegistries.ENTITY_TYPES.containsKey(def.entityType())) {
            warnings.add("Entity type not registered in Forge entity registry: " + def.entityType());
        }

        for (ResourceLocation elId : def.elementMultipliers().keySet()) {
            if (ElementRegistry.get(elId) == null) {
                warnings.add("Unknown element ID in resistances: " + elId);
            }
        }

        for (ResourceLocation elId : def.vulnerabilities().keySet()) {
            if (ElementRegistry.get(elId) == null) {
                warnings.add("Unknown element ID in vulnerabilities: " + elId);
            }
        }

        for (ResourceLocation rId : def.blockedReactions()) {
            if (ReactionRegistry.get(rId) == null) {
                warnings.add("Unknown reaction ID in blockedReactions: " + rId);
            }
        }

        validateMultiplier("genericDamageMultiplier", def.genericDamageMultiplier(), warnings);
        validateMultiplier("reactionMultiplier", def.reactionMultiplier(), warnings);
        validateMultiplier("damageOverTimeMultiplier", def.damageOverTimeMultiplier(), warnings);
        validateMultiplier("healingMultiplier", def.healingMultiplier(), warnings);

        return new ValidationResult(errors.isEmpty(), errors, warnings);
    }

    private static void validateMultiplier(String name, float val, List<String> warnings) {
        if (val < 0.0f || val > 10.0f) {
            warnings.add("Multiplier '" + name + "' value " + val + " is outside recommended range [0.0, 10.0]. Clamping will occur.");
        }
    }
}
