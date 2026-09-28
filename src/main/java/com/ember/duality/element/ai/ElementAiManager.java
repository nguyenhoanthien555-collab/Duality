package com.ember.duality.element.ai;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementDefinition;
import com.ember.duality.element.ElementRegistry;
import com.ember.duality.element.ElementStorageManager;
import com.ember.duality.element.resistance.ResistanceManager;
import com.ember.duality.element.resistance.ResistanceProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative manager coordinating elemental AI evaluations, decision memory tracking,
 * rate-limited mob tick updates, and Forge event dispatches.
 */
@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ElementAiManager {

    private static final Map<UUID, ElementAiMemory> MEMORY_CACHE = new ConcurrentHashMap<>();

    private ElementAiManager() {}

    @Nonnull
    public static ElementAiMemory getMemory(@Nonnull UUID mobUuid) {
        return MEMORY_CACHE.computeIfAbsent(mobUuid, k -> new ElementAiMemory());
    }

    public static void forget(@Nonnull UUID mobUuid) {
        MEMORY_CACHE.remove(mobUuid);
    }

    @Nonnull
    public static List<ElementDecision> evaluate(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull Collection<ResourceLocation> availableElements) {
        if (mob == null || target == null || availableElements == null || availableElements.isEmpty()) {
            return Collections.emptyList();
        }

        long aiStart = System.nanoTime();
        try (var scope = com.ember.duality.element.debug.ElementProfiler.profile(com.ember.duality.element.debug.ElementProfiler.Operation.AI_EVALUATION)) {
        ResistanceProfile targetProfile = ResistanceManager.getProfile(target);
        ElementAiContext context = new ElementAiContext(
                mob,
                target,
                ElementStorageManager.get(mob.getUUID()),
                ElementStorageManager.get(target.getUUID()),
                targetProfile,
                mob.level().getDifficulty(),
                mob.getRandom(),
                mob.level().getGameTime()
        );

        List<ElementDecision> decisions = ElementDecisionEvaluator.evaluate(context, availableElements);
        long aiDur = System.nanoTime() - aiStart;
        if (!decisions.isEmpty()) {
            com.ember.duality.element.debug.ElementDebugManager.recordTraceStage(mob.getUUID(), "AI Decision", "Evaluated " + decisions.size() + " decisions, top=" + decisions.get(0).elementId(), aiDur);
        }
        return decisions;
        }
    }

    @Nullable
    public static ElementDecision chooseBest(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull Collection<ResourceLocation> availableElements) {
        List<ElementDecision> decisions = evaluate(mob, target, availableElements);
        if (decisions.isEmpty()) return null;

        for (ElementDecision decision : decisions) {
            ElementAiEvents.ElementDecisionEvent event = new ElementAiEvents.ElementDecisionEvent(mob, target, decision);
            if (!MinecraftForge.EVENT_BUS.post(event)) {
                // Decision accepted
                ElementAiMemory memory = getMemory(mob.getUUID());
                memory.setLastElement(decision.elementId());
                memory.setLastDecisionTime(mob.level().getGameTime());

                MinecraftForge.EVENT_BUS.post(new ElementAiEvents.ElementChosenEvent(mob, target, decision));

                // Delegate execution to ElementBehaviorManager
                com.ember.duality.element.ai.behavior.ElementBehaviorManager.executeDecision(mob, target, decision);
                return decision;
            }
        }
        return null;
    }

    public static void tick(@Nonnull Mob mob) {
        if (mob == null || mob.level().isClientSide() || !mob.isAlive()) return;
        if (!com.ember.duality.element.skill.ElementSkillUser.isSkillUser(mob)) return;

        boolean enabled = ElementConfig.enableElementAI != null ? ElementConfig.enableElementAI.get() : true;
        if (!enabled) return;

        int interval = ElementConfig.decisionInterval != null ? ElementConfig.decisionInterval.get() : 10;
        long now = mob.level().getGameTime();
        if (now % interval != 0) return;

        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return;

        // Default evaluation against all registered elements if available
        List<ResourceLocation> registeredElements = new ArrayList<>();
        for (ElementDefinition def : ElementRegistry.getAll()) {
            registeredElements.add(def.getId());
        }

        chooseBest(mob, target, registeredElements);
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (event.getEntity() instanceof Mob mob && !mob.level().isClientSide()) {
            tick(mob);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() != null) {
            forget(event.getEntity().getUUID());
            com.ember.duality.element.ai.behavior.ElementBehaviorManager.clear(event.getEntity().getUUID());
            com.ember.duality.element.ai.skill.ElementSkillMemory.clear(event.getEntity().getUUID());
            com.ember.duality.element.ai.skill.ElementSkillBrain.forget(event.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getEntity() != null) {
            forget(event.getEntity().getUUID());
            com.ember.duality.element.ai.behavior.ElementBehaviorManager.clear(event.getEntity().getUUID());
            com.ember.duality.element.ai.skill.ElementSkillMemory.clear(event.getEntity().getUUID());
            com.ember.duality.element.ai.skill.ElementSkillBrain.forget(event.getEntity().getUUID());
        }
    }
}
