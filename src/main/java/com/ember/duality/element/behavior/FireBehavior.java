package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementDamageHelper;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

/**
 * Built-in behavior for Fire element: ignites target, ramps burn DoT across up to 5 stacks,
 * and triggers a capped Ignition burst when reaching 5 stacks (off cooldown).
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
 * ticks) and a three-second element afterglow that scales with the charm ladder.
 */
public final class FireBehavior implements ElementBehavior {

    public static final FireBehavior INSTANCE = new FireBehavior();

    /**
     * The opening vanilla ignite, in seconds. Flat on purpose — see the class javadoc: a longer,
     * intensity-scaled ignite would eat the afterglow window the charm ladder scales.
     */
    public static final int FIRE_IGNITE_SECONDS = 2;

    private static final int MAX_IGNITION_STACKS = 5;
    private static final int IGNITION_COOLDOWN_TICKS = 60;
    private static final float MAX_IGNITION_BURST = 6.0f;
    private static final String IGNITION_CD_KEY = "duality:ignition_cd";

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

        int stacks = Math.max(1, context.affliction().getStackCount());
        int intensity = context.affliction().getIntensity();
        boolean mutated = false;

        // Ignition burst on reaching 5 stacks (guarded by per-affliction cooldown metadata)
        if (stacks >= MAX_IGNITION_STACKS) {
            CompoundTag meta = context.affliction().getMetadata();
            long readyAt = meta.getLong(IGNITION_CD_KEY);
            long now = context.currentGameTime();
            if (now >= readyAt) {
                meta.putLong(IGNITION_CD_KEY, now + IGNITION_COOLDOWN_TICKS);
                float burst = Math.min(MAX_IGNITION_BURST, ElementBehavior.scaleByIntensity(2.5f, intensity));
                if (ElementDamageHelper.dealElementDamage(
                        entity, ElementIds.FIRE, burst, context.affliction().getSource(),
                        entity.damageSources().inFire())) {
                    mutated = true;
                }
            }
        }

        int baseInterval = ElementConfig.fireTickInterval != null ? ElementConfig.fireTickInterval.get() : 20;
        // Crisp faster burn cadence at max stacks
        int interval = stacks >= MAX_IGNITION_STACKS ? Math.max(10, baseInterval - 5) : Math.max(1, baseInterval);
        if (context.tickCounter() > 0 && context.tickCounter() % interval == 0) {
            float damage = ElementConfig.fireDamage != null ? ElementConfig.fireDamage.get().floatValue() : 1.5f;
            float stackFactor = 1.0f + 0.25f * (Math.min(stacks, MAX_IGNITION_STACKS) - 1);
            damage = ElementBehavior.scaleByIntensity(damage, intensity) * stackFactor;
            if (damage > 0.0f) {
                // inFire on purpose: the afterglow stays fire-flavoured, so the Hoarfrost Curse's
                // counterplay (any IS_FIRE hurt thaws it) covers this stream and the vanilla one alike.
                if (ElementDamageHelper.dealElementDot(
                        entity, ElementIds.FIRE, damage, context.affliction().getSource(),
                        entity.damageSources().inFire())) {
                    mutated = true;
                }
            }
        }

        return mutated ? TickResult.MUTATED : TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {}
}
