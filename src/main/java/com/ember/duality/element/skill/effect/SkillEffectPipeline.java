package com.ember.duality.element.skill.effect;

import com.ember.duality.element.debug.ElementDebugManager;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Sequential effect pipeline executing an ordered series of {@link SkillEffect} steps across targeted entities.
 */
public final class SkillEffectPipeline {

    private final List<SkillEffect> effects;

    public SkillEffectPipeline(@Nonnull List<SkillEffect> effects) {
        Objects.requireNonNull(effects, "Effects list cannot be null");
        this.effects = Collections.unmodifiableList(new ArrayList<>(effects));
    }

    @Nonnull
    public List<SkillEffect> getEffects() {
        return effects;
    }

    @Nonnull
    public SkillExecutionReport execute(@Nonnull ElementSkillContext context, @Nonnull ElementSkill skill, @Nonnull List<LivingEntity> targets) {
        long startNanos = System.nanoTime();
        int successCount = 0;
        int failCount = 0;
        boolean fatal = false;
        List<String> warnings = new ArrayList<>();
        List<LivingEntity> affected = new ArrayList<>();

        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.SKILL_PIPELINE)) {

            for (LivingEntity target : targets) {
                if (target == null || !target.isAlive()) {
                    warnings.add("Skipped null or dead target entity.");
                    continue;
                }

                for (SkillEffect effect : effects) {
                    long effectStart = System.nanoTime();
                    try (var effectScope = ElementProfiler.profile(ElementProfiler.Operation.EFFECT_EXECUTION)) {
                        boolean ok = effect.execute(context, skill, target);
                        long effectDur = System.nanoTime() - effectStart;

                        if (context.caster() != null) {
                            ElementDebugManager.recordTraceStage(
                                    context.caster().getUUID(),
                                    "Effect Execution",
                                    "Effect " + effect.getType() + " on " + target.getName().getString() + (ok ? " [SUCCESS]" : " [FAIL]"),
                                    effectDur
                            );
                        }

                        if (ok) {
                            successCount++;
                            if (!affected.contains(target)) affected.add(target);
                        } else {
                            failCount++;
                            warnings.add("Effect " + effect.getType() + " failed on target " + target.getUUID());
                            if (effect.isFatalOnFailure()) {
                                fatal = true;
                                break;
                            }
                        }
                    }
                }
                if (fatal) break;
            }
        }

        long durationNanos = System.nanoTime() - startNanos;

        if (context.caster() != null) {
            ElementDebugManager.recordTraceStage(
                    context.caster().getUUID(),
                    "Effect Pipeline",
                    "Completed pipeline with " + successCount + " successes, " + failCount + " failures",
                    durationNanos
            );
        }

        return new SkillExecutionReport(successCount, failCount, affected, durationNanos, warnings, fatal);
    }
}
