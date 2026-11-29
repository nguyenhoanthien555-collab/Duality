package com.ember.duality.element.reaction.executor;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Pollen Burst reaction (Nature + Wind).
 *
 * <p>The wind identity applied to Nature: the burst carries the Nature aura off the victim and onto
 * the foes standing beside it, seeding them for whatever the player fires next. Pure spread, no
 * rider - Rime Gale chills what it seeds, this one only seeds, because Nature's payoff is the
 * reactions the aura enables rather than anything the spread itself does.
 *
 * <p>Both Nature and Wind are consumed on the reaction's own victim.
 */
public final class PollenBurstReaction implements ReactionExecutor {

    public static final PollenBurstReaction INSTANCE = new PollenBurstReaction();

    static final ResourceLocation REACTION_ID = new ResourceLocation(Duality.MOD_ID, "pollen_burst");

    private static final double SPREAD_RADIUS = 5.0;
    private static final int SPREAD_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;
    private static final int SPREAD_DURATION_TICKS = 100;

    private PollenBurstReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("pollen_burst", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            ReactionSwirl.swirl(target, ElementIds.NATURE, REACTION_ID, SPREAD_RADIUS, SPREAD_TARGETS,
                    SPREAD_DURATION_TICKS, 1, null, author);
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("pollen_burst", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Nature
                true,  // consume Wind
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
