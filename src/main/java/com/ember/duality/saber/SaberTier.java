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
    GREEN("green", 8.5D, -1.9D, 0.15F, 1.00F),

    /** Upgraded form: ZX Saber — obsidian-black core edged in electric white-violet plasma. */
    BLACK("black", 10.0D, -1.8D, 0.15F, 1.20F);

    /** Stack NBT key carrying the serialized tier id. */
    public static final String TAG = "duality:saber_tier";

    /** Vanilla player base attack damage subtracted from total displayed damage for AttributeModifier. */
    public static final double PLAYER_BASE_ATTACK_DAMAGE = 1.0D;

    /** Eclipse Blade Stage III sustained single-target DPS ceiling that neither Zero Saber exceeds. */
    public static final double ECLIPSE_STAGE_III_DPS_CEILING = 24.84D;

    /** Z Saber — Emerald Cadence: Tempo stack & Plasma Cleave constants. */
    public static final float FULL_CHARGE_THRESHOLD = 0.85F;
    public static final int TEMPO_MAX_STACKS = 3;
    public static final long TEMPO_DURATION_TICKS = 80L;
    public static final float CLEAVE_BONUS_DAMAGE = 3.5F;
    public static final float CLEAVE_ARMOR_BYPASS = 0.25F;
    public static final double CLEAVE_RANGE = 3.5D;
    public static final double CLEAVE_DOT_THRESHOLD = 0.35D;
    public static final int CLEAVE_MAX_TARGETS = 3;
    public static final int PHASE_STEP_DURATION_TICKS = 40;

    /** ZX Saber — Void Severance & Counter Edge constants. */
    public static final int SEVERED_MAX_STACKS = 3;
    public static final long SEVERED_DURATION_TICKS = 120L;
    public static final float SEVERED_DAMAGE_PER_STACK = 0.06F;
    public static final float RUPTURE_BASE_DAMAGE = 5.0F;
    public static final float RUPTURE_MAX_HEALTH_RATIO = 0.035F;
    public static final float RUPTURE_DAMAGE_CAP = 16.0F;
    public static final float RUPTURE_ARMOR_BYPASS = 0.30F;
    public static final long RUPTURE_COOLDOWN_TICKS = 120L;
    public static final long COUNTER_EDGE_WINDOW_TICKS = 24L;
    public static final long COUNTER_EDGE_COOLDOWN_TICKS = 100L;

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

    /** Relative melee strength vs base Z Saber (~1.18x for ZX). */
    public float damageMultiplier() {
        return (float) (this.totalAttackDamage / GREEN.totalAttackDamage);
    }

    /** Raw unarmored melee DPS (total attack damage * total attack speed). */
    public double rawDps() {
        return this.totalAttackDamage * this.totalAttackSpeed();
    }

    /** Pure physical Zero-Point Rupture bonus damage, hard-capped at {@link #RUPTURE_DAMAGE_CAP}. */
    public static float computeRuptureDamage(float targetMaxHealth) {
        if (targetMaxHealth <= 0.0F) {
            return RUPTURE_BASE_DAMAGE;
        }
        return Math.min(RUPTURE_DAMAGE_CAP, RUPTURE_BASE_DAMAGE + targetMaxHealth * RUPTURE_MAX_HEALTH_RATIO);
    }

    /** Sustained single-target unarmored DPS for Z Saber including Emerald Cadence every 3rd hit. */
    public static double computeSustainedStDpsZ() {
        return GREEN.rawDps() + (CLEAVE_BONUS_DAMAGE * GREEN.totalAttackSpeed() / TEMPO_MAX_STACKS);
    }

    /** Steady-state ZX Saber base DPS plus capped Zero-Point Rupture contribution across cooldown. */
    public static double computeSustainedStDpsZxBasePlusRupture(float targetMaxHealth) {
        double rupturePerSec = computeRuptureDamage(targetMaxHealth) / (RUPTURE_COOLDOWN_TICKS / 20.0D);
        return BLACK.rawDps() + rupturePerSec;
    }

    /**
     * Steady-state ZX Saber single-target DPS respecting Minecraft's 10-tick hurt invulnerability
     * cap (max 2.0 hits/s on one target), average Severed mark uptime (1.5 stacks = +9%), and
     * Zero-Point Rupture on cooldown.
     */
    public static double computeIframeCappedStDpsZx(float targetMaxHealth) {
        double hitsPerSec = Math.min(BLACK.totalAttackSpeed(), 2.0D);
        double avgMarkMult = 1.0D + SEVERED_DAMAGE_PER_STACK * (SEVERED_MAX_STACKS * 0.5D);
        double rupturePerSec = computeRuptureDamage(targetMaxHealth) / (RUPTURE_COOLDOWN_TICKS / 20.0D);
        return BLACK.totalAttackDamage * hitsPerSec * avgMarkMult + rupturePerSec;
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
