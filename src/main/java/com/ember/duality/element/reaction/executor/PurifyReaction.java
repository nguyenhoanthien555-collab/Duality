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

import java.util.List;

/**
 * Built-in executor for Purify reaction (Light + Fire) — Team-Aware Cleanse & Anti-Dark Purge.
 * Allies / players have one negative debuff cleansed with 0.0 damage.
 * Dark/Undead hostiles take 1.0 Light damage + Weakness I (35t) + Glowing (35t); other hostiles
 * take 0.5 Light damage. Both Light and Fire are consumed.
 */
public final class PurifyReaction implements ReactionExecutor {

    public static final PurifyReaction INSTANCE = new PurifyReaction();

    public static final float DARK_HOSTILE_DAMAGE = 1.0f;
    public static final float HOSTILE_DAMAGE = 0.5f;
    private static final int MARK_TICKS = 35;
    private static final int SHRED_TICKS = 35;

    private static List<MobEffect> cleansePriority() {
        return List.of(
                MobEffects.WITHER,
                MobEffects.POISON,
                MobEffects.WEAKNESS,
                MobEffects.BLINDNESS,
                MobEffects.MOVEMENT_SLOWDOWN
        );
    }

    private PurifyReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("purify", true);

        boolean isAlly = false;
        float dmg = DARK_HOSTILE_DAMAGE;

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());
            isAlly = ReactionSupportTargeting.isSupportAlly(author, target);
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
                    dmg = DARK_HOSTILE_DAMAGE;
                } else {
                    dmg = HOSTILE_DAMAGE;
                }
            }
        }

        List<ReactionEffect> effects = isAlly
                ? List.of(ReactionEffects.metadata("purify", true))
                : List.of(
                        ReactionEffects.damage(ElementIds.LIGHT, dmg),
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
