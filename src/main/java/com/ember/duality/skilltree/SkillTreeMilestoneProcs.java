package com.ember.duality.skilltree;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossAPI;
import com.ember.duality.combat.dash.PhantomDashHandler;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import com.ember.duality.element.skill.controller.PlayerSkillState;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.skilltree.skill.AnimeCapstoneExecutor;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Lightweight, high-feel passive VFX &amp; SFX proc engine for Milestones 5, 10, and 15
 * (indices {@code 4}, {@code 9}, {@code 14}) across all 12 Anime Skill Tree branches.
 *
 * <p>Design goal: keep bonus damage modest so the Capstone Ultimate (Node 20) remains the
 * centerpiece, while making every milestone feel immediately exciting with distinct anime colors,
 * crisp particle geometry, and balanced sound cues.</p>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class SkillTreeMilestoneProcs {

    // Palette dust options (reused statically — zero per-hit allocations)
    private static final DustParticleOptions DUST_BLUE_CURSED = new DustParticleOptions(new Vector3f(0.18f, 0.72f, 1.0f), 1.05f);
    private static final DustParticleOptions DUST_CRIMSON = new DustParticleOptions(new Vector3f(0.90f, 0.12f, 0.24f), 1.1f);
    private static final DustParticleOptions DUST_BLACK = new DustParticleOptions(new Vector3f(0.06f, 0.03f, 0.08f), 1.15f);
    private static final DustParticleOptions DUST_VIOLET = new DustParticleOptions(new Vector3f(0.62f, 0.24f, 1.0f), 1.0f);
    private static final DustParticleOptions DUST_SAKURA = new DustParticleOptions(new Vector3f(1.0f, 0.61f, 0.79f), 1.0f);
    private static final DustParticleOptions DUST_WIND_CYAN = new DustParticleOptions(new Vector3f(0.30f, 0.91f, 1.0f), 0.95f);
    private static final DustParticleOptions DUST_SAGE = new DustParticleOptions(new Vector3f(0.55f, 0.95f, 0.55f), 0.85f);
    private static final DustParticleOptions DUST_GOLD = new DustParticleOptions(new Vector3f(1.0f, 0.84f, 0.28f), 1.05f);
    private static final DustParticleOptions DUST_JADE = new DustParticleOptions(new Vector3f(0.18f, 0.94f, 0.78f), 1.0f);
    private static final DustParticleOptions DUST_AMBER = new DustParticleOptions(new Vector3f(1.0f, 0.42f, 0.12f), 1.05f);
    private static final DustParticleOptions DUST_WHITE_BLUE = new DustParticleOptions(new Vector3f(0.84f, 0.95f, 1.0f), 1.0f);

    private static final class PlayerProcState {
        int hitCounter;
        int emberStacks;
        int solarCadenceStacks;
        long lastSolarHitTick;
        int miniZoneStacks;
        long miniZoneUntilTick;
        long lastHitTakenTick;
        long nextOffenseProcTick;
        long nextDefenseProcTick;
        long nextLowHpProcTick;
        long nextKillProcTick;
        long nextDashBonusUntilTick;
        long nextPeriodicTick;
        long nextAegisTick;
        long nextManaEchoTick;
        double pendingManaEcho;
    }

    private record DelayedPop(
            UUID attackerId,
            UUID targetId,
            long fireTick,
            float damage,
            AnimeBranchId branch,
            int tier
    ) {}

    private record BleedDot(
            UUID attackerId,
            UUID targetId,
            long nextTick,
            int remainingTicks,
            float damage
    ) {}

    private static final Map<UUID, PlayerProcState> STATES = new ConcurrentHashMap<>();
    private static final List<DelayedPop> DELAYED_POPS = new CopyOnWriteArrayList<>();
    private static final List<BleedDot> BLEED_DOTS = new CopyOnWriteArrayList<>();
    private static final ThreadLocal<Boolean> IN_PROC = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private SkillTreeMilestoneProcs() {}

    private static PlayerProcState state(UUID id) {
        return STATES.computeIfAbsent(id, k -> new PlayerProcState());
    }

    public static void clearPlayer(@Nullable UUID playerId) {
        if (playerId != null) {
            STATES.remove(playerId);
        }
    }

    /** Called by {@link SkillTreeManager} when a player spends Mana on a skill (Hollow Collapse M2). */
    public static void onManaSpent(@Nullable ServerPlayer player, double manaSpent) {
        if (player == null || manaSpent <= 1.0) return;
        PlayerSkillTreeData data = SkillTreeManager.get(player);
        if (data.getChosenBranch() != AnimeBranchId.HOLLOW_COLLAPSE || data.getUnlockedNodeCount() <= SkillTreeCatalog.MILESTONE_2_INDEX) {
            return;
        }
        PlayerProcState st = state(player.getUUID());
        st.pendingManaEcho = Math.min(24.0, st.pendingManaEcho + manaSpent * 0.12);
        st.nextManaEchoTick = player.level().getGameTime() + 40L;
    }

    /** Called by {@link PhantomDashHandler} hook when Heavenly Flash passes through an entity. */
    public static void onHeavenlyDashPassThrough(@Nullable ServerPlayer player, @Nullable LivingEntity target) {
        if (player == null || target == null || player.level().isClientSide()) return;
        PlayerSkillTreeData data = SkillTreeManager.get(player);
        if (data.getChosenBranch() != AnimeBranchId.HEAVENLY_FLASH) return;
        int n = data.getUnlockedNodeCount();
        if (n <= SkillTreeCatalog.MILESTONE_1_INDEX) return;

        PlayerProcState st = state(player.getUUID());
        st.nextDashBonusUntilTick = player.level().getGameTime() + 50L;

        // Milestone 5: crisp violet-obsidian slipstream X-cut 3D VFX + real anime SFX (NO impact frame)
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, true));
        ServerLevel sl = player.serverLevel();
        emitMilestoneVfx(sl, AnimeBranchId.HEAVENLY_FLASH, player,
                target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                player.getX(), player.getY() + 1.0, player.getZ(), 1.2f, 12, 1.0f);
        dealMilestoneTierDamage(player, target, 1);
    }

    /** Pure query: active Mini-Zone AD bonus for Black Flash M3. */
    public static float getMiniZoneBonusMult(@Nullable ServerPlayer player) {
        if (player == null) return 1.0f;
        PlayerProcState st = STATES.get(player.getUUID());
        if (st == null || st.miniZoneStacks <= 0 || player.level().getGameTime() > st.miniZoneUntilTick) {
            return 1.0f;
        }
        return 1.0f + st.miniZoneStacks * 0.05f;
    }

    /** Pure query: active Solar Cadence crit bonus for Solar Judgment M2. */
    public static double getSolarCadenceCritBonus(@Nullable ServerPlayer player) {
        if (player == null) return 0.0;
        PlayerProcState st = STATES.get(player.getUUID());
        if (st == null || st.solarCadenceStacks <= 0) return 0.0;
        if (player.level().getGameTime() - st.lastSolarHitTick > 50L) return 0.0;
        return st.solarCadenceStacks * 0.02;
    }

    /** Pure query: Sage Stillness mana regen multiplier (Rasenshuriken M2). */
    public static double getPassiveManaRegenMult(@Nullable ServerPlayer player) {
        if (player == null) return 1.0;
        PlayerSkillTreeData data = SkillTreeManager.get(player);
        if (data.getChosenBranch() != AnimeBranchId.RASENSHURIKEN_SPIRAL
                || data.getUnlockedNodeCount() <= SkillTreeCatalog.MILESTONE_2_INDEX) {
            return 1.0;
        }
        PlayerProcState st = STATES.get(player.getUUID());
        if (st == null || player.level().getGameTime() - st.lastHitTakenTick >= 60L) {
            return 1.35;
        }
        return 1.0;
    }

    /** Pure query: Azure Lotus Formation Harmony cooldown & spell power bonus (M3). */
    public static boolean isAzureHarmonyActive(@Nullable ServerPlayer player) {
        if (player == null) return false;
        PlayerSkillTreeData data = SkillTreeManager.get(player);
        if (data.getChosenBranch() != AnimeBranchId.AZURE_LOTUS_DOMAIN
                || data.getUnlockedNodeCount() <= SkillTreeCatalog.MILESTONE_3_INDEX) {
            return false;
        }
        return AnimeCapstoneExecutor.isToggleActive(player.getUUID())
                || (player.getHealth() / Math.max(1.0f, player.getMaxHealth())) > 0.70f;
    }

    // ===== EVENT HOOKS =====

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingHurt(LivingHurtEvent event) {
        if (Boolean.TRUE.equals(IN_PROC.get())) return;
        LivingEntity victim = event.getEntity();
        if (victim == null || victim.level().isClientSide() || event.getAmount() <= 0.0f) return;

        long now = victim.level().getGameTime();

        // 1. Offensive procs when player hits a mob
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && attacker != victim) {
            PlayerSkillTreeData data = SkillTreeManager.get(attacker);
            AnimeBranchId branch = data.getChosenBranch();
            int n = data.getUnlockedNodeCount();
            if (branch != null && n > SkillTreeCatalog.MILESTONE_1_INDEX) {
                handleOffensiveMilestone(attacker, victim, branch, n, event, now);
            }
        }

        // 2. Defensive / retaliation procs when player takes damage
        if (victim instanceof ServerPlayer defender) {
            PlayerSkillTreeData data = SkillTreeManager.get(defender);
            AnimeBranchId branch = data.getChosenBranch();
            int n = data.getUnlockedNodeCount();
            PlayerProcState st = state(defender.getUUID());
            st.lastHitTakenTick = now;

            if (branch != null && n > SkillTreeCatalog.MILESTONE_1_INDEX) {
                handleDefensiveMilestone(defender, event, branch, n, st, now);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim == null || victim.level().isClientSide()) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer) || killer == victim) return;

        PlayerSkillTreeData data = SkillTreeManager.get(killer);
        AnimeBranchId branch = data.getChosenBranch();
        int n = data.getUnlockedNodeCount();
        if (branch == null || n <= SkillTreeCatalog.MILESTONE_3_INDEX) return;

        long now = killer.level().getGameTime();
        PlayerProcState st = state(killer.getUUID());
        if (now < st.nextKillProcTick) return;

        ServerLevel sl = killer.serverLevel();
        if (branch == AnimeBranchId.SENBONZAKURA_BLOOM) {
            st.nextKillProcTick = now + 30L;
            restoreMana(killer, 6.0);
            emitRing(sl, DUST_SAKURA, victim.getX(), victim.getY() + 0.9, victim.getZ(), 1.25, 12);
            sl.sendParticles(ParticleTypes.CHERRY_LEAVES, victim.getX(), victim.getY() + 1.1, victim.getZ(), 10, 0.4, 0.3, 0.4, 0.05);
            sl.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.42f, 1.55f);
        } else if (branch == AnimeBranchId.EQUINOX_FURY_LOTUS && (victim.isOnFire() || victim.getRemainingFireTicks() > 0)) {
            st.nextKillProcTick = now + 50L;
            restoreMana(killer, 8.0);
            killer.heal(1.5f);
            emitRing(sl, DUST_AMBER, victim.getX(), victim.getY() + 0.9, victim.getZ(), 1.0, 10);
            sl.sendParticles(DUST_VIOLET, victim.getX(), victim.getY() + 1.0, victim.getZ(), 8, 0.3, 0.3, 0.3, 0.04);
            sl.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                    SoundEvents.BLAZE_AMBIENT, SoundSource.PLAYERS, 0.35f, 1.45f);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();

        // Delayed pops (Black Flash blue cursed pop & Equinox echo ember)
        if (!DELAYED_POPS.isEmpty()) {
            List<DelayedPop> duePops = new ArrayList<>();
            DELAYED_POPS.removeIf(pop -> {
                if (now >= pop.fireTick) {
                    duePops.add(pop);
                    return true;
                }
                return false;
            });
            for (DelayedPop pop : duePops) {
                fireDelayedPop(server, pop);
            }
        }

        // Light bleed ticks (Senbonzakura M2)
        if (!BLEED_DOTS.isEmpty()) {
            List<BleedDot> dueDots = new ArrayList<>();
            BLEED_DOTS.removeIf(dot -> {
                if (now >= dot.nextTick) {
                    dueDots.add(dot);
                    return true;
                }
                return false;
            });
            for (BleedDot dot : dueDots) {
                ServerPlayer attacker = server.getPlayerList().getPlayer(dot.attackerId);
                LivingEntity target = findTarget(server, dot.targetId);
                if (attacker == null || target == null || !target.isAlive()) continue;
                dealMilestoneDamage(attacker, target, 0.10f, 1.8f, 0.32f, 8.0f);
                attacker.serverLevel().sendParticles(DUST_SAKURA,
                        target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                        4, 0.25, 0.25, 0.25, 0.02);
                if (dot.remainingTicks > 1) {
                    BLEED_DOTS.add(new BleedDot(dot.attackerId, dot.targetId, now + 20L, dot.remainingTicks - 1, dot.damage));
                }
            }
        }

        // Periodic player passive ticks (Azure Lotus ripple, Sovereign Astral Aegis, Hollow Mana Echo, Sage motes, Solar motes)
        if (now % 10L == 0L) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                tickPlayerPassives(player, now);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            STATES.remove(event.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        STATES.clear();
        DELAYED_POPS.clear();
        BLEED_DOTS.clear();
    }

    // ===== OFFENSIVE PROCS =====

    private static void handleOffensiveMilestone(ServerPlayer attacker,
                                                 LivingEntity victim,
                                                 AnimeBranchId branch,
                                                 int unlockedNodes,
                                                 LivingHurtEvent event,
                                                 long now) {
        PlayerProcState st = state(attacker.getUUID());
        ServerLevel sl = attacker.serverLevel();
        st.hitCounter++;
        boolean hasM2 = unlockedNodes > SkillTreeCatalog.MILESTONE_2_INDEX;
        boolean hasM3 = unlockedNodes > SkillTreeCatalog.MILESTONE_3_INDEX;
        float ad = getSafeAd(attacker);

        switch (branch) {
            case BLACK_FLASH -> {
                // Mini-Zone bonus on hits
                if (hasM3 && st.miniZoneStacks > 0 && now <= st.miniZoneUntilTick) {
                    event.setAmount(event.getAmount() * (1.0f + st.miniZoneStacks * 0.05f));
                }
                // Immediate crisp blue/crimson/black cursed spark proc (0t delay — locked to hit & SFX!)
                double chance = hasM3 ? 0.28 : (hasM2 ? 0.22 : 0.15);
                if (now >= st.nextOffenseProcTick && attacker.getRandom().nextDouble() < chance) {
                    st.nextOffenseProcTick = now + 18L;
                    int tier = hasM3 ? 3 : (hasM2 ? 2 : 1);
                    double tx = victim.getX();
                    double ty = victim.getY() + victim.getBbHeight() * 0.55;
                    double tz = victim.getZ();
                    Vec3 look = attacker.getLookAngle().normalize();
                    emitMilestoneVfx(sl, AnimeBranchId.BLACK_FLASH, attacker,
                            tx, ty, tz, tx + look.x, ty + look.y, tz + look.z,
                            1.2f + tier * 0.25f, 14, (float) tier);
                    dealMilestoneTierDamage(attacker, victim, tier);
                    if (tier >= 2) {
                        restoreMana(attacker, 4.0);
                        shaveUltimateCooldown(attacker, 8);
                    }
                    if (tier >= 3) {
                        st.miniZoneStacks = Math.min(3, st.miniZoneStacks + 1);
                        st.miniZoneUntilTick = now + 80L;
                    }
                }
            }
            case HEAVENLY_FLASH -> {
                if (hasM3 && now <= st.nextDashBonusUntilTick) {
                    st.nextDashBonusUntilTick = 0L;
                    event.setAmount(event.getAmount() * 1.15f);
                    dealMilestoneTierDamage(attacker, victim, 3);
                    emitRing(sl, DUST_VIOLET, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6, victim.getZ(), 0.85, 8);
                    sl.sendParticles(ParticleTypes.SWEEP_ATTACK, victim.getX(), victim.getY() + 1.0, victim.getZ(), 1, 0, 0, 0, 0);
                    sl.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                            SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.45f, 1.65f);
                }
            }
            case HOLLOW_COLLAPSE -> {
                if (now >= st.nextOffenseProcTick && attacker.getRandom().nextDouble() < 0.16) {
                    st.nextOffenseProcTick = now + 80L;
                    // Gentle micro Azure pull orb
                    AABB box = victim.getBoundingBox().inflate(3.2);
                    for (LivingEntity mob : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e != attacker && e.isAlive() && !(e instanceof Player))) {
                        Vec3 pull = victim.position().subtract(mob.position());
                        if (pull.lengthSqr() > 0.25) {
                            mob.setDeltaMovement(mob.getDeltaMovement().add(pull.normalize().scale(0.32)));
                            mob.hurtMarked = true;
                        }
                    }
                    dealMilestoneTierDamage(attacker, victim, hasM3 ? 3 : (hasM2 ? 2 : 1));
                    emitMilestoneVfx(sl, AnimeBranchId.HOLLOW_COLLAPSE, attacker,
                            victim.getX(), victim.getY() + 0.9, victim.getZ(),
                            attacker.getX(), attacker.getY() + 1.0, attacker.getZ(), 1.4f, 16, hasM3 ? 3.0f : 1.0f);
                }
            }
            case GETSUGA_ECLIPSE -> {
                // M2: Execution pressure ring below 40% HP
                if (hasM2 && (victim.getHealth() / Math.max(1.0f, victim.getMaxHealth())) < 0.40f && now >= st.nextOffenseProcTick) {
                    event.setAmount(event.getAmount() * 1.10f);
                    emitRing(sl, DUST_CRIMSON, victim.getX(), victim.getY() + 0.6, victim.getZ(), 0.95, 8);
                }
                // M1: Mini crimson-black crescent spark slash (16% chance)
                if (now >= st.nextOffenseProcTick && attacker.getRandom().nextDouble() < 0.16) {
                    st.nextOffenseProcTick = now + 70L;
                    Vec3 look = attacker.getLookAngle().normalize();
                    double cx = victim.getX();
                    double cy = victim.getY() + victim.getBbHeight() * 0.55;
                    double cz = victim.getZ();
                    dealMilestoneTierDamage(attacker, victim, hasM2 ? 2 : 1);
                    emitMilestoneVfx(sl, AnimeBranchId.GETSUGA_ECLIPSE, attacker,
                            cx, cy, cz, cx + look.x * 2.0, cy + look.y * 2.0, cz + look.z * 2.0,
                            1.4f, 14, hasM2 ? 2.0f : 1.0f);
                }
            }
            case SENBONZAKURA_BLOOM -> {
                if (hasM2 && now >= st.nextOffenseProcTick && attacker.getRandom().nextDouble() < 0.15) {
                    st.nextOffenseProcTick = now + 60L;
                    BLEED_DOTS.add(new BleedDot(attacker.getUUID(), victim.getUUID(), now + 20L, 3, 1.0f));
                    emitMilestoneVfx(sl, AnimeBranchId.SENBONZAKURA_BLOOM, attacker,
                            victim.getX(), victim.getY() + 1.0, victim.getZ(),
                            victim.getX(), victim.getY() + 1.5, victim.getZ(), 1.2f, 16, 2.0f);
                }
            }
            case RASENSHURIKEN_SPIRAL -> {
                if (now >= st.nextOffenseProcTick && attacker.getRandom().nextDouble() < 0.18) {
                    st.nextOffenseProcTick = now + 70L;
                    victim.setDeltaMovement(victim.getDeltaMovement().add(0.0, 0.26, 0.0));
                    victim.hurtMarked = true;
                    dealMilestoneTierDamage(attacker, victim, 1);
                    emitMilestoneVfx(sl, AnimeBranchId.RASENSHURIKEN_SPIRAL, attacker,
                            victim.getX(), victim.getY() + 0.5, victim.getZ(),
                            victim.getX(), victim.getY() + 1.4, victim.getZ(), 1.25f, 14, 1.0f);
                }
                if (hasM3 && attacker.getRandom().nextDouble() < 0.12) {
                    victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0, false, true));
                    victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, false, true));
                    shaveUltimateCooldown(attacker, 12);
                    emitMilestoneVfx(sl, AnimeBranchId.RASENSHURIKEN_SPIRAL, attacker,
                            victim.getX(), victim.getY() + 0.9, victim.getZ(),
                            victim.getX(), victim.getY() + 1.6, victim.getZ(), 1.5f, 16, 3.0f);
                }
            }
            case CHIDORI_RAIKIRI -> {
                if (now >= st.nextOffenseProcTick && attacker.getRandom().nextDouble() < 0.16) {
                    st.nextOffenseProcTick = now + 60L;
                    int maxTargets = hasM3 ? 2 : 1;
                    double range = hasM3 ? 4.5 : 3.2;
                    float arcDmg = hasM3 ? 2.4f : 1.8f;
                    List<LivingEntity> nearby = sl.getEntitiesOfClass(LivingEntity.class,
                            victim.getBoundingBox().inflate(range),
                            e -> e != attacker && e != victim && e.isAlive() && !(e instanceof Player));
                    int jumped = 0;
                    for (LivingEntity other : nearby) {
                        if (jumped >= maxTargets) break;
                        jumped++;
                        emitMilestoneVfx(sl, AnimeBranchId.CHIDORI_RAIKIRI, attacker,
                                victim.getX(), victim.getY() + 1.0, victim.getZ(),
                                other.getX(), other.getY() + 1.0, other.getZ(), 1.2f, 10, hasM3 ? 3.0f : 1.0f);
                        dealMilestoneTierDamage(attacker, other, hasM3 ? 3 : 1);
                        if (hasM3) {
                            other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1, false, true));
                        }
                    }
                }
            }
            case SOLAR_JUDGMENT -> {
                // M2: Solar Cadence stacks
                if (hasM2) {
                    if (now - st.lastSolarHitTick <= 44L) {
                        st.solarCadenceStacks = Math.min(5, st.solarCadenceStacks + 1);
                    } else {
                        st.solarCadenceStacks = 1;
                    }
                    st.lastSolarHitTick = now;
                }
                // M1: Golden Sun-Arc spark ring
                if (now >= st.nextOffenseProcTick && attacker.getRandom().nextDouble() < 0.16) {
                    st.nextOffenseProcTick = now + 70L;
                    dealMilestoneTierDamage(attacker, victim, 1);
                    emitMilestoneVfx(sl, AnimeBranchId.SOLAR_JUDGMENT, attacker,
                            victim.getX(), victim.getY() + 0.9, victim.getZ(),
                            attacker.getX(), attacker.getY() + 1.0, attacker.getZ(), 1.3f, 13, 1.0f);
                }
                // M3: Radiant Cross-Cut on burning foes (+1 HP heal)
                if (hasM3 && (victim.isOnFire() || victim.getRemainingFireTicks() > 0) && now >= st.nextKillProcTick) {
                    st.nextKillProcTick = now + 120L;
                    dealMilestoneTierDamage(attacker, victim, 3);
                    attacker.heal(1.0f);
                    emitMilestoneVfx(sl, AnimeBranchId.SOLAR_JUDGMENT, attacker,
                            victim.getX(), victim.getY() + 0.95, victim.getZ(),
                            attacker.getX(), attacker.getY() + 1.0, attacker.getZ(), 1.5f, 14, 3.0f);
                }
            }
            case CONQUEROR_WRATH -> {
                // M2: Every 4th hit shock puff
                if (hasM2 && st.hitCounter % 4 == 0) {
                    Vec3 kb = victim.position().subtract(attacker.position());
                    if (kb.lengthSqr() > 0.01) {
                        victim.setDeltaMovement(victim.getDeltaMovement().add(kb.normalize().scale(0.32).add(0, 0.1, 0)));
                        victim.hurtMarked = true;
                    }
                    dealMilestoneTierDamage(attacker, victim, 2);
                    emitMilestoneVfx(sl, AnimeBranchId.CONQUEROR_WRATH, attacker,
                            victim.getX(), victim.getY() + 0.55, victim.getZ(),
                            victim.getX(), victim.getY() + 1.0, victim.getZ(), 1.5f, 14, 2.0f);
                } else if (now >= st.nextOffenseProcTick && attacker.getRandom().nextDouble() < 0.16) {
                    st.nextOffenseProcTick = now + 80L;
                    victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 0, false, true));
                    dealMilestoneTierDamage(attacker, victim, 1);
                    emitMilestoneVfx(sl, AnimeBranchId.CONQUEROR_WRATH, attacker,
                            victim.getX(), victim.getY() + 0.65, victim.getZ(),
                            victim.getX(), victim.getY() + 1.0, victim.getZ(), 1.3f, 13, 1.0f);
                }
            }
            case EQUINOX_FURY_LOTUS -> {
                st.emberStacks++;
                if (st.emberStacks >= 3) {
                    st.emberStacks = 0;
                    dealMilestoneTierDamage(attacker, victim, 1);
                    emitMilestoneVfx(sl, AnimeBranchId.EQUINOX_FURY_LOTUS, attacker,
                            victim.getX(), victim.getY() + 0.85, victim.getZ(),
                            victim.getX(), victim.getY() + 1.2, victim.getZ(), 1.35f, 15, 1.0f);
                    if (hasM2) {
                        DELAYED_POPS.add(new DelayedPop(attacker.getUUID(), victim.getUUID(),
                                now + 10L, 1.5f, AnimeBranchId.EQUINOX_FURY_LOTUS, 2));
                    }
                } else {
                    sl.sendParticles(st.emberStacks == 1 ? DUST_AMBER : DUST_VIOLET,
                            victim.getX(), victim.getY() + 0.95, victim.getZ(), 2, 0.2, 0.2, 0.2, 0.0);
                }
            }
            default -> {
                // Azure Lotus & Sovereign Astral Avatar focus on defensive / periodic procs
            }
        }
    }

    // ===== DEFENSIVE & LOW-HP PROCS =====

    private static void handleDefensiveMilestone(ServerPlayer defender,
                                                 LivingHurtEvent event,
                                                 AnimeBranchId branch,
                                                 int unlockedNodes,
                                                 PlayerProcState st,
                                                 long now) {
        ServerLevel sl = defender.serverLevel();
        boolean hasM2 = unlockedNodes > SkillTreeCatalog.MILESTONE_2_INDEX;
        boolean hasM3 = unlockedNodes > SkillTreeCatalog.MILESTONE_3_INDEX;
        LivingEntity attacker = event.getSource().getEntity() instanceof LivingEntity le && le != defender ? le : null;

        switch (branch) {
            case HOLLOW_COLLAPSE -> {
                if (hasM3 && event.getAmount() >= 6.0f && now >= st.nextDefenseProcTick) {
                    st.nextDefenseProcTick = now + 240L;
                    event.setAmount(event.getAmount() * 0.78f);
                    emitRing(sl, DUST_WHITE_BLUE, defender.getX(), defender.getY() + 1.0, defender.getZ(), 1.25, 14);
                    sl.playSound(null, defender.getX(), defender.getY(), defender.getZ(),
                            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.50f, 1.35f);
                }
            }
            case GETSUGA_ECLIPSE -> {
                if (hasM3 && now >= st.nextLowHpProcTick
                        && (defender.getHealth() - event.getAmount()) < defender.getMaxHealth() * 0.50f) {
                    st.nextLowHpProcTick = now + 440L;
                    defender.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 120, 0, false, true));
                    defender.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 120, 0, false, true));
                    emitRing(sl, DUST_CRIMSON, defender.getX(), defender.getY() + 1.2, defender.getZ(), 1.15, 12);
                    sl.sendParticles(DUST_BLACK, defender.getX(), defender.getY() + 1.4, defender.getZ(), 8, 0.35, 0.3, 0.35, 0.03);
                    sl.playSound(null, defender.getX(), defender.getY(), defender.getZ(),
                            SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.22f, 1.65f);
                }
            }
            case SENBONZAKURA_BLOOM -> {
                if (attacker != null && now >= st.nextDefenseProcTick && defender.getRandom().nextDouble() < 0.18) {
                    st.nextDefenseProcTick = now + 80L;
                    dealMilestoneTierDamage(defender, attacker, 1);
                    Vec3 kb = attacker.position().subtract(defender.position());
                    if (kb.lengthSqr() > 0.01) {
                        attacker.setDeltaMovement(attacker.getDeltaMovement().add(kb.normalize().scale(0.28)));
                        attacker.hurtMarked = true;
                    }
                    emitRing(sl, DUST_SAKURA, defender.getX(), defender.getY() + 0.9, defender.getZ(), 1.3, 12);
                    sl.playSound(null, defender.getX(), defender.getY(), defender.getZ(),
                            SoundEvents.CHERRY_WOOD_HIT, SoundSource.PLAYERS, 0.45f, 1.6f);
                }
            }
            case CHIDORI_RAIKIRI -> {
                if (hasM2 && attacker != null && now >= st.nextDefenseProcTick
                        && PhantomDashHandler.getDashCharges(defender.getUUID()) > 0
                        && defender.getRandom().nextDouble() < 0.10) {
                    st.nextDefenseProcTick = now + 120L;
                    event.setAmount(0.0f);
                    emitRing(sl, DUST_WIND_CYAN, defender.getX(), defender.getY() + 1.0, defender.getZ(), 0.95, 10);
                    sl.playSound(null, defender.getX(), defender.getY(), defender.getZ(),
                            SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.22f, 2.0f);
                }
            }
            case CONQUEROR_WRATH -> {
                if (hasM3 && now >= st.nextLowHpProcTick
                        && (defender.getHealth() - event.getAmount()) < defender.getMaxHealth() * 0.35f) {
                    st.nextLowHpProcTick = now + 560L;
                    defender.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 80, 0, false, true));
                    AABB box = defender.getBoundingBox().inflate(4.5);
                    for (LivingEntity mob : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e != defender && e.isAlive())) {
                        Vec3 push = mob.position().subtract(defender.position());
                        if (push.lengthSqr() > 0.01) {
                            mob.setDeltaMovement(mob.getDeltaMovement().add(push.normalize().scale(0.55).add(0, 0.18, 0)));
                            mob.hurtMarked = true;
                        }
                    }
                    emitRing(sl, DUST_CRIMSON, defender.getX(), defender.getY() + 0.9, defender.getZ(), 2.2, 18);
                    emitRing(sl, DUST_BLACK, defender.getX(), defender.getY() + 1.1, defender.getZ(), 1.8, 12);
                    sl.playSound(null, defender.getX(), defender.getY(), defender.getZ(),
                            SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.35f, 0.65f);
                }
            }
            case AZURE_LOTUS_DOMAIN -> {
                if (hasM2 && attacker != null && now >= st.nextDefenseProcTick) {
                    st.nextDefenseProcTick = now + 90L;
                    emitMilestoneVfx(sl, AnimeBranchId.AZURE_LOTUS_DOMAIN, defender,
                            defender.getX(), defender.getY() + 1.4, defender.getZ(),
                            attacker.getX(), attacker.getY() + 1.0, attacker.getZ(), 1.2f, 14, 2.0f);
                    dealMilestoneTierDamage(defender, attacker, 2);
                }
            }
            case SOVEREIGN_ASTRAL_AVATAR -> {
                // M1: Mini Golden Bell ripple (-12% dmg, 18% chance)
                if (now >= st.nextDefenseProcTick && defender.getRandom().nextDouble() < 0.18) {
                    st.nextDefenseProcTick = now + 80L;
                    event.setAmount(event.getAmount() * 0.88f);
                    emitMilestoneVfx(sl, AnimeBranchId.SOVEREIGN_ASTRAL_AVATAR, defender,
                            defender.getX(), defender.getY() + 0.15, defender.getZ(),
                            defender.getX(), defender.getY() + 1.5, defender.getZ(), 1.2f, 16, 1.0f);
                }
                // M2: Mild golden reflect while HP > 50%
                if (hasM2 && attacker != null && (defender.getHealth() / Math.max(1.0f, defender.getMaxHealth())) > 0.50f) {
                    float reflect = Math.min(6.0f, event.getAmount() * 0.18f);
                    if (reflect >= 0.4f) {
                        dealMilestoneDamage(defender, attacker, 0.0f, reflect, 0.32f, 22.0f);
                        sl.sendParticles(DUST_GOLD, attacker.getX(), attacker.getY() + 1.0, attacker.getZ(), 4, 0.2, 0.2, 0.2, 0.02);
                    }
                }
            }
            default -> {
            }
        }
    }

    // ===== PERIODIC & DELAYED HELPERS =====

    private static void tickPlayerPassives(ServerPlayer player, long now) {
        if (!player.isAlive() || player.isSpectator()) return;
        PlayerSkillTreeData data = SkillTreeManager.get(player);
        AnimeBranchId branch = data.getChosenBranch();
        int n = data.getUnlockedNodeCount();
        if (branch == null || n <= SkillTreeCatalog.MILESTONE_1_INDEX) return;

        PlayerProcState st = state(player.getUUID());
        ServerLevel sl = player.serverLevel();

        // Hollow Collapse M2: delayed Mana Echo refund
        if (st.pendingManaEcho > 0.0 && now >= st.nextManaEchoTick) {
            restoreMana(player, st.pendingManaEcho);
            st.pendingManaEcho = 0.0;
            sl.sendParticles(DUST_BLUE_CURSED, player.getX(), player.getY() + 1.1, player.getZ(), 5, 0.3, 0.3, 0.3, 0.02);
        }

        // Azure Lotus M1: peaceful Qi & HP ripple every 4.5s
        if (branch == AnimeBranchId.AZURE_LOTUS_DOMAIN && now >= st.nextPeriodicTick) {
            st.nextPeriodicTick = now + 90L;
            restoreMana(player, 3.0);
            player.heal(0.5f);
            emitRing(sl, DUST_JADE, player.getX(), player.getY() + 0.15, player.getZ(), 0.9, 8);
            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.16f, 1.55f);
        }

        // Sovereign M3: periodic Golden Ward (+2.0 absorption for 7s every 20s)
        if (branch == AnimeBranchId.SOVEREIGN_ASTRAL_AVATAR && n > SkillTreeCatalog.MILESTONE_3_INDEX && now >= st.nextAegisTick) {
            st.nextAegisTick = now + 400L;
            if (player.getAbsorptionAmount() < 2.0f) {
                player.setAbsorptionAmount(2.0f);
                emitRing(sl, DUST_GOLD, player.getX(), player.getY() + 0.9, player.getZ(), 1.1, 10);
                sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.25f, 1.05f);
            }
        }

        // Rasenshuriken M2: gentle sage aura motes while safe out of combat
        if (branch == AnimeBranchId.RASENSHURIKEN_SPIRAL && n > SkillTreeCatalog.MILESTONE_2_INDEX
                && now - st.lastHitTakenTick >= 60L) {
            sl.sendParticles(DUST_SAGE, player.getX(), player.getY() + 0.8, player.getZ(), 2, 0.35, 0.45, 0.35, 0.01);
        }

        // Solar Judgment M2: orbiting cadence motes
        if (branch == AnimeBranchId.SOLAR_JUDGMENT && st.solarCadenceStacks > 0) {
            if (now - st.lastSolarHitTick > 50L) {
                st.solarCadenceStacks = 0;
            } else {
                for (int i = 0; i < st.solarCadenceStacks; i++) {
                    double a = (now * 0.18) + (i * Math.PI * 2.0 / st.solarCadenceStacks);
                    sl.sendParticles(DUST_GOLD,
                            player.getX() + Math.cos(a) * 0.9,
                            player.getY() + 1.0,
                            player.getZ() + Math.sin(a) * 0.9,
                            1, 0, 0, 0, 0);
                }
            }
        }
    }

    private static void fireDelayedPop(MinecraftServer server, DelayedPop pop) {
        ServerPlayer attacker = server.getPlayerList().getPlayer(pop.attackerId);
        LivingEntity target = findTarget(server, pop.targetId);
        if (attacker == null || target == null || !target.isAlive()) return;
        ServerLevel sl = attacker.serverLevel();
        double tx = target.getX();
        double ty = target.getY() + target.getBbHeight() * 0.55;
        double tz = target.getZ();

        if (pop.branch == AnimeBranchId.BLACK_FLASH) {
            Vec3 look = attacker.getLookAngle().normalize();
            emitMilestoneVfx(sl, AnimeBranchId.BLACK_FLASH, attacker,
                    tx, ty, tz, tx + look.x, ty + look.y, tz + look.z,
                    1.2f + pop.tier * 0.25f, 14, (float) pop.tier);
            dealMilestoneTierDamage(attacker, target, pop.tier);

            if (pop.tier >= 2) {
                restoreMana(attacker, 4.0);
                shaveUltimateCooldown(attacker, 8);
            }
            if (pop.tier >= 3) {
                PlayerProcState st = state(attacker.getUUID());
                st.miniZoneStacks = Math.min(3, st.miniZoneStacks + 1);
                st.miniZoneUntilTick = sl.getGameTime() + 80L;
            }
        } else if (pop.branch == AnimeBranchId.EQUINOX_FURY_LOTUS) {
            emitMilestoneVfx(sl, AnimeBranchId.EQUINOX_FURY_LOTUS, attacker,
                    tx, ty, tz, tx, ty + 0.5, tz, 1.3f, 14, 2.0f);
            dealMilestoneTierDamage(attacker, target, pop.tier);
        }
    }

    private static boolean isBoss(LivingEntity entity) {
        return BossAPI.isBoss(entity) || entity.getMaxHealth() >= 150.0f;
    }

    /**
     * Dispatches balanced passive milestone damage for Tier 1 (M5), Tier 2 (M10), or Tier 3 (M15).
     */
    private static void dealMilestoneTierDamage(ServerPlayer attacker, LivingEntity target, int tier) {
        if (tier >= 3) {
            dealMilestoneDamage(attacker, target, 0.40f, 5.5f, 0.40f, 32.0f);
        } else if (tier == 2) {
            dealMilestoneDamage(attacker, target, 0.28f, 4.0f, 0.32f, 22.0f);
        } else {
            dealMilestoneDamage(attacker, target, 0.18f, 2.5f, 0.25f, 14.0f);
        }
    }

    /**
     * Deals milestone proc damage cleanly inside melee i-frame windows by temporarily clearing
     * {@code target.invulnerableTime}, splitting into physical + armor-piercing true strike parts,
     * applying a boss cap, restoring {@code Math.max(savedIframes, 2)}, and guarding re-entrancy.
     */
    static void dealMilestoneDamage(ServerPlayer attacker, LivingEntity target,
                                    float adMult, float minFloor, float armorPierce, float bossCap) {
        if (attacker == null || target == null || !target.isAlive() || target.isInvulnerable()) return;

        float ad = getSafeAd(attacker);
        float total = Math.max(ad * adMult, minFloor);
        if (isBoss(target)) {
            total = Math.min(total, bossCap);
        }
        if (total <= 0.0f) return;

        float pierce = Mth.clamp(armorPierce, 0.0f, 1.0f);
        float physPart = total * (1.0f - pierce);
        float truePart = total * pierce;

        Boolean prev = IN_PROC.get();
        IN_PROC.set(Boolean.TRUE);
        int savedIframes = target.invulnerableTime;
        try {
            target.invulnerableTime = 0;
            if (physPart > 0.05f) {
                target.hurt(attacker.serverLevel().damageSources().playerAttack(attacker), physPart);
            }
            if (truePart > 0.05f && target.isAlive()) {
                DualityDamageTypes.strike(target, attacker, truePart);
            }
        } finally {
            if (target.isAlive()) {
                target.invulnerableTime = Math.max(savedIframes, 2);
            }
            IN_PROC.set(prev);
        }
    }

    private static float getSafeAd(ServerPlayer player) {
        double ad = player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        return (float) Math.max(1.0, Math.min(40.0, ad));
    }

    private static void restoreMana(ServerPlayer player, double amount) {
        if (amount <= 0.0) return;
        PlayerSkillState state = PlayerSkillController.getState(player);
        if (state != null) {
            state.setCurrentMana(state.getCurrentMana() + amount);
            PlayerSkillController.syncToClient(player);
        }
    }

    private static void shaveUltimateCooldown(ServerPlayer player, int ticks) {
        PlayerSkillTreeData data = SkillTreeManager.get(player);
        if (data.getUltimateCooldownTicks() > 0) {
            data.setUltimateCooldownTicks(Math.max(0, data.getUltimateCooldownTicks() - ticks));
            SkillTreeManager.syncToClient(player);
        }
    }

    @Nullable
    private static LivingEntity findTarget(MinecraftServer server, UUID id) {
        for (ServerLevel lvl : server.getAllLevels()) {
            if (lvl.getEntity(id) instanceof LivingEntity le) {
                return le;
            }
        }
        return null;
    }

    private static void emitMilestoneVfx(ServerLevel sl, AnimeBranchId branch, ServerPlayer caster,
                                         double x, double y, double z, double tx, double ty, double tz,
                                         float radius, int durationTicks, float tierIntensity) {
        com.ember.duality.skilltree.skill.AnimeCapstoneVfxPacket.sendNear(sl, x, y, z,
                new com.ember.duality.skilltree.skill.AnimeCapstoneVfxPacket(
                        branch.id(),
                        com.ember.duality.skilltree.skill.AnimeCapstoneVfxPacket.STAGE_MILESTONE,
                        caster.getId(),
                        x, y, z, tx, ty, tz, radius, durationTicks, tierIntensity));
    }

    private static void emitRing(ServerLevel sl, ParticleOptions particle, double x, double y, double z, double r, int count) {
        for (int i = 0; i < count; i++) {
            double a = (i * Math.PI * 2.0) / count;
            sl.sendParticles(particle, x + Math.cos(a) * r, y, z + Math.sin(a) * r, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    private static void emitBolt(ServerLevel sl, ParticleOptions particle, Vec3 from, Vec3 to, int steps) {
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            double jx = (i > 0 && i < steps) ? (sl.getRandom().nextDouble() - 0.5) * 0.18 : 0.0;
            double jy = (i > 0 && i < steps) ? (sl.getRandom().nextDouble() - 0.5) * 0.18 : 0.0;
            double jz = (i > 0 && i < steps) ? (sl.getRandom().nextDouble() - 0.5) * 0.18 : 0.0;
            sl.sendParticles(particle,
                    from.x + (to.x - from.x) * t + jx,
                    from.y + (to.y - from.y) * t + jy,
                    from.z + (to.z - from.z) * t + jz,
                    1, 0.0, 0.0, 0.0, 0.0);
        }
    }
}
