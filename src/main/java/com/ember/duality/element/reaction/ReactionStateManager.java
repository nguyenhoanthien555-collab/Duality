package com.ember.duality.element.reaction;

import com.ember.duality.Duality;
import com.ember.duality.element.*;
import com.ember.duality.element.network.ElementNetwork;
import com.ember.duality.element.network.ReactionTriggeredPacket;
import com.ember.duality.element.resistance.ResistanceManager;
import com.ember.duality.element.resistance.ResistanceProfile;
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
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative manager for persistent elemental reaction states (Burning, Frozen, Electro-Charged,
 * Abyssal Decay, Sanctum, Verdance, Blight, Elemental Suppression, Hoarfrost Curse, Element Amp).
 * Reaction states are logically distinct from Elemental Auras and Elemental Resistance Modifiers.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ReactionStateManager {

    public static final UUID FROZEN_SLOW_UUID = UUID.fromString("f0000001-0000-4000-8000-000000000001");
    public static final UUID SANCTUM_ARMOR_UUID = UUID.fromString("f0000001-0000-4000-8000-000000000002");
    public static final UUID SANCTUM_KNOCKBACK_UUID = UUID.fromString("f0000001-0000-4000-8000-000000000003");
    public static final ResourceLocation SHATTER_ID = new ResourceLocation(Duality.MOD_ID, "shatter");
    private static final ResourceLocation BURNING_ID = new ResourceLocation(Duality.MOD_ID, "burning");
    private static final ResourceLocation ELECTRO_CHARGED_ID = new ResourceLocation(Duality.MOD_ID, "electro_charged");
    private static final ResourceLocation BLIGHT_ID = new ResourceLocation(Duality.MOD_ID, "blight");

    public static final double SANCTUM_ARMOR_BONUS = 4.0;
    public static final double SANCTUM_KNOCKBACK_BONUS = 0.5;

    /**
     * The cadence every periodic reaction state runs at: one application per second, never faster.
     * Burning, Electro-Charged, Verdance and Blight all schedule through {@link #periodicInterval},
     * so this is the single place the rate is decided - both when a state starts and every time it
     * re-arms. It is a floor rather than a fixed value: a caller may ask for a slower drip, but the
     * old {@code Math.max(1, intervalTicks)} clamp let a caller ask for a per-game-tick one, which
     * is twenty applications a second and the reason DoT damage read as a solid stream of numbers.
     */
    public static final int MIN_PERIODIC_INTERVAL_TICKS = 20;

    public record BurningState(long expireGameTime, long nextTickGameTime, float tickDamage, int intervalTicks, AfflictionSource source) {}
    public record FrozenState(long expireGameTime) {}
    public record ElectroChargedState(long expireGameTime, long nextTickGameTime, float tickDamage, int intervalTicks, AfflictionSource source) {}
    public record AbyssalDecayState(long expireGameTime, float healingReduction) {}
    public record SanctumState(long expireGameTime) {}
    public record VerdanceState(long expireGameTime, long nextTickGameTime, float tickHeal, int intervalTicks) {}
    public record BlightState(long expireGameTime, long nextTickGameTime, float tickDamage, int intervalTicks, float healingReduction, AfflictionSource source) {}
    public record SuppressionState(long expireGameTime) {}
    public record HoarfrostState(long expireGameTime) {}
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
    private static final Map<UUID, ElectroChargedState> ELECTRO_CHARGED_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, AbyssalDecayState> ABYSSAL_DECAY_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, SanctumState> SANCTUM_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, VerdanceState> VERDANCE_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, BlightState> BLIGHT_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, SuppressionState> SUPPRESSION_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, HoarfrostState> HOARFROST_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, ElementAmpState> ELEMENT_AMP_STATES = new ConcurrentHashMap<>();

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
    // BURNING STATE (Fire + Nature)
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
    // FROZEN STATE (Water + Ice) - Hard CC
    // ==========================================

    public static void startFrozen(@Nullable LivingEntity entity, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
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
        FROZEN_STATES.remove(entity.getUUID());
        removeFrozenMovementModifier(entity);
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
    // ELECTRO-CHARGED STATE (Water + Lightning)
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
    // ABYSSAL DECAY STATE (Darkness + Water)
    // ==========================================

    public static void startAbyssalDecay(@Nullable LivingEntity entity, int durationTicks, float healingReduction) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
        long expireTime = now + Math.max(20, durationTicks);

        ABYSSAL_DECAY_STATES.put(uuid, new AbyssalDecayState(expireTime, healingReduction));

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=ABYSSAL_DECAY_START target={} duration={} healingReduction={}", uuid, durationTicks, healingReduction);
    }

    public static boolean isAbyssalDecay(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return ABYSSAL_DECAY_STATES.containsKey(entity.getUUID());
    }

    /**
     * Combined healing-received multiplier. Abyssal Decay and Blight can overlap; the strongest single
     * reduction wins rather than compounding, so healing can never be locked out entirely.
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
        return multiplier;
    }

    public static void stopAbyssalDecay(@Nullable LivingEntity entity) {
        if (entity == null) return;
        ABYSSAL_DECAY_STATES.remove(entity.getUUID());
    }

    // ==========================================
    // SANCTUM STATE (Light + Earth) - defensive resonance
    // ==========================================

    /**
     * Grants a temporary defensive field: transient Armor and Knockback Resistance modifiers.
     * WindResistanceManager cannot be used here because it clamps its reduction argument to [0,1]
     * and therefore cannot express a resistance grant.
     */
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

    // ==========================================
    // VERDANCE STATE (Light + Nature) - sustain resonance
    // ==========================================

    /** Periodic regeneration. Mirror of {@link #startBurning} with the sign inverted. */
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

    // ==========================================
    // BLIGHT STATE (Darkness + Nature) - life denial conflict
    // ==========================================

    /**
     * Damage over time plus healing reduction plus Nature re-application denial.
     * {@link #startBurning} cannot be reused: it terminates when its Nature fuel aura is removed,
     * and Blight consumes Nature outright.
     */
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

    /**
     * Marks the target as hoarfrost-cursed. The curse's slow and wither are plain MobEffects with
     * durations matching this state; the state itself exists so the fire counterplay below can tell
     * the curse's effects apart from anyone else's, and strip exactly those.
     */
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
    public static final float ELEMENT_AMP_MULTIPLIER = 1.25f;

    /**
     * Opens the amp window: while it holds, the named element's skill damage on this target lands
     * at {@link #ELEMENT_AMP_MULTIPLIER}. One window per target - a second application replaces
     * the first rather than stacking, which is why this ships as a window instead of a passive
     * multiplier.
     */
    public static void startElementAmp(@Nullable LivingEntity entity, @Nullable ResourceLocation elementId, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive() || elementId == null) return;
        long expireTime = entity.level().getGameTime() + Math.max(20, durationTicks);
        ELEMENT_AMP_STATES.put(entity.getUUID(), new ElementAmpState(elementId, expireTime, false, false));
        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=ELEMENT_AMP_START target={} element={} duration={}", entity.getUUID(), elementId, durationTicks);
    }

    /**
     * Opens Prism's refraction window: the next elemental hit on this target - any element - lands
     * at {@link #ELEMENT_AMP_MULTIPLIER} and spends the window. Replaces any open window exactly
     * like {@link #startElementAmp}, so the two flavours can never stack on one target.
     */
    public static void startPrismWindow(@Nullable LivingEntity entity, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        long expireTime = entity.level().getGameTime() + Math.max(20, durationTicks);
        ELEMENT_AMP_STATES.put(entity.getUUID(), new ElementAmpState(null, expireTime, true, true));
        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=PRISM_WINDOW_START target={} duration={}", entity.getUUID(), durationTicks);
    }

    /**
     * The multiplier a hit of {@code elementId} currently suffers on this target - 1.0 for everyone
     * without an open window, a wrong-element window, or an expired one (expired windows are
     * dropped here as well as on the tick, so a read is never served a stale window).
     */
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

    /**
     * Spends a one-shot amp window that matched this hit. Fixed windows ({@link #startElementAmp})
     * are deliberately untouched: their duration, not a hit count, closes them.
     */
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
        ABYSSAL_DECAY_STATES.remove(uuid);
        stopSanctum(entity);
        VERDANCE_STATES.remove(uuid);
        BLIGHT_STATES.remove(uuid);
        SUPPRESSION_STATES.remove(uuid);
        HOARFROST_STATES.remove(uuid);
        ELEMENT_AMP_STATES.remove(uuid);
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
                && ABYSSAL_DECAY_STATES.isEmpty() && SANCTUM_STATES.isEmpty() && VERDANCE_STATES.isEmpty()
                && BLIGHT_STATES.isEmpty() && SUPPRESSION_STATES.isEmpty() && HOARFROST_STATES.isEmpty()
                && ELEMENT_AMP_STATES.isEmpty()) {
            return;
        }

        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();

        // 1. Tick Burning State (Requires Nature aura)
        BurningState burning = BURNING_STATES.get(uuid);
        if (burning != null) {
            ElementStorage storage = ElementStorageManager.get(uuid);
            if (storage == null || !storage.hasAffliction(ElementIds.NATURE) || now > burning.expireGameTime()) {
                stopBurning(entity);
            } else if (periodicDue(now, burning.nextTickGameTime())) {
                float dmg = scaledDotDamage(entity, ElementIds.FIRE, BURNING_ID, burning.tickDamage());
                if (dmg > 0.0f) {
                    entity.hurt(dotDamageSource(entity, burning.source()), dmg);
                }
                BURNING_STATES.put(uuid, new BurningState(burning.expireGameTime(), nextPeriodicTick(now, burning.intervalTicks()), burning.tickDamage(), burning.intervalTicks(), burning.source()));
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

        // 3. Tick Electro-Charged State (Requires BOTH Water AND Lightning)
        ElectroChargedState electro = ELECTRO_CHARGED_STATES.get(uuid);
        if (electro != null) {
            ElementStorage storage = ElementStorageManager.get(uuid);
            if (storage == null || !storage.hasAffliction(ElementIds.WATER) || !storage.hasAffliction(ElementIds.LIGHTNING) || now > electro.expireGameTime()) {
                stopElectroCharged(entity);
            } else if (periodicDue(now, electro.nextTickGameTime())) {
                float dmg = scaledDotDamage(entity, ElementIds.LIGHTNING, ELECTRO_CHARGED_ID, electro.tickDamage());
                if (dmg > 0.0f) {
                    entity.hurt(dotDamageSource(entity, electro.source()), dmg);
                }
                ELECTRO_CHARGED_STATES.put(uuid, new ElectroChargedState(electro.expireGameTime(), nextPeriodicTick(now, electro.intervalTicks()), electro.tickDamage(), electro.intervalTicks(), electro.source()));
            }
        }

        // 4. Tick Abyssal Decay State
        AbyssalDecayState decay = ABYSSAL_DECAY_STATES.get(uuid);
        if (decay != null && now > decay.expireGameTime()) {
            stopAbyssalDecay(entity);
        }

        // 5. Tick Sanctum State (defensive field; modifiers re-asserted while active)
        SanctumState sanctum = SANCTUM_STATES.get(uuid);
        if (sanctum != null) {
            if (now > sanctum.expireGameTime()) {
                stopSanctum(entity);
            } else {
                applySanctumModifiers(entity);
            }
        }

        // 6. Tick Verdance State (periodic regeneration)
        VerdanceState verdance = VERDANCE_STATES.get(uuid);
        if (verdance != null) {
            if (now > verdance.expireGameTime()) {
                stopVerdance(entity);
            } else if (periodicDue(now, verdance.nextTickGameTime())) {
                entity.heal(verdance.tickHeal());
                VERDANCE_STATES.put(uuid, new VerdanceState(verdance.expireGameTime(), nextPeriodicTick(now, verdance.intervalTicks()), verdance.tickHeal(), verdance.intervalTicks()));
            }
        }

        // 7. Tick Blight State (self-sustaining DoT; no fuel aura required)
        BlightState blight = BLIGHT_STATES.get(uuid);
        if (blight != null) {
            if (now > blight.expireGameTime()) {
                stopBlight(entity);
            } else if (periodicDue(now, blight.nextTickGameTime())) {
                float dmg = scaledDotDamage(entity, ElementIds.DARKNESS, BLIGHT_ID, blight.tickDamage());
                if (dmg > 0.0f) {
                    entity.hurt(dotDamageSource(entity, blight.source()), dmg);
                }
                BLIGHT_STATES.put(uuid, new BlightState(blight.expireGameTime(), nextPeriodicTick(now, blight.intervalTicks()), blight.tickDamage(), blight.intervalTicks(), blight.healingReduction(), blight.source()));
            }
        }

        // 8. Tick Elemental Suppression State
        SuppressionState suppression = SUPPRESSION_STATES.get(uuid);
        if (suppression != null && now > suppression.expireGameTime()) {
            stopSuppression(entity);
        }

        // 9. Tick Hoarfrost Curse State (expiry only - the slow and wither are MobEffects whose
        //    durations match, so there is nothing to re-assert)
        HoarfrostState hoarfrost = HOARFROST_STATES.get(uuid);
        if (hoarfrost != null && now > hoarfrost.expireGameTime()) {
            stopHoarfrostCurse(entity);
        }

        // 10. Tick Element Amp State (the window closes on its own; nothing to re-assert)
        ElementAmpState amp = ELEMENT_AMP_STATES.get(uuid);
        if (amp != null && now > amp.expireGameTime()) {
            stopElementAmp(entity);
        }
    }

    @SubscribeEvent
    public static void onLivingHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        float multiplier = getHealingMultiplier(entity);
        if (multiplier != 1.0f) {
            event.setAmount(event.getAmount() * multiplier);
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
            return;
        }

        LivingEntity target = event.getEntity();
        if (target != null && !target.level().isClientSide() && isFrozen(target)) {
            // Shatter trigger: physical player attack on frozen target
            if (event.getSource().getEntity() instanceof Player player && !event.getSource().isIndirect()
                    && !event.getSource().is(DamageTypes.MAGIC) && !event.getSource().is(DamageTypes.INDIRECT_MAGIC)) {
                event.setCanceled(true);
                triggerShatter(target, player);
            }
        }
    }

    public static void triggerShatter(@Nonnull LivingEntity target, @Nonnull Player player) {
        stopFrozen(target);

        // Remove associated Water / Ice aura
        ElementManager.removeElement(target, ElementIds.WATER, ElementEvents.RemovalReason.REPLACEMENT);
        ElementManager.removeElement(target, ElementIds.ICE, ElementEvents.RemovalReason.REPLACEMENT);

        // Deal the ShatterReaction payoff as physical damage, from the single source of truth
        // in ShatterReaction so the same named payoff is one number.
        target.hurt(target.damageSources().playerAttack(player), com.ember.duality.element.reaction.executor.ShatterReaction.SHATTER_DAMAGE);
        if (target.isAlive()) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 0));
            double dx = player.getX() - target.getX();
            double dz = player.getZ() - target.getZ();
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len < 1.0e-4) {
                dx = 1.0;
                dz = 0.0;
                len = 1.0;
            }
            target.knockback(0.25, dx / len, dz / len);
        }

        // Dispatch Shatter reaction packet to tracking clients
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

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=REACTION_RESULT reaction=duality:shatter target={} result=TRIGGERED damage={}",
                target.getUUID(), com.ember.duality.element.reaction.executor.ShatterReaction.SHATTER_DAMAGE);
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
            refreshBurning(entity, 100);
        }
        if ((ElementIds.WATER.equals(elemId) || ElementIds.LIGHTNING.equals(elemId)) && isElectroCharged(entity)) {
            refreshElectroCharged(entity, 100);
        }
    }

    @SubscribeEvent
    public static void onElementRemoved(ElementEvents.ElementRemoved event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) return;
        ResourceLocation elemId = event.getSnapshot().elementId();

        if (ElementIds.NATURE.equals(elemId)) {
            stopBurning(entity);
        }
        if (ElementIds.WATER.equals(elemId) || ElementIds.LIGHTNING.equals(elemId)) {
            stopElectroCharged(entity);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() == null || event.getEntity().level().isClientSide()) return;
        UUID uuid = event.getEntity().getUUID();
        BURNING_STATES.remove(uuid);
        stopFrozen(event.getEntity());
        ELECTRO_CHARGED_STATES.remove(uuid);
        ABYSSAL_DECAY_STATES.remove(uuid);
        stopSanctum(event.getEntity());
        VERDANCE_STATES.remove(uuid);
        BLIGHT_STATES.remove(uuid);
        SUPPRESSION_STATES.remove(uuid);
        HOARFROST_STATES.remove(uuid);
        ELEMENT_AMP_STATES.remove(uuid);
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide()) return;
        UUID uuid = entity.getUUID();
        BURNING_STATES.remove(uuid);
        stopFrozen(entity);
        ELECTRO_CHARGED_STATES.remove(uuid);
        ABYSSAL_DECAY_STATES.remove(uuid);
        stopSanctum(entity);
        VERDANCE_STATES.remove(uuid);
        BLIGHT_STATES.remove(uuid);
        SUPPRESSION_STATES.remove(uuid);
        HOARFROST_STATES.remove(uuid);
        ELEMENT_AMP_STATES.remove(uuid);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        BURNING_STATES.clear();
        FROZEN_STATES.clear();
        ELECTRO_CHARGED_STATES.clear();
        ABYSSAL_DECAY_STATES.clear();
        SANCTUM_STATES.clear();
        VERDANCE_STATES.clear();
        BLIGHT_STATES.clear();
        SUPPRESSION_STATES.clear();
        HOARFROST_STATES.clear();
        ELEMENT_AMP_STATES.clear();
    }
}
