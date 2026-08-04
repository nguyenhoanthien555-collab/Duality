package com.ember.duality.element.ai.behavior;

import com.ember.duality.element.ai.ElementAiManager;
import com.ember.duality.element.ai.ElementAiMemory;
import com.ember.duality.element.ai.ElementDecision;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manager handling behavior profile lookup, cooldown & combo strategies, AI execution delegation, and failure recovery.
 */
public final class ElementBehaviorManager {

    private static final Map<UUID, ResourceLocation> ASSIGNED_PROFILES = new ConcurrentHashMap<>();

    private ElementBehaviorManager() {}

    public static void setProfile(@Nonnull Mob mob, @Nonnull ResourceLocation profileId) {
        if (mob == null || profileId == null) return;
        ElementBehaviorProfile oldProf = getProfile(mob);
        ASSIGNED_PROFILES.put(mob.getUUID(), profileId);
        ElementBehaviorProfile newProf = getProfile(mob);

        MinecraftForge.EVENT_BUS.post(new ElementBehaviorEvents.BehaviorProfileChangedEvent(mob, oldProf, newProf));
    }

    @Nonnull
    public static ElementBehaviorProfile getProfile(@Nonnull Mob mob) {
        if (mob == null) return BuiltInBehaviorProfiles.BALANCED;
        ResourceLocation id = ASSIGNED_PROFILES.get(mob.getUUID());
        if (id == null) {
            // Auto-assign BOSS profile for boss entities, otherwise BALANCED
            return mob.getType().getCategory().isFriendly() ? BuiltInBehaviorProfiles.SUPPORT : BuiltInBehaviorProfiles.BALANCED;
        }
        return BuiltInBehaviorProfiles.get(id);
    }

    public static boolean executeDecision(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull ElementDecision decision) {
        if (mob == null || target == null || decision == null || mob.level().isClientSide()) {
            return false;
        }

        ElementBehaviorProfile profile = getProfile(mob);
        ElementAiMemory memory = ElementAiManager.getMemory(mob.getUUID());
        long now = mob.level().getGameTime();

        // Check Cooldown Strategy
        if (!ElementCooldownStrategy.isElementReady(memory, decision.elementId(), now)) {
            return false;
        }

        // Fire Cancelable BehaviorExecutionEvent
        ElementBehaviorEvents.BehaviorExecutionEvent execEvent = new ElementBehaviorEvents.BehaviorExecutionEvent(mob, target, decision, profile);
        if (MinecraftForge.EVENT_BUS.post(execEvent)) {
            return false;
        }

        // Delegate to AI Executor
        boolean success = ElementAiExecutor.execute(mob, target, decision);

        if (success) {
            memory.recordSuccess(decision.elementId());
            ElementCooldownStrategy.applyCooldown(memory, decision.elementId(), now, 20);
            MinecraftForge.EVENT_BUS.post(new ElementBehaviorEvents.BehaviorExecutedEvent(mob, target, decision));
        } else {
            memory.recordFailure(decision.elementId());
            MinecraftForge.EVENT_BUS.post(new ElementBehaviorEvents.BehaviorFailedEvent(mob, target, decision, "Application rejected by manager"));
        }

        return success;
    }

    public static void clear(@Nonnull UUID uuid) {
        ASSIGNED_PROFILES.remove(uuid);
    }
}
