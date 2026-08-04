package com.ember.duality.element.resistance;

import com.ember.duality.element.reaction.ReactionDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * Data-driven utility class evaluating reaction permissions, element pair blacklists,
 * and calculating layered damage, duration, and intensity based on entity resistance profiles.
 */
public final class ReactionRules {

    private ReactionRules() {}

    public static boolean canReact(LivingEntity entity, ReactionDefinition reaction) {
        if (entity == null || reaction == null) return false;

        // Check reaction ID blacklist
        if (ResistanceManager.isReactionBlocked(entity, reaction.getId())) {
            return false;
        }

        // Check element pair blacklist
        if (ResistanceManager.isPairBlacklisted(entity, reaction.getPrimaryElement(), reaction.getSecondaryElement(), reaction.isAllowReverseOrder())) {
            return false;
        }

        // Check immunities to component elements
        if (ResistanceManager.hasImmunity(entity, reaction.getPrimaryElement()) ||
            ResistanceManager.hasImmunity(entity, reaction.getSecondaryElement())) {
            return false;
        }

        return true;
    }

    public static boolean canConsume(LivingEntity entity, ResourceLocation elementId) {
        if (entity == null || elementId == null) return false;
        return !ResistanceManager.hasImmunity(entity, elementId);
    }

    public static boolean canApplyEffects(LivingEntity entity, ReactionDefinition reaction) {
        return canReact(entity, reaction);
    }

    public static boolean canDealDamage(LivingEntity entity, ResourceLocation elementId) {
        if (entity == null || elementId == null) return false;
        return ResistanceManager.calculateMultiplier(entity, elementId) > 0.0f;
    }

    public static float calculateDamage(LivingEntity entity, ResourceLocation elementId, float baseDamage) {
        if (entity == null || baseDamage <= 0.0f) return 0.0f;
        float mult = ResistanceManager.calculateMultiplier(entity, elementId);
        return Math.min(10000.0f, Math.max(0.0f, baseDamage * mult));
    }

    public static int calculateDuration(LivingEntity entity, ResourceLocation elementId, int baseDuration) {
        if (entity == null || baseDuration <= 0) return 0;
        float mult = ResistanceManager.calculateMultiplier(entity, elementId);
        return (int) Math.min(72000.0f, Math.max(0.0f, baseDuration * mult));
    }

    public static int calculateIntensity(LivingEntity entity, ResourceLocation elementId, int baseIntensity) {
        if (entity == null || baseIntensity <= 0) return 0;
        float mult = ResistanceManager.calculateMultiplier(entity, elementId);
        return (int) Math.min(100.0f, Math.max(0.0f, baseIntensity * mult));
    }
}
