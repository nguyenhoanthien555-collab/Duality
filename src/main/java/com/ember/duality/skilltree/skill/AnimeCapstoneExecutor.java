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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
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

    private static final int ZONE_120_DURATION_TICKS = 160;
    private static final int SOVEREIGN_AVATAR_DURATION_TICKS = 200;
    private static final int HEAVENLY_DELAYED_CUT_TICKS = 6;
    private static final float SOVEREIGN_STORED_DMG_CAP = 36.0f;

    // Hold-V (HOLD_CHARGE) constants
    public static final double HOLD_MIN_START_MANA = 18.0;
    public static final double HOLD_INITIAL_MANA = 12.0;
    public static final int HOLD_MAX_TICKS = 100;
    public static final float HOLD_INTERRUPT_DAMAGE = 12.0f;

    // Toggle-V (TOGGLE_DRAIN) constants
    public static final double TOGGLE_MIN_START_MANA = 20.0;
    public static final double TOGGLE_INITIAL_MANA = 10.0;
    public static final int TOGGLE_CANCEL_COOLDOWN_TICKS = 120;

    private record SkillTiming(int durationTicks, int climaxTick) {}

    private static final Map<String, SkillTiming> TIMINGS = Map.ofEntries(
            Map.entry(ID_BLACK_FLASH, new SkillTiming(34, 19)),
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

    private record PendingCast(UUID playerId, String branchId, ResourceLocation dim, long fireTick, float powerScale) {}

    private static final class HoldChargeState {
        final UUID playerId;
        final String branchId;
        final ResourceLocation dim;
        int heldTicks;
        double manaSpent;
        float powerScale;
        HoldChargeState(UUID playerId, String branchId, ResourceLocation dim) {
            this.playerId = playerId;
            this.branchId = branchId;
            this.dim = dim;
            this.heldTicks = 0;
            this.manaSpent = HOLD_INITIAL_MANA;
            this.powerScale = 1.0f;
        }
    }

    private static final class ActiveToggleState {
        final UUID playerId;
        final String branchId;
        final ResourceLocation dim;
        final double drainPerTick;
        Vec3 anchorPos;
        int ageTicks;
        int swordIndex;
        ActiveToggleState(UUID playerId, String branchId, ResourceLocation dim, double drainPerTick, Vec3 anchorPos) {
            this.playerId = playerId;
            this.branchId = branchId;
            this.dim = dim;
            this.drainPerTick = drainPerTick;
            this.anchorPos = anchorPos;
        }
    }

    private record DelayedCut(UUID casterId, UUID victimId, ResourceLocation dim, long fireTick,
                              double adMultiplier, double bossHpFractionCap, float bossCap, float powerScale) {}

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
        SovereignState(long expireTick) {
            this.expireTick = expireTick;
        }
    }

    private static final class ActiveHollowCollapse {
        final UUID casterId;
        final ResourceLocation dim;
        Vec3 pos;
        final Vec3 dir;
        final float powerScale;
        int ticksRemaining;
        int ageTicks;
        int solidBlockHits;
        ActiveHollowCollapse(UUID casterId, ResourceLocation dim, Vec3 start, Vec3 dir, float powerScale) {
            this.casterId = casterId;
            this.dim = dim;
            this.pos = start;
            this.dir = dir;
            this.powerScale = powerScale;
            this.ticksRemaining = 28;
        }
    }

    private static final class ActiveGetsugaWave {
        final UUID casterId;
        final ResourceLocation dim;
        Vec3 pos;
        final Vec3 dir;
        final double stepPerTick;
        final float powerScale;
        int ticksRemaining;
        final Set<Integer> hitIds = new HashSet<>();
        ActiveGetsugaWave(UUID casterId, ResourceLocation dim, Vec3 start, Vec3 dir, double stepPerTick, int ticks, float powerScale) {
            this.casterId = casterId;
            this.dim = dim;
            this.pos = start;
            this.dir = dir;
            this.stepPerTick = stepPerTick;
            this.powerScale = powerScale;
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
        final float powerScale;
        boolean vortexActive;
        int flightTicksRemaining;
        int vortexTicksRemaining;
        int vortexAge;
        ActiveRasenshuriken(UUID casterId, ResourceLocation dim, Vec3 start, Vec3 dir, float powerScale) {
            this.casterId = casterId;
            this.dim = dim;
            this.pos = start;
            this.dir = dir;
            this.powerScale = powerScale;
            this.flightTicksRemaining = 16;
            this.vortexTicksRemaining = 40;
        }
    }

    private static final class ActiveSolarJudgment {
        final UUID casterId;
        final ResourceLocation dim;
        final float powerScale;
        int pulsesRemaining;
        int tickCooldown;
        final Set<Integer> uniqueHitIds = new HashSet<>();
        ActiveSolarJudgment(UUID casterId, ResourceLocation dim, float powerScale) {
            this.casterId = casterId;
            this.dim = dim;
            this.powerScale = powerScale;
            this.pulsesRemaining = 6;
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
        final float powerScale;
        boolean stage1Detonated;
        int flightTicksRemaining;
        int stage2Countdown;
        ActiveEquinoxLotus(UUID casterId, ResourceLocation dim, Vec3 start, Vec3 dir, float powerScale) {
            this.casterId = casterId;
            this.dim = dim;
            this.pos = start;
            this.dir = dir;
            this.powerScale = powerScale;
            this.flightTicksRemaining = 15;
            this.stage2Countdown = 8;
        }
    }

    private static final Map<UUID, PendingCast> PENDING_CASTS = new ConcurrentHashMap<>();
    private static final Map<UUID, HoldChargeState> HOLD_CHARGES = new ConcurrentHashMap<>();
    private static final Map<UUID, ActiveToggleState> ACTIVE_TOGGLES = new ConcurrentHashMap<>();
    private static final Map<UUID, ZoneState> ZONE_120_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, SovereignState> SOVEREIGN_STATES = new ConcurrentHashMap<>();
    private static final List<DelayedCut> DELAYED_CUTS = new ArrayList<>();
    private static final List<ActiveHollowCollapse> HOLLOW_COLLAPSES = new ArrayList<>();
    private static final List<ActiveGetsugaWave> GETSUGA_WAVES = new ArrayList<>();
    private static final List<ActiveSenbonzakura> SENBONZAKURAS = new ArrayList<>();
    private static final List<ActiveRasenshuriken> RASENSHURIKENS = new ArrayList<>();
    private static final List<ActiveSolarJudgment> SOLAR_JUDGMENTS = new ArrayList<>();
    private static final List<ActiveAzureLotus> AZURE_LOTUSES = new ArrayList<>();
    private static final List<ActiveEquinoxLotus> EQUINOX_LOTUSES = new ArrayList<>();

    private static final ThreadLocal<Boolean> IN_CAPSTONE_DAMAGE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private AnimeCapstoneExecutor() {}

    // ===== PURE HOLD-CHARGE SCALING MATH =====

    /**
     * Monotonic mana-to-power scaling curve for {@code HOLD_CHARGE} Capstones:
     * {@code 1.0f} on quick tap up to {@code 2.4f} on a full 220+ mana charge.
     */
    public static float computeHoldPowerScale(double manaSpent) {
        if (!Double.isFinite(manaSpent) || manaSpent <= HOLD_INITIAL_MANA) {
            return 1.0f;
        }
        float bonus = (float) Math.min(1.4, Math.sqrt(Math.max(0.0, manaSpent - HOLD_INITIAL_MANA)) * 0.095);
        return 1.0f + bonus;
    }

    /**
     * Per-tick mana drain rate while holding {@code V} ({@code >= 1.75/t = 35 mana/s}, scaling
     * smoothly with max mana for ~4.5s full-pool dumps).
     */
    public static double computeHoldDrainPerTick(double maxMana) {
        double safeMax = Double.isFinite(maxMana) ? maxMana : 100.0;
        return Math.max(1.75, safeMax * 0.011);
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

    // ===== EXACT SHARED PUBLIC API =====

    /**
     * Starts a mana-draining Hold-V charge for one of the 9 {@code HOLD_CHARGE} burst Capstones.
     */
    public static boolean startHoldCharge(@Nullable ServerPlayer player, @Nullable String branchId) {
        if (player == null || branchId == null || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (ReactionStateManager.isFrozen(player)) {
            return false;
        }
        AnimeBranchId branch = AnimeBranchId.byId(branchId);
        SkillTiming timing = TIMINGS.get(branchId);
        if (branch == null || timing == null || branch.castMode() != AnimeBranchId.CastMode.HOLD_CHARGE) {
            return false;
        }
        UUID id = player.getUUID();
        if (HOLD_CHARGES.containsKey(id) || ACTIVE_TOGGLES.containsKey(id) || PENDING_CASTS.containsKey(id)) {
            return false;
        }
        if (SkillTreeManager.get(player).getUltimateCooldownTicks() > 0) {
            return false;
        }

        PlayerSkillState skillState = PlayerSkillController.getState(player);
        if (skillState == null || skillState.getCurrentMana() < HOLD_MIN_START_MANA) {
            return false;
        }

        skillState.setCurrentMana(Math.max(0.0, skillState.getCurrentMana() - HOLD_INITIAL_MANA));
        PlayerSkillController.syncToClient(player);

        HOLD_CHARGES.put(id, new HoldChargeState(id, branchId, player.serverLevel().dimension().location()));

        S2CAnimeAnimPacket.sendToTrackingAndSelf(player, branchId,
                timing.durationTicks(), timing.climaxTick(), S2CAnimeAnimPacket.MODE_CHARGE_HOLD, 1.0f);
        AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                branchId, AnimeCapstoneVfxPacket.STAGE_WINDUP, player.getId(),
                player.getX(), player.getY(), player.getZ(),
                player.getX(), player.getY(), player.getZ(),
                1.8f, 16, 1.0f));
        SkillTreeManager.syncToClient(player);
        return true;
    }

    /**
     * Releases an active Hold-V charge and immediately unleashes the mana-scaled Capstone climax.
     */
    public static boolean releaseHoldCharge(@Nullable ServerPlayer player) {
        if (player == null) {
            return false;
        }
        HoldChargeState hold = HOLD_CHARGES.remove(player.getUUID());
        if (hold == null) {
            return false;
        }
        SkillTiming timing = TIMINGS.get(hold.branchId);
        if (!player.isAlive() || player.isSpectator() || ReactionStateManager.isFrozen(player) || timing == null) {
            if (player.connection != null) {
                S2CAnimeAnimPacket.sendToTrackingAndSelf(player, hold.branchId,
                        timing != null ? timing.durationTicks() : 20,
                        timing != null ? timing.climaxTick() : 10,
                        S2CAnimeAnimPacket.MODE_CANCEL, 1.0f);
                SkillTreeManager.syncToClient(player);
            }
            return false;
        }

        PlayerSkillController.syncToClient(player);
        float powerScale = hold.powerScale;
        AnimeBranchId branch = AnimeBranchId.byId(hold.branchId);
        if (branch != null) {
            SkillTreeManager.applyCapstoneCooldown(player, branch.cooldownTicks());
        } else {
            SkillTreeManager.syncToClient(player);
        }

        S2CAnimeAnimPacket.sendToTrackingAndSelf(player, hold.branchId,
                timing.durationTicks(), timing.climaxTick(), S2CAnimeAnimPacket.MODE_CLIMAX_RELEASE, powerScale);

        long now = player.serverLevel().getServer().overworld().getGameTime();
        executeClimax(player, hold.branchId, now, powerScale);
        return true;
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
            deactivateToggle(player, true);
            return true;
        }

        if (!player.isAlive() || player.isSpectator() || ReactionStateManager.isFrozen(player)) {
            return false;
        }
        if (HOLD_CHARGES.containsKey(id) || PENDING_CASTS.containsKey(id)) {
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
        if (skillState == null || skillState.getCurrentMana() < TOGGLE_MIN_START_MANA) {
            return false;
        }

        skillState.setCurrentMana(Math.max(0.0, skillState.getCurrentMana() - TOGGLE_INITIAL_MANA));
        PlayerSkillController.syncToClient(player);

        ServerLevel level = player.serverLevel();
        double drainPerTick = Math.max(0.1, branch.drainManaPerSec() / 20.0);
        Vec3 anchor = ID_SENBONZAKURA_BLOOM.equals(branchId)
                ? player.position().add(horizontalLook(player).scale(2.0))
                : player.position();
        ACTIVE_TOGGLES.put(id, new ActiveToggleState(
                id, branchId, level.dimension().location(), drainPerTick, anchor));

        S2CAnimeAnimPacket.sendToTrackingAndSelf(player, branchId,
                timing.durationTicks(), timing.climaxTick(), S2CAnimeAnimPacket.MODE_NORMAL, 1.0f);

        switch (branchId) {
            case ID_SENBONZAKURA_BLOOM -> AnimeCapstoneVfxPacket.sendNear(level, anchor.x, anchor.y, anchor.z,
                    new AnimeCapstoneVfxPacket(ID_SENBONZAKURA_BLOOM, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                            anchor.x, anchor.y, anchor.z, anchor.x, anchor.y, anchor.z,
                            7.0f, 40, 1.15f));
            case ID_AZURE_LOTUS_DOMAIN -> AnimeCapstoneVfxPacket.sendNear(level, anchor.x, anchor.y, anchor.z,
                    new AnimeCapstoneVfxPacket(ID_AZURE_LOTUS_DOMAIN, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                            anchor.x, anchor.y, anchor.z, anchor.x, anchor.y, anchor.z,
                            8.5f, 45, 1.15f));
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

    private static void deactivateToggle(ServerPlayer player, boolean triggerFinaleAndCooldown) {
        UUID id = player.getUUID();
        ActiveToggleState toggle = ACTIVE_TOGGLES.remove(id);
        if (toggle == null) {
            return;
        }
        ServerLevel level = player.serverLevel();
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
            if (triggerFinaleAndCooldown && player.isAlive() && !player.isSpectator()) {
                float stored = sov != null ? sov.storedMitigatedDamage : 0.0f;
                unleashSovereignExpiryBurst(player, stored);
            }
        } else if (triggerFinaleAndCooldown && player.isAlive() && !player.isSpectator()
                && level.dimension().location().equals(toggle.dim)) {
            if (ID_SENBONZAKURA_BLOOM.equals(toggle.branchId)) {
                Vec3 center = toggle.anchorPos;
                double rad = 7.5;
                AABB box = new AABB(center, center).inflate(rad, 4.5, rad);
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                        e -> isValidTarget(player, e) && horizontalDistSq(e.position(), center) <= rad * rad)) {
                    dealCapstoneDamage(player, target, 1.55, 0.35f, false, true, 10.0, 0.075, 36.0f);
                    Vec3 out = new Vec3(target.getX() - center.x, 0.0, target.getZ() - center.z);
                    double len = Math.max(0.25, out.length());
                    double kb = isBoss(target) ? 0.30 : 0.80;
                    target.push(out.x / len * kb, 0.25, out.z / len * kb);
                    target.hurtMarked = true;
                }
                AnimeCapstoneVfxPacket.sendNear(level, center.x, center.y, center.z,
                        new AnimeCapstoneVfxPacket(ID_SENBONZAKURA_BLOOM, AnimeCapstoneVfxPacket.STAGE_FINALE, player.getId(),
                                center.x, center.y, center.z, center.x, center.y, center.z,
                                7.5f, 18, 1.2f));
            } else if (ID_AZURE_LOTUS_DOMAIN.equals(toggle.branchId)) {
                Vec3 center = toggle.anchorPos;
                double domainRad = 8.5;
                AABB domainBox = new AABB(center, center).inflate(domainRad, 5.5, domainRad);
                List<LivingEntity> inside = level.getEntitiesOfClass(LivingEntity.class, domainBox,
                        e -> isValidTarget(player, e) && horizontalDistSq(e.position(), center) <= domainRad * domainRad);
                LivingEntity focal = pickStrongestTarget(inside);
                Vec3 plungePos = focal != null ? focal.position() : center;
                double blastRad = 6.0;
                AABB plungeBox = new AABB(plungePos, plungePos).inflate(blastRad, 6.0, blastRad);
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, plungeBox,
                        e -> isValidTarget(player, e) && horizontalDistSq(e.position(), plungePos) <= blastRad * blastRad)) {
                    dealCapstoneDamage(player, target, 2.4, 0.50f, false, true, 15.0, 0.11, 52.0f);
                    target.push(0.0, isBoss(target) ? 0.18 : 0.45, 0.0);
                    target.hurtMarked = true;
                }
                AnimeCapstoneVfxPacket.sendNear(level, plungePos.x, plungePos.y, plungePos.z,
                        new AnimeCapstoneVfxPacket(ID_AZURE_LOTUS_DOMAIN, AnimeCapstoneVfxPacket.STAGE_FINALE, player.getId(),
                                plungePos.x, plungePos.y, plungePos.z, plungePos.x, plungePos.y, plungePos.z,
                                6.0f, 24, 1.25f));
            }
        }

        if (triggerFinaleAndCooldown) {
            SkillTreeManager.applyCapstoneCooldown(player, TOGGLE_CANCEL_COOLDOWN_TICKS);
        } else if (player.connection != null) {
            SkillTreeManager.syncToClient(player);
        }
    }

    /**
     * Schedules a Capstone Ultimate cast for {@code player}.
     *
     * <p>Immediately broadcasts {@link S2CAnimeAnimPacket} to tracking players and self so the
     * 1P+3P animation begins on frame 0, while deferring combat damage, knockback, projectiles,
     * domains, and climax world VFX until the branch's exact climax tick.</p>
     */
    public static boolean scheduleCast(@Nullable ServerPlayer player, @Nullable String branchId) {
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
        if (PENDING_CASTS.containsKey(player.getUUID()) || HOLD_CHARGES.containsKey(player.getUUID())) {
            return false;
        }

        ServerLevel level = player.serverLevel();
        long now = level.getServer().overworld().getGameTime();
        long fireTick = now + timing.climaxTick();

        PENDING_CASTS.put(player.getUUID(), new PendingCast(
                player.getUUID(), branchId, level.dimension().location(), fireTick, 1.0f));

        // Immediately synchronize 1P+3P animation from frame 0
        ModNetwork.CHANNEL.send(
                PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new S2CAnimeAnimPacket(player.getId(), branchId, timing.durationTicks(), timing.climaxTick()));

        // Subtle windup telegraph aura + SFX at cast start
        AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                branchId, AnimeCapstoneVfxPacket.STAGE_WINDUP, player.getId(),
                player.getX(), player.getY(), player.getZ(),
                player.getX(), player.getY(), player.getZ(),
                1.6f, Math.max(4, timing.climaxTick()), 1.0f));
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
        ServerLevel level = player.serverLevel();
        long fireTick = level.getServer().overworld().getGameTime() + HEAVENLY_DELAYED_CUT_TICKS;
        DELAYED_CUTS.add(new DelayedCut(
                player.getUUID(), victim.getUUID(), level.dimension().location(), fireTick, 1.15, 0.045, 24.0f, 1.0f));
    }

    public static boolean isZone120Active(@Nullable UUID playerId) {
        return playerId != null && ZONE_120_STATES.containsKey(playerId);
    }

    public static boolean isSovereignAvatarActive(@Nullable UUID playerId) {
        return playerId != null && SOVEREIGN_STATES.containsKey(playerId);
    }

    public static boolean isCastingCapstone(@Nullable UUID playerId) {
        return playerId != null && (PENDING_CASTS.containsKey(playerId) || HOLD_CHARGES.containsKey(playerId));
    }

    public static boolean isToggleActive(@Nullable UUID playerId) {
        return playerId != null && ACTIVE_TOGGLES.containsKey(playerId);
    }

    public static boolean isHoldingCharge(@Nullable UUID playerId) {
        return playerId != null && HOLD_CHARGES.containsKey(playerId);
    }

    public static float getChargingPowerScale(@Nullable UUID playerId) {
        if (playerId == null) return 0.0f;
        HoldChargeState hold = HOLD_CHARGES.get(playerId);
        return hold != null ? hold.powerScale : 0.0f;
    }

    // ===== SERVER TICK SCHEDULER =====

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();

        tickHoldCharges(server, now);
        tickActiveToggles(server);
        tickPendingCasts(server, now);
        tickDelayedCuts(server, now);
        tickHollowCollapses(server);
        tickGetsugaWaves(server);
        tickSenbonzakuras(server);
        tickRasenshurikens(server);
        tickSolarJudgments(server);
        tickAzureLotuses(server);
        tickEquinoxLotuses(server);
        tickBuffExpiries(server, now);
    }

    private static void tickHoldCharges(MinecraftServer server, long now) {
        if (HOLD_CHARGES.isEmpty()) return;
        List<ServerPlayer> toRelease = null;
        Iterator<Map.Entry<UUID, HoldChargeState>> it = HOLD_CHARGES.entrySet().iterator();
        while (it.hasNext()) {
            HoldChargeState hold = it.next().getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(hold.playerId);
            if (player == null || !player.isAlive() || player.isSpectator()
                    || !player.level().dimension().location().equals(hold.dim)
                    || ReactionStateManager.isFrozen(player)) {
                it.remove();
                if (player != null && player.connection != null) {
                    SkillTiming timing = TIMINGS.get(hold.branchId);
                    S2CAnimeAnimPacket.sendToTrackingAndSelf(player, hold.branchId,
                            timing != null ? timing.durationTicks() : 20,
                            timing != null ? timing.climaxTick() : 10,
                            S2CAnimeAnimPacket.MODE_CANCEL, 1.0f);
                    SkillTreeManager.syncToClient(player);
                }
                continue;
            }

            hold.heldTicks++;
            PlayerSkillState skillState = PlayerSkillController.getState(player);
            double drainPerTick = computeHoldDrainPerTick(skillState.getMaxMana());
            if (skillState.getCurrentMana() < drainPerTick) {
                if (toRelease == null) toRelease = new ArrayList<>(2);
                toRelease.add(player);
                continue;
            }

            skillState.setCurrentMana(Math.max(0.0, skillState.getCurrentMana() - drainPerTick));
            hold.manaSpent += drainPerTick;
            hold.powerScale = computeHoldPowerScale(hold.manaSpent);

            if (hold.heldTicks % 4 == 0) {
                PlayerSkillController.syncToClient(player);
                SkillTreeManager.syncToClient(player);
            }
            if (hold.heldTicks % 8 == 0) {
                SkillTiming timing = TIMINGS.get(hold.branchId);
                if (timing != null) {
                    S2CAnimeAnimPacket.sendToTrackingAndSelf(player, hold.branchId,
                            timing.durationTicks(), timing.climaxTick(),
                            S2CAnimeAnimPacket.MODE_CHARGE_HOLD, hold.powerScale);
                }
                AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                        hold.branchId, AnimeCapstoneVfxPacket.STAGE_WINDUP, player.getId(),
                        player.getX(), player.getY(), player.getZ(),
                        player.getX(), player.getY(), player.getZ(),
                        1.6f + (hold.powerScale - 1.0f) * 1.4f, 12, hold.powerScale));
            }

            if (hold.heldTicks >= HOLD_MAX_TICKS) {
                if (toRelease == null) toRelease = new ArrayList<>(2);
                toRelease.add(player);
            }
        }

        if (toRelease != null) {
            for (ServerPlayer player : toRelease) {
                releaseHoldCharge(player);
            }
        }
    }

    private static void tickActiveToggles(MinecraftServer server) {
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
            double nextMana = skillState.getCurrentMana() - toggle.drainPerTick;
            if (nextMana <= 0.0) {
                skillState.setCurrentMana(0.0);
                PlayerSkillController.syncToClient(player);
                if (toAutoCancel == null) toAutoCancel = new ArrayList<>(2);
                toAutoCancel.add(player);
                continue;
            }

            skillState.setCurrentMana(nextMana);
            toggle.ageTicks++;
            if (toggle.ageTicks % 5 == 0) {
                PlayerSkillController.syncToClient(player);
            }

            ServerLevel level = player.serverLevel();
            switch (toggle.branchId) {
                case ID_SENBONZAKURA_BLOOM -> {
                    // Gently track caster so the petal storm surrounds them while moving
                    toggle.anchorPos = player.position();
                    if (toggle.ageTicks % 8 == 1) {
                        double rad = 7.0;
                        AABB box = new AABB(toggle.anchorPos, toggle.anchorPos).inflate(rad, 4.0, rad);
                        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                                e -> isValidTarget(player, e) && horizontalDistSq(e.position(), toggle.anchorPos) <= rad * rad)) {
                            dealCapstoneDamage(player, target, 0.52, 0.35f, false, true, 3.5, 0.022, 11.5f);
                            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 1));
                        }
                    }
                    if (toggle.ageTicks % 16 == 1) {
                        AnimeCapstoneVfxPacket.sendNear(level, toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                new AnimeCapstoneVfxPacket(ID_SENBONZAKURA_BLOOM, AnimeCapstoneVfxPacket.STAGE_TICK, player.getId(),
                                        toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                        toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                        7.0f, 18, 1.1f));
                    }
                    if (toggle.ageTicks % 30 == 0) {
                        AnimeCapstoneVfxPacket.sendNear(level, toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                new AnimeCapstoneVfxPacket(ID_SENBONZAKURA_BLOOM, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                                        toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                        toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                        7.0f, 36, 1.1f));
                    }
                }
                case ID_AZURE_LOTUS_DOMAIN -> {
                    double rad = 8.5;
                    AABB box = new AABB(toggle.anchorPos, toggle.anchorPos).inflate(rad, 5.5, rad);
                    List<LivingEntity> inside = level.getEntitiesOfClass(LivingEntity.class, box,
                            e -> isValidTarget(player, e) && horizontalDistSq(e.position(), toggle.anchorPos) <= rad * rad);
                    if (toggle.ageTicks % 10 == 1) {
                        for (LivingEntity target : inside) {
                            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 1));
                        }
                    }
                    if (toggle.ageTicks % 14 == 6 && !inside.isEmpty()) {
                        LivingEntity priorityTarget = pickStrongestTarget(inside);
                        if (priorityTarget != null) {
                            dealCapstoneDamage(player, priorityTarget, 0.95, 0.42f, false, true, 5.5, 0.032, 16.0f);
                            float ang = (toggle.swordIndex++ % 12) * (Mth.TWO_PI / 12.0f);
                            double sx = toggle.anchorPos.x + Mth.cos(ang) * (rad * 0.86);
                            double sy = toggle.anchorPos.y + 3.0;
                            double sz = toggle.anchorPos.z + Mth.sin(ang) * (rad * 0.86);
                            AnimeCapstoneVfxPacket.sendNear(level, priorityTarget.getX(), priorityTarget.getY() + 1.0, priorityTarget.getZ(),
                                    new AnimeCapstoneVfxPacket(ID_AZURE_LOTUS_DOMAIN, AnimeCapstoneVfxPacket.STAGE_TICK, player.getId(),
                                            sx, sy, sz,
                                            priorityTarget.getX(), priorityTarget.getY() + priorityTarget.getBbHeight() * 0.55, priorityTarget.getZ(),
                                            1.9f, 10, 1.15f));
                        }
                    }
                    if (toggle.ageTicks % 32 == 0) {
                        AnimeCapstoneVfxPacket.sendNear(level, toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                new AnimeCapstoneVfxPacket(ID_AZURE_LOTUS_DOMAIN, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                                        toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                        toggle.anchorPos.x, toggle.anchorPos.y, toggle.anchorPos.z,
                                        8.5f, 40, 1.15f));
                    }
                }
                case ID_SOVEREIGN_ASTRAL_AVATAR -> {
                    if (toggle.ageTicks % 120 == 0) {
                        AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                                ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_AURA_SYNC, player.getId(),
                                player.getX(), player.getY(), player.getZ(),
                                player.getX(), player.getY(), player.getZ(),
                                1.25f, 160, 1.15f));
                    }
                }
                default -> {}
            }
        }

        if (toAutoCancel != null) {
            for (ServerPlayer player : toAutoCancel) {
                deactivateToggle(player, true);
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
                executeClimax(player, cast.branchId(), now, cast.powerScale());
            }
        }
    }

    private static void tickDelayedCuts(MinecraftServer server, long now) {
        if (DELAYED_CUTS.isEmpty()) return;
        List<DelayedCut> ready = null;
        Iterator<DelayedCut> it = DELAYED_CUTS.iterator();
        while (it.hasNext()) {
            DelayedCut cut = it.next();
            if (now >= cut.fireTick()) {
                it.remove();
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

            dealCapstoneDamage(caster, victim, cut.adMultiplier(), 0.50f, true, true,
                    8.0 * cut.powerScale(), cut.bossHpFractionCap(), cut.bossCap());
            AnimeCapstoneVfxPacket.sendNear(level, victim.getX(), victim.getY() + victim.getBbHeight() * 0.55, victim.getZ(),
                    new AnimeCapstoneVfxPacket(ID_HEAVENLY_FLASH, AnimeCapstoneVfxPacket.STAGE_FINALE, caster.getId(),
                            victim.getX(), victim.getY() + victim.getBbHeight() * 0.55, victim.getZ(),
                            victim.getX(), victim.getY() + victim.getBbHeight() * 0.55, victim.getZ(),
                            1.8f * cut.powerScale(), 10, cut.powerScale()));
        }
    }

    // ===== CLIMAX DISPATCH FOR ALL 12 CAPSTONES =====

    private static void executeClimax(ServerPlayer player, String branchId, long now, float powerScale) {
        switch (branchId) {
            case ID_BLACK_FLASH -> executeBlackFlash(player, now, powerScale);
            case ID_HEAVENLY_FLASH -> executeHeavenlyFlash(player, now, powerScale);
            case ID_HOLLOW_COLLAPSE -> executeHollowCollapse(player, powerScale);
            case ID_GETSUGA_ECLIPSE -> executeGetsugaEclipse(player, powerScale);
            case ID_SENBONZAKURA_BLOOM -> executeSenbonzakuraBloom(player);
            case ID_RASENSHURIKEN_SPIRAL -> executeRasenshurikenSpiral(player, powerScale);
            case ID_CHIDORI_RAIKIRI -> executeChidoriRaikiri(player, powerScale);
            case ID_SOLAR_JUDGMENT -> executeSolarJudgment(player, powerScale);
            case ID_CONQUEROR_WRATH -> executeConquerorWrath(player, powerScale);
            case ID_AZURE_LOTUS_DOMAIN -> executeAzureLotusDomain(player);
            case ID_EQUINOX_FURY_LOTUS -> executeEquinoxFuryLotus(player, powerScale);
            case ID_SOVEREIGN_ASTRAL_AVATAR -> executeSovereignAstralAvatar(player, now);
            default -> {}
        }
    }

    // 1. BLACK FLASH (Yuji)
    private static void executeBlackFlash(ServerPlayer player, long now, float powerScale) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        Vec3 hDir = horizontalLook(player);
        moveCollisionSafe(player, hDir.x, hDir.z, lerpD(1.4, 2.8, t));

        boolean empowered = PhantomDashHandler.consumePerfectFlashWindow(player.getUUID())
                || isZone120Active(player.getUUID());
        double mult = lerpD(2.8, 6.5, t) + (empowered ? 0.65 : 0.0);
        double range = lerpD(5.0, 7.6, t);
        double bossFrac = lerpD(0.14, 0.26, t);
        float bossCap = lerpF(empowered ? 78.0f : 68.0f, empowered ? 165.0f : 150.0f, t);
        double kbScale = 1.0 + t * 0.65;

        Vec3 impactCenter = player.position().add(0.0, 1.05, 0.0).add(hDir.scale(2.1));
        List<LivingEntity> targets = findConeTargets(player, player.position().add(0.0, 0.9, 0.0), hDir, range, 0.38);
        for (LivingEntity target : targets) {
            dealCapstoneDamage(player, target, mult, 0.42f, false, true, lerpD(16.0, 32.0, t), bossFrac, bossCap);
            boolean boss = isBoss(target);
            double kb = (boss ? 0.55 : 1.35) * kbScale;
            target.push(hDir.x * kb, (boss ? 0.18 : 0.44) * kbScale, hDir.z * kb);
            target.hurtMarked = true;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, boss ? 18 : 30, boss ? 1 : 4));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 35, 0));
        }

        // Refund +25 mana and trigger Zone 120% (160t: +20% attack speed + +15% damage)
        PlayerSkillController.grantMana(player, 25.0);
        activateZone120(player, now);

        // World impact VFX + brief hit-stop visual pulse
        Vec3 aimTip = impactCenter.add(hDir.scale(1.8));
        AnimeCapstoneVfxPacket.sendNear(level, impactCenter.x, impactCenter.y, impactCenter.z,
                new AnimeCapstoneVfxPacket(ID_BLACK_FLASH, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        impactCenter.x, impactCenter.y, impactCenter.z,
                        aimTip.x, aimTip.y, aimTip.z,
                        (float) range, 18, Math.max(powerScale, empowered ? 1.35f : 1.0f)));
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
    private static void executeHeavenlyFlash(ServerPlayer player, long now, float powerScale) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        Vec3 origin = player.position();
        Vec3 hDir = horizontalLook(player);
        Vec3 end = moveCollisionSafe(player, hDir.x, hDir.z, lerpD(3.2, 6.2, t));

        double range = lerpD(5.5, 8.2, t);
        double primaryMult = lerpD(2.2, 4.8, t);
        double delayedMult = lerpD(1.05, 2.3, t);
        double primaryBossFrac = lerpD(0.11, 0.21, t);
        float primaryBossCap = lerpF(52.0f, 110.0f, t);
        double delayedBossFrac = lerpD(0.055, 0.11, t);
        float delayedBossCap = lerpF(26.0f, 58.0f, t);

        List<LivingEntity> targets = findConeTargets(player, end.add(0.0, 0.9, 0.0), hDir, range, 0.15);
        long delayedTick = now + HEAVENLY_DELAYED_CUT_TICKS;
        for (LivingEntity target : targets) {
            dealCapstoneDamage(player, target, primaryMult, 0.50f, true, true, lerpD(12.0, 26.0, t), primaryBossFrac, primaryBossCap);
            if (DELAYED_CUTS.size() < 128) {
                DELAYED_CUTS.add(new DelayedCut(
                        player.getUUID(), target.getUUID(), level.dimension().location(),
                        delayedTick, delayedMult, delayedBossFrac, delayedBossCap, powerScale));
            }
        }

        Vec3 aimAhead = end.add(hDir.scale(2.2));
        AnimeCapstoneVfxPacket.sendNear(level, end.x, end.y, end.z,
                new AnimeCapstoneVfxPacket(ID_HEAVENLY_FLASH, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        origin.x, origin.y, origin.z,
                        aimAhead.x, end.y, aimAhead.z,
                        (float) range, 14, powerScale));
    }

    // 3. HOLLOW COLLAPSE (Gojo)
    private static void executeHollowCollapse(ServerPlayer player, float powerScale) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        Vec3 dir = player.getLookAngle().normalize();
        Vec3 start = player.getEyePosition().add(dir.scale(1.6));
        Vec3 end = start.add(dir.scale(lerpD(28.0, 36.0, t)));
        float coreRad = lerpF(2.8f, 5.8f, t);

        HOLLOW_COLLAPSES.add(new ActiveHollowCollapse(player.getUUID(), level.dimension().location(), start, dir, powerScale));

        AnimeCapstoneVfxPacket.sendNear(level, start.x, start.y, start.z,
                new AnimeCapstoneVfxPacket(ID_HOLLOW_COLLAPSE, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        start.x, start.y, start.z, end.x, end.y, end.z,
                        coreRad, 28, powerScale));
    }

    private static void tickHollowCollapses(MinecraftServer server) {
        if (HOLLOW_COLLAPSES.isEmpty()) return;
        Iterator<ActiveHollowCollapse> it = HOLLOW_COLLAPSES.iterator();
        while (it.hasNext()) {
            ActiveHollowCollapse hc = it.next();
            ServerPlayer caster = server.getPlayerList().getPlayer(hc.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(hc.dim)) {
                it.remove();
                continue;
            }
            ServerLevel level = caster.serverLevel();
            double t = chargeT(hc.powerScale);
            double coreRad = lerpD(2.8, 5.8, t);
            double pullRad = coreRad + 1.4;
            hc.pos = hc.pos.add(hc.dir.scale(lerpD(1.0, 1.25, t)));
            hc.ageTicks++;
            hc.ticksRemaining--;

            BlockPos bp = BlockPos.containing(hc.pos);
            if (level.isLoaded(bp) && level.getBlockState(bp).isSolidRender(level, bp)) {
                hc.solidBlockHits++;
            } else {
                hc.solidBlockHits = 0;
            }

            // Delete hostile projectiles in its path
            AABB projBox = new AABB(hc.pos, hc.pos).inflate(pullRad);
            for (Projectile proj : level.getEntitiesOfClass(Projectile.class, projBox)) {
                if (!caster.equals(proj.getOwner())) {
                    proj.discard();
                }
            }

            // Pull mobs inward & deal periodic crush damage
            AABB pullBox = new AABB(hc.pos, hc.pos).inflate(pullRad);
            List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, pullBox,
                    e -> isValidTarget(caster, e) && e.position().add(0, e.getBbHeight() * 0.5, 0).distanceToSqr(hc.pos) <= pullRad * pullRad);
            boolean crushTick = (hc.ageTicks % 4 == 0);
            for (LivingEntity target : victims) {
                Vec3 toCenter = hc.pos.subtract(target.position().add(0, target.getBbHeight() * 0.5, 0));
                double dist = toCenter.length();
                if (dist > 0.35) {
                    double pull = (isBoss(target) ? 0.08 : 0.24) * (1.0 + t * 0.45);
                    Vec3 v = toCenter.scale(pull / dist);
                    target.setDeltaMovement(target.getDeltaMovement().scale(0.65).add(v));
                    target.hurtMarked = true;
                }
                if (crushTick && target.position().add(0, target.getBbHeight() * 0.5, 0).distanceToSqr(hc.pos) <= coreRad * coreRad) {
                    dealCapstoneDamage(caster, target, lerpD(0.60, 1.25, t), 0.38f, false, true,
                            lerpD(4.5, 10.0, t), lerpD(0.026, 0.055, t), lerpF(14.0f, 30.0f, t));
                }
            }

            if (hc.ticksRemaining <= 0 || hc.solidBlockHits >= 3) {
                // Final implosion burst!
                double burstRad = lerpD(5.2, 9.2, t);
                AABB burstBox = new AABB(hc.pos, hc.pos).inflate(burstRad);
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, burstBox,
                        e -> isValidTarget(caster, e) && e.position().distanceToSqr(hc.pos) <= burstRad * burstRad)) {
                    dealCapstoneDamage(caster, target, lerpD(2.0, 4.8, t), 0.48f, false, true,
                            lerpD(14.0, 30.0, t), lerpD(0.10, 0.22, t), lerpF(45.0f, 115.0f, t));
                    Vec3 out = target.position().subtract(hc.pos);
                    double len = Math.max(0.2, out.length());
                    double kb = (isBoss(target) ? 0.38 : 0.92) * (1.0 + t * 0.55);
                    target.push(out.x / len * kb, 0.38 * (1.0 + t * 0.3), out.z / len * kb);
                    target.hurtMarked = true;
                }
                AnimeCapstoneVfxPacket.sendNear(level, hc.pos.x, hc.pos.y, hc.pos.z,
                        new AnimeCapstoneVfxPacket(ID_HOLLOW_COLLAPSE, AnimeCapstoneVfxPacket.STAGE_FINALE, caster.getId(),
                                hc.pos.x, hc.pos.y, hc.pos.z, hc.pos.x, hc.pos.y, hc.pos.z,
                                (float) burstRad, 20, hc.powerScale));
                it.remove();
            }
        }
    }

    // 4. GETSUGA ECLIPSE (Ichigo)
    private static void executeGetsugaEclipse(ServerPlayer player, float powerScale) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        Vec3 hDir = horizontalLook(player);
        double travelDist = lerpD(26.0, 38.0, t);
        Vec3 start = player.position().add(0.0, 1.35, 0.0).add(hDir.scale(1.4));
        Vec3 end = start.add(hDir.scale(travelDist));
        int travelTicks = 22;
        float halfWidth = lerpF(3.0f, 5.6f, t);

        GETSUGA_WAVES.add(new ActiveGetsugaWave(
                player.getUUID(), level.dimension().location(), start, hDir, travelDist / travelTicks, travelTicks, powerScale));

        AnimeCapstoneVfxPacket.sendNear(level, start.x, start.y, start.z,
                new AnimeCapstoneVfxPacket(ID_GETSUGA_ECLIPSE, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        start.x, start.y, start.z, end.x, end.y, end.z,
                        halfWidth, travelTicks, powerScale));
    }

    private static void tickGetsugaWaves(MinecraftServer server) {
        if (GETSUGA_WAVES.isEmpty()) return;
        Iterator<ActiveGetsugaWave> it = GETSUGA_WAVES.iterator();
        while (it.hasNext()) {
            ActiveGetsugaWave wave = it.next();
            ServerPlayer caster = server.getPlayerList().getPlayer(wave.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(wave.dim)) {
                it.remove();
                continue;
            }
            ServerLevel level = caster.serverLevel();
            double t = chargeT(wave.powerScale);
            double halfW = lerpD(3.0, 5.6, t);
            double halfH = lerpD(2.0, 3.4, t);
            Vec3 prev = wave.pos;
            wave.pos = wave.pos.add(wave.dir.scale(wave.stepPerTick));
            wave.ticksRemaining--;

            AABB box = new AABB(prev, wave.pos).inflate(halfW, halfH, halfW);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> isValidTarget(caster, e) && !wave.hitIds.contains(e.getId()))) {
                wave.hitIds.add(target.getId());
                dealCapstoneDamage(caster, target, lerpD(2.6, 5.8, t), 0.38f, false, true,
                        lerpD(15.0, 32.0, t), lerpD(0.13, 0.25, t), lerpF(64.0f, 140.0f, t));
                double kb = (isBoss(target) ? 0.45 : 1.15) * (1.0 + t * 0.6);
                target.push(wave.dir.x * kb, (isBoss(target) ? 0.16 : 0.38) * (1.0 + t * 0.3), wave.dir.z * kb);
                target.hurtMarked = true;
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, 70, 1));
            }

            if (wave.ticksRemaining <= 0) {
                it.remove();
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
        Iterator<ActiveSenbonzakura> it = SENBONZAKURAS.iterator();
        while (it.hasNext()) {
            ActiveSenbonzakura storm = it.next();
            ServerPlayer caster = server.getPlayerList().getPlayer(storm.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(storm.dim)) {
                it.remove();
                continue;
            }
            ServerLevel level = caster.serverLevel();
            storm.ageTicks++;
            storm.ticksRemaining--;

            if (storm.ageTicks % 8 == 1) {
                double rad = 6.5;
                AABB box = new AABB(storm.center, storm.center).inflate(rad, 4.0, rad);
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                        e -> isValidTarget(caster, e) && horizontalDistSq(e.position(), storm.center) <= rad * rad)) {
                    dealCapstoneDamage(caster, target, 0.45, 0.30f, false, true, 3.0, 0.018, 9.5f);
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 1));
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
                it.remove();
            }
        }
    }

    // 6. RASENSHURIKEN SPIRAL (Naruto)
    private static void executeRasenshurikenSpiral(ServerPlayer player, float powerScale) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        Vec3 dir = player.getLookAngle().normalize();
        Vec3 start = player.getEyePosition().add(dir.scale(1.2));
        Vec3 end = start.add(dir.scale(lerpD(24.0, 32.0, t)));

        RASENSHURIKENS.add(new ActiveRasenshuriken(player.getUUID(), level.dimension().location(), start, dir, powerScale));

        AnimeCapstoneVfxPacket.sendNear(level, start.x, start.y, start.z,
                new AnimeCapstoneVfxPacket(ID_RASENSHURIKEN_SPIRAL, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        start.x, start.y, start.z, end.x, end.y, end.z,
                        lerpF(2.0f, 3.4f, t), 16, powerScale));
    }

    private static void tickRasenshurikens(MinecraftServer server) {
        if (RASENSHURIKENS.isEmpty()) return;
        Iterator<ActiveRasenshuriken> it = RASENSHURIKENS.iterator();
        while (it.hasNext()) {
            ActiveRasenshuriken rs = it.next();
            ServerPlayer caster = server.getPlayerList().getPlayer(rs.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(rs.dim)) {
                it.remove();
                continue;
            }
            ServerLevel level = caster.serverLevel();
            double t = chargeT(rs.powerScale);
            double domeRad = lerpD(5.0, 10.0, t);

            if (!rs.vortexActive) {
                Vec3 next = rs.pos.add(rs.dir.scale(lerpD(1.5, 1.85, t)));
                HitResult hit = level.clip(new ClipContext(rs.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
                boolean hitBlock = hit.getType() != HitResult.Type.MISS;
                if (hitBlock) {
                    next = hit.getLocation();
                }

                AABB sweep = new AABB(rs.pos, next).inflate(1.35 + t * 0.7);
                boolean hitEntity = !level.getEntitiesOfClass(LivingEntity.class, sweep, e -> isValidTarget(caster, e)).isEmpty();

                rs.pos = next;
                rs.flightTicksRemaining--;
                if (hitBlock || hitEntity || rs.flightTicksRemaining <= 0) {
                    rs.vortexActive = true;
                    // Anchor vortex slightly above ground
                    double groundY = Math.max(level.getMinBuildHeight() + 1, rs.pos.y - 1.0);
                    rs.pos = new Vec3(rs.pos.x, groundY, rs.pos.z);
                    AnimeCapstoneVfxPacket.sendNear(level, rs.pos.x, rs.pos.y, rs.pos.z,
                            new AnimeCapstoneVfxPacket(ID_RASENSHURIKEN_SPIRAL, AnimeCapstoneVfxPacket.STAGE_FINALE, caster.getId(),
                                    rs.pos.x, rs.pos.y, rs.pos.z, rs.pos.x, rs.pos.y, rs.pos.z,
                                    (float) domeRad, 40, rs.powerScale));
                }
            } else {
                rs.vortexAge++;
                rs.vortexTicksRemaining--;
                AABB box = new AABB(rs.pos, rs.pos).inflate(domeRad, 5.5, domeRad);
                List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                        e -> isValidTarget(caster, e) && horizontalDistSq(e.position(), rs.pos) <= domeRad * domeRad);
                boolean cutTick = (rs.vortexAge % 5 == 1);
                for (LivingEntity target : targets) {
                    Vec3 toCenter = new Vec3(rs.pos.x - target.getX(), 0.0, rs.pos.z - target.getZ());
                    double d = toCenter.length();
                    if (d > 0.45) {
                        double pull = (isBoss(target) ? 0.07 : 0.20) * (1.0 + t * 0.5);
                        target.setDeltaMovement(target.getDeltaMovement().add(toCenter.scale(pull / d)));
                        target.hurtMarked = true;
                    }
                    if (cutTick) {
                        dealCapstoneDamage(caster, target, lerpD(0.55, 1.30, t), 0.45f, false, true,
                                lerpD(4.0, 10.0, t), lerpD(0.028, 0.055, t), lerpF(14.0f, 32.0f, t));
                        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0));
                    }
                }
                if (rs.vortexTicksRemaining <= 0) {
                    it.remove();
                }
            }
        }
    }

    // 7. CHIDORI RAIKIRI (Sasuke/Kakashi)
    private static void executeChidoriRaikiri(ServerPlayer player, float powerScale) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        Vec3 start = player.position();
        Vec3 hDir = horizontalLook(player);
        double lungeDist = lerpD(6.0, 12.0, t);
        double corridorWidth = lerpD(2.2, 3.6, t);
        Vec3 end = moveCollisionSafe(player, hDir.x, hDir.z, lungeDist);

        AABB corridor = new AABB(start, end).inflate(corridorWidth, 1.6, corridorWidth);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, corridor,
                e -> isValidTarget(player, e) && distanceToSegmentHorizontal(e.position(), start, end) <= corridorWidth);
        for (LivingEntity target : targets) {
            dealCapstoneDamage(player, target, lerpD(2.8, 6.2, t), 0.52f, false, true,
                    lerpD(16.0, 34.0, t), lerpD(0.14, 0.26, t), lerpF(68.0f, 145.0f, t));
            boolean boss = isBoss(target);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, boss ? 22 : 40, boss ? 1 : 3));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 55, 1));
            double kb = (boss ? 0.28 : 0.72) * (1.0 + t * 0.55);
            target.push(hDir.x * kb, 0.18, hDir.z * kb);
            target.hurtMarked = true;
        }

        AnimeCapstoneVfxPacket.sendNear(level, end.x, end.y + 1.0, end.z,
                new AnimeCapstoneVfxPacket(ID_CHIDORI_RAIKIRI, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        start.x, start.y + 1.0, start.z, end.x, end.y + 1.0, end.z,
                        (float) corridorWidth, 18, powerScale));
    }

    // 8. SOLAR JUDGMENT (Yoriichi/Vergil)
    private static void executeSolarJudgment(ServerPlayer player, float powerScale) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        float rad = lerpF(7.0f, 11.5f, t);
        SOLAR_JUDGMENTS.add(new ActiveSolarJudgment(player.getUUID(), level.dimension().location(), powerScale));

        AnimeCapstoneVfxPacket.sendNear(level, player.getX(), player.getY(), player.getZ(),
                new AnimeCapstoneVfxPacket(ID_SOLAR_JUDGMENT, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        player.getX(), player.getY(), player.getZ(),
                        player.getX(), player.getY(), player.getZ(),
                        rad, 16, powerScale));
    }

    private static void tickSolarJudgments(MinecraftServer server) {
        if (SOLAR_JUDGMENTS.isEmpty()) return;
        Iterator<ActiveSolarJudgment> it = SOLAR_JUDGMENTS.iterator();
        while (it.hasNext()) {
            ActiveSolarJudgment sj = it.next();
            ServerPlayer caster = server.getPlayerList().getPlayer(sj.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(sj.dim)) {
                it.remove();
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

            double rad = lerpD(7.0, 11.5, t);
            Vec3 center = caster.position();
            AABB box = new AABB(center, center).inflate(rad, 4.0, rad);
            List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> isValidTarget(caster, e) && horizontalDistSq(e.position(), center) <= rad * rad);
            for (LivingEntity target : targets) {
                sj.uniqueHitIds.add(target.getId());
                if (isFinal) {
                    dealCapstoneDamage(caster, target, lerpD(1.50, 3.50, t), 0.48f, false, true,
                            lerpD(12.0, 26.0, t), lerpD(0.08, 0.19, t), lerpF(36.0f, 95.0f, t));
                    target.setSecondsOnFire(6);
                } else {
                    dealCapstoneDamage(caster, target, lerpD(0.55, 1.20, t), 0.32f, false, true,
                            lerpD(3.5, 8.0, t), lerpD(0.022, 0.045, t), lerpF(12.0f, 26.0f, t));
                    target.setSecondsOnFire(3);
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0));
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
                it.remove();
            } else if (sj.pulsesRemaining % 2 == 0) {
                AnimeCapstoneVfxPacket.sendNear(level, center.x, center.y, center.z,
                        new AnimeCapstoneVfxPacket(ID_SOLAR_JUDGMENT, AnimeCapstoneVfxPacket.STAGE_TICK, caster.getId(),
                                center.x, center.y, center.z, center.x, center.y, center.z,
                                (float) rad, 10, sj.powerScale));
            }
        }
    }

    // 9. CONQUEROR'S WRATH (Luffy/Shanks)
    private static void executeConquerorWrath(ServerPlayer player, float powerScale) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        Vec3 hDir = horizontalLook(player);
        Vec3 center = player.position().add(hDir.scale(1.5));
        double rad = lerpD(6.0, 13.0, t);
        double kbScale = 1.0 + t * 0.70;

        AABB box = new AABB(center, center).inflate(rad, 4.5, rad);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> isValidTarget(player, e) && horizontalDistSq(e.position(), center) <= rad * rad);
        for (LivingEntity target : targets) {
            dealCapstoneDamage(player, target, lerpD(2.7, 6.0, t), 0.38f, true, true,
                    lerpD(16.0, 34.0, t), lerpD(0.14, 0.27, t), lerpF(66.0f, 148.0f, t));
            boolean boss = isBoss(target);
            Vec3 away = new Vec3(target.getX() - center.x, 0.0, target.getZ() - center.z);
            double len = Math.max(0.25, away.length());
            double hKb = (boss ? 0.45 : 1.15) * kbScale;
            double vKb = (boss ? 0.24 : 0.68) * (1.0 + t * 0.35);
            target.push(away.x / len * hKb, vKb, away.z / len * hKb);
            target.hurtMarked = true;
            if (!boss) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 5));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 2));
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 35, 0));
            } else {
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 45, 1));
            }
        }

        AnimeCapstoneVfxPacket.sendNear(level, center.x, center.y, center.z,
                new AnimeCapstoneVfxPacket(ID_CONQUEROR_WRATH, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        center.x, center.y, center.z, center.x, center.y, center.z,
                        (float) rad, 24, powerScale));
    }

    // 10. AZURE LOTUS DOMAIN (Han Li/Wang Lin)
    private static void executeAzureLotusDomain(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 center = player.position();

        AZURE_LOTUSES.add(new ActiveAzureLotus(player.getUUID(), level.dimension().location(), center));

        AnimeCapstoneVfxPacket.sendNear(level, center.x, center.y, center.z,
                new AnimeCapstoneVfxPacket(ID_AZURE_LOTUS_DOMAIN, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        center.x, center.y, center.z, center.x, center.y, center.z,
                        8.0f, 140, 1.0f));
    }

    private static void tickAzureLotuses(MinecraftServer server) {
        if (AZURE_LOTUSES.isEmpty()) return;
        Iterator<ActiveAzureLotus> it = AZURE_LOTUSES.iterator();
        while (it.hasNext()) {
            ActiveAzureLotus domain = it.next();
            ServerPlayer caster = server.getPlayerList().getPlayer(domain.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(domain.dim)) {
                it.remove();
                continue;
            }
            ServerLevel level = caster.serverLevel();
            domain.ageTicks++;
            domain.ticksRemaining--;

            double rad = 8.0;
            AABB box = new AABB(domain.center, domain.center).inflate(rad, 5.5, rad);
            List<LivingEntity> inside = level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> isValidTarget(caster, e) && horizontalDistSq(e.position(), domain.center) <= rad * rad);

            // Slow enemies inside domain
            if (domain.ageTicks % 10 == 1) {
                for (LivingEntity target : inside) {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 1));
                }
            }

            // Periodic sword-light strikes prioritizing bosses, then highest max HP
            if (domain.ageTicks % 14 == 6 && !inside.isEmpty() && domain.ticksRemaining > 8) {
                LivingEntity priorityTarget = pickStrongestTarget(inside);
                if (priorityTarget != null) {
                    dealCapstoneDamage(caster, priorityTarget, 0.85, 0.40f, false, true, 5.0, 0.028, 14.0f);
                    float ang = (domain.swordIndex++ % 12) * (Mth.TWO_PI / 12.0f);
                    double sx = domain.center.x + Mth.cos(ang) * (rad * 0.86);
                    double sy = domain.center.y + 3.0;
                    double sz = domain.center.z + Mth.sin(ang) * (rad * 0.86);
                    AnimeCapstoneVfxPacket.sendNear(level, priorityTarget.getX(), priorityTarget.getY() + 1.0, priorityTarget.getZ(),
                            new AnimeCapstoneVfxPacket(ID_AZURE_LOTUS_DOMAIN, AnimeCapstoneVfxPacket.STAGE_TICK, caster.getId(),
                                    sx, sy, sz,
                                    priorityTarget.getX(), priorityTarget.getY() + priorityTarget.getBbHeight() * 0.55, priorityTarget.getZ(),
                                    1.8f, 10, 1.0f));
                }
            }

            // Grand Finale: Giant Sky-Sword Plunge!
            if (domain.ticksRemaining <= 0) {
                LivingEntity focal = pickStrongestTarget(inside);
                Vec3 plungePos = focal != null ? focal.position() : domain.center;
                double blastRad = 5.5;
                AABB plungeBox = new AABB(plungePos, plungePos).inflate(blastRad, 6.0, blastRad);
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, plungeBox,
                        e -> isValidTarget(caster, e) && horizontalDistSq(e.position(), plungePos) <= blastRad * blastRad)) {
                    dealCapstoneDamage(caster, target, 2.2, 0.50f, false, true, 14.0, 0.085, 42.0f);
                    target.push(0.0, isBoss(target) ? 0.15 : 0.42, 0.0);
                    target.hurtMarked = true;
                }
                AnimeCapstoneVfxPacket.sendNear(level, plungePos.x, plungePos.y, plungePos.z,
                        new AnimeCapstoneVfxPacket(ID_AZURE_LOTUS_DOMAIN, AnimeCapstoneVfxPacket.STAGE_FINALE, caster.getId(),
                                plungePos.x, plungePos.y, plungePos.z, plungePos.x, plungePos.y, plungePos.z,
                                5.5f, 24, 1.0f));
                it.remove();
            }
        }
    }

    // 11. EQUINOX FURY LOTUS (Xiao Yan)
    private static void executeEquinoxFuryLotus(ServerPlayer player, float powerScale) {
        ServerLevel level = player.serverLevel();
        double t = chargeT(powerScale);
        Vec3 dir = player.getLookAngle().normalize();
        Vec3 start = player.getEyePosition().add(dir.scale(1.2));
        Vec3 end = start.add(dir.scale(lerpD(18.0, 26.0, t)));

        EQUINOX_LOTUSES.add(new ActiveEquinoxLotus(player.getUUID(), level.dimension().location(), start, dir, powerScale));

        AnimeCapstoneVfxPacket.sendNear(level, start.x, start.y, start.z,
                new AnimeCapstoneVfxPacket(ID_EQUINOX_FURY_LOTUS, AnimeCapstoneVfxPacket.STAGE_CLIMAX, player.getId(),
                        start.x, start.y, start.z, end.x, end.y, end.z,
                        lerpF(2.0f, 3.4f, t), 15, powerScale));
    }

    private static void tickEquinoxLotuses(MinecraftServer server) {
        if (EQUINOX_LOTUSES.isEmpty()) return;
        Iterator<ActiveEquinoxLotus> it = EQUINOX_LOTUSES.iterator();
        while (it.hasNext()) {
            ActiveEquinoxLotus lotus = it.next();
            ServerPlayer caster = server.getPlayerList().getPlayer(lotus.casterId);
            if (caster == null || !caster.isAlive() || !caster.level().dimension().location().equals(lotus.dim)) {
                it.remove();
                continue;
            }
            ServerLevel level = caster.serverLevel();
            double t = chargeT(lotus.powerScale);

            if (!lotus.stage1Detonated) {
                Vec3 next = lotus.pos.add(lotus.dir.scale(lerpD(1.2, 1.65, t)));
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
                    AABB pullBox = new AABB(lotus.pos, lotus.pos).inflate(pullRad, 5.0, pullRad);
                    for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, pullBox,
                            e -> isValidTarget(caster, e) && targetWithin(e, lotus.pos, pullRad))) {
                        dealCapstoneDamage(caster, target, lerpD(0.85, 1.80, t), 0.35f, false, true,
                                lerpD(6.0, 14.0, t), lerpD(0.04, 0.08, t), lerpF(18.0f, 40.0f, t));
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
                    double blastRad = lerpD(7.0, 13.0, t);
                    double kbScale = 1.0 + t * 0.60;
                    AABB blastBox = new AABB(lotus.pos, lotus.pos).inflate(blastRad, 6.0, blastRad);
                    for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, blastBox,
                            e -> isValidTarget(caster, e) && targetWithin(e, lotus.pos, blastRad))) {
                        dealCapstoneDamage(caster, target, lerpD(2.8, 6.2, t), 0.48f, false, true,
                                lerpD(18.0, 36.0, t), lerpD(0.14, 0.28, t), lerpF(68.0f, 155.0f, t));
                        target.setSecondsOnFire(6);
                        target.addEffect(new MobEffectInstance(MobEffects.WITHER, 85, 1));
                        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 85, 1));
                        Vec3 out = target.position().subtract(lotus.pos);
                        double len = Math.max(0.3, out.length());
                        double kb = (isBoss(target) ? 0.42 : 1.15) * kbScale;
                        target.push(out.x / len * kb, (isBoss(target) ? 0.18 : 0.50) * (1.0 + t * 0.3), out.z / len * kb);
                        target.hurtMarked = true;
                    }
                    AnimeCapstoneVfxPacket.sendNear(level, lotus.pos.x, lotus.pos.y, lotus.pos.z,
                            new AnimeCapstoneVfxPacket(ID_EQUINOX_FURY_LOTUS, AnimeCapstoneVfxPacket.STAGE_FINALE, caster.getId(),
                                    lotus.pos.x, lotus.pos.y, lotus.pos.z, lotus.pos.x, lotus.pos.y, lotus.pos.z,
                                    (float) blastRad, 26, lotus.powerScale));
                    it.remove();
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
        AnimeCapstoneVfxPacket.sendTrackingAndSelf(player, new AnimeCapstoneVfxPacket(
                ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_AURA_SYNC, player.getId(),
                player.getX(), player.getY(), player.getZ(),
                player.getX(), player.getY(), player.getZ(),
                1.2f, SOVEREIGN_AVATAR_DURATION_TICKS, 1.0f));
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
        ServerLevel level = player.serverLevel();
        Vec3 center = player.position();
        double rad = 7.5;
        double baseAd = Mth.clamp(player.getAttributeValue(Attributes.ATTACK_DAMAGE), 4.0, 40.0);
        double effectiveMult = 1.5 + (storedDamage / Math.max(4.0, baseAd));

        AABB box = new AABB(center, center).inflate(rad, 4.0, rad);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> isValidTarget(player, e) && horizontalDistSq(e.position(), center) <= rad * rad)) {
            dealCapstoneDamage(player, target, effectiveMult, 0.40f, false, true, 14.0, 0.125, 64.0f);
            Vec3 away = new Vec3(target.getX() - center.x, 0.0, target.getZ() - center.z);
            double len = Math.max(0.25, away.length());
            double kb = isBoss(target) ? 0.42 : 1.05;
            target.push(away.x / len * kb, isBoss(target) ? 0.16 : 0.45, away.z / len * kb);
            target.hurtMarked = true;
        }

        AnimeCapstoneVfxPacket.sendNear(level, center.x, center.y, center.z,
                new AnimeCapstoneVfxPacket(ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_FINALE, player.getId(),
                        center.x, center.y, center.z, center.x, center.y, center.z,
                        7.5f, 22, 1.0f));
    }

    // ===== ACTIVE STATE COMBAT HOOKS (Zone 120% & Sovereign Avatar) =====

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        DamageSource source = event.getSource();
        if (victim == null || source == null || victim.level().isClientSide()) return;
        if (event.getAmount() <= 0.0f) return;

        // Sovereign Astral Avatar: 35% incoming DR + stores 25% of mitigated damage
        if (victim instanceof ServerPlayer defender && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            SovereignState sov = SOVEREIGN_STATES.get(defender.getUUID());
            if (sov != null) {
                float original = event.getAmount();
                float reduced = original * 0.65f;
                float mitigated = original - reduced;
                sov.storedMitigatedDamage = Math.min(SOVEREIGN_STORED_DMG_CAP,
                        sov.storedMitigatedDamage + mitigated * 0.25f);
                event.setAmount(reduced);
            }
            // Heavy interrupt hit (>= 12.0F damage) auto-releases active Hold-V charge
            if (event.getAmount() >= HOLD_INTERRUPT_DAMAGE && HOLD_CHARGES.containsKey(defender.getUUID())) {
                releaseHoldCharge(defender);
            }
        }

        // Prevent infinite recursion when capstone code itself deals damage
        if (Boolean.TRUE.equals(IN_CAPSTONE_DAMAGE.get())) {
            return;
        }

        // Outgoing player hooks
        if (source.getEntity() instanceof ServerPlayer attacker && victim != attacker) {
            // Zone 120%: +15% outgoing damage
            if (isZone120Active(attacker.getUUID())) {
                event.setAmount(event.getAmount() * 1.15f);
            }

            // Sovereign Avatar: outgoing melee swings send golden seismic cone waves forward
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
        Vec3 hDir = horizontalLook(player);
        Vec3 origin = player.position().add(0.0, 0.9, 0.0);

        List<LivingEntity> coneTargets = findConeTargets(player, origin, hDir, 6.5, 0.55);
        for (LivingEntity target : coneTargets) {
            if (target == primaryVictim) continue;
            dealCapstoneDamage(player, target, 0.75, 0.30f, false, true, 5.0, 0.03, 16.0f);
            double kb = isBoss(target) ? 0.18 : 0.48;
            target.push(hDir.x * kb, 0.14, hDir.z * kb);
            target.hurtMarked = true;
        }

        Vec3 aimAhead = player.position().add(hDir.scale(3.0));
        AnimeCapstoneVfxPacket.sendNear(level, player.getX(), player.getY(), player.getZ(),
                new AnimeCapstoneVfxPacket(ID_SOVEREIGN_ASTRAL_AVATAR, AnimeCapstoneVfxPacket.STAGE_TICK, player.getId(),
                        player.getX(), player.getY(), player.getZ(),
                        aimAhead.x, player.getY(), aimAhead.z,
                        6.5f, 10, 1.0f));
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
            HoldChargeState cancelledHold = HOLD_CHARGES.remove(id);
            if (cancelledHold != null && player.connection != null) {
                SkillTiming timing = TIMINGS.get(cancelledHold.branchId);
                S2CAnimeAnimPacket.sendToTrackingAndSelf(player, cancelledHold.branchId,
                        timing != null ? timing.durationTicks() : 20,
                        timing != null ? timing.climaxTick() : 10,
                        S2CAnimeAnimPacket.MODE_CANCEL, 1.0f);
            }
            if (ACTIVE_TOGGLES.containsKey(id)) {
                deactivateToggle(player, false);
            } else if (cancelledHold != null && player.connection != null) {
                SkillTreeManager.syncToClient(player);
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
        HOLD_CHARGES.clear();
        ACTIVE_TOGGLES.clear();
        ZONE_120_STATES.clear();
        SOVEREIGN_STATES.clear();
        DELAYED_CUTS.clear();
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
        HoldChargeState cancelledHold = HOLD_CHARGES.remove(id);
        ACTIVE_TOGGLES.remove(id);
        ZONE_120_STATES.remove(id);
        SOVEREIGN_STATES.remove(id);
        DELAYED_CUTS.removeIf(cut -> id.equals(cut.casterId()) || id.equals(cut.victimId()));
        clearZoneModifier(player);
        clearSovereignModifier(player);
        if (player.connection != null) {
            if (cancelledHold != null) {
                SkillTiming timing = TIMINGS.get(cancelledHold.branchId);
                S2CAnimeAnimPacket.sendToTrackingAndSelf(player, cancelledHold.branchId,
                        timing != null ? timing.durationTicks() : 20,
                        timing != null ? timing.climaxTick() : 10,
                        S2CAnimeAnimPacket.MODE_CANCEL, 1.0f);
            }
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
        if (candidates.isEmpty()) return null;
        return candidates.stream()
                .max(Comparator
                        .comparingInt((LivingEntity e) -> isBoss(e) ? 1 : 0)
                        .thenComparingDouble(LivingEntity::getMaxHealth)
                        .thenComparingDouble(LivingEntity::getHealth))
                .orElse(null);
    }

    /**
     * Boss-fair armor-piercing damage helper with re-entrancy protection and optional shield bypass.
     */
    private static void dealCapstoneDamage(ServerPlayer attacker, LivingEntity target,
                                           double adMultiplier, float armorPierce,
                                           boolean ignoreShield, boolean resetIframes,
                                           double bossBonusMax, double bossHpFractionCap, float bossHardCap) {
        if (!isValidTarget(attacker, target)) return;

        double baseAd = Mth.clamp(attacker.getAttributeValue(Attributes.ATTACK_DAMAGE), 4.0, 40.0);
        double total = baseAd * adMultiplier;

        if (isBoss(target)) {
            total += Math.min(bossBonusMax, target.getMaxHealth() * 0.015);
            double fractionCap = target.getMaxHealth() * bossHpFractionCap;
            double cap = Math.max(8.0, Math.min(bossHardCap, fractionCap));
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
