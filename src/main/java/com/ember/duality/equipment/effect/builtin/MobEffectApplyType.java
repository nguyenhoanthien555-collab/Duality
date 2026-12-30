package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.EquipmentEffectEngine;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Applies a status effect to either the context target or the wearer.
 *
 * <p>One type covers every "slows enemies", "grants regeneration", "weakens attackers" behaviour,
 * for any vanilla or modded effect id.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code effect} — mob effect registry id (required)</li>
 *   <li>{@code duration} — ticks (default 60)</li>
 *   <li>{@code amplifier} — 0-based level (default 0)</li>
 *   <li>{@code self} — apply to the wearer instead of the target (default false)</li>
 *   <li>{@code visible} — show particles (default false, matching the pre-engine relic behaviour)</li>
 * </ul>
 */
public final class MobEffectApplyType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "mob_effect");
    public static final MobEffectApplyType INSTANCE = new MobEffectApplyType();
    public static final boolean DEFAULT_SHOW_ICON = true;

    private MobEffectApplyType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        ResourceLocation effectId = params.getId("effect");
        if (effectId == null) {
            Duality.LOGGER.warn("{}: missing 'effect' param on {}", ID, context.sourceItemId());
            return false;
        }
        MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(effectId);
        if (effect == null) {
            Duality.LOGGER.warn("{}: unknown mob effect {} on {}", ID, effectId, context.sourceItemId());
            return false;
        }
        boolean self = params.getBoolean("self", false);
        LivingEntity recipient = self ? context.wearer() : context.target();
        if (recipient == null || !recipient.isAlive()) {
            return false;
        }
        int duration = Math.max(1, params.getInt("duration", 60));
        if (!self && !effect.isBeneficial()) {
            double bonus = EquipmentEffectEngine.debuffDurationBonus(context.wearer());
            if (bonus > 0.0) {
                duration = Math.max(duration, (int) Math.round(duration * (1.0 + bonus)));
            }
        }
        boolean visible = params.getBoolean("visible", false);
        boolean showIcon = params.getBoolean("show_icon", DEFAULT_SHOW_ICON);
        recipient.addEffect(new MobEffectInstance(
                effect,
                duration,
                Math.max(0, params.getInt("amplifier", 0)),
                false,
                visible,
                showIcon));
        EffectFeedback.subtlePip(context.level(), recipient,
                params.getString("particle", self ? "enchant" : "smoke"),
                params.getString("sound", self ? "chime" : "default"),
                "mob:" + context.sourceItemId(), 25);
        return true;
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        EffectParams params = effect.params();
        ResourceLocation effectId = params.getId("effect");
        if (effectId == null) {
            return List.of();
        }
        MobEffect mobEffect = ForgeRegistries.MOB_EFFECTS.getValue(effectId);
        String name = mobEffect != null
                ? Component.translatable(mobEffect.getDescriptionId()).getString()
                : EffectDescriptions.title(effectId.getPath());
        int amplifier = Math.max(0, params.getInt("amplifier", 0));
        if (amplifier > 0) {
            name = name + " " + roman(amplifier + 1);
        }
        String duration = EffectDescriptions.seconds(Math.max(1, params.getInt("duration", 60)));
        String when = EffectDescriptions.triggerPhrase(effect.trigger());
        String text = params.getBoolean("self", false)
                ? "Grants " + name + " (" + duration + ") " + when
                : "Applies " + name + " (" + duration + ") " + when;
        return List.of(EffectDescriptions.benefit(text));
    }

    /** Levels shown in-game are 1-based Roman numerals; amplifiers never realistically exceed V. */
    private static String roman(int level) {
        return switch (level) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(level);
        };
    }
}
