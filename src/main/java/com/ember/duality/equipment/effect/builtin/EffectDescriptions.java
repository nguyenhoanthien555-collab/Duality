package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.equipment.effect.EquipmentTrigger;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import javax.annotation.Nonnull;
import java.util.Locale;

/**
 * Shared formatting for effect descriptions.
 *
 * <p>Every effect type renders its own tooltip line, but the numeric conventions — how a fraction
 * becomes a percentage, how a sign is shown, how flat values are trimmed — must be identical across
 * all of them, so they live here rather than being re-derived per type.
 */
public final class EffectDescriptions {

    private EffectDescriptions() {
    }

    /** A benefit line, e.g. {@code +10% Darkness Damage}. */
    @Nonnull
    public static MutableComponent benefit(@Nonnull String text) {
        return Component.literal(text).withStyle(ChatFormatting.GREEN);
    }

    /** A drawback line, styled distinctly so downsides are never mistaken for upsides. */
    @Nonnull
    public static MutableComponent drawback(@Nonnull String text) {
        return Component.literal(text).withStyle(ChatFormatting.RED);
    }

    /** Formats a fraction as a signed percentage: {@code 0.10} becomes {@code +10%}. */
    @Nonnull
    public static String percent(double fraction) {
        double pct = fraction * 100.0;
        return signed(pct) + "%";
    }

    /** Formats a flat magnitude, dropping a trailing {@code .0}: {@code 4.0} becomes {@code +4}. */
    @Nonnull
    public static String flat(double value) {
        return signed(value);
    }

    /**
     * Formats an absolute quantity with no sign: {@code 4.0} becomes {@code 4}.
     *
     * <p>Distinct from {@link #flat(double)} because a sign is only meaningful on a modifier. An
     * effect that deals 4 damage deals {@code 4}, not {@code +4}.
     */
    @Nonnull
    public static String amount(double value) {
        return trim(value);
    }

    /** Formats a duration in ticks as seconds: {@code 60} becomes {@code 3s}. */
    @Nonnull
    public static String seconds(int ticks) {
        return trim(ticks / 20.0) + "s";
    }

    private static String signed(double value) {
        String body = trim(Math.abs(value));
        return (value < 0 ? "-" : "+") + body;
    }

    private static String trim(double value) {
        if (Math.abs(value - Math.rint(value)) < 1.0e-6) {
            return String.valueOf((long) Math.rint(value));
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }

    /**
     * Names the moment an effect fires, for types whose wording depends on their trigger.
     *
     * <p>Several types used to end their line with a hardcoded "on hit", which was true only because
     * every shipped use happened to be bound to {@code ATTACK}. The same type bound to a kill or to a
     * cast then advertised the wrong moment — and when the moment is the whole mechanic, that is not a
     * cosmetic error: a player who reads "restores health on hit" will not learn that the relic in
     * fact pays out when they cast.
     *
     * @return a phrase that reads naturally appended to a clause, e.g. {@code "on kill"}
     */
    @Nonnull
    public static String triggerPhrase(@Nonnull EquipmentTrigger trigger) {
        return switch (trigger) {
            case ATTACK -> "on hit";
            case KILL -> "on kill";
            case DAMAGE_TAKEN -> "when you are hit";
            case SKILL_CAST -> "when you cast";
            case HEALING_RECEIVED -> "when you are healed";
            case XP_GAIN -> "on experience gained";
            // The remaining triggers are queries or the poll; nothing bound to them describes a moment
            // the player can act on, so the vaguer phrasing is the honest one.
            default -> "over time";
        };
    }

    /** Turns a token such as {@code darkness} into {@code Darkness} for display. */
    @Nonnull
    public static String title(@Nonnull String token) {
        if (token.isEmpty()) {
            return token;
        }
        String body = token.contains(":") ? token.substring(token.indexOf(':') + 1) : token;
        body = body.replace('_', ' ');
        return Character.toUpperCase(body.charAt(0)) + body.substring(1).toLowerCase(Locale.ROOT);
    }
}
