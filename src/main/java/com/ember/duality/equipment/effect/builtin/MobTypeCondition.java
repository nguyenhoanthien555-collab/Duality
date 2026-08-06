package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentCondition;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Passes when the context target belongs to a given creature category.
 *
 * <p>Params: {@code type} — {@code undead}, {@code arthropod}, {@code illager}, {@code water} or
 * {@code undefined} (default {@code undead}). Fails when there is no target, so a category-gated
 * effect cannot fire on a trigger that has no other party.
 */
public final class MobTypeCondition implements EquipmentCondition {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "mob_type");
    public static final MobTypeCondition INSTANCE = new MobTypeCondition();

    private MobTypeCondition() {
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
            return false;
        }
        MobType required = parse(params.getString("type", "undead"));
        return required != null && target.getMobType() == required;
    }

    @Nonnull
    @Override
    public String describe(@Nonnull EffectParams params) {
        String raw = params.getString("type", "undead");
        if (parse(raw) == null) {
            return "";
        }
        return "vs " + switch (raw.toLowerCase(Locale.ROOT)) {
            case "arthropod" -> "Arthropods";
            case "illager" -> "Illagers";
            case "water" -> "Aquatic";
            case "undefined" -> "Unaligned";
            default -> "Undead";
        };
    }

    @Nullable
    private static MobType parse(@Nonnull String raw) {
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "undead" -> MobType.UNDEAD;
            case "arthropod" -> MobType.ARTHROPOD;
            case "illager" -> MobType.ILLAGER;
            case "water" -> MobType.WATER;
            case "undefined" -> MobType.UNDEFINED;
            default -> null;
        };
    }
}
