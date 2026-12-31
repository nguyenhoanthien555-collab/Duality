package com.ember.duality.armor;

import com.ember.duality.Duality;
import com.ember.duality.alignment.DualityStateResolver.ResonantState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Runs the Duality armour passives.
 *
 * <p>Everything here is gated on {@link DualityArmorSets#fullSetTier}, so every effect in this class is a
 * complete-set effect. That is the mechanism behind the design's firmest armour rule: the Heavy movement
 * penalty is charged once for four matching pieces and can never be charged a quarter at a time, because
 * the only code that reads {@link DualityArmorPassives#movementSpeedFactor()} is on the far side of a
 * full-set check. Per-piece scaling exists too, but it applies only to element damage and resistance and
 * lives in {@code DualityArmorSets} where the element pipeline reads it.
 *
 * <p>Damage work happens on {@link LivingDamageEvent} rather than {@code LivingHurtEvent}. Hurt fires
 * before armour, enchantments and absorption are applied, so the amount there is not the damage that will
 * actually land — a threshold check against it would trip the Eclipse Ward while the player was still
 * comfortably healthy, and lifesteal read from it would pay out on damage the target never took. Damage
 * fires immediately before {@code setHealth}, so {@code getHealth() - amount} is exactly the health the
 * victim is about to have.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class DualityArmorEvents {

    /** Stable ids, derived once. Armour holds at most one full set, so one id per attribute suffices. */
    private static final UUID SPEED_ID = UUID.fromString("d0a11751-a121-4000-8000-000000000001");
    private static final UUID ATTACK_ID = UUID.fromString("d0a11751-a121-4000-8000-000000000002");
    private static final UUID MAX_HEALTH_ID = UUID.fromString("d0a11751-a121-4000-8000-000000000003");

    /** Long enough that the vanilla low-duration flash never shows while the set is worn. */
    private static final int NIGHT_VISION_DURATION = 400;
    private static final int NIGHT_VISION_REFRESH = 200;

    /** Eclipse's Equilibrium-state absorption trickle. */
    private static final int ECLIPSE_PULSE_TICKS = 100;
    private static final float ECLIPSE_PULSE_AMOUNT = 2.0f;
    private static final float ECLIPSE_PULSE_CAP = 6.0f;

    /**
     * Who currently has armour-granted night vision.
     *
     * <p>Tracked so the effect can be taken back when the set comes off without ever stripping a night
     * vision potion the player drank themselves — the removal is additionally guarded on the remaining
     * duration being no longer than what this class grants.
     */
    private static final Set<UUID> nightVisionGranted = Collections.synchronizedSet(new HashSet<>());

    private DualityArmorEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player)) {
            return;
        }

        DualityArmorTier tier = DualityArmorSets.fullSetTier(player);
        DualityArmorPassives set = passivesFor(player, tier);

        syncAttributes(player, set);
        syncNightVision(player, set);

        if (set.isEmpty()) {
            return;
        }

        if (set.hasRegeneration()
                && player.tickCount % set.regenCycleTicks() == 0
                && player.getHealth() < player.getMaxHealth()) {
            player.heal(set.regenAmount());
        }

        if (tier == DualityArmorTier.ECLIPSE) {
            eclipseBalancePulse(player);
        }
    }

    /**
     * The set profile for a wearer, resolving the wearer's Duality state only when the tier actually
     * depends on it. Every tier except Eclipse answers the same profile regardless of who wears it, so
     * asking the alignment system once per player per tick for those would be work with no effect.
     */
    private static DualityArmorPassives passivesFor(ServerPlayer player, DualityArmorTier tier) {
        if (tier == null) {
            return DualityArmorPassives.NONE;
        }
        return tier == DualityArmorTier.ECLIPSE
                ? tier.passives(DualityArmorSets.stateOf(player))
                : tier.passives(null);
    }

    /**
     * Eclipse in the Equilibrium state grows a small shield while the wearer is not being warded.
     *
     * <p>The one effect in the mod that belongs to standing in the middle. Capped low, and skipped while
     * the Eclipse Ward window is open so the two are never adding and subtracting the same absorption.
     */
    private static void eclipseBalancePulse(ServerPlayer player) {
        if (DualityArmorSets.stateOf(player) != ResonantState.BALANCED) {
            return;
        }
        if (player.tickCount % ECLIPSE_PULSE_TICKS != 0 || EclipseWard.isActive(player)) {
            return;
        }
        float current = player.getAbsorptionAmount();
        if (current >= ECLIPSE_PULSE_CAP) {
            return;
        }
        player.setAbsorptionAmount(Math.min(ECLIPSE_PULSE_CAP, current + ECLIPSE_PULSE_AMOUNT));
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.END_ROD,
                    player.getX(), player.getY() + 1.1, player.getZ(),
                    3, 0.35, 0.35, 0.35, 0.01);
        }
    }

    // ===== Damage =====

    /**
     * Set damage reduction, lifesteal and the Eclipse Ward.
     *
     * <p>{@link EventPriority#LOW} so the armour's flat reduction applies to an amount the equipment
     * system has already had its say on, rather than the two racing to modify the same figure.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDamage(LivingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer victim) {
            onWearerDamaged(event, victim);
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            onWearerDealtDamage(event, attacker);
        }
    }

    private static void onWearerDamaged(LivingDamageEvent event, ServerPlayer victim) {
        // /kill and the void are meant to be unsurvivable. Nothing in this class touches them.
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }

        DualityArmorTier tier = DualityArmorSets.fullSetTier(victim);
        DualityArmorPassives set = passivesFor(victim, tier);
        if (set.isEmpty()) {
            return;
        }

        float amount = event.getAmount();
        if (set.damageReduction() > 0.0) {
            amount = (float) (amount * (1.0 - set.damageReduction()));
        }

        if (set.eclipseWard()) {
            amount = EclipseWard.mitigate(amount, EclipseWard.isActive(victim));

            float healthAfterHit = victim.getHealth() - amount;
            if (EclipseWard.shouldTrigger(healthAfterHit, victim.getMaxHealth(),
                    EclipseWard.isActive(victim), EclipseWard.isOnCooldown(victim))) {
                EclipseWard.trigger(victim);
                // The ward opens on this hit, so this hit is the first thing it protects against.
                amount = EclipseWard.mitigate(amount, true);
            }
        }

        if (Math.abs(amount - event.getAmount()) > 1.0e-5f) {
            event.setAmount(Math.max(0.0f, amount));
        }
    }

    private static void onWearerDealtDamage(LivingDamageEvent event, ServerPlayer attacker) {
        LivingEntity victim = event.getEntity();
        if (victim == null || victim == attacker) {
            return;
        }
        // Melee only, matching the Eclipse Blade's own rule: scaling arrows and thrown potions by a
        // melee-sustain passive is a universal lifesteal in disguise.
        if (event.getSource().getDirectEntity() != attacker) {
            return;
        }

        DualityArmorTier tier = DualityArmorSets.fullSetTier(attacker);
        DualityArmorPassives set = passivesFor(attacker, tier);
        if (!set.hasLifesteal()) {
            return;
        }
        if (attacker.getHealth() >= attacker.getMaxHealth()) {
            return;
        }

        float healed = Math.min(set.lifestealCap(), (float) (event.getAmount() * set.lifestealFraction()));
        if (healed > 0.0f) {
            attacker.heal(healed);
        }
    }

    // ===== Attributes =====

    /**
     * Brings the wearer's armour-granted attributes in line with what they currently have on.
     *
     * <p>Transient rather than permanent modifiers: these are worn effects, and a transient modifier is
     * not written into the player's saved attribute map, so a player who logs out in Heavy plate cannot
     * come back holding a movement penalty the armour is no longer accounting for. Re-application happens
     * on the next tick either way.
     */
    private static void syncAttributes(ServerPlayer player, DualityArmorPassives set) {
        applyAttribute(player, Attributes.MOVEMENT_SPEED, SPEED_ID, "Duality armor speed",
                set.movementSpeedFactor(), AttributeModifier.Operation.MULTIPLY_BASE);
        applyAttribute(player, Attributes.ATTACK_DAMAGE, ATTACK_ID, "Duality armor attack",
                set.attackDamageBonus(), AttributeModifier.Operation.ADDITION);
        applyAttribute(player, Attributes.MAX_HEALTH, MAX_HEALTH_ID, "Duality armor max health",
                set.maxHealthBonus(), AttributeModifier.Operation.ADDITION);
        if (player.isAlive() && player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    private static void applyAttribute(ServerPlayer player, Attribute attribute, UUID id,
                                       String name, double value,
                                       AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier existing = instance.getModifier(id);
        if (Math.abs(value) < 1.0e-9) {
            if (existing != null) {
                instance.removeModifier(id);
            }
            return;
        }
        if (existing != null) {
            if (Math.abs(existing.getAmount() - value) < 1.0e-9) {
                return;
            }
            instance.removeModifier(id);
        }
        instance.addTransientModifier(new AttributeModifier(id, name, value, operation));
    }

    // ===== Night vision =====

    private static void syncNightVision(ServerPlayer player, DualityArmorPassives set) {
        UUID playerId = player.getUUID();
        if (set.nightVision()) {
            if (player.tickCount % NIGHT_VISION_REFRESH == 0) {
                player.addEffect(new MobEffectInstance(
                        MobEffects.NIGHT_VISION, NIGHT_VISION_DURATION, 0, true, false));
                nightVisionGranted.add(playerId);
            }
            return;
        }
        if (!nightVisionGranted.remove(playerId)) {
            return;
        }
        MobEffectInstance active = player.getEffect(MobEffects.NIGHT_VISION);
        // Only ours. A potion or a beacon runs longer than this class ever grants, so a longer remaining
        // duration means the player has their own night vision and it is not this code's to take away.
        if (active != null && active.getDuration() <= NIGHT_VISION_DURATION) {
            player.removeEffect(MobEffects.NIGHT_VISION);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DualityArmorTier tier = DualityArmorSets.fullSetTier(player);
            syncAttributes(player, passivesFor(player, tier));
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DualityArmorTier tier = DualityArmorSets.fullSetTier(player);
            syncAttributes(player, passivesFor(player, tier));
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        nightVisionGranted.remove(event.getEntity().getUUID());
    }
}
