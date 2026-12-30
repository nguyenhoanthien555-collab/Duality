package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.curios.CuriosSetup;
import com.ember.duality.element.skill.ElementSkillCooldownManager;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import com.ember.duality.item.ElementCharmItem;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Shortens remaining active cooldowns on the wearer's equipped Element Charm / Sigil / Ritual slots.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code fraction} — percentage of remaining cooldown shaved off (e.g. {@code 0.10} for -10%)</li>
 *   <li>{@code particle}, {@code sound} — optional feedback tokens</li>
 * </ul>
 */
public final class CooldownReductionEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "reduce_cooldown");
    public static final CooldownReductionEffectType INSTANCE = new CooldownReductionEffectType();

    private CooldownReductionEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        double fraction = Math.max(0.0, Math.min(0.5, params.getDouble("fraction", 0.08)));
        if (fraction <= 0.0) {
            return false;
        }
        ServerPlayer wearer = context.wearer();
        boolean shortened = false;
        for (int slot = 0; slot < CuriosSetup.ELEMENT_CHARM_SLOT_COUNT; slot++) {
            ItemStack stack = CuriosSetup.getCharmInSlot(wearer, slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof ElementCharmItem charm)) {
                continue;
            }
            ResourceLocation skillId = charm.getSkillId();
            if (skillId == null) {
                continue;
            }
            int remaining = ElementSkillCooldownManager.getRemainingTicks(wearer, skillId);
            if (remaining > 2) {
                int next = Math.max(1, (int) Math.round(remaining * (1.0 - fraction)));
                if (next < remaining) {
                    ElementSkillCooldownManager.setCooldown(wearer, skillId, next);
                    shortened = true;
                }
            }
        }
        if (shortened) {
            EffectFeedback.subtlePip(context.level(), wearer,
                    params.getString("particle", "enchant"),
                    params.getString("sound", "chime"),
                    "cdr:" + context.sourceItemId(), 20);
        }
        return shortened;
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        double fraction = effect.params().getDouble("fraction", 0.08);
        if (fraction <= 0.0) {
            return List.of();
        }
        return List.of(EffectDescriptions.benefit(
                "-" + EffectDescriptions.percent(fraction).substring(1) + " Skill Cooldown "
                        + EffectDescriptions.triggerPhrase(effect.trigger())));
    }
}
