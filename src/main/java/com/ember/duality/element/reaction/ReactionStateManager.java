package com.ember.duality.element.reaction;

import com.ember.duality.Duality;
import com.ember.duality.element.*;
import com.ember.duality.element.behavior.DarknessBehavior;
import com.ember.duality.element.network.ElementNetwork;
import com.ember.duality.element.network.ReactionTriggeredPacket;
import com.ember.duality.element.reaction.effect.ReactionEffectExecutor;
import com.ember.duality.element.resistance.ReactionRules;
import com.ember.duality.element.resistance.ResistanceManager;
import com.ember.duality.element.resistance.ResistanceProfile;
import com.ember.duality.item.DualityDamageTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative manager for persistent elemental reaction states (Burning, Frozen, Electro-Charged,
 * Abyssal Decay, Sanctum, Sanctum Shred, Verdance, Verdance Sap, Blight, Elemental Suppression,
 * Hoarfrost Curse, Element Amp, Timed Reaction Slow, Jump Lock, and Superconductor Physical Shred).
 * Reaction states are logically distinct from Elemental Auras and Elemental Resistance Modifiers.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ReactionStateManager {

    public static final UUID FROZEN_SLOW_UUID = UUID.fromString("f0000001-0000-4000-8000-000000000001");
    public static final UUID SANCTUM_ARMOR_UUID = UUID.fromString("f0000001-0000-4000-8000-000000000002");
    public static final UUID SANCTUM_KNOCKBACK_UUID = UUID.fromString("f0000001-0000-4000-8000-000000000003");
    public static final UUID ABYSSAL_DECAY_ARMOR_UUID = UUID.fromString("f0000001-0000-4000-8000-000000000004");
    public static final UUID SANCTUM_SHRED_UUID = UUID.fromString("f0000001-0000-4000-8000-000000000005");
    public static final ResourceLocation SHATTER_ID = new ResourceLocation(Duality.MOD_ID, "shatter");
    private static final ResourceLocation BURNING_ID = new ResourceLocation(Duality.MOD_ID, "burning");
    private static final ResourceLocation ELECTRO_CHARGED_ID = new ResourceLocation(Duality.MOD_ID, "electro_charged");
    private static final ResourceLocation BLIGHT_ID = new ResourceLocation(Duality.MOD_ID, "blight");

    public static final double SANCTUM_ARMOR_BONUS = 3.0;
    public static final double SANCTUM_KNOCKBACK_BONUS = 0.4;
    public static final double SANCTUM_SHRED_ARMOR = -2.0;
    public static final double ABYSSAL_DECAY_ARMOR_REDUCTION = -0.10;
    public static final int FREEZE_IMMUNITY_TICKS = 60;
    public static final float MAX_COMBINED_HEAL_REDUCTION = 0.50f;
    public static final int SHATTER_SLOW_TICKS = 20;
    public static final int SHATTER_COOLDOWN_TICKS = 50;

    /**
     * The cadence every periodic reaction state runs at: one application per second, never faster.
     * Burning, Electro-Charged, Verdance and Blight all schedule through {@link #periodicInterval},
     * so this is the single place the rate is decided - both when a state starts and every time it
     * re-arms.
     */
    public static final int MIN_PERIODIC_INTERVAL_TICKS = 20;

    public record BurningState(long expireGameTime, long nextTickGameTime, float tickDamage, int intervalTicks, AfflictionSource source) {}
    public record FrozenState(long expireGameTime) {}
    public record ElectroChargedState(long expireGameTime, long nextTickGameTime, float tickDamage, int intervalTicks, AfflictionSource source) {}
    public record AbyssalDecayState(long expireGameTime, float healingReduction, double armorReduction) {}
    public record SanctumState(long expireGameTime) {}
    public record SanctumShredState(long expireGameTime) {}
    public record VerdanceState(long expireGameTime, long nextTickGameTime, float tickHeal, int intervalTicks) {}
    public record VerdanceSapState(long expireGameTime, float healingReduction) {}
    public record BlightState(long expireGameTime, long nextTickGameTime, float tickDamage, int intervalTicks, float healingReduction, AfflictionSource source) {}
    public record SuppressionState(long expireGameTime) {}
    public record HoarfrostState(long expireGameTime) {}
    public record ReactionSlowState(long expireGameTime, double slowAmount) {}
    public record JumpLockState(long expireGameTime) {}
    public record PhysicalShredState(long expireGameTime, float bonusMultiplier) {}
    public record LastHitRecord(float amount, long gameTime, @Nullable UUID attackerId) {}

    /**
     * One amp window per target. A window is either fixed ({@link #startElementAmp}: every matching
     * hit inside the duration is amped) or one-shot ({@link #startPrismWindow}: the first matching
     * hit spends it), and either keyed to one element or - with {@code anyElement} - open to every
     * element.
     */
    public record ElementAmpState(@Nullable ResourceLocation elementId, long expireGameTime,
                                  boolean anyElement, boolean consumedOnUse) {}

    private static final Map<UUID, BurningState> BURNING_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, FrozenState> FROZEN_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> FROZEN_IMMUNITY_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, ElectroChargedState> ELECTRO_CHARGED_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, AbyssalDecayState> ABYSSAL_DECAY_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, SanctumState> SANCTUM_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, SanctumShredState> SANCTUM_SHRED_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, VerdanceState> VERDANCE_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, VerdanceSapState> VERDANCE_SAP_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, BlightState> BLIGHT_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, SuppressionState> SUPPRESSION_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, HoarfrostState> HOARFROST_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, ElementAmpState> ELEMENT_AMP_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, ReactionSlowState> REACTION_SLOW_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, JumpLockState> JUMP_LOCK_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, PhysicalShredState> PHYSICAL_SHRED_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, LastHitRecord> LAST_DIRECT_HITS = new ConcurrentHashMap<>();

    private ReactionStateManager() {}

    /** Clamps a requested cadence to {@link #MIN_PERIODIC_INTERVAL_TICKS}. */
    private static int periodicInterval(int intervalTicks) {
        return Math.max(MIN_PERIODIC_INTERVAL_TICKS, intervalTicks);
    }

    /**
     * The next scheduled application, measured from now rather than from the slot that was due.
     * Measuring from now means a state that missed its slot - the entity unloaded, the server
     * stalled - resumes on the next full interval instead of firing a catch-up burst.
     */
    private static long nextPeriodicTick(long now, int intervalTicks) {
        return now + periodicInterval(intervalTicks);
    }

    /** Whether a periodic state is due to apply on this game tick. */
    private static boolean periodicDue(long now, long nextTickGameTime) {
        return now >= nextTickGameTime;
    }

    // ==========================================
    // TRIGGERING-HIT AMPLIFICATION (Melt / Steam / Eclipse)
    // ==========================================

    /**
     * Pure arithmetic for amplifying reactions (Melt 2.0x, Steam 1.65x, Eclipse 1.85x).
     * When a live triggering hit of {@code triggeringHit} damage just landed, returns the extra
     * bonus damage {@code (multiplier - 1.0) * triggeringHit}, clamped to {@code [0, maxBonus]}.
     * When no triggering hit exists ({@code triggeringHit <= 0}), returns {@code fallbackBurst}.
     */
    public static float computeAmplifiedBonus(float triggeringHit, float multiplier, float fallbackBurst, float maxBonus) {
        if (triggeringHit <= 0.0f || multiplier <= 1.0f) {
            return Math.max(0.0f, fallbackBurst);
        }
        float extra = triggeringHit * (multiplier - 1.0f);
        return Math.max(0.0f, Math.min(maxBonus, extra));
    }

    /**
     * Resolves the bonus damage for an amplifying opposite-element reaction on {@code target}.
     * If a direct hit landed on {@code target} within the last 2 ticks (from the same attacker if
     * known), consumes that hit record and returns the amplified bonus; otherwise returns
     * {@code fallbackBurst} (aura/environmental trigger or headless test).
     */
    public static float resolveAmplifiedBonus(@Nullable LivingEntity target,
                                              @Nullable AfflictionSource source,
                                              float multiplier,
                                              float fallbackBurst,
                                              float maxBonus) {
        if (target == null || target.level().isClientSide()) {
            return fallbackBurst;
        }
        UUID uuid = target.getUUID();
        LastHitRecord hit = LAST_DIRECT_HITS.get(uuid);
        if (hit == null) {
            return fallbackBurst;
        }
        long now = target.level().getGameTime();
        if (now - hit.gameTime() > 2L || hit.amount() <= 0.0f) {
            LAST_DIRECT_HITS.remove(uuid);
            return fallbackBurst;
        }
        UUID sourceEntity = source != null ? source.entityId() : null;
        if (sourceEntity != null && hit.attackerId() != null && !sourceEntity.equals(hit.attackerId())) {
            return fallbackBurst;
        }
        LAST_DIRECT_HITS.remove(uuid);
        return computeAmplifiedBonus(hit.amount(), multiplier, fallbackBurst, maxBonus);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRecordTriggeringHit(LivingHurtEvent event) {
        if (event.isCanceled() || ReactionEffectExecutor.isApplyingReactionDamage()) return;
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        float amount = event.getAmount();
        if (amount <= 0.0f) return;
        UUID attackerId = event.getSource().getEntity() != null ? event.getSource().getEntity().getUUID() : null;
        long now = entity.level().getGameTime();
        if (LAST_DIRECT_HITS.size() > 2048) {
            LAST_DIRECT_HITS.entrySet().removeIf(e -> now - e.getValue().gameTime() > 10L);
        }
        LAST_DIRECT_HITS.put(entity.getUUID(), new LastHitRecord(amount, now, attackerId));
    }

    // ==========================================
    // BURNING STATE (Nature + Fire) - Self-sustaining short DoT
    // ==========================================

    public static void startBurning(@Nullable LivingEntity entity, int durationTicks, float tickDamage, int intervalTicks, @Nullable AfflictionSource source) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
        long expireTime = now + Math.max(20, durationTicks);
        int interval = periodicInterval(intervalTicks);
        long nextTick = now + interval;
        AfflictionSource finalSource = source != null ? source : AfflictionSource.unknown();

        BURNING_STATES.put(uuid, new BurningState(expireTime, nextTick, tickDamage, interval, finalSource));

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=BURNING_STATE_START target={} duration={} tickDamage={}", uuid, durationTicks, tickDamage);
    }

    public static boolean isBurning(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return BURNING_STATES.containsKey(entity.getUUID());
    }

    public static void stopBurning(@Nullable LivingEntity entity) {
        if (entity == null) return;
        BURNING_STATES.remove(entity.getUUID());
    }

    public static void refreshBurning(@Nullable LivingEntity entity, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        BurningState existing = BURNING_STATES.get(uuid);
        if (existing != null) {
            long now = entity.level().getGameTime();
            long newExpire = now + Math.max(20, durationTicks);
            BURNING_STATES.put(uuid, new BurningState(newExpire, existing.nextTickGameTime(), existing.tickDamage(), existing.intervalTicks(), existing.source()));
        }
    }

    // ==========================================
    // FROZEN STATE (Water + Ice) - Hard CC + Immunity Window
    // ==========================================

    public static boolean isFreezeImmune(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return isFreezeImmune(entity.getUUID(), entity.level().getGameTime());
    }

    public static boolean isFreezeImmune(@Nullable UUID uuid, long currentGameTime) {
        if (uuid == null) return false;
        Long until = FROZEN_IMMUNITY_UNTIL.get(uuid);
        if (until == null) return false;
        if (currentGameTime >= until) {
            FROZEN_IMMUNITY_UNTIL.remove(uuid);
            return false;
        }
        return true;
    }

    public static void startFrozen(@Nullable LivingEntity entity, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
        if (isFreezeImmune(uuid, now)) return;

        long expireTime = now + Math.max(20, durationTicks);
        FROZEN_STATES.put(uuid, new FrozenState(expireTime));
        applyFrozenMovementModifier(entity);

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=FROZEN_STATE_START target={} duration={}", uuid, durationTicks);
    }

    public static boolean isFrozen(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return FROZEN_STATES.containsKey(entity.getUUID());
    }

    public static void stopFrozen(@Nullable LivingEntity entity) {
        if (entity == null) return;
        FrozenState removed = FROZEN_STATES.remove(entity.getUUID());
        removeFrozenMovementModifier(entity);
        if (removed != null && entity.level() != null && !entity.level().isClientSide()) {
            FROZEN_IMMUNITY_UNTIL.put(entity.getUUID(), entity.level().getGameTime() + FREEZE_IMMUNITY_TICKS);
        }
    }

    private static void applyFrozenMovementModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr != null && attr.getModifier(FROZEN_SLOW_UUID) == null) {
            attr.addTransientModifier(new AttributeModifier(FROZEN_SLOW_UUID, "Duality Frozen Hard CC", -1.0, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    private static void removeFrozenMovementModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr != null && attr.getModifier(FROZEN_SLOW_UUID) != null) {
            attr.removeModifier(FROZEN_SLOW_UUID);
        }
    }

    // ==========================================
    // TIMED REACTION SLOW STATE (Magnetize, etc.)
    // ==========================================

    public static void startReactionSlow(@Nullable LivingEntity entity, int durationTicks, double slowAmount) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive() || slowAmount >= 0.0) return;
        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
        long expireTime = now + Math.max(1, durationTicks);

        REACTION_SLOW_STATES.put(uuid, new ReactionSlowState(expireTime, slowAmount));
        applyReactionSlowModifier(entity, slowAmount);

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=REACTION_SLOW_START target={} duration={} slow={}", uuid, durationTicks, slowAmount);
    }

    public static boolean isReactionSlowed(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        ReactionSlowState state = REACTION_SLOW_STATES.get(entity.getUUID());
        if (state == null) return false;
        if (entity.level() != null && entity.level().getGameTime() > state.expireGameTime()) {
            stopReactionSlow(entity);
            return false;
        }
        return true;
    }

    public static void stopReactionSlow(@Nullable LivingEntity entity) {
        if (entity == null) return;
        REACTION_SLOW_STATES.remove(entity.getUUID());
        removeReactionSlowModifier(entity);
    }

    private static void applyReactionSlowModifier(LivingEntity entity, double slowAmount) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr != null) {
            if (attr.getModifier(ReactionEffectExecutor.REACTION_SLOW_UUID) != null) {
                attr.removeModifier(ReactionEffectExecutor.REACTION_SLOW_UUID);
            }
            attr.addTransientModifier(new AttributeModifier(
                    ReactionEffectExecutor.REACTION_SLOW_UUID, "Reaction Slow", slowAmount, AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }

    private static void removeReactionSlowModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr != null && attr.getModifier(ReactionEffectExecutor.REACTION_SLOW_UUID) != null) {
            attr.removeModifier(ReactionEffectExecutor.REACTION_SLOW_UUID);
        }
    }

    // ==========================================
    // JUMP-LOCK STATE (Mudslide) - No negative Jump Boost icon
    // ==========================================

    public static void startJumpLock(@Nullable LivingEntity entity, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        long expireTime = entity.level().getGameTime() + Math.max(1, durationTicks);
        JUMP_LOCK_STATES.put(entity.getUUID(), new JumpLockState(expireTime));
        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=JUMP_LOCK_START target={} duration={}", entity.getUUID(), durationTicks);
    }

    public static boolean isJumpLocked(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        JumpLockState state = JUMP_LOCK_STATES.get(entity.getUUID());
        if (state == null) return false;
        if (entity.level() != null && entity.level().getGameTime() > state.expireGameTime()) {
            JUMP_LOCK_STATES.remove(entity.getUUID());
            return false;
        }
        return true;
    }

    public static void stopJumpLock(@Nullable LivingEntity entity) {
        if (entity == null) return;
        JUMP_LOCK_STATES.remove(entity.getUUID());
    }

    @SubscribeEvent
    public static void onLivingJump(LivingEvent.LivingJumpEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || !isJumpLocked(entity)) return;
        Vec3 v = entity.getDeltaMovement();
        if (v.y > 0.0) {
            entity.setDeltaMovement(v.x, 0.0, v.z);
            entity.hurtMarked = true;
        }
    }

    // ==========================================
    // SUPERCONDUCTOR PHYSICAL SHRED STATE (-20% Physical RES)
    // ==========================================

    public static void startPhysicalShred(@Nullable LivingEntity entity, int durationTicks, float bonusMultiplier) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive() || bonusMultiplier <= 0.0f) return;
        long expireTime = entity.level().getGameTime() + Math.max(20, durationTicks);
        PHYSICAL_SHRED_STATES.put(entity.getUUID(), new PhysicalShredState(expireTime, bonusMultiplier));
        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=PHYSICAL_SHRED_START target={} duration={} bonus={}", entity.getUUID(), durationTicks, bonusMultiplier);
    }

    public static float getPhysicalDamageMultiplier(@Nullable LivingEntity entity) {
        if (entity == null) return 1.0f;
        PhysicalShredState state = PHYSICAL_SHRED_STATES.get(entity.getUUID());
        if (state == null) return 1.0f;
        if (entity.level() != null && entity.level().getGameTime() > state.expireGameTime()) {
            PHYSICAL_SHRED_STATES.remove(entity.getUUID());
            return 1.0f;
        }
        return 1.0f + state.bonusMultiplier();
    }

    public static void stopPhysicalShred(@Nullable LivingEntity entity) {
        if (entity == null) return;
        PHYSICAL_SHRED_STATES.remove(entity.getUUID());
    }

    @SubscribeEvent
    public static void onPhysicalShredHurt(LivingHurtEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        float mult = getPhysicalDamageMultiplier(entity);
        if (mult <= 1.0f) return;
        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_ARMOR) || source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)) {
            return;
        }
        event.setAmount(event.getAmount() * mult);
    }

    // ==========================================
    // ELECTRO-CHARGED STATE (Water + Lightning) - Self-sustaining short DoT
    // ==========================================

    public static void startElectroCharged(@Nullable LivingEntity entity, int durationTicks, float tickDamage, int intervalTicks, @Nullable AfflictionSource source) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
        long expireTime = now + Math.max(20, durationTicks);
        int interval = periodicInterval(intervalTicks);
        long nextTick = now + interval;
        AfflictionSource finalSource = source != null ? source : AfflictionSource.unknown();

        ELECTRO_CHARGED_STATES.put(uuid, new ElectroChargedState(expireTime, nextTick, tickDamage, interval, finalSource));

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=ELECTRO_CHARGED_START target={} duration={} tickDamage={}", uuid, durationTicks, tickDamage);
    }

    public static boolean isElectroCharged(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return ELECTRO_CHARGED_STATES.containsKey(entity.getUUID());
    }

    public static void stopElectroCharged(@Nullable LivingEntity entity) {
        if (entity == null) return;
        ELECTRO_CHARGED_STATES.remove(entity.getUUID());
    }

    public static void refreshElectroCharged(@Nullable LivingEntity entity, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        ElectroChargedState existing = ELECTRO_CHARGED_STATES.get(uuid);
        if (existing != null) {
            long now = entity.level().getGameTime();
            long newExpire = now + Math.max(20, durationTicks);
            ELECTRO_CHARGED_STATES.put(uuid, new ElectroChargedState(newExpire, existing.nextTickGameTime(), existing.tickDamage(), existing.intervalTicks(), existing.source()));
        }
    }

    // ==========================================
    // ABYSSAL DECAY STATE (Darkness + Water) - Heal reduction + -10% Armor
    // ==========================================

    public static void startAbyssalDecay(@Nullable LivingEntity entity, int durationTicks, float healingReduction) {
        startAbyssalDecay(entity, durationTicks, healingReduction, ABYSSAL_DECAY_ARMOR_REDUCTION);
    }

    public static void startAbyssalDecay(@Nullable LivingEntity entity, int durationTicks, float healingReduction, double armorReduction) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
        long expireTime = now + Math.max(20, durationTicks);

        ABYSSAL_DECAY_STATES.put(uuid, new AbyssalDecayState(expireTime, healingReduction, armorReduction));
        applyAbyssalDecayArmorModifier(entity, armorReduction);

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=ABYSSAL_DECAY_START target={} duration={} healingReduction={} armorReduction={}",
                uuid, durationTicks, healingReduction, armorReduction);
    }

    public static boolean isAbyssalDecay(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return ABYSSAL_DECAY_STATES.containsKey(entity.getUUID());
    }

    private static void applyAbyssalDecayArmorModifier(LivingEntity entity, double armorReduction) {
        if (entity == null || entity.level().isClientSide() || armorReduction >= 0.0) return;
        AttributeInstance armor = entity.getAttribute(Attributes.ARMOR);
        if (armor != null && armor.getModifier(ABYSSAL_DECAY_ARMOR_UUID) == null) {
            armor.addTransientModifier(new AttributeModifier(
                    ABYSSAL_DECAY_ARMOR_UUID, "Duality Abyssal Decay Armor Shred", armorReduction, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    private static void removeAbyssalDecayArmorModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance armor = entity.getAttribute(Attributes.ARMOR);
        if (armor != null && armor.getModifier(ABYSSAL_DECAY_ARMOR_UUID) != null) {
            armor.removeModifier(ABYSSAL_DECAY_ARMOR_UUID);
        }
    }

    /**
     * Combined reaction-state healing-received multiplier. Abyssal Decay, Blight, and Verdance Sap
     * take the strongest single reduction rather than compounding, and are further capped alongside
     * Darkness aura reduction at {@link #MAX_COMBINED_HEAL_REDUCTION} (-50%).
     */
    public static float getHealingMultiplier(@Nullable LivingEntity entity) {
        if (entity == null) return 1.0f;
        UUID uuid = entity.getUUID();
        float multiplier = 1.0f;

        AbyssalDecayState decay = ABYSSAL_DECAY_STATES.get(uuid);
        if (decay != null) {
            multiplier = Math.min(multiplier, Math.max(0.0f, 1.0f - decay.healingReduction()));
        }
        BlightState blight = BLIGHT_STATES.get(uuid);
        if (blight != null) {
            multiplier = Math.min(multiplier, Math.max(0.0f, 1.0f - blight.healingReduction()));
        }
        VerdanceSapState sap = VERDANCE_SAP_STATES.get(uuid);
        if (sap != null) {
            multiplier = Math.min(multiplier, Math.max(0.0f, 1.0f - sap.healingReduction()));
        }
        return Math.max(1.0f - MAX_COMBINED_HEAL_REDUCTION, multiplier);
    }

    /**
     * Pure arithmetic for the combined Darkness-aura + reaction-state healing multiplier,
     * hard-floored at {@code 1.0f - MAX_COMBINED_HEAL_REDUCTION} (0.50 = -50% max cut).
     */
    public static float combinedHealingMultiplier(float darknessReduction, float reactionMultiplier) {
        float darkMult = Math.max(0.0f, Math.min(1.0f, 1.0f - Math.max(0.0f, darknessReduction)));
        float reactMult = Math.max(0.0f, Math.min(1.0f, reactionMultiplier));
        return Math.max(1.0f - MAX_COMBINED_HEAL_REDUCTION, darkMult * reactMult);
    }

    public static void stopAbyssalDecay(@Nullable LivingEntity entity) {
        if (entity == null) return;
        ABYSSAL_DECAY_STATES.remove(entity.getUUID());
        removeAbyssalDecayArmorModifier(entity);
    }

    // ==========================================
    // SANCTUM STATE (Light + Earth) - Ally buff (+3 Armor) / Hostile shred (-2 Armor)
    // ==========================================

    public static void startSanctum(@Nullable LivingEntity entity, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
        long expireTime = now + Math.max(20, durationTicks);

        SANCTUM_STATES.put(uuid, new SanctumState(expireTime));
        applySanctumModifiers(entity);

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SANCTUM_STATE_START target={} duration={}", uuid, durationTicks);
    }

    public static boolean isSanctum(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return SANCTUM_STATES.containsKey(entity.getUUID());
    }

    public static void stopSanctum(@Nullable LivingEntity entity) {
        if (entity == null) return;
        SANCTUM_STATES.remove(entity.getUUID());
        removeSanctumModifiers(entity);
    }

    public static void startSanctumShred(@Nullable LivingEntity entity, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
        long expireTime = now + Math.max(20, durationTicks);

        SANCTUM_SHRED_STATES.put(uuid, new SanctumShredState(expireTime));
        applySanctumShredModifier(entity);

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SANCTUM_SHRED_START target={} duration={}", uuid, durationTicks);
    }

    public static boolean isSanctumShredded(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return SANCTUM_SHRED_STATES.containsKey(entity.getUUID());
    }

    public static void stopSanctumShred(@Nullable LivingEntity entity) {
        if (entity == null) return;
        SANCTUM_SHRED_STATES.remove(entity.getUUID());
        removeSanctumShredModifier(entity);
    }

    private static void applySanctumModifiers(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance armor = entity.getAttribute(Attributes.ARMOR);
        if (armor != null && armor.getModifier(SANCTUM_ARMOR_UUID) == null) {
            armor.addTransientModifier(new AttributeModifier(SANCTUM_ARMOR_UUID, "Duality Sanctum Armor", SANCTUM_ARMOR_BONUS, AttributeModifier.Operation.ADDITION));
        }
        AttributeInstance kb = entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kb != null && kb.getModifier(SANCTUM_KNOCKBACK_UUID) == null) {
            kb.addTransientModifier(new AttributeModifier(SANCTUM_KNOCKBACK_UUID, "Duality Sanctum Knockback Resistance", SANCTUM_KNOCKBACK_BONUS, AttributeModifier.Operation.ADDITION));
        }
    }

    private static void removeSanctumModifiers(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance armor = entity.getAttribute(Attributes.ARMOR);
        if (armor != null && armor.getModifier(SANCTUM_ARMOR_UUID) != null) {
            armor.removeModifier(SANCTUM_ARMOR_UUID);
        }
        AttributeInstance kb = entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kb != null && kb.getModifier(SANCTUM_KNOCKBACK_UUID) != null) {
            kb.removeModifier(SANCTUM_KNOCKBACK_UUID);
        }
    }

    private static void applySanctumShredModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance armor = entity.getAttribute(Attributes.ARMOR);
        if (armor != null && armor.getModifier(SANCTUM_SHRED_UUID) == null) {
            armor.addTransientModifier(new AttributeModifier(SANCTUM_SHRED_UUID, "Duality Sanctum Armor Shred", SANCTUM_SHRED_ARMOR, AttributeModifier.Operation.ADDITION));
        }
    }

    private static void removeSanctumShredModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance armor = entity.getAttribute(Attributes.ARMOR);
        if (armor != null && armor.getModifier(SANCTUM_SHRED_UUID) != null) {
            armor.removeModifier(SANCTUM_SHRED_UUID);
        }
    }

    // ==========================================
    // VERDANCE STATE (Light + Nature) - Ally heal / Hostile minor heal-cut
    // ==========================================

    /** Periodic regeneration for allies. */
    public static void startVerdance(@Nullable LivingEntity entity, int durationTicks, float tickHeal, int intervalTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
        long expireTime = now + Math.max(20, durationTicks);
        int interval = periodicInterval(intervalTicks);
        long nextTick = now + interval;

        VERDANCE_STATES.put(uuid, new VerdanceState(expireTime, nextTick, tickHeal, interval));

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=VERDANCE_STATE_START target={} duration={} tickHeal={}", uuid, durationTicks, tickHeal);
    }

    public static boolean isVerdance(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return VERDANCE_STATES.containsKey(entity.getUUID());
    }

    public static void stopVerdance(@Nullable LivingEntity entity) {
        if (entity == null) return;
        VERDANCE_STATES.remove(entity.getUUID());
    }

    public static void startVerdanceSap(@Nullable LivingEntity entity, int durationTicks, float healingReduction) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        long expireTime = entity.level().getGameTime() + Math.max(20, durationTicks);
        VERDANCE_SAP_STATES.put(entity.getUUID(), new VerdanceSapState(expireTime, healingReduction));
        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=VERDANCE_SAP_START target={} duration={} healingReduction={}", entity.getUUID(), durationTicks, healingReduction);
    }

    public static boolean isVerdanceSapped(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return VERDANCE_SAP_STATES.containsKey(entity.getUUID());
    }

    public static void stopVerdanceSap(@Nullable LivingEntity entity) {
        if (entity == null) return;
        VERDANCE_SAP_STATES.remove(entity.getUUID());
    }

    // ==========================================
    // BLIGHT STATE (Darkness + Nature) - life denial conflict
    // ==========================================

    public static void startBlight(@Nullable LivingEntity entity, int durationTicks, float tickDamage, int intervalTicks, float healingReduction) {
        startBlight(entity, durationTicks, tickDamage, intervalTicks, healingReduction, null);
    }

    public static void startBlight(@Nullable LivingEntity entity, int durationTicks, float tickDamage, int intervalTicks, float healingReduction, @Nullable AfflictionSource source) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
        long expireTime = now + Math.max(20, durationTicks);
        int interval = periodicInterval(intervalTicks);
        long nextTick = now + interval;
        AfflictionSource finalSource = source != null ? source : AfflictionSource.unknown();

        BLIGHT_STATES.put(uuid, new BlightState(expireTime, nextTick, tickDamage, interval, healingReduction, finalSource));

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=BLIGHT_STATE_START target={} duration={} tickDamage={} healingReduction={}", uuid, durationTicks, tickDamage, healingReduction);
    }

    public static boolean isBlight(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return BLIGHT_STATES.containsKey(entity.getUUID());
    }

    public static void stopBlight(@Nullable LivingEntity entity) {
        if (entity == null) return;
        BLIGHT_STATES.remove(entity.getUUID());
    }

    // ==========================================
    // ELEMENTAL SUPPRESSION STATE (Eclipse / Void Current)
    // ==========================================

    /** Temporarily denies all new elemental aura application on the target. */
    public static void startSuppression(@Nullable LivingEntity entity, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
        long expireTime = now + Math.max(20, durationTicks);

        SUPPRESSION_STATES.put(uuid, new SuppressionState(expireTime));

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SUPPRESSION_STATE_START target={} duration={}", uuid, durationTicks);
    }

    public static boolean isSuppressed(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return SUPPRESSION_STATES.containsKey(entity.getUUID());
    }

    public static void stopSuppression(@Nullable LivingEntity entity) {
        if (entity == null) return;
        SUPPRESSION_STATES.remove(entity.getUUID());
    }

    // ==========================================
    // HOARFROST CURSE STATE (Darkness + Ice)
    // ==========================================

    public static void startHoarfrostCurse(@Nullable LivingEntity entity, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        long expireTime = entity.level().getGameTime() + Math.max(20, durationTicks);
        HOARFROST_STATES.put(entity.getUUID(), new HoarfrostState(expireTime));
        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=HOARFROST_CURSE_START target={} duration={}", entity.getUUID(), durationTicks);
    }

    public static boolean isHoarfrostCursed(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return HOARFROST_STATES.containsKey(entity.getUUID());
    }

    public static void stopHoarfrostCurse(@Nullable LivingEntity entity) {
        if (entity == null) return;
        HOARFROST_STATES.remove(entity.getUUID());
    }

    // ==========================================
    // HOARFROST COUNTERPLAY (fire thaws the curse)
    // ==========================================

    /**
     * The Hoarfrost Curse's counterplay: fire damage thaws it. Any fire-flavoured hurt - a burning
     * weapon, a Fire aura's burn tick, lava - strips the curse's slow and wither along with the
     * curse itself, so the answer to a cursed target is the element Ice fears. This is the only
     * thing this handler does; it must not become a second damage pipeline, so it never touches
     * the event's amount.
     */
    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        if (!event.getSource().is(DamageTypeTags.IS_FIRE)) return;
        if (!isHoarfrostCursed(entity)) return;

        stopHoarfrostCurse(entity);
        entity.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        entity.removeEffect(MobEffects.WITHER);
        entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4f, 1.4f);

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=HOARFROST_CURSE_THAW target={} source=fire", entity.getUUID());
    }

    // ==========================================
    // ELEMENT AMP STATE (Overgrowth roots / Prism refraction)
    // ==========================================

    /** While the window holds, the named element's skill damage on this target lands at this multiplier. */
    public static final float ELEMENT_AMP_MULTIPLIER = 1.20f;

    public static void startElementAmp(@Nullable LivingEntity entity, @Nullable ResourceLocation elementId, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive() || elementId == null) return;
        long expireTime = entity.level().getGameTime() + Math.max(20, durationTicks);
        ELEMENT_AMP_STATES.put(entity.getUUID(), new ElementAmpState(elementId, expireTime, false, false));
        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=ELEMENT_AMP_START target={} element={} duration={}", entity.getUUID(), elementId, durationTicks);
    }

    public static void startPrismWindow(@Nullable LivingEntity entity, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        long expireTime = entity.level().getGameTime() + Math.max(20, durationTicks);
        ELEMENT_AMP_STATES.put(entity.getUUID(), new ElementAmpState(null, expireTime, true, true));
        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=PRISM_WINDOW_START target={} duration={}", entity.getUUID(), durationTicks);
    }

    public static float elementAmpMultiplier(@Nullable LivingEntity entity, @Nullable ResourceLocation elementId) {
        if (entity == null || elementId == null) return 1.0f;
        ElementAmpState amp = ELEMENT_AMP_STATES.get(entity.getUUID());
        if (amp == null) return 1.0f;
        if (entity.level().getGameTime() > amp.expireGameTime()) {
            ELEMENT_AMP_STATES.remove(entity.getUUID());
            return 1.0f;
        }
        return amp.anyElement() || elementId.equals(amp.elementId()) ? ELEMENT_AMP_MULTIPLIER : 1.0f;
    }

    public static void consumeElementAmp(@Nullable LivingEntity entity, @Nullable ResourceLocation elementId) {
        if (entity == null || elementId == null) return;
        ElementAmpState amp = ELEMENT_AMP_STATES.get(entity.getUUID());
        if (amp == null || !amp.consumedOnUse()) return;
        if (amp.anyElement() || elementId.equals(amp.elementId())) {
            ELEMENT_AMP_STATES.remove(entity.getUUID());
            Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=PRISM_WINDOW_SPENT target={} element={}", entity.getUUID(), elementId);
        }
    }

    public static void stopElementAmp(@Nullable LivingEntity entity) {
        if (entity == null) return;
        ELEMENT_AMP_STATES.remove(entity.getUUID());
    }

    // ==========================================
    // THIRD ELEMENT RESET / PAIR STATE CLEAR
    // ==========================================

    public static void onAurasReset(@Nullable LivingEntity entity) {
        if (entity == null) return;
        UUID uuid = entity.getUUID();
        BURNING_STATES.remove(uuid);
        stopFrozen(entity);
        ELECTRO_CHARGED_STATES.remove(uuid);
        stopAbyssalDecay(entity);
        stopSanctum(entity);
        stopSanctumShred(entity);
        VERDANCE_STATES.remove(uuid);
        VERDANCE_SAP_STATES.remove(uuid);
        BLIGHT_STATES.remove(uuid);
        SUPPRESSION_STATES.remove(uuid);
        HOARFROST_STATES.remove(uuid);
        ELEMENT_AMP_STATES.remove(uuid);
        stopReactionSlow(entity);
        JUMP_LOCK_STATES.remove(uuid);
        PHYSICAL_SHRED_STATES.remove(uuid);
    }

    // ==========================================
    // TICK & LIFECYCLE HOOKS
    // ==========================================

    private static DamageSource dotDamageSource(LivingEntity target, @Nullable AfflictionSource source) {
        if (source != null && source.entityId() != null && target.level() instanceof ServerLevel serverLevel
                && serverLevel.getEntity(source.entityId()) instanceof LivingEntity attacker) {
            return target.damageSources().indirectMagic(attacker, attacker);
        }
        return target.damageSources().magic();
    }

    private static float scaledDotDamage(LivingEntity target, ResourceLocation elementId, ResourceLocation reactionId, float baseDamage) {
        if (baseDamage <= 0.0f) return 0.0f;
        if (ResistanceManager.hasImmunity(target, elementId) || ResistanceManager.isReactionBlocked(target, reactionId)) {
            return 0.0f;
        }
        ResistanceProfile profile = ResistanceManager.getProfile(target);
        float mult = ResistanceManager.calculateMultiplier(target, elementId) * profile.getDamageOverTimeMultiplier();
        return Math.max(0.0f, baseDamage * mult);
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        if (BURNING_STATES.isEmpty() && FROZEN_STATES.isEmpty() && ELECTRO_CHARGED_STATES.isEmpty()
                && ABYSSAL_DECAY_STATES.isEmpty() && SANCTUM_STATES.isEmpty() && SANCTUM_SHRED_STATES.isEmpty()
                && VERDANCE_STATES.isEmpty() && VERDANCE_SAP_STATES.isEmpty()
                && BLIGHT_STATES.isEmpty() && SUPPRESSION_STATES.isEmpty() && HOARFROST_STATES.isEmpty()
                && ELEMENT_AMP_STATES.isEmpty() && REACTION_SLOW_STATES.isEmpty()
                && JUMP_LOCK_STATES.isEmpty() && PHYSICAL_SHRED_STATES.isEmpty()) {
            return;
        }

        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();

        // 1. Tick Burning State (self-sustaining short DoT; both auras consumed at trigger)
        BurningState burning = BURNING_STATES.get(uuid);
        if (burning != null) {
            if (now > burning.expireGameTime()) {
                stopBurning(entity);
            } else if (periodicDue(now, burning.nextTickGameTime())) {
                BURNING_STATES.put(uuid, new BurningState(burning.expireGameTime(), nextPeriodicTick(now, burning.intervalTicks()), burning.tickDamage(), burning.intervalTicks(), burning.source()));
                float dmg = scaledDotDamage(entity, ElementIds.FIRE, BURNING_ID, burning.tickDamage());
                if (dmg > 0.0f) {
                    DamageSource ds = dotDamageSource(entity, burning.source());
                    dmg = applyMasteryReactionBonus(dmg, ds.getEntity());
                    entity.hurt(ds, dmg);
                }
            }
        }

        // 2. Tick Frozen State (Hard CC)
        FrozenState frozen = FROZEN_STATES.get(uuid);
        if (frozen != null) {
            if (now > frozen.expireGameTime()) {
                stopFrozen(entity);
            } else {
                entity.setDeltaMovement(new Vec3(0, Math.min(0, entity.getDeltaMovement().y), 0));
                applyFrozenMovementModifier(entity);
            }
        }

        // 3. Tick Electro-Charged State (self-sustaining short DoT; Lightning consumed at trigger)
        ElectroChargedState electro = ELECTRO_CHARGED_STATES.get(uuid);
        if (electro != null) {
            if (now > electro.expireGameTime()) {
                stopElectroCharged(entity);
            } else if (periodicDue(now, electro.nextTickGameTime())) {
                ELECTRO_CHARGED_STATES.put(uuid, new ElectroChargedState(electro.expireGameTime(), nextPeriodicTick(now, electro.intervalTicks()), electro.tickDamage(), electro.intervalTicks(), electro.source()));
                float dmg = scaledDotDamage(entity, ElementIds.LIGHTNING, ELECTRO_CHARGED_ID, electro.tickDamage());
                if (dmg > 0.0f) {
                    DamageSource ds = dotDamageSource(entity, electro.source());
                    dmg = applyMasteryReactionBonus(dmg, ds.getEntity());
                    entity.hurt(ds, dmg);
                }
            }
        }

        // 4. Tick Abyssal Decay State (heal reduction + -10% armor)
        AbyssalDecayState decay = ABYSSAL_DECAY_STATES.get(uuid);
        if (decay != null) {
            if (now > decay.expireGameTime()) {
                stopAbyssalDecay(entity);
            } else {
                applyAbyssalDecayArmorModifier(entity, decay.armorReduction());
            }
        }

        // 5. Tick Sanctum State (ally defensive field) and Sanctum Shred (hostile -2 armor)
        SanctumState sanctum = SANCTUM_STATES.get(uuid);
        if (sanctum != null) {
            if (now > sanctum.expireGameTime()) {
                stopSanctum(entity);
            } else {
                applySanctumModifiers(entity);
            }
        }

        SanctumShredState sanctumShred = SANCTUM_SHRED_STATES.get(uuid);
        if (sanctumShred != null) {
            if (now > sanctumShred.expireGameTime()) {
                stopSanctumShred(entity);
            } else {
                applySanctumShredModifier(entity);
            }
        }

        // 6. Tick Verdance State (ally periodic regeneration) and Verdance Sap (hostile heal-cut)
        VerdanceState verdance = VERDANCE_STATES.get(uuid);
        if (verdance != null) {
            if (now > verdance.expireGameTime()) {
                stopVerdance(entity);
            } else if (periodicDue(now, verdance.nextTickGameTime())) {
                VERDANCE_STATES.put(uuid, new VerdanceState(verdance.expireGameTime(), nextPeriodicTick(now, verdance.intervalTicks()), verdance.tickHeal(), verdance.intervalTicks()));
                entity.heal(verdance.tickHeal());
            }
        }

        VerdanceSapState sap = VERDANCE_SAP_STATES.get(uuid);
        if (sap != null && now > sap.expireGameTime()) {
            stopVerdanceSap(entity);
        }

        // 7. Tick Blight State (self-sustaining DoT; no fuel aura required)
        BlightState blight = BLIGHT_STATES.get(uuid);
        if (blight != null) {
            if (now > blight.expireGameTime()) {
                stopBlight(entity);
            } else if (periodicDue(now, blight.nextTickGameTime())) {
                BLIGHT_STATES.put(uuid, new BlightState(blight.expireGameTime(), nextPeriodicTick(now, blight.intervalTicks()), blight.tickDamage(), blight.intervalTicks(), blight.healingReduction(), blight.source()));
                float dmg = scaledDotDamage(entity, ElementIds.DARKNESS, BLIGHT_ID, blight.tickDamage());
                if (dmg > 0.0f) {
                    DamageSource ds = dotDamageSource(entity, blight.source());
                    dmg = applyMasteryReactionBonus(dmg, ds.getEntity());
                    entity.hurt(ds, dmg);
                }
            }
        }

        // 8. Tick Elemental Suppression State
        SuppressionState suppression = SUPPRESSION_STATES.get(uuid);
        if (suppression != null && now > suppression.expireGameTime()) {
            stopSuppression(entity);
        }

        // 9. Tick Hoarfrost Curse State
        HoarfrostState hoarfrost = HOARFROST_STATES.get(uuid);
        if (hoarfrost != null && now > hoarfrost.expireGameTime()) {
            stopHoarfrostCurse(entity);
        }

        // 10. Tick Element Amp State
        ElementAmpState amp = ELEMENT_AMP_STATES.get(uuid);
        if (amp != null && now > amp.expireGameTime()) {
            stopElementAmp(entity);
        }

        // 11. Tick Timed Reaction Slow State (Magnetize, etc.)
        ReactionSlowState slow = REACTION_SLOW_STATES.get(uuid);
        if (slow != null && now > slow.expireGameTime()) {
            stopReactionSlow(entity);
        }

        // 12. Tick Jump Lock State (Mudslide)
        JumpLockState jumpLock = JUMP_LOCK_STATES.get(uuid);
        if (jumpLock != null && now > jumpLock.expireGameTime()) {
            stopJumpLock(entity);
        }

        // 13. Tick Physical Shred State (Superconductor)
        PhysicalShredState physShred = PHYSICAL_SHRED_STATES.get(uuid);
        if (physShred != null && now > physShred.expireGameTime()) {
            stopPhysicalShred(entity);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        float reactionMult = getHealingMultiplier(entity);
        if (reactionMult >= 1.0f) return;

        // ElementStatusCombatHandler runs at NORMAL priority and already applied Darkness reduction.
        // Cap the combined Darkness + reaction heal reduction at MAX_COMBINED_HEAL_REDUCTION (-50%).
        AfflictionSnapshot darkness = ElementAPI.getElement(entity, ElementIds.DARKNESS);
        float darkCut = darkness != null ? DarknessBehavior.healingReduction(darkness.stackCount()) : 0.0f;
        float darkMult = Math.max(0.01f, 1.0f - darkCut);
        float desiredCombined = combinedHealingMultiplier(darkCut, reactionMult);
        float extraFactor = Math.min(1.0f, desiredCombined / darkMult);
        if (extraFactor < 1.0f) {
            event.setAmount(event.getAmount() * extraFactor);
        }
    }

    // ==========================================
    // HARD CC ENFORCEMENT & SHATTER TRIGGER
    // ==========================================

    @SubscribeEvent
    public static void onPlayerAttack(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player != null && isFrozen(player)) {
            event.setCanceled(true);
            player.displayClientMessage(Component.literal("Cannot attack while Frozen!"), true);
        }
    }

    @SubscribeEvent
    public static void onLivingAttack(LivingAttackEvent event) {
        if (event.getSource().getEntity() instanceof LivingEntity attacker && isFrozen(attacker)) {
            event.setCanceled(true);
        }
    }

    /**
     * Physical Shatter trigger: preserves the player's melee hit (never cancels it!) and adds the
     * scaled {@code ShatterReaction.SHATTER_DAMAGE} bonus on top of the triggering hit.
     */
    @SubscribeEvent
    public static void onPhysicalShatterHurt(LivingHurtEvent event) {
        if (event.isCanceled()) return;
        LivingEntity target = event.getEntity();
        if (target == null || target.level().isClientSide() || !target.isAlive() || !isFrozen(target)) return;
        if (!(event.getSource().getEntity() instanceof Player player)) return;
        if (event.getSource().isIndirect()
                || event.getSource().is(DamageTypes.MAGIC)
                || event.getSource().is(DamageTypes.INDIRECT_MAGIC)) {
            return;
        }

        long now = target.level().getGameTime();
        if (ReactionManager.isCoolingDown(target.getUUID(), SHATTER_ID, now)
                || ResistanceManager.isReactionBlocked(target, SHATTER_ID)) {
            return;
        }

        float bonus = applyMasteryReactionBonus(computePhysicalShatterBonus(target), player);
        if (bonus > 0.0f) {
            event.setAmount(event.getAmount() + bonus);
        }
        applyShatterAftermath(target, player, bonus);
    }

    private static float applyMasteryReactionBonus(float damage, @Nullable net.minecraft.world.entity.Entity sourceEntity) {
        if (damage > 0.0f && sourceEntity instanceof net.minecraft.server.level.ServerPlayer sp) {
            double bonus = com.ember.duality.mastery.CodexMasteryBlessings.reactionDamageBonus(sp)
                    + com.ember.duality.skilltree.SkillTreeStatEngine.getReactionDamageBonus(sp);
            if (bonus > 0.0) {
                return damage * (float) (1.0 + bonus);
            }
        }
        return damage;
    }

    /**
     * Computes the boss/resistance-scaled physical Shatter bonus from the single source of truth
     * {@code ShatterReaction.SHATTER_DAMAGE}.
     */
    public static float computePhysicalShatterBonus(@Nullable LivingEntity target) {
        if (target == null) return com.ember.duality.element.reaction.executor.ShatterReaction.SHATTER_DAMAGE;
        return ReactionRules.calculateDamage(target, ElementIds.ICE,
                com.ember.duality.element.reaction.executor.ShatterReaction.SHATTER_DAMAGE);
    }

    /**
     * Programmatic Shatter trigger helper: deals the scaled Shatter bonus through i-frames without
     * canceling any triggering melee hit, then applies Shatter's freeze break and aftermath.
     */
    public static void triggerShatter(@Nonnull LivingEntity target, @Nonnull Player player) {
        float bonus = applyMasteryReactionBonus(computePhysicalShatterBonus(target), player);
        if (bonus > 0.0f) {
            DualityDamageTypes.through(target, target.damageSources().playerAttack(player), bonus);
        }
        applyShatterAftermath(target, player, bonus);
    }

    private static void applyShatterAftermath(@Nonnull LivingEntity target, @Nonnull Player player, float bonus) {
        stopFrozen(target);

        // Remove associated Water / Ice aura
        ElementManager.removeElement(target, ElementIds.WATER, ElementEvents.RemovalReason.REPLACEMENT);
        ElementManager.removeElement(target, ElementIds.ICE, ElementEvents.RemovalReason.REPLACEMENT);

        if (target.isAlive()) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SHATTER_SLOW_TICKS, 0));
            double[] dir = ReactionEffectExecutor.radialKnockbackVector(player, target);
            target.knockback(0.25, dir[0], dir[1]);
        }

        ReactionDefinition shatterDef = ReactionRegistry.get(SHATTER_ID);
        if (shatterDef != null) {
            ReactionManager.applyCooldown(target.getUUID(), shatterDef, target.level().getGameTime());
        }

        CompoundTag meta = new CompoundTag();
        meta.putBoolean("shatter", true);
        ElementNetwork.sendTrackingAndSelf(target, new ReactionTriggeredPacket(
                target.getId(),
                target.getX(),
                target.getY(),
                target.getZ(),
                SHATTER_ID,
                ElementIds.ICE,
                ElementIds.EARTH,
                meta
        ));

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=REACTION_RESULT reaction=duality:shatter target={} result=TRIGGERED bonus={}",
                target.getUUID(), bonus);
    }

    /**
     * Aura-denial hook. Blight vetoes Nature re-application for its duration; Elemental Suppression
     * (Eclipse / Void Current) vetoes every aura application for its duration. This is the only
     * cancellable point in the application pipeline, so both denials ride on it.
     */
    @SubscribeEvent
    public static void onElementApplying(ElementEvents.ElementApplying event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) return;
        UUID uuid = entity.getUUID();

        if (SUPPRESSION_STATES.containsKey(uuid)) {
            event.setCanceled(true);
            Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=APPLY_DENIED target={} reason=SUPPRESSION", uuid);
            return;
        }

        ResourceLocation proposed = event.getProposedSnapshot() != null ? event.getProposedSnapshot().elementId() : null;
        if (ElementIds.NATURE.equals(proposed) && BLIGHT_STATES.containsKey(uuid)) {
            event.setCanceled(true);
            Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=APPLY_DENIED target={} element={} reason=BLIGHT", uuid, proposed);
        }
    }

    @SubscribeEvent
    public static void onElementRefreshed(ElementEvents.ElementRefreshed event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) return;
        ResourceLocation elemId = event.getNewSnapshot().elementId();

        if (ElementIds.NATURE.equals(elemId) && isBurning(entity)) {
            refreshBurning(entity, 60);
        }
        if ((ElementIds.WATER.equals(elemId) || ElementIds.LIGHTNING.equals(elemId)) && isElectroCharged(entity)) {
            refreshElectroCharged(entity, 60);
        }
    }

    @SubscribeEvent
    public static void onElementRemoved(ElementEvents.ElementRemoved event) {
        // Burning (consumes Nature+Fire) and Electro-Charged (consumes Lightning) are now short,
        // self-sustaining 60-tick DoTs so consuming their trigger auras no longer aborts them on tick 1.
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() == null || event.getEntity().level().isClientSide()) return;
        LivingEntity entity = event.getEntity();
        UUID uuid = entity.getUUID();
        BURNING_STATES.remove(uuid);
        FROZEN_STATES.remove(uuid);
        removeFrozenMovementModifier(entity);
        FROZEN_IMMUNITY_UNTIL.remove(uuid);
        ELECTRO_CHARGED_STATES.remove(uuid);
        stopAbyssalDecay(entity);
        stopSanctum(entity);
        stopSanctumShred(entity);
        VERDANCE_STATES.remove(uuid);
        VERDANCE_SAP_STATES.remove(uuid);
        BLIGHT_STATES.remove(uuid);
        SUPPRESSION_STATES.remove(uuid);
        HOARFROST_STATES.remove(uuid);
        ELEMENT_AMP_STATES.remove(uuid);
        stopReactionSlow(entity);
        JUMP_LOCK_STATES.remove(uuid);
        PHYSICAL_SHRED_STATES.remove(uuid);
        LAST_DIRECT_HITS.remove(uuid);
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide()) return;
        UUID uuid = entity.getUUID();
        BURNING_STATES.remove(uuid);
        FROZEN_STATES.remove(uuid);
        removeFrozenMovementModifier(entity);
        FROZEN_IMMUNITY_UNTIL.remove(uuid);
        ELECTRO_CHARGED_STATES.remove(uuid);
        stopAbyssalDecay(entity);
        stopSanctum(entity);
        stopSanctumShred(entity);
        VERDANCE_STATES.remove(uuid);
        VERDANCE_SAP_STATES.remove(uuid);
        BLIGHT_STATES.remove(uuid);
        SUPPRESSION_STATES.remove(uuid);
        HOARFROST_STATES.remove(uuid);
        ELEMENT_AMP_STATES.remove(uuid);
        stopReactionSlow(entity);
        JUMP_LOCK_STATES.remove(uuid);
        PHYSICAL_SHRED_STATES.remove(uuid);
        LAST_DIRECT_HITS.remove(uuid);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        BURNING_STATES.clear();
        FROZEN_STATES.clear();
        FROZEN_IMMUNITY_UNTIL.clear();
        ELECTRO_CHARGED_STATES.clear();
        ABYSSAL_DECAY_STATES.clear();
        SANCTUM_STATES.clear();
        SANCTUM_SHRED_STATES.clear();
        VERDANCE_STATES.clear();
        VERDANCE_SAP_STATES.clear();
        BLIGHT_STATES.clear();
        SUPPRESSION_STATES.clear();
        HOARFROST_STATES.clear();
        ELEMENT_AMP_STATES.clear();
        REACTION_SLOW_STATES.clear();
        JUMP_LOCK_STATES.clear();
        PHYSICAL_SHRED_STATES.clear();
        LAST_DIRECT_HITS.clear();
    }
}
