package com.ember.duality.boss.ascension;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Pure Minecraft-free constants and scaling math for Mythic Boss Rematch — Ascension Mode.
 *
 * <p>Uses an incoming damage multiplier ({@code 1 / 1.6 = 0.625F}) rather than inflating
 * {@code Attributes.MAX_HEALTH} so vanilla's 1024 health ceiling is never hit or clipped.</p>
 */
public final class AscensionMath {

    public static final String NBT_ASCENDED = "duality_ascended";
    public static final String NBT_ASCENDED_SLAYER = "duality_ascended_slayer";

    public static final float EFFECTIVE_DURABILITY_MULT = 1.6F;
    public static final float INCOMING_DAMAGE_MULT = 1.0F / EFFECTIVE_DURABILITY_MULT; // 0.625F
    public static final float ATTACK_DAMAGE_MULT = 1.20F; // +20% attack damage
    public static final int CADENCE_BONUS_TICK_INTERVAL = 4; // +25% faster cooldown cadence

    public static final String ASCENDED_SOLARIEL_NAME = "Ascended Solariel, The Gilded Arbiter";
    public static final String ASCENDED_WARDEN_DRAGON_NAME = "Ascended Warden Dragon";

    public enum TargetMode {
        AUTO("auto", "Auto (Biome/Depth)"),
        SOLARIEL("solariel", ASCENDED_SOLARIEL_NAME),
        WARDEN_DRAGON("warden_dragon", ASCENDED_WARDEN_DRAGON_NAME);

        private final String id;
        private final String label;

        TargetMode(String id, String label) {
            this.id = id;
            this.label = label;
        }

        public String id() { return id; }
        public String label() { return label; }

        public TargetMode next() {
            TargetMode[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }

        public static TargetMode fromId(@Nullable String raw) {
            if (raw == null || raw.isBlank()) {
                return AUTO;
            }
            String norm = raw.trim().toLowerCase(Locale.ROOT);
            for (TargetMode m : values()) {
                if (m.id.equals(norm)) {
                    return m;
                }
            }
            return AUTO;
        }
    }

    private AscensionMath() {}

    /**
     * Resolves whether an Ascension Catalyst invocation summons Ascended Warden Dragon (true)
     * or Ascended Solariel (false).
     */
    public static boolean resolvesToWardenDragon(TargetMode mode, boolean isEndDimension, double playerY) {
        return switch (mode) {
            case SOLARIEL -> false;
            case WARDEN_DRAGON -> true;
            case AUTO -> isEndDimension || playerY < 0.0;
        };
    }

    /**
     * Applies Ascension incoming damage multiplier on top of a boss's base incoming multiplier.
     */
    public static float scaleIncomingDamage(float baseDamageMultiplier, boolean ascended) {
        return ascended ? baseDamageMultiplier * INCOMING_DAMAGE_MULT : baseDamageMultiplier;
    }

    /**
     * Computes effective HP given raw {@code maxHealth} (<= 1024) and incoming damage multiplier.
     */
    public static float effectiveHp(float maxHealth, float baseDamageMultiplier, boolean ascended) {
        float mult = Math.max(1.0E-4F, scaleIncomingDamage(baseDamageMultiplier, ascended));
        return maxHealth / mult;
    }

    public static float scaleBossAttackDamage(float rawDamage, boolean ascended) {
        return ascended ? rawDamage * ATTACK_DAMAGE_MULT : rawDamage;
    }
}
