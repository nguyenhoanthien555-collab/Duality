package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentCondition;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;

/**
 * Passes on the health of the other party, above or below a threshold fraction.
 *
 * <p>The outward-facing counterpart to {@link HealthBelowCondition}, which reads the wearer. Pointing
 * the same question at the target is what turns the existing damage verbs into conditional ones
 * without adding another effect type: {@code bonus_damage} gated below a threshold is an execute,
 * gated above one it is an opener that rewards striking first.
 *
 * <p>Unlike the wearer-facing gate this one describes itself. "When the target is nearly dead" is
 * information the player needs in order to use the item, not internal plumbing — a bonus they cannot
 * predict is a bonus they cannot play around.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code fraction} — threshold as a fraction of the target's max health (default 0.35)</li>
 *   <li>{@code above} — pass above the threshold instead of below it (default false)</li>
 * </ul>
 */
public final class TargetHealthCondition implements EquipmentCondition {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "target_health");
    public static final TargetHealthCondition INSTANCE = new TargetHealthCondition();

    private TargetHealthCondition() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean test(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        LivingEntity target = context.target();
        if (target == null) {
            // No target means the question is unanswerable, and an unanswerable gate must not open:
            // a query trigger carries no target, and passing there would apply the bonus universally.
            return false;
        }
        float max = target.getMaxHealth();
        if (max <= 0.0f) {
            return false;
        }
        double threshold = max * params.getDouble("fraction", 0.35);
        return params.getBoolean("above", false)
                ? target.getHealth() > threshold
                : target.getHealth() < threshold;
    }

    @Nonnull
    @Override
    public String describe(@Nonnull EffectParams params) {
        String bound = EffectDescriptions.percent(params.getDouble("fraction", 0.35)).substring(1);
        return params.getBoolean("above", false)
                ? "vs targets above " + bound + " health"
                : "vs targets below " + bound + " health";
    }
}
