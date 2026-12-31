package com.ember.duality.forge.tempering;

import com.ember.duality.Duality;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Live server-side stat application and combat hooks for Equinox Forge Tempering prefixes.
 *
 * <p>Uses a dedicated transient UUID family ({@code d0a11751-a123-4000-8000-0000000000XX}) so it never
 * collides with Curios, Milestones, Skill Tree, or Armor set modifiers.</p>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class TemperingEvents {

    public static final UUID UUID_MAX_HEALTH = UUID.fromString("d0a11751-a123-4000-8000-000000000001");
    public static final UUID UUID_MOVE_SPEED = UUID.fromString("d0a11751-a123-4000-8000-000000000002");
    public static final UUID UUID_ATTACK_SPEED = UUID.fromString("d0a11751-a123-4000-8000-000000000003");

    private static final float ASTRAL_CRIT_MULTIPLIER = 1.35F;
    private static final float MAX_LIFESTEAL_PER_HIT = 4.0F;

    private TemperingEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) {
            return;
        }
        Player player = event.player;
        if (player.tickCount % 10 == 0) {
            TemperingStats stats = EquinoxTempering.computeEquippedStats(player);
            syncTransientModifier(player.getAttribute(Attributes.MAX_HEALTH),
                    UUID_MAX_HEALTH, "duality.tempering.max_health",
                    stats.maxHealthBonus(), AttributeModifier.Operation.ADDITION);
            syncTransientModifier(player.getAttribute(Attributes.MOVEMENT_SPEED),
                    UUID_MOVE_SPEED, "duality.tempering.move_speed",
                    stats.moveSpeedBonus(), AttributeModifier.Operation.MULTIPLY_BASE);
            syncTransientModifier(player.getAttribute(Attributes.ATTACK_SPEED),
                    UUID_ATTACK_SPEED, "duality.tempering.attack_speed",
                    stats.attackSpeedBonus(), AttributeModifier.Operation.MULTIPLY_BASE);

            PlayerSkillController.getState(player).setTemperingMaxManaBonus(stats.maxManaBonus());

            // Clamp health if max health decreased after unequipping Bulwark gear
            if (player.getHealth() > player.getMaxHealth()) {
                player.setHealth(player.getMaxHealth());
            }
        }

        // Gentle Radiant regen tick (once per second)
        if (player.tickCount % 20 == 0 && player.isAlive() && player.getHealth() < player.getMaxHealth()) {
            TemperingStats stats = EquinoxTempering.computeEquippedStats(player);
            if (stats.regenPerSecond() > 0.0) {
                player.heal((float) stats.regenPerSecond());
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent event) {
        if (event.getEntity().level().isClientSide() || event.getAmount() <= 0.0F) {
            return;
        }

        float amount = event.getAmount();

        // Attacker Tempering bonuses (Radiant, Abyssal, Astral)
        if (event.getSource().getEntity() instanceof Player attacker && attacker != event.getEntity()) {
            TemperingStats atkStats = EquinoxTempering.computeEquippedStats(attacker);
            double dmgBonus = atkStats.lightDamageBonus() + atkStats.darkDamageBonus();
            if (dmgBonus > 0.0) {
                amount *= (float) (1.0 + dmgBonus);
            }
            if (atkStats.critChanceBonus() > 0.0 && attacker.getRandom().nextDouble() < atkStats.critChanceBonus()) {
                amount *= ASTRAL_CRIT_MULTIPLIER;
                if (attacker.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.CRIT,
                            event.getEntity().getX(), event.getEntity().getY() + event.getEntity().getBbHeight() * 0.6,
                            event.getEntity().getZ(), 6, 0.25, 0.25, 0.25, 0.1);
                }
            }
            if (atkStats.lifestealFraction() > 0.0 && attacker.isAlive() && attacker.getHealth() < attacker.getMaxHealth()) {
                float heal = Math.min(MAX_LIFESTEAL_PER_HIT, amount * (float) atkStats.lifestealFraction());
                if (heal > 0.05F) {
                    attacker.heal(heal);
                }
            }
        }

        // Defender Tempering bonus (Bulwark damage reduction)
        if (event.getEntity() instanceof Player defender) {
            TemperingStats defStats = EquinoxTempering.computeEquippedStats(defender);
            if (defStats.damageReduction() > 0.0) {
                amount *= (float) Math.max(0.50, 1.0 - defStats.damageReduction());
            }
        }

        event.setAmount(amount);
    }

    /** Skill cooldown multiplier read by {@code PlayerSkillController} ({@code 1.0 - cdr}). */
    public static double getCooldownMultiplier(@Nullable Player player) {
        if (player == null) {
            return 1.0;
        }
        TemperingStats stats = EquinoxTempering.computeEquippedStats(player);
        return Math.max(0.50, 1.0 - stats.cooldownReduction());
    }

    /** Mana regeneration multiplier read by {@code PlayerSkillController} ({@code 1.0 + manaRegenBonus}). */
    public static double getManaRegenMultiplier(@Nullable Player player) {
        if (player == null) {
            return 1.0;
        }
        TemperingStats stats = EquinoxTempering.computeEquippedStats(player);
        return 1.0 + Math.max(0.0, stats.manaRegenBonus());
    }

    private static void syncTransientModifier(@Nullable AttributeInstance attr,
                                              UUID uuid,
                                              String name,
                                              double amount,
                                              AttributeModifier.Operation op) {
        if (attr == null) {
            return;
        }
        AttributeModifier existing = attr.getModifier(uuid);
        if (amount <= 1.0E-6) {
            if (existing != null) {
                attr.removeModifier(uuid);
            }
            return;
        }
        if (existing != null && Math.abs(existing.getAmount() - amount) < 1.0E-5 && existing.getOperation() == op) {
            return;
        }
        if (existing != null) {
            attr.removeModifier(uuid);
        }
        attr.addTransientModifier(new AttributeModifier(uuid, name, amount, op));
    }
}
