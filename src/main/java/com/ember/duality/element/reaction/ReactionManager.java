package com.ember.duality.element.reaction;

import com.ember.duality.element.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative manager responsible for monitoring elemental applications,
 * evaluating reaction rules, enforcing cooldowns, executing reaction logic,
 * and processing elemental consumption.
 */
@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ReactionManager {

    private static final Map<UUID, Map<ResourceLocation, Long>> COOLDOWNS = new ConcurrentHashMap<>();

    private ReactionManager() {}

    @SubscribeEvent
    public static void onElementApplied(ElementEvents.ElementApplied event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;

        AfflictionSnapshot incoming = event.getSnapshot();
        if (incoming == null) return;

        UUID uuid = entity.getUUID();
        ElementStorage storage = ElementStorageManager.get(uuid);
        if (storage == null || storage.isEmpty()) return;

        long currentGameTime = entity.level().getGameTime();

        // Evaluate incoming element against existing active afflictions.
        // Iterate a snapshot: getAllAfflictions() is an unmodifiable *view* over the backing map,
        // and the reactions below consume elements through ElementManager.removeElement /
        // applyElement. Mutating the map while a live iterator is open throws
        // ConcurrentModificationException on the next step.
        for (ElementAffliction existing : new ArrayList<>(storage.getAllAfflictions())) {
            // A reaction earlier in this loop may already have consumed this element.
            if (!storage.hasAffliction(existing.getElementId())) {
                continue;
            }

            // Do not react an element with itself unless explicit
            if (existing.getElementId().equals(incoming.elementId())) {
                continue;
            }

            List<ReactionDefinition> matches = ReactionRegistry.lookup(incoming.elementId(), existing.getElementId());
            if (matches.isEmpty()) continue;

            for (ReactionDefinition reaction : matches) {
                long rxStart = System.nanoTime();
                try (var scope = com.ember.duality.element.debug.ElementProfiler.profile(com.ember.duality.element.debug.ElementProfiler.Operation.REACTION_EXECUTION)) {
                // Check cooldown & reaction rules (resistance, immunity, blacklist)
                if (isCoolingDown(uuid, reaction.getId(), currentGameTime) ||
                    !com.ember.duality.element.resistance.ReactionRules.canReact(entity, reaction)) {
                    continue;
                }

                // Build context
                ReactionContext context = new ReactionContext(
                        entity,
                        existing,
                        incoming,
                        storage,
                        currentGameTime,
                        event.getSource()
                );

                // Phase 1: Pre-reaction event (Cancelable)
                ReactionEvents.ReactionPreEvent preEvent = new ReactionEvents.ReactionPreEvent(entity, reaction, context);
                if (MinecraftForge.EVENT_BUS.post(preEvent)) {
                    continue; // Skip cancelled reaction
                }

                // Phase 2: Execution
                ReactionExecutor executor = reaction.getExecutor();
                ReactionResult result = executor.execute(context);

                if (!result.triggered()) {
                    continue; // Reaction skipped by executor
                }

                executor.onTriggered(context, result);
                MinecraftForge.EVENT_BUS.post(new ReactionEvents.ReactionTriggeredEvent(entity, reaction, result));

                long rxDur = System.nanoTime() - rxStart;
                com.ember.duality.element.debug.ElementDebugManager.recordTraceStage(uuid, "Reaction", "Triggered " + reaction.getId(), rxDur);

                // Execute reaction gameplay effects
                if (result.effects() != null && !result.effects().isEmpty()) {
                    com.ember.duality.element.reaction.effect.ReactionEffectContext effectContext =
                            new com.ember.duality.element.reaction.effect.ReactionEffectContext(entity, context, reaction, result, currentGameTime);
                    com.ember.duality.element.reaction.effect.ReactionEffectExecutor.executeEffects(entity, result.effects(), effectContext);
                }

                // Phase 3: Elemental consumption
                ResourceLocation primaryElementId;
                ResourceLocation secondaryElementId;

                if (incoming.elementId().equals(reaction.getPrimaryElement())) {
                    primaryElementId = incoming.elementId();
                    secondaryElementId = existing.getElementId();
                } else {
                    primaryElementId = existing.getElementId();
                    secondaryElementId = incoming.elementId();
                }

                // Dispatch network notification to tracking clients for visuals/particles/HUD
                if (com.ember.duality.element.ElementConfig.enableReactionPackets.get()) {
                    com.ember.duality.element.network.ElementNetwork.sendTracking(
                            entity,
                            new com.ember.duality.element.network.ReactionTriggeredPacket(
                                    entity.getId(),
                                    reaction.getId(),
                                    primaryElementId,
                                    secondaryElementId,
                                    result.metadata()
                            )
                    );
                }

                boolean shouldRemovePrimary = result.consumePrimary() || reaction.isRemovePrimary();
                boolean shouldRemoveSecondary = result.consumeSecondary() || reaction.isRemoveSecondary();

                if (shouldRemovePrimary) {
                    ElementManager.removeElement(entity, primaryElementId, ElementEvents.RemovalReason.REPLACEMENT);
                }

                if (shouldRemoveSecondary) {
                    ElementManager.removeElement(entity, secondaryElementId, ElementEvents.RemovalReason.REPLACEMENT);
                }

                if (shouldRemovePrimary || shouldRemoveSecondary || result.stateChanged()) {
                    ElementStorageManager.markDirty(uuid);
                }

                executor.onFinished(context, result);
                MinecraftForge.EVENT_BUS.post(new ReactionEvents.ReactionFinishedEvent(entity, reaction, result));

                // Notify Chain Reaction Engine
                com.ember.duality.element.reaction.chain.ChainReactionManager.onReactionTriggered(entity, context, reaction, result);

                // Set cooldown
                if (reaction.getCooldownTicks() > 0) {
                    setCooldown(uuid, reaction.getId(), currentGameTime + reaction.getCooldownTicks());
                }

                // If either element was consumed, break early to prevent invalid multi-reacts in one frame
                if (shouldRemovePrimary || shouldRemoveSecondary) {
                    break;
                }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() != null) {
            COOLDOWNS.remove(event.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof LivingEntity entity) {
            COOLDOWNS.remove(entity.getUUID());
        }
    }

    public static boolean isCoolingDown(UUID entityUuid, ResourceLocation reactionId, long currentTime) {
        Map<ResourceLocation, Long> entityCooldowns = COOLDOWNS.get(entityUuid);
        if (entityCooldowns == null) return false;
        Long readyTime = entityCooldowns.get(reactionId);
        return readyTime != null && currentTime < readyTime;
    }

    private static void setCooldown(UUID entityUuid, ResourceLocation reactionId, long readyTime) {
        COOLDOWNS.computeIfAbsent(entityUuid, k -> new ConcurrentHashMap<>()).put(reactionId, readyTime);
    }
}
