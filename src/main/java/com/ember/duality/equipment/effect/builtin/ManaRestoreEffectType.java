package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import com.ember.duality.element.skill.controller.PlayerSkillState;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Returns mana to the wearer.
 *
 * <p>The resource verb, and the only equipment effect that touches the casting economy. Everything
 * else in the vocabulary makes a spell hit harder; this makes the next spell possible. That is a
 * different kind of power, and it is the one a caster actually feels: the pool is fixed, the
 * regeneration is fixed, and the gap between two heavy skills is the real constraint on how a fight
 * plays. An item that shortens that gap changes the rhythm rather than the numbers.
 *
 * <p>Bound to whichever trigger the content author chooses — a kill, a hit, a cast — because "when
 * do you get mana back" is the interesting design question and the engine should not answer it.
 *
 * <p>Reads the authoritative pool through {@link PlayerSkillController#getState}: the same object the
 * cast path debits, never a parallel figure. Syncs afterwards, or the HUD would keep showing the
 * pre-restore value until the next state packet happened to be sent.
 *
 * <p>Returns false when the pool is already full, so a declared cooldown is not burned on a restore
 * that gave nothing.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code amount} — flat mana restored (default 0)</li>
 *   <li>{@code fraction} — additional mana as a fraction of the maximum (default 0)</li>
 *   <li>{@code particle}, {@code sound} — feedback tokens, see {@link EffectFeedback}</li>
 * </ul>
 */
public final class ManaRestoreEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "restore_mana");
    public static final ManaRestoreEffectType INSTANCE = new ManaRestoreEffectType();

    private ManaRestoreEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        ServerPlayer wearer = context.wearer();
        PlayerSkillState state = PlayerSkillController.getState(wearer);
        double current = state.getCurrentMana();
        double max = state.getMaxMana();
        if (current >= max) {
            return false;
        }
        double restore = params.getDouble("amount", 0.0) + params.getDouble("fraction", 0.0) * max;
        if (restore <= 0.0) {
            return false;
        }
        state.setCurrentMana(current + restore);
        PlayerSkillController.syncToClient(wearer);

        EffectFeedback.burst(context.level(), wearer.position().add(0.0, wearer.getBbHeight() * 0.6, 0.0),
                EffectFeedback.particle(params.getString("particle", "enchant")), 8, 0.35);
        EffectFeedback.play(context.level(), wearer.position(),
                EffectFeedback.sound(params.getString("sound", "chime")), 0.35f, 1.6f);
        return true;
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        EffectParams params = effect.params();
        double flat = params.getDouble("amount", 0.0);
        double fraction = params.getDouble("fraction", 0.0);
        if (flat <= 0.0 && fraction <= 0.0) {
            return List.of();
        }
        StringBuilder text = new StringBuilder("Restores ");
        if (flat > 0.0) {
            text.append(EffectDescriptions.amount(flat));
        }
        if (fraction > 0.0) {
            text.append(flat > 0.0 ? " + " : "")
                    .append(EffectDescriptions.percent(fraction).substring(1))
                    .append(" of max");
        }
        text.append(" Mana ").append(EffectDescriptions.triggerPhrase(effect.trigger()));
        return List.of(EffectDescriptions.benefit(text.toString()));
    }
}
