package com.ember.duality.worldgen;

import net.minecraft.util.RandomSource;

import java.util.Locale;

/**
 * The rooms a Warden Depths dungeon is assembled from, and the footprint each one occupies.
 * <p>
 * Arguments are {@code (minCross, maxCross, minLength, maxLength, height)}. <em>Cross</em> is the span across
 * the wall the room is attached through and <em>length</em> is how far it reaches away from its parent, so for
 * a room hung off the east or west side of the corridor the cross is its north-south span and the length is
 * how deep it runs. Cross is forced odd by {@link #rollCross} because rooms are centred on their parent's
 * span and an even cross would land half a block off, which on the spine means the doorway the two rooms
 * share is cut in two different places from either side.
 * <p>
 * Side-room crosses are capped at 23. Corridor segments are 25 long and pitched 24 apart, so a side room
 * wider than 23 overhangs its segment far enough to reach the room on the next one; the caverns used to be
 * 31 and cost the dungeon two of its twenty side rooms to collisions on most seeds.
 */
public enum WardenRoomType {

    // Surface castle
    CATHEDRAL(45, 45, 45, 45, 30),
    WEST_WING(25, 25, 45, 45, 20),
    EAST_WING(25, 25, 45, 45, 20),
    COURTYARD(45, 45, 45, 45, 20),
    GATEHOUSE(25, 25, 25, 25, 25),
    TOWER(15, 15, 15, 15, 44),

    // Transition: the stairwell turret behind the cathedral. Tall enough to roof the arch out of the
    // cathedral, which sits SURFACE_DROP above its own floor, so its top ten blocks stand above ground.
    DESCENT(15, 15, 25, 25, 48),

    // Underground spine
    CORRIDOR_SEGMENT(15, 15, 25, 25, 10),

    // Side rooms off the spine
    COMBAT_ROOM(23, 23, 25, 25, 14),
    CRYPT(23, 23, 25, 25, 14),
    FORGE(23, 23, 27, 27, 16),
    CAVERN(23, 23, 31, 31, 22),
    FORTRESS_HALL(23, 23, 29, 29, 18),
    WARDEN_COMPLEX(23, 23, 27, 27, 18),
    SAFE_ROOM(19, 19, 21, 21, 12),

    // The end of the dungeon
    FINAL_GATE(25, 25, 15, 15, 15),
    // 131, widened from the 101 it was first drawn at: the dragon needed more floor to fight on. The
    // shard window this size leaves is exactly one grid multiple wide - see WardenDepthsSiting.SHARD_SPACING.
    FINAL_BOSS_CHAMBER(131, 131, 131, 131, 48);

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

    public int rollCross(RandomSource random) {
        return random.nextIntBetweenInclusive(this.minCross, this.maxCross) | 1;
    }

    public int rollLength(RandomSource random) {
        return random.nextIntBetweenInclusive(this.minLength, this.maxLength);
    }

    public int height() {
        return this.height;
    }

    /**
     * The room's cross-section span, without needing a random source to roll for it.
     * <p>
     * Rooms are fixed-size, so this is what {@link #rollCross} returns for any source. Wanted where one room
     * has to size something to another room's span - a doorway between rooms of different sizes - which
     * happens outside the planner, with no random source in hand.
     */
    public int cross() {
        return this.minCross | 1;
    }

    /**
     * Whether the room is part of the dungeon's critical path.
     * <p>
     * The spine is planned before any side room and is the only chain that steps down in Y, so this is what
     * decides which attachment records a room's {@code exit} and which seams are cut to the corridor's full
     * cross-section rather than to a doorway.
     */
    public boolean isSpine() {
        return this == DESCENT || this == CORRIDOR_SEGMENT
                || this == FINAL_GATE || this == FINAL_BOSS_CHAMBER;
    }

    /**
     * Whether the room meets its neighbours with a full-section archway rather than a doorway.
     * <p>
     * Everything on the route the player is walked along: in through the gatehouse, across the courtyard, into
     * the cathedral, out through the stairwell and down the spine. Those transitions are meant to be walked
     * into rather than squeezed through, and on the spine they are what make ten segments read as one
     * corridor. Wings, turrets and side rooms are entered through a door.
     */
    public boolean opensWide() {
        return this.isSpine() || this == CATHEDRAL || this == COURTYARD || this == GATEHOUSE;
    }

    /**
     * Whether the room is populated with an encounter that has to be cleared to progress.
     * <p>
     * One definition, asked by everything that needs it: the tick that garrisons a room, the kill tracking,
     * the reward, and the Final Gate. The gate opens on <em>all</em> of these being cleared, so a room that
     * spawns mobs under one rule and is counted under another would either deadlock the dungeon or open it
     * early.
     * <p>
     * The cathedral is in the set. Its hostile forces are cleared before the surface boss will appear and the
     * boss has to fall before the stairwell unseals, so it is already a strict prerequisite of everything
     * underground; counting it costs the gate nothing and keeps this the only classification in the dungeon.
     */
    public boolean isCombatRoom() {
        return this == CATHEDRAL
                || this == COMBAT_ROOM || this == CRYPT || this == FORGE
                || this == CAVERN || this == FORTRESS_HALL || this == WARDEN_COMPLEX;
    }

    public String getSerializedName() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    public static WardenRoomType byName(String name) {
        for (WardenRoomType type : values()) {
            if (type.getSerializedName().equals(name)) {
                return type;
            }
        }
        return CORRIDOR_SEGMENT;
    }
}
