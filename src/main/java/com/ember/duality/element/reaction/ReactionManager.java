package com.ember.duality.element.reaction;

import com.ember.duality.Duality;
import com.ember.duality.element.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative manager responsible for monitoring elemental applications,
 * evaluating reaction rules, enforcing cooldowns, executing reaction logic,
 * and processing elemental consumption.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ReactionManager {

    private static final Map<UUID, Map<ResourceLocation, Long>> COOLDOWNS = new ConcurrentHashMap<>();
    private static final Set<UUID> PROCESSING_ENTITIES = ConcurrentHashMap.newKeySet();

    private ReactionManager() {}

    @SubscribeEvent
    public static void onElementApplied(ElementEvents.ElementApplied event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        AfflictionSnapshot incoming = event.getSnapshot();
        if (incoming == null) return;
        processReactions(entity, incoming, event.getSource());
    }

    @SubscribeEvent
    public static void onElementRefreshed(ElementEvents.ElementRefreshed event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        AfflictionSnapshot incoming = event.getNewSnapshot();
        if (incoming == null) return;
        processReactions(entity, incoming, event.getSource());
    }

    private static void processReactions(LivingEntity entity, AfflictionSnapshot incoming, AfflictionSource source) {
        UUID uuid = entity.getUUID();
        ElementStorage storage = ElementStorageManager.get(uuid);
        if (storage == null || storage.size() < 2) {
            return;
        }
        if (!PROCESSING_ENTITIES.add(uuid)) {
            return; // Prevent recursive re-entrant reaction evaluation on the same entity
        }
        try {
            long currentGameTime = entity.level().getGameTime();

            // Evaluate incoming element against existing active afflictions.
            // getAllAfflictions() already returns a fresh ArrayList snapshot, preventing CME when reactions mutate storage.
            for (ElementAffliction existing : storage.getAllAfflictions()) {
                // If the incoming element was consumed or cancelled by a prior reaction, stop processing
                if (!storage.hasAffliction(incoming.elementId())) {
                    break;
                }

            // A reaction earlier in this loop may already have consumed this existing element
            if (!storage.hasAffliction(existing.getElementId())) {
                continue;
            }

            // Do not react an element with itself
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
                        source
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
                    if (result.cancelIncoming()) {
                        ElementManager.removeElement(entity, incoming.elementId(), ElementEvents.RemovalReason.REPLACEMENT);
                        break;
                    }
                    continue; // Reaction skipped by executor
                }

                // Stamp cooldown immediately upon trigger — before effects, packets, removals, or chains run —
                // matching ChainReactionManager so no re-entrant callback or exception can bypass it.
                applyCooldown(uuid, reaction, currentGameTime);

                executor.onTriggered(context, result);
                MinecraftForge.EVENT_BUS.post(new ReactionEvents.ReactionTriggeredEvent(entity, reaction, result));

                com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=REACTION_RESULT reaction={} target={} incoming={} existing={} result={} consumedPrimary={} consumedSecondary={} packetSent=true",
                        reaction.getId(), entity.getUUID(), incoming.elementId(), existing.getElementId(),
                        result.triggered() ? "TRIGGERED" : "SKIPPED", reaction.isRemovePrimary() || result.consumePrimary(), reaction.isRemoveSecondary() || result.consumeSecondary());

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

                // Dispatch network notification to tracking clients (and self) for visuals/particles/HUD
                if (entity.isAlive() && (com.ember.duality.element.ElementConfig.enableReactionPackets == null || com.ember.duality.element.ElementConfig.enableReactionPackets.get())) {
                    com.ember.duality.element.network.ElementNetwork.sendTrackingAndSelf(
                            entity,
                            new com.ember.duality.element.network.ReactionTriggeredPacket(
                                    entity.getId(),
                                    entity.getX(),
                                    entity.getY(),
                                    entity.getZ(),
                                    reaction.getId(),
                                    primaryElementId,
                                    secondaryElementId,
                                    result.metadata()
                            )
                    );
                }

                if (result.cancelIncoming()) {
                    ElementManager.removeElement(entity, incoming.elementId(), ElementEvents.RemovalReason.REPLACEMENT);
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

                // Notify Chain Reaction Engine only while target is still alive
                if (entity.isAlive()) {
                    com.ember.duality.element.reaction.chain.ChainReactionManager.onReactionTriggered(entity, context, reaction, result);
                }

                // If either element was consumed or cancelled, break early to prevent invalid multi-reacts in one frame
                if (shouldRemovePrimary || shouldRemoveSecondary || result.cancelIncoming()) {
                    break;
                }
                }
            }
        }
        } finally {
            PROCESSING_ENTITIES.remove(uuid);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() == null || event.getEntity().level().isClientSide()) return;
        UUID uuid = event.getEntity().getUUID();
        COOLDOWNS.remove(uuid);
        PROCESSING_ENTITIES.remove(uuid);
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide()) return;
        UUID uuid = entity.getUUID();
        COOLDOWNS.remove(uuid);
        PROCESSING_ENTITIES.remove(uuid);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        COOLDOWNS.clear();
        PROCESSING_ENTITIES.clear();
    }

    public static boolean isCoolingDown(UUID entityUuid, ResourceLocation reactionId, long currentTime) {
        Map<ResourceLocation, Long> entityCooldowns = COOLDOWNS.get(entityUuid);
        if (entityCooldowns == null) return false;
        Long readyTime = entityCooldowns.get(reactionId);
        return readyTime != null && currentTime < readyTime;
    }

    /**
     * Starts {@code reaction}'s cooldown on {@code entityUuid}, or does nothing if it declares none.
     *
     * <p>Public because the chain engine fires reactions too. {@code ChainReactionManager.executeFollowUp}
     * used to run an executor without ever reading or writing this map, which made a chain a way to have
     * a reaction for free: the primary hit paid its cooldown, every follow-up in the chain did not, and a
     * chain rule that led back toward its own start could re-fire a reaction that was still cooling down.
     * Handing the chain engine this method rather than its own copy of the arithmetic keeps one owner of
     * the cooldown map — the {@code cooldownTicks > 0} guard included, so a zero-cooldown reaction is not
     * stamped with a ready-time equal to now and then read back as cooling down on the same tick.
     */
    public static void applyCooldown(UUID entityUuid, ReactionDefinition reaction, long currentTime) {
        if (entityUuid == null || reaction == null || reaction.getCooldownTicks() <= 0) return;
        setCooldown(entityUuid, reaction.getId(), currentTime + reaction.getCooldownTicks());
    }

    private static void setCooldown(UUID entityUuid, ResourceLocation reactionId, long readyTime) {
        COOLDOWNS.computeIfAbsent(entityUuid, k -> new ConcurrentHashMap<>()).put(reactionId, readyTime);
    }
}
