package com.ember.duality.entity.mob;

/** Pure Java biome-variant mapping for Elemental Wisp, unit-testable without Minecraft bootstrap. */
public final class ElementalWispVariants {

    public static final int FIRE = 0;
    public static final int WATER = 1;
    public static final int ICE = 2;
    public static final int LIGHTNING = 3;
    public static final int EARTH = 4;
    public static final int NATURE = 5;
    public static final int WIND = 6;
    public static final int COUNT = 7;

    private ElementalWispVariants() {}

    public static int variantForBiome(String biomeId, boolean thundering, int y) {
        String b = biomeId == null ? "" : biomeId.toLowerCase();
        if (thundering) return LIGHTNING;
        if (b.contains("nether") || b.contains("desert") || b.contains("savanna") || b.contains("basalt")) {
            return FIRE;
        }
        if (b.contains("snow") || b.contains("ice") || b.contains("frozen") || b.contains("glacier")) {
            return ICE;
        }
        if (b.contains("ocean") || b.contains("river") || b.contains("beach") || b.contains("swamp")) {
            return WATER;
        }
        if (b.contains("badlands") || b.contains("dripstone") || y < 0) {
            return EARTH;
        }
        if (b.contains("windswept") || b.contains("peaks") || b.contains("meadow") || y >= 150) {
            return WIND;
        }
        return NATURE;
    }
}
