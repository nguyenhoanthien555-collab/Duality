package com.ember.duality.element.reaction.executor;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Built-in executor for Purify reaction (Light + Fire).
 * Emits 3.5 base direct reaction damage, applied as resistance-scaled magic damage.
 * On allies or players, cleanses one negative vanilla debuff (Wither, Poison, Weakness, or Blindness).
 * Against dark-aligned or undead enemies (or targets afflicted by Darkness, Blight, Abyssal Decay,
 * or Hoarfrost Curse), applies a brief Glowing mark and Weakness shred. Both Light and Fire are consumed.
 */
public final class PurifyReaction implements ReactionExecutor {

    public static final PurifyReaction INSTANCE = new PurifyReaction();

    private static final int MARK_TICKS = 60;
    private static final int SHRED_TICKS = 40;

    private static List<MobEffect> cleansePriority() {
        return List.of(
                MobEffects.WITHER,
                MobEffects.POISON,
                MobEffects.WEAKNESS,
                MobEffects.BLINDNESS
        );
    }

    private PurifyReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("purify", true);

        float dmg = 3.5f;

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            boolean isAlly = target instanceof Player
                    || (author != null && target.isAlliedTo(author))
                    || target.getType().getCategory().isFriendly();
            if (isAlly) {
                for (MobEffect debuff : cleansePriority()) {
                    if (target.removeEffect(debuff)) {
                        tag.putBoolean("cleansed_debuff", true);
                        break;
                    }
                }
            } else {
                boolean darkAligned = target.getMobType() == MobType.UNDEAD
                        || context.storage().hasAffliction(ElementIds.DARKNESS)
                        || ReactionStateManager.isAbyssalDecay(target)
                        || ReactionStateManager.isBlight(target)
                        || ReactionStateManager.isHoarfrostCursed(target);
                if (darkAligned) {
                    target.addEffect(new MobEffectInstance(MobEffects.GLOWING, MARK_TICKS, 0));
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, SHRED_TICKS, 0));
                    tag.putBoolean("purged_dark", true);
                }
            }
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(dmg),
                ReactionEffects.metadata("purify", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Light
                true,  // consume Fire
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
