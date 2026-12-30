package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Sets the context target on fire.
 *
 * <p>Params: {@code seconds} — burn duration in seconds (default 4). Existing longer burns are
 * never shortened, so repeated procs refresh rather than truncate.
 */
public final class IgniteEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "ignite");
    public static final IgniteEffectType INSTANCE = new IgniteEffectType();

    private IgniteEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        LivingEntity target = context.target();
        if (target == null || !target.isAlive() || target.fireImmune()) {
            return false;
        }
        int seconds = Math.max(1, params.getInt("seconds", 4));
        if (target.getRemainingFireTicks() < seconds * 20) {
            target.setSecondsOnFire(seconds);
        }
        EffectFeedback.subtlePip(context.level(), target,
                params.getString("particle", "flame"),
                params.getString("sound", "default"),
                "ignite:" + context.sourceItemId(), 25);
        return true;
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        int seconds = Math.max(1, effect.params().getInt("seconds", 4));
        return List.of(EffectDescriptions.benefit("Ignites enemies for " + seconds + "s on hit"));
    }
}
