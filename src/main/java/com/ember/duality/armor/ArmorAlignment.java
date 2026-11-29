package com.ember.duality.armor;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * The alignment identity a Duality armour set carries.
 *
 * <p>Deliberately <em>not</em> {@link com.ember.duality.alignment.Affinity}. Two reasons, and both are
 * structural rather than stylistic:
 *
 * <ol>
 *   <li>Eclipse has no fixed side — it resonates with whatever the wearer currently is — and
 *       {@code Affinity} is switched over exhaustively in
 *       {@link com.ember.duality.equipment.EquipmentTooltip} and
 *       {@link com.ember.duality.alignment.AlignmentWeight}, so a fifth constant there would break
 *       compilation in code that has nothing to do with armour.</li>
 *   <li>{@code Affinity} is the token the artifact/relic <em>equip gate</em> reads. Armour must never be
 *       gated — a Dark-aligned player can wear Celestial plate — so armour must not be describable in
 *       the vocabulary that gate speaks. Keeping the enums separate makes that a compile-time fact
 *       rather than a convention someone can forget.</li>
 * </ol>
 *
 * <p>Armour alignment changes what a set <em>does</em>: which element its damage bonus scales, which
 * element it resists, and which passive it runs. It never changes whether the set can be worn.
 */
public enum ArmorAlignment {

    /** Layer 1 reinforced armour. Conventional plate with no Duality identity at all. */
    NONE("none", ChatFormatting.GRAY),

    /** Celestial. Holy defence, protection, sustain. */
    LIGHT("light", ChatFormatting.YELLOW),

    /** Equilibrium. Versatility across both sides, specialised in neither. */
    NEUTRAL("neutral", ChatFormatting.AQUA),

    /** Unholy. Dark offence and sustain. */
    DARK("dark", ChatFormatting.DARK_PURPLE),

    /** Eclipse. Reads the wearer's live Duality state instead of declaring a side of its own. */
    RESONANT("resonant", ChatFormatting.LIGHT_PURPLE);

    private final String token;
    private final ChatFormatting color;

    ArmorAlignment(String token, ChatFormatting color) {
        this.token = token;
        this.color = color;
    }

    public String token() {
        return token;
    }

    public ChatFormatting color() {
        return color;
    }

    /** Whether this set has a Duality identity at all, as opposed to being conventional plate. */
    public boolean isDualityAligned() {
        return this != NONE;
    }

    /** Tooltip line, keyed {@code armor.duality.alignment.<token>}. */
    public Component label() {
        return Component.translatable("armor.duality.alignment." + token).withStyle(color);
    }
}
