package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EffectStateStore;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * Records a timed state marker on the wearer.
 *
 * <p>The write half of the state system: this type does nothing observable by itself, it only notes
 * that something happened. Pairing it with {@link StateActiveCondition} on a later trigger is what
 * expresses "after being hit, X is weakened" without either side needing bespoke engine code.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code key} — marker name (required). Namespaced automatically if bare.</li>
 *   <li>{@code duration} — ticks the marker stays active (default 100, i.e. 5 seconds)</li>
 * </ul>
 */
public final class MarkStateEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "mark_state");
    public static final MarkStateEffectType INSTANCE = new MarkStateEffectType();

    private MarkStateEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        String key = params.getString("key", "");
        if (key.isEmpty()) {
            Duality.LOGGER.warn("{}: missing 'key' param on {}", ID, context.sourceItemId());
            return false;
        }
        int duration = params.getInt("duration", 100);
        if (duration <= 0) {
            return false;
        }
        EffectStateStore.mark(
                context.wearer().getUUID(),
                EffectStateStore.qualify(context.sourceItemId(), key),
                context.level().getGameTime(),
                duration);
        return true;
    }

    // Deliberately not self-describing: the marker is invisible plumbing. The effect it gates
    // describes the consequence, so describing the write as well would print the drawback twice.
}
