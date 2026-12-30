package com.ember.duality.trident;

import com.ember.duality.Duality;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The trident's one hook into the game's event bus, all server-decided.
 *
 * <p>THE TIMED-STATE SWEEP. One {@code LivingTickEvent} subscriber, gated to once a second per entity
 * and to behaviours that expose a persistent-data key, drives optional per-second Aspect effects.
 * Water's whole passive cadence — control, drowning pressure, the disarm — lives behind that one gate,
 * while hit-only Fire opts out without carrying fake soak state.
 *
 * <p>Everything else the weapon does rides vanilla's own paths: the melee passive in the item's
 * {@code hurtEnemy}, the throw in {@code releaseUsing}, the flight and impact in
 * {@link TridentStrikeEntity}. No click interception, no custom packets — the design brief is
 * "fights like a vanilla trident", and the honest way to guarantee that is to let vanilla's
 * input path run unmodified.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class PrimordialTridentEvents {

    private PrimordialTridentEvents() {}

    // ------------------------------------------------------------------
    // the soak sweep
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel level)) return;
        // Once per second, offset off the zero tick so it does not land on the same frame as
        // every other mod's interval work.
        if (entity.tickCount % 20 != 7) return;

        long now = level.getGameTime();
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            TridentAspectBehavior behavior = aspect.behavior();
            if (behavior == null) continue;
            String soakKey = behavior.soakKey();
            if (soakKey == null) continue;
            // Cheap gate: the soak compound only exists after the first hit, so the overwhelming
            // majority of entities never reach the pruning read at all.
            if (!entity.getPersistentData().contains(soakKey)) continue;
            behavior.onSoakSecond(level, entity, now);
        }
    }

    /** v3.0.0 Wind Trident Gale Updraft: +35% Air-Crit on airborne targets inside the 40t window. */
    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;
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
}
