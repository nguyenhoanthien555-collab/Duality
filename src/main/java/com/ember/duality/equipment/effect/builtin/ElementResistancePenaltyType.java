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
 * Element-typed incoming damage penalty.
 *
 * <p>The symmetric counterpart to {@link ElementDamageEffectType}, this is the type that makes
 * "-10% Light Resistance" mean what its tooltip says. It contributes to resistance calculation
 * whenever the incoming element matches the declared scope, resolved through the same
 * {@link ElementScope} vocabulary so the two types cannot drift.
 *
 * <p>This exists so artifact curses have real mechanical weight rather than being decorative text.
 * The previous implementation applied resistance to NPC resistances via datapack overrides, but left
 * player resistances at zero with no way to apply a curse — and even for NPCs, a static override
 * cannot compose with other modifiers or scale with multiple equipped items.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code element} — scope token (required). A namespaced id such as {@code duality:fire}
 *       matches that element exactly. A bare token matches by alignment: {@code dark} /
 *       {@code darkness}, {@code light}, or {@code balanced} / {@code universal} for everything.</li>
 *   <li>{@code value} — penalty as a fraction, e.g. {@code -0.10} for -10% resistance (default 0).
 *       Applied as a multiplier: a player normally at 1.0 (no resistance) becomes 1.1 (10% more
 *       incoming damage), and an NPC with 0.75 resistance (25% reduction) becomes 0.825.</li>
 * </ul>
 *
 * <p>Applied as the fifth layer in {@code ResistanceManager.calculateMultiplier}, after generic,
 * reaction, resistance, and vulnerability — parallel to how {@code skillDamageBonus} layers onto
 * outgoing damage.
 */
public final class ElementResistancePenaltyType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "element_resistance_penalty");
    public static final ElementResistancePenaltyType INSTANCE = new ElementResistancePenaltyType();

    private ElementResistancePenaltyType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public double contributeMultiplier(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        if (context.trigger() != EquipmentTrigger.ELEMENT_RESISTANCE) {
            return 0.0;
        }
        if (!ElementScope.matches(params.getString("element", ""), context.elementId())) {
            return 0.0;
        }
        return params.getDouble("value", 0.0);
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        EffectParams params = effect.params();
        double value = params.getDouble("value", 0.0);
        if (Math.abs(value) < 1.0e-6) {
            return List.of();
        }
        String element = params.getString("element", "");
        String text = EffectDescriptions.percent(value) + " " + ElementScope.label(element) + " Resistance";
        // A positive value would be a benefit (rare, but architecturally supported); a negative
        // value is the common case — a curse that weakens the wearer's defenses.
        return List.of(value < 0.0
                ? EffectDescriptions.drawback(text)
                : EffectDescriptions.benefit(text));
    }
}
