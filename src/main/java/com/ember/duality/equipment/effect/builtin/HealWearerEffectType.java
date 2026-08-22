package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Heals the wearer by a flat amount.
 *
 * <p>Params: {@code amount} — half-hearts restored (default 1.5). Does nothing at full health so a
 * declared cooldown is not consumed by a wasted proc.
 */
public final class HealWearerEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "heal_wearer");
    public static final HealWearerEffectType INSTANCE = new HealWearerEffectType();

    private HealWearerEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        float amount = params.getFloat("amount", 1.5f);
        if (amount <= 0.0f) {
            return false;
        }
        var wearer = context.wearer();
        if (wearer.getHealth() >= wearer.getMaxHealth()) {
            return false;
        }
        wearer.heal(amount);
        return true;
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        float amount = effect.params().getFloat("amount", 1.5f);
        if (amount <= 0.0f) {
            return List.of();
        }
        return List.of(EffectDescriptions.benefit(
                "Restores " + EffectDescriptions.amount(amount) + " health "
                        + EffectDescriptions.triggerPhrase(effect.trigger())));
    }
}
