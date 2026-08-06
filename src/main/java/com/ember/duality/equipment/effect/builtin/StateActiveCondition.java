package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EffectStateStore;
import com.ember.duality.equipment.effect.EquipmentCondition;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * Passes when a named state marker is currently active on the wearer.
 *
 * <p>The read half of the state system. Pairing this with {@link MarkStateEffectType} on an earlier
 * trigger is how "taking damage reduces Light power" is expressed: a {@code DAMAGE_TAKEN} trigger
 * marks "recently_hit", and a {@code SKILL_DAMAGE} effect with this condition reads that marker to
 * weaken the damage.
 *
 * <p>Params: {@code key} — marker name (required). Namespaced automatically if bare, matching
 * {@link MarkStateEffectType}.
 */
public final class StateActiveCondition implements EquipmentCondition {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "state_active");
    public static final StateActiveCondition INSTANCE = new StateActiveCondition();

    private StateActiveCondition() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean test(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        String key = params.getString("key", "");
        if (key.isEmpty()) {
            return false;
        }
        return EffectStateStore.isActive(
                context.wearer().getUUID(),
                EffectStateStore.qualify(context.sourceItemId(), key),
                context.level().getGameTime());
    }

    @Nonnull
    @Override
    public String describe(@Nonnull EffectParams params) {
        // The condition is invisible plumbing: the marker name is engine vocabulary, not user-facing
        // prose. The tooltip derives from the effect being gated, not from the gate itself.
        return "";
    }
}
