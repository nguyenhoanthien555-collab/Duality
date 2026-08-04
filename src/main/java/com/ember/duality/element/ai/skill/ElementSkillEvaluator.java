package com.ember.duality.element.ai.skill;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.ElementStorageManager;
import com.ember.duality.element.ai.skill.loader.SkillAiProfile;
import com.ember.duality.element.debug.ElementDebugManager;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.reaction.ReactionDefinition;
import com.ember.duality.element.reaction.ReactionRegistry;
import com.ember.duality.element.resistance.ResistanceManager;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import com.ember.duality.element.skill.ElementSkillCooldownManager;
import com.ember.duality.element.skill.ElementSkillRegistry;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.*;

/**
 * Tactical evaluation engine scoring all registered elemental skills based on distance, cooldowns, resources,
 * reactions, resistances, memory, threat levels, and datapack AI profile weights.
 */
public final class ElementSkillEvaluator {

    private ElementSkillEvaluator() {}

    @Nonnull
    public static List<ElementSkillScore> evaluateAll(
            @Nonnull LivingEntity caster,
            @Nonnull ElementSkillContext context,
            @Nonnull SkillAiProfile profile
    ) {
        Objects.requireNonNull(caster, "Caster cannot be null");
        Objects.requireNonNull(context, "Context cannot be null");
        Objects.requireNonNull(profile, "SkillAiProfile cannot be null");

        long startNanos = System.nanoTime();
        List<ElementSkillScore> scores = new ArrayList<>();
        Collection<ElementSkill> allSkills = ElementSkillRegistry.getAll();
        LivingEntity target = context.target();

        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.SKILL_SCORING)) {

            for (ElementSkill skill : allSkills) {
                // Part 3 — Cooldown Awareness
                if (ElementSkillCooldownManager.isOnCooldown(caster, skill.getId())) {
                    continue; // Skip skills on cooldown
                }

                // Part 4 — Resource Awareness (Mana & Stamina placeholder / capability integration)
                if (skill.getManaCost() > 1000.0) { // Reject impossible cost
                    continue;
                }

                // Part 5 — Range Evaluation
                double distScore = calculateDistanceScore(caster, target, skill, profile);
                if (distScore <= 0.0) {
                    continue; // Out of range or invalid target distance
                }

                // Part 6 & 9 — Element & Reaction / Combo Awareness
                double reactionScore = calculateReactionScore(target, skill, profile);

                // Part 7 — Resistance Awareness
                double resScore = calculateResistanceScore(target, skill);

                // Part 8 — Memory System Bonus/Penalty
                ElementSkillMemory.MemoryEntry mem = ElementSkillMemory.getMemory(caster.getUUID(), skill.getId());
                double memScore = mem.calculateMemoryMultiplier();

                // Part 11 — Threat Evaluation
                double threatScore = calculateThreatScore(caster, skill, profile);

                // Weighted total sum calculation
                double total = (distScore * 0.2) + (reactionScore * 0.3) + (resScore * 0.2) + (memScore * 0.15) + (threatScore * 0.15);
                total *= profile.aggression();

                // Apply slight randomness variation
                if (profile.randomness() > 0.0) {
                    total += (Math.random() - 0.5) * profile.randomness();
                }

                scores.add(new ElementSkillScore(skill, distScore, 1.0, 1.0, reactionScore, resScore, memScore, threatScore, total));
            }
        }

        Collections.sort(scores);

        long durationNanos = System.nanoTime() - startNanos;

        ElementDebugManager.recordTraceStage(
                caster.getUUID(),
                "Skill Evaluation",
                "Evaluated " + scores.size() + " available skills in " + (durationNanos / 1_000_000.0) + "ms",
                durationNanos
        );

        return Collections.unmodifiableList(scores);
    }

    private static double calculateDistanceScore(LivingEntity caster, LivingEntity target, ElementSkill skill, SkillAiProfile profile) {
        if (target == null) return 1.0;
        double dist = caster.distanceTo(target);

        double maxRange = skill.getRange() > 0.0 ? skill.getRange() : 16.0;
        if (dist > maxRange) return 0.0;

        double idealRange = profile.preferredRange() > 0.0 ? profile.preferredRange() : (maxRange * 0.7);
        double delta = Math.abs(dist - idealRange);

        return Math.max(0.1, 1.0 - (delta / maxRange));
    }

    private static double calculateReactionScore(LivingEntity target, ElementSkill skill, SkillAiProfile profile) {
        if (target == null) return 1.0;

        ElementStorage storage = ElementStorageManager.get(target.getUUID());
        if (storage == null || storage.isEmpty()) return 1.0;

        double bonus = 1.0;

        for (ElementAffliction existing : storage.getAllAfflictions()) {
            List<ReactionDefinition> reactions = ReactionRegistry.lookup(existing.getElementId(), skill.getElementId());
            if (!reactions.isEmpty()) {
                bonus += 0.8 * profile.comboWeight(); // Heavy combo bonus for matching elements!
            }
        }
        return bonus;
    }

    private static double calculateResistanceScore(LivingEntity target, ElementSkill skill) {
        if (target == null) return 1.0;

        float mult = ResistanceManager.calculateMultiplier(target, skill.getElementId());
        // Higher multiplier = target is vulnerable (increase score); lower multiplier = resistant (decrease score)
        return Math.max(0.1, mult);
    }

    private static double calculateThreatScore(LivingEntity caster, ElementSkill skill, SkillAiProfile profile) {
        float hpRatio = caster.getHealth() / caster.getMaxHealth();

        if (hpRatio < profile.retreatHp()) { // Health is below retreat threshold
            // Prefer support, healing or escape skills
            if (skill.getRadius() > 4.0 || skill.getBaseDamage() <= 0.0) {
                return 1.8 * profile.healWeight();
            }
        }
        return 1.0;
    }
}
