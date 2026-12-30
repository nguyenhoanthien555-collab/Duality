package com.ember.duality.item;

import com.ember.duality.Duality;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Where Abyssal Shred is actually paid out: one multiplier on damage that lands inside an open window.
 *
 * <h2>Why {@link LivingDamageEvent} and not {@link net.minecraftforge.event.entity.living.LivingHurtEvent}</h2>
 * {@code LivingHurtEvent} fires before armour, enchantments and resistance are resolved, so a bonus added there
 * is then partly absorbed -- against an armoured target the tooltip's 50% would arrive as something smaller, and
 * how much smaller would depend on the target's armour, which is exactly the class of "why did that do nothing"
 * problem the old armour-shred mechanic was replaced for. {@code LivingDamageEvent} fires after all of it, on the
 * number that is about to be subtracted from health, so 50% more means 50% more.
 *
 * <p>{@link EventPriority#LOW} so it lands after handlers that are still deciding what the hit is worth, and
 * before nothing that matters. A vulnerability window is the last word on a hit, not a term in the middle of it.
 *
 * <h2>What cannot happen here</h2>
 * There is no recursion to guard against, because this handler never deals damage -- it scales a number that is
 * already in flight and returns. It cannot double-apply either: {@code LivingDamageEvent} fires once per damage
 * instance, and the window is read, never written, on this path.
 *
 * <p>The one thing it does write is the cleanup: an expired stamp is removed the first time a hit finds it
 * expired, so a mob that was shredded once does not carry a dead long in its saved data forever.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class AbyssalCleaverEvents {

    private AbyssalCleaverEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;

        long now = target.level().getGameTime();
        long expiresAt = AbyssalCleaverItem.shredExpiry(target);
        if (expiresAt == 0L) return;

        boolean open = LegendaryRules.Abyssal.active(now, expiresAt);
        if (!open) {
            target.getPersistentData().remove(AbyssalCleaverItem.KEY_SHRED);
            target.getPersistentData().remove(AbyssalCleaverItem.KEY_SHRED_MULT);
            return;
        }

        // Both gates come from LegendaryRules rather than being spelled out here, so the rule a test exercises
        // and the rule the game runs are the same expression.
        boolean applies = LegendaryRules.Abyssal.amplifies(
                event.getSource().getEntity() instanceof LivingEntity,
                event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY));

        if (!applies) return;
        if (target.getPersistentData().contains(AbyssalCleaverItem.KEY_SHRED_MULT)) {
            float mult = target.getPersistentData().getFloat(AbyssalCleaverItem.KEY_SHRED_MULT);
            event.setAmount(event.getAmount() * (1.0f + Math.max(0.0f, mult)));
            return;
        }
        float amplified = LegendaryRules.Abyssal.amplify(event.getAmount(), true, true);
        if (amplified != event.getAmount()) {
            event.setAmount(amplified);
        }
    }
}
