package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Locale;

/**
 * Deals a separate, flat instance of damage to the context target.
 *
 * <p>Distinct from {@link DamageScaleEffectType}: this is a second hit with its own damage type
 * (used for proc effects like a chained lightning strike), not a modification of the hit in flight.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code amount} — damage dealt (default 4)</li>
 *   <li>{@code source} — {@code lightning}, {@code magic} or {@code generic} (default {@code magic})</li>
 * </ul>
 */
public final class BonusDamageEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "bonus_damage");
    public static final BonusDamageEffectType INSTANCE = new BonusDamageEffectType();

    private BonusDamageEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        LivingEntity target = context.target();
        if (target == null || !target.isAlive()) {
            return false;
        }
        float amount = params.getFloat("amount", 4.0f);
        if (amount <= 0.0f) {
            return false;
        }
        DamageSources sources = context.wearer().damageSources();
        DamageSource source = switch (params.getString("source", "magic").toLowerCase(Locale.ROOT)) {
            case "lightning" -> sources.lightningBolt();
            case "generic" -> sources.generic();
            default -> sources.magic();
        };
        target.hurt(source, amount);
        ResourceLocation element = params.getId("element");
        if (element != null) {
            ElementAPI.addElement(target, element, params.getInt("element_duration", 60),
                    params.getInt("element_intensity", 1),
                    AfflictionSource.itemEffect(context.wearer().getUUID(), context.sourceItemId()));
        }
        String sourceToken = params.getString("source", "magic").toLowerCase(Locale.ROOT);
        String particle = params.getString("particle", switch (sourceToken) {
            case "lightning" -> "spark";
            case "generic" -> "crit";
            default -> "light";
        });
        String sound = params.getString("sound", "lightning".equals(sourceToken) ? "thunder" : "chime");
        EffectFeedback.subtlePip(context.level(), target, particle, sound,
                "bonus:" + context.sourceItemId(), 20);
        return true;
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        float amount = effect.params().getFloat("amount", 4.0f);
        if (amount <= 0.0f) {
            return List.of();
        }
        String flavour = switch (effect.params().getString("source", "magic").toLowerCase(Locale.ROOT)) {
            case "lightning" -> " lightning damage";
            case "generic" -> " bonus damage";
            default -> " magic damage";
        };
        return List.of(EffectDescriptions.benefit(
                "Deals " + EffectDescriptions.amount(amount) + flavour + " on hit"));
    }
}
