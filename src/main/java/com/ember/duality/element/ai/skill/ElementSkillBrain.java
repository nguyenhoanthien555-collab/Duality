package com.ember.duality.element.ai.skill;

import com.ember.duality.element.ai.skill.loader.SkillAiProfile;
import com.ember.duality.element.debug.ElementDebugManager;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative Skill AI decision brain managing entity tactical decision caching, evaluation, and execution commits.
 */
public final class ElementSkillBrain {

    private static final Map<UUID, ElementSkillDecision> DECISION_CACHE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> CACHE_EXPIRATIONS = new ConcurrentHashMap<>();
    private static final int DEFAULT_CACHE_TICKS = 10;

    private ElementSkillBrain() {}

    /**
     * Drops every trace of a caster from the brain's static tables. Wired into the same
     * death / leave-level cleanup as {@code ElementAiManager.forget}: entities churn constantly,
     * and a decision cache or expiry row left behind by a despawned mob is a row nobody will
     * ever read or remove again.
     */
    public static void forget(@Nonnull UUID uuid) {
        DECISION_CACHE.remove(uuid);
        CACHE_EXPIRATIONS.remove(uuid);
    }

    @Nullable
    public static ElementSkillDecision evaluateAndSelect(
            @Nonnull LivingEntity caster,
            @Nonnull ElementSkillContext context,
            @Nonnull SkillAiProfile profile
    ) {
        Objects.requireNonNull(caster, "Caster cannot be null");
        Objects.requireNonNull(context, "Context cannot be null");
        Objects.requireNonNull(profile, "Profile cannot be null");

        UUID uuid = caster.getUUID();
        long currentTick = context.currentTick();

        // Part 12 — Check Cache
        Long expireTick = CACHE_EXPIRATIONS.get(uuid);
        ElementSkillDecision cached = DECISION_CACHE.get(uuid);

        if (cached != null && expireTick != null && currentTick < expireTick) {
            // Check if target changed to invalidate cache early
            if (Objects.equals(cached.target(), context.target())) {
                return cached;
            }
        }

        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.SKILL_AI)) {

            // Decay Memory
            ElementSkillMemory.decayMemory(uuid, currentTick);

            List<ElementSkillScore> scores = ElementSkillEvaluator.evaluateAll(caster, context, profile);
            if (scores.isEmpty()) {
                DECISION_CACHE.remove(uuid);
                CACHE_EXPIRATIONS.remove(uuid);
                return null;
            }

            ElementSkillScore top = scores.get(0);
            ElementSkillDecision decision = new ElementSkillDecision(
                    top.skill(),
                    context.target(),
                    top.totalScore(),
                    "Selected top scored skill: " + top.skill().getId() + " (Score: " + String.format("%.2f", top.totalScore()) + ")",
                    scores,
                    currentTick
            );

            DECISION_CACHE.put(uuid, decision);
            CACHE_EXPIRATIONS.put(uuid, currentTick + DEFAULT_CACHE_TICKS);

            ElementDebugManager.recordTraceStage(
                    uuid,
                    "Skill Selection",
                    "Chosen skill " + top.skill().getId() + " with score " + String.format("%.2f", top.totalScore()),
                    1_000L
            );

            return decision;
        }
    }

    @Nullable
    public static ElementSkillDecision getCurrentDecision(@Nonnull UUID uuid) {
        return DECISION_CACHE.get(uuid);
    }

    public static void forceSkill(@Nonnull UUID uuid, @Nonnull ElementSkillDecision decision) {
        Objects.requireNonNull(uuid, "UUID cannot be null");
        Objects.requireNonNull(decision, "Decision cannot be null");
        DECISION_CACHE.put(uuid, decision);
        CACHE_EXPIRATIONS.put(uuid, decision.decisionTick() + DEFAULT_CACHE_TICKS);
    }

    public static void invalidateCache(@Nonnull UUID uuid) {
        DECISION_CACHE.remove(uuid);
        CACHE_EXPIRATIONS.remove(uuid);
    }

    public static void clearAll() {
        DECISION_CACHE.clear();
        CACHE_EXPIRATIONS.clear();
    }
}
