package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.element.resistance.ReactionRules;
import com.ember.duality.element.skill.effect.RadialFalloff;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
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
 *
 * <p><b>The author.</b> A spread's origin is the body it fires on — the zombie the player just hit —
 * so the alliance check above is origin-relative, and the player standing next to that zombie is a foe
 * of the origin and therefore a legal spread target. That is wrong: the player <i>authored</i> the
 * reaction by applying the triggering element, and a reaction must never punish its author. Every verb
 * here therefore takes an optional {@code author} — the applier of the triggering element, resolved
 * from {@link ReactionContext#source()} — and {@link #gather} excludes the author and anything allied
 * to the author on top of the origin-relative rules. Exclusion is not attribution: a spread aura still
 * carries the reaction's name, because the author's weapon should not get billing for what a chained
 * reaction did to a bystander. The no-author overloads predate the rule and pass {@code null}, which
 * gathers exactly as before — the null-author path is the compatibility shape, not a loophole, and new
 * callers must thread the author through.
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
     * The living author of the reaction that {@code context} describes, or {@code null} when there is
     * nothing to resolve — a chained reaction, a null context, a client level, or an author who has
     * since died or logged out.
     *
     * <p>The context's source is the applier of the <i>triggering</i> element: the player whose Wind
     * landed on a burning zombie is the author of the Firestorm that follows, not the zombie. Executors
     * call this once inside their server-side guard and pass the result to their spread verb; they do
     * not re-derive it, and they do not fall back to the origin — a null author means "no exclusion",
     * never "exclude the origin twice".
     */
    @Nullable
    public static LivingEntity resolveAuthor(@Nullable ReactionContext context, Level level) {
        return context == null ? null : resolveAuthor(context.source() == null ? null : context.source().entityId(), level);
    }

    /**
     * {@link #resolveAuthor(ReactionContext, Level)} for callers that hold the author's id rather than
     * the context — the spawned hazard entities, which outlive the context that created them and carry
     * the id in their NBT instead.
     */
    @Nullable
    public static LivingEntity resolveAuthor(@Nullable UUID authorId, Level level) {
        if (authorId == null || level == null || level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        return serverLevel.getEntity(authorId) instanceof LivingEntity author ? author : null;
    }

    /**
     * Hostiles within {@code radius} of {@code origin}, nearest first, capped at {@code maxTargets}.
     *
     * <p>Excludes the origin itself, anything dead, and anything allied to the origin. Suppression is not
     * consulted: it governs whether a new aura may land, not whether damage may, and the callers that
     * apply an aura on top of a splash go through the element manager, which enforces it.
     */
    public static List<LivingEntity> gather(Entity origin, double radius, int maxTargets) {
        return gather(origin, radius, maxTargets, null);
    }

    /**
     * {@link #gather(Entity, double, int)} with the reaction's author excluded — the author themself and
     * anything allied to the author, in addition to the origin-relative rules. This is the overload every
     * reaction-driven spread goes through; the no-author one is for callers with no author to protect
     * (an environmental hazard nobody triggered).
     */
    public static List<LivingEntity> gather(Entity origin, double radius, int maxTargets, @Nullable Entity author) {
        if (origin == null || origin.level().isClientSide() || radius <= 0.0 || maxTargets <= 0) {
            return List.of();
        }
        AABB box = origin.getBoundingBox().inflate(radius);
        List<LivingEntity> found = new ArrayList<>(origin.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != origin && e.isAlive() && !e.isAlliedTo(origin)
                        && (author == null || (e != author && !e.isAlliedTo(author)))));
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
        return splash(origin, elementId, radius, maxTargets, baseDamage, onHit, null);
    }

    /**
     * {@link #splash(Entity, ResourceLocation, double, int, float, Consumer)} with the reaction's author
     * excluded from the crowd — the overload reaction executors go through.
     */
    public static int splash(Entity origin,
                             ResourceLocation elementId,
                             double radius,
                             int maxTargets,
                             float baseDamage,
                             Consumer<LivingEntity> onHit,
                             @Nullable Entity author) {
        if (origin == null || origin.level().isClientSide() || baseDamage <= 0.0f) {
            return 0;
        }
        int hit = 0;
        for (LivingEntity victim : gather(origin, radius, maxTargets, author)) {
            float scaled = baseDamage * falloff(origin, victim, radius);
            float finalDamage = ReactionRules.calculateDamage(victim, elementId, scaled);
            if (finalDamage > 0.0f && author instanceof net.minecraft.server.level.ServerPlayer sp) {
                double masteryBonus = com.ember.duality.mastery.CodexMasteryBlessings.reactionDamageBonus(sp)
                        + com.ember.duality.skilltree.SkillTreeStatEngine.getReactionDamageBonus(sp);
                if (masteryBonus > 0.0) {
                    finalDamage *= (float) (1.0 + masteryBonus);
                }
            }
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
        return touch(origin, radius, maxTargets, onTouch, null);
    }

    /**
     * {@link #touch(Entity, double, int, Consumer)} with the reaction's author excluded from the crowd.
     */
    public static int touch(Entity origin, double radius, int maxTargets,
                            Consumer<LivingEntity> onTouch, @Nullable Entity author) {
        if (origin == null || origin.level().isClientSide() || onTouch == null) {
            return 0;
        }
        List<LivingEntity> victims = gather(origin, radius, maxTargets, author);
        for (LivingEntity victim : victims) {
            onTouch.accept(victim);
        }
        return victims.size();
    }

    /**
     * Pushes (or, with {@code pullInward}, drags) the nearest bodies around {@code origin} along the
     * line through the origin, and returns how many it moved.
     *
     * <p>Companion to {@link #touch}: a gale that shoves a crowd and a maw that gathers one are
     * touches with a direction, not hits - nothing is damaged, so no resistance profile governs
     * whether the shove lands. What still bounds it is vanilla itself: {@code knockback} consults
     * knockback resistance, which is the guard that matters here (the Warden's 1.0 means a gale
     * cannot move it at all), plus the same nearest-first cap every touch carries.
     *
     * <p>A victim standing exactly on the origin is pushed along a fixed axis rather than divided
     * by a zero-length direction; a radial push has no opinion where to send it, but NaN-ing the
     * velocity is not an opinion either.
     */
    public static int knockbackRadially(Entity origin, double radius, int maxTargets,
                                        double strength, boolean pullInward) {
        return knockbackRadially(origin, radius, maxTargets, strength, pullInward, null, null);
    }

    /**
     * {@link #knockbackRadially(Entity, double, int, double, boolean)} with a callback that runs for
     * each body the gale actually moved. Umbral Maw drags its victims in and blinds them in the same
     * motion; the pair belongs together here because here is the one place allowed to enumerate the
     * crowd.
     */
    public static int knockbackRadially(Entity origin, double radius, int maxTargets,
                                        double strength, boolean pullInward,
                                        Consumer<LivingEntity> onMoved) {
        return knockbackRadially(origin, radius, maxTargets, strength, pullInward, onMoved, null);
    }

    /**
     * The author-aware terminal of the knockback chain — a gale must not shove the very player who
     * summoned it any more than a splash may burn them.
     */
    public static int knockbackRadially(Entity origin, double radius, int maxTargets,
                                        double strength, boolean pullInward,
                                        Consumer<LivingEntity> onMoved, @Nullable Entity author) {
        return touch(origin, radius, maxTargets, victim -> {
            double dx = origin.getX() - victim.getX();
            double dz = origin.getZ() - victim.getZ();
            double length = Math.sqrt(dx * dx + dz * dz);
            if (length < 1.0e-4) {
                dx = 1.0;
                dz = 0.0;
                length = 1.0;
            }
            // Vanilla LivingEntity.knockback(strength, ratioX, ratioZ) pushes opposite to (ratioX, ratioZ).
            // With dx = origin - victim, +dx pushes outward (away from origin) and -dx pulls inward.
            double dirX = pullInward ? -dx / length : dx / length;
            double dirZ = pullInward ? -dz / length : dz / length;
            victim.knockback(strength, dirX, dirZ);
            if (onMoved != null) {
                onMoved.accept(victim);
            }
        }, author);
    }

    /**
     * Checks whether spawning another reaction hazard entity of {@code hazardClass} around {@code origin}
     * stays within both local and broader area caps, keeping all reaction entity scans in this helper.
     */
    public static boolean hasRoomForHazard(@Nullable Entity origin,
                                           Class<? extends Entity> hazardClass,
                                           double localRadius, int maxLocal,
                                           double areaRadius, int maxArea) {
        if (origin == null || origin.level().isClientSide() || hazardClass == null) {
            return false;
        }
        if (localRadius > 0.0 && maxLocal > 0) {
            AABB localBox = origin.getBoundingBox().inflate(localRadius);
            if (origin.level().getEntitiesOfClass(hazardClass, localBox).size() >= maxLocal) {
                return false;
            }
        }
        if (areaRadius > 0.0 && maxArea > 0) {
            AABB areaBox = origin.getBoundingBox().inflate(areaRadius);
            if (origin.level().getEntitiesOfClass(hazardClass, areaBox).size() >= maxArea) {
                return false;
            }
        }
        return true;
    }

    /**
     * Cadence floor shared with the periodic reaction states, re-exported so a caller reasoning about
     * splash pacing does not have to reach into {@link ReactionStateManager} for the number.
     */
    public static int cadenceFloorTicks() {
        return ReactionStateManager.MIN_PERIODIC_INTERVAL_TICKS;
    }
}
