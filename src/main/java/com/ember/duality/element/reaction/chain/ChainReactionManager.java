package com.ember.duality.element.reaction.chain;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.ElementStorageManager;
import com.ember.duality.element.network.ElementNetwork;
import com.ember.duality.element.network.ReactionTriggeredPacket;
import com.ember.duality.element.reaction.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative manager responsible for triggering, tracking, and executing chain reactions.
 * Features cycle protection, depth limiting, activation caps, branching priority, and tick-delayed scheduling.
 */
@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ChainReactionManager {

    private static final Map<UUID, Set<UUID>> ACTIVE_CHAINS_PER_ENTITY = new ConcurrentHashMap<>();
    private static final Map<UUID, ChainState> ACTIVE_CHAINS = new ConcurrentHashMap<>();
    private static final List<DelayedChainTask> DELAYED_TASKS = new ArrayList<>();

    private ChainReactionManager() {}

    private static class ChainState {
        final UUID chainId;
        final UUID entityUuid;
        final Set<ResourceLocation> visitedReactions = new HashSet<>();
        int activationCount = 0;
        boolean terminated = false;

        ChainState(UUID chainId, UUID entityUuid) {
            this.chainId = chainId;
            this.entityUuid = entityUuid;
        }
    }

    private record DelayedChainTask(
            UUID targetUuid,
            ResourceKey<Level> dimensionKey,
            AfflictionSource source,
            ReactionResult result,
            ChainReactionNode currentNode,
            ChainReactionRule rule,
            long executeAtTime
    ) {}

    /**
     * Entry point invoked after a primary reaction successfully triggers on an entity.
     */
    public static void onReactionTriggered(LivingEntity entity, ReactionContext context, ReactionDefinition reaction, ReactionResult result) {
        if (entity == null || entity.level().isClientSide() || reaction == null || result == null || !result.triggered()) {
            return;
        }

        UUID chainId = UUID.randomUUID();
        ChainReactionNode rootNode = new ChainReactionNode(reaction, 0, chainId, null, result.metadata());

        // Pre-event (Cancelable)
        ChainReactionEvents.ChainReactionStartedEvent startEvent = new ChainReactionEvents.ChainReactionStartedEvent(entity, chainId, rootNode);
        if (MinecraftForge.EVENT_BUS.post(startEvent)) {
            return;
        }

        ChainState state = new ChainState(chainId, entity.getUUID());
        state.visitedReactions.add(reaction.getId());
        state.activationCount++;
        ACTIVE_CHAINS.put(chainId, state);
        ACTIVE_CHAINS_PER_ENTITY.computeIfAbsent(entity.getUUID(), k -> ConcurrentHashMap.newKeySet()).add(chainId);

        processChainStep(entity, context, result, rootNode, state);

        // The chain terminates once, when its whole tree is exhausted: after the synchronous expansion
        // returns here, and again after the last delayed branch runs (see onServerTick). maybeTerminate
        // is a no-op while any delayed branch of this chain is still queued, so a chain with deferred
        // links finishes exactly once, when the last of them has fired - not per-branch, not per-leaf.
        maybeTerminate(entity, state);
    }

    private static void processChainStep(LivingEntity entity, ReactionContext context, ReactionResult previousResult, ChainReactionNode currentNode, ChainState state) {
        int maxDepth = ElementConfig.maxChainDepth != null ? ElementConfig.maxChainDepth.get() : 8;
        int maxActivations = ElementConfig.maxChainActivations != null ? ElementConfig.maxChainActivations.get() : 32;

        // Depth, activation cap and a leaf with no follow-ups all stop expanding *this* branch; none of
        // them terminates the chain, because sibling branches and queued delayed links may still be live.
        // Termination is centralized in maybeTerminate, called once the whole tree has unwound.
        if (currentNode.depth() >= maxDepth) {
            return;
        }

        if (state.activationCount >= maxActivations) {
            return;
        }

        List<ChainReactionRule> followUps = ChainReactionRegistry.lookup(currentNode.reaction().getId());
        if (followUps.isEmpty()) {
            return;
        }

        for (ChainReactionRule rule : followUps) {
            if (rule == null) continue;
            if (state.activationCount >= maxActivations) {
                return;
            }

            // Probability check
            if (rule.getProbability() < 1.0f && entity.getRandom().nextFloat() > rule.getProbability()) {
                continue;
            }

            // Cycle protection
            if (!rule.isAllowRepeat() && state.visitedReactions.contains(rule.getNextReactionId())) {
                continue;
            }

            ReactionDefinition nextDefinition = ReactionRegistry.get(rule.getNextReactionId());
            if (nextDefinition == null) {
                continue;
            }

            // Schedule delayed execution or execute immediately
            if (rule.getDelayTicks() > 0) {
                long executeTime = entity.level().getGameTime() + rule.getDelayTicks();
                AfflictionSource taskSource = context.source() != null ? context.source() : AfflictionSource.unknown();
                synchronized (DELAYED_TASKS) {
                    if (DELAYED_TASKS.size() < 512) {
                        state.activationCount++;
                        DELAYED_TASKS.add(new DelayedChainTask(
                                entity.getUUID(),
                                entity.level().dimension(),
                                taskSource,
                                previousResult,
                                currentNode,
                                rule,
                                executeTime
                        ));
                    }
                }
            } else {
                executeFollowUp(entity, context, previousResult, currentNode, rule, nextDefinition, state);
            }
        }
    }

    private static void executeFollowUp(LivingEntity entity, ReactionContext context, ReactionResult previousResult, ChainReactionNode parentNode, ChainReactionRule rule, ReactionDefinition nextDefinition, ChainState state) {
        if (!entity.isAlive()) {
            // The chain stops expanding on a dead target; its state is torn down centrally
            // (LivingDeathEvent cleanup, or the root/delayed maybeTerminate as the stack unwinds).
            return;
        }

        long now = entity.level().getGameTime();
        UUID uuid = entity.getUUID();

        // A follow-up is a reaction, and it has to pay what a reaction pays. Neither of these checks was
        // here: a chain ran its executor directly, so a chain step could land a reaction on an entity that
        // is immune to one of its elements, or that has the exact same reaction still on cooldown from the
        // hit that started the chain. Both are refused rather than terminating the chain, because a single
        // blocked branch is not a reason to abandon the rest of the tree.
        if (!com.ember.duality.element.resistance.ReactionRules.canReact(entity, nextDefinition)) {
            return;
        }
        if (ReactionManager.isCoolingDown(uuid, nextDefinition.getId(), now)) {
            return;
        }

        state.visitedReactions.add(nextDefinition.getId());
        state.activationCount++;

        ChainReactionNode nextNode = new ChainReactionNode(nextDefinition, parentNode.depth() + 1, state.chainId, nextDefinition.getPrimaryElement(), new CompoundTag());
        ChainReactionContext chainContext = new ChainReactionContext(entity, context, previousResult, nextNode, now);

        // The follow-up runs against its OWN element pair, not the parent reaction's. The parent context
        // described the pair that started the chain; running nextDefinition's executor against it made a
        // follow-up read the wrong elements' intensity/source and consume the wrong auras. Build a context
        // for nextDefinition: real afflictions where the entity carries them, minimal synthetic ones where
        // it does not (a combo cascade is a scripted payoff, so the follow-up fires whether or not its
        // elements are still present).
        ReactionContext followUpContext = buildFollowUpContext(entity, context, nextDefinition, now);

        // Execute next reaction
        ReactionExecutor executor = nextDefinition.getExecutor();
        ReactionResult result = executor.execute(followUpContext);
        MinecraftForge.EVENT_BUS.post(new ChainReactionEvents.ChainReactionStepEvent(entity, chainContext, rule));

        if (result.triggered()) {
            // Stamped before the effects run, so a reaction whose own effects re-enter the element
            // pipeline cannot see itself as ready and fire a second time inside one chain step.
            ReactionManager.applyCooldown(uuid, nextDefinition, now);

            executor.onTriggered(followUpContext, result);
            MinecraftForge.EVENT_BUS.post(new ReactionEvents.ReactionTriggeredEvent(entity, nextDefinition, result));

            // Execute gameplay effects
            if (result.effects() != null && !result.effects().isEmpty()) {
                com.ember.duality.element.reaction.effect.ReactionEffectContext effectContext =
                        new com.ember.duality.element.reaction.effect.ReactionEffectContext(entity, followUpContext, nextDefinition, result, now);
                com.ember.duality.element.reaction.effect.ReactionEffectExecutor.executeEffects(entity, result.effects(), effectContext);
            }

            // Notify tracking clients so chained follow-ups render VFX and play audio
            if (ElementConfig.enableReactionPackets == null || ElementConfig.enableReactionPackets.get()) {
                ElementNetwork.sendTrackingAndSelf(
                        entity,
                        new ReactionTriggeredPacket(
                                entity.getId(),
                                entity.getX(),
                                entity.getY(),
                                entity.getZ(),
                                nextDefinition.getId(),
                                nextDefinition.getPrimaryElement(),
                                nextDefinition.getSecondaryElement(),
                                result.metadata()
                        )
                );
            }

            // Elemental consumption
            boolean shouldRemovePrimary = result.consumePrimary() || nextDefinition.isRemovePrimary();
            boolean shouldRemoveSecondary = result.consumeSecondary() || nextDefinition.isRemoveSecondary();

            if (shouldRemovePrimary) {
                com.ember.duality.element.ElementManager.removeElement(entity, nextDefinition.getPrimaryElement(), com.ember.duality.element.ElementEvents.RemovalReason.REPLACEMENT);
            }
            if (shouldRemoveSecondary) {
                com.ember.duality.element.ElementManager.removeElement(entity, nextDefinition.getSecondaryElement(), com.ember.duality.element.ElementEvents.RemovalReason.REPLACEMENT);
            }

            executor.onFinished(followUpContext, result);
            MinecraftForge.EVENT_BUS.post(new ReactionEvents.ReactionFinishedEvent(entity, nextDefinition, result));

            processChainStep(entity, followUpContext, result, nextNode, state);
        }
    }

    /**
     * Builds the {@link ReactionContext} a follow-up reaction executes against. The context must describe
     * the follow-up's own element pair; where the entity still carries those auras the live afflictions are
     * used, and where it does not minimal synthetic ones stand in so the executor sees the correct element
     * ids, source and game time. Storage and source are inherited from the parent context (both non-null).
     */
    private static ReactionContext buildPairContext(LivingEntity entity, ElementStorage storage, AfflictionSource source, ReactionDefinition def, long now) {
        ResourceLocation primary = def.getPrimaryElement();
        ResourceLocation secondary = def.getSecondaryElement();

        ElementAffliction existing = storage.getAffliction(primary);
        if (existing == null) {
            existing = new ElementAffliction(primary, 1, 1, 1, source, now, null);
        }

        ElementAffliction secondaryAffliction = storage.getAffliction(secondary);
        AfflictionSnapshot incoming = secondaryAffliction != null
                ? secondaryAffliction.createSnapshot()
                : new AfflictionSnapshot(secondary, 1, 1, 1, 1, source, now, null);

        return new ReactionContext(entity, existing, incoming, storage, now, source);
    }

    private static ReactionContext buildFollowUpContext(LivingEntity entity, ReactionContext parent, ReactionDefinition next, long now) {
        return buildPairContext(entity, parent.storage(), parent.source(), next, now);
    }

    /**
     * Terminates a chain if, and only if, none of its links are still queued for a later tick. Called at
     * the end of the synchronous expansion and after every delayed link fires, so a chain with deferred
     * links is finished by whichever call runs last - the one that leaves nothing pending.
     */
    private static void maybeTerminate(LivingEntity entity, ChainState state) {
        if (hasPendingDelayed(state.chainId)) {
            return;
        }
        terminateChain(entity, state, "Chain complete");
    }

    private static boolean hasPendingDelayed(UUID chainId) {
        synchronized (DELAYED_TASKS) {
            for (DelayedChainTask task : DELAYED_TASKS) {
                if (chainId.equals(task.currentNode().chainId())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void terminateChain(LivingEntity entity, ChainState state, String reason) {
        // Idempotent: a chain finishes exactly once, no matter how many branches unwind through here.
        if (state.terminated) {
            return;
        }
        state.terminated = true;

        ACTIVE_CHAINS.remove(state.chainId);
        Set<UUID> entityChains = ACTIVE_CHAINS_PER_ENTITY.get(entity.getUUID());
        if (entityChains != null) {
            entityChains.remove(state.chainId);
            if (entityChains.isEmpty()) {
                ACTIVE_CHAINS_PER_ENTITY.remove(entity.getUUID());
            }
        }
        MinecraftForge.EVENT_BUS.post(new ChainReactionEvents.ChainReactionFinishedEvent(entity, state.chainId, state.activationCount, reason));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        if (server == null) return;

        List<DelayedChainTask> dueTasks = new ArrayList<>();
        List<UUID> orphanedEntities = new ArrayList<>();
        synchronized (DELAYED_TASKS) {
            if (DELAYED_TASKS.isEmpty()) return;

            Iterator<DelayedChainTask> iterator = DELAYED_TASKS.iterator();
            while (iterator.hasNext()) {
                DelayedChainTask task = iterator.next();
                ServerLevel level = server.getLevel(task.dimensionKey());
                if (level == null) {
                    iterator.remove();
                    orphanedEntities.add(task.targetUuid());
                    continue;
                }
                if (level.getGameTime() >= task.executeAtTime()) {
                    iterator.remove();
                    dueTasks.add(task);
                }
            }
        }
        for (UUID orphanedUuid : orphanedEntities) {
            cleanupEntityData(orphanedUuid);
        }

        // Track the chains a due link touched so each is offered termination once, after the whole batch
        // ran. Terminating inside the loop could finish a chain while a sibling due link of the same chain
        // is still waiting its turn in this batch.
        Map<UUID, ChainState> touched = new HashMap<>();
        Map<UUID, LivingEntity> touchedEntities = new HashMap<>();
        for (DelayedChainTask task : dueTasks) {
            ChainState state = ACTIVE_CHAINS.get(task.currentNode().chainId());
            if (state == null) {
                continue;
            }
            ServerLevel level = server.getLevel(task.dimensionKey());
            if (level == null) {
                cleanupEntityData(task.targetUuid());
                continue;
            }
            if (!(level.getEntity(task.targetUuid()) instanceof LivingEntity target) || !target.isAlive()) {
                cleanupEntityData(task.targetUuid());
                continue;
            }
            ElementStorage storage = ElementStorageManager.get(task.targetUuid());
            if (storage == null) {
                cleanupEntityData(task.targetUuid());
                continue;
            }
            ReactionDefinition nextDef = ReactionRegistry.get(task.rule().getNextReactionId());
            if (nextDef != null) {
                long now = level.getGameTime();
                ReactionContext reconstructedParent = buildPairContext(
                        target, storage, task.source(), task.currentNode().reaction(), now);
                executeFollowUp(target, reconstructedParent, task.result(), task.currentNode(), task.rule(), nextDef, state);
                touched.putIfAbsent(state.chainId, state);
                touchedEntities.putIfAbsent(state.chainId, target);
            }
        }

        for (Map.Entry<UUID, ChainState> entry : touched.entrySet()) {
            ChainState state = entry.getValue();
            LivingEntity target = touchedEntities.get(entry.getKey());
            if (state != null && !state.terminated && target != null) {
                maybeTerminate(target, state);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() == null || event.getEntity().level().isClientSide()) return;
        cleanupEntityData(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide()) return;
        cleanupEntityData(entity.getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        synchronized (DELAYED_TASKS) {
            DELAYED_TASKS.clear();
        }
        ACTIVE_CHAINS.clear();
        ACTIVE_CHAINS_PER_ENTITY.clear();
    }

    private static void cleanupEntityData(UUID entityUuid) {
        synchronized (DELAYED_TASKS) {
            DELAYED_TASKS.removeIf(task -> entityUuid.equals(task.targetUuid()));
        }
        Set<UUID> chains = ACTIVE_CHAINS_PER_ENTITY.remove(entityUuid);
        if (chains != null) {
            for (UUID chainId : chains) {
                ACTIVE_CHAINS.remove(chainId);
            }
        }
    }
}
