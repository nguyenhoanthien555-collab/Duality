package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.element.ElementRegistry;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * The shared vocabulary for "which elements does this effect apply to".
 *
 * <p>Both the outgoing damage bonus and the incoming resistance penalty answer the same question —
 * does an authored scope token cover the element currently being resolved — so they answer it with
 * the same code. This was previously a private matcher inside a single effect type; extracting it is
 * what lets a second element-scoped type exist without a second, drifting copy of the rules.
 *
 * <p>A token is one of:
 * <ul>
 *   <li>{@code balanced} or {@code universal} — matches every element</li>
 *   <li>{@code light}, {@code dark} / {@code darkness}, {@code neutral} — matches every element
 *       carrying that alignment, as declared by {@link ElementRegistry#getAlignment}</li>
 *   <li>a namespaced id such as {@code duality:fire} — matches that one element exactly</li>
 * </ul>
 */
public final class ElementScope {

    private ElementScope() {
    }

    /**
     * @param declared the scope token authored on the effect
     * @param element  the element currently being resolved, or null when there is none
     * @return whether the effect applies
     */
    public static boolean matches(@Nonnull String declared, @Nullable ResourceLocation element) {
        if (declared.isEmpty()) {
            return false;
        }
        String token = declared.toLowerCase(Locale.ROOT);
        if (isUniversal(token)) {
            return true;
        }
        if (token.indexOf(':') >= 0) {
            ResourceLocation exact = ResourceLocation.tryParse(token);
            return exact != null && exact.equals(element);
        }
        return alignmentOf(token).equals(ElementRegistry.getAlignment(element));
    }

    public static boolean isUniversal(@Nonnull String token) {
        String lower = token.toLowerCase(Locale.ROOT);
        return lower.equals("balanced") || lower.equals("universal");
    }

    /** Maps an authored alignment token onto the vocabulary {@link ElementRegistry} actually stores. */
    @Nonnull
    public static String alignmentOf(@Nonnull String token) {
        return switch (token.toLowerCase(Locale.ROOT)) {
            case "dark", "darkness" -> ElementRegistry.ALIGNMENT_DARK;
            case "light" -> ElementRegistry.ALIGNMENT_LIGHT;
            default -> ElementRegistry.ALIGNMENT_NEUTRAL;
        };
    }

    /**
     * Display label for a scope token, e.g. {@code darkness} renders as {@code Darkness} and an empty
     * token as {@code Elemental}. Shared so two effect types cannot label the same scope differently.
     */
    @Nonnull
    public static String label(@Nonnull String token) {
        return switch (token.toLowerCase(Locale.ROOT)) {
            case "balanced", "universal" -> "Universal";
            case "dark", "darkness" -> "Darkness";
            case "" -> "Elemental";
            default -> EffectDescriptions.title(token);
        };
    }
}
