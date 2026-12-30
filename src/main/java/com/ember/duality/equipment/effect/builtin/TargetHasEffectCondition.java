package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentCondition;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nonnull;

/**
 * Passes when the context target currently has a specified {@link MobEffect}
 * (and optionally when Frozen by Duality's elemental reaction system).
 *
 * <p>Params:
 * <ul>
 *   <li>{@code effect} — mob effect registry id, e.g. {@code minecraft:slowness}</li>
 *   <li>{@code include_frozen} — also pass when target is Frozen (default false)</li>
 *   <li>{@code label} — optional tooltip qualifier override</li>
 * </ul>
 */
public final class TargetHasEffectCondition implements EquipmentCondition {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "target_has_effect");
    public static final TargetHasEffectCondition INSTANCE = new TargetHasEffectCondition();

    private TargetHasEffectCondition() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean test(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        LivingEntity target = context.target();
        if (target == null || !target.isAlive()) {
            return false;
        }
        if (params.getBoolean("include_frozen", false) && ReactionStateManager.isFrozen(target)) {
            return true;
        }
        ResourceLocation effectId = params.getId("effect");
        if (effectId == null) {
            return false;
        }
        MobEffect mobEffect = ForgeRegistries.MOB_EFFECTS.getValue(effectId);
        return mobEffect != null && target.hasEffect(mobEffect);
    }

    @Nonnull
    @Override
    public String describe(@Nonnull EffectParams params) {
        String custom = params.getString("label", "");
        if (!custom.isEmpty()) {
            return custom;
        }
        ResourceLocation effectId = params.getId("effect");
        String name = effectId != null ? EffectDescriptions.title(effectId.getPath()) : "afflicted";
        return params.getBoolean("include_frozen", false)
                ? "vs " + name + " or Frozen targets"
                : "vs " + name + " targets";
    }
}
