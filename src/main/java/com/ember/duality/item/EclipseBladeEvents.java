package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.state.DualityState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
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

    /**
     * Corrupted Edge, at maximum corruption (100).
     *
     * <p>The penalty is capped at a quarter and the bonus is left where it was. Both are stated in the
     * blade's tooltip, which reads these constants directly so the two can never drift: a hidden damage
     * penalty is the kind of thing a player discovers by dying, and the old tooltip only promised that
     * damage "scales with soul corruption" while a Holy wielder was silently losing up to half of it.
     */
    public static final float HOLY_MAX_PENALTY = 0.25f;
    public static final float UNHOLY_MAX_BONUS = 0.50f;

    /**
     * Radius of the Eclipse Presence aura, in blocks.
     *
     * <p>Read by the blade's tooltip for the same reason the two Corrupted Edge figures are: the aura
     * was a literal here and the words "6-block aura" were a literal in the language file, with nothing
     * tying them together.
     */
    public static final double PRESENCE_RADIUS = 6.0;

    /**
     * Soul Harvest, per kill.
     *
     * <p>Named for the same reason as the Corrupted Edge pair: these were literals here and the
     * tooltip summarised all three as "Kills restore health / cleanse corruption", which reads as
     * two gifts. The Unholy half is a trade — it buys the heal with corruption — and that is exactly
     * the sort of cost a player should not have to infer from a rising gauge.
     */
    public static final int HARVEST_HOLY_CLEANSE = 15;
    public static final float HARVEST_UNHOLY_HEAL = 4f;
    public static final int HARVEST_UNHOLY_CORRUPTION = 5;

    /** Soul corruption is clamped to this by the capability; the scale is read against it. */
    private static final float MAX_CORRUPTION = 100f;

    // === Corrupted Edge: damage scaling with corruption ===
    @SubscribeEvent
    public static void onAttack(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        // Melee only. An arrow, a thrown potion or any indirect source is not the blade's edge, and
        // scaling those by the blade merely held in hand was a universal damage modifier in disguise.
        if (event.getSource().getDirectEntity() != player) return;
        if (!isHoldingBlade(player)) return;

        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            DualityState state = data.getActiveState();
            if (state == null) return;

            float scale = Mth.clamp(data.getSoulCorruption() / MAX_CORRUPTION, 0f, 1f);

            if (state == DualityState.UNHOLY) {
                event.setAmount(event.getAmount() * (1f + UNHOLY_MAX_BONUS * scale));
            } else {
                event.setAmount(event.getAmount() * (1f - HOLY_MAX_PENALTY * scale));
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
                data.addSoulCorruption(-HARVEST_HOLY_CLEANSE);
            } else {
                player.heal(HARVEST_UNHOLY_HEAL);
                data.addSoulCorruption(HARVEST_UNHOLY_CORRUPTION);
            }
        });
    }

    // === Eclipse Presence & Relic Synergy Visual ===
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (!isHoldingBlade(player)) return;

        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            DualityState state = data.getActiveState();
            if (state == null) return;

            // Subtle Relic Synergy Visual: 1 single particle every 3 seconds (60 ticks)
            if (player.tickCount % 60 == 0) {
                var p = (state == DualityState.HOLY) ? ParticleTypes.END_ROD : ParticleTypes.SOUL;
                player.serverLevel().sendParticles(p,
                        player.getX(), player.getY() + 1.0, player.getZ(),
                        1, 0.05, 0.1, 0.05, 0.01);
            }

            if (player.tickCount % 30 != 0) return;

            if (state == DualityState.HOLY) {
                AABB allyArea = player.getBoundingBox().inflate(PRESENCE_RADIUS);
                for (LivingEntity ally : player.level().getEntitiesOfClass(LivingEntity.class, allyArea,
                        e -> WeaponTargeting.isAlly(player, e))) {
                    if (ally.getEffect(MobEffects.DIG_SPEED) == null ||
                            ally.getEffect(MobEffects.DIG_SPEED).getDuration() < 40) {
                        ally.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 0, true, false));
                    }
                }
            } else {
                // Same filter the detonation uses: the aura used to slow the wielder's own wolf and
                // every villager standing nearby, because "not a Player" was the whole test.
                AABB enemyArea = player.getBoundingBox().inflate(PRESENCE_RADIUS);
                for (LivingEntity enemy : player.level().getEntitiesOfClass(LivingEntity.class, enemyArea,
                        e -> WeaponTargeting.isHostile(player, e))) {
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
