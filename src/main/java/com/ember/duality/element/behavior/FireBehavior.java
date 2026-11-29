package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.entity.LivingEntity;

/**
 * Built-in behavior for Fire element: ignites target and applies periodic burn damage.
 *
 * <p><b>Vanilla-fire sync (owner rule, 2026-09-13 smoke).</b> The fire element never stacks a second
 * fire damage stream on top of a vanilla burn: while the target carries vanilla fire ticks — from
 * lava, from being set on fire, including the element's own opening ignite — the element's periodic
 * damage stays silent, because the vanilla burn <em>is</em> the fire damage. The Duality affliction
 * itself is untouched by the gate (it still displays, still feeds reactions, still thaws the Hoarfrost
 * Curse through the shared {@code IS_FIRE} tag), and the moment the vanilla burn expires while the
 * affliction is still live, the element's damage resumes for the affliction's remaining window.
 *
 * <p><b>The shape (the rebalance).</b> The opening ignite is deliberately short — two seconds, flat —
 * so the affliction's 100-tick window splits into a vanilla-burn opening (the element rides those
 * ticks) and a three-second element afterglow that scales with the charm ladder. The old five-second
 * intensity-scaled ignite covered the whole window at every rung, which under the sync rule would
 * have left the element's own damage no room to exist at all; scaling it would only cannibalize the
 * very window the ladder sells. Total at Basic (intensity 1): ~2 vanilla + ~4.5 element — in line
 * with Lightning's ~6.0 over its 80-tick window, instead of the ~12.5 double-dipped total this
 * behavior used to print.
 */
public final class FireBehavior implements ElementBehavior {

    public static final FireBehavior INSTANCE = new FireBehavior();

    /**
     * The opening vanilla ignite, in seconds. Flat on purpose — see the class javadoc: a longer,
     * intensity-scaled ignite would eat the afterglow window the charm ladder scales.
     */
    public static final int FIRE_IGNITE_SECONDS = 2;

    private FireBehavior() {}

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        if (entity != null && !entity.level().isClientSide()) {
            entity.setSecondsOnFire(FIRE_IGNITE_SECONDS);
        }
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        LivingEntity entity = context.entity();
        if (entity.level().isClientSide() || !entity.isAlive()) {
            return TickResult.PASS;
        }

        // The sync gate: vanilla burn is the fire damage. One place, at the element's own DoT seam —
        // never per-reaction. PASS (not EXPIRE) so the affliction persists and keeps displaying while
        // suppressed; the damage simply resumes once the vanilla burn runs out.
        if (entity.getRemainingFireTicks() > 0 || entity.isInLava()) {
            return TickResult.PASS;
        }

        int interval = ElementConfig.fireTickInterval != null ? ElementConfig.fireTickInterval.get() : 20;
        if (context.tickCounter() > 0 && context.tickCounter() % interval == 0) {
            float damage = ElementConfig.fireDamage != null ? ElementConfig.fireDamage.get().floatValue() : 1.5f;
            damage = ElementBehavior.scaleByIntensity(damage, context.affliction().getIntensity());
            if (damage > 0.0f) {
                // inFire on purpose: the afterglow stays fire-flavoured, so the Hoarfrost Curse's
                // counterplay (any IS_FIRE hurt thaws it) covers this stream and the vanilla one alike.
                entity.hurt(entity.damageSources().inFire(), damage);
                return TickResult.MUTATED;
            }
        }

        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {}
}
