package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EffectStackStore;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Accumulates progress on a target and spends the whole accumulation at once.
 *
 * <p>The engine's threshold verb, and the reason {@link EffectStackStore} exists. Every other effect
 * type resolves entirely within the trigger that fired it; this one is the only one whose outcome
 * depends on a history. What it buys in gameplay terms is a relic the player has to actively work
 * toward inside a fight — commit to one enemy, land the hits, position for the payoff — rather than a
 * percentage that applies whether they are paying attention or not.
 *
 * <p>Two returns, and the difference matters. While merely counting, {@code execute} returns
 * <em>false</em>, which the engine reads as a no-op and therefore does not start the declared
 * cooldown; only the detonation returns true and arms it. A consequence worth stating plainly: while
 * that cooldown runs the engine skips this effect entirely, so the counter does not advance either.
 * The relic is recharging, and its progress bar is stopped while it does.
 *
 * <p>Detonation damage is deliberately split between a flat figure and a fraction of the wearer's
 * maximum health. The flat part keeps the proc meaningful early; the scaling part keeps it relevant
 * later without ever becoming a damage multiplier on the wearer's weapon, so it cannot compound with
 * the percentage bonuses the rest of the equipment set grants.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code key} — counter name (required). Namespaced automatically if bare.</li>
 *   <li>{@code max} — hits needed to detonate (default 10)</li>
 *   <li>{@code window} — ticks the counter survives without progress (default 120, i.e. 6s)</li>
 *   <li>{@code bind_target} — reset the counter when the wearer switches target (default true)</li>
 *   <li>{@code radius} — detonation radius in blocks (default 3.5)</li>
 *   <li>{@code damage} — flat detonation damage (default 6)</li>
 *   <li>{@code health_scale} — fraction of the wearer's max health added to it (default 0)</li>
 *   <li>{@code element} — element applied to everything caught, or absent for none</li>
 *   <li>{@code element_duration} — ticks of that application (default 100)</li>
 *   <li>{@code element_intensity} — intensity of that application (default 1)</li>
 *   <li>{@code particle}, {@code sound} — feedback tokens, see {@link EffectFeedback}</li>
 * </ul>
 */
public final class StackingProcEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "stacking_proc");
    public static final StackingProcEffectType INSTANCE = new StackingProcEffectType();

    /**
     * Wearers with a detonation in flight.
     *
     * <p>The detonation hurts entities, which fires {@code LivingHurtEvent}, which the equipment
     * bridge dispatches straight back into this effect on the same trigger that started it. Without
     * this guard the proc would count its own explosion as progress toward the next one, and a
     * detonation that caught several entities would count several times.
     */
    private static final Set<UUID> DETONATING = ConcurrentHashMap.newKeySet();

    private StackingProcEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        String key = params.getString("key", "");
        if (key.isEmpty()) {
            Duality.LOGGER.warn("{}: missing 'key' param on {}", ID, context.sourceItemId());
            return false;
        }
        LivingEntity target = context.target();
        if (target == null || !target.isAlive()) {
            return false;
        }
        ServerPlayer wearer = context.wearer();
        if (DETONATING.contains(wearer.getUUID())) {
            return false;
        }

        int max = Math.max(2, params.getInt("max", 10));
        String qualified = EffectStackStore.qualify(context.sourceItemId(), key);
        long gameTime = context.level().getGameTime();
        UUID bound = params.getBoolean("bind_target", true) ? target.getUUID() : null;

        int stacks = EffectStackStore.add(wearer.getUUID(), qualified, bound,
                gameTime, params.getInt("window", 120));
        ParticleOptions particle = EffectFeedback.particle(params.getString("particle", ""));

        if (stacks < max) {
            // One pip per stack: enough to count the progress, not enough to obscure the fight.
            EffectFeedback.pip(context.level(), target, particle);
            return false;
        }

        EffectStackStore.consume(wearer.getUUID(), qualified, gameTime);
        detonate(context, params, target, particle);
        return true;
    }

    /** Resolves the payoff: area damage, optional elemental application, and the feedback for both. */
    private void detonate(@Nonnull EquipmentEffectContext context,
                          @Nonnull EffectParams params,
                          @Nonnull LivingEntity epicentre,
                          @Nonnull ParticleOptions particle) {
        ServerPlayer wearer = context.wearer();
        ServerLevel level = context.level();
        double radius = Math.max(0.5, params.getDouble("radius", 3.5));
        float amount = (float) (params.getDouble("damage", 6.0)
                + params.getDouble("health_scale", 0.0) * wearer.getMaxHealth());
        ResourceLocation element = params.getId("element");
        int elementDuration = params.getInt("element_duration", 100);
        int elementIntensity = params.getInt("element_intensity", 1);
        Vec3 centre = epicentre.position();

        EffectFeedback.burst(level, centre.add(0.0, epicentre.getBbHeight() * 0.5, 0.0), particle, 24, radius * 0.4);
        EffectFeedback.ring(level, centre, particle, radius, 20);
        EffectFeedback.play(level, centre, EffectFeedback.sound(params.getString("sound", "detonate")), 0.7f, 1.2f);

        DETONATING.add(wearer.getUUID());
        try {
            double knockup = params.getDouble("knockup", 0.0);
            AABB area = epicentre.getBoundingBox().inflate(radius);
            for (LivingEntity caught : level.getEntitiesOfClass(LivingEntity.class, area,
                    entity -> entity.isAlive() && entity != wearer && entity.distanceToSqr(centre) <= radius * radius)) {
                if (amount > 0.0f) {
                    caught.hurt(wearer.damageSources().magic(), amount);
                }
                if (knockup > 0.0) {
                    Vec3 v = caught.getDeltaMovement();
                    caught.setDeltaMovement(v.x, Math.max(v.y, knockup), v.z);
                    caught.hurtMarked = true;
                }
                if (element != null && elementDuration > 0) {
                    ElementAPI.addElement(caught, element, elementDuration, elementIntensity,
                            AfflictionSource.itemEffect(wearer.getUUID(), context.sourceItemId()));
                }
            }
        } finally {
            DETONATING.remove(wearer.getUUID());
        }
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        EffectParams params = effect.params();
        int max = Math.max(2, params.getInt("max", 10));
        double flat = params.getDouble("damage", 6.0);
        double healthScale = params.getDouble("health_scale", 0.0);
        double radius = Math.max(0.5, params.getDouble("radius", 3.5));
        int window = params.getInt("window", 120);

        StringBuilder payload = new StringBuilder();
        if (flat > 0.0) {
            payload.append(EffectDescriptions.amount(flat));
        }
        if (healthScale > 0.0) {
            payload.append(payload.length() > 0 ? " + " : "")
                    .append(EffectDescriptions.percent(healthScale).substring(1))
                    .append(" of max health");
        }

        // Two lines, because the mechanic has two halves the player must understand separately: what
        // builds it, and what spending it does.
        List<Component> lines = new java.util.ArrayList<>(3);
        lines.add(EffectDescriptions.benefit("Every hit on one enemy builds a mark, up to " + max));
        lines.add(EffectDescriptions.benefit("The " + max + ordinal(max) + " hit spends them all: "
                + (payload.length() == 0 ? "an elemental burst" : payload + " damage")
                + " in " + EffectDescriptions.amount(radius) + " blocks"));

        ResourceLocation element = params.getId("element");
        if (element != null && params.getInt("element_duration", 100) > 0) {
            lines.add(EffectDescriptions.benefit("The burst applies "
                    + EffectDescriptions.title(element.getPath())));
        }
        if (window > 0) {
            lines.add(EffectDescriptions.drawback("Marks fade after "
                    + EffectDescriptions.seconds(window) + " and reset on a new target"));
        }
        return List.copyOf(lines);
    }

    /** English ordinal suffix, so the line reads "the 10th hit" rather than "hit number 10". */
    private static String ordinal(int value) {
        int mod100 = value % 100;
        if (mod100 >= 11 && mod100 <= 13) {
            return "th";
        }
        return switch (value % 10) {
            case 1 -> "st";
            case 2 -> "nd";
            case 3 -> "rd";
            default -> "th";
        };
    }
}
