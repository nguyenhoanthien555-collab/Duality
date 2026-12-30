package com.ember.duality.trident;

import com.ember.duality.Duality;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Server-side event hooks for the nine Primordial Tridents:
 * <ul>
 *   <li>Per-second timed-state sweep for Aspect debuffs (Water Soaked, etc.)</li>
 *   <li>Held Wielder Passives for all 9 Aspects (scaled when Awakened Tier 2)</li>
 *   <li>Conditional damage bonuses &amp; elemental immunities</li>
 *   <li>Wind Trident Gale Updraft +35% Air-Crit window</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class PrimordialTridentEvents {

    private PrimordialTridentEvents() {}

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel level)) return;
        if (entity.tickCount % 20 != 7) return;

        // 1. Timed target-side soak/control sweep
        long now = level.getGameTime();
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            TridentAspectBehavior behavior = aspect.behavior();
            if (behavior == null) continue;
            String soakKey = behavior.soakKey();
            if (soakKey == null) continue;
            if (!entity.getPersistentData().contains(soakKey)) continue;
            behavior.onSoakSecond(level, entity, now);
        }

        // 2. Held Wielder Passives (players holding a Primordial Trident in mainhand or offhand)
        if (!(entity instanceof ServerPlayer player)) return;
        ItemStack held = findHeldTrident(player);
        if (held.isEmpty() || !(held.getItem() instanceof PrimordialTridentItem trident)) return;
        boolean awakened = PrimordialTridentItem.isAwakened(held);
        String id = trident.getAspect().id().getPath();

        switch (id) {
            case "water" -> {
                if (player.isInWaterOrRain()) {
                    player.addEffect(new MobEffectInstance(
                            MobEffects.DOLPHINS_GRACE, 60, 0, true, false, false));
                }
            }
            case "fire" -> player.addEffect(new MobEffectInstance(
                    MobEffects.FIRE_RESISTANCE, 60, 0, true, false, false));
            case "nature" -> {
                if (player.tickCount % 60 == 7 && player.getHealth() < player.getMaxHealth()) {
                    player.heal(awakened ? 1.0f : 0.5f);
                }
            }
            case "light" -> {
                player.removeEffect(MobEffects.BLINDNESS);
                player.removeEffect(MobEffects.DARKNESS);
                player.addEffect(new MobEffectInstance(
                        MobEffects.NIGHT_VISION, 260, 0, true, false, false));
            }
            case "darkness" -> {
                int light = level.getMaxLocalRawBrightness(player.blockPosition());
                if (light <= 7 || !level.isDay()) {
                    player.addEffect(new MobEffectInstance(
                            MobEffects.MOVEMENT_SPEED, 60, awakened ? 1 : 0, true, false, false));
                }
            }
            default -> {
                // Earth/Lightning/Wind stat modifiers live on getAttributeModifiers; Ice handled onHurt.
            }
        }
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;

        // 1. Defender holding a Primordial Trident: reactive immunities & thorns
        if (target instanceof ServerPlayer defender) {
            ItemStack defHeld = findHeldTrident(defender);
            if (!defHeld.isEmpty() && defHeld.getItem() instanceof PrimordialTridentItem defTrident) {
                boolean defAwakened = PrimordialTridentItem.isAwakened(defHeld);
                String defId = defTrident.getAspect().id().getPath();
                switch (defId) {
                    case "lightning" -> {
                        if (event.getSource().is(DamageTypeTags.IS_LIGHTNING)) {
                            event.setCanceled(true);
                            return;
                        }
                    }
                    case "ice" -> {
                        if (event.getSource().is(DamageTypeTags.IS_FREEZING)) {
                            event.setCanceled(true);
                            return;
                        }
                    }
                    case "wind" -> {
                        if (event.getSource().is(DamageTypeTags.IS_FALL)) {
                            event.setAmount(event.getAmount() * (defAwakened ? 0.30f : 0.50f));
                        }
                    }
                    case "fire" -> {
                        Entity attacker = event.getSource().getDirectEntity();
                        if (attacker instanceof LivingEntity livingAttacker && livingAttacker != defender) {
                            livingAttacker.setSecondsOnFire(defAwakened ? 5 : 3);
                        }
                    }
                    default -> {}
                }
            }
        }

        // 2. Attacker holding or throwing a Primordial Trident: elemental synergy damage multipliers
        Entity src = event.getSource().getEntity();
        Entity direct = event.getSource().getDirectEntity();
        if (src instanceof ServerPlayer attacker) {
            String atkId = null;
            boolean atkAwakened = false;
            if (direct instanceof TridentStrikeEntity strike) {
                TridentAspect asp = strike.getAspect();
                if (asp != null) {
                    atkId = asp.id().getPath();
                    atkAwakened = PrimordialTridentItem.isAwakened(strike.getPickupItem());
                }
            } else if (direct == attacker && event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)) {
                ItemStack atkHeld = attacker.getMainHandItem();
                if (!atkHeld.isEmpty() && atkHeld.getItem() instanceof PrimordialTridentItem atkTrident) {
                    atkId = atkTrident.getAspect().id().getPath();
                    atkAwakened = PrimordialTridentItem.isAwakened(atkHeld);
                }
            }
            if (atkId != null) {
                switch (atkId) {
                    case "water" -> {
                        boolean soaked = !com.ember.duality.item.WeaponStacks.owners(
                                target, WaterTridentAspectBehavior.SOAK_KEY, target.level().getGameTime()).isEmpty();
                        if (target.isInWaterOrRain() || soaked) {
                            event.setAmount(event.getAmount() * (atkAwakened ? 1.22f : 1.15f));
                        }
                    }
                    case "ice" -> {
                        if (target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) || target.getTicksFrozen() > 0) {
                            event.setAmount(event.getAmount() * (atkAwakened ? 1.18f : 1.10f));
                        }
                    }
                    case "darkness" -> {
                        if (target.getHealth() < target.getMaxHealth() * 0.50f) {
                            event.setAmount(event.getAmount() * (atkAwakened ? 1.18f : 1.10f));
                        }
                    }
                    default -> {}
                }
            }
        }

        // 3. Wind Trident Gale Updraft: +35% Air-Crit on airborne targets inside the window.
        long until = target.getPersistentData().getLong(WindTridentAspectBehavior.KEY_AIR_CRIT_UNTIL);
        if (until <= 0L) return;
        long now = target.level().getGameTime();
        if (now >= until) {
            target.getPersistentData().remove(WindTridentAspectBehavior.KEY_AIR_CRIT_UNTIL);
            return;
        }
        if (target.onGround()) return;
        target.getPersistentData().remove(WindTridentAspectBehavior.KEY_AIR_CRIT_UNTIL);
        event.setAmount(event.getAmount() * WindTridentAspectBehavior.AIR_CRIT_MULTIPLIER);
    }

    private static ItemStack findHeldTrident(ServerPlayer player) {
        ItemStack main = player.getMainHandItem();
        if (main.getItem() instanceof PrimordialTridentItem) return main;
        ItemStack off = player.getOffhandItem();
        if (off.getItem() instanceof PrimordialTridentItem) return off;
        return ItemStack.EMPTY;
    }
}
