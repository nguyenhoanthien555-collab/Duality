package com.ember.duality.saber;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The Zero Saber's variant tier, carried on the stack as a single string tag:
 * {@link #GREEN} (Z Saber) as found, {@link #BLACK} (ZX Saber) after upgrading.
 *
 * <p>Outside the nine-element and alignment systems by construction: no element id is stored and
 * nothing in {@code com.ember.duality.saber} touches {@code ElementAPI} or {@code ReactionManager}.
 */
public enum SaberTier {

    /** Base form: Z Saber — saturated emerald plasma with white-hot core. */
    GREEN("green", 9.0D, -1.6D, 0.15F, 1.00F),

    /** Upgraded form: ZX Saber — obsidian-black core edged in electric white-violet plasma. */
    BLACK("black", 13.0D, -1.4D, 0.15F, 1.20F);

    /** Stack NBT key carrying the serialized tier id. */
    public static final String TAG = "duality:saber_tier";

    /** Vanilla player base attack damage subtracted from total displayed damage for AttributeModifier. */
    public static final double PLAYER_BASE_ATTACK_DAMAGE = 1.0D;

    private final String id;
    private final double totalAttackDamage;
    private final double attackSpeedModifier;
    private final float armorBypassFraction;
    private final float critDamageMultiplier;

    SaberTier(String id, double totalAttackDamage, double attackSpeedModifier,
              float armorBypassFraction, float critDamageMultiplier) {
        this.id = id;
        this.totalAttackDamage = totalAttackDamage;
        this.attackSpeedModifier = attackSpeedModifier;
        this.armorBypassFraction = armorBypassFraction;
        this.critDamageMultiplier = critDamageMultiplier;
    }

    public String id() {
        return this.id;
    }

    /** Total Attack Damage displayed in-game (includes vanilla player base 1.0). */
    public double totalAttackDamage() {
        return this.totalAttackDamage;
    }

    /** AttributeModifier ADDITION value for {@code Attributes.ATTACK_DAMAGE}. */
    public double attackDamageModifier() {
        return this.totalAttackDamage - PLAYER_BASE_ATTACK_DAMAGE;
    }

    /** AttributeModifier ADDITION value for {@code Attributes.ATTACK_SPEED} (base player = 4.0). */
    public double attackSpeedModifier() {
        return this.attackSpeedModifier;
    }

    /** Displayed Attack Speed (4.0 + modifier). */
    public double totalAttackSpeed() {
        return 4.0D + this.attackSpeedModifier;
    }

    /** Fraction of target armor mitigation bypassed as crisp physical bonus damage. */
    public float armorBypassFraction() {
        return this.armorBypassFraction;
    }

    /** Multiplier applied to vanilla critical hit damage (1.0x for Z, 1.2x for ZX). */
    public float critDamageMultiplier() {
        return this.critDamageMultiplier;
    }

    /** Relative melee strength vs base Z Saber (~1.44x for ZX). */
    public float damageMultiplier() {
        return (float) (this.totalAttackDamage / GREEN.totalAttackDamage);
    }

    /** Primary blade body color (0xRRGGBB) used by on-hit VFX. */
    public int energyColor() {
        return this == BLACK ? 0x0A0610 : 0x24F04C;
    }

    /** Outer plasma edge / flash accent color (0xRRGGBB) used by on-hit VFX. */
    public int edgeColor() {
        return this == BLACK ? 0xB84CFF : 0xDCFFE4;
    }

    public static SaberTier of(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return GREEN;
        }
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG)) {
            return GREEN;
        }
        return fromId(tag.getString(TAG));
    }

    public static SaberTier fromId(@Nullable String id) {
        for (SaberTier tier : values()) {
            if (tier.id.equals(id)) {
                return tier;
            }
        }
        return GREEN;
    }

    public static SaberTier fromOrdinal(int ordinal) {
        SaberTier[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : GREEN;
    }

    public void applyTo(ItemStack stack) {
        stack.getOrCreateTag().putString(TAG, this.id);
    }

    /**
     * Pure physical armor-bypass bonus expressed in <em>pre-armor</em> damage units so that once
     * vanilla armor runs, the target loses {@code bypassFraction} less damage to armor mitigation.
     * Returns {@code 0} against unarmored targets, preserving honest physical scaling and vanilla
     * kill credit without issuing a second {@code hurt()} call.
     */
    public static float computeArmorBypassBonusPreArmor(float incoming, float afterArmor,
                                                        float armor, float bypassFraction) {
        if (incoming <= 0.0F || armor <= 0.0F || bypassFraction <= 0.0F) {
            return 0.0F;
        }
        float lost = Math.max(0.0F, incoming - afterArmor);
        if (lost <= 0.0F) {
            return 0.0F;
        }
        float retention = Math.max(0.20F, afterArmor / incoming);
        float bonus = (bypassFraction * lost) / retention;
        return Math.min(bonus, incoming * 0.60F);
    }
}
