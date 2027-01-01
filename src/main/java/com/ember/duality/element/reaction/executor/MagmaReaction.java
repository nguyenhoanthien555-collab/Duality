package com.ember.duality.element.reaction.executor;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import com.ember.duality.element.reaction.entity.MagmaPuddle;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Magma reaction (Earth + Fire).
 * Emits 1.5 base direct Fire reaction damage and pours one Magma Puddle at the target's feet
 * (2.5s / 50t, 3 x 0.5 = 1.5 total hazard damage, 3.0 combined). Both Earth and Fire are consumed.
 */
public final class MagmaReaction implements ReactionExecutor {

    public static final MagmaReaction INSTANCE = new MagmaReaction();

    public static final double LOCAL_PUDDLE_RADIUS = 3.0;
    public static final int MAX_LOCAL_PUDDLES = 2;
    public static final double AREA_PUDDLE_RADIUS = 24.0;
    public static final int MAX_AREA_PUDDLES = 12;

    private MagmaReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("magma", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            if (ReactionSplash.hasRoomForHazard(target, MagmaPuddle.class,
                    LOCAL_PUDDLE_RADIUS, MAX_LOCAL_PUDDLES, AREA_PUDDLE_RADIUS, MAX_AREA_PUDDLES)) {
                MagmaPuddle puddle = new MagmaPuddle(target.level());
                puddle.moveTo(target.getX(), target.getY(), target.getZ(), 0.0f, 0.0f);
                puddle.setAuthorId(context.source() == null ? null : context.source().entityId());
                target.level().addFreshEntity(puddle);

                Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=MAGMA_PUDDLE_SPAWN target={} pos={},{},{} lifetime={}",
                        target.getUUID(), puddle.getX(), puddle.getY(), puddle.getZ(), MagmaPuddle.LIFETIME_TICKS);
            }
        }

        List<ReactionEffect> effects = List.of(
                ReactionEffects.damage(ElementIds.FIRE, 1.5f),
                ReactionEffects.metadata("magma", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Earth
                true,  // consume Fire
                false, // cancel incoming
                true,  // state changed
                tag,
                effects
        );
    }
}
