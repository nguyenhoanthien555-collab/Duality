package com.ember.duality.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

public final class WardenDepthsGenerator {

    /** Straight corridor segments the underground spine is built from. */
    public static final int CORRIDOR_SEGMENTS = 10;

    private WardenDepthsGenerator() {}

    /**
     * Plans a dungeon around {@code anchor}.
     * <p>
     * Seeded rather than handed a {@link RandomSource} because the seed is part of the result: every shard
     * of the dungeon has to plan the same layout, and every piece records the seed so the layout can be
     * reproduced at runtime. Taking the seed here keeps the one that was rolled from and the one that gets
     * saved from ever being two different things.
     */
    public static WardenDepthsLayout plan(long layoutSeed, BlockPos anchor) {
        RandomSource random = RandomSource.create(layoutSeed);
        Planner planner = new Planner(random, layoutSeed, anchor);

        // PHASE 1: Surface CATHEDRAL (Massive gothic castle)
        int cathedralIdx = planner.addRoom(WardenRoomType.CATHEDRAL, WardenDepthTier.ENTRANCE);
        
        // Wings & Towers
        int westWing = planner.attachTo(cathedralIdx, Direction.WEST, WardenRoomType.WEST_WING, WardenDepthTier.ENTRANCE);
        if (westWing != -1) planner.attachTo(westWing, Direction.NORTH, WardenRoomType.TOWER, WardenDepthTier.ENTRANCE);
        
        int eastWing = planner.attachTo(cathedralIdx, Direction.EAST, WardenRoomType.EAST_WING, WardenDepthTier.ENTRANCE);
        if (eastWing != -1) planner.attachTo(eastWing, Direction.NORTH, WardenRoomType.TOWER, WardenDepthTier.ENTRANCE);
        
        int courtyardIdx = planner.attachTo(cathedralIdx, Direction.NORTH, WardenRoomType.COURTYARD, WardenDepthTier.ENTRANCE);
        if (courtyardIdx != -1) planner.attachTo(courtyardIdx, Direction.NORTH, WardenRoomType.GATEHOUSE, WardenDepthTier.ENTRANCE);
        
        // Descent to underground from cathedral
        int descentIdx = planner.attachTo(cathedralIdx, Direction.SOUTH, WardenRoomType.DESCENT, WardenDepthTier.ENTRANCE);
        if (descentIdx == -1) return planner.build();
        
        // Advance floor Y down
        planner.descendFloor();

        // PHASE 2: Underground Straight Main Corridor (up to 20 rooms left/right)
        //
        // The critical path - corridor, gate, boss chamber - is laid out before any side room, because a
        // side room that collides can simply be skipped whereas a missing gate costs the whole end of the
        // dungeon. Side rooms are centred on their corridor segment and the wider ones overhang its south
        // end, so a CAVERN on the last segment used to sit exactly where the Final Gate attaches: the gate
        // lost the collision check, and with it the boss chamber, on roughly one seed in fourteen.
        int currentSpine = descentIdx;

        int[] segments = new int[CORRIDOR_SEGMENTS];
        WardenDepthTier[] segmentTiers = new WardenDepthTier[CORRIDOR_SEGMENTS];
        int segmentCount = 0;

        for (int i = 0; i < CORRIDOR_SEGMENTS; i++) {
            WardenDepthTier tier = WardenDepthTier.CONTENT_TIERS[Math.min(i / 3, WardenDepthTier.CONTENT_TIERS.length - 1)];
            int segmentIdx = planner.attachTo(currentSpine, Direction.SOUTH, WardenRoomType.CORRIDOR_SEGMENT, tier);
            if (segmentIdx == -1) break;

            segments[segmentCount] = segmentIdx;
            segmentTiers[segmentCount] = tier;
            segmentCount++;
            currentSpine = segmentIdx;
        }

        // PHASE 3: Final Gate
        int gateIdx = planner.attachTo(currentSpine, Direction.SOUTH, WardenRoomType.FINAL_GATE, WardenDepthTier.BOSS);

        if (gateIdx != -1) {
            // PHASE 4: Huge Final Boss Chamber (Godlike boss)
            planner.attachTo(gateIdx, Direction.SOUTH, WardenRoomType.FINAL_BOSS_CHAMBER, WardenDepthTier.BOSS);
        }

        // PHASE 5: Side rooms off the corridor, up to two per segment
        int totalRooms = 0;
        int safeRoomTarget = random.nextIntBetweenInclusive(4, 18); // Assign safe room randomly to one of the valid slots

        WardenRoomType[] variations = {
            WardenRoomType.COMBAT_ROOM, WardenRoomType.CRYPT,
            WardenRoomType.FORGE, WardenRoomType.CAVERN,
            WardenRoomType.FORTRESS_HALL, WardenRoomType.WARDEN_COMPLEX
        };

        for (int i = 0; i < segmentCount; i++) {
            int segmentIdx = segments[i];
            WardenDepthTier tier = segmentTiers[i];

            // Try attach Left (EAST)
            WardenRoomType typeLeft = (totalRooms == safeRoomTarget) ? WardenRoomType.SAFE_ROOM : variations[random.nextInt(variations.length)];
            int leftIdx = planner.attachTo(segmentIdx, Direction.EAST, typeLeft, tier);
            if (leftIdx != -1) totalRooms++;

            // Try attach Right (WEST)
            WardenRoomType typeRight = (totalRooms == safeRoomTarget) ? WardenRoomType.SAFE_ROOM : variations[random.nextInt(variations.length)];
            int rightIdx = planner.attachTo(segmentIdx, Direction.WEST, typeRight, tier);
            if (rightIdx != -1) totalRooms++;
        }

        // Ensure at least 1 safe room if we somehow missed the target. Only a side room is ever converted:
        // the critical path is planned by this point, and turning the boss chamber into a safe room would
        // end the dungeon in a 15-block cell.
        if (!planner.types.contains(WardenRoomType.SAFE_ROOM)) {
             for (int i = planner.types.size() - 1; i >= 0; i--) {
                 if (planner.types.get(i).isCombatRoom()) {
                     planner.types.set(i, WardenRoomType.SAFE_ROOM);
                     break;
                 }
             }
        }

        return planner.build();
    }

    /**
     * Whether {@code shard} is responsible for any of the dungeon's rooms.
     * <p>
     * Lets a candidate chunk find out whether it is one of the dungeon's shards without needing the world,
     * which is what keeps the sampling in {@code WardenDepthsStructure} off the heightmap for the
     * overwhelming majority of chunks that turn out to own nothing.
     */
    public static boolean hasRoomsFor(WardenDepthsLayout layout, ChunkPos shard) {
        for (WardenDepthsLayout.Room room : layout.rooms()) {
            if (WardenDepthsSiting.shardFor(room.bounds()).equals(shard)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Adds the rooms {@code shard} is responsible for, and only those.
     * <p>
     * Each room goes to exactly one shard — {@link WardenDepthsSiting#shardFor} is a pure function of the
     * room's own bounds, so every shard reaches the same verdict about every room without coordinating.
     * That is what makes the rooms of a dungeon add up to the whole dungeon, each built once.
     * <p>
     * {@code genDepth} stays the room's index in the full layout rather than its index within the shard, so
     * a piece keeps the same identity regardless of how the dungeon was divided.
     */
    public static void assemble(StructurePiecesBuilder builder, WardenDepthsLayout layout, ChunkPos shard) {
        List<WardenDepthsLayout.Room> rooms = layout.rooms();
        for (int i = 0; i < rooms.size(); i++) {
            WardenDepthsLayout.Room room = rooms.get(i);
            if (WardenDepthsSiting.shardFor(room.bounds()).equals(shard)) {
                builder.addPiece(new WardenDepthsPiece(i, room, layout.anchor(), layout.seed()));
            }
        }
    }

    private static final class Planner {
        private final RandomSource random;
        private final long layoutSeed;
        private final int anchorX;
        private final int anchorY;
        private final int anchorZ;
        private int currentFloorY;

        final List<WardenRoomType> types = new ArrayList<>();
        final List<WardenDepthTier> tiers = new ArrayList<>();
        final List<BoundingBox> boxes = new ArrayList<>();
        final List<EnumSet<Direction>> roomDoorways = new ArrayList<>();
        final List<Direction> roomExits = new ArrayList<>();

        Planner(RandomSource random, long layoutSeed, BlockPos anchor) {
            this.random = random;
            this.layoutSeed = layoutSeed;
            this.anchorX = anchor.getX();
            this.anchorY = anchor.getY();
            this.anchorZ = anchor.getZ();
            this.currentFloorY = anchor.getY();
        }

        int addRoom(WardenRoomType type, WardenDepthTier tier) {
            int width = type.rollCross(random);
            int depth = type.rollLength(random);
            int idx = this.boxes.size();
            this.types.add(type);
            this.tiers.add(tier);
            this.boxes.add(new BoundingBox(
                anchorX, currentFloorY, anchorZ, 
                anchorX + width - 1, currentFloorY + type.height() - 1, anchorZ + depth - 1
            ));
            this.roomDoorways.add(EnumSet.noneOf(Direction.class));
            this.roomExits.add(null);
            return idx;
        }
        
        void descendFloor() {
            this.currentFloorY -= WardenDepthTier.SURFACE_DROP;
        }

        int attachTo(int parentIdx, Direction dir, WardenRoomType type, WardenDepthTier tier) {
            if (parentIdx < 0 || parentIdx >= this.boxes.size()) {
                return -1;
            }

            int cross = type.rollCross(this.random);
            int length = type.rollLength(this.random);

            // Almost every room stands on the floor the planner has reached. The two that bridge a vertical
            // step do not: each hangs below it by the drop it walks, and is tall enough to reach back up to
            // the floor it was entered from. The stairwell is entered through the cathedral's south wall
            // SURFACE_DROP above its own floor; the final chamber is entered from the Final Gate's balcony
            // ARENA_DROP above its own floor. WardenDepthsPiece.doorwayBase puts those two doorways at the
            // matching height, and nothing else in the dungeon changes level.
            int drop = switch (type) {
                case DESCENT -> WardenDepthTier.SURFACE_DROP;
                case FINAL_BOSS_CHAMBER -> WardenDepthTier.ARENA_DROP;
                default -> 0;
            };
            int y0 = this.currentFloorY - drop;
            int y1 = y0 + type.height() - 1;

            BoundingBox parentBox = this.boxes.get(parentIdx);
            BoundingBox candidate = attach(parentBox, dir, cross, length, y0, y1);

            if (collides(this.boxes, candidate)) {
                return -1;
            }

            int newIdx = this.boxes.size();
            this.types.add(type);
            this.tiers.add(tier);
            this.boxes.add(candidate);
            this.roomDoorways.add(EnumSet.noneOf(Direction.class));
            this.roomExits.add(null);

            this.roomDoorways.get(parentIdx).add(dir);
            this.roomDoorways.get(newIdx).add(dir.getOpposite());

            // The exit is the way onward along the critical path, not simply the last room attached. Recording
            // every attachment left the cathedral's exit pointing at whichever of its four neighbours the
            // planner happened to reach last, and every corridor segment's exit pointing sideways at a side
            // room rather than south at the next segment.
            if (type.isSpine()) {
                this.roomExits.set(parentIdx, dir);
            }

            return newIdx;
        }

        WardenDepthsLayout build() {
            List<WardenDepthsLayout.Room> rooms = new ArrayList<>(this.boxes.size());
            for (int i = 0; i < this.boxes.size(); i++) {
                rooms.add(new WardenDepthsLayout.Room(
                        this.types.get(i),
                        this.tiers.get(i),
                        this.boxes.get(i),
                        EnumSet.copyOf(this.roomDoorways.get(i)),
                        this.roomExits.get(i)
                ));
            }
            return new WardenDepthsLayout(new BlockPos(this.anchorX, this.anchorY, this.anchorZ),
                    this.layoutSeed, List.copyOf(rooms));
        }
    }

    private static BoundingBox attach(BoundingBox parent, Direction dir, int cross, int length, int y0, int y1) {
        return switch (dir) {
            case EAST -> {
                int x0 = parent.maxX();
                int z0 = centred(parent.minZ(), parent.getZSpan(), cross);
                yield new BoundingBox(x0, y0, z0, x0 + length - 1, y1, z0 + cross - 1);
            }
            case WEST -> {
                int x1 = parent.minX();
                int z0 = centred(parent.minZ(), parent.getZSpan(), cross);
                yield new BoundingBox(x1 - length + 1, y0, z0, x1, y1, z0 + cross - 1);
            }
            case SOUTH -> {
                int z0 = parent.maxZ();
                int x0 = centred(parent.minX(), parent.getXSpan(), cross);
                yield new BoundingBox(x0, y0, z0, x0 + cross - 1, y1, z0 + length - 1);
            }
            case NORTH -> {
                int z1 = parent.minZ();
                int x0 = centred(parent.minX(), parent.getXSpan(), cross);
                yield new BoundingBox(x0, y0, z1 - length + 1, x0 + cross - 1, y1, z1);
            }
            default -> throw new IllegalArgumentException("Warden Depths rooms link horizontally, got " + dir);
        };
    }

    private static int centred(int parentMin, int parentSpan, int cross) {
        return parentMin + (parentSpan - cross) / 2;
    }

    private static boolean collides(List<BoundingBox> boxes, BoundingBox candidate) {
        BoundingBox interior = new BoundingBox(
                candidate.minX() + 1, candidate.minY() + 1, candidate.minZ() + 1,
                candidate.maxX() - 1, candidate.maxY() - 1, candidate.maxZ() - 1);

        for (BoundingBox existing : boxes) {
            if (intersects(existing, interior)) {
                return true;
            }
        }
        return false;
    }

    private static boolean intersects(BoundingBox a, BoundingBox b) {
        return a.maxX() >= b.minX() && a.minX() <= b.maxX()
                && a.maxY() >= b.minY() && a.minY() <= b.maxY()
                && a.maxZ() >= b.minZ() && a.minZ() <= b.maxZ();
    }
}
