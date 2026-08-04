package com.ember.duality.element.ai;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementDefinition;
import com.ember.duality.element.ElementRegistry;

import com.ember.duality.element.reaction.ReactionDefinition;
import com.ember.duality.element.reaction.ReactionRegistry;
import com.ember.duality.element.resistance.ReactionRules;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.*;

/**
 * Mathematical decision evaluator scoring available element choices based on target afflictions, potential reactions,
 * target resistance multipliers, combat distance, and AI configuration biases.
 */
public final class ElementDecisionEvaluator {

    private ElementDecisionEvaluator() {}

    public static float scoreReaction(@Nonnull ElementDefinition element, @Nonnull ElementAiContext context) {
        if (context.target() == null || context.targetStorage() == null || context.targetStorage().isEmpty()) {
            return 0.0f;
        }

        float reactionScore = 0.0f;
        float bias = ElementConfig.reactionBias != null ? ElementConfig.reactionBias.get().floatValue() : 2.0f;

        for (com.ember.duality.element.ElementAffliction existing : context.targetStorage().getAllAfflictions()) {
            List<ReactionDefinition> reactions = ReactionRegistry.lookup(element.getId(), existing.getElementId());
            for (ReactionDefinition reaction : reactions) {
                if (ReactionRules.canReact(context.target(), reaction)) {
                    reactionScore += (reaction.getPriority() * 0.5f) + bias;
                }
            }
        }

        return reactionScore;
    }

    public static float scoreDamage(@Nonnull ElementDefinition element, @Nonnull ElementAiContext context) {
        // Base priority & intensity potential contribute to damage score
        return (element.getPriority() * 0.2f) + (element.getMaxIntensity() * 0.3f);
    }

    public static float scoreResistance(@Nonnull ElementDefinition element, @Nonnull ElementAiContext context) {
        if (context.targetResistance().isImmune(element.getId())) {
            return -100.0f; // Strongly penalize immune elements
        }
        float mult = context.target() != null ? com.ember.duality.element.resistance.ResistanceManager.calculateMultiplier(context.target(), element.getId()) : context.targetResistance().getResistance(element.getId());
        float bias = ElementConfig.resistanceBias != null ? ElementConfig.resistanceBias.get().floatValue() : 1.5f;
        return (mult - 1.0f) * bias;
    }

    public static float scoreAffinity(@Nonnull ElementDefinition element, @Nonnull ElementAiContext context) {
        // Evaluate self affinity or tag synergies
        return element.hasTag(new ResourceLocation("duality", "offensive")) ? 1.0f : 0.5f;
    }

    public static float scoreDistance(@Nonnull ElementDefinition element, @Nonnull ElementAiContext context) {
        if (context.target() == null) return 0.0f;
        double distSq = context.self().distanceToSqr(context.target());
        if (distSq < 16.0) return 1.0f; // Close combat preferred
        if (distSq < 64.0) return 0.5f;
        return 0.2f;
    }

    public static float scoreCooldown(@Nonnull ElementDefinition element, @Nonnull ElementAiContext context) {
        return 0.0f;
    }

    @Nonnull
    public static List<ElementDecision> evaluate(@Nonnull ElementAiContext context, @Nonnull Collection<ResourceLocation> availableElements) {
        if (availableElements == null || availableElements.isEmpty()) {
            return Collections.emptyList();
        }

        List<ElementDecision> decisions = new ArrayList<>();
        float randomFactor = ElementConfig.randomnessBias != null ? ElementConfig.randomnessBias.get().floatValue() : 0.2f;

        for (ResourceLocation elementId : availableElements) {
            if (!ElementAiRules.canUseElement(context.self(), elementId)) continue;
            ElementDefinition def = ElementRegistry.get(elementId);
            if (def == null) continue;

            float rScore = scoreReaction(def, context);
            float dScore = scoreDamage(def, context);
            float resScore = scoreResistance(def, context);
            float affScore = scoreAffinity(def, context);
            float distScore = scoreDistance(def, context);
            float cdScore = scoreCooldown(def, context);

            float totalScore = rScore + dScore + resScore + affScore + distScore + cdScore;
            if (randomFactor > 0.0f) {
                totalScore += (context.random().nextFloat() * randomFactor);
            }

            String reason = String.format("R:%.1f, D:%.1f, Res:%.1f, Aff:%.1f", rScore, dScore, resScore, affScore);
            decisions.add(new ElementDecision(elementId, totalScore, reason, null));
        }

        // Sort highest score first
        Collections.sort(decisions);
        return Collections.unmodifiableList(decisions);
    }
}
