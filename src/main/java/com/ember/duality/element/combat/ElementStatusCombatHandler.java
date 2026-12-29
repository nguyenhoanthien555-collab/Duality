package com.ember.duality.element.combat;

import com.ember.duality.Duality;
import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.behavior.DarknessBehavior;
import com.ember.duality.element.behavior.EarthBehavior;
import com.ember.duality.element.behavior.IceBehavior;
import com.ember.duality.element.behavior.LightBehavior;
import com.ember.duality.element.behavior.NatureBehavior;
import com.ember.duality.element.behavior.WaterBehavior;
import com.ember.duality.element.behavior.WindBehavior;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Combat hooks for the secondary status identities of the nine elements:
 * <ul>
 *   <li><b>Water:</b> soaked attackers deal slightly less fire damage.</li>
 *   <li><b>Ice:</b> Brittle targets take extra direct physical/projectile damage per stack.</li>
 *   <li><b>Light:</b> Illuminated enemies take slightly more incoming damage (+8..+15%).</li>
 *   <li><b>Nature:</b> Thorn Sap heals players slightly on cooldown when hitting Nature-afflicted enemies.</li>
 *   <li><b>Earth / Wind:</b> enemies suffer amplified knockback (capped at 1.8x combined).</li>
 *   <li><b>Darkness:</b> suppresses incoming healing by stack count (15%..50%).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ElementStatusCombatHandler {

    private static final long THORN_SAP_COOLDOWN_TICKS = 20L;
    private static final float MAX_KNOCKBACK_MULTIPLIER = 1.8f;
    private static final Map<UUID, Long> THORN_SAP_LAST_TICK = new ConcurrentHashMap<>();

    private ElementStatusCombatHandler() {}

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim == null || victim.level().isClientSide()) return;

        DamageSource source = event.getSource();
        LivingEntity attacker = source.getEntity() instanceof LivingEntity living ? living : null;
        float amount = event.getAmount();
        if (amount <= 0.0f) return;

        // 1. Water: soaked attackers deal dampened outgoing fire damage.
        if (attacker != null && source.is(DamageTypeTags.IS_FIRE)
                && ElementAPI.hasElement(attacker, ElementIds.WATER)) {
            amount *= WaterBehavior.SOAKED_FIRE_DAMPEN_MULTIPLIER;
        }

        // 2. Ice: Brittle increases direct non-fire/non-wither/non-bypass physical & projectile damage.
        AfflictionSnapshot ice = ElementAPI.getElement(victim, ElementIds.ICE);
        if (ice != null && source.getDirectEntity() != null
                && !source.is(DamageTypeTags.IS_FIRE)
                && !source.is(DamageTypes.WITHER)
                && !source.is(DamageTypeTags.BYPASSES_ARMOR)) {
            amount *= 1.0f + IceBehavior.brittleBonus(ice.stackCount());
        }

        // 3. Light: Illuminated increases incoming damage on all Enemy hostiles.
        if (victim instanceof Enemy) {
            AfflictionSnapshot light = ElementAPI.getElement(victim, ElementIds.LIGHT);
            if (light != null) {
                amount *= 1.0f + LightBehavior.illuminatedVulnerability(light.intensity());
            }
        }

        if (amount != event.getAmount()) {
            event.setAmount(amount);
        }

        // 4. Nature: Thorn Sap — hitting a Nature-afflicted Enemy restores a small amount of HP on cooldown.
        if (attacker instanceof Player player && victim instanceof Enemy && amount > 0.5f
                && source.getDirectEntity() != null
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && player.getHealth() < player.getMaxHealth()) {
            AfflictionSnapshot nature = ElementAPI.getElement(victim, ElementIds.NATURE);
            if (nature != null) {
                long now = victim.level().getGameTime();
                UUID playerId = player.getUUID();
                Long last = THORN_SAP_LAST_TICK.get(playerId);
                if (last == null || now - last >= THORN_SAP_COOLDOWN_TICKS) {
                    THORN_SAP_LAST_TICK.put(playerId, now);
                    float heal = NatureBehavior.thornSapHeal(nature.intensity());
                    if (heal > 0.0f) {
                        player.heal(heal);
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingKnockBack(LivingKnockBackEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim == null || victim.level().isClientSide() || !(victim instanceof Enemy)) return;

        float multiplier = 1.0f;
        AfflictionSnapshot earth = ElementAPI.getElement(victim, ElementIds.EARTH);
        if (earth != null) {
            multiplier *= (float) (1.0 + EarthBehavior.knockbackVulnerability(earth.intensity()));
        }
        AfflictionSnapshot wind = ElementAPI.getElement(victim, ElementIds.WIND);
        if (wind != null) {
            multiplier *= (float) (1.0 + WindBehavior.knockbackAmplification(wind.intensity()));
        }

        if (multiplier > 1.0f) {
            event.setStrength(event.getStrength() * Math.min(MAX_KNOCKBACK_MULTIPLIER, multiplier));
        }
    }

    @SubscribeEvent
    public static void onLivingHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) return;
        AfflictionSnapshot darkness = ElementAPI.getElement(entity, ElementIds.DARKNESS);
        if (darkness != null) {
            float cut = DarknessBehavior.healingReduction(darkness.stackCount());
            if (cut > 0.0f) {
                event.setAmount(event.getAmount() * (1.0f - cut));
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null && !event.getEntity().level().isClientSide()) {
            THORN_SAP_LAST_TICK.remove(event.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        THORN_SAP_LAST_TICK.clear();
    }
}
