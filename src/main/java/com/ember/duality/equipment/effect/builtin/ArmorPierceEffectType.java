package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.equipment.effect.DamageInteraction;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Deals a fraction of the triggering attack as armor-piercing magic damage, using
 * {@link DualityDamageTypes#through} so vanilla i-frames never swallow the pierce hit.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code fraction} — share of hit damage dealt as armor pierce (default 0.10)</li>
 *   <li>{@code cap} — maximum bonus pierce damage per hit (default 6.0)</li>
 * </ul>
 */
public final class ArmorPierceEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "armor_pierce");
    public static final ArmorPierceEffectType INSTANCE = new ArmorPierceEffectType();

    private static final Set<UUID> PIERCING = ConcurrentHashMap.newKeySet();

    private ArmorPierceEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        LivingEntity target = context.target();
        DamageInteraction damage = context.damage();
        if (target == null || !target.isAlive() || damage == null || damage.amount() <= 0.0f) {
            return false;
        }
        UUID wearerId = context.wearer().getUUID();
        if (!PIERCING.add(wearerId)) {
            return false;
        }
        try {
            double fraction = Math.max(0.0, Math.min(0.5, params.getDouble("fraction", 0.10)));
            float cap = params.getFloat("cap", 6.0f);
            float pierce = Math.min(cap, (float) (damage.amount() * fraction));
            if (pierce < 0.25f) {
                return false;
            }
            DualityDamageTypes.through(target,
                    context.wearer().damageSources().indirectMagic(context.wearer(), context.wearer()),
                    pierce);
            EffectFeedback.subtlePip(context.level(), target, "crit", "default",
                    "pierce:" + context.sourceItemId(), 15);
            return true;
        } finally {
            PIERCING.remove(wearerId);
        }
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        double fraction = effect.params().getDouble("fraction", 0.10);
        if (fraction <= 0.0) {
            return List.of();
        }
        return List.of(EffectDescriptions.benefit(
                EffectDescriptions.percent(fraction) + " Armor Pierce on hit"));
    }
}
