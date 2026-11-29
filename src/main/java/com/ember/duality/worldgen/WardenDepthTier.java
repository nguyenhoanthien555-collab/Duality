package com.ember.duality.worldgen;

import java.util.Locale;

/**
 * Progression tiers of the Warden Depths, in the order a player meets them.
 * <p>
 * A tier is a threat band, not a floor. The dungeon has exactly two vertical steps - {@link #SURFACE_DROP}
 * from the castle down to the underground spine, and {@link #ARENA_DROP} from the spine down to the final
 * chamber - and the three content tiers all share the spine's single floor. That is deliberate: the spine is
 * meant to read as <em>one long straight corridor</em>, which it cannot do if every third segment steps down.
 * <p>
 * {@link #threat()} is the tier's difficulty index. It drives mob rarity and which loot table a room's reward
 * resolves to, and is recorded on every room so runtime logic reads progression off the layout instead of
 * re-deriving it from geometry.
 */
public enum WardenDepthTier {

    /** The surface castle and its cathedral. */
    ENTRANCE,

    /** First third of the underground spine. */
    EARLY,

    /** Middle third of the underground spine. */
    MID,

    /** Last third of the underground spine. */
    DEEP,

    /** The Final Gate and the chamber beyond it. */
    BOSS;

    /**
     * Drop from the castle floor to the underground corridor floor.
     * <p>
     * Thirty-six blocks, and the number is load-bearing in two places. It leaves twenty-six blocks of
     * untouched rock between the corridor's ceiling and the castle's floor, so the spine reads as buried
     * rather than as the castle's basement - at the eighteen it used to be, the boss chamber broke out
     * through the terrain. And it is exactly what the stairwell walks down - three switchback flights of
     * twelve treads, with a landing at each turn - so the arch out of the cathedral lands on the top landing
     * and the last tread lands on the corridor floor with nothing left over. The arithmetic is written out on
     * {@code WardenDepthsPiece.buildDescent}, which is the one place it may be changed.
     */
    public static final int SURFACE_DROP = 36;

    /**
     * Further drop from the corridor floor to the final chamber's floor.
     * <p>
     * The chamber is forty-eight blocks tall and has to fit entirely under the castle's terrain, so it hangs
     * below the spine instead of rising from it. The Final Gate opens onto a balcony at the chamber's north
     * wall and a ceremonial staircase walks this drop down to the arena floor.
     */
    public static final int ARENA_DROP = 30;

    /** Tiers that hold combat content, in progression order. Excludes the entrance and the boss area. */
    public static final WardenDepthTier[] CONTENT_TIERS = {EARLY, MID, DEEP};

    /** Clearance left below the boss floor, so the deepest room does not sit on the world floor. */
    private static final int FLOOR_CLEARANCE = 6;

    /**
     * Headroom left above the castle floor, so the tallest surface room stays inside the world.
     * <p>
     * The watch towers are the tallest thing standing on the castle floor. Measured off the room table rather
     * than written down, so growing a tower cannot silently push its battlements through the build height.
     */
    private static final int CASTLE_HEADROOM = WardenRoomType.TOWER.height() + 4;

    /** Difficulty index, rising with depth. Describes the dungeon, not the player. */
    public int threat() {
        return this.ordinal();
    }

    /**
     * Total drop from the castle floor to the final chamber's floor. A dungeon anchored less than this above
     * the world floor would descend out of the world, which is what {@link #lowestLegalFloor} keeps it from.
     */
    public static int totalDescent() {
        return SURFACE_DROP + ARENA_DROP;
    }

    /**
     * Lowest floor the castle may stand on in a world with this build floor, so the whole descent stays inside
     * the world.
     * <p>
     * Kept here with the drops it is derived from rather than in {@code WardenDepthsStructure}, which is where
     * it is applied: the two ends of the window and the two drops are one vertical model, and a change to a
     * drop that did not move the window with it would push the boss chamber through the bottom of the world on
     * exactly the sites where the clamp is what decided the floor.
     */
    public static int lowestLegalFloor(int minBuildHeight) {
        return minBuildHeight + totalDescent() + FLOOR_CLEARANCE;
    }

    /** Highest floor the castle may stand on in a world with this build ceiling, so its towers stay under it. */
    public static int highestLegalFloor(int maxBuildHeight) {
        return maxBuildHeight - CASTLE_HEADROOM;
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
