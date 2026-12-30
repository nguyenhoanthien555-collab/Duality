package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.DamageInteraction;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

/**
 * Scales the damage exchange that is currently in flight.
 *
 * <p>Works for both directions: on an {@code ATTACK} trigger it scales damage the wearer deals, on
 * {@code DAMAGE_TAKEN} it scales damage the wearer receives — which is what lets a relic declare a
 * real drawback rather than only an upside.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code factor} — multiplier applied to the current amount (default 1.0)</li>
 *   <li>{@code flat} — flat amount added after the multiplier (default 0)</li>
 * </ul>
 */
public final class DamageScaleEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "damage_scale");
    public static final DamageScaleEffectType INSTANCE = new DamageScaleEffectType();

    private DamageScaleEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        DamageInteraction damage = context.damage();
        if (damage == null) {
            return false;
        }
        float factor = params.getFloat("factor", 1.0f);
        float flat = params.getFloat("flat", 0.0f);
        if (Math.abs(factor - 1.0f) < 1.0e-5f && Math.abs(flat) < 1.0e-5f) {
            return false;
        }
        damage.multiply(factor);
        damage.add(flat);
        boolean incoming = damage.isIncoming();
        net.minecraft.world.entity.Entity at = incoming || context.target() == null
                ? context.wearer()
                : context.target();
        boolean harmful = incoming ? (factor > 1.0f || flat > 0.0f) : (factor < 1.0f || flat < 0.0f);
        String particle = params.getString("particle", incoming ? (harmful ? "smoke" : "light") : "crit");
        String sound = params.getString("sound", incoming && !harmful ? "shield" : "default");
        EffectFeedback.subtlePip(context.level(), at, particle, sound,
                "scale:" + context.sourceItemId(), 25);
        return true;
    }

    /**
     * The same params mean opposite things by direction: scaling damage the wearer deals is an
     * upside, scaling damage the wearer takes is a drawback. Reading the trigger is what keeps the
     * tooltip honest.
     */
    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        EffectParams params = effect.params();
        float factor = params.getFloat("factor", 1.0f);
        float flat = params.getFloat("flat", 0.0f);
        boolean incoming = effect.trigger() == EquipmentTrigger.DAMAGE_TAKEN;

        List<Component> lines = new ArrayList<>(2);
        if (Math.abs(factor - 1.0f) >= 1.0e-5f) {
            String magnitude = EffectDescriptions.percent(factor - 1.0f);
            String text = incoming
                    ? magnitude + " damage taken"
                    : magnitude + " damage dealt";
            boolean harmful = incoming == (factor > 1.0f);
            lines.add(harmful ? EffectDescriptions.drawback(text) : EffectDescriptions.benefit(text));
        }
        if (Math.abs(flat) >= 1.0e-5f) {
            String text = EffectDescriptions.flat(flat) + (incoming ? " damage taken" : " damage dealt");
            boolean harmful = incoming == (flat > 0.0f);
            lines.add(harmful ? EffectDescriptions.drawback(text) : EffectDescriptions.benefit(text));
        }
        return lines;
    }
}
