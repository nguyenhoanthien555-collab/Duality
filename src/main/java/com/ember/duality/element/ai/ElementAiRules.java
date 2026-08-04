package com.ember.duality.element.ai;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementDefinition;
import com.ember.duality.element.ElementRegistry;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.ElementStorageManager;
import com.ember.duality.element.reaction.ReactionDefinition;
import com.ember.duality.element.reaction.ReactionRegistry;
import com.ember.duality.element.resistance.ReactionRules;
import com.ember.duality.element.resistance.ResistanceManager;
import com.ember.duality.element.resistance.ResistanceProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * Static rule evaluation functions analyzing entity immunity, reaction pairing feasibility, resistance multipliers,
 * and stack preservation prior to AI decision scoring.
 */
public final class ElementAiRules {

    private ElementAiRules() {}

    public static boolean canUseElement(@Nonnull LivingEntity self, @Nonnull ResourceLocation elementId) {
        if (self == null || elementId == null || !self.isAlive()) return false;
        return ElementRegistry.contains(elementId);
    }

    public static boolean shouldConsume(@Nonnull LivingEntity target, @Nonnull ResourceLocation primary, @Nonnull ResourceLocation secondary) {
        if (target == null || primary == null || secondary == null) return false;
        List<ReactionDefinition> reactions = ReactionRegistry.lookup(primary, secondary);
        if (reactions.isEmpty()) return false;

        for (ReactionDefinition def : reactions) {
            if (ReactionRules.canReact(target, def)) {
                return true;
            }
        }
        return false;
    }

    public static boolean shouldPreserveStacks(@Nonnull LivingEntity target, @Nonnull ResourceLocation elementId) {
        if (target == null || elementId == null) return false;
        ElementStorage storage = ElementStorageManager.get(target.getUUID());
        if (storage == null) return false;

        ElementAffliction affliction = storage.getAffliction(elementId);
        if (affliction == null) return false;

        ElementDefinition def = ElementRegistry.get(elementId);
        if (def == null) return false;

        // Preserve if near max stacks and not expiring soon (> 40 ticks remaining)
        return affliction.getStackCount() >= def.getMaxStacks() && affliction.getRemainingDuration() > 40;
    }

    public static boolean preferReaction(@Nonnull LivingEntity target, @Nonnull ResourceLocation incomingElement) {
        if (target == null || incomingElement == null) return false;
        ElementStorage storage = ElementStorageManager.get(target.getUUID());
        if (storage == null || storage.isEmpty()) return false;

        for (ElementAffliction existing : storage.getAllAfflictions()) {
            if (shouldConsume(target, incomingElement, existing.getElementId())) {
                return true;
            }
        }
        return false;
    }

    public static boolean avoidResistance(@Nonnull LivingEntity target, @Nonnull ResourceLocation elementId) {
        if (target == null || elementId == null) return false;
        ResistanceProfile profile = ResistanceManager.getProfile(target);
        if (profile.isImmune(elementId)) return true;
        return ResistanceManager.calculateMultiplier(target, elementId) < 0.5f;
    }

    public static boolean isWorthApplying(@Nonnull LivingEntity target, @Nonnull ResourceLocation elementId) {
        if (target == null || elementId == null || !target.isAlive()) return false;
        if (avoidResistance(target, elementId)) return false;

        ElementStorage storage = ElementStorageManager.get(target.getUUID());
        if (storage == null) return true;

        ElementAffliction existing = storage.getAffliction(elementId);
        if (existing == null) return true;

        // Worth applying if duration is less than 50% remaining
        ElementDefinition def = ElementRegistry.get(elementId);
        int maxDur = def != null ? def.getDefaultDuration() : 200;
        return existing.getRemainingDuration() < (maxDur / 2);
    }
}
