package com.ember.duality.boss;

import com.ember.duality.Duality;
import com.ember.duality.codex.CodexAPI;
import com.ember.duality.codex.CodexDiscoveryState;
import com.ember.duality.progression.ProgressionManager;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.threat.ThreatTier;
import com.ember.duality.wardendragon.WardenDragonBossPhase;
import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Bridges {@link WardenDragonEntity} to Duality's Boss Framework ({@link BossManager} /
 * {@link BossRegistry}), Living Codex, and per-player first-kill tracking.
 *
 * <p>Binds {@code duality:warden_dragon} from {@code data/duality/content/bosses/warden_dragon.json},
 * so {@code BossAPI.isBoss}, {@code BossAPI.bindEncounter}, boss dialogue, music, loot beams,
 * {@link ProgressionManager} kill crediting, and Codex discoveries
 * ({@code warden_dragon_bestiary} on encounter, {@code warden_dragon_chronicle_first_kill} on
 * first kill) all fire cleanly.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class WardenDragonBossHandler {

    public static final ResourceLocation WARDEN_DRAGON_ID =
            new ResourceLocation(Duality.MOD_ID, "warden_dragon");

    public static final String CODEX_BESTIARY_ID = "warden_dragon_bestiary";
    public static final String CODEX_FIRST_KILL_ID = "warden_dragon_chronicle_first_kill";

    /** Persistent player NBT flag indicating Wave 2 first-kill reward has been claimed. */
    public static final String TAG_FIRST_KILL_CLAIMED = "duality_warden_dragon_first_kill_claimed";

    /** Persistent player NBT flag indicating the player has defeated the Warden Dragon at least once. */
    public static final String TAG_FIRST_KILL_RECORDED = "duality_warden_dragon_first_kill_recorded";

    /** Radius within which players are considered encounter participants on spawn / defeat. */
    private static final double PARTICIPANT_RADIUS_SQR = 96.0 * 96.0;

    private WardenDragonBossHandler() {
    }

    // ===== SPAWN DETECTION =====

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof WardenDragonEntity dragon)) return;

        registerOrRefresh(dragon);

        // Unlock bestiary entry on encounter for nearby players
        if (dragon.level() instanceof ServerLevel serverLevel) {
            for (ServerPlayer player : serverLevel.players()) {
                if (!player.isSpectator() && player.distanceToSqr(dragon) <= PARTICIPANT_RADIUS_SQR) {
                    unlockBestiaryOnEncounter(player);
                }
            }
        }
    }

    // ===== COMBAT TRACKING =====

    @SubscribeEvent
    public static void onWardenDragonHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof WardenDragonEntity dragon)) return;

        BossContext ctx = BossManager.getContext(dragon.getUUID());
        if (ctx == null) {
            registerOrRefresh(dragon);
            ctx = BossManager.getContext(dragon.getUUID());
            if (ctx == null) return;
        }

        // Record player attacker as participant and unlock bestiary entry
        ServerPlayer attacker = resolvePlayerAttacker(event.getSource().getEntity(),
                event.getSource().getDirectEntity());
        if (attacker != null) {
            BossManager.addParticipant(dragon.getUUID(), attacker.getUUID());
            unlockBestiaryOnEncounter(attacker);
        }

        float newHp = Math.max(0.0F, dragon.getHealth() - event.getAmount());
        BossManager.setHp(dragon.getUUID(), newHp, dragon.getMaxHealth());

        if (ctx.getState() == BossState.IDLE) {
            BossManager.setState(dragon.getUUID(), BossState.ENGAGED);
        }

        checkPhaseTransition(dragon, ctx, newHp, dragon.getMaxHealth());
    }

    /**
     * Authoritative phase-sync hook invoked by {@link WardenDragonEntity} when its 4-phase ladder
     * advances. Keeps {@link BossManager} phase dialogue, music, and enraged state in lockstep.
     */
    public static void syncPhaseTransition(WardenDragonEntity dragon, WardenDragonBossPhase phase) {
        if (dragon.level().isClientSide()) return;
        BossContext ctx = BossManager.getContext(dragon.getUUID());
        if (ctx == null) {
            registerOrRefresh(dragon);
            ctx = BossManager.getContext(dragon.getUUID());
            if (ctx == null) return;
        }

        ResourceLocation targetPhase = phaseIdFor(phase);
        if (!targetPhase.equals(ctx.getPhase())) {
            BossManager.setPhase(dragon.getUUID(), targetPhase);
            if (phase == WardenDragonBossPhase.ENRAGED) {
                BossManager.setState(dragon.getUUID(), BossState.ENRAGED);
            } else {
                BossManager.setState(dragon.getUUID(), BossState.ENGAGED);
            }
        }
    }

    // ===== DEATH, CODEX & FIRST-KILL TRACKING =====

    /**
     * Runs at {@code HIGH} priority so participants are populated before {@link BossManager#onEntityDeath}
     * transitions the encounter to {@link BossState#DEFEATED} and publishes {@link BossEvents.BossDefeated}
     * (which credits {@link ProgressionManager} and renders the loot beam).
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onWardenDragonDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof WardenDragonEntity dragon)) return;
        if (!(dragon.level() instanceof ServerLevel serverLevel)) return;

        if (!BossManager.isActive(dragon.getUUID())) {
            registerOrRefresh(dragon);
        }

        Set<ServerPlayer> creditedPlayers = collectCreditedPlayers(dragon, serverLevel, event);
        for (ServerPlayer player : creditedPlayers) {
            BossManager.addParticipant(dragon.getUUID(), player.getUUID());
            CodexAPI.unlock(player, CODEX_BESTIARY_ID, CodexDiscoveryState.UNDERSTOOD,
                    "warden_dragon_kill", ThreatTier.GODLIKE);

            boolean isFirstChronicle = !CodexAPI.hasDiscovered(player, CODEX_FIRST_KILL_ID)
                    || !hasSlainWardenDragon(player);
            if (isFirstChronicle) {
                CodexAPI.unlock(player, CODEX_FIRST_KILL_ID, CodexDiscoveryState.LEGENDARY,
                        "warden_dragon_first_kill", ThreatTier.GODLIKE);
            }
            player.getPersistentData().putBoolean(TAG_FIRST_KILL_RECORDED, true);
        }
    }

    /** Preserves Warden Dragon first-kill tracking across player respawn / End portal return. */
    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        CompoundTag oldData = event.getOriginal().getPersistentData();
        CompoundTag newData = event.getEntity().getPersistentData();
        if (oldData.getBoolean(TAG_FIRST_KILL_CLAIMED)) {
            newData.putBoolean(TAG_FIRST_KILL_CLAIMED, true);
        }
        if (oldData.getBoolean(TAG_FIRST_KILL_RECORDED)) {
            newData.putBoolean(TAG_FIRST_KILL_RECORDED, true);
        }
    }

    // ===== FIRST-KILL PUBLIC API (FOR WAVE 2 REWARD HOOKS) =====

    /** Returns true if {@code player} has already claimed their guaranteed first-kill reward. */
    public static boolean hasClaimedFirstKillReward(Player player) {
        return player != null && player.getPersistentData().getBoolean(TAG_FIRST_KILL_CLAIMED);
    }

    /**
     * Atomically checks and consumes {@code player}'s one-time first-kill reward eligibility
     * (used by Wave 2 loot hooks to grant 100% {@code sovereign_resonance_relic} and
     * {@code warden_dragon_trophy} on a player's first Warden Dragon kill).
     *
     * @return {@code true} on the first call for this player; {@code false} thereafter
     */
    public static boolean consumeFirstKillRewardEligibility(Player player) {
        if (player == null || hasClaimedFirstKillReward(player)) {
            return false;
        }
        player.getPersistentData().putBoolean(TAG_FIRST_KILL_CLAIMED, true);
        return true;
    }

    /** Returns true if {@code player} has defeated the Warden Dragon at least once. */
    public static boolean hasSlainWardenDragon(Player player) {
        if (player == null) return false;
        CompoundTag data = player.getPersistentData();
        return data.getBoolean(TAG_FIRST_KILL_RECORDED)
                || data.getBoolean(TAG_FIRST_KILL_CLAIMED)
                || ProgressionManager.getBossKills(player, WARDEN_DRAGON_ID.toString()) >= 1;
    }

    /** Maps the entity's 4-phase enum to the exact phase IDs declared in {@code warden_dragon.json}. */
    public static ResourceLocation phaseIdFor(WardenDragonBossPhase phase) {
        String name = switch (phase) {
            case AWAKENED -> "awakened";
            case WRATH -> "wrath";
            case WARDENS_FURY -> "wardens_fury";
            case ENRAGED -> "enraged";
        };
        return new ResourceLocation(Duality.MOD_ID, name);
    }

    // ===== INTERNAL HELPERS =====

    private static void registerOrRefresh(WardenDragonEntity dragon) {
        ensureProfileMapped();

        BossProfile profile = BossRegistry.get(WARDEN_DRAGON_ID);
        if (profile == null) {
            Duality.LOGGER.warn("Warden Dragon spawned but BossProfile '{}' not loaded — skipping boss integration",
                    WARDEN_DRAGON_ID);
            return;
        }

        if (BossManager.active.containsKey(dragon.getUUID())) {
            BossManager.setHp(dragon.getUUID(), dragon.getHealth(), dragon.getMaxHealth());
            return;
        }

        BossContext ctx = BossContext.builder()
                .bossUuid(dragon.getUUID())
                .profile(profile)
                .state(BossState.SPAWNING)
                .phase(phaseIdFor(dragon.currentBossPhase()))
                .currentHp(dragon.getHealth())
                .maxHp(dragon.getMaxHealth())
                .threatTier(ThreatTier.GODLIKE)
                .dimension(dragon.level().dimension().location())
                .position(dragon.blockPosition())
                .build();

        BossManager.spawn(ctx);
        BossManager.setState(dragon.getUUID(), BossState.IDLE);
        Duality.LOGGER.debug("WardenDragonBossHandler: registered Warden Dragon {} with BossManager",
                dragon.getUUID());
    }

    private static void checkPhaseTransition(WardenDragonEntity dragon, BossContext ctx,
                                             float currentHp, float maxHp) {
        float hpPercent = maxHp > 0.0F ? currentHp / maxHp : 0.0F;
        BossProfile profile = ctx.getProfile();
        if (profile.getPhases().isEmpty()) return;

        ResourceLocation currentPhase = ctx.getPhase();
        int currentIndex = -1;
        for (int i = 0; i < profile.getPhases().size(); i++) {
            if (profile.getPhases().get(i).phaseName().equals(currentPhase.getPath())) {
                currentIndex = i;
                break;
            }
        }
        if (currentIndex < 0) currentIndex = 0;

        for (int i = currentIndex + 1; i < profile.getPhases().size(); i++) {
            BossProfile.PhaseData phase = profile.getPhases().get(i);
            if (hpPercent <= phase.triggerHp()) {
                ResourceLocation newPhase = new ResourceLocation(Duality.MOD_ID, phase.phaseName());
                BossManager.setPhase(dragon.getUUID(), newPhase);
                if (i == profile.getPhases().size() - 1) {
                    BossManager.setState(dragon.getUUID(), BossState.ENRAGED);
                } else {
                    BossManager.setState(dragon.getUUID(), BossState.ENGAGED);
                }
                break;
            }
        }
    }

    private static Set<ServerPlayer> collectCreditedPlayers(WardenDragonEntity dragon,
                                                            ServerLevel level,
                                                            LivingDeathEvent event) {
        Set<ServerPlayer> players = new HashSet<>();

        BossContext ctx = BossManager.getContext(dragon.getUUID());
        if (ctx != null) {
            for (UUID pid : ctx.getParticipants()) {
                Player p = level.getPlayerByUUID(pid);
                if (p instanceof ServerPlayer sp) {
                    players.add(sp);
                }
            }
        }

        ServerPlayer killer = resolvePlayerAttacker(event.getSource().getEntity(),
                event.getSource().getDirectEntity());
        if (killer != null) {
            players.add(killer);
        }

        for (ServerPlayer nearby : level.players()) {
            if (!nearby.isSpectator() && nearby.distanceToSqr(dragon) <= PARTICIPANT_RADIUS_SQR) {
                players.add(nearby);
            }
        }
        return players;
    }

    private static ServerPlayer resolvePlayerAttacker(Entity attacker, Entity direct) {
        if (attacker instanceof ServerPlayer sp) return sp;
        if (direct instanceof ServerPlayer sp) return sp;
        return null;
    }

    private static void unlockBestiaryOnEncounter(ServerPlayer player) {
        if (!CodexAPI.hasDiscovered(player, CODEX_BESTIARY_ID)) {
            CodexAPI.unlock(player, CODEX_BESTIARY_ID, CodexDiscoveryState.DISCOVERED,
                    "warden_dragon_encounter", ThreatTier.GODLIKE);
        }
    }

    private static void ensureProfileMapped() {
        if (BossRegistry.isBoss(ModEntities.WARDEN_DRAGON.get())) {
            return;
        }
        BossProfile profile = BossRegistry.get(WARDEN_DRAGON_ID);
        if (profile != null) {
            BossRegistry.register(profile, ModEntities.WARDEN_DRAGON.get());
            Duality.LOGGER.debug("WardenDragonBossHandler: registered ModEntities.WARDEN_DRAGON → '{}'",
                    WARDEN_DRAGON_ID);
        }
    }
}
