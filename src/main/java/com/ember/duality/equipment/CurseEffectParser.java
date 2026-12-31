package com.ember.duality.equipment;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import com.ember.duality.equipment.effect.builtin.ElementResistancePenaltyType;
import com.ember.duality.equipment.effect.builtin.HealingPenaltyEffectType;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns an authored curse string into the effects that enforce it.
 *
 * <p>Curses were previously display-only: eleven artifacts declared a drawback in their tooltip and
 * none of them did anything. Rather than hand-wire each one — which would create a second, silently
 * drifting definition of every curse — the declared text is parsed into typed effects here, once at
 * registration. The tooltip is therefore not merely honoured, it is the literal source of the
 * mechanic, so the two cannot disagree.
 *
 * <p>Recognised clause forms, comma-separated:
 * <ul>
 *   <li>{@code -10% Light Resistance} / {@code -5% Dark Res} — elemental resistance penalty. The
 *       scope word is an alignment, so "Light" covers every light-aligned element, not only
 *       {@code duality:light}.</li>
 *   <li>{@code -10% Healing received} — healing modifier.</li>
 * </ul>
 *
 * <p>A clause must lead with its percentage to be mechanical. Purely narrative curses such as
 * "Cannot retreat below 30% HP" therefore parse to nothing here and are implemented as typed effects
 * declared directly on their profile — the parser stays a convenience for the regular forms rather
 * than growing into a general-purpose language.
 *
 * <p>Every effect produced here is marked silent: the authored curse already renders as its own
 * {@code Curse:} line, so letting these describe themselves as well would print the drawback twice,
 * the second time styled as a benefit.
 */
public final class CurseEffectParser {

    /** Leading signed percentage, then the clause body that names what it applies to. */
    private static final Pattern CLAUSE = Pattern.compile("^\\s*([+-]?\\d+(?:\\.\\d+)?)\\s*%\\s*(.+?)\\s*$");

    private CurseEffectParser() {
    }

    /**
     * @param curse the authored curse text, possibly empty
     * @param owner id of the declaring item, used only for diagnostics
     * @return the effects enforcing that curse, empty when it declares nothing mechanical
     */
    @Nonnull
    public static List<EquipmentEffect> parse(@Nonnull String curse, @Nonnull ResourceLocation owner) {
        if (curse.isEmpty()) {
            return List.of();
        }
        List<EquipmentEffect> effects = new ArrayList<>(2);
        for (String clause : curse.split(",")) {
            Matcher matcher = CLAUSE.matcher(clause);
            if (!matcher.matches()) {
                // No leading percentage: a narrative curse, implemented by its own declared effect.
                continue;
            }
            double value = Double.parseDouble(matcher.group(1)) / 100.0;
            String body = matcher.group(2).toLowerCase(Locale.ROOT);

            if (body.contains("healing")) {
                effects.add(EquipmentEffect.builder(HealingPenaltyEffectType.ID)
                        .trigger(EquipmentTrigger.HEALING_RECEIVED)
                        .param("value", value)
                        .silent()
                        .build());
            } else if (body.contains("res")) {
                effects.add(EquipmentEffect.builder(ElementResistancePenaltyType.ID)
                        .trigger(EquipmentTrigger.ELEMENT_RESISTANCE)
                        .param("element", scopeOf(body))
                        .param("value", value)
                        .silent()
                        .build());
            } else if (body.contains("attack damage") || body.contains("movement speed")) {
                // Applied directly on the profile via silent AttributeEffectType.ID modifiers;
                // recognise cleanly here so startup emits zero spurious warnings.
                continue;
            } else {
                // A percentage was authored but names nothing the engine knows how to apply. Silence
                // here would present a drawback on the tooltip that never fires, which is the exact
                // class of bug this parser exists to remove.
                Duality.LOGGER.warn("CurseEffectParser: {} declares '{}' with no recognised effect kind",
                        owner, clause.trim());
            }
        }
        return List.copyOf(effects);
    }

    /**
     * The leading word of the clause body names the scope: {@code Light Resistance} is scoped to
     * light. Falls back to universal so an unscoped percentage still applies rather than vanishing.
     */
    @Nonnull
    private static String scopeOf(@Nonnull String body) {
        String head = body.split("\\s+")[0];
        return head.equals("res") || head.equals("resistance") ? "universal" : head;
    }
}
