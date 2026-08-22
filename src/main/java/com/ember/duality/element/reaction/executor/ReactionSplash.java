package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.element.resistance.ReactionRules;
import com.ember.duality.element.skill.effect.RadialFalloff;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * The one place a reaction is allowed to hurt somebody other than the entity it fired on.
 *
 * <p>Four reactions used to spread outward by hand — Aurora arced, Void Current forked, Firestorm and
 * Overcharge simply hit everything in a four-block ball — and all four did it the same wrong way:
 * {@code victim.hurt(magic, flatDamage)}. That raw call skipped {@link ReactionRules#calculateDamage},
 * so a splash victim's resistances, immunities and vulnerabilities were read for the reaction's primary
 * target and ignored for every other body in the radius. An entity flagged immune to Fire still took
 * Firestorm's splash. Two of the four also had no cap at all, which made the reaction's real output a
 * function of how many mobs the player had herded together rather than of the reaction.
 *
 * <p>So splash now runs through here, and here does four things the hand-rolled loops did not:
 *
 * <ul>
 *   <li><b>Resistance</b> — damage goes through {@link ReactionRules#calculateDamage} against the victim,
 *       not the origin, so the resistance profile that governs a direct hit governs a splash hit.</li>
 *   <li><b>Immunity</b> — a victim immune to the element the splash carries is skipped outright rather
 *       than hit for a multiplied-to-zero zero, which also keeps it out of the target count.</li>
 *   <li><b>A cap</b> — nearest bodies first, then stop. Nearest-first rather than iteration order makes
 *       the cap mean something spatially instead of meaning whichever entities the chunk happened to
 *       list first.</li>
 *   <li><b>Falloff</b> — {@link RadialFalloff}, the curve the skill system already uses, so a splash's
 *       edge is worth less than its centre and the existing {@code area_falloff} config governs both.</li>
 * </ul>
 *
 * <p>Deliberately absent: the {@code invulnerableTime = 0} that {@code DIRECT_DAMAGE} performs on the
 * reaction's own target. Splash keeps vanilla invulnerability frames, and that is the anti-spam measure —
 * a multi-hit weapon that re-triggers a reaction three times inside ten ticks lands one splash on the
 * bystanders, not three. Zeroing the frames here is what would turn a radius into a damage-per-swing
 * multiplier.
 *
 * <p>The origin is an {@link Entity} rather than a {@link LivingEntity} because not every source of a
 * reaction area is alive. The Bloom core is a plain entity that sits on the ground and pops; it had its
 * own copy of the uncapped loop described above, and widening the parameter is what let it delegate here
 * instead of keeping one. Nothing in the implementation needed a living origin: the bounding box, the
 * level, the alliance check and the damage source are all declared on {@code Entity}.
 */
public final class ReactionSplash {

    /**
     * Bodies one splash may touch when the caller does not say. Three is the cap Aurora already used and
     * the number two other reactions were missing; it is small on purpose, because the point of a cap is
     * that a reaction's output stops scaling with the size of the crowd.
     */
    public static final int DEFAULT_MAX_TARGETS = 3;

    private ReactionSplash() {}

    /**
     * Hostiles within {@code radius} of {@code origin}, nearest first, capped at {@code maxTargets}.
     *
     * <p>Excludes the origin itself, anything dead, and anything allied to the origin. Suppression is not
     * consulted: it governs whether a new aura may land, not whether damage may, and the callers that
     * apply an aura on top of a splash go through the element manager, which enforces it.
     */
    public static List<LivingEntity> gather(Entity origin, double radius, int maxTargets) {
        if (origin == null || origin.level().isClientSide() || radius <= 0.0 || maxTargets <= 0) {
            return List.of();
        }
        AABB box = origin.getBoundingBox().inflate(radius);
        List<LivingEntity> found = new ArrayList<>(origin.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != origin && e.isAlive() && !e.isAlliedTo(origin)));
        found.sort(Comparator.comparingDouble(e -> e.distanceToSqr(origin)));
        return found.size() <= maxTargets ? found : List.copyOf(found.subList(0, maxTargets));
    }

    /**
     * Share of a splash's damage a victim keeps at its distance from the origin, per {@link RadialFalloff}.
     *
     * <p>Measured centre-to-centre rather than to the nearest face of the collision box: a splash has no
     * telegraphed circle for a player to read the rim of, so the extra precision the skill selector needs
     * buys nothing here, and centre-to-centre cannot hand a selected target a distance past the radius.
     */
    public static float falloff(Entity origin, LivingEntity victim, double radius) {
        if (origin == null || victim == null || radius <= 0.0 || !RadialFalloff.isEnabled()) {
            return 1.0f;
        }
        double distance = Math.sqrt(victim.distanceToSqr(origin));
        return (float) RadialFalloff.multiplier(distance, radius, RadialFalloff.edgeMultiplier(), RadialFalloff.curve());
    }

    /**
     * Splashes {@code baseDamage} of {@code elementId} outward from {@code origin} and returns how many
     * bodies it actually reached.
     *
     * <p>{@code onHit} runs only for a victim the splash was allowed to damage, so a caller can hang the
     * aura application or the intensity drain off it without repeating the immunity check. It runs after
     * the damage, so it observes post-hit health.
     */
    public static int splash(Entity origin,
                             ResourceLocation elementId,
                             double radius,
                             int maxTargets,
                             float baseDamage,
                             Consumer<LivingEntity> onHit) {
        if (origin == null || origin.level().isClientSide() || baseDamage <= 0.0f) {
            return 0;
        }
        int hit = 0;
        for (LivingEntity victim : gather(origin, radius, maxTargets)) {
            float scaled = baseDamage * falloff(origin, victim, radius);
            float finalDamage = ReactionRules.calculateDamage(victim, elementId, scaled);
            if (finalDamage <= 0.0f) {
                continue;
            }
            victim.hurt(origin.damageSources().magic(), finalDamage);
            if (onHit != null) {
                onHit.accept(victim);
            }
            hit++;
        }
        return hit;
    }

    /**
     * A splash that only reaches out to touch, without damaging — Eclipse's intensity drain.
     *
     * <p>Separate from {@link #splash} because a zero-damage call to that method would return before
     * doing anything, and because a drain is not resisted: an entity's Fire resistance has no bearing on
     * whether a polarity collapse can strip a point of aura off it. What bounds it instead is the same
     * nearest-first cap, so a collapse in a mob farm is not an unbounded sweep over every body in range.
     */
    public static int touch(Entity origin, double radius, int maxTargets, Consumer<LivingEntity> onTouch) {
        if (origin == null || origin.level().isClientSide() || onTouch == null) {
            return 0;
        }
        List<LivingEntity> victims = gather(origin, radius, maxTargets);
        for (LivingEntity victim : victims) {
            onTouch.accept(victim);
        }
        return victims.size();
    }

    /**
     * Cadence floor shared with the periodic reaction states, re-exported so a caller reasoning about
     * splash pacing does not have to reach into {@link ReactionStateManager} for the number.
     */
    public static int cadenceFloorTicks() {
        return ReactionStateManager.MIN_PERIODIC_INTERVAL_TICKS;
    }
}
