package com.ember.duality.element.combat;

import com.ember.duality.Duality;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Event handler applying elemental alignment matchup multipliers (e.g. Light vs Dark = 2x) during combat.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ElementCombatMatchupHandler {

    private ElementCombatMatchupHandler() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim == null || victim.level().isClientSide()) return;

        if (event.getSource().getEntity() instanceof LivingEntity attacker) {
            float multiplier = ElementMatchupCalculator.calculateMatchupMultiplier(attacker, victim);
            if (multiplier != 1.0f) {
                float originalDamage = event.getAmount();
                float newDamage = originalDamage * multiplier;
                event.setAmount(newDamage);

                Duality.LOGGER.debug("[ElementMatchup] Multiplier {:.1f}x applied (Attacker: {} [{}], Victim: {} [{}], Damage: {:.1f} -> {:.1f})",
                        multiplier,
                        attacker.getName().getString(),
                        ElementMatchupCalculator.getEntityAlignment(attacker),
                        victim.getName().getString(),
                        ElementMatchupCalculator.getEntityAlignment(victim),
                        originalDamage,
                        newDamage);
            }
        }
    }
}
