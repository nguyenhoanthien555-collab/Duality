package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementManager;
import com.ember.duality.element.resistance.ReactionRules;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.function.Consumer;

/**
 * The one place a reaction is allowed to put an aura on somebody other than the entity it fired on.
 *
 * <p>{@link ReactionSplash} owns the same privilege for damage; this owns it for affliction. Wind's
 * designed identity (Design Bible §7: swirl, spread, amplify) is "copy the partner element to the
 * foes standing next to the victim", and without a shared helper that sentence gets hand-rolled once
 * per wind reaction — each copy with its own query, its own cap, its own drift. Aurora already arcs
 * Light this way through {@code splash}'s {@code onHit}; the swirl is that verb formalized for the
 * reactions whose whole point is the spread rather than the damage.
 *
 * <p>The discipline is {@link ReactionSplash}'s, borrowed deliberately:
 *
 * <ul>
 *   <li><b>One query</b> — gathering goes through {@link ReactionSplash#gather}, so the cap means
 *       "nearest bodies first", the origin's own victim is never a spread target, and the reaction
 *       tree keeps exactly one entity scan.</li>
 *   <li><b>Immunity</b> — {@link ReactionRules#canConsume} is consulted before the aura lands, so an
 *       entity immune to the swirling element is skipped outright rather than handed an aura its
 *       every subsequent reaction will be vetoed against.</li>
 *   <li><b>Attribution</b> — the spread aura's {@link AfflictionSource} is the swirl's own reaction
 *       id, not whoever applied the original element. A Rime Gale that puts Ice on a bystander says
 *       so, which is what keeps chain and debug traces honest.</li>
 *   <li><b>The author is immune to their own swirl</b> — the player who applied the triggering
 *       element is excluded (and so is anything allied to them) by the same {@code author} parameter
 *       every {@link ReactionSplash} verb threads. Excluding the author is not attributing to them:
 *       the spread aura still carries the swirl's reaction id.</li>
 * </ul>
 *
 * <p>Re-entrancy needs no new guard. A swirl runs inside the origin's processing frame, but it
 * applies to <em>other</em> entities — each victim's own {@code processReactions} runs under its own
 * UUID in {@code PROCESSING_ENTITIES}, so a spread affliction triggering that victim's reaction is
 * the feature, not a recursion. What bounds a swirl chain is what bounds every chain: the triggering
 * reaction consumed both of its elements, every reaction stamps a per-entity cooldown, and the
 * two-aura limit resets a third element rather than letting pairs pile up.
 */
public final class ReactionSwirl {

    private ReactionSwirl() {}

    /**
     * Spreads {@code elementId} from the reaction's victim to the nearest eligible foes around it,
     * and returns how many bodies actually took the aura.
     *
     * <p>{@code onAfflicted} runs only for a victim the swirl was allowed to afflict, so a caller
     * can hang a slow or a mark off the spread without repeating the immunity check. It runs after
     * the application, so it observes post-application aura state.
     *
     * @param origin        the entity the reaction fired on; never itself a spread target
     * @param elementId     the element being spread
     * @param reactionId    the swirl's own reaction id, used as the spread aura's source
     * @param radius        spread reach from the origin, handed to the shared gather
     * @param maxTargets    spread cap; the auditable band is 1 to {@link ReactionSplash#DEFAULT_MAX_TARGETS}
     * @param durationTicks aura duration on each newly afflicted body
     * @param intensity     aura intensity on each newly afflicted body
     */
    public static int swirl(LivingEntity origin,
                            ResourceLocation elementId,
                            ResourceLocation reactionId,
                            double radius,
                            int maxTargets,
                            int durationTicks,
                            int intensity,
                            Consumer<LivingEntity> onAfflicted) {
        return swirl(origin, elementId, reactionId, radius, maxTargets, durationTicks, intensity, onAfflicted, null);
    }

    /**
     * {@link #swirl(LivingEntity, ResourceLocation, ResourceLocation, double, int, int, int, Consumer)}
     * with the reaction's author excluded from the spread — the overload reaction executors go through.
     *
     * @param author the applier of the triggering element, resolved from the {@code ReactionContext};
     *               {@code null} means no exclusion (nothing to protect)
     */
    public static int swirl(LivingEntity origin,
                            ResourceLocation elementId,
                            ResourceLocation reactionId,
                            double radius,
                            int maxTargets,
                            int durationTicks,
                            int intensity,
                            Consumer<LivingEntity> onAfflicted,
                            @Nullable Entity author) {
        if (origin == null || origin.level().isClientSide() || elementId == null || reactionId == null) {
            return 0;
        }
        AfflictionSource source = AfflictionSource.reaction(reactionId);
        int afflicted = 0;
        for (LivingEntity victim : ReactionSplash.gather(origin, radius, maxTargets, author)) {
            if (victim.isSpectator() || !ReactionRules.canConsume(victim, elementId)) {
                continue;
            }
            if (ElementManager.applyElement(victim, elementId, durationTicks, intensity, source)) {
                if (onAfflicted != null) {
                    onAfflicted.accept(victim);
                }
                afflicted++;
            }
        }
        return afflicted;
    }
}
