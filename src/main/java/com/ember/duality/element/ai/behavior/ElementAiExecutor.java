package com.ember.duality.element.ai.behavior;

import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementDefinition;
import com.ember.duality.element.ElementManager;
import com.ember.duality.element.ElementRegistry;
import com.ember.duality.element.ai.ElementDecision;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import javax.annotation.Nonnull;

/**
 * Server-side AI executor executing the selected {@link ElementDecision} on a target entity.
 */
public final class ElementAiExecutor {

    private ElementAiExecutor() {}

    public static boolean execute(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull ElementDecision decision) {
        if (!canExecute(mob, target, decision)) {
            return false;
        }

        ElementDefinition def = ElementRegistry.get(decision.elementId());
        if (def == null) return false;

        return executeElement(mob, target, decision, def);
    }

    public static boolean canExecute(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull ElementDecision decision) {
        return mob != null && target != null && decision != null && mob.isAlive() && target.isAlive() && !mob.level().isClientSide();
    }

    public static boolean executeElement(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull ElementDecision decision, @Nonnull ElementDefinition def) {
        return ElementManager.applyElement(
                target,
                def.getId(),
                def.getDefaultDuration(),
                1,
                AfflictionSource.ability(mob.getUUID(), def.getId())
        );
    }

    public static boolean executeReaction(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull ElementDecision decision) {
        return execute(mob, target, decision);
    }

    public static boolean executeFallback(@Nonnull Mob mob, @Nonnull LivingEntity target) {
        // Fallback execution when primary decisions fail
        return false;
    }
}
