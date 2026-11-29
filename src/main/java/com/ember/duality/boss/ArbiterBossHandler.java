package com.ember.duality.boss;

import com.ember.duality.Duality;
import com.ember.duality.codex.CodexCategory;
import com.ember.duality.codex.CodexMemoryData;
import com.ember.duality.mastery.MasteryManager;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.relic.DialogueDB.Trigger;
import com.ember.duality.relic.voice.VoiceManager;
import com.ember.duality.worldmemory.WorldMemoryData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bridges the Arbiter to the Boss Framework — the Warden/Wither/Dragon handler shape, plus the one
 * thing those three never need: the spawn route. The Arbiter has no natural spawn; the player
 * <b>manifests</b> the fight, and the Threshold arena materializes around the manifest point
 * (D4: terrain-independent placement, never un-placed).
 *
 * <p>WHAT THIS HANDLER OWNS.
 * <ul>
 *   <li><b>The manifest route</b> — {@link #manifest(ServerPlayer)}: gate check, platform + Anchor
 *       placement, proxy spawn, the Relic's approach line. The player-facing verb is the Relic
 *       ritual ({@code ThresholdRitualPacket}); the {@code /duality arbiter} command remains as
 *       the debug route. The Relic is not required here — that gate belongs to the ritual verb,
 *       not the debug route.</li>
 *   <li><b>Observation</b> — entity-join registration, HP tracking, IDLE→ENGAGED, phase
 *       transitions (awakening → reckoning → shattering, doc 09 §6), exactly as the Warden
 *       handler does it. The entity is the body; this class is the observation.</li>
 *   <li><b>Arena evolution</b> (B4, §4.3) — the Reckoning's cracks, the Shattering's rim break
 *       (announced, told, applied after a walk-out window), and the victory's remembrance lock.
 *       Every pass reads the gate's platform ledger: only what the route placed is ever
 *       un-placed (D4).</li>
 *   <li><b>The final moment</b> (B4, §6.4) — staged after the death by the tick loop: the
 *       slowing swirl, the Arbiter's one direct line, the Light/Dark orbit, the darkened Anchor,
 *       the Relic's whisper, the aftermath beat.</li>
 *   <li><b>Remembrance</b> (B4, §13.3) — the victory recorded in world memory at the moment it
 *       happens, and the Relic's rare reflection when a wielder revisits the site.</li>
 *   <li><b>The D5 reset</b> — the manifesting player's death despawns the Arbiter and the attempt
 *       ends. The gate is NOT consumed: manifestation stays open until the first kill.</li>
 *   <li><b>Gate consumption</b> — the Arbiter's death marks the gate defeated, permanently (doc 09
 *       §17.4). The TRANSCENDENT remains themselves are BossManager's drop chain; the loot
 *       definitions ride the framework's normal lane.</li>
 * </ul>
 *
 * <p>WHAT IT DOES NOT OWN. No attack logic, no telegraphs, no Equinox Annihilation, no Balance
 * Inversion — the moveset is B3, defined in {@link ArbiterRules} and driven from here later. This
 * handler never touches the entity's AI; it observes and transitions.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §4-6 — Arena, Encounter Structure, Phase Design
 * 09_THE_ARBITER.md §9 — Dialogue (the approach lines)
 * 09_THE_ARBITER.md §17 — Non-Negotiable Rules
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ArbiterBossHandler {

    private static final ResourceLocation ARBITER_ID = new ResourceLocation("duality", "the_arbiter");

    /**
     * The "Seeing the Arbiter" beat is scheduled rather than proximity-fired: the manifesting
     * player is placed at the arena's edge already inside sight range, and the voice framework's
     * BOSS category cooldown (40 ticks) would silently drop a same-tick follow-up. Scheduling
     * past the cooldown keeps both doc §9.1 lines guaranteed, through the framework unchanged.
     */
    private static final long SIGHT_DELAY_TICKS = 45;

    /** Ambient particle cadence — doc 09 §12.1's constant Light/Dark stream, server-driven. */
    private static final int PULSE_INTERVAL_TICKS = 5;

    private static boolean profileRegistered;

    /** Arbiter entity UUID → game tick at which the "I remember." sight beat fires. */
    private static final Map<UUID, Long> pendingSight = new ConcurrentHashMap<>();

    /**
     * Rim breaks in flight (B4, doc 09 §4.3): announced on the Shattering's transition, applied
     * {@link ArbiterRules#RIM_BREAK_DELAY_TICKS} later so anyone standing on the annulus has the
     * whole window to walk inside. Keyed by the Arbiter's UUID; deliberately survives the fight
     * being lost — the scar remembers what the platform became.
     */
    private static final Map<UUID, PendingRimBreak> pendingRimBreaks = new ConcurrentHashMap<>();

    /**
     * The final moment in flight (B4, doc 09 §6.4): staged by the tick loop from the death tick.
     * The proxy body is gone by then — the form was always the particle stream — so the beats
     * are FX, block state and voice, in the order ArbiterRules writes down.
     */
    private static final Map<UUID, PendingFinale> pendingFinales = new ConcurrentHashMap<>();

    /** Per-player throttle for §13.3's remembrance reflection — "rare", not once per tick. */
    private static final Map<UUID, Long> lastRemembranceReflection = new ConcurrentHashMap<>();

    /** The Codex entry that unlocks when the Relic remembers its creator (doc 09 §14). */
    static final String RELIC_MEMORY_ENTRY = "duality:relic_memory_arbiter";

    /**
     * The Mastery path the encounter awards — a title, not a power (B4 card). A bare path:
     * {@code MasteryManager.earn} resolves it against the duality namespace itself, so a
     * namespaced value here built "duality:duality:..." and the grant threw instead.
     */
    static final String MASTERY_PATH = "threshold_stilled";

    /** One scheduled rim removal. */
    private static final class PendingRimBreak {
        final ServerLevel level;
        final BlockPos center;
        final int toRadius;
        final long atTick;

        PendingRimBreak(ServerLevel level, BlockPos center, int toRadius, long atTick) {
            this.level = level;
            this.center = center;
            this.toRadius = toRadius;
            this.atTick = atTick;
        }
    }

    /** The §6.4 sequence, with one-shot flags so a skipped tick can never skip a beat. */
    private static final class PendingFinale {
        final ServerLevel level;
        final BlockPos center;
        final UUID manifestPlayer;
        final BlockPos deathPos;
        final long deathTick;
        boolean lineSpoken;
        boolean anchorDarkened;
        boolean rimRemoved;
        boolean whispered;
        boolean aftermathDone;

        PendingFinale(ServerLevel level, BlockPos center, UUID manifestPlayer,
                      BlockPos deathPos, long deathTick) {
            this.level = level;
            this.center = center;
            this.manifestPlayer = manifestPlayer;
            this.deathPos = deathPos;
            this.deathTick = deathTick;
        }
    }

    private ArbiterBossHandler() {}

    // ===== THE MANIFEST ROUTE =====

    /**
     * The player manifests the Threshold: the arena materializes around them and the Arbiter
     * answers. Returns false (with action-bar feedback) if this world's gate is consumed, an
     * attempt is already live, or the encounter is parked by the {@code arbiter.enabled} master
     * switch in the config.
     */
    public static boolean manifest(ServerPlayer player) {
        if (!DualityConfig.arbiterEnabled.get()) {
            deny(player, "The Threshold does not answer. (the encounter is disabled)");
            return false;
        }

        ServerLevel level = player.serverLevel();
        ArbiterGateData gate = ArbiterGateData.get(level);

        if (gate.isDefeated()) {
            deny(player, "The Threshold is silent. The Arbiter's death is permanent.");
            return false;
        }
        if (findActiveArbiter(player.serverLevel().getServer()) != null) {
            deny(player, "The Threshold is already open. End this attempt first.");
            return false;
        }

        BossProfile profile = BossRegistry.get(ARBITER_ID);
        if (profile == null) {
            Duality.LOGGER.warn("ArbiterBossHandler: BossProfile '{}' not loaded — cannot manifest", ARBITER_ID);
            deny(player, "The Threshold does not answer. (boss profile missing)");
            return false;
        }

        BlockPos center = player.blockPosition();

        // The player takes the arena's edge (doc 09 §5.1 — "The player stands at the arena's edge.
        // The Arbiter is visible in the distance"), facing the Anchor, before anything is placed:
        // after placement the edge column is guaranteed floor, original terrain or platform.
        BlockPos edge = center.offset(0, 0, ArbiterRules.PLAYER_EDGE_OFFSET_BLOCKS);
        player.teleportTo(level, edge.getX() + 0.5, edge.getY(), edge.getZ() + 0.5,
                180.0f, 0.0f);   // facing the center

        long[] platformLedger = placeArena(level, center);
        gate.recordManifestation(center, level.dimension().location(), platformLedger);

        ArbiterProxyEntity arbiter = new ArbiterProxyEntity(ModEntities.ARBITER.get(), level);
        BlockPos arbiterPos = center.east(ArbiterRules.ARBITER_SPAWN_OFFSET_BLOCKS);
        arbiter.moveTo(arbiterPos.getX() + 0.5, arbiterPos.getY(), arbiterPos.getZ() + 0.5, 90.0f, 0.0f);
        // The two stamps the fight needs on the body: who manifested it (D5's reset key), and
        // where the Threshold's heart is — the Anchor is the pivot the moveset resolves against,
        // and the stamp survives chunk reloads and restarts with the entity.
        arbiter.getPersistentData().putUUID("ManifestPlayer", player.getUUID());
        arbiter.getPersistentData().putLong(ArbiterAttackEngine.ARENA_CENTER_KEY, center.asLong());
        level.addFreshEntity(arbiter);

        // The hum of reality straining (doc 09 §4.2) and the Relic's grief line — the arena
        // arrives with the approach beat, the sight beat follows on schedule in the tick loop.
        level.playSound(null, center.getX(), center.getY(), center.getZ(),
                SoundEvents.PORTAL_AMBIENT, SoundSource.HOSTILE, 1.2f, 0.5f);
        VoiceManager.request(player, Trigger.ARBITER_APPROACH);
        pendingSight.put(arbiter.getUUID(), level.getGameTime() + SIGHT_DELAY_TICKS);

        player.displayClientMessage(Component.literal("The Threshold opens.")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        Duality.LOGGER.info("ArbiterBossHandler: {} manifested the Threshold at {} in {}",
                player.getName().getString(), center.toShortString(), level.dimension().location());
        return true;
    }

    /**
     * Places the Threshold floor: a disc of end stone one block below the manifest point's plane,
     * only into air and replaceable blocks — nothing is ever broken, nothing is ever restored
     * (D4). The Anchor is a point of light hovering at the arena's heart.
     *
     * <p>Returns the <b>platform ledger</b>: the packed positions this route actually placed.
     * That array is the D4 line in the sand — arena evolution (B4) may only ever touch these
     * columns, so original terrain inside the disc survives every crack, break and lock.
     */
    private static long[] placeArena(ServerLevel level, BlockPos center) {
        BlockPos floorCenter = center.below();
        int radius = ArbiterRules.ARENA_RADIUS_BLOCKS;
        BlockState platform = Blocks.END_STONE.defaultBlockState();
        List<Long> placed = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (!ArbiterRules.inDisc(dx, dz, radius)) continue;
                BlockPos pos = floorCenter.offset(dx, 0, dz);
                BlockState existing = level.getBlockState(pos);
                if (existing.isAir() || existing.canBeReplaced()) {
                    level.setBlock(pos, platform, 3);
                    placed.add(pos.asLong());
                }
            }
        }
        BlockPos anchor = center.above();
        if (level.getBlockState(anchor).isAir()) {
            level.setBlock(anchor, Blocks.SEA_LANTERN.defaultBlockState(), 3);
        }
        long[] ledger = new long[placed.size()];
        for (int i = 0; i < ledger.length; i++) {
            ledger[i] = placed.get(i);
        }
        return ledger;
    }

    // ===== SPAWN DETECTION (Warden handler shape) =====

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof ArbiterProxyEntity arbiter)) return;

        // The arbiter.enabled master switch: while the encounter is parked, no proxy may join
        // the world — not a foreign /summon, not one saved mid-fight from an enabled era.
        // Cancelling the join is the whole disable: with no BossManager registration the moveset
        // engine and the TRANSCENDENT drop chain have nothing to ride, and a re-enabled world
        // re-manifests fresh because the gate is only ever consumed by a kill.
        if (!DualityConfig.arbiterEnabled.get()) {
            event.setCanceled(true);
            return;
        }

        ensureProfileMapped();

        BossProfile profile = BossRegistry.get(ARBITER_ID);
        if (profile == null) {
            Duality.LOGGER.warn("Arbiter spawned but BossProfile '{}' not loaded — skipping boss integration",
                    ARBITER_ID);
            return;
        }

        // Already registered (dimension change / chunk reload) — refresh context
        if (BossManager.active.containsKey(arbiter.getUUID())) {
            BossManager.setHp(arbiter.getUUID(), arbiter.getHealth(), arbiter.getMaxHealth());
            return;
        }

        // The manifest route stamps the wielder into the entity before spawning; a foreign
        // /summon has no wielder, and no reset/gate logic applies to it.
        UUID manifestPlayer = arbiter.getPersistentData().hasUUID("ManifestPlayer")
                ? arbiter.getPersistentData().getUUID("ManifestPlayer") : null;

        BossContext.Builder builder = BossContext.builder()
                .bossUuid(arbiter.getUUID())
                .profile(profile)
                .state(BossState.SPAWNING)
                .currentHp(arbiter.getHealth())
                .maxHp(arbiter.getMaxHealth())
                .threatTier(profile.getThreatTier())
                .dimension(arbiter.level().dimension().location())
                .position(arbiter.blockPosition());
        if (manifestPlayer != null) {
            builder.addParticipant(manifestPlayer).putMetadata("manifestPlayer", manifestPlayer);
        }
        BossContext ctx = builder.build();

        BossManager.spawn(ctx);
        BossManager.setState(arbiter.getUUID(), BossState.IDLE);
        Duality.LOGGER.debug("ArbiterBossHandler: registered Arbiter {} with BossManager", arbiter.getUUID());
    }

    // ===== COMBAT TRACKING (Warden handler shape) =====

    @SubscribeEvent
    public static void onArbiterHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof ArbiterProxyEntity arbiter)) return;

        BossContext ctx = BossManager.getContext(arbiter.getUUID());
        if (ctx == null) return;

        float newHp = arbiter.getHealth() - event.getAmount();
        BossManager.setHp(arbiter.getUUID(), Math.max(0f, newHp), arbiter.getMaxHealth());

        if (ctx.getState() == BossState.IDLE) {
            BossManager.setState(arbiter.getUUID(), BossState.ENGAGED);
            // §9.1: the phase's own line arrives with the engagement — the fight does not start
            // silently. (Phase 1 is "awakening" by profile; the transition block covers 2 and 3.)
            announcePhase(arbiter, ctx, "awakening");
        }

        checkPhaseTransition(arbiter, ctx, newHp, arbiter.getMaxHealth());
    }

    private static void checkPhaseTransition(ArbiterProxyEntity arbiter, BossContext ctx,
                                             float currentHp, float maxHp) {
        float hpPercent = maxHp > 0 ? currentHp / maxHp : 0f;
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
        if (currentIndex < 0) currentIndex = 0; // Default to awakening if unrecognized

        for (int i = currentIndex + 1; i < profile.getPhases().size(); i++) {
            BossProfile.PhaseData phase = profile.getPhases().get(i);
            if (hpPercent <= phase.triggerHp()) {
                BossManager.setPhase(arbiter.getUUID(), new ResourceLocation("duality", phase.phaseName()));
                // After transition, set back to ENGAGED (setPhase auto-sets TRANSITION)
                if (i == profile.getPhases().size() - 1) {
                    BossManager.setState(arbiter.getUUID(), BossState.ENRAGED);
                } else {
                    BossManager.setState(arbiter.getUUID(), BossState.ENGAGED);
                }
                announcePhase(arbiter, ctx, phase.phaseName());
                evolveArenaForPhase(arbiter, phase.phaseName());
                break;
            }
        }
    }

    /**
     * Doc 09 §9.1's phase lines, delivered through the Relic's voice framework to the manifesting
     * player (the fight is theirs; bystanders hear the Arbiter's own spoken lines from the engine).
     */
    private static void announcePhase(ArbiterProxyEntity arbiter, BossContext ctx, String phaseName) {
        UUID manifestPlayer = ctx.getMetadata("manifestPlayer", UUID.class);
        if (manifestPlayer == null) return;
        if (!(arbiter.level() instanceof ServerLevel level)) return;
        if (!(level.getPlayerByUUID(manifestPlayer) instanceof ServerPlayer player)) return;
        switch (phaseName) {
            case "reckoning" -> VoiceManager.request(player, Trigger.ARBITER_PHASE_RECKONING);
            case "shattering" -> VoiceManager.request(player, Trigger.ARBITER_PHASE_SHATTERING);
            default -> VoiceManager.request(player, Trigger.ARBITER_PHASE_AWAKENING);
        }
    }

    // ===== ARENA EVOLUTION (B4: doc 09 §4.3 — the Threshold decays with the fight) =====

    /**
     * The arena's answer to each phase. Reckoning (phase 2) is cosmetic — doc 09 §4.3's "cracks
     * appear in the stone", the deterministic pattern from {@link ArbiterRules#cracksAt}, energy
     * seeping where the stone splits. Shattering (phase 3) announces the rim break and schedules
     * it {@link ArbiterRules#RIM_BREAK_DELAY_TICKS} out — the fairness window in which anyone on
     * the doomed annulus simply walks inside (§17 rule 4, applied to footing). Both passes touch
     * only columns in the gate's platform ledger; a foreign /summon has no Threshold stamp and
     * its fights never evolve any arena.
     */
    private static void evolveArenaForPhase(ArbiterProxyEntity arbiter, String phaseName) {
        switch (phaseName) {
            case "reckoning" -> crackPlatform(arbiter);
            case "shattering" -> scheduleRimBreak(arbiter, ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS);
            default -> { /* awakening leaves the platform intact (§4.3) */ }
        }
    }

    /** Phase 2's cracks: the route's own end stone splits along the fixed pattern, seeping. */
    private static void crackPlatform(ArbiterProxyEntity arbiter) {
        if (!(arbiter.level() instanceof ServerLevel level)) return;
        BlockPos center = arenaCenterOf(arbiter);
        if (center == null) return;

        BlockState cracked = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        int crackedCount = 0;
        for (long packed : ArbiterGateData.get(level).getPlatformBlocks()) {
            BlockPos pos = BlockPos.of(packed);
            int dx = pos.getX() - center.getX();
            int dz = pos.getZ() - center.getZ();
            if (!ArbiterRules.cracksAt(dx, dz)) continue;
            if (level.getBlockState(pos).is(Blocks.END_STONE)) {
                level.setBlock(pos, cracked, 3);
                crackedCount++;
                // The seep (§4.3): energy escaping where the stone split — Light from some
                // cracks, Dark from others, the two forces the Arbiter cannot reconcile.
                if (crackedCount % 2 == 0) {
                    level.sendParticles(ParticleTypes.END_ROD,
                            pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 2, 0.2, 0.1, 0.2, 0.01);
                } else {
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                            pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 2, 0.2, 0.1, 0.2, 0.01);
                }
            }
        }
        level.playSound(null, center.getX(), center.getY(), center.getZ(),
                SoundEvents.DEEPSLATE_BREAK, SoundSource.HOSTILE, 1.2f, 0.6f);
        Duality.LOGGER.debug("ArbiterBossHandler: the Reckoning cracked {} platform columns", crackedCount);
    }

    /**
     * Phase 3's rim break: announced now, applied by the tick loop after the fairness window.
     * Deliberately not cancelled by a lost attempt — the scar keeps what the platform became,
     * and the next manifestation at the same scar re-floors what fell (the ledger merges).
     */
    private static void scheduleRimBreak(ArbiterProxyEntity arbiter, int toRadius) {
        if (!(arbiter.level() instanceof ServerLevel level)) return;
        BlockPos center = arenaCenterOf(arbiter);
        if (center == null) return;

        pendingRimBreaks.put(arbiter.getUUID(), new PendingRimBreak(level, center, toRadius,
                level.getGameTime() + ArbiterRules.RIM_BREAK_DELAY_TICKS));

        level.playSound(null, center.getX(), center.getY(), center.getZ(),
                SoundEvents.DEEPSLATE_BREAK, SoundSource.HOSTILE, 1.6f, 0.5f);
        for (ServerPlayer player : level.players()) {
            if (player.blockPosition().closerThan(center, ArbiterRules.ARENA_RADIUS_BLOCKS + 16)) {
                player.displayClientMessage(Component.literal("The platform's edge breaks away —")
                        .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
        }
        Duality.LOGGER.debug("ArbiterBossHandler: the Shattering scheduled a rim break to radius {}", toRadius);
    }

    /**
     * Removes the doomed rim annulus. D4's sharp edge: a column goes only if it is in the
     * platform ledger <b>and</b> still wearing the route's own stone (end stone, or its cracked
     * form from the Reckoning). Original terrain inside the disc, and anything anyone built on
     * the scar since, is never touched — the ledger is positions, the block check is identity.
     */
    private static void removePlatformRim(ServerLevel level, BlockPos center, int toRadius) {
        int removed = 0;
        for (long packed : ArbiterGateData.get(level).getPlatformBlocks()) {
            BlockPos pos = BlockPos.of(packed);
            int dx = pos.getX() - center.getX();
            int dz = pos.getZ() - center.getZ();
            if (!ArbiterRules.rimBreaksAway(dx, dz, toRadius)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.END_STONE) || state.is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                level.sendParticles(ParticleTypes.ASH,
                        pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 4, 0.3, 0.1, 0.3, 0.02);
                removed++;
            }
        }
        level.playSound(null, center.getX(), center.getY(), center.getZ(),
                SoundEvents.DEEPSLATE_BREAK, SoundSource.HOSTILE, 2.0f, 0.5f);
        Duality.LOGGER.debug("ArbiterBossHandler: {} rim columns fell to radius {}", removed, toRadius);
    }

    /** The break's tell while the fairness window runs: ash crumbling over the doomed annulus. */
    private static void showRimTell(ServerLevel level, BlockPos center, int toRadius) {
        for (int i = 0; i < 24; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2;
            double dist = toRadius + 1
                    + level.getRandom().nextDouble() * (ArbiterRules.ARENA_RADIUS_BLOCKS - toRadius - 1);
            int dx = Mth.floor(Math.cos(angle) * dist);
            int dz = Mth.floor(Math.sin(angle) * dist);
            BlockPos pos = center.below().offset(dx, 0, dz);
            if (!level.getBlockState(pos).isAir()) {
                level.sendParticles(ParticleTypes.ASH,
                        pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 3, 0.4, 0.1, 0.4, 0.01);
            }
        }
    }

    /** The Threshold stamp the manifest route wrote on this body — null for a foreign /summon. */
    private static BlockPos arenaCenterOf(ArbiterProxyEntity arbiter) {
        if (!arbiter.getPersistentData().contains(ArbiterAttackEngine.ARENA_CENTER_KEY)) return null;
        return BlockPos.of(arbiter.getPersistentData().getLong(ArbiterAttackEngine.ARENA_CENTER_KEY));
    }


    // ===== DEFEAT: THE GATE IS CONSUMED, AND THE FINAL MOMENT BEGINS =====

    /**
     * The Arbiter's death is permanent (doc 09 §17.4): the gate is consumed the moment it dies,
     * and no manifestation can ever open this world's Threshold again.
     *
     * <p>The death event itself is not cancelled and not delayed — BossManager's own death path
     * (DEFEATED state, drops, codex unlock, the loot beam) and LivingWorldGameplayHandler's
     * records (Slayer chronicle, LEGENDARY VICTORY) all run off the same event, and cancelling a
     * death those handlers may have already processed is how half-dead bosses happen. Instead
     * the final moment (§6.4) is staged <b>after</b> the death by the tick loop: the proxy body
     * is gone by then, but the form was always the particle stream — the beats are FX, block
     * state and voice, in the order {@link ArbiterRules} writes down.
     */
    @SubscribeEvent
    public static void onArbiterDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof ArbiterProxyEntity arbiter)) return;
        if (!BossManager.isActive(arbiter.getUUID())) return;

        pendingSight.remove(arbiter.getUUID());
        pendingRimBreaks.remove(arbiter.getUUID());   // death outruns a scheduled Shattering break

        if (!(arbiter.level() instanceof ServerLevel level)) return;
        ArbiterGateData gate = ArbiterGateData.get(level);
        gate.markDefeated();

        BossContext ctx = BossManager.getContext(arbiter.getUUID());
        UUID manifestPlayer = ctx != null ? ctx.getMetadata("manifestPlayer", UUID.class) : null;
        BlockPos center = arenaCenterOf(arbiter);
        if (center == null) center = gate.getArenaCenter();

        pendingFinales.put(arbiter.getUUID(), new PendingFinale(level, center, manifestPlayer,
                arbiter.blockPosition(), level.getGameTime()));
        recordRemembrance(level, center, ctx);

        Duality.LOGGER.info("ArbiterBossHandler: the Arbiter has fallen — the gate is consumed permanently");
    }

    /**
     * The victory becomes world memory the moment the Arbiter dies (the B4 card's round-trip):
     * the event, the site's position and dimension as choices, and a chronicle line — so the
     * remembrance reflection can find the place across relogs, and the world remembers what
     * happened here even if nobody ever comes back. The Relic's memory of its creator unlocks in
     * the Codex for the world (doc 09 §14), and the fight's participants earn the encounter's
     * Mastery — a title, not a power.
     */
    private static void recordRemembrance(ServerLevel level, BlockPos center, BossContext ctx) {
        WorldMemoryData memory = WorldMemoryData.get(level);
        memory.recordEvent("arbiter_victory");
        memory.setChoice("arbiter_remembrance_pos",
                center.getX() + "|" + center.getY() + "|" + center.getZ());
        memory.setChoice("arbiter_remembrance_dim", level.dimension().location().toString());
        memory.addChronicleEntry("The Threshold Falls Silent",
                "The Arbiter is at peace. The Anchor glows faintly.", level.getGameTime());

        CodexMemoryData.get(level).completeEntry(RELIC_MEMORY_ENTRY, CodexCategory.THE_RELIC);
        if (ctx != null) {
            for (UUID participantId : ctx.getParticipants()) {
                if (level.getPlayerByUUID(participantId) instanceof ServerPlayer participant) {
                    MasteryManager.earn(participant, MASTERY_PATH);
                }
            }
        }
    }

    // ===== THE D5 RESET: PLAYER DEATH =====

    /**
     * The manifesting player's death ends the attempt: the Arbiter despawns and the phases reset
     * with the next manifestation. The gate is untouched — that is the whole point of D5: every
     * attempt starts fresh, and the fight stays re-attemptable without being farmable. The
     * manifested arena stays exactly where it was placed, as a scar.
     */
    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        BossContext ctx = findActiveArbiter(player.serverLevel().getServer());
        if (ctx == null) return;

        UUID manifestPlayer = ctx.getMetadata("manifestPlayer", UUID.class);
        if (!player.getUUID().equals(manifestPlayer)) return;

        if (player.serverLevel().getEntity(ctx.getBossUuid()) instanceof ArbiterProxyEntity arbiter) {
            arbiter.discard();
        }
        BossManager.despawn(ctx.getBossUuid(), "manifest_player_death");
        pendingSight.remove(ctx.getBossUuid());
        Duality.LOGGER.info("ArbiterBossHandler: the wielder fell — the attempt resets; the Threshold remains");
    }

    // ===== SIGHT AND PRESENCE (server tick) =====

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();

        fireDueSightBeats(server, now);
        runPendingRimBreaks(now);
        runPendingFinales(now);

        if (now % PULSE_INTERVAL_TICKS != 0) return;
        checkRemembranceVisits(server, now);
        for (BossContext ctx : BossManager.getAllContexts()) {
            if (!isArbiter(ctx) || !ctx.getState().isActive()) continue;
            ServerLevel level = levelFor(server, ctx);
            if (level == null || !(level.getEntity(ctx.getBossUuid()) instanceof ArbiterProxyEntity arbiter)) {
                continue;
            }
            streamPresence(level, arbiter);
        }
    }

    /** Applies due rim breaks and keeps the tell running while the fairness window counts down. */
    private static void runPendingRimBreaks(long now) {
        if (pendingRimBreaks.isEmpty()) return;
        Iterator<Map.Entry<UUID, PendingRimBreak>> it = pendingRimBreaks.entrySet().iterator();
        while (it.hasNext()) {
            PendingRimBreak brk = it.next().getValue();
            if (now >= brk.atTick) {
                removePlatformRim(brk.level, brk.center, brk.toRadius);
                it.remove();
                continue;
            }
            if (now % PULSE_INTERVAL_TICKS == 0) {
                showRimTell(brk.level, brk.center, brk.toRadius);
            }
        }
    }

    /**
     * Stages the final moment (doc 09 §6.4). Every beat is an idempotent one-shot behind a
     * {@code >=} check, so a lagged or skipped tick can delay a beat but never lose one — the
     * block-state changes especially (the Anchor, the rim) must land.
     */
    private static void runPendingFinales(long now) {
        if (pendingFinales.isEmpty()) return;
        Iterator<Map.Entry<UUID, PendingFinale>> it = pendingFinales.entrySet().iterator();
        while (it.hasNext()) {
            PendingFinale f = it.next().getValue();
            long elapsed = now - f.deathTick;
            if (elapsed >= ArbiterRules.FINALE_DONE_AT_TICKS) {
                it.remove();
                continue;
            }
            playFinaleStage(f, elapsed, now);
        }
    }

    /**
     * One band of the §6.4 timeline: the swirling slows; the Arbiter speaks its one direct line;
     * Light and Dark separate and orbit the arena once, then fade; the Anchor goes dark; the rim
     * locks to the remembrance disc after its own fairness window; the Relic whispers; the
     * aftermath beat closes the encounter.
     */
    private static void playFinaleStage(PendingFinale f, long elapsed, long now) {
        ServerLevel level = f.level;
        double x = f.deathPos.getX() + 0.5;
        double y = f.deathPos.getY() + 1.2;
        double z = f.deathPos.getZ() + 0.5;

        // §6.4: "The swirling slows." Fewer and fewer particles at the spot where it stood.
        if (elapsed < ArbiterRules.FINALE_LINE_AT_TICKS) {
            int slowing = Math.max(1, 6 - (int) (elapsed / 5));
            level.sendParticles(ParticleTypes.END_ROD, x, y, z, slowing, 0.4, 0.6, 0.4, 0.01);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, slowing, 0.4, 0.6, 0.4, 0.01);
        }

        // §6.4: it truly looks at the player, and speaks — directly, once, §11.1's format.
        if (!f.lineSpoken && elapsed >= ArbiterRules.FINALE_LINE_AT_TICKS) {
            f.lineSpoken = true;
            String line = "The Arbiter: \"" + ArbiterRules.FINALE_DIRECT_LINE + "\"";
            for (ServerPlayer player : level.players()) {
                if (player.blockPosition().closerThan(f.center, ArbiterRules.ARENA_RADIUS_BLOCKS + 16)) {
                    player.sendSystemMessage(Component.literal(line)
                            .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
                }
            }
            level.playSound(null, f.deathPos.getX(), f.deathPos.getY(), f.deathPos.getZ(),
                    SoundEvents.WARDEN_AMBIENT, SoundSource.HOSTILE, 0.8f, 0.5f);
        }

        // §6.4: "the Light and Darkness within it separate" — one full orbit, two halves apart,
        // fading as they go. Not an explosion: a dissolution.
        if (elapsed >= ArbiterRules.FINALE_ORBIT_AT_TICKS && elapsed < ArbiterRules.FINALE_SEAL_AT_TICKS) {
            long orbitLength = ArbiterRules.FINALE_SEAL_AT_TICKS - ArbiterRules.FINALE_ORBIT_AT_TICKS;
            long orbitElapsed = elapsed - ArbiterRules.FINALE_ORBIT_AT_TICKS;
            double angle = Math.PI * 2 * orbitElapsed / orbitLength;
            double orbitRadius = ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS - 2;
            double oy = f.center.getY() + 2.0;
            double fade = 1.0 - (double) orbitElapsed / orbitLength;
            int count = Math.max(1, (int) Math.round(4 * fade) + 1);
            double lightX = f.center.getX() + 0.5 + Math.cos(angle) * orbitRadius;
            double lightZ = f.center.getZ() + 0.5 + Math.sin(angle) * orbitRadius;
            level.sendParticles(ParticleTypes.END_ROD, lightX, oy, lightZ, count, 0.3, 0.3, 0.3, 0.02);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    f.center.getX() + 0.5 - Math.cos(angle) * orbitRadius, oy,
                    f.center.getZ() + 0.5 - Math.sin(angle) * orbitRadius, count, 0.3, 0.3, 0.3, 0.02);
        }

        // §6.4: the Anchor goes dark. Crying obsidian is the dark that still weeps light — §13.3's
        // "glows faintly" is exactly its ten purple lux.
        if (!f.anchorDarkened && elapsed >= ArbiterRules.FINALE_SEAL_AT_TICKS) {
            f.anchorDarkened = true;
            BlockPos anchor = f.center.above();
            if (level.getBlockState(anchor).is(Blocks.SEA_LANTERN)) {
                level.setBlock(anchor, Blocks.CRYING_OBSIDIAN.defaultBlockState(), 3);
            }
            level.playSound(null, anchor.getX(), anchor.getY(), anchor.getZ(),
                    SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.NEUTRAL, 1.0f, 0.6f);
            for (ServerPlayer player : level.players()) {
                if (player.blockPosition().closerThan(f.center, ArbiterRules.ARENA_RADIUS_BLOCKS + 16)) {
                    player.displayClientMessage(Component.literal("The Threshold settles into silence.")
                            .withStyle(ChatFormatting.DARK_PURPLE), true);
                }
            }
        }

        // The remembrance lock gets the same fairness window as the Shattering's rim: announced
        // at the seal, applied RIM_BREAK_DELAY_TICKS later, told the whole time.
        if (f.anchorDarkened && !f.rimRemoved) {
            if (elapsed >= ArbiterRules.FINALE_SEAL_AT_TICKS + ArbiterRules.RIM_BREAK_DELAY_TICKS) {
                f.rimRemoved = true;
                removePlatformRim(level, f.center, ArbiterRules.REMEMBRANCE_RADIUS_BLOCKS);
            } else if (now % PULSE_INTERVAL_TICKS == 0) {
                showRimTell(level, f.center, ArbiterRules.REMEMBRANCE_RADIUS_BLOCKS);
            }
        }

        // §6.4's closing line — the Relic's whisper, and 45 ticks on, the aftermath beat (§9.1);
        // the gap clears the voice framework's BOSS cooldown the way the sight beat does.
        ServerPlayer manifestPlayer = f.manifestPlayer != null
                && level.getPlayerByUUID(f.manifestPlayer) instanceof ServerPlayer p ? p : null;
        if (!f.whispered && elapsed >= ArbiterRules.FINALE_WHISPER_AT_TICKS) {
            f.whispered = true;
            if (manifestPlayer != null) {
                VoiceManager.request(manifestPlayer, Trigger.ARBITER_DEATH);
            }
        }
        if (!f.aftermathDone && elapsed >= ArbiterRules.FINALE_AFTERMATH_AT_TICKS) {
            f.aftermathDone = true;
            if (manifestPlayer != null) {
                VoiceManager.request(manifestPlayer, Trigger.ARBITER_AFTERMATH);
            }
        }
    }

    /**
     * Doc 09 §13.3: long after the victory, a wielder standing in the Anchor's faint glow hears
     * the Relic's rare reflection. Runs on the presence-stream cadence — one world-memory lookup
     * per dimension per five ticks — and is throttled per player by
     * {@link ArbiterRules#REMEMBRANCE_REFLECTION_COOLDOWN_TICKS}.
     *
     * <p>The same pass is the final moment's crash recovery: if the server stopped between the
     * death and the seal, the Anchor never darkened and the rim never locked. Both are
     * idempotent, so they are simply applied here the first time anyone stands near the silent
     * Threshold — the lock cannot be lost, only late.
     */
    private static void checkRemembranceVisits(MinecraftServer server, long now) {
        for (ServerLevel level : server.getAllLevels()) {
            WorldMemoryData memory = WorldMemoryData.get(level);
            if (!memory.hasEventOccurred("arbiter_victory")) continue;
            String dim = memory.getChoice("arbiter_remembrance_dim", "");
            if (!dim.equals(level.dimension().location().toString())) continue;
            BlockPos center = parsePos(memory.getChoice("arbiter_remembrance_pos", ""));
            if (center == null) continue;

            boolean anyoneNear = false;
            for (ServerPlayer player : level.players()) {
                if (!player.blockPosition().closerThan(center, ArbiterRules.ARENA_RADIUS_BLOCKS + 16)) {
                    continue;
                }
                anyoneNear = true;

                if (!player.blockPosition().closerThan(center, ArbiterRules.REMEMBRANCE_RADIUS_BLOCKS)) continue;
                // §13.3 is the Relic's memory; it speaks only for its wielder.
                if (!player.getCapability(com.ember.duality.capability.DualityCapability.PLAYER_DUALITY_DATA)
                        .map(com.ember.duality.capability.PlayerDualityData::hasRelicEquipped).orElse(false)) continue;
                Long last = lastRemembranceReflection.get(player.getUUID());
                if (last != null && now - last < ArbiterRules.REMEMBRANCE_REFLECTION_COOLDOWN_TICKS) continue;
                lastRemembranceReflection.put(player.getUUID(), now);
                VoiceManager.request(player, Trigger.ARBITER_REMEMBRANCE);
            }
            if (!anyoneNear) continue;

            // Crash recovery — the seal the finale may not have finished.
            if (ArbiterGateData.get(level).isDefeated()) {
                BlockPos anchor = center.above();
                if (level.getBlockState(anchor).is(Blocks.SEA_LANTERN)) {
                    level.setBlock(anchor, Blocks.CRYING_OBSIDIAN.defaultBlockState(), 3);
                }
                removePlatformRim(level, center, ArbiterRules.REMEMBRANCE_RADIUS_BLOCKS);
            }
        }
    }

    /** Parses the remembrance position choice ("x|y|z") back into a block position, or null. */
    private static BlockPos parsePos(String value) {
        String[] parts = value.split("\\|");
        if (parts.length != 3) return null;
        try {
            return new BlockPos(Integer.parseInt(parts[0]),
                    Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * All in-flight scheduling is static, so it outlives the server. Nothing here has any value
     * in the next world — a finale's level reference is dead, a rim break's target is another
     * world's blocks — so everything is dropped on stop. (The same hygiene
     * LivingWorldGameplayHandler applies to its rate-limit map.)
     */
    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        pendingSight.clear();
        pendingRimBreaks.clear();
        pendingFinales.clear();
        lastRemembranceReflection.clear();
    }

    private static void fireDueSightBeats(MinecraftServer server, long now) {
        if (pendingSight.isEmpty()) return;
        for (Map.Entry<UUID, Long> entry : pendingSight.entrySet()) {
            if (now < entry.getValue()) continue;
            UUID bossUuid = entry.getKey();
            pendingSight.remove(bossUuid);
            BossContext ctx = BossManager.getContext(bossUuid);
            if (ctx == null || !ctx.getState().isActive()) continue;
            ServerLevel level = levelFor(server, ctx);
            if (level == null) continue;
            UUID manifestPlayer = ctx.getMetadata("manifestPlayer", UUID.class);
            if (manifestPlayer == null) continue;
            if (level.getPlayerByUUID(manifestPlayer) instanceof ServerPlayer player) {
                VoiceManager.request(player, Trigger.ARBITER_SIGHT);
            }
        }
    }

    /**
     * Doc 09 §12.1: a constant stream of End Rod from the Light side and Soul Fire from the Dark
     * side. Until the real form exists this stream is the Arbiter's visible body — the proxy
     * renders no model.
     */
    private static void streamPresence(ServerLevel level, ArbiterProxyEntity arbiter) {
        double x = arbiter.getX(), y = arbiter.getY(), z = arbiter.getZ();
        for (int h = 0; h < 7; h++) {
            level.sendParticles(ParticleTypes.END_ROD,
                    x - 0.7, y + h + 0.3, z, 1, 0.05, 0.1, 0.05, 0.0);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    x + 0.7, y + h + 0.3, z, 1, 0.05, 0.1, 0.05, 0.0);
        }
    }

    // ===== QUERIES =====

    /** The active Arbiter context, or null — the gate's "an attempt is already live" check. */
    public static BossContext findActiveArbiter(MinecraftServer server) {
        for (BossContext ctx : BossManager.getAllContexts()) {
            if (isArbiter(ctx) && ctx.getState().isActive()) return ctx;
        }
        return null;
    }

    private static boolean isArbiter(BossContext ctx) {
        return ARBITER_ID.equals(ctx.getProfile().getBossId());
    }

    private static ServerLevel levelFor(MinecraftServer server, BossContext ctx) {
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, ctx.getDimension()));
    }

    // ===== REGISTRATION =====

    /**
     * Ensure the BossProfile is mapped to the Arbiter EntityType. Called on first spawn — the
     * profile itself comes from the content pipeline ({@code data/duality/content/bosses/}), so
     * registration cannot happen at mod-construction time.
     */
    private static void ensureProfileMapped() {
        if (profileRegistered) return;
        profileRegistered = true;

        BossProfile profile = BossRegistry.get(ARBITER_ID);
        if (profile != null) {
            BossRegistry.register(profile, ModEntities.ARBITER.get());
            Duality.LOGGER.debug("ArbiterBossHandler: registered Arbiter EntityType → BossProfile '{}'",
                    ARBITER_ID);
        }
    }

    private static void deny(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal(message).withStyle(ChatFormatting.RED), true);
    }
}
