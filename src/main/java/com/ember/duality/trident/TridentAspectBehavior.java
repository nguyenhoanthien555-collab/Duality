package com.ember.duality.trident;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The server-side gameplay surface of one implemented Aspect.
 *
 * <p>The callers — the item's melee hook and the strike entity's impact — own every decision about
 * <em>whether</em> something happens; a behaviour only decides <em>what</em> the Aspect does when it
 * does happen. Every Aspect handles a validated hit. Timed target state is optional because only
 * behaviours that actually own such state should participate in the per-second sweep.
 */
public interface TridentAspectBehavior {

    /**
     * The persistent-data key for this Aspect's optional timed target state, or {@code null} when
     * the behaviour is hit-only.
     */
    @Nullable
    default String soakKey() {
        return null;
    }

    /**
     * The trident drew blood: a melee hit with the held weapon, or a thrown trident's impact.
     *
     * <p>Called once per validated hit, server-side, after the damage itself succeeded.
     */
    void onHit(ServerPlayer owner, LivingEntity target);

    /**
     * Awakened-aware hit entry point (v3.2.0). Implementations may scale procs when Tier 2 Awakened;
     * defaults cleanly to {@link #onHit(ServerPlayer, LivingEntity)} for backward compatibility.
     */
    default void onHit(ServerPlayer owner, LivingEntity target, boolean awakened) {
        onHit(owner, target);
    }

    /**
     * One second has passed for a target carrying this Aspect's optional timed state.
     *
     * <p>Hit-only behaviours keep the no-op default and return {@code null} from {@link #soakKey()}.
     */
    default void onSoakSecond(ServerLevel level, LivingEntity target, long now) {}
}
