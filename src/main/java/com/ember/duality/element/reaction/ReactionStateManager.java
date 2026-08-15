package com.ember.duality.element.reaction;

import com.ember.duality.Duality;
import com.ember.duality.element.*;
import com.ember.duality.element.network.ElementNetwork;
import com.ember.duality.element.network.ReactionTriggeredPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageTypes;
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
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative manager for persistent elemental reaction states (Burning, Frozen, Electro-Charged, Abyssal Decay).
 * Reaction states are logically distinct from Elemental Auras and Elemental Resistance Modifiers.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ReactionStateManager {

    public static final UUID FROZEN_SLOW_UUID = UUID.fromString("f0000001-0000-4000-8000-000000000001");
    public static final ResourceLocation SHATTER_ID = new ResourceLocation(Duality.MOD_ID, "shatter");

    public record BurningState(long expireGameTime, long nextTickGameTime, float tickDamage, int intervalTicks, AfflictionSource source) {}
    public record FrozenState(long expireGameTime) {}
    public record ElectroChargedState(long expireGameTime, long nextTickGameTime, float tickDamage, int intervalTicks, AfflictionSource source) {}
    public record AbyssalDecayState(long expireGameTime, float healingReduction) {}

    private static final Map<UUID, BurningState> BURNING_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, FrozenState> FROZEN_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, ElectroChargedState> ELECTRO_CHARGED_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, AbyssalDecayState> ABYSSAL_DECAY_STATES = new ConcurrentHashMap<>();

    private ReactionStateManager() {}

    // ==========================================
    // BURNING STATE (Fire + Nature)
    // ==========================================

    public static void startBurning(@Nullable LivingEntity entity, int durationTicks, float tickDamage, int intervalTicks, @Nullable AfflictionSource source) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();
        long expireTime = now + Math.max(20, durationTicks);
        long nextTick = now + Math.max(1, intervalTicks);
        AfflictionSource finalSource = source != null ? source : AfflictionSource.unknown();

        BURNING_STATES.put(uuid, new BurningState(expireTime, nextTick, tickDamage, intervalTicks, finalSource));

        Duality.LOGGER.info("[DUALITY-ELEMENT-TRACE] stage=BURNING_STATE_START target={} duration={} tickDamage={}", uuid, durationTicks, tickDamage);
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

        Duality.LOGGER.info("[DUALITY-ELEMENT-TRACE] stage=FROZEN_STATE_START target={} duration={}", uuid, durationTicks);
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
        long nextTick = now + Math.max(1, intervalTicks);
        AfflictionSource finalSource = source != null ? source : AfflictionSource.unknown();

        ELECTRO_CHARGED_STATES.put(uuid, new ElectroChargedState(expireTime, nextTick, tickDamage, intervalTicks, finalSource));

        Duality.LOGGER.info("[DUALITY-ELEMENT-TRACE] stage=ELECTRO_CHARGED_START target={} duration={} tickDamage={}", uuid, durationTicks, tickDamage);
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

        Duality.LOGGER.info("[DUALITY-ELEMENT-TRACE] stage=ABYSSAL_DECAY_START target={} duration={} healingReduction={}", uuid, durationTicks, healingReduction);
    }

    public static boolean isAbyssalDecay(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return ABYSSAL_DECAY_STATES.containsKey(entity.getUUID());
    }

    public static float getHealingMultiplier(@Nullable LivingEntity entity) {
        if (entity == null) return 1.0f;
        AbyssalDecayState state = ABYSSAL_DECAY_STATES.get(entity.getUUID());
        if (state != null) {
            return Math.max(0.0f, 1.0f - state.healingReduction());
        }
        return 1.0f;
    }

    public static void stopAbyssalDecay(@Nullable LivingEntity entity) {
        if (entity == null) return;
        ABYSSAL_DECAY_STATES.remove(entity.getUUID());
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
    }

    // ==========================================
    // TICK & LIFECYCLE HOOKS
    // ==========================================

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;

        UUID uuid = entity.getUUID();
        long now = entity.level().getGameTime();

        // 1. Tick Burning State (Requires Nature aura)
        BurningState burning = BURNING_STATES.get(uuid);
        if (burning != null) {
            ElementStorage storage = ElementStorageManager.get(uuid);
            if (storage == null || !storage.hasAffliction(ElementIds.NATURE) || now > burning.expireGameTime()) {
                stopBurning(entity);
            } else if (now >= burning.nextTickGameTime()) {
                entity.hurt(entity.damageSources().magic(), burning.tickDamage());
                BURNING_STATES.put(uuid, new BurningState(burning.expireGameTime(), now + burning.intervalTicks(), burning.tickDamage(), burning.intervalTicks(), burning.source()));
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
            } else if (now >= electro.nextTickGameTime()) {
                entity.hurt(entity.damageSources().magic(), electro.tickDamage());
                ELECTRO_CHARGED_STATES.put(uuid, new ElectroChargedState(electro.expireGameTime(), now + electro.intervalTicks(), electro.tickDamage(), electro.intervalTicks(), electro.source()));
            }
        }

        // 4. Tick Abyssal Decay State
        AbyssalDecayState decay = ABYSSAL_DECAY_STATES.get(uuid);
        if (decay != null && now > decay.expireGameTime()) {
            stopAbyssalDecay(entity);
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

        // Deal 9.0 physical Shatter damage
        target.hurt(target.damageSources().playerAttack(player), 9.0f);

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

        Duality.LOGGER.info("[DUALITY-ELEMENT-TRACE] stage=REACTION_RESULT reaction=duality:shatter target={} result=TRIGGERED damage=9.0", target.getUUID());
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
        if (event.getEntity() != null) {
            UUID uuid = event.getEntity().getUUID();
            BURNING_STATES.remove(uuid);
            stopFrozen(event.getEntity());
            ELECTRO_CHARGED_STATES.remove(uuid);
            ABYSSAL_DECAY_STATES.remove(uuid);
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof LivingEntity entity) {
            UUID uuid = entity.getUUID();
            BURNING_STATES.remove(uuid);
            stopFrozen(entity);
            ELECTRO_CHARGED_STATES.remove(uuid);
            ABYSSAL_DECAY_STATES.remove(uuid);
        }
    }
}
