package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.state.DualityState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class EclipseBladeEvents {

    // === Corrupted Edge: damage scaling with corruption ===
    @SubscribeEvent
    public static void onAttack(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (!isHoldingBlade(player)) return;

        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            DualityState state = data.getActiveState();
            if (state == null) return;

            int corr = data.getSoulCorruption();
            float scale = corr / 200f; // 0 to 0.5

            if (state == DualityState.UNHOLY) {
                event.setAmount(event.getAmount() * (1f + scale));
            } else {
                event.setAmount(event.getAmount() * (1f - scale));
            }
        });
    }

    // === Soul Harvest: on-kill effect ===
    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (!isHoldingBlade(player)) return;

        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            DualityState state = data.getActiveState();
            if (state == null) return;

            if (state == DualityState.HOLY) {
                data.addSoulCorruption(-15);
            } else {
                player.heal(4f);
                data.addSoulCorruption(5);
            }
        });
    }

    // === Eclipse Presence: aura buff/debuff ===
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (!isHoldingBlade(player)) return;

        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            DualityState state = data.getActiveState();
            if (state == null) return;

            if (player.tickCount % 30 != 0) return;

            if (state == DualityState.HOLY) {
                AABB allyArea = player.getBoundingBox().inflate(6.0);
                for (LivingEntity ally : player.level().getEntitiesOfClass(LivingEntity.class, allyArea,
                        e -> e instanceof Player && e != player && e.isAlive())) {
                    if (ally.getEffect(MobEffects.DIG_SPEED) == null ||
                            ally.getEffect(MobEffects.DIG_SPEED).getDuration() < 40) {
                        ally.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 0, true, false));
                    }
                }
            } else {
                AABB enemyArea = player.getBoundingBox().inflate(6.0);
                for (LivingEntity enemy : player.level().getEntitiesOfClass(LivingEntity.class, enemyArea,
                        e -> !(e instanceof Player) && e.isAlive())) {
                    if (enemy.getEffect(MobEffects.MOVEMENT_SLOWDOWN) == null ||
                            enemy.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getDuration() < 30) {
                        enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0, true, false));
                    }
                }
            }
        });
    }

    private static boolean isHoldingBlade(Player player) {
        ItemStack main = player.getMainHandItem();
        return !main.isEmpty() && main.getItem() instanceof EclipseBladeItem;
    }
}
