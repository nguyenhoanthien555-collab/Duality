package com.ember.duality.worldgen;

import net.minecraft.util.RandomSource;

import java.util.Locale;

/**
 * Identity of a Warden Depths room, together with the size envelope it is rolled within.
 * <p>
 * {@code cross} is the span perpendicular to the direction the dungeon is travelling, {@code length}
 * the span along it, so a corridor stays narrow while running long. Sizes are inclusive ranges;
 * {@link WardenDepthsGenerator} rolls within them.
 * <p>
 * {@link #BOSS} is reserved space: the planner places and connects it, but it receives no interior
 * content yet. {@link #TREASURE} is reserved outright — a valid identity with sensible dimensions that
 * nothing selects so far.
 */
public enum WardenRoomType {

    START(31, 35, 31, 35, 16),
    SURFACE_KEEP(31, 35, 31, 35, 16),
    SURFACE_WEST_WING(25, 25, 17, 17, 10),
    SURFACE_EAST_WING(25, 25, 17, 17, 10),
    SURFACE_TOWER(13, 13, 13, 13, 24),
    SURFACE_GATEHOUSE(21, 21, 15, 15, 12),
    SURFACE_COURTYARD(31, 31, 31, 31, 10),

    BASEMENT_HALL(17, 17, 17, 17, 8),
    CRYPT_HALL(19, 19, 19, 19, 9),
    FORTRESS_HALL(25, 25, 25, 25, 14),
    CAVERN_CHASM(29, 29, 29, 29, 16),
    WARDEN_COMPLEX(25, 25, 25, 25, 12),
    ABYSSAL_ARENA(39, 39, 39, 39, 18),

    CORRIDOR(7, 7, 9, 13, 6),
    DESCENT(9, 9, 19, 19, 18),
    COMBAT(17, 17, 17, 17, 9),
    TREASURE(11, 11, 11, 11, 7),
    BOSS(39, 39, 39, 39, 18);

    private final int minCross;
    private final int maxCross;
    private final int minLength;
    private final int maxLength;
    private final int height;

    WardenRoomType(int minCross, int maxCross, int minLength, int maxLength, int height) {
        this.minCross = minCross;
        this.maxCross = maxCross;
        this.minLength = minLength;
        this.maxLength = maxLength;
        this.height = height;
    }

    /**
     * Rolls the span perpendicular to the dungeon's heading. Forced odd so a room and its neighbour
     * share the same wall centre, which keeps their doorways aligned.
     */
    public int rollCross(RandomSource random) {
        return random.nextIntBetweenInclusive(this.minCross, this.maxCross) | 1;
    }

    public int rollLength(RandomSource random) {
        return random.nextIntBetweenInclusive(this.minLength, this.maxLength);
    }

    public int height() {
        return this.height;
    }

    public String getSerializedName() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    /** Resolves a saved name, falling back to {@link #CORRIDOR} so an unknown tag never breaks loading. */
    public static WardenRoomType byName(String name) {
        for (WardenRoomType type : values()) {
            if (type.getSerializedName().equals(name)) {
                return type;
            }
        }
        return CORRIDOR;
    }
}
