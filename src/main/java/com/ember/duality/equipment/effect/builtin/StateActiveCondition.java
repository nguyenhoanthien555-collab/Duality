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
 * <p>Params:
 * <ul>
 *   <li>{@code key} — marker name (required). Namespaced automatically if bare, matching
 *       {@link MarkStateEffectType}.</li>
 *   <li>{@code label} — optional player-facing wording for the window this gate opens, such as
 *       {@code after casting}. Absent means the gate stays silent on tooltips.</li>
 * </ul>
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
        // The marker name is engine vocabulary, not prose — "light_suppressed" cannot be turned into a
        // sentence generically, so the wording has to be authored. Where it is not, the gate stays
        // silent exactly as before: an item whose own narrative covers the condition (Saint's Broken
        // Halo says so in its curse line) would otherwise print the same mechanic twice.
        return params.getString("label", "");
    }
}
