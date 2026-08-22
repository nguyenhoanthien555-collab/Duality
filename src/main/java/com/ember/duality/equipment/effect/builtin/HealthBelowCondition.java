package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentCondition;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * Passes when the wearer's health is below a threshold fraction of their maximum.
 *
 * <p>Reusable vocabulary for "below 30% HP", "when critically wounded", "last stand" triggers, and
 * similar conditional mechanics. The check uses the wearer's current max health rather than a
 * fixed baseline, so it composes correctly with equipment that grants +Max Health.
 *
 * <p>Params: {@code fraction} — threshold as a fraction of max health (default 0.30 for 30%).
 */
public final class HealthBelowCondition implements EquipmentCondition {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "health_below");
    public static final HealthBelowCondition INSTANCE = new HealthBelowCondition();

    private HealthBelowCondition() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean test(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        double fraction = params.getDouble("fraction", 0.30);
        float current = context.wearer().getHealth();
        float max = context.wearer().getMaxHealth();
        return current < (max * fraction);
    }

    @Nonnull
    @Override
    public String describe(@Nonnull EffectParams params) {
        // Which half of the health bar an effect lives in is information the player needs in order to
        // build around it, so this gate names itself. Where the item's own narrative already covers the
        // condition — Warrior's Last Oath states it as a curse — the gated effect is marked silent and
        // this is never consulted.
        return "while below " + EffectDescriptions.percent(params.getDouble("fraction", 0.30)).substring(1)
                + " health";
    }
}
