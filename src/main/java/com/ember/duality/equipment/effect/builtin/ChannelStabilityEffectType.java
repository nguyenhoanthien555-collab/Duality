package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Grants anti-interrupt protection while channeling weapon skills (Equinox Staff–Scythe unlimited mana charge).
 * Params: {@code value} — {@code >= 1.0} grants full interrupt immunity.
 */
public final class ChannelStabilityEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "channel_stability");
    public static final ChannelStabilityEffectType INSTANCE = new ChannelStabilityEffectType();

    private ChannelStabilityEffectType() {}

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public double contributeMultiplier(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        return context.trigger() == EquipmentTrigger.PASSIVE ? params.getDouble("value", 1.0) : 0.0;
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        return List.of(EffectDescriptions.benefit("Anti-Interrupt while Channeling"));
    }
}
