package com.ember.duality.worldgen;

import net.minecraft.util.RandomSource;

import java.util.Locale;

/**
 * Progression tiers of the Warden Depths, in the order a player meets them.
 * <p>
 * Each tier is a floor: {@link #floor()} counts downward from the entrance, and consecutive floors sit
 * {@link #FLOOR_DROP} blocks apart, bridged by a {@link WardenRoomType#DESCENT} corridor. {@link #threat()}
 * is the tier's difficulty index — it currently drives how much combat a tier holds, and is recorded on
 * every room so later phases can key mobs and loot off it without re-deriving progression.
 */
public enum WardenDepthTier {

    ENTRANCE(0, 0),
    EARLY(1, 2),
    MID(2, 3),
    DEEP(2, 3),
    BOSS(0, 0);

    /** Vertical gap between consecutive floors. */
    public static final int FLOOR_DROP = 18;

    /** Tiers that hold combat content, in progression order. Excludes the entrance and the boss area. */
    public static final WardenDepthTier[] CONTENT_TIERS = {EARLY, MID, DEEP};

    private final int minCombatRooms;
    private final int maxCombatRooms;

    WardenDepthTier(int minCombatRooms, int maxCombatRooms) {
        this.minCombatRooms = minCombatRooms;
        this.maxCombatRooms = maxCombatRooms;
    }

    /** Depth index; 0 is the entrance floor and each step down adds one. */
    public int floor() {
        return this.ordinal();
    }

    /** Difficulty index, rising with depth. Describes the dungeon, not the player. */
    public int threat() {
        return this.ordinal();
    }

    public int rollCombatRooms(RandomSource random) {
        return random.nextIntBetweenInclusive(this.minCombatRooms, this.maxCombatRooms);
    }

    /**
     * Total drop from the entrance floor to the boss floor. The entrance sits this far above the deepest
     * room, so a dungeon anchored less than this above the world floor would descend out of the world.
     */
    public static int totalDescent() {
        return (CONTENT_TIERS.length + 1) * FLOOR_DROP;
    }

    public String getSerializedName() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    /** Resolves a saved name, falling back to {@link #ENTRANCE} so an unknown tag never breaks loading. */
    public static WardenDepthTier byName(String name) {
        for (WardenDepthTier tier : values()) {
            if (tier.getSerializedName().equals(name)) {
                return tier;
            }
        }
        return ENTRANCE;
    }
}
