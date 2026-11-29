package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementRegistry;
import com.ember.duality.equipment.effect.AttributeContribution;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.function.Consumer;

/**
 * Element-typed outgoing damage bonus.
 *
 * <p>This is the type that makes "+10% Darkness Damage" mean what its tooltip says. It contributes
 * to Element Skill damage whenever the skill's element matches the declared scope, resolving
 * alignment through {@link ElementRegistry#getAlignment}. Before this existed, damage bonuses were
 * pure {@code ATTACK_DAMAGE} modifiers and had no effect on spells at all.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code element} — scope token (required). A namespaced id such as {@code duality:fire}
 *       matches that element exactly. A bare token matches by alignment: {@code dark} /
 *       {@code darkness}, {@code light}, or {@code balanced} / {@code universal} for everything.</li>
 *   <li>{@code value} — bonus as a fraction, e.g. {@code 0.10} for +10% (default 0)</li>
 *   <li>{@code affects_melee} — whether the same bonus also applies as an {@code ATTACK_DAMAGE}
 *       MULTIPLY_BASE modifier. Defaults to true only for a universal scope; an element- or
 *       alignment-scoped bonus defaults to false. Authored content may still set it explicitly.</li>
 * </ul>
 *
 * <p>The scope-dependent default is what keeps the declared element meaningful. A flat default of
 * true made every scope grant melee damage unconditionally, so "+15% Darkness Damage" also raised
 * damage from a plain sword swing against every target regardless of element — five relic slots at
 * the highest authored values compounded to roughly +78% untyped melee. A bonus that names an
 * element now reaches only that element's skills, while {@code balanced}/{@code universal} keeps
 * applying to melee because it genuinely covers everything.
 */
public final class ElementDamageEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "element_damage");
    public static final ElementDamageEffectType INSTANCE = new ElementDamageEffectType();

    private ElementDamageEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public double contributeMultiplier(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        if (context.trigger() != EquipmentTrigger.SKILL_DAMAGE) {
            return 0.0;
        }
        if (!ElementScope.matches(params.getString("element", ""), context.elementId())) {
            return 0.0;
        }
        return params.getDouble("value", 0.0);
    }

    @Override
    public void collectAttributes(@Nonnull EffectParams params, @Nonnull Consumer<AttributeContribution> sink) {
        if (!affectsMelee(params)) {
            return;
        }
        double value = params.getDouble("value", 0.0);
        if (Math.abs(value) < 1.0e-6) {
            return;
        }
        sink.accept(new AttributeContribution(Attributes.ATTACK_DAMAGE, value,
                AttributeModifier.Operation.MULTIPLY_BASE,
                "eledmg_" + params.getString("element", "any")));
    }

    /**
     * Whether this bonus also raises untyped melee damage.
     *
     * <p>An {@code ATTACK_DAMAGE} modifier is unconditional: it applies to every swing, and a swing
     * carries no element for {@link ElementScope} to match against. Only a universal scope can honestly
     * claim it, so that is the default, and the two readers below share this one rule rather than each
     * re-deriving it — a tooltip that disagreed with the modifier would be the same defect displayed
     * instead of applied.
     */
    private static boolean affectsMelee(@Nonnull EffectParams params) {
        return params.getBoolean("affects_melee",
                ElementScope.isUniversal(params.getString("element", "")));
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
        String text = EffectDescriptions.percent(value) + " " + ElementScope.label(element) + " Damage";
        if (!affectsMelee(params)) {
            text = text + " (spells only)";
        }
        // A negative value is a real authored case — it is how a curse suppresses the wearer's own
        // power — so the line must be styled by sign rather than assumed to be an upside.
        return List.of(value < 0.0
                ? EffectDescriptions.drawback(text)
                : EffectDescriptions.benefit(text));
    }
}
