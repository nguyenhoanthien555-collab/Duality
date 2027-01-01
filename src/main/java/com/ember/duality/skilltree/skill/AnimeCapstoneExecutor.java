package com.ember.duality.skilltree.skill;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossAPI;
import com.ember.duality.combat.dash.PhantomDashHandler;
import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import com.ember.duality.element.skill.controller.PlayerSkillState;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.skilltree.AnimeBranchId;
import com.ember.duality.skilltree.S2CAnimeAnimPacket;
import com.ember.duality.skilltree.SkillTreeManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Server-authoritative climax-tick combat executor for all 12 Anime Signature Capstones.
 *
 * <p>Keyed strictly by canonical snake_case {@code branchId} strings. Immediately broadcasts
 * {@link S2CAnimeAnimPacket} at frame 0 so 1P/3P animations synchronize cleanly, then executes
 * gameplay damage, knockback, projectiles, domains, and world VFX at each skill's exact climax
 * tick.</p>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class AnimeCapstoneExecutor {

    // Canonical 12 branch IDs
    public static final String ID_BLACK_FLASH = "black_flash";
    public static final String ID_HEAVENLY_FLASH = "heavenly_flash";
    public static final String ID_HOLLOW_COLLAPSE = "hollow_collapse";
    public static final String ID_GETSUGA_ECLIPSE = "getsuga_eclipse";
    public static final String ID_SENBONZAKURA_BLOOM = "senbonzakura_bloom";
    public static final String ID_RASENSHURIKEN_SPIRAL = "rasenshuriken_spiral";
    public static final String ID_CHIDORI_RAIKIRI = "chidori_raikiri";
    public static final String ID_SOLAR_JUDGMENT = "solar_judgment";
    public static final String ID_CONQUEROR_WRATH = "conqueror_wrath";
    public static final String ID_AZURE_LOTUS_DOMAIN = "azure_lotus_domain";
    public static final String ID_EQUINOX_FURY_LOTUS = "equinox_fury_lotus";
    public static final String ID_SOVEREIGN_ASTRAL_AVATAR = "sovereign_astral_avatar";

    // Fixed UUIDs for transient attribute modifiers (always removed on expiry/death/logout/stop)
    private static final UUID ZONE_120_ATTACK_SPEED_UUID =
            UUID.fromString("c72a4f81-59b2-4e11-9c01-7e3a2104b120");
    private static final UUID SOVEREIGN_KNOCKBACK_UUID =
            UUID.fromString("c72a4f81-59b2-4e11-9c02-7e3a2104b200");

    private static final int ZONE_120_DURATION_TICKS = 220;
    private static final int SOVEREIGN_AVATAR_DURATION_TICKS = 240;
    private static final int HEAVENLY_DELAYED_CUT_TICKS = 6;
    private static final float SOVEREIGN_STORED_DMG_CAP = 96.0f;

    // Full-strength power scale for instant-cast burst Capstones (100% max charge baked in!)
    public static final float INSTANT_BURST_POWER_SCALE = 2.40f;

    // Toggle-V (TOGGLE_DRAIN) constants — steep upkeep, % max mana + time ramp, capped duration
    public static final double TOGGLE_MIN_START_MANA = ManaScalingFormula.TOGGLE_MIN_FLAT_MANA;
    public static final double TOGGLE_INITIAL_MANA = ManaScalingFormula.TOGGLE_INIT_FLAT_MANA;
    public static final int TOGGLE_CANCEL_COOLDOWN_TICKS = 440;
    public static final int TOGGLE_FINALE_MIN_ACTIVE_TICKS = 20;

    public static final int SENBON_MAX_DURATION_TICKS = 140;    // 7s
    public static final int AZURE_MAX_DURATION_TICKS = 160;     // 8s
    public static final int SOVEREIGN_MAX_DURATION_TICKS = 200; // 10s

    public static final double SENBON_PCT_MAX_PER_SEC = 0.14;
    public static final double SENBON_RAMP_PER_SEC = 0.12;
    public static final double AZURE_PCT_MAX_PER_SEC = 0.15;
    public static final double AZURE_RAMP_PER_SEC = 0.10;
    public static final double SOVEREIGN_PCT_MAX_PER_SEC = 0.11;
    public static final double SOVEREIGN_RAMP_PER_SEC = 0.08;

    // ===== Shared Skill Timing & Visual-Sync Contract Constants =====
    public static final int AZURE_SPEAR_IMPACT_DELAY_TICKS = 6;
    public static final int AZURE_SPEAR_VFX_DURATION_TICKS = 18;
    public static final int AZURE_FINALE_IMPACT_DELAY_TICKS = 6;
    public static final int AZURE_FINALE_VFX_DURATION_TICKS = 28;
    public static final double AZURE_FINALE_SKY_DROP_HEIGHT = 18.0;
    public static final int HOLLOW_FLIGHT_TICKS = 38;
    public static final int RASENSHURIKEN_FLIGHT_TICKS = 16;
    public static final int RASENSHURIKEN_VORTEX_TICKS = 48;
    public static final int EQUINOX_FLIGHT_TICKS = 15;
    public static final int EQUINOX_STAGE2_DELAY_TICKS = 8;
    public static final int CONQUEROR_WAVE_PROPAGATION_TICKS = 6;

    // Fast snappy timing for Black Flash instant cast (34 -> 24 ticks duration, 19 -> 13 climax)
    private record SkillTiming(int durationTicks, int climaxTick) {}

    private static final Map<String, SkillTiming> TIMINGS = Map.ofEntries(
            Map.entry(ID_BLACK_FLASH, new SkillTiming(24, 13)),
            Map.entry(ID_HEAVENLY_FLASH, new SkillTiming(22, 10)),
            Map.entry(ID_HOLLOW_COLLAPSE, new SkillTiming(40, 27)),
            Map.entry(ID_GETSUGA_ECLIPSE, new SkillTiming(30, 17)),
            Map.entry(ID_SENBONZAKURA_BLOOM, new SkillTiming(36, 18)),
            Map.entry(ID_RASENSHURIKEN_SPIRAL, new SkillTiming(38, 25)),
            Map.entry(ID_CHIDORI_RAIKIRI, new SkillTiming(32, 19)),
            Map.entry(ID_SOLAR_JUDGMENT, new SkillTiming(34, 15)),
            Map.entry(ID_CONQUEROR_WRATH, new SkillTiming(34, 21)),
            Map.entry(ID_AZURE_LOTUS_DOMAIN, new SkillTiming(34, 18)),
            Map.entry(ID_EQUINOX_FURY_LOTUS, new SkillTiming(38, 24)),
            Map.entry(ID_SOVEREIGN_ASTRAL_AVATAR, new SkillTiming(32, 16))
    );

    // ===== Active Server State =====

    private record PendingCast(UUID playerId, String branchId, ResourceLocation dim, long fireTick,
                               float powerScale, double spentMana, double maxMana) {}

    private static final class ActiveToggleState {
        final UUID playerId;
        final String branchId;
        final ResourceLocation dim;
        final double drainPerTick;
        Vec3 anchorPos;
        int ageTicks;
        int swordIndex;
        int maxDurationTicks;
        double totalManaSpent;
        ActiveToggleState(UUID playerId, String branchId, ResourceLocation dim, double drainPerTick,
                          Vec3 anchorPos, int maxDurationTicks, double initialManaSpent) {
            this.playerId = playerId;
            this.branchId = branchId;
            this.dim = dim;
            this.drainPerTick = drainPerTick;
            this.anchorPos = anchorPos;
            this.maxDurationTicks = maxDurationTicks;
            this.totalManaSpent = initialManaSpent;
        }
    }

    private record PendingAzureSpearImpact(UUID casterId, UUID primaryTargetId, List<UUID> secondaryTargetIds,
                                           ResourceLocation dim, long fireTick,
                                           double dotMult, double bossScale, int dotAmp, int dotDebuffDur,
                                           Vec3 fallbackPos,
                                           double primaryAdMult, double primaryMinFloor,
                                           double secondaryAdMult, double secondaryMinFloor) {}

    private record PendingAzureFinaleImpact(UUID casterId, @Nullable UUID focalTargetId,
                                            ResourceLocation dim, long fireTick,
                                            Vec3 impactPos, double blastRad,
                                            double finaleMult, double bossScale,
                                            int debuffAmp, int debuffDur) {}

    private static final class ActiveConquerorWave {
        final UUID casterId;
        final ResourceLocation dim;
        final Vec3 center;
        final double maxRad;
        final float powerScale;
        final double spentMana;
        final double maxMana;
        int step;
        final Set<Integer> hitIds = new HashSet<>();
        ActiveConquerorWave(UUID casterId, ResourceLocation dim, Vec3 center, double maxRad,
                            float powerScale, double spentMana, double maxMana) {
            this.casterId = casterId;
            this.dim = dim;
            this.center = center;
            this.maxRad = maxRad;
            this.powerScale = powerScale;
            this.spentMana = spentMana;
            this.maxMana = maxMana;
        }
    }

    private record DelayedCut(UUID casterId, UUID victimId, ResourceLocation dim, long fireTick,
                              double adMultiplier, double bossHpFractionCap, float bossCap,
                              float powerScale, double spentMana, double maxMana) {}

    private static final class ZoneState {
        long expireTick;
        ZoneState(long expireTick) {
            this.expireTick = expireTick;
        }
    }

    private static final class SovereignState {
        long expireTick;
        float storedMitigatedDamage;
        long nextWaveTick;
        long nextReflectTick;
        SovereignState(long expireTick) {
            this.expireTick = expireTick;
        }
    }

    private static final class ActiveHollowCollapse {
        final UUID casterId;
        final ResourceLocation dim;
        Vec3 pos;
        final Vec3 dir;
        final double stepPerTick;
        final float powerScale;
        final double spentMana;
        final double maxMana;
        int ticksRemaining;
        int ageTicks;
        int solidBlockHits;
        final Set<Integer> carriedIds = new HashSet<>();
        ActiveHollowCollapse(UUID casterId, ResourceLocation dim, Vec3 start, Vec3 dir, double stepPerTick,
                             float powerScale, double spentMana, double maxMana) {
            this.casterId = casterId;
            this.dim = dim;
            this.pos = start;
            this.dir = dir;
            this.stepPerTick = stepPerTick;
            this.powerScale = powerScale;
            this.spentMana = spentMana;
            this.maxMana = maxMana;
            this.ticksRemaining = HOLLOW_FLIGHT_TICKS;
        }
    }

    private static final class ActiveGetsugaWave {
        final UUID casterId;
        final ResourceLocation dim;
        Vec3 pos;
        final Vec3 dir;
        final double stepPerTick;
        final float powerScale;
        final double spentMana;
        final double maxMana;
        int ticksRemaining;
        final Set<Integer> hitIds = new HashSet<>();
        ActiveGetsugaWave(UUID casterId, ResourceLocation dim, Vec3 start, Vec3 dir,
                          double stepPerTick, int ticks, float powerScale, double spentMana, double maxMana) {
            this.casterId = casterId;
            this.dim = dim;
            this.pos = start;
            this.dir = dir;
            this.stepPerTick = stepPerTick;
            this.powerScale = powerScale;
            this.spentMana = spentMana;
            this.maxMana = maxMana;
            this.ticksRemaining = ticks;
        }
    }

    private static final class ActiveSenbonzakura {
        final UUID casterId;
        final ResourceLocation dim;
        final Vec3 center;
        int ticksRemaining;
        int ageTicks;
        ActiveSenbonzakura(UUID casterId, ResourceLocation dim, Vec3 center) {
            this.casterId = casterId;
            this.dim = dim;
            this.center = center;
            this.ticksRemaining = 90;
        }
    }

    private static final class ActiveRasenshuriken {
        final UUID casterId;
        final ResourceLocation dim;
        Vec3 pos;
        final Vec3 dir;
        final double stepPerTick;
        final float powerScale;
        final double spentMana;
        final double maxMana;
        boolean vortexActive;
        int flightTicksRemaining;
        int vortexTicksRemaining;
        int vortexAge;
        ActiveRasenshuriken(UUID casterId, ResourceLocation dim, Vec3 start, Vec3 dir, double stepPerTick,
                            float powerScale, double spentMana, double maxMana) {
            this.casterId = casterId;
            this.dim = dim;
            this.pos = start;
            this.dir = dir;
            this.stepPerTick = stepPerTick;
            this.powerScale = powerScale;
            this.spentMana = spentMana;
            this.maxMana = maxMana;
            this.flightTicksRemaining = RASENSHURIKEN_FLIGHT_TICKS;
            this.vortexTicksRemaining = RASENSHURIKEN_VORTEX_TICKS;
        }
    }

    private static final class ActiveSolarJudgment {
        final UUID casterId;
        final ResourceLocation dim;
        final float powerScale;
        final double spentMana;
        final double maxMana;
        int pulsesRemaining;
        int tickCooldown;
        final Set<Integer> uniqueHitIds = new HashSet<>();
        ActiveSolarJudgment(UUID casterId, ResourceLocation dim, float powerScale,
                            double spentMana, double maxMana) {
            this.casterId = casterId;
            this.dim = dim;
            this.powerScale = powerScale;
            this.spentMana = spentMana;
            this.maxMana = maxMana;
            this.pulsesRemaining = 5;
            this.tickCooldown = 0;
        }
    }

    private static final class ActiveAzureLotus {
        final UUID casterId;
        final ResourceLocation dim;
        final Vec3 center;
        int ticksRemaining;
        int ageTicks;
        int swordIndex;
        ActiveAzureLotus(UUID casterId, ResourceLocation dim, Vec3 center) {
            this.casterId = casterId;
            this.dim = dim;
            this.center = center;
            this.ticksRemaining = 140;
        }
    }

    private static final class ActiveEquinoxLotus {
        final UUID casterId;
        final ResourceLocation dim;
        Vec3 pos;
        final Vec3 dir;
        final double stepPerTick;
        final float powerScale;
        final double spentMana;
        final double maxMana;
        boolean stage1Detonated;
        int flightTicksRemaining;
        int stage2Countdown;
        ActiveEquinoxLotus(UUID casterId, ResourceLocation dim, Vec3 start, Vec3 dir, double stepPerTick,
                           float powerScale, double spentMana, double maxMana) {
            this.casterId = casterId;
            this.dim = dim;
            this.pos = start;
            this.dir = dir;
            this.stepPerTick = stepPerTick;
            this.powerScale = powerScale;
            this.spentMana = spentMana;
            this.maxMana = maxMana;
            this.flightTicksRemaining = EQUINOX_FLIGHT_TICKS;
            this.stage2Countdown = EQUINOX_STAGE2_DELAY_TICKS;
        }
    }

    private static final Map<UUID, PendingCast> PENDING_CASTS = new ConcurrentHashMap<>();
    private static final Map<UUID, ActiveToggleState> ACTIVE_TOGGLES = new ConcurrentHashMap<>();
    private static final Map<UUID, ZoneState> ZONE_120_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, SovereignState> SOVEREIGN_STATES = new ConcurrentHashMap<>();
    private static final List<DelayedCut> DELAYED_CUTS = new CopyOnWriteArrayList<>();
    private static final List<PendingAzureSpearImpact> PENDING_AZURE_SPEARS = new CopyOnWriteArrayList<>();
    private static final List<PendingAzureFinaleImpact> PENDING_AZURE_FINALES = new CopyOnWriteArrayList<>();
    private static final List<ActiveConquerorWave> CONQUEROR_WAVES = new CopyOnWriteArrayList<>();
    private static final List<ActiveHollowCollapse> HOLLOW_COLLAPSES = new CopyOnWriteArrayList<>();
    private static final List<ActiveGetsugaWave> GETSUGA_WAVES = new CopyOnWriteArrayList<>();
    private static final List<ActiveSenbonzakura> SENBONZAKURAS = new CopyOnWriteArrayList<>();
    private static final List<ActiveRasenshuriken> RASENSHURIKENS = new CopyOnWriteArrayList<>();
    private static final List<ActiveSolarJudgment> SOLAR_JUDGMENTS = new CopyOnWriteArrayList<>();
    private static final List<ActiveAzureLotus> AZURE_LOTUSES = new CopyOnWriteArrayList<>();
    private static final List<ActiveEquinoxLotus> EQUINOX_LOTUSES = new CopyOnWriteArrayList<>();

    private static final ThreadLocal<Boolean> IN_CAPSTONE_DAMAGE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private AnimeCapstoneExecutor() {}

    // Compatibility stubs after removing Hold-V charge mechanic
    public static float computeHoldPowerScale(double manaSpent) {
        return INSTANT_BURST_POWER_SCALE;
    }

    public static double computeHoldDrainPerTick(double maxMana) {
        return 0.0;
    }

    private static double chargeT(float powerScale) {
        return Mth.clamp((powerScale - 1.0f) / 1.4f, 0.0f, 1.0f);
    }

    private static double lerpD(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static float lerpF(float a, float b, double t) {
        return (float) (a + (b - a) * t);
    }

    private static double instantDamageScale(double spentMana, double maxMana) {
        return ManaScalingFormula.computeInstantPowerMult(spentMana, maxMana)
                / ManaScalingFormula.INSTANT_REFERENCE_FULL_MULT;
    }

    private static double instantBossScale(double spentMana, double maxMana) {
        double r = ManaScalingFormula.computeInstantRatio(spentMana, maxMana);
        double cap = ManaScalingFormula.capScale(maxMana);
        return (0.65 + 0.35 * r) * (0.75 + 0.25 * cap);
    }

    private static float instantPierce(double basePierce, double spentMana, double maxMana) {
        return (float) ManaScalingFormula.computeInstantArmorPierce(basePierce, spentMana, maxMana);
    }

    private static int instantDebuffTier(double spentMana, double maxMana) {
        return ManaScalingFormula.computeInstantDebuffTier(spentMana, maxMana);
    }

    private static int instantDebuffDur(int baseTicks, double spentMana, double maxMana) {
        return ManaScalingFormula.computeInstantDebuffDuration(baseTicks, spentMana, maxMana);
    }

    private static double dotBossScale(double currentMana, double maxMana) {
        double r = ManaScalingFormula.computeDotRatio(currentMana, maxMana);
        double cap = ManaScalingFormula.dotCapScale(maxMana);
        return (0.60 + 0.40 * r) * (0.75 + 0.25 * cap);
    }

    /**
     * Computes a fair finale damage multiplier for {@code TOGGLE_DRAIN} Capstones so natural
     * expiry at 0 mana scales with total channeled mana rather than dropping to the low-mana floor.
     */
    private static double computeToggleFinaleMult(double liveCur, double totalSpent, double liveMax) {
        double dotMult = ManaScalingFormula.computeDotPowerMult(liveCur, liveMax);
        double spentMult = ManaScalingFormula.computeInstantPowerMult(totalSpent, liveMax)
                / ManaScalingFormula.INSTANT_REFERENCE_FULL_MULT;
        return Math.max(dotMult, spentMult);
    }

    private static double computeToggleFinaleBossScale(double liveCur, double totalSpent, double liveMax) {
        return Math.max(dotBossScale(liveCur, liveMax), instantBossScale(totalSpent, liveMax));
    }

    // ===== EXACT SHARED PUBLIC API =====

    /**
     * Compatibility no-op: Hold-V charge-to-drain has been removed in favor of instant casts.
     */
    public static boolean startHoldCharge(@Nullable ServerPlayer player, @Nullable String branchId) {
        return scheduleCast(player, branchId);
    }

    /**
     * Compatibility no-op: Hold-V charge-to-drain has been removed.
     */
    public static boolean releaseHoldCharge(@Nullable ServerPlayer player) {
        return false;
    }

    /**
     * Toggles one of the 3 {@code TOGGLE_DRAIN} continuous Capstones on or immediately off.
     */
    public static boolean toggleContinuousSkill(@Nullable ServerPlayer player, @Nullable String branchId) {
        if (player == null || branchId == null) {
            return false;
        }
        UUID id = player.getUUID();
        if (ACTIVE_TOGGLES.containsKey(id)) {
            deactivateToggle(player, true, false);
            return true;
        }

        if (!player.isAlive() || player.isSpectator() || ReactionStateManager.isFrozen(player)) {
            return false;
        }
        if (PENDING_CASTS.containsKey(id)) {
            return false;
        }
        AnimeBranchId branch = AnimeBranchId.byId(branchId);
        SkillTiming timing = TIMINGS.get(branchId);
        if (branch == null || timing == null || branch.castMode() != AnimeBranchId.CastMode.TOGGLE_DRAIN) {
            return false;
        }
        if (SkillTreeManager.get(player).getUltimateCooldownTicks() > 0) {
            return false;
        }
        PlayerSkillState skillState = PlayerSkillController.getState(player);
        if (skillState == null) {
            return false;
        }
        double liveMax = skillState.getMaxMana();
        double minStart = ManaScalingFormula.toggleMinStartMana(liveMax);
        if (skillState.getCurrentMana() < minStart) {
            return false;
        }
        double initBurn = Math.min(skillState.getCurrentMana(), ManaScalingFormula.toggleInitialMana(liveMax));
        skillState.setCurrentMana(Math.max(0.0, skillState.getCurrentMana() - initBurn));
        PlayerSkillController.syncToClient(player);

        ServerLevel level = player.serverLevel();
        double baseDrain = branch.drainManaPerSec();
        double drainPerTick = ManaScalingFormula.computeToggleDrainPerTick(
                baseDrain, togglePctMaxPerSec(branchId), toggleRampPerSec(branchId), liveMax, 0);
        int maxDur = toggleMaxDurationTicks(branchId);
        Vec3 anchor = ID_SENBONZAKURA_BLOOM.equals(branchId)
                ? player.position().add(horizontalLook(player).scale(2.0))
                : player.position();
        ACTIVE_TOGGLES.put(id, new ActiveToggleState(
                id, branchId, level.dimension().location(), drainPerTick, anchor, maxDur, initBurn));

        S2CAnimeAnimPacket.sendToTrackingAndSelf(player, branchId,
                timing.durationTicks(), timing.climaxTick(), S2CAnimeAnimPacket.MODE_NORMAL, 1.0f);

        switch (branchId) {
            case ID_SENBONZAKURA_BLOOM -> AnimeCapstoneVfxPacket.sendNear(level, anchor.x, anchor.y, anchor.z,
                    new AnimeCapstoneVfxPacket(ID_SENBONZAKURA_BLOOM, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                            anchor.x, anchor.y, anchor.z, anchor.x, anchor.y, anchor.z,
                            9.5f, 40, 1.35f));
            case ID_AZURE_LOTUS_DOMAIN -> AnimeCapstoneVfxPacket.sendNear(level, anchor.x, anchor.y, anchor.z,
                    new AnimeCapstoneVfxPacket(ID_AZURE_LOTUS_DOMAIN, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                            anchor.x, anchor.y, anchor.z, anchor.x, anchor.y, anchor.z,
                            11.0f, 45, 1.30f));
            case ID_SOVEREIGN_ASTRAL_AVATAR -> {
                SOVEREIGN_STATES.put(id, new SovereignState(Long.MAX_VALUE));
                AttributeInstance kbAttr = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
                if (kbAttr != null) {
                    kbAttr.removeModifier(SOVEREIGN_KNOCKBACK_UUID);
                    kbAttr.addTransientModifier(new AttributeModifier(
                            SOVEREIGN_KNOCKBACK_UUID, "duality_sovereign_kb_immune", 1.0,
                            AttributeModifier.Operation.ADDITION));
                }
                AnimeCapstoneVfxPacket.sendNear(level, player.getX(), player.getY(), player.getZ(),
                        new AnimeCapstoneVfxPacket(ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                                player.getX(), player.getY(), player.getZ(),
                                player.getX(), player.getY(), player.getZ(),
                                5.5f, 20, 1.15f));
                triggerSovereignActivationPulse(player, 5.5);
                AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                        ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_AURA_SYNC, player.getId(),
                        player.getX(), player.getY(), player.getZ(),
                        player.getX(), player.getY(), player.getZ(),
                        1.25f, 200, 1.15f));
            }
            default -> {}
        }

        SkillTreeManager.syncToClient(player);
        return true;
    }

    private static double togglePctMaxPerSec(String branchId) {
        return switch (branchId) {
            case ID_SENBONZAKURA_BLOOM -> SENBON_PCT_MAX_PER_SEC;
            case ID_AZURE_LOTUS_DOMAIN -> AZURE_PCT_MAX_PER_SEC;
            case ID_SOVEREIGN_ASTRAL_AVATAR -> SOVEREIGN_PCT_MAX_PER_SEC;
            default -> 0.12;
        };
    }

    private static double toggleRampPerSec(String branchId) {
        return switch (branchId) {
            case ID_SENBONZAKURA_BLOOM -> SENBON_RAMP_PER_SEC;
            case ID_AZURE_LOTUS_DOMAIN -> AZURE_RAMP_PER_SEC;
            case ID_SOVEREIGN_ASTRAL_AVATAR -> SOVEREIGN_RAMP_PER_SEC;
            default -> 0.10;
        };
    }

    private static int toggleMaxDurationTicks(String branchId) {
        return switch (branchId) {
            case ID_SENBONZAKURA_BLOOM -> SENBON_MAX_DURATION_TICKS;
            case ID_AZURE_LOTUS_DOMAIN -> AZURE_MAX_DURATION_TICKS;
            case ID_SOVEREIGN_ASTRAL_AVATAR -> SOVEREIGN_MAX_DURATION_TICKS;
            default -> 160;
        };
    }

    private static void deactivateToggle(ServerPlayer player, boolean triggerFinaleAndCooldown, boolean naturalExpiry) {
        UUID id = player.getUUID();
        ActiveToggleState toggle = ACTIVE_TOGGLES.remove(id);
        if (toggle == null) {
            return;
        }
        ServerLevel level = player.serverLevel();
        boolean canFireFinale = triggerFinaleAndCooldown
                && (naturalExpiry || toggle.ageTicks >= TOGGLE_FINALE_MIN_ACTIVE_TICKS);

        if (ID_SOVEREIGN_ASTRAL_AVATAR.equals(toggle.branchId)) {
            SovereignState sov = SOVEREIGN_STATES.remove(id);
            clearSovereignModifier(player);
            if (player.connection != null) {
                AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                        ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_AURA_SYNC, player.getId(),
                        player.getX(), player.getY(), player.getZ(),
                        player.getX(), player.getY(), player.getZ(),
                        1.0f, 1, 0.0f));
            }
            if (canFireFinale && player.isAlive() && !player.isSpectator()) {
                float stored = sov != null ? sov.storedMitigatedDamage : 0.0f;
                unleashSovereignExpiryBurst(player, stored, toggle.totalManaSpent);
            }
        } else if (canFireFinale && player.isAlive() && !player.isSpectator()
                && level.dimension().location().equals(toggle.dim)) {
            PlayerSkillState skillState = PlayerSkillController.getState(player);
            double liveCur = skillState != null ? skillState.getCurrentMana() : 0.0;
            double liveMax = skillState != null ? skillState.getMaxMana() : ManaScalingFormula.BASE_MANA_ANCHOR;
            double finaleMult = computeToggleFinaleMult(liveCur, toggle.totalManaSpent, liveMax);
            double fBossScale = computeToggleFinaleBossScale(liveCur, toggle.totalManaSpent, liveMax);
            int finaleAmp = Math.max(
                    ManaScalingFormula.computeDotDebuffAmplifier(liveCur, liveMax),
                    ManaScalingFormula.computeDotDebuffAmplifier(toggle.totalManaSpent, liveMax));
            int finaleDur = finaleAmp > 0 ? 90 : 60;
            if (ID_SENBONZAKURA_BLOOM.equals(toggle.branchId)) {
                Vec3 center = toggle.anchorPos;
                double rad = 8.5;
                AABB box = new AABB(center, center).inflate(rad, 5.5, rad);
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                        e -> isValidTarget(player, e) && horizontalDistSq(e.position(), center) <= rad * rad)) {
                    dealCapstoneDamageWithFloor(player, target, 2.2 * finaleMult, 22.0 * finaleMult, 0.42f, false, true,
                            14.0 * fBossScale, 0.08, (float) (65.0 * fBossScale));
                    target.addEffect(new MobEffectInstance(MobEffects.WITHER, finaleDur, finaleAmp));
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, finaleDur, finaleAmp));
                    Vec3 out = new Vec3(target.getX() - center.x, 0.0, target.getZ() - center.z);
                    double len = Math.max(0.25, out.length());
                    double kb = isBoss(target) ? 0.36 : 1.05;
                    target.push(out.x / len * kb, 0.30, out.z / len * kb);
                    target.hurtMarked = true;
                }
                AnimeCapstoneVfxPacket.sendNear(level, center.x, center.y, center.z,
                        new AnimeCapstoneVfxPacket(ID_SENBONZAKURA_BLOOM, AnimeCapstoneVfxPacket.STAGE_FINALE, player.getId(),
                                center.x, center.y, center.z, center.x, center.y, center.z,
                                8.5f, 20, 1.35f));
            } else if (ID_AZURE_LOTUS_DOMAIN.equals(toggle.branchId)) {
                scheduleAzureLotusFinale(player, toggle.anchorPos, 11.5, 8.5,
                        finaleMult, fBossScale, finaleAmp, finaleDur, 1.45f);
            }
        }

        if (triggerFinaleAndCooldown) {
            AnimeBranchId branch = AnimeBranchId.byId(toggle.branchId);
            int cd = branch != null ? branch.cooldownTicks() : TOGGLE_CANCEL_COOLDOWN_TICKS;
            SkillTreeManager.applyCapstoneCooldown(player, cd);
        } else if (player.connection != null) {
            SkillTreeManager.syncToClient(player);
        }
    }

    /**
     * Schedules a Capstone Ultimate cast for {@code player} using representative full-mana scaling.
     * Kept for backward compatibility with callers such as debug commands.
     */
    public static boolean scheduleCast(@Nullable ServerPlayer player, @Nullable String branchId) {
        if (player == null || branchId == null) {
            return false;
        }
        PlayerSkillState state = PlayerSkillController.getState(player);
        double maxMana = state != null ? state.getMaxMana() : ManaScalingFormula.BASE_MANA_ANCHOR;
        double spentMana = maxMana * ManaScalingFormula.instantDrainRatio(branchId);
        return scheduleCast(player, branchId, spentMana, maxMana);
    }

    /**
     * Schedules a Capstone Ultimate cast for {@code player} with explicit burned mana and max mana
     * captured at cast time for {@link ManaScalingFormula} scaling.
     *
     * <p>Immediately broadcasts {@link S2CAnimeAnimPacket} to tracking players and self so the
     * 1P+3P animation begins on frame 0, while deferring combat damage, knockback, projectiles,
     * domains, and climax world VFX until the branch's exact climax tick.</p>
     */
    public static boolean scheduleCast(@Nullable ServerPlayer player, @Nullable String branchId,
                                       double spentMana, double maxMana) {
        if (player == null || branchId == null || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (ReactionStateManager.isFrozen(player)) {
            return false;
        }
        SkillTiming timing = TIMINGS.get(branchId);
        if (timing == null) {
            return false;
        }
        if (PENDING_CASTS.containsKey(player.getUUID())) {
            return false;
        }

        double safeMax = Double.isFinite(maxMana) ? Math.max(1.0, maxMana) : ManaScalingFormula.BASE_MANA_ANCHOR;
        double safeSpent = Double.isFinite(spentMana) ? Math.max(0.0, spentMana) : safeMax;
        double manaRatio = ManaScalingFormula.computeInstantRatio(safeSpent, safeMax);

        ServerLevel level = player.serverLevel();
        long now = level.getServer().overworld().getGameTime();
        long fireTick = now + timing.climaxTick();
        float powerScale = (float) (1.0 + 1.40 * manaRatio);

        PENDING_CASTS.put(player.getUUID(), new PendingCast(
                player.getUUID(), branchId, level.dimension().location(), fireTick, powerScale, safeSpent, safeMax));

        // Immediately synchronize 1P+3P animation from frame 0
        ModNetwork.CHANNEL.send(
                PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new S2CAnimeAnimPacket(player.getId(), branchId, timing.durationTicks(), timing.climaxTick(),
                        S2CAnimeAnimPacket.MODE_NORMAL, powerScale));

        // Subtle windup telegraph aura + SFX at cast start
        AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                branchId, AnimeCapstoneVfxPacket.STAGE_WINDUP, player.getId(),
                player.getX(), player.getY(), player.getZ(),
                player.getX(), player.getY(), player.getZ(),
                1.6f, Math.max(4, timing.climaxTick()), powerScale));
        return true;
    }

    /**
     * Hook invoked when a Heavenly Flash Capstone player dashes through an enemy with {@code Left Alt}.
     * Schedules a crisp Delayed Flash Cut after 6 ticks (0.30s) dealing piercing damage + violet X-cut VFX.
     */
    public static void triggerHeavenlyDelayedCut(@Nullable ServerPlayer player, @Nullable LivingEntity victim) {
        if (player == null || victim == null || !player.isAlive() || !victim.isAlive()) {
            return;
        }
        if (!isValidTarget(player, victim)) {
            return;
        }
        if (DELAYED_CUTS.size() >= 128) {
            return;
        }
        PlayerSkillState state = PlayerSkillController.getState(player);
        double maxMana = state != null ? state.getMaxMana() : ManaScalingFormula.BASE_MANA_ANCHOR;
        double curMana = state != null ? state.getCurrentMana() : maxMana;
        double refSpent = Math.max(ManaScalingFormula.instantMinRequired(maxMana), curMana);
        ServerLevel level = player.serverLevel();
        long fireTick = level.getServer().overworld().getGameTime() + HEAVENLY_DELAYED_CUT_TICKS;
        DELAYED_CUTS.add(new DelayedCut(
                player.getUUID(), victim.getUUID(), level.dimension().location(), fireTick,
                1.15, 0.045, 24.0f, 1.0f, refSpent, maxMana));
    }

    public static boolean isZone120Active(@Nullable UUID playerId) {
        return playerId != null && ZONE_120_STATES.containsKey(playerId);
    }

    public static boolean isSovereignAvatarActive(@Nullable UUID playerId) {
        return playerId != null && SOVEREIGN_STATES.containsKey(playerId);
    }

    public static boolean isCastingCapstone(@Nullable UUID playerId) {
        return playerId != null && PENDING_CASTS.containsKey(playerId);
    }

    public static boolean isToggleActive(@Nullable UUID playerId) {
        return playerId != null && ACTIVE_TOGGLES.containsKey(playerId);
    }

    public static boolean isHoldingCharge(@Nullable UUID playerId) {
        return false;
    }

    public static float getChargingPowerScale(@Nullable UUID playerId) {
        return 0.0f;
    }

    // ===== SERVER TICK SCHEDULER =====

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();

        tickActiveToggles(server, now);
        tickPendingCasts(server, now);
        tickDelayedCuts(server, now);
        tickPendingAzureSpears(server, now);
        tickPendingAzureFinales(server, now);
        tickConquerorWaves(server);
        tickHollowCollapses(server);
        tickGetsugaWaves(server);
        tickSenbonzakuras(server);
        tickRasenshurikens(server);
        tickSolarJudgments(server);
        tickAzureLotuses(server, now);
        tickEquinoxLotuses(server);
        tickBuffExpiries(server, now);
    }

    private static void tickActiveToggles(MinecraftServer server, long now) {
        if (ACTIVE_TOGGLES.isEmpty()) return;
        List<ServerPlayer> toAutoCancel = null;
        Iterator<Map.Entry<UUID, ActiveToggleState>> it = ACTIVE_TOGGLES.entrySet().iterator();
        while (it.hasNext()) {
            ActiveToggleState toggle = it.next().getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(toggle.playerId);
            if (player == null || !player.isAlive() || player.isSpectator()
                    || !player.level().dimension().location().equals(toggle.dim)) {
                it.remove();
                if (player != null) {
                    if (ID_SOVEREIGN_ASTRAL_AVATAR.equals(toggle.branchId)) {
                        SOVEREIGN_STATES.remove(toggle.playerId);
                        clearSovereignModifier(player);
                        if (player.connection != null) {
                            AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                                    ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_AURA_SYNC, player.getId(),
                                    player.getX(), player.getY(), player.getZ(),
                                    player.getX(), player.getY(), player.getZ(),
                                    1.0f, 1, 0.0f));
                        }
                    }
                    if (player.connection != null) {
                        SkillTreeManager.syncToClient(player);
                    }
                }
                continue;
            }

            PlayerSkillState skillState = PlayerSkillController.getState(player);
            double liveMaxMana = skillState.getMaxMana();
            AnimeBranchId activeBranch = AnimeBranchId.byId(toggle.branchId);
            double baseDrain = activeBranch != null ? activeBranch.drainManaPerSec() : 24.0;
            double tickDrain = ManaScalingFormula.computeToggleDrainPerTick(
                    baseDrain, togglePctMaxPerSec(toggle.branchId), toggleRampPerSec(toggle.branchId),
                    liveMaxMana, toggle.ageTicks);
            double curBefore = skillState.getCurrentMana();
            double nextMana = curBefore - tickDrain;
            if (nextMana <= 0.0 || toggle.ageTicks >= toggle.maxDurationTicks) {
                toggle.totalManaSpent += Math.max(0.0, Math.min(curBefore, tickDrain));
                skillState.setCurrentMana(Math.max(0.0, nextMana));
                PlayerSkillController.syncToClient(player);
                if (toAutoCancel == null) toAutoCancel = new ArrayList<>(2);
                toAutoCancel.add(player);
                continue;
            }

            toggle.totalManaSpent += tickDrain;
            skillState.setCurrentMana(nextMana);
            toggle.ageTicks++;
            if (toggle.ageTicks % 5 == 0) {
                PlayerSkillController.syncToClient(player);
            }

            ServerLevel level = player.serverLevel();
            double dotMult = ManaScalingFormula.computeDotPowerMult(nextMana, liveMaxMana);
            double dotRatio = ManaScalingFormula.computeDotRatio(nextMana, liveMaxMana);
            int dotAmp = ManaScalingFormula.computeDotDebuffAmplifier(nextMana, liveMaxMana);
            double dBossScale = dotBossScale(nextMana, liveMaxMana);
            int dotDebuffDur = dotAmp > 0 ? 50 : 30;
            boolean lowManaVfx = dotRatio < 0.30;
            switch (toggle.branchId) {
                case ID_SENBONZAKURA_BLOOM -> {
                    // Gently track caster so the petal storm surrounds them while moving
                    toggle.anchorPos = player.position();
                    if (toggle.ageTicks % 2 == 0) {
                        level.sendParticles(ParticleTypes.CHERRY_LEAVES,
                                toggle.anchorPos.x, toggle.anchorPos.y + 1.8, toggle.anchorPos.z,
                                lowManaVfx ? 9 : 18, 3.8, 1.6, 3.8, 0.24);
                        level.sendParticles(DUST_PINK,
                                toggle.anchorPos.x, toggle.anchorPos.y + 1.4, toggle.anchorPos.z,
                                lowManaVfx ? 3 : 6, 3.4, 1.2, 3.4, 0.12);
                        level.sendParticles(ParticleTypes.CLOUD,
                                toggle.anchorPos.x, toggle.anchorPos.y + 0.5, toggle.anchorPos.z,
                                lowManaVfx ? 1 : 2, 3.2, 0.4, 3.2, 0.14);
                    }
                    if (toggle.ageTicks % 10 == 1) {
                        double rad = 8.0;
                        AABB box = new AABB(toggle.anchorPos, toggle.anchorPos).inflate(rad, 5.0, rad);
                        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                                e -> isValidTarget(player, e) && horizontalDistSq(e.position(), toggle.anchorPos) <= rad * rad)) {
                            dealCapstoneDamageWithFloor(player, target, 0.65 * dotMult, 7.5 * dotMult, 0.35f, false, true,
                                    3.8 * dBossScale, 0.015, (float) (14.0 * dBossScale));
                            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dotDebuffDur, dotAmp));
                            target.addEffect(new MobEffectInstance(MobEffects.WITHER, dotDebuffDur + 10, dotAmp));
                            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, dotDebuffDur + 10, dotAmp));
                        }
                    }
                    if (toggle.ageTicks % 16 == 1) {
                        AnimeCapstoneVfxPacket.sendNear(level, toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                new AnimeCapstoneVfxPacket(ID_SENBONZAKURA_BLOOM, AnimeCapstoneVfxPacket.STAGE_TICK, player.getId(),
                                        toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                        toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                        9.5f, 18, lowManaVfx ? 0.90f : 1.35f));
                    }
                    if (toggle.ageTicks % 30 == 0) {
                        AnimeCapstoneVfxPacket.sendNear(level, toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                new AnimeCapstoneVfxPacket(ID_SENBONZAKURA_BLOOM, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                                        toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                        toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                        9.5f, 36, lowManaVfx ? 0.90f : 1.35f));
                    }
                }
                case ID_AZURE_LOTUS_DOMAIN -> {
                    double rad = 11.0;
                    AABB box = new AABB(toggle.anchorPos, toggle.anchorPos).inflate(rad, 6.5, rad);
                    List<LivingEntity> inside = level.getEntitiesOfClass(LivingEntity.class, box,
                            e -> isValidTarget(player, e) && horizontalDistSq(e.position(), toggle.anchorPos) <= rad * rad);
                    if (toggle.ageTicks % 10 == 1) {
                        for (LivingEntity target : inside) {
                            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dotDebuffDur, dotAmp));
                            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, dotDebuffDur + 5, dotAmp));
                        }
                    }
                    // 20-tick cadence launching a dramatic 3-spear flying volley; damage fires at exact impact tick (+6t)!
                    if (toggle.ageTicks % 20 == 6 && !inside.isEmpty()) {
                        LivingEntity priorityTarget = pickStrongestTarget(inside, toggle.anchorPos);
                        if (priorityTarget != null) {
                            List<UUID> secondaryIds = new ArrayList<>(2);
                            for (LivingEntity other : inside) {
                                if (other == priorityTarget || secondaryIds.size() >= 2) continue;
                                secondaryIds.add(other.getUUID());
                            }
                            float ang = (toggle.swordIndex++ % 12) * (Mth.TWO_PI / 12.0f);
                            double sx = toggle.anchorPos.x + Mth.cos(ang) * (rad * 0.88);
                            double sy = toggle.anchorPos.y + 3.2;
                            double sz = toggle.anchorPos.z + Mth.sin(ang) * (rad * 0.88);
                            double targetHitY = priorityTarget.getY() + priorityTarget.getBbHeight() * 0.55;
                            AnimeCapstoneVfxPacket.sendNear(level, priorityTarget.getX(), targetHitY, priorityTarget.getZ(),
                                    new AnimeCapstoneVfxPacket(ID_AZURE_LOTUS_DOMAIN, AnimeCapstoneVfxPacket.STAGE_TICK, player.getId(),
                                            sx, sy, sz,
                                            priorityTarget.getX(), targetHitY, priorityTarget.getZ(),
                                            (float) rad, AZURE_SPEAR_VFX_DURATION_TICKS, lowManaVfx ? 0.90f : 1.30f));
                            if (PENDING_AZURE_SPEARS.size() < 128) {
                                PENDING_AZURE_SPEARS.add(new PendingAzureSpearImpact(
                                        player.getUUID(), priorityTarget.getUUID(), secondaryIds,
                                        level.dimension().location(), now + AZURE_SPEAR_IMPACT_DELAY_TICKS,
                                        dotMult, dBossScale, dotAmp, dotDebuffDur,
                                        new Vec3(priorityTarget.getX(), targetHitY, priorityTarget.getZ()),
                                        1.45, 14.0, 0.95, 9.5));
                            }
                        }
                    }
                    if (toggle.ageTicks % 32 == 0) {
                        AnimeCapstoneVfxPacket.sendNear(level, toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                new AnimeCapstoneVfxPacket(ID_AZURE_LOTUS_DOMAIN, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                                        toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                        toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                        11.0f, 40, lowManaVfx ? 0.90f : 1.30f));
                    }
                }
                case ID_SOVEREIGN_ASTRAL_AVATAR -> {
                    if (toggle.ageTicks % 120 == 0) {
                        AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                                ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_AURA_SYNC, player.getId(),
                                player.getX(), player.getY(), player.getZ(),
                                player.getX(), player.getY(), player.getZ(),
                                1.25f, 160, lowManaVfx ? 0.85f : 1.15f));
                    }
                }
                default -> {}
            }
        }

        if (toAutoCancel != null) {
            for (ServerPlayer player : toAutoCancel) {
                deactivateToggle(player, true, true);
            }
        }
    }

    private static void tickPendingCasts(MinecraftServer server, long now) {
        if (PENDING_CASTS.isEmpty()) return;
        List<PendingCast> ready = null;
        Iterator<Map.Entry<UUID, PendingCast>> it = PENDING_CASTS.entrySet().iterator();
        while (it.hasNext()) {
            PendingCast cast = it.next().getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(cast.playerId());
            if (player == null || !player.isAlive() || player.isSpectator()
                    || !player.level().dimension().location().equals(cast.dim())) {
                it.remove();
                continue;
            }
            if (now >= cast.fireTick()) {
                it.remove();
                if (ready == null) ready = new ArrayList<>(4);
                ready.add(cast);
            }
        }
        if (ready == null) return;
        for (PendingCast cast : ready) {
            ServerPlayer player = server.getPlayerList().getPlayer(cast.playerId());
            if (player != null && player.isAlive() && !player.isSpectator()
                    && !ReactionStateManager.isFrozen(player)
                    && player.level().dimension().location().equals(cast.dim())) {
                executeClimax(player, cast.branchId(), now, cast.powerScale(), cast.spentMana(), cast.maxMana());
            }
        }
    }

    private static void tickDelayedCuts(MinecraftServer server, long now) {
        if (DELAYED_CUTS.isEmpty()) return;
        List<DelayedCut> ready = null;
        for (DelayedCut cut : DELAYED_CUTS) {
            if (now >= cut.fireTick()) {
                DELAYED_CUTS.remove(cut);
                if (ready == null) ready = new ArrayList<>(4);
                ready.add(cut);
            }
        }
        if (ready == null) return;
        for (DelayedCut cut : ready) {
            ServerPlayer caster = server.getPlayerList().getPlayer(cut.casterId());
            if (caster == null || !caster.isAlive()) continue;
            ServerLevel level = caster.serverLevel();
            if (!level.dimension().location().equals(cut.dim())) continue;
            var entity = level.getEntity(cut.victimId());
            if (!(entity instanceof LivingEntity victim) || !isValidTarget(caster, victim)) continue;

            double dmgScale = instantDamageScale(cut.spentMana(), cut.maxMana());
            double bScale = instantBossScale(cut.spentMana(), cut.maxMana());
            float pierce = instantPierce(0.32, cut.spentMana(), cut.maxMana());
            dealCapstoneDamage(caster, victim, cut.adMultiplier() * dmgScale, pierce, true, true,
                    8.0 * bScale, cut.bossHpFractionCap(), (float) (cut.bossCap() * bScale));
            AnimeCapstoneVfxPacket.sendNear(level, victim.getX(), victim.getY() + victim.getBbHeight() * 0.55, victim.getZ(),
                    new AnimeCapstoneVfxPacket(ID_HEAVENLY_FLASH, AnimeCapstoneVfxPacket.STAGE_FINALE, caster.getId(),
                            victim.getX(), victim.getY() + victim.getBbHeight() * 0.55, victim.getZ(),
                            victim.getX(), victim.getY() + victim.getBbHeight() * 0.55, victim.getZ(),
                            1.8f * cut.powerScale(), 10, cut.powerScale()));
        }
    }

    // ===== CLIMAX DISPATCH FOR ALL 12 CAPSTONES =====

    private static void executeClimax(ServerPlayer player, String branchId, long now,
                                      float powerScale, double spentMana, double maxMana) {
        switch (branchId) {
            case ID_BLACK_FLASH -> executeBlackFlash(player, now, powerScale, spentMana, maxMana);
            case ID_HEAVENLY_FLASH -> executeHeavenlyFlash(player, now, powerScale, spentMana, maxMana);
            case ID_HOLLOW_COLLAPSE -> executeHollowCollapse(player, powerScale, spentMana, maxMana);
            case ID_GETSUGA_ECLIPSE -> executeGetsugaEclipse(player, powerScale, spentMana, maxMana);
            case ID_SENBONZAKURA_BLOOM -> executeSenbonzakuraBloom(player);
            case ID_RASENSHURIKEN_SPIRAL -> executeRasenshurikenSpiral(player, powerScale, spentMana, maxMana);
            case ID_CHIDORI_RAIKIRI -> executeChidoriRaikiri(player, powerScale, spentMana, maxMana);
            case ID_SOLAR_JUDGMENT -> executeSolarJudgment(player, powerScale, spentMana, maxMana);
            case ID_CONQUEROR_WRATH -> executeConquerorWrath(player, powerScale, spentMana, maxMana);
            case ID_AZURE_LOTUS_DOMAIN -> executeAzureLotusDomain(player);
            case ID_EQUINOX_FURY_LOTUS -> executeEquinoxFuryLotus(player, powerScale, spentMana, maxMana);
            case ID_SOVEREIGN_ASTRAL_AVATAR -> executeSovereignAstralAvatar(player, now);
            default -> {}
        }
    }

    // Environmental debris / atmospheric particle palettes
    private static final DustParticleOptions DUST_CRIMSON = new DustParticleOptions(new Vector3f(0.95f, 0.08f, 0.22f), 1.45f);
    private static final DustParticleOptions DUST_OBSIDIAN = new DustParticleOptions(new Vector3f(0.05f, 0.02f, 0.07f), 1.65f);
    private static final DustParticleOptions DUST_VIOLET = new DustParticleOptions(new Vector3f(0.68f, 0.16f, 1.00f), 1.80f);
    private static final DustParticleOptions DUST_CYAN = new DustParticleOptions(new Vector3f(0.32f, 0.94f, 1.00f), 1.45f);
    private static final DustParticleOptions DUST_PINK = new DustParticleOptions(new Vector3f(1.00f, 0.58f, 0.80f), 1.15f);

    private static void spawnGroundDebris(ServerLevel level, double x, double y, double z, int count, double spread, double speed) {
        BlockPos below = BlockPos.containing(x, y - 0.35, z);
        BlockState state = level.isLoaded(below) ? level.getBlockState(below) : Blocks.DIRT.defaultBlockState();
        if (state.isAir()) {
            below = below.below();
            state = level.isLoaded(below) ? level.getBlockState(below) : Blocks.DIRT.defaultBlockState();
        }
        if (state.isAir()) return;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                x, below.getY() + 1.05, z, count, spread, 0.25, spread, speed);
    }

    // 1. BLACK FLASH (Yuji) — Fast, brutal, bone-cracking 2.5-power spatial impact
    private static void executeBlackFlash(ServerPlayer player, long now, float powerScale,
                                          double spentMana, double maxMana) {
        ServerLevel level = player.serverLevel();
        Vec3 origin = player.position();
        Vec3 hDir = horizontalLook(player);
        Vec3 end = moveCollisionSafe(player, hDir.x, hDir.z, 2.8);

        boolean empowered = PhantomDashHandler.consumePerfectFlashWindow(player.getUUID())
                || isZone120Active(player.getUUID());
        double dmgScale = instantDamageScale(spentMana, maxMana);
        double bScale = instantBossScale(spentMana, maxMana);
        float pierce = instantPierce(0.38, spentMana, maxMana);
        int debuffTier = instantDebuffTier(spentMana, maxMana);

        double mult = (11.5 + (empowered ? 2.2 : 0.0)) * dmgScale;
        double minFloor = (110.0 + (empowered ? 26.0 : 0.0)) * dmgScale;
        double range = 8.2;
        double bossFrac = empowered ? 0.36 : 0.32;
        float bossCap = (float) ((empowered ? 315.0 : 285.0) * bScale);
        double kbScale = 1.45;

        Vec3 impactCenter = end.add(0.0, 1.05, 0.0).add(hDir.scale(2.1));
        List<LivingEntity> targets = findDashCorridorAndConeTargets(
                player, origin, end, hDir, 3.2, range, 0.30);
        for (LivingEntity target : targets) {
            dealCapstoneDamageWithFloor(player, target, mult, minFloor, pierce, false, true,
                    40.0 * bScale, bossFrac, bossCap);
            boolean boss = isBoss(target);
            double kb = (boss ? 0.72 : 1.75) * kbScale;
            target.push(hDir.x * kb, (boss ? 0.22 : 0.52) * kbScale, hDir.z * kb);
            target.hurtMarked = true;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    instantDebuffDur(boss ? 40 : 80, spentMana, maxMana), debuffTier));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                    instantDebuffDur(100, spentMana, maxMana), debuffTier));
            target.addEffect(new MobEffectInstance(MobEffects.WITHER,
                    instantDebuffDur(80, spentMana, maxMana), debuffTier));
            if (!boss) {
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,
                        instantDebuffDur(45, spentMana, maxMana), 0));
            }
        }

        // Refund +30 mana and trigger Zone 120% (160t: +20% attack speed + +15% damage)
        PlayerSkillController.grantMana(player, 30.0);
        activateZone120(player, now);

        // Crisp violent 10-tick impact VFX + ground debris & crimson-black sparks
        Vec3 aimTip = impactCenter.add(hDir.scale(1.8));
        level.sendParticles(DUST_CRIMSON, impactCenter.x, impactCenter.y, impactCenter.z, 18, 0.9, 0.6, 0.9, 0.15);
        level.sendParticles(DUST_OBSIDIAN, impactCenter.x, impactCenter.y, impactCenter.z, 14, 0.7, 0.5, 0.7, 0.12);
        spawnGroundDebris(level, impactCenter.x, player.getY(), impactCenter.z, 22, 1.25, 0.32);
        AnimeCapstoneVfxPacket.sendNear(level, impactCenter.x, impactCenter.y, impactCenter.z,
                new AnimeCapstoneVfxPacket(ID_BLACK_FLASH, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        impactCenter.x, impactCenter.y, impactCenter.z,
                        aimTip.x, aimTip.y, aimTip.z,
                        (float) range, 10, empowered ? 1.85f : 1.55f));
    }

    private static void activateZone120(ServerPlayer player, long now) {
        ZONE_120_STATES.put(player.getUUID(), new ZoneState(now + ZONE_120_DURATION_TICKS));
        AttributeInstance atkSpd = player.getAttribute(Attributes.ATTACK_SPEED);
        if (atkSpd != null) {
            atkSpd.removeModifier(ZONE_120_ATTACK_SPEED_UUID);
            atkSpd.addTransientModifier(new AttributeModifier(
                    ZONE_120_ATTACK_SPEED_UUID, "duality_zone_120_speed", 0.20,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                ID_BLACK_FLASH, AnimeCapstoneVfxPacket.STAGE_AURA_SYNC, player.getId(),
                player.getX(), player.getY(), player.getZ(),
                player.getX(), player.getY(), player.getZ(),
                1.0f, ZONE_120_DURATION_TICKS, 1.0f));
    }

    // 2. HEAVENLY FLASH (Toji)
    private static void executeHeavenlyFlash(ServerPlayer player, long now, float powerScale,
                                             double spentMana, double maxMana) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        double dmgScale = instantDamageScale(spentMana, maxMana);
        double bScale = instantBossScale(spentMana, maxMana);
        float pierce = instantPierce(0.38, spentMana, maxMana);
        int debuffTier = instantDebuffTier(spentMana, maxMana);

        Vec3 origin = player.position();
        Vec3 hDir = horizontalLook(player);
        Vec3 end = moveCollisionSafe(player, hDir.x, hDir.z, lerpD(3.2, 6.2, t));

        double range = lerpD(7.5, 10.5, t);
        double primaryMult = 8.8 * dmgScale;
        double delayedMult = 5.4;
        double primaryBossFrac = 0.30;
        float primaryBossCap = (float) (220.0 * bScale);
        double delayedBossFrac = 0.19;
        float delayedBossCap = 125.0f;

        // Sweep entire Heavenly Flash dash corridor (origin -> end) UNION forward cone so enemies dashed through ALWAYS take damage!
        List<LivingEntity> targets = findDashCorridorAndConeTargets(
                player, origin, end, hDir, 3.6, range, 0.12);
        long delayedTick = now + HEAVENLY_DELAYED_CUT_TICKS;
        for (LivingEntity target : targets) {
            dealCapstoneDamageWithFloor(player, target, primaryMult, 92.0 * dmgScale, pierce, true, true,
                    44.0 * bScale, primaryBossFrac, primaryBossCap);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    instantDebuffDur(75, spentMana, maxMana), debuffTier));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                    instantDebuffDur(90, spentMana, maxMana), debuffTier));
            target.addEffect(new MobEffectInstance(MobEffects.WITHER,
                    instantDebuffDur(80, spentMana, maxMana), debuffTier));
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING,
                    instantDebuffDur(80, spentMana, maxMana), 0));
            if (DELAYED_CUTS.size() < 128) {
                DELAYED_CUTS.add(new DelayedCut(
                        player.getUUID(), target.getUUID(), level.dimension().location(),
                        delayedTick, delayedMult, delayedBossFrac, delayedBossCap, powerScale, spentMana, maxMana));
            }
        }

        Vec3 aimAhead = end.add(hDir.scale(2.2));
        AnimeCapstoneVfxPacket.sendNear(level, end.x, end.y, end.z,
                new AnimeCapstoneVfxPacket(ID_HEAVENLY_FLASH, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        origin.x, origin.y, origin.z,
                        aimAhead.x, end.y, aimAhead.z,
                        (float) range, 14, powerScale));
    }

    // 3. HOLLOW COLLAPSE (Gojo) — Launches cleanly ahead, DRAGS enemies along trajectory, massive void implosion!
    private static void executeHollowCollapse(ServerPlayer player, float powerScale,
                                              double spentMana, double maxMana) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        Vec3 dir = player.getLookAngle().normalize();
        double stepPerTick = lerpD(0.95, 1.15, t);
        // Spawn well ahead of caster eyes so Hollow Purple NEVER blinds/blocks first-person view!
        Vec3 start = player.getEyePosition().add(dir.scale(3.4));
        Vec3 end = start.add(dir.scale(stepPerTick * HOLLOW_FLIGHT_TICKS));
        float coreRad = lerpF(4.2f, 6.2f, t);

        HOLLOW_COLLAPSES.add(new ActiveHollowCollapse(
                player.getUUID(), level.dimension().location(), start, dir, stepPerTick, powerScale, spentMana, maxMana));

        AnimeCapstoneVfxPacket.sendNear(level, start.x, start.y, start.z,
                new AnimeCapstoneVfxPacket(ID_HOLLOW_COLLAPSE, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        start.x, start.y, start.z, end.x, end.y, end.z,
                        coreRad, HOLLOW_FLIGHT_TICKS, powerScale));
    }

    private static void tickHollowCollapses(MinecraftServer server) {
        if (HOLLOW_COLLAPSES.isEmpty()) return;
        for (ActiveHollowCollapse hc : HOLLOW_COLLAPSES) {
            ServerPlayer caster = server.getPlayerList().getPlayer(hc.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(hc.dim)) {
                HOLLOW_COLLAPSES.remove(hc);
                continue;
            }
            ServerLevel level = caster.serverLevel();
            double t = chargeT(hc.powerScale);
            double coreRad = lerpD(4.2, 6.2, t);
            double pullRad = coreRad + 4.8;
            hc.pos = hc.pos.add(hc.dir.scale(hc.stepPerTick));
            hc.ageTicks++;
            hc.ticksRemaining--;

            BlockPos bp = BlockPos.containing(hc.pos);
            if (level.isLoaded(bp) && level.getBlockState(bp).isSolidRender(level, bp)) {
                hc.solidBlockHits++;
            } else {
                hc.solidBlockHits = 0;
            }

            if (hc.ageTicks % 2 == 0) {
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, hc.pos.x, hc.pos.y, hc.pos.z, 5, coreRad * 0.42, coreRad * 0.34, coreRad * 0.42, 0.14);
                spawnGroundDebris(level, hc.pos.x, hc.pos.y - 1.5, hc.pos.z, 6, coreRad * 0.48, 0.22);
            }

            // Erase hostile projectiles inside Hollow Purple's imaginary mass
            AABB projBox = new AABB(hc.pos, hc.pos).inflate(pullRad);
            for (Projectile proj : level.getEntitiesOfClass(Projectile.class, projBox)) {
                if (!caster.equals(proj.getOwner())) {
                    proj.discard();
                }
            }

            // VACUUM SWEEP: aggressively capture & DRAG enemies along Hollow Purple's flight trajectory!
            AABB pullBox = new AABB(hc.pos, hc.pos).inflate(pullRad);
            List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, pullBox,
                    e -> isValidTarget(caster, e) && e.position().add(0, e.getBbHeight() * 0.5, 0).distanceToSqr(hc.pos) <= pullRad * pullRad);
            boolean crushTick = (hc.ageTicks % 3 == 0);
            for (LivingEntity target : victims) {
                boolean boss = isBoss(target);
                Vec3 center = target.position().add(0, target.getBbHeight() * 0.5, 0);
                Vec3 toCore = hc.pos.subtract(center);
                double dist = toCore.length();
                if (!boss) {
                    // Non-bosses are violently sucked in AND CARRIED along the orb's velocity vector!
                    hc.carriedIds.add(target.getId());
                    Vec3 pullVel = dist > 0.35 ? toCore.scale(Math.min(1.45, dist * 0.42) / dist) : Vec3.ZERO;
                    Vec3 dragVel = hc.dir.scale(1.05).add(pullVel);
                    target.setDeltaMovement(dragVel);
                    target.fallDistance = 0.0f;
                    target.hurtMarked = true;
                } else if (dist > 0.5) {
                    // Bosses feel a fierce gravitational yank + brief drag along trajectory
                    target.setDeltaMovement(target.getDeltaMovement().scale(0.55).add(toCore.scale(0.28 / dist)).add(hc.dir.scale(0.18)));
                    target.hurtMarked = true;
                }
                if (crushTick && (dist <= coreRad + 1.2 || hc.carriedIds.contains(target.getId()))) {
                    double dmgScale = instantDamageScale(hc.spentMana, hc.maxMana);
                    double bScale = instantBossScale(hc.spentMana, hc.maxMana);
                    float crushPierce = instantPierce(0.36, hc.spentMana, hc.maxMana);
                    int debuffTier = instantDebuffTier(hc.spentMana, hc.maxMana);
                    dealCapstoneDamageWithFloor(caster, target, 2.6 * dmgScale, 26.0 * dmgScale, crushPierce, false, true,
                            20.0 * bScale, 0.095, (float) (56.0 * bScale));
                    target.addEffect(new MobEffectInstance(MobEffects.WITHER,
                            instantDebuffDur(80, hc.spentMana, hc.maxMana), debuffTier));
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                            instantDebuffDur(60, hc.spentMana, hc.maxMana), debuffTier));
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                            instantDebuffDur(80, hc.spentMana, hc.maxMana), debuffTier));
                    target.addEffect(new MobEffectInstance(MobEffects.GLOWING,
                            instantDebuffDur(80, hc.spentMana, hc.maxMana), 0));
                }
            }

            if (hc.ticksRemaining <= 0 || hc.solidBlockHits >= 3) {
                // Cataclysmic Hollow Purple Void Implosion Finale!
                double burstRad = lerpD(8.5, 12.0, t);
                double dmgScale = instantDamageScale(hc.spentMana, hc.maxMana);
                double bScale = instantBossScale(hc.spentMana, hc.maxMana);
                float burstPierce = instantPierce(0.40, hc.spentMana, hc.maxMana);
                int debuffTier = instantDebuffTier(hc.spentMana, hc.maxMana);
                AABB burstBox = new AABB(hc.pos, hc.pos).inflate(burstRad);
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, burstBox,
                        e -> isValidTarget(caster, e) && e.position().distanceToSqr(hc.pos) <= burstRad * burstRad)) {
                    dealCapstoneDamageWithFloor(caster, target, 12.5 * dmgScale, 125.0 * dmgScale, burstPierce, false, true,
                            62.0 * bScale, 0.36, (float) (335.0 * bScale));
                    target.addEffect(new MobEffectInstance(MobEffects.WITHER,
                            instantDebuffDur(120, hc.spentMana, hc.maxMana), debuffTier));
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                            instantDebuffDur(100, hc.spentMana, hc.maxMana), debuffTier));
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                            instantDebuffDur(120, hc.spentMana, hc.maxMana), debuffTier));
                    Vec3 out = target.position().subtract(hc.pos);
                    double len = Math.max(0.2, out.length());
                    double kb = (isBoss(target) ? 0.52 : 1.45) * (1.0 + t * 0.40);
                    target.push(out.x / len * kb, 0.46, out.z / len * kb);
                    target.hurtMarked = true;
                }
                AnimeCapstoneVfxPacket.sendNear(level, hc.pos.x, hc.pos.y, hc.pos.z,
                        new AnimeCapstoneVfxPacket(ID_HOLLOW_COLLAPSE, AnimeCapstoneVfxPacket.STAGE_FINALE, caster.getId(),
                                hc.pos.x, hc.pos.y, hc.pos.z, hc.pos.x, hc.pos.y, hc.pos.z,
                                (float) burstRad, 24, hc.powerScale));
                HOLLOW_COLLAPSES.remove(hc);
            }
        }
    }

    // 4. GETSUGA ECLIPSE (Ichigo)
    private static void executeGetsugaEclipse(ServerPlayer player, float powerScale,
                                              double spentMana, double maxMana) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        Vec3 hDir = horizontalLook(player);
        double travelDist = lerpD(22.0, 28.0, t);
        Vec3 start = player.position().add(0.0, 1.35, 0.0).add(hDir.scale(1.6));
        Vec3 end = start.add(hDir.scale(travelDist));
        int travelTicks = 24;
        float halfWidth = lerpF(3.2f, 5.2f, t);

        GETSUGA_WAVES.add(new ActiveGetsugaWave(
                player.getUUID(), level.dimension().location(), start, hDir,
                travelDist / travelTicks, travelTicks, powerScale, spentMana, maxMana));

        spawnGroundDebris(level, start.x, player.getY(), start.z, 18, 1.4, 0.26);
        AnimeCapstoneVfxPacket.sendNear(level, start.x, start.y, start.z,
                new AnimeCapstoneVfxPacket(ID_GETSUGA_ECLIPSE, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        start.x, start.y, start.z, end.x, end.y, end.z,
                        halfWidth, travelTicks, powerScale));
    }

    private static void tickGetsugaWaves(MinecraftServer server) {
        if (GETSUGA_WAVES.isEmpty()) return;
        for (ActiveGetsugaWave wave : GETSUGA_WAVES) {
            ServerPlayer caster = server.getPlayerList().getPlayer(wave.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(wave.dim)) {
                GETSUGA_WAVES.remove(wave);
                continue;
            }
            ServerLevel level = caster.serverLevel();
            double t = chargeT(wave.powerScale);
            double halfW = lerpD(3.0, 5.6, t);
            double halfH = lerpD(2.0, 3.4, t);
            Vec3 prev = wave.pos;
            wave.pos = wave.pos.add(wave.dir.scale(wave.stepPerTick));
            wave.ticksRemaining--;

            // Clean ground-gouging wake ONLY below the crescent (zero blocky red/black sky dust squares!)
            if (wave.ticksRemaining % 2 == 0) {
                spawnGroundDebris(level, wave.pos.x, wave.pos.y - 1.0, wave.pos.z, 4, 0.9, 0.18);
            }

            AABB box = new AABB(prev, wave.pos).inflate(halfW + 1.5, halfH + 0.8, halfW + 1.5);
            double dmgScale = instantDamageScale(wave.spentMana, wave.maxMana);
            double bScale = instantBossScale(wave.spentMana, wave.maxMana);
            float pierce = instantPierce(0.34, wave.spentMana, wave.maxMana);
            int debuffTier = instantDebuffTier(wave.spentMana, wave.maxMana);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> isValidTarget(caster, e) && !wave.hitIds.contains(e.getId()))) {
                wave.hitIds.add(target.getId());
                dealCapstoneDamageWithFloor(caster, target, 10.8 * dmgScale, 105.0 * dmgScale, pierce, false, true,
                        54.0 * bScale, 0.34, (float) (300.0 * bScale));
                double kb = (isBoss(target) ? 0.52 : 1.35) * (1.0 + t * 0.45);
                target.push(wave.dir.x * kb, (isBoss(target) ? 0.20 : 0.44), wave.dir.z * kb);
                target.hurtMarked = true;
                target.addEffect(new MobEffectInstance(MobEffects.WITHER,
                        instantDebuffDur(100, wave.spentMana, wave.maxMana), debuffTier));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                        instantDebuffDur(90, wave.spentMana, wave.maxMana), debuffTier));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                        instantDebuffDur(65, wave.spentMana, wave.maxMana), debuffTier));
            }

            if (wave.ticksRemaining <= 0) {
                GETSUGA_WAVES.remove(wave);
            }
        }
    }

    // 5. SENBONZAKURA BLOOM (Byakuya)
    private static void executeSenbonzakuraBloom(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 hDir = horizontalLook(player);
        Vec3 center = player.position().add(hDir.scale(2.2));

        SENBONZAKURAS.add(new ActiveSenbonzakura(player.getUUID(), level.dimension().location(), center));

        AnimeCapstoneVfxPacket.sendNear(level, center.x, center.y, center.z,
                new AnimeCapstoneVfxPacket(ID_SENBONZAKURA_BLOOM, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        center.x, center.y, center.z, center.x, center.y, center.z,
                        6.5f, 90, 1.0f));
    }

    private static void tickSenbonzakuras(MinecraftServer server) {
        if (SENBONZAKURAS.isEmpty()) return;
        for (ActiveSenbonzakura storm : SENBONZAKURAS) {
            ServerPlayer caster = server.getPlayerList().getPlayer(storm.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(storm.dim)) {
                SENBONZAKURAS.remove(storm);
                continue;
            }
            ServerLevel level = caster.serverLevel();
            storm.ageTicks++;
            storm.ticksRemaining--;

            // Lush swirling cherry-blossom petals & rushing wind wisps!
            if (storm.ageTicks % 2 == 0) {
                level.sendParticles(ParticleTypes.CHERRY_LEAVES,
                        storm.center.x, storm.center.y + 1.8, storm.center.z,
                        18, 3.8, 1.6, 3.8, 0.24);
                level.sendParticles(DUST_PINK,
                        storm.center.x, storm.center.y + 1.4, storm.center.z,
                        6, 3.4, 1.2, 3.4, 0.12);
                level.sendParticles(ParticleTypes.CLOUD,
                        storm.center.x, storm.center.y + 0.5, storm.center.z,
                        2, 3.2, 0.4, 3.2, 0.14);
            }

            if (storm.ageTicks % 8 == 1) {
                PlayerSkillState skillState = PlayerSkillController.getState(caster);
                double liveCur = skillState != null ? skillState.getCurrentMana() : 0.0;
                double liveMax = skillState != null ? skillState.getMaxMana() : ManaScalingFormula.BASE_MANA_ANCHOR;
                double dotMult = ManaScalingFormula.computeDotPowerMult(liveCur, liveMax);
                int dotAmp = ManaScalingFormula.computeDotDebuffAmplifier(liveCur, liveMax);
                double dBossScale = dotBossScale(liveCur, liveMax);
                double rad = 6.5;
                AABB box = new AABB(storm.center, storm.center).inflate(rad, 4.0, rad);
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                        e -> isValidTarget(caster, e) && horizontalDistSq(e.position(), storm.center) <= rad * rad)) {
                    dealCapstoneDamage(caster, target, 0.45 * dotMult, 0.30f, false, true,
                            3.0 * dBossScale, 0.018, (float) (9.5 * dBossScale));
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dotAmp > 0 ? 40 : 25, dotAmp));
                }
                if (storm.ageTicks % 16 == 1) {
                    AnimeCapstoneVfxPacket.sendNear(level, storm.center.x, storm.center.y, storm.center.z,
                            new AnimeCapstoneVfxPacket(ID_SENBONZAKURA_BLOOM, AnimeCapstoneVfxPacket.STAGE_TICK, caster.getId(),
                                    storm.center.x, storm.center.y, storm.center.z,
                                    storm.center.x, storm.center.y, storm.center.z,
                                    6.5f, 12, 1.0f));
                }
            }

            if (storm.ticksRemaining <= 0) {
                SENBONZAKURAS.remove(storm);
            }
        }
    }

    // 6. RASENSHURIKEN SPIRAL (Naruto)
    private static void executeRasenshurikenSpiral(ServerPlayer player, float powerScale,
                                                   double spentMana, double maxMana) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        Vec3 dir = player.getLookAngle().normalize();
        double stepPerTick = lerpD(1.50, 1.95, t);
        Vec3 start = player.getEyePosition().add(dir.scale(1.2));
        Vec3 end = start.add(dir.scale(stepPerTick * RASENSHURIKEN_FLIGHT_TICKS));

        RASENSHURIKENS.add(new ActiveRasenshuriken(
                player.getUUID(), level.dimension().location(), start, dir, stepPerTick, powerScale, spentMana, maxMana));

        AnimeCapstoneVfxPacket.sendNear(level, start.x, start.y, start.z,
                new AnimeCapstoneVfxPacket(ID_RASENSHURIKEN_SPIRAL, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        start.x, start.y, start.z, end.x, end.y, end.z,
                        lerpF(2.0f, 3.4f, t), RASENSHURIKEN_FLIGHT_TICKS, powerScale));
    }

    private static void tickRasenshurikens(MinecraftServer server) {
        if (RASENSHURIKENS.isEmpty()) return;
        for (ActiveRasenshuriken rs : RASENSHURIKENS) {
            ServerPlayer caster = server.getPlayerList().getPlayer(rs.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(rs.dim)) {
                RASENSHURIKENS.remove(rs);
                continue;
            }
            ServerLevel level = caster.serverLevel();
            double t = chargeT(rs.powerScale);
            double domeRad = lerpD(8.5, 12.5, t);

            if (!rs.vortexActive) {
                Vec3 next = rs.pos.add(rs.dir.scale(rs.stepPerTick));
                HitResult hit = level.clip(new ClipContext(rs.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
                boolean hitBlock = hit.getType() != HitResult.Type.MISS;
                if (hitBlock) {
                    next = hit.getLocation();
                }

                AABB sweep = new AABB(rs.pos, next).inflate(1.35 + t * 0.7);
                boolean hitEntity = !level.getEntitiesOfClass(LivingEntity.class, sweep, e -> isValidTarget(caster, e)).isEmpty();

                rs.pos = next;
                rs.flightTicksRemaining--;
                level.sendParticles(DUST_CYAN, rs.pos.x, rs.pos.y, rs.pos.z, 5, 0.9, 0.35, 0.9, 0.14);
                level.sendParticles(ParticleTypes.CLOUD, rs.pos.x, rs.pos.y, rs.pos.z, 2, 0.7, 0.2, 0.7, 0.08);
                if (hitBlock || hitEntity || rs.flightTicksRemaining <= 0) {
                    rs.vortexActive = true;
                    // Anchor vortex slightly above ground
                    double groundY = Math.max(level.getMinBuildHeight() + 1, rs.pos.y - 1.0);
                    rs.pos = new Vec3(rs.pos.x, groundY, rs.pos.z);

                    // Immediate detonation shockwave damage synced 1:1 with STAGE_FINALE boom & tremor!
                    double dmgScale = instantDamageScale(rs.spentMana, rs.maxMana);
                    double bScale = instantBossScale(rs.spentMana, rs.maxMana);
                    float pierce = instantPierce(0.38, rs.spentMana, rs.maxMana);
                    int debuffTier = instantDebuffTier(rs.spentMana, rs.maxMana);
                    AABB detBox = new AABB(rs.pos, rs.pos).inflate(domeRad, 5.5, domeRad);
                    for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, detBox,
                            e -> isValidTarget(caster, e) && horizontalDistSq(e.position(), rs.pos) <= domeRad * domeRad)) {
                        dealCapstoneDamageWithFloor(caster, target, 4.5 * dmgScale, 46.0 * dmgScale, pierce, false, true,
                                32.0 * bScale, 0.16, (float) (110.0 * bScale));
                        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                                instantDebuffDur(70, rs.spentMana, rs.maxMana), debuffTier));
                        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                                instantDebuffDur(65, rs.spentMana, rs.maxMana), debuffTier));
                    }

                    spawnGroundDebris(level, rs.pos.x, rs.pos.y + 0.3, rs.pos.z, 28, 2.8, 0.36);
                    level.sendParticles(ParticleTypes.CLOUD, rs.pos.x, rs.pos.y + 1.2, rs.pos.z, 18, 2.6, 1.4, 2.6, 0.22);
                    AnimeCapstoneVfxPacket.sendNear(level, rs.pos.x, rs.pos.y, rs.pos.z,
                            new AnimeCapstoneVfxPacket(ID_RASENSHURIKEN_SPIRAL, AnimeCapstoneVfxPacket.STAGE_FINALE, caster.getId(),
                                    rs.pos.x, rs.pos.y, rs.pos.z, rs.pos.x, rs.pos.y, rs.pos.z,
                                    (float) domeRad, RASENSHURIKEN_VORTEX_TICKS, rs.powerScale));
                }
            } else {
                rs.vortexAge++;
                rs.vortexTicksRemaining--;
                if (rs.vortexAge % 3 == 0) {
                    level.sendParticles(ParticleTypes.CLOUD, rs.pos.x, rs.pos.y + 1.6, rs.pos.z, 4, domeRad * 0.45, 1.3, domeRad * 0.45, 0.18);
                    level.sendParticles(ParticleTypes.SWEEP_ATTACK, rs.pos.x, rs.pos.y + 1.5, rs.pos.z, 2, domeRad * 0.35, 1.1, domeRad * 0.35, 0.0);
                }
                AABB box = new AABB(rs.pos, rs.pos).inflate(domeRad, 5.5, domeRad);
                List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                        e -> isValidTarget(caster, e) && horizontalDistSq(e.position(), rs.pos) <= domeRad * domeRad);
                boolean cutTick = (rs.vortexAge % 5 == 0);
                for (LivingEntity target : targets) {
                    Vec3 toCenter = new Vec3(rs.pos.x - target.getX(), 0.0, rs.pos.z - target.getZ());
                    double d = toCenter.length();
                    if (d > 0.45) {
                        double pull = (isBoss(target) ? 0.07 : 0.20) * (1.0 + t * 0.5);
                        target.setDeltaMovement(target.getDeltaMovement().add(toCenter.scale(pull / d)));
                        target.hurtMarked = true;
                    }
                    if (cutTick) {
                        double dmgScale = instantDamageScale(rs.spentMana, rs.maxMana);
                        double bScale = instantBossScale(rs.spentMana, rs.maxMana);
                        float pierce = instantPierce(0.35, rs.spentMana, rs.maxMana);
                        int debuffTier = instantDebuffTier(rs.spentMana, rs.maxMana);
                        dealCapstoneDamageWithFloor(caster, target, 1.45 * dmgScale, 14.5 * dmgScale, pierce, false, true,
                                12.0 * bScale, 0.055, (float) (34.0 * bScale));
                        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                                instantDebuffDur(65, rs.spentMana, rs.maxMana), debuffTier));
                        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                                instantDebuffDur(60, rs.spentMana, rs.maxMana), debuffTier));
                        target.addEffect(new MobEffectInstance(MobEffects.WITHER,
                                instantDebuffDur(60, rs.spentMana, rs.maxMana), debuffTier));
                    }
                }
                if (rs.vortexTicksRemaining <= 0) {
                    RASENSHURIKENS.remove(rs);
                }
            }
        }
    }

    // 7. CHIDORI RAIKIRI (Sasuke/Kakashi)
    private static void executeChidoriRaikiri(ServerPlayer player, float powerScale,
                                              double spentMana, double maxMana) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        double dmgScale = instantDamageScale(spentMana, maxMana);
        double bScale = instantBossScale(spentMana, maxMana);
        float pierce = instantPierce(0.42, spentMana, maxMana);
        int debuffTier = instantDebuffTier(spentMana, maxMana);

        Vec3 start = player.position();
        Vec3 hDir = horizontalLook(player);
        double lungeDist = lerpD(8.5, 14.0, t);
        double corridorWidth = lerpD(3.2, 5.2, t);
        Vec3 end = moveCollisionSafe(player, hDir.x, hDir.z, lungeDist);

        AABB corridor = new AABB(start, end).inflate(corridorWidth, 2.2, corridorWidth);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, corridor,
                e -> isValidTarget(player, e) && distanceToSegmentHorizontal(e.position(), start, end) <= corridorWidth);
        for (LivingEntity target : targets) {
            dealCapstoneDamageWithFloor(player, target, 10.5 * dmgScale, 102.0 * dmgScale, pierce, false, true,
                    54.0 * bScale, 0.34, (float) (295.0 * bScale));
            boolean boss = isBoss(target);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    instantDebuffDur(boss ? 45 : 95, spentMana, maxMana), debuffTier));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                    instantDebuffDur(100, spentMana, maxMana), debuffTier));
            target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN,
                    instantDebuffDur(90, spentMana, maxMana), debuffTier));
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING,
                    instantDebuffDur(100, spentMana, maxMana), 0));
            double kb = (boss ? 0.36 : 0.92) * (1.0 + t * 0.45);
            target.push(hDir.x * kb, 0.22, hDir.z * kb);
            target.hurtMarked = true;
        }

        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, end.x, end.y + 1.0, end.z, 24, 1.1, 0.9, 1.1, 0.35);
        spawnGroundDebris(level, end.x, end.y, end.z, 18, 1.2, 0.28);
        AnimeCapstoneVfxPacket.sendNear(level, end.x, end.y + 1.0, end.z,
                new AnimeCapstoneVfxPacket(ID_CHIDORI_RAIKIRI, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        start.x, start.y + 1.0, start.z, end.x, end.y + 1.0, end.z,
                        (float) corridorWidth, 18, powerScale));
    }

    // 8. SOLAR JUDGMENT (Yoriichi/Vergil)
    private static void executeSolarJudgment(ServerPlayer player, float powerScale,
                                             double spentMana, double maxMana) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        float rad = lerpF(9.5f, 13.5f, t);
        SOLAR_JUDGMENTS.add(new ActiveSolarJudgment(
                player.getUUID(), level.dimension().location(), powerScale, spentMana, maxMana));

        AnimeCapstoneVfxPacket.sendNear(level, player.getX(), player.getY(), player.getZ(),
                new AnimeCapstoneVfxPacket(ID_SOLAR_JUDGMENT, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        player.getX(), player.getY(), player.getZ(),
                        player.getX(), player.getY(), player.getZ(),
                        rad, 16, powerScale));
    }

    private static void tickSolarJudgments(MinecraftServer server) {
        if (SOLAR_JUDGMENTS.isEmpty()) return;
        for (ActiveSolarJudgment sj : SOLAR_JUDGMENTS) {
            ServerPlayer caster = server.getPlayerList().getPlayer(sj.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(sj.dim)) {
                SOLAR_JUDGMENTS.remove(sj);
                continue;
            }
            if (sj.tickCooldown > 0) {
                sj.tickCooldown--;
                continue;
            }
            ServerLevel level = caster.serverLevel();
            double t = chargeT(sj.powerScale);
            sj.pulsesRemaining--;
            sj.tickCooldown = 1; // Fires every 2 ticks across 12 ticks (6 pulses)
            boolean isFinal = (sj.pulsesRemaining <= 0);

            double rad = lerpD(9.5, 13.5, t);
            Vec3 center = caster.position();
            AABB box = new AABB(center, center).inflate(rad, 5.0, rad);
            List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> isValidTarget(caster, e) && horizontalDistSq(e.position(), center) <= rad * rad);
            double dmgScale = instantDamageScale(sj.spentMana, sj.maxMana);
            double bScale = instantBossScale(sj.spentMana, sj.maxMana);
            float finalPierce = instantPierce(0.36, sj.spentMana, sj.maxMana);
            float pulsePierce = instantPierce(0.26, sj.spentMana, sj.maxMana);
            int debuffTier = instantDebuffTier(sj.spentMana, sj.maxMana);
            for (LivingEntity target : targets) {
                sj.uniqueHitIds.add(target.getId());
                if (isFinal) {
                    dealCapstoneDamageWithFloor(caster, target, 9.2 * dmgScale, 92.0 * dmgScale, finalPierce, false, true,
                            56.0 * bScale, 0.32, (float) (285.0 * bScale));
                    target.setSecondsOnFire(8);
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                            instantDebuffDur(100, sj.spentMana, sj.maxMana), debuffTier));
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                            instantDebuffDur(80, sj.spentMana, sj.maxMana), debuffTier));
                    target.addEffect(new MobEffectInstance(MobEffects.WITHER,
                            instantDebuffDur(80, sj.spentMana, sj.maxMana), debuffTier));
                } else {
                    dealCapstoneDamageWithFloor(caster, target, 1.15 * dmgScale, 12.0 * dmgScale, pulsePierce, false, true,
                            10.0 * bScale, 0.045, (float) (28.0 * bScale));
                    target.setSecondsOnFire(5);
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                            instantDebuffDur(65, sj.spentMana, sj.maxMana), debuffTier));
                }
            }

            if (isFinal) {
                float heal = Math.min(8.0f, sj.uniqueHitIds.size() * (1.5f * sj.powerScale));
                if (heal > 0.0f) {
                    caster.heal(heal);
                }
                AnimeCapstoneVfxPacket.sendNear(level, center.x, center.y, center.z,
                        new AnimeCapstoneVfxPacket(ID_SOLAR_JUDGMENT, AnimeCapstoneVfxPacket.STAGE_FINALE, caster.getId(),
                                center.x, center.y, center.z, center.x, center.y, center.z,
                                (float) rad, 20, sj.powerScale));
                level.sendParticles(ParticleTypes.FLAME, center.x, center.y + 1.0, center.z, 26, 3.2, 1.2, 3.2, 0.18);
                spawnGroundDebris(level, center.x, center.y, center.z, 22, 2.8, 0.28);
                SOLAR_JUDGMENTS.remove(sj);
            } else if (sj.pulsesRemaining < 8 && sj.pulsesRemaining % 2 == 0) {
                level.sendParticles(ParticleTypes.FLAME, center.x, center.y + 1.0, center.z, 12, 2.4, 0.9, 2.4, 0.14);
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y + 1.1, center.z, 3, 2.0, 0.6, 2.0, 0.0);
                AnimeCapstoneVfxPacket.sendNear(level, center.x, center.y, center.z,
                        new AnimeCapstoneVfxPacket(ID_SOLAR_JUDGMENT, AnimeCapstoneVfxPacket.STAGE_TICK, caster.getId(),
                                center.x, center.y, center.z, center.x, center.y, center.z,
                                (float) rad, 10, sj.powerScale));
            }
        }
    }

    // 9. CONQUEROR'S WRATH (Luffy/Shanks) — Expanding Haki shockwave synced radially with VFX ring!
    private static void executeConquerorWrath(ServerPlayer player, float powerScale,
                                              double spentMana, double maxMana) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        Vec3 hDir = horizontalLook(player);
        Vec3 center = player.position().add(hDir.scale(1.5));
        double rad = lerpD(10.0, 16.5, t);

        spawnGroundDebris(level, center.x, player.getY(), center.z, 32, 3.4, 0.38);
        level.sendParticles(DUST_CRIMSON, center.x, center.y + 1.0, center.z, 24, 3.0, 0.8, 3.0, 0.20);
        AnimeCapstoneVfxPacket.sendNear(level, center.x, center.y, center.z,
                new AnimeCapstoneVfxPacket(ID_CONQUEROR_WRATH, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        center.x, center.y, center.z, center.x, center.y, center.z,
                        (float) rad, 24, powerScale));

        ActiveConquerorWave wave = new ActiveConquerorWave(
                player.getUUID(), level.dimension().location(), center, rad, powerScale, spentMana, maxMana);
        // Apply immediate point-blank wave front on tick 0 so close targets feel zero latency
        applyConquerorWaveRing(player, level, wave, Math.min(rad, 3.8));
        wave.step = 1;
        CONQUEROR_WAVES.add(wave);
    }

    private static void tickConquerorWaves(MinecraftServer server) {
        if (CONQUEROR_WAVES.isEmpty()) return;
        for (ActiveConquerorWave wave : CONQUEROR_WAVES) {
            ServerPlayer caster = server.getPlayerList().getPlayer(wave.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(wave.dim)) {
                CONQUEROR_WAVES.remove(wave);
                continue;
            }
            ServerLevel level = caster.serverLevel();
            double frac = Mth.clamp(wave.step / (double) CONQUEROR_WAVE_PROPAGATION_TICKS, 0.0, 1.0);
            double ease = 1.0 - Math.pow(1.0 - frac, 2.0);
            double curRad = lerpD(3.8, wave.maxRad, ease);
            applyConquerorWaveRing(caster, level, wave, curRad);
            wave.step++;
            if (wave.step > CONQUEROR_WAVE_PROPAGATION_TICKS) {
                CONQUEROR_WAVES.remove(wave);
            }
        }
    }

    private static void applyConquerorWaveRing(ServerPlayer player, ServerLevel level,
                                               ActiveConquerorWave wave, double curRad) {
        double t = chargeT(wave.powerScale);
        double dmgScale = instantDamageScale(wave.spentMana, wave.maxMana);
        double bScale = instantBossScale(wave.spentMana, wave.maxMana);
        float pierce = instantPierce(0.34, wave.spentMana, wave.maxMana);
        int debuffTier = instantDebuffTier(wave.spentMana, wave.maxMana);
        double kbScale = 1.2 + t * 0.60;
        double radSq = curRad * curRad;

        AABB box = new AABB(wave.center, wave.center).inflate(curRad, 5.5, curRad);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> isValidTarget(player, e)
                        && !wave.hitIds.contains(e.getId())
                        && horizontalDistSq(e.position(), wave.center) <= radSq);
        for (LivingEntity target : targets) {
            wave.hitIds.add(target.getId());
            dealCapstoneDamageWithFloor(player, target, 10.8 * dmgScale, 108.0 * dmgScale, pierce, true, true,
                    58.0 * bScale, 0.34, (float) (300.0 * bScale));
            boolean boss = isBoss(target);
            Vec3 away = new Vec3(target.getX() - wave.center.x, 0.0, target.getZ() - wave.center.z);
            double len = Math.max(0.25, away.length());
            double hKb = (boss ? 0.55 : 1.45) * kbScale;
            double vKb = (boss ? 0.28 : 0.78);
            target.push(away.x / len * hKb, vKb, away.z / len * hKb);
            target.hurtMarked = true;
            if (!boss) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                        instantDebuffDur(100, wave.spentMana, wave.maxMana), debuffTier));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                        instantDebuffDur(110, wave.spentMana, wave.maxMana), debuffTier));
                target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN,
                        instantDebuffDur(100, wave.spentMana, wave.maxMana), debuffTier));
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,
                        instantDebuffDur(65, wave.spentMana, wave.maxMana), 0));
                target.addEffect(new MobEffectInstance(MobEffects.CONFUSION,
                        instantDebuffDur(80, wave.spentMana, wave.maxMana), 0));
            } else {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                        instantDebuffDur(55, wave.spentMana, wave.maxMana), Math.max(0, debuffTier - 1)));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                        instantDebuffDur(90, wave.spentMana, wave.maxMana), debuffTier));
            }
        }
    }

    // 10. AZURE LOTUS DOMAIN (Han Li/Wang Lin) — Synced +6t spear pierce & +6t blazing sky-spear plunge!
    private static void executeAzureLotusDomain(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 center = player.position();

        AZURE_LOTUSES.add(new ActiveAzureLotus(player.getUUID(), level.dimension().location(), center));

        AnimeCapstoneVfxPacket.sendNear(level, center.x, center.y, center.z,
                new AnimeCapstoneVfxPacket(ID_AZURE_LOTUS_DOMAIN, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        center.x, center.y, center.z, center.x, center.y, center.z,
                        8.0f, 140, 1.0f));
    }

    private static void scheduleAzureLotusFinale(ServerPlayer caster, Vec3 domainCenter,
                                                 double domainRad, double blastRad,
                                                 double finaleMult, double bossScale,
                                                 int debuffAmp, int debuffDur, float vfxIntensity) {
        ServerLevel level = caster.serverLevel();
        long now = level.getServer().overworld().getGameTime();
        AABB domainBox = new AABB(domainCenter, domainCenter).inflate(domainRad, 7.0, domainRad);
        List<LivingEntity> inside = level.getEntitiesOfClass(LivingEntity.class, domainBox,
                e -> isValidTarget(caster, e) && horizontalDistSq(e.position(), domainCenter) <= domainRad * domainRad);
        LivingEntity focal = pickStrongestTarget(inside, domainCenter);
        Vec3 groundPos = focal != null ? focal.position() : domainCenter;
        Vec3 skyOrigin = new Vec3(groundPos.x, groundPos.y + AZURE_FINALE_SKY_DROP_HEIGHT, groundPos.z);

        // Coordinate contract: (x, y, z) = sky drop origin above target, (tx, ty, tz) = target feet impact point
        AnimeCapstoneVfxPacket.sendNear(level, groundPos.x, groundPos.y, groundPos.z,
                new AnimeCapstoneVfxPacket(ID_AZURE_LOTUS_DOMAIN, AnimeCapstoneVfxPacket.STAGE_FINALE, caster.getId(),
                        skyOrigin.x, skyOrigin.y, skyOrigin.z,
                        groundPos.x, groundPos.y, groundPos.z,
                        (float) blastRad, AZURE_FINALE_VFX_DURATION_TICKS, vfxIntensity));

        PENDING_AZURE_FINALES.add(new PendingAzureFinaleImpact(
                caster.getUUID(),
                focal != null ? focal.getUUID() : null,
                level.dimension().location(),
                now + AZURE_FINALE_IMPACT_DELAY_TICKS,
                groundPos,
                blastRad,
                finaleMult,
                bossScale,
                debuffAmp,
                debuffDur));
    }

    private static void tickPendingAzureSpears(MinecraftServer server, long now) {
        if (PENDING_AZURE_SPEARS.isEmpty()) return;
        List<PendingAzureSpearImpact> ready = null;
        for (PendingAzureSpearImpact spear : PENDING_AZURE_SPEARS) {
            if (now >= spear.fireTick()) {
                PENDING_AZURE_SPEARS.remove(spear);
                if (ready == null) ready = new ArrayList<>(4);
                ready.add(spear);
            }
        }
        if (ready == null) return;
        for (PendingAzureSpearImpact spear : ready) {
            ServerPlayer caster = server.getPlayerList().getPlayer(spear.casterId());
            if (caster == null || !caster.isAlive()) continue;
            ServerLevel level = caster.serverLevel();
            if (!level.dimension().location().equals(spear.dim())) continue;

            var primaryEnt = level.getEntity(spear.primaryTargetId());
            if (primaryEnt instanceof LivingEntity primary && isValidTarget(caster, primary)) {
                dealCapstoneDamageWithFloor(caster, primary,
                        spear.primaryAdMult() * spear.dotMult(), spear.primaryMinFloor() * spear.dotMult(),
                        0.50f, false, true,
                        12.0 * spear.bossScale(), 0.068, (float) (42.0 * spear.bossScale()));
                primary.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, spear.dotDebuffDur() + 10, spear.dotAmp()));
                primary.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, spear.dotDebuffDur() + 20, spear.dotAmp()));
                primary.addEffect(new MobEffectInstance(MobEffects.GLOWING, 50, 0));
                double hitY = primary.getY() + primary.getBbHeight() * 0.55;
                level.sendParticles(DUST_CYAN, primary.getX(), hitY, primary.getZ(), 10, 0.45, 0.45, 0.45, 0.14);
                level.sendParticles(ParticleTypes.END_ROD, primary.getX(), hitY, primary.getZ(), 6, 0.35, 0.35, 0.35, 0.16);
            }

            for (UUID secId : spear.secondaryTargetIds()) {
                var secEnt = level.getEntity(secId);
                if (secEnt instanceof LivingEntity other && isValidTarget(caster, other)) {
                    dealCapstoneDamageWithFloor(caster, other,
                            spear.secondaryAdMult() * spear.dotMult(), spear.secondaryMinFloor() * spear.dotMult(),
                            0.45f, false, true,
                            8.0 * spear.bossScale(), 0.045, (float) (28.0 * spear.bossScale()));
                    other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, spear.dotDebuffDur() + 5, spear.dotAmp()));
                    double hitY = other.getY() + other.getBbHeight() * 0.55;
                    level.sendParticles(DUST_CYAN, other.getX(), hitY, other.getZ(), 6, 0.35, 0.35, 0.35, 0.12);
                }
            }
        }
    }

    private static void tickPendingAzureFinales(MinecraftServer server, long now) {
        if (PENDING_AZURE_FINALES.isEmpty()) return;
        List<PendingAzureFinaleImpact> ready = null;
        for (PendingAzureFinaleImpact finale : PENDING_AZURE_FINALES) {
            if (now >= finale.fireTick()) {
                PENDING_AZURE_FINALES.remove(finale);
                if (ready == null) ready = new ArrayList<>(2);
                ready.add(finale);
            }
        }
        if (ready == null) return;
        for (PendingAzureFinaleImpact finale : ready) {
            ServerPlayer caster = server.getPlayerList().getPlayer(finale.casterId());
            if (caster == null || !caster.isAlive()) continue;
            ServerLevel level = caster.serverLevel();
            if (!level.dimension().location().equals(finale.dim())) continue;

            Vec3 impactPos = finale.impactPos();
            double blastRad = finale.blastRad();
            double blastRadSq = blastRad * blastRad;
            AABB plungeBox = new AABB(impactPos, impactPos).inflate(blastRad, 7.0, blastRad);
            List<LivingEntity> victims = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, plungeBox,
                    e -> isValidTarget(caster, e) && horizontalDistSq(e.position(), impactPos) <= blastRadSq));

            LivingEntity primary = null;
            if (finale.focalTargetId() != null) {
                var ent = level.getEntity(finale.focalTargetId());
                if (ent instanceof LivingEntity living && isValidTarget(caster, living)
                        && horizontalDistSq(living.position(), impactPos) <= (blastRad + 2.0) * (blastRad + 2.0)) {
                    primary = living;
                    if (!victims.contains(living)) {
                        victims.add(living);
                    }
                }
            }

            int slowAmp = Math.min(2, finale.debuffAmp() + 1);
            for (LivingEntity target : victims) {
                boolean isImpaledPrimary = (target == primary);
                if (isImpaledPrimary) {
                    // Direct sky-spear impale + execution damage bonus scaling with missing HP!
                    double missingRatio = Mth.clamp(
                            1.0 - (target.getHealth() / Math.max(1.0, target.getMaxHealth())), 0.0, 1.0);
                    double execBonus = 1.0 + 0.35 * missingRatio;
                    dealCapstoneDamageWithFloor(caster, target,
                            5.2 * finale.finaleMult() * execBonus, 50.0 * finale.finaleMult() * execBonus,
                            0.58f, true, true,
                            28.0 * finale.bossScale(), 0.14, (float) (160.0 * finale.bossScale()));
                } else {
                    dealCapstoneDamageWithFloor(caster, target,
                            3.8 * finale.finaleMult(), 36.0 * finale.finaleMult(),
                            0.50f, false, true,
                            22.0 * finale.bossScale(), 0.11, (float) (125.0 * finale.bossScale()));
                }
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, finale.debuffDur(), slowAmp));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, finale.debuffDur() + 15, slowAmp));
                target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, finale.debuffDur(), finale.debuffAmp()));
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0));

                Vec3 out = new Vec3(target.getX() - impactPos.x, 0.0, target.getZ() - impactPos.z);
                double len = out.length();
                double hPush = (len > 0.25 && !isImpaledPrimary) ? (isBoss(target) ? 0.22 : 0.48) : 0.0;
                double vx = len > 0.25 ? (out.x / len) * hPush : 0.0;
                double vz = len > 0.25 ? (out.z / len) * hPush : 0.0;
                target.push(vx, isBoss(target) ? 0.26 : 0.62, vz);
                target.hurtMarked = true;
            }

            // Ground fissure shockwave debris & jade-cyan eruption particles at exact tick 6!
            spawnGroundDebris(level, impactPos.x, impactPos.y, impactPos.z, 36, 3.6, 0.42);
            level.sendParticles(DUST_CYAN, impactPos.x, impactPos.y + 0.6, impactPos.z, 28, 3.2, 0.5, 3.2, 0.18);
            level.sendParticles(ParticleTypes.CRIT, impactPos.x, impactPos.y + 0.8, impactPos.z, 20, 2.2, 0.8, 2.2, 0.28);
            level.sendParticles(ParticleTypes.EXPLOSION, impactPos.x, impactPos.y + 0.5, impactPos.z, 3, 1.4, 0.3, 1.4, 0.0);
        }
    }

    private static void tickAzureLotuses(MinecraftServer server, long now) {
        if (AZURE_LOTUSES.isEmpty()) return;
        for (ActiveAzureLotus domain : AZURE_LOTUSES) {
            ServerPlayer caster = server.getPlayerList().getPlayer(domain.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(domain.dim)) {
                AZURE_LOTUSES.remove(domain);
                continue;
            }
            ServerLevel level = caster.serverLevel();
            domain.ageTicks++;
            domain.ticksRemaining--;

            double rad = 8.0;
            AABB box = new AABB(domain.center, domain.center).inflate(rad, 5.5, rad);
            List<LivingEntity> inside = level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> isValidTarget(caster, e) && horizontalDistSq(e.position(), domain.center) <= rad * rad);

            PlayerSkillState domainSkillState = PlayerSkillController.getState(caster);
            double domainCurMana = domainSkillState != null ? domainSkillState.getCurrentMana() : 0.0;
            double domainMaxMana = domainSkillState != null ? domainSkillState.getMaxMana() : ManaScalingFormula.BASE_MANA_ANCHOR;
            double domainDotMult = ManaScalingFormula.computeDotPowerMult(domainCurMana, domainMaxMana);
            int domainDotAmp = ManaScalingFormula.computeDotDebuffAmplifier(domainCurMana, domainMaxMana);
            double domainBossScale = dotBossScale(domainCurMana, domainMaxMana);

            // Slow enemies inside domain
            if (domain.ageTicks % 10 == 1) {
                for (LivingEntity target : inside) {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, domainDotAmp > 0 ? 40 : 25, domainDotAmp));
                }
            }

            // Periodic spear-light strikes synced with exact +6t pierce impact!
            if (domain.ageTicks % 18 == 6 && !inside.isEmpty() && domain.ticksRemaining > AZURE_SPEAR_IMPACT_DELAY_TICKS) {
                LivingEntity priorityTarget = pickStrongestTarget(inside, domain.center);
                if (priorityTarget != null) {
                    float ang = (domain.swordIndex++ % 12) * (Mth.TWO_PI / 12.0f);
                    double sx = domain.center.x + Mth.cos(ang) * (rad * 0.86);
                    double sy = domain.center.y + 3.0;
                    double sz = domain.center.z + Mth.sin(ang) * (rad * 0.86);
                    double targetHitY = priorityTarget.getY() + priorityTarget.getBbHeight() * 0.55;
                    AnimeCapstoneVfxPacket.sendNear(level, priorityTarget.getX(), targetHitY, priorityTarget.getZ(),
                            new AnimeCapstoneVfxPacket(ID_AZURE_LOTUS_DOMAIN, AnimeCapstoneVfxPacket.STAGE_TICK, caster.getId(),
                                    sx, sy, sz,
                                    priorityTarget.getX(), targetHitY, priorityTarget.getZ(),
                                    (float) rad, AZURE_SPEAR_VFX_DURATION_TICKS, 1.0f));
                    if (PENDING_AZURE_SPEARS.size() < 128) {
                        PENDING_AZURE_SPEARS.add(new PendingAzureSpearImpact(
                                caster.getUUID(), priorityTarget.getUUID(), List.of(),
                                level.dimension().location(), now + AZURE_SPEAR_IMPACT_DELAY_TICKS,
                                domainDotMult, domainBossScale, domainDotAmp, domainDotAmp > 0 ? 45 : 30,
                                new Vec3(priorityTarget.getX(), targetHitY, priorityTarget.getZ()),
                                1.20, 12.0, 0.85, 8.0));
                    }
                }
            }

            // Grand Finale: Blazing Sky-Spear Plunge synced at +6t!
            if (domain.ticksRemaining <= 0) {
                scheduleAzureLotusFinale(caster, domain.center, rad, 6.5,
                        domainDotMult, domainBossScale, domainDotAmp, domainDotAmp > 0 ? 80 : 55, 1.15f);
                AZURE_LOTUSES.remove(domain);
            }
        }
    }

    // 11. EQUINOX FURY LOTUS (Xiao Yan)
    private static void executeEquinoxFuryLotus(ServerPlayer player, float powerScale,
                                                double spentMana, double maxMana) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        Vec3 dir = player.getLookAngle().normalize();
        double stepPerTick = lerpD(1.20, 1.70, t);
        Vec3 start = player.getEyePosition().add(dir.scale(1.2));
        Vec3 end = start.add(dir.scale(stepPerTick * EQUINOX_FLIGHT_TICKS));

        EQUINOX_LOTUSES.add(new ActiveEquinoxLotus(
                player.getUUID(), level.dimension().location(), start, dir, stepPerTick, powerScale, spentMana, maxMana));

        AnimeCapstoneVfxPacket.sendNear(level, start.x, start.y, start.z,
                new AnimeCapstoneVfxPacket(ID_EQUINOX_FURY_LOTUS, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        start.x, start.y, start.z, end.x, end.y, end.z,
                        lerpF(2.0f, 3.4f, t), EQUINOX_FLIGHT_TICKS, powerScale));
    }

    private static void tickEquinoxLotuses(MinecraftServer server) {
        if (EQUINOX_LOTUSES.isEmpty()) return;
        for (ActiveEquinoxLotus lotus : EQUINOX_LOTUSES) {
            ServerPlayer caster = server.getPlayerList().getPlayer(lotus.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(lotus.dim)) {
                EQUINOX_LOTUSES.remove(lotus);
                continue;
            }
            ServerLevel level = caster.serverLevel();
            double t = chargeT(lotus.powerScale);

            if (!lotus.stage1Detonated) {
                Vec3 next = lotus.pos.add(lotus.dir.scale(lotus.stepPerTick));
                HitResult hit = level.clip(new ClipContext(lotus.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
                boolean hitBlock = hit.getType() != HitResult.Type.MISS;
                if (hitBlock) {
                    next = hit.getLocation();
                }
                AABB sweep = new AABB(lotus.pos, next).inflate(1.25 + t * 0.6);
                boolean hitEntity = !level.getEntitiesOfClass(LivingEntity.class, sweep, e -> isValidTarget(caster, e)).isEmpty();
                lotus.pos = next;
                lotus.flightTicksRemaining--;

                if (hitBlock || hitEntity || lotus.flightTicksRemaining <= 0) {
                    lotus.stage1Detonated = true;
                    // Stage 1: Tight implosion pull
                    double pullRad = lerpD(6.5, 11.0, t);
                    double dmgScale = instantDamageScale(lotus.spentMana, lotus.maxMana);
                    double bScale = instantBossScale(lotus.spentMana, lotus.maxMana);
                    float pullPierce = instantPierce(0.22, lotus.spentMana, lotus.maxMana);
                    AABB pullBox = new AABB(lotus.pos, lotus.pos).inflate(pullRad, 5.0, pullRad);
                    for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, pullBox,
                            e -> isValidTarget(caster, e) && targetWithin(e, lotus.pos, pullRad))) {
                        dealCapstoneDamage(caster, target, 2.20 * dmgScale, pullPierce, false, true,
                                18.0 * bScale, 0.095, (float) (52.0 * bScale));
                        Vec3 toCenter = lotus.pos.subtract(target.position());
                        double d = Math.max(0.3, toCenter.length());
                        double pull = (isBoss(target) ? 0.30 : 1.0) * (1.0 + t * 0.45);
                        target.setDeltaMovement(toCenter.scale(pull / d).add(0.0, 0.14, 0.0));
                        target.hurtMarked = true;
                    }
                    AnimeCapstoneVfxPacket.sendNear(level, lotus.pos.x, lotus.pos.y, lotus.pos.z,
                            new AnimeCapstoneVfxPacket(ID_EQUINOX_FURY_LOTUS, AnimeCapstoneVfxPacket.STAGE_TICK, caster.getId(),
                                    lotus.pos.x, lotus.pos.y, lotus.pos.z, lotus.pos.x, lotus.pos.y, lotus.pos.z,
                                    (float) pullRad, 8, lotus.powerScale));
                }
            } else {
                lotus.stage2Countdown--;
                if (lotus.stage2Countdown <= 0) {
                    // Stage 2: Massive mana-scaled elemental detonation!
                    double blastRad = lerpD(10.5, 15.5, t);
                    double kbScale = 1.2 + t * 0.50;
                    double dmgScale = instantDamageScale(lotus.spentMana, lotus.maxMana);
                    double bScale = instantBossScale(lotus.spentMana, lotus.maxMana);
                    float blastPierce = instantPierce(0.38, lotus.spentMana, lotus.maxMana);
                    int debuffTier = instantDebuffTier(lotus.spentMana, lotus.maxMana);
                    AABB blastBox = new AABB(lotus.pos, lotus.pos).inflate(blastRad, 7.0, blastRad);
                    for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, blastBox,
                            e -> isValidTarget(caster, e) && targetWithin(e, lotus.pos, blastRad))) {
                        dealCapstoneDamageWithFloor(caster, target, 13.0 * dmgScale, 130.0 * dmgScale, blastPierce, false, true,
                                66.0 * bScale, 0.37, (float) (345.0 * bScale));
                        target.setSecondsOnFire(8);
                        target.addEffect(new MobEffectInstance(MobEffects.WITHER,
                                instantDebuffDur(110, lotus.spentMana, lotus.maxMana), debuffTier));
                        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                                instantDebuffDur(110, lotus.spentMana, lotus.maxMana), debuffTier));
                        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                                instantDebuffDur(85, lotus.spentMana, lotus.maxMana), debuffTier));
                        Vec3 out = target.position().subtract(lotus.pos);
                        double len = Math.max(0.3, out.length());
                        double kb = (isBoss(target) ? 0.52 : 1.40) * kbScale;
                        target.push(out.x / len * kb, (isBoss(target) ? 0.22 : 0.58), out.z / len * kb);
                        target.hurtMarked = true;
                    }
                    spawnGroundDebris(level, lotus.pos.x, lotus.pos.y, lotus.pos.z, 28, 3.6, 0.40);
                    level.sendParticles(ParticleTypes.FLAME, lotus.pos.x, lotus.pos.y + 1.0, lotus.pos.z, 32, 3.2, 1.4, 3.2, 0.26);
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, lotus.pos.x, lotus.pos.y + 1.1, lotus.pos.z, 22, 2.8, 1.2, 2.8, 0.22);
                    level.sendParticles(DUST_PINK, lotus.pos.x, lotus.pos.y + 1.0, lotus.pos.z, 16, 2.6, 1.0, 2.6, 0.18);
                    AnimeCapstoneVfxPacket.sendNear(level, lotus.pos.x, lotus.pos.y, lotus.pos.z,
                            new AnimeCapstoneVfxPacket(ID_EQUINOX_FURY_LOTUS, AnimeCapstoneVfxPacket.STAGE_FINALE, caster.getId(),
                                    lotus.pos.x, lotus.pos.y, lotus.pos.z, lotus.pos.x, lotus.pos.y, lotus.pos.z,
                                    (float) blastRad, 26, lotus.powerScale));
                    EQUINOX_LOTUSES.remove(lotus);
                }
            }
        }
    }

    // 12. SOVEREIGN ASTRAL AVATAR (Shi Hao/Wukong)
    private static void executeSovereignAstralAvatar(ServerPlayer player, long now) {
        ServerLevel level = player.serverLevel();
        SOVEREIGN_STATES.put(player.getUUID(), new SovereignState(now + SOVEREIGN_AVATAR_DURATION_TICKS));

        AttributeInstance kbAttr = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) {
            kbAttr.removeModifier(SOVEREIGN_KNOCKBACK_UUID);
            kbAttr.addTransientModifier(new AttributeModifier(
                    SOVEREIGN_KNOCKBACK_UUID, "duality_sovereign_kb_immune", 1.0,
                    AttributeModifier.Operation.ADDITION));
        }

        AnimeCapstoneVfxPacket.sendNear(level, player.getX(), player.getY(), player.getZ(),
                new AnimeCapstoneVfxPacket(ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        player.getX(), player.getY(), player.getZ(),
                        player.getX(), player.getY(), player.getZ(),
                        5.0f, 20, 1.0f));
        triggerSovereignActivationPulse(player, 5.0);
        AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_AURA_SYNC, player.getId(),
                player.getX(), player.getY(), player.getZ(),
                player.getX(), player.getY(), player.getZ(),
                1.2f, SOVEREIGN_AVATAR_DURATION_TICKS, 1.0f));
    }

    /** Synced golden bell-manifest shockwave pulse pushing nearby hostiles back on activation. */
    private static void triggerSovereignActivationPulse(ServerPlayer player, double rad) {
        ServerLevel level = player.serverLevel();
        PlayerSkillState skillState = PlayerSkillController.getState(player);
        double liveCur = skillState != null ? skillState.getCurrentMana() : 0.0;
        double liveMax = skillState != null ? skillState.getMaxMana() : ManaScalingFormula.BASE_MANA_ANCHOR;
        double dotMult = ManaScalingFormula.computeDotPowerMult(liveCur, liveMax);
        int dotAmp = ManaScalingFormula.computeDotDebuffAmplifier(liveCur, liveMax);
        double dBossScale = dotBossScale(liveCur, liveMax);

        Vec3 center = player.position();
        AABB box = new AABB(center, center).inflate(rad, 4.0, rad);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> isValidTarget(player, e) && horizontalDistSq(e.position(), center) <= rad * rad)) {
            dealCapstoneDamageWithFloor(player, target, 1.10 * dotMult, 12.0 * dotMult, 0.35f, false, true,
                    8.0 * dBossScale, 0.032, (float) (20.0 * dBossScale));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, dotAmp));
            Vec3 away = new Vec3(target.getX() - center.x, 0.0, target.getZ() - center.z);
            double len = Math.max(0.25, away.length());
            double kb = isBoss(target) ? 0.25 : 0.78;
            target.push(away.x / len * kb, 0.20, away.z / len * kb);
            target.hurtMarked = true;
        }
    }

    private static void tickBuffExpiries(MinecraftServer server, long now) {
        if (!ZONE_120_STATES.isEmpty()) {
            Iterator<Map.Entry<UUID, ZoneState>> it = ZONE_120_STATES.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, ZoneState> entry = it.next();
                if (now >= entry.getValue().expireTick) {
                    it.remove();
                    ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
                    if (p != null) {
                        clearZoneModifier(p);
                        AnimeCapstoneVfxPacket.sendTrackingAndSelf(p, new AnimeCapstoneVfxPacket(
                                ID_BLACK_FLASH, AnimeCapstoneVfxPacket.STAGE_AURA_SYNC, p.getId(),
                                p.getX(), p.getY(), p.getZ(), p.getX(), p.getY(), p.getZ(),
                                1.0f, 1, 0.0f));
                    }
                }
            }
        }

        if (!SOVEREIGN_STATES.isEmpty()) {
            Iterator<Map.Entry<UUID, SovereignState>> it = SOVEREIGN_STATES.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, SovereignState> entry = it.next();
                SovereignState state = entry.getValue();
                if (now >= state.expireTick) {
                    it.remove();
                    ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
                    if (p != null) {
                        clearSovereignModifier(p);
                        AnimeCapstoneVfxPacket.sendTrackingAndSelf(p, new AnimeCapstoneVfxPacket(
                                ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_AURA_SYNC, p.getId(),
                                p.getX(), p.getY(), p.getZ(), p.getX(), p.getY(), p.getZ(),
                                1.0f, 1, 0.0f));
                        if (p.isAlive() && !p.isSpectator()) {
                            unleashSovereignExpiryBurst(p, state.storedMitigatedDamage);
                        }
                    }
                }
            }
        }
    }

    private static void unleashSovereignExpiryBurst(ServerPlayer player, float storedDamage) {
        unleashSovereignExpiryBurst(player, storedDamage, 0.0);
    }

    private static void unleashSovereignExpiryBurst(ServerPlayer player, float storedDamage, double totalManaSpent) {
        ServerLevel level = player.serverLevel();
        PlayerSkillState skillState = PlayerSkillController.getState(player);
        double liveCur = skillState != null ? skillState.getCurrentMana() : 0.0;
        double liveMax = skillState != null ? skillState.getMaxMana() : ManaScalingFormula.BASE_MANA_ANCHOR;
        double finaleMult = totalManaSpent > 0.0
                ? computeToggleFinaleMult(liveCur, totalManaSpent, liveMax)
                : ManaScalingFormula.computeDotPowerMult(liveCur, liveMax);
        int dotAmp = Math.max(
                ManaScalingFormula.computeDotDebuffAmplifier(liveCur, liveMax),
                ManaScalingFormula.computeDotDebuffAmplifier(totalManaSpent, liveMax));
        double dBossScale = totalManaSpent > 0.0
                ? computeToggleFinaleBossScale(liveCur, totalManaSpent, liveMax)
                : dotBossScale(liveCur, liveMax);
        int finaleDur = dotAmp > 0 ? 90 : 60;

        Vec3 center = player.position();
        double rad = 10.5;
        double baseAd = Mth.clamp(player.getAttributeValue(Attributes.ATTACK_DAMAGE), 9.0, 40.0);
        double effectiveMult = (3.2 + (storedDamage / Math.max(4.0, baseAd))) * finaleMult;

        AABB box = new AABB(center, center).inflate(rad, 5.0, rad);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> isValidTarget(player, e) && horizontalDistSq(e.position(), center) <= rad * rad)) {
            dealCapstoneDamageWithFloor(player, target, effectiveMult, (28.0 + storedDamage * 0.60) * finaleMult, 0.45f, false, true,
                    20.0 * dBossScale, 0.16, (float) (115.0 * dBossScale));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, finaleDur, dotAmp));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, finaleDur + 15, dotAmp));
            Vec3 away = new Vec3(target.getX() - center.x, 0.0, target.getZ() - center.z);
            double len = Math.max(0.25, away.length());
            double kb = isBoss(target) ? 0.56 : 1.38;
            target.push(away.x / len * kb, isBoss(target) ? 0.22 : 0.54, away.z / len * kb);
            target.hurtMarked = true;
        }

        AnimeCapstoneVfxPacket.sendNear(level, center.x, center.y, center.z,
                new AnimeCapstoneVfxPacket(ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_FINALE, player.getId(),
                        center.x, center.y, center.z, center.x, center.y, center.z,
                        10.5f, 24, 1.35f));
    }

    // ===== ACTIVE STATE COMBAT HOOKS (Zone 120% & Sovereign Avatar) =====

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        DamageSource source = event.getSource();
        if (victim == null || source == null || victim.level().isClientSide()) return;
        if (event.getAmount() <= 0.0f) return;

        // Sovereign Golden Bell Shield: TRUE 65% DR + stores 60% mitigated + blasts back attackers!
        if (victim instanceof ServerPlayer defender && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            SovereignState sov = SOVEREIGN_STATES.get(defender.getUUID());
            if (sov != null) {
                float original = event.getAmount();
                float reduced = original * 0.35f;
                float mitigated = original - reduced;
                sov.storedMitigatedDamage = Math.min(SOVEREIGN_STORED_DMG_CAP,
                        sov.storedMitigatedDamage + mitigated * 0.60f);
                event.setAmount(reduced);
                if (defender.isOnFire()) {
                    defender.clearFire();
                }

                // Bell shockwave retaliation against attacker (throttled cleanly to 8 ticks)
                long now = defender.serverLevel().getServer().overworld().getGameTime();
                if (!Boolean.TRUE.equals(IN_CAPSTONE_DAMAGE.get()) && now >= sov.nextReflectTick
                        && source.getEntity() instanceof LivingEntity attacker && isValidTarget(defender, attacker)) {
                    sov.nextReflectTick = now + 8;
                    PlayerSkillState defState = PlayerSkillController.getState(defender);
                    double liveCur = defState != null ? defState.getCurrentMana() : 0.0;
                    double liveMax = defState != null ? defState.getMaxMana() : ManaScalingFormula.BASE_MANA_ANCHOR;
                    double dotMult = ManaScalingFormula.computeDotPowerMult(liveCur, liveMax);
                    int dotAmp = ManaScalingFormula.computeDotDebuffAmplifier(liveCur, liveMax);
                    double dBossScale = dotBossScale(liveCur, liveMax);
                    int dur = dotAmp > 0 ? 60 : 40;
                    dealCapstoneDamageWithFloor(defender, attacker, 0.95 * dotMult, 11.0 * dotMult, 0.36f, false, true,
                            8.0 * dBossScale, 0.028, (float) (18.0 * dBossScale));
                    attacker.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, dur + 10, dotAmp));
                    attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dur, dotAmp));
                    Vec3 away = attacker.position().subtract(defender.position());
                    double len = Math.max(0.25, Math.hypot(away.x, away.z));
                    double kb = isBoss(attacker) ? 0.32 : 0.96;
                    attacker.push(away.x / len * kb, 0.24, away.z / len * kb);
                    attacker.hurtMarked = true;
                    AnimeCapstoneVfxPacket.sendNear(defender.serverLevel(), defender.getX(), defender.getY(), defender.getZ(),
                            new AnimeCapstoneVfxPacket(ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_TICK, defender.getId(),
                                    defender.getX(), defender.getY(), defender.getZ(),
                                    attacker.getX(), defender.getY(), attacker.getZ(),
                                    5.5f, 10, 1.15f));
                }
            }
        }

        // Prevent infinite recursion when capstone code itself deals damage
        if (Boolean.TRUE.equals(IN_CAPSTONE_DAMAGE.get())) {
            return;
        }

        // Outgoing player hooks
        if (source.getEntity() instanceof ServerPlayer attacker && victim != attacker) {
            // Zone 120%: +22% outgoing damage
            if (isZone120Active(attacker.getUUID())) {
                event.setAmount(event.getAmount() * 1.22f);
            }

            // Sovereign Avatar: outgoing melee swings send wide golden seismic cone waves forward
            if (source.getDirectEntity() == attacker) {
                SovereignState sov = SOVEREIGN_STATES.get(attacker.getUUID());
                if (sov != null) {
                    long now = attacker.serverLevel().getServer().overworld().getGameTime();
                    if (now >= sov.nextWaveTick) {
                        sov.nextWaveTick = now + 6;
                        fireSovereignSeismicWave(attacker, victim);
                    }
                }
            }
        }
    }

    private static void fireSovereignSeismicWave(ServerPlayer player, LivingEntity primaryVictim) {
        ServerLevel level = player.serverLevel();
        PlayerSkillState skillState = PlayerSkillController.getState(player);
        double liveCur = skillState != null ? skillState.getCurrentMana() : 0.0;
        double liveMax = skillState != null ? skillState.getMaxMana() : ManaScalingFormula.BASE_MANA_ANCHOR;
        double dotMult = ManaScalingFormula.computeDotPowerMult(liveCur, liveMax);
        int dotAmp = ManaScalingFormula.computeDotDebuffAmplifier(liveCur, liveMax);
        double dBossScale = dotBossScale(liveCur, liveMax);
        int dur = dotAmp > 0 ? 55 : 35;

        Vec3 hDir = horizontalLook(player);
        Vec3 origin = player.position().add(0.0, 0.9, 0.0);

        List<LivingEntity> coneTargets = findConeTargets(player, origin, hDir, 9.0, 0.45);
        for (LivingEntity target : coneTargets) {
            if (target == primaryVictim) continue;
            dealCapstoneDamageWithFloor(player, target, 1.15 * dotMult, 13.0 * dotMult, 0.38f, false, true,
                    9.0 * dBossScale, 0.036, (float) (22.0 * dBossScale));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dur, dotAmp));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, dur + 10, dotAmp));
            double kb = isBoss(target) ? 0.28 : 0.72;
            target.push(hDir.x * kb, 0.18, hDir.z * kb);
            target.hurtMarked = true;
        }

        Vec3 aimAhead = player.position().add(hDir.scale(4.5));
        AnimeCapstoneVfxPacket.sendNear(level, player.getX(), player.getY(), player.getZ(),
                new AnimeCapstoneVfxPacket(ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_TICK, player.getId(),
                        player.getX(), player.getY(), player.getZ(),
                        aimAhead.x, player.getY(), aimAhead.z,
                        9.0f, 12, 1.25f));
    }

    // ===== LIFECYCLE CLEANUP =====

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearPlayerTransientState(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            UUID id = player.getUUID();
            PENDING_CASTS.remove(id);
            if (ACTIVE_TOGGLES.containsKey(id)) {
                deactivateToggle(player, false, false);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearPlayerTransientState(player);
        }
    }

    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        MinecraftServer server = event.getServer();
        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                clearZoneModifier(player);
                clearSovereignModifier(player);
            }
        }
        PENDING_CASTS.clear();
        ACTIVE_TOGGLES.clear();
        ZONE_120_STATES.clear();
        SOVEREIGN_STATES.clear();
        DELAYED_CUTS.clear();
        PENDING_AZURE_SPEARS.clear();
        PENDING_AZURE_FINALES.clear();
        CONQUEROR_WAVES.clear();
        HOLLOW_COLLAPSES.clear();
        GETSUGA_WAVES.clear();
        SENBONZAKURAS.clear();
        RASENSHURIKENS.clear();
        SOLAR_JUDGMENTS.clear();
        AZURE_LOTUSES.clear();
        EQUINOX_LOTUSES.clear();
    }

    public static void clearPlayerTransientState(@Nullable ServerPlayer player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUUID();
        PENDING_CASTS.remove(id);
        ACTIVE_TOGGLES.remove(id);
        ZONE_120_STATES.remove(id);
        SOVEREIGN_STATES.remove(id);
        DELAYED_CUTS.removeIf(cut -> id.equals(cut.casterId()) || id.equals(cut.victimId()));
        PENDING_AZURE_SPEARS.removeIf(s -> id.equals(s.casterId()));
        PENDING_AZURE_FINALES.removeIf(f -> id.equals(f.casterId()));
        CONQUEROR_WAVES.removeIf(w -> id.equals(w.casterId));
        clearZoneModifier(player);
        clearSovereignModifier(player);
        if (player.connection != null) {
            AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                    ID_BLACK_FLASH, AnimeCapstoneVfxPacket.STAGE_AURA_SYNC, player.getId(),
                    player.getX(), player.getY(), player.getZ(), player.getX(), player.getY(), player.getZ(),
                    1.0f, 1, 0.0f));
            AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                    ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_AURA_SYNC, player.getId(),
                    player.getX(), player.getY(), player.getZ(), player.getX(), player.getY(), player.getZ(),
                    1.0f, 1, 0.0f));
            SkillTreeManager.syncToClient(player);
        }
    }

    private static void clearZoneModifier(ServerPlayer player) {
        AttributeInstance atkSpd = player.getAttribute(Attributes.ATTACK_SPEED);
        if (atkSpd != null) {
            atkSpd.removeModifier(ZONE_120_ATTACK_SPEED_UUID);
        }
    }

    private static void clearSovereignModifier(ServerPlayer player) {
        AttributeInstance kbAttr = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) {
            kbAttr.removeModifier(SOVEREIGN_KNOCKBACK_UUID);
        }
    }

    // ===== COMBAT, TARGETING & COLLISION HELPERS =====

    private static boolean isValidTarget(ServerPlayer caster, @Nullable LivingEntity entity) {
        if (entity == null || entity == caster || !entity.isAlive() || entity.isSpectator() || entity.isInvulnerable()) {
            return false;
        }
        if (entity instanceof Player p && (p.isCreative() || p.isSpectator())) {
            return false;
        }
        if (caster.isAlliedTo(entity)) {
            return false;
        }
        if (entity instanceof OwnableEntity own && caster.getUUID().equals(own.getOwnerUUID())) {
            return false;
        }
        return true;
    }

    private static boolean isBoss(LivingEntity entity) {
        return BossAPI.isBoss(entity) || entity.getMaxHealth() >= 150.0f;
    }

    @Nullable
    private static LivingEntity pickStrongestTarget(List<LivingEntity> candidates) {
        return pickStrongestTarget(candidates, null);
    }

    @Nullable
    private static LivingEntity pickStrongestTarget(List<LivingEntity> candidates, @Nullable Vec3 referencePos) {
        if (candidates.isEmpty()) return null;
        Comparator<LivingEntity> cmp = Comparator
                .comparingInt((LivingEntity e) -> isBoss(e) ? 1 : 0)
                .thenComparingDouble(LivingEntity::getMaxHealth)
                .thenComparingDouble(LivingEntity::getHealth);
        if (referencePos != null) {
            cmp = cmp.thenComparingDouble(e -> -horizontalDistSq(e.position(), referencePos));
        }
        return candidates.stream().max(cmp).orElse(null);
    }

    /**
     * Boss-fair armor-piercing damage helper with re-entrancy protection and optional shield bypass.
     */
    private static void dealCapstoneDamage(ServerPlayer attacker, LivingEntity target,
                                           double adMultiplier, float armorPierce,
                                           boolean ignoreShield, boolean resetIframes,
                                           double bossBonusMax, double bossHpFractionCap, float bossHardCap) {
        dealCapstoneDamageWithFloor(attacker, target, adMultiplier, 0.0, armorPierce,
                ignoreShield, resetIframes, bossBonusMax, bossHpFractionCap, bossHardCap);
    }

    private static void dealCapstoneDamageWithFloor(ServerPlayer attacker, LivingEntity target,
                                                    double adMultiplier, double minBaseFloor, float armorPierce,
                                                    boolean ignoreShield, boolean resetIframes,
                                                    double bossBonusMax, double bossHpFractionCap, float bossHardCap) {
        if (!isValidTarget(attacker, target)) return;

        double baseAd = Mth.clamp(attacker.getAttributeValue(Attributes.ATTACK_DAMAGE), 9.0, 40.0);
        // 20-node Capstone balance reward: +35% output to match buffed bosses & 44 SP climb
        double total = Math.max(baseAd * adMultiplier, minBaseFloor) * 1.35;

        if (isBoss(target)) {
            total += Math.min(bossBonusMax * 1.35, target.getMaxHealth() * 0.02);
            double fractionCap = target.getMaxHealth() * Math.min(0.45, bossHpFractionCap * 1.25);
            double cap = Math.max(8.0, Math.min(bossHardCap * 1.35, fractionCap));
            total = Math.min(total, cap);
        }

        float dmg = (float) Math.max(1.0, total);
        float pierce = Mth.clamp(armorPierce, 0.0f, 1.0f);
        float physPart = dmg * (1.0f - pierce);
        float truePart = dmg * pierce;

        if (ignoreShield && target instanceof Player defender && defender.isBlocking()) {
            defender.disableShield(true);
        }

        Boolean prev = IN_CAPSTONE_DAMAGE.get();
        IN_CAPSTONE_DAMAGE.set(Boolean.TRUE);
        try {
            int savedIframes = target.invulnerableTime;
            if (resetIframes) {
                target.invulnerableTime = 0;
            }
            if (physPart > 0.05f) {
                target.hurt(attacker.serverLevel().damageSources().playerAttack(attacker), physPart);
            }
            if (truePart > 0.05f && target.isAlive()) {
                DualityDamageTypes.strike(target, attacker, truePart);
            }
            if (resetIframes && target.isAlive()) {
                target.invulnerableTime = Math.max(savedIframes, 2);
            }
            attacker.serverLevel().sendParticles(ParticleTypes.CRIT,
                    target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    4, 0.25, 0.25, 0.25, 0.12);
        } finally {
            IN_CAPSTONE_DAMAGE.set(prev);
        }
    }

    /**
     * Collects valid targets along the dash corridor ({@code origin -> end}, horizontal radius
     * {@code corridorWidth}) UNION a forward cone starting at {@code end}, deduplicated.
     * Prevents dash-based skills like Heavenly Flash & Black Flash from teleporting past enemies!
     */
    private static List<LivingEntity> findDashCorridorAndConeTargets(ServerPlayer caster,
                                                                       Vec3 origin,
                                                                       Vec3 end,
                                                                       Vec3 forwardDir,
                                                                       double corridorWidth,
                                                                       double coneRange,
                                                                       double minDot) {
        ServerLevel level = caster.serverLevel();
        AABB corridor = new AABB(origin, end).inflate(corridorWidth, 3.2, corridorWidth);
        List<LivingEntity> result = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, corridor,
                cand -> isValidTarget(caster, cand)
                        && distanceToSegmentHorizontal(cand.position(), origin, end) <= corridorWidth)) {
            if (seen.add(e.getId())) {
                result.add(e);
            }
        }
        for (LivingEntity e : findConeTargets(caster, end.add(0.0, 0.9, 0.0), forwardDir, coneRange, minDot)) {
            if (seen.add(e.getId())) {
                result.add(e);
            }
        }
        return result;
    }

    private static List<LivingEntity> findConeTargets(ServerPlayer caster, Vec3 origin, Vec3 forwardDir,
                                                      double range, double minDot) {
        ServerLevel level = caster.serverLevel();
        AABB box = new AABB(origin, origin).inflate(range, 3.2, range);
        double rangeSq = range * range;
        return level.getEntitiesOfClass(LivingEntity.class, box, e -> {
            if (!isValidTarget(caster, e)) return false;
            Vec3 to = new Vec3(e.getX() - origin.x, 0.0, e.getZ() - origin.z);
            double distSq = to.lengthSqr();
            if (distSq > rangeSq) return false;
            if (distSq < 1.3 * 1.3) return true; // Point-blank always connects
            double dist = Math.sqrt(distSq);
            double dot = (to.x / dist) * forwardDir.x + (to.z / dist) * forwardDir.z;
            return dot >= minDot;
        });
    }

    private static Vec3 horizontalLook(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        double len = Math.hypot(look.x, look.z);
        if (len < 1.0e-4) {
            float rad = player.getYRot() * Mth.DEG_TO_RAD;
            return new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad));
        }
        return new Vec3(look.x / len, 0.0, look.z / len);
    }

    /**
     * Collision-safe horizontal dash/lunge with 0.55b and 1.05b step-up forgiveness, preserving camera orientation.
     */
    private static Vec3 moveCollisionSafe(ServerPlayer player, double dirX, double dirZ, double distance) {
        ServerLevel level = player.serverLevel();
        Vec3 start = player.position();
        if (distance <= 0.05) return start;

        int steps = Math.max(4, (int) Math.ceil(distance / 0.30));
        double stepLen = distance / steps;
        double stepX = dirX * stepLen;
        double stepZ = dirZ * stepLen;

        double curX = start.x;
        double curY = start.y;
        double curZ = start.z;
        AABB box = player.getBoundingBox();

        for (int i = 0; i < steps; i++) {
            AABB nextBox = box.move(stepX, 0.0, stepZ);
            if (level.noCollision(player, nextBox)) {
                box = nextBox;
                curX += stepX;
                curZ += stepZ;
                continue;
            }
            double steppedY = findSafeStepUp(level, player, box, stepX, stepZ);
            if (steppedY > 0.0) {
                box = box.move(stepX, steppedY, stepZ);
                curX += stepX;
                curY += steppedY;
                curZ += stepZ;
            } else {
                break;
            }
        }

        float savedFall = player.fallDistance;
        player.setPos(curX, curY, curZ);
        if (player.connection != null) {
            player.connection.teleport(curX, curY, curZ, player.getYRot(), player.getXRot(), RelativeMovement.ROTATION);
        }
        player.fallDistance = savedFall;
        player.setDeltaMovement(dirX * 0.22, Math.max(0.0, player.getDeltaMovement().y * 0.25), dirZ * 0.22);
        player.hurtMarked = true;
        return new Vec3(curX, curY, curZ);
    }

    private static double findSafeStepUp(ServerLevel level, ServerPlayer player,
                                         AABB box, double stepX, double stepZ) {
        double[] heights = {0.55, 1.05};
        for (double dy : heights) {
            if (level.noCollision(player, box.move(0.0, dy, 0.0))
                    && level.noCollision(player, box.move(stepX, dy, stepZ))) {
                return dy;
            }
        }
        return 0.0;
    }

    private static double horizontalDistSq(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    private static boolean targetWithin(LivingEntity e, Vec3 center, double radius) {
        return e.position().add(0.0, e.getBbHeight() * 0.5, 0.0).distanceToSqr(center) <= radius * radius;
    }

    private static double distanceToSegmentHorizontal(Vec3 p, Vec3 a, Vec3 b) {
        double abx = b.x - a.x;
        double abz = b.z - a.z;
        double abLenSq = abx * abx + abz * abz;
        if (abLenSq < 1.0e-6) {
            return Math.hypot(p.x - a.x, p.z - a.z);
        }
        double t = Mth.clamp(((p.x - a.x) * abx + (p.z - a.z) * abz) / abLenSq, 0.0, 1.0);
        double projX = a.x + abx * t;
        double projZ = a.z + abz * t;
        return Math.hypot(p.x - projX, p.z - projZ);
    }
}
