package com.ember.duality.mob.rarity;

import net.minecraft.ChatFormatting;

public enum MobRarity {

    // Sprint 36: Weights are now live config values, not duplicates. This enum still carries them
    // because ThreatTier delegates stat multipliers through the backing MobRarity, and because
    // MobRarity.roll(double) exists as a legacy static roll helper. MobRarityEvents.rollRarity()
    // is the real spawn path and reads from DualityConfig, so these values are only used when
    // something calls MobRarity.roll(double) directly — which currently nothing does.
    COMMON("Common", ChatFormatting.GRAY,         0xAAAAAA, 59.68,
            1.0, 1.0,  1.0,  1.0,  1.0,  1,  0),
    UNCOMMON("Uncommon", ChatFormatting.GREEN,     0x55FF55, 24.0,
            1.2, 1.15, 1.05, 1.02, 1.0,  2,  1),
    RARE("Rare", ChatFormatting.BLUE,           0x5555FF, 10.0,
            1.5, 1.35, 1.08, 1.05, 1.05, 5,  2),
    EPIC("Epic", ChatFormatting.DARK_PURPLE,    0xAA00AA, 5.0,
            2.5, 1.75, 1.10, 1.10, 1.1,  10, 3),
    LEGENDARY("Legendary", ChatFormatting.GOLD,       0xFFAA00, 1.2,
            5.0, 2.5,  1.15, 1.18, 1.15, 25, 4),
    GODLIKE("Godlike", ChatFormatting.DARK_RED,      0xFF0000, 0.12,
            15.0,6.0,  1.35, 1.40, 1.50, 200,5);

    private final String displayName;
    private final ChatFormatting color;
    private final int colorHex;
    private final double weight;
    /**
     * Max-health multiplier, applied by {@code MobRarityApplier} as a MULTIPLY_BASE modifier.
     * <p>
     * Vanilla's {@code Attributes.MAX_HEALTH} is a ranged attribute with a ceiling of 1024, and the clamp is
     * applied when the value is read, not when the modifier is added. So a tier only delivers its full
     * multiplier on a mob whose base health leaves room for it: Godlike's 15x takes a zombie from 20 to 300,
     * but a Warden's 500 asks for 7500 and gets 1024. The dungeon's final boss is on the clamped side of
     * that line - its health is the attribute's ceiling, and its bite, speed and knockback resistance are
     * where its tier is actually felt. Raising the ceiling is not possible from a mod without replacing the
     * vanilla attribute, so a boss that needs to last longer needs damage reduction rather than a bigger
     * number here.
     */
    private final double hpMult;
    private final double dmgMult;
    private final double speedMult;
    /**
     * Model size multiplier. Declared per tier but never applied to an entity: the only reader is
     * {@code ThreatTier.getScale()}, which nothing calls. 1.20.1 has no scale attribute, so honouring
     * this would need a render-time or bounding-box mechanism that does not exist here — it is kept as
     * authored intent, not as live behaviour, and no comment elsewhere should claim a mob is resized.
     */
    private final double scale;
    private final double kbResist;
    private final int soulValue;
    private final int visualLevel;

    MobRarity(String displayName, ChatFormatting color, int colorHex, double weight,
              double hpMult, double dmgMult, double speedMult, double scale, double kbResist,
              int soulValue, int visualLevel) {
        this.displayName = displayName;
        this.color = color;
        this.colorHex = colorHex;
        this.weight = weight;
        this.hpMult = hpMult;
        this.dmgMult = dmgMult;
        this.speedMult = speedMult;
        this.scale = scale;
        this.kbResist = kbResist;
        this.soulValue = soulValue;
        this.visualLevel = visualLevel;
    }

    public String getDisplayName() { return displayName; }
    public ChatFormatting getColor() { return color; }
    public int getColorHex() { return colorHex; }
    public double getWeight() { return weight; }
    public double getHpMult() { return hpMult; }
    public double getDmgMult() { return dmgMult; }
    public double getSpeedMult() { return speedMult; }
    public double getScale() { return scale; }
    public double getKbResist() { return kbResist; }
    public int getSoulValue() { return soulValue; }
    public int getVisualLevel() { return visualLevel; }

    public boolean isAtLeast(MobRarity other) {
        return this.ordinal() >= other.ordinal();
    }

    public static MobRarity roll(double roll) {
        double cumulative = 0;
        for (MobRarity r : values()) {
            cumulative += r.weight;
            if (roll < cumulative) return r;
        }
        return COMMON;
    }
}
