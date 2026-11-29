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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Rime Gale reaction (Ice + Wind).
 *
 * <p>The wind identity applied to Ice: a freezing gust that carries the Ice aura off the victim and
 * onto the foes standing beside it, leaving each of them briefly chilled. The spread runs through
 * {@link ReactionSwirl}, so it inherits the shared cap, the immunity gate and the attribution of the
 * new aura to this reaction rather than to whoever applied the original Ice.
 *
 * <p>Both Ice and Wind are consumed on the reaction's own victim.
 */
public final class RimeGaleReaction implements ReactionExecutor {

    public static final RimeGaleReaction INSTANCE = new RimeGaleReaction();

    static final ResourceLocation REACTION_ID = new ResourceLocation(Duality.MOD_ID, "rime_gale");

    private static final double SPREAD_RADIUS = 5.0;
    private static final int SPREAD_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;
    private static final int SPREAD_DURATION_TICKS = 100;
    private static final int CHILL_TICKS = 40;

    private RimeGaleReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("rime_gale", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            ReactionSwirl.swirl(target, ElementIds.ICE, REACTION_ID, SPREAD_RADIUS, SPREAD_TARGETS,
                    SPREAD_DURATION_TICKS, 1,
                    victim -> victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CHILL_TICKS, 0)),
                    author);

            // The victim stays in its own gale: the chill lands on it directly rather than by spread.
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CHILL_TICKS, 0));
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("rime_gale", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Ice
                true,  // consume Wind
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
