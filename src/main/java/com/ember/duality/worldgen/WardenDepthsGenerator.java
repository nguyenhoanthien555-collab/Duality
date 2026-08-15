package com.ember.duality.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * High-level Warden Depths layout planner v2.
 * <p>
 * Constructs a coherent surface medieval castle compound with an interior hidden descent
 * that leads into a multi-room branching underground dungeon network ending at the Abyssal Arena.
 */
public final class WardenDepthsGenerator {

    private WardenDepthsGenerator() {
    }

    /** Rolls a structured dungeon layout anchored at {@code anchor}. Deterministic for a given random source. */
    public static WardenDepthsLayout plan(RandomSource random, BlockPos anchor) {
        Planner planner = new Planner(random, anchor);

        // =========================================================
        // PHASE 1: SURFACE MEDIEVAL FORTRESS COMPOUND (Tier: ENTRANCE, Y = anchor.Y)
        // =========================================================
        // R0: Central Keep (Anchored at center)
        // R1: Courtyard - South of Keep
        int courtyardIdx = planner.attachTo(0, Direction.SOUTH, WardenRoomType.SURFACE_COURTYARD, WardenDepthTier.ENTRANCE);

        if (courtyardIdx != -1) {
            // R2: Main Entrance Gatehouse - South of Courtyard
            planner.attachTo(courtyardIdx, Direction.SOUTH, WardenRoomType.SURFACE_GATEHOUSE, WardenDepthTier.ENTRANCE);

            // R3: West Military Wing - West of Courtyard
            int westWingIdx = planner.attachTo(courtyardIdx, Direction.WEST, WardenRoomType.SURFACE_WEST_WING, WardenDepthTier.ENTRANCE);
            if (westWingIdx != -1) {
                // R4: SW Corner Tower
                planner.attachTo(westWingIdx, Direction.SOUTH, WardenRoomType.SURFACE_TOWER, WardenDepthTier.ENTRANCE);
                // R5: NW Corner Tower
                planner.attachTo(westWingIdx, Direction.NORTH, WardenRoomType.SURFACE_TOWER, WardenDepthTier.ENTRANCE);
            }

            // R6: East Academic/Religious Wing - East of Courtyard
            int eastWingIdx = planner.attachTo(courtyardIdx, Direction.EAST, WardenRoomType.SURFACE_EAST_WING, WardenDepthTier.ENTRANCE);
            if (eastWingIdx != -1) {
                // R7: SE Corner Tower
                planner.attachTo(eastWingIdx, Direction.SOUTH, WardenRoomType.SURFACE_TOWER, WardenDepthTier.ENTRANCE);
                // R8: NE Corner Tower
                planner.attachTo(eastWingIdx, Direction.NORTH, WardenRoomType.SURFACE_TOWER, WardenDepthTier.ENTRANCE);
            }
        }

        // =========================================================
        // PHASE 2: SECRET INTERIOR DESCENT & MULTI-ROOM BRANCHING DUNGEON
        // =========================================================
        // The descent to the underground originates INSIDE the Central Keep (South interior wall of Room 0),
        // descending SOUTH underneath the Courtyard inside the castle perimeter.

        // Tier 1: Basement & Cellars (Y = floorY - 18)
        int descent1 = planner.attachDescent(0, Direction.SOUTH, WardenDepthTier.EARLY);
        int basementIdx = planner.attachTo(descent1, Direction.SOUTH, WardenRoomType.BASEMENT_HALL, WardenDepthTier.EARLY);
        
        if (basementIdx != -1) {
            // Multi-Room Branch 1: Basement Armory & Storage Vault Network (3 rooms)
            int b1a = planner.attachTo(basementIdx, Direction.WEST, WardenRoomType.COMBAT, WardenDepthTier.EARLY);
            if (b1a != -1) {
                int b1b = planner.attachTo(b1a, Direction.WEST, WardenRoomType.CORRIDOR, WardenDepthTier.EARLY);
                if (b1b != -1) {
                    planner.attachTo(b1b, Direction.NORTH, WardenRoomType.TREASURE, WardenDepthTier.EARLY);
                }
            }
        }

        int currentParent = (basementIdx != -1) ? basementIdx : descent1;

        // Tier 2: Ancient Crypt (Y = floorY - 36)
        int descent2 = planner.attachDescent(currentParent, Direction.EAST, WardenDepthTier.EARLY);
        int cryptIdx = planner.attachTo(descent2, Direction.EAST, WardenRoomType.CRYPT_HALL, WardenDepthTier.EARLY);

        if (cryptIdx != -1) {
            // Multi-Room Branch 2: Ancient Tomb Vault Network (3 rooms)
            int b2a = planner.attachTo(cryptIdx, Direction.NORTH, WardenRoomType.CORRIDOR, WardenDepthTier.EARLY);
            if (b2a != -1) {
                int b2b = planner.attachTo(b2a, Direction.NORTH, WardenRoomType.COMBAT, WardenDepthTier.EARLY);
                if (b2b != -1) {
                    planner.attachTo(b2b, Direction.EAST, WardenRoomType.TREASURE, WardenDepthTier.EARLY);
                }
            }
        }

        currentParent = (cryptIdx != -1) ? cryptIdx : descent2;

        // Tier 3: Underground Ancient Fortress (Y = floorY - 54)
        int descent3 = planner.attachDescent(currentParent, Direction.SOUTH, WardenDepthTier.MID);
        int fortressIdx = planner.attachTo(descent3, Direction.SOUTH, WardenRoomType.FORTRESS_HALL, WardenDepthTier.MID);

        if (fortressIdx != -1) {
            // Multi-Room Branch 3: Fortress Garrison & Treasury Network (3 rooms)
            int b3a = planner.attachTo(fortressIdx, Direction.WEST, WardenRoomType.COMBAT, WardenDepthTier.MID);
            if (b3a != -1) {
                int b3b = planner.attachTo(b3a, Direction.NORTH, WardenRoomType.CORRIDOR, WardenDepthTier.MID);
                if (b3b != -1) {
                    planner.attachTo(b3b, Direction.WEST, WardenRoomType.TREASURE, WardenDepthTier.MID);
                }
            }
        }

        currentParent = (fortressIdx != -1) ? fortressIdx : descent3;

        // Tier 4: Deep Caverns Bridge & Chasm (Y = floorY - 72)
        int descent4 = planner.attachDescent(currentParent, Direction.WEST, WardenDepthTier.MID);
        int cavernIdx = planner.attachTo(descent4, Direction.WEST, WardenRoomType.CAVERN_CHASM, WardenDepthTier.MID);

        if (cavernIdx != -1) {
            // Multi-Room Branch 4: Cavern Overlook Network (2 rooms)
            int b4a = planner.attachTo(cavernIdx, Direction.NORTH, WardenRoomType.CORRIDOR, WardenDepthTier.MID);
            if (b4a != -1) {
                planner.attachTo(b4a, Direction.NORTH, WardenRoomType.COMBAT, WardenDepthTier.MID);
            }
        }

        currentParent = (cavernIdx != -1) ? cavernIdx : descent4;

        // Tier 5: Warden Containment Complex (Y = floorY - 90)
        int descent5 = planner.attachDescent(currentParent, Direction.SOUTH, WardenDepthTier.DEEP);
        int complexIdx = planner.attachTo(descent5, Direction.SOUTH, WardenRoomType.WARDEN_COMPLEX, WardenDepthTier.DEEP);

        if (complexIdx != -1) {
            // Multi-Room Branch 5: Containment Laboratory Network (2 rooms)
            int b5a = planner.attachTo(complexIdx, Direction.EAST, WardenRoomType.COMBAT, WardenDepthTier.DEEP);
            if (b5a != -1) {
                planner.attachTo(b5a, Direction.NORTH, WardenRoomType.TREASURE, WardenDepthTier.DEEP);
            }
        }

        currentParent = (complexIdx != -1) ? complexIdx : descent5;

        // Tier 6: Abyssal Boss Arena (Y = floorY - 108)
        int descent6 = planner.attachDescent(currentParent, Direction.SOUTH, WardenDepthTier.BOSS);
        planner.attachTo(descent6, Direction.SOUTH, WardenRoomType.ABYSSAL_ARENA, WardenDepthTier.BOSS);

        WardenDepthsLayout layout = planner.build();
        requireBossTerminus(layout);
        return layout;
    }

    private static void requireBossTerminus(WardenDepthsLayout layout) {
        WardenDepthsLayout.Room arena = layout.bossRoom();

        if (arena.type() != WardenRoomType.BOSS && arena.type() != WardenRoomType.ABYSSAL_ARENA) {
            throw new IllegalStateException("Warden Depths must end at the boss arena, ended at " + arena.type());
        }
        if (arena.exit() != null) {
            throw new IllegalStateException("Warden Depths boss arena must be terminal, has exit " + arena.exit());
        }
        if (arena.doorways().isEmpty()) {
            throw new IllegalStateException("Warden Depths boss arena must be connected to the path");
        }
    }

    /** Turns a plan into structure pieces. Makes no random calls. */
    public static void assemble(StructurePiecesBuilder builder, WardenDepthsLayout layout) {
        List<WardenDepthsLayout.Room> rooms = layout.rooms();
        for (int i = 0; i < rooms.size(); i++) {
            builder.addPiece(new WardenDepthsPiece(i, rooms.get(i)));
        }
    }

    /**
     * Anchor-based layout planner that structures rooms around explicit topological connections,
     * maintaining 100% door alignment and 3D collision safety.
     */
    private static final class Planner {

        private final RandomSource random;
        private final List<WardenRoomType> types = new ArrayList<>();
        private final List<WardenDepthTier> tiers = new ArrayList<>();
        private final List<BoundingBox> boxes = new ArrayList<>();
        private final List<EnumSet<Direction>> roomDoorways = new ArrayList<>();
        private final List<Direction> roomExits = new ArrayList<>();
        private final int anchorY;
        private int currentFloorY;

        Planner(RandomSource random, BlockPos anchor) {
            this.random = random;
            this.anchorY = anchor.getY();
            this.currentFloorY = anchor.getY();

            // Central Keep (Room Index 0)
            WardenRoomType keep = WardenRoomType.SURFACE_KEEP;
            int width = keep.rollCross(random);
            int depth = keep.rollLength(random);

            this.types.add(keep);
            this.tiers.add(WardenDepthTier.ENTRANCE);
            this.boxes.add(new BoundingBox(anchor.getX(), this.anchorY, anchor.getZ(),
                    anchor.getX() + width - 1, this.anchorY + keep.height() - 1, anchor.getZ() + depth - 1));
            this.roomDoorways.add(EnumSet.noneOf(Direction.class));
            this.roomExits.add(null);
        }

        int attachTo(int parentIdx, Direction dir, WardenRoomType type, WardenDepthTier tier) {
            if (parentIdx < 0 || parentIdx >= this.boxes.size()) {
                return -1;
            }

            int cross = type.rollCross(this.random);
            int length = type.rollLength(this.random);
            int y0 = (tier == WardenDepthTier.ENTRANCE) ? this.anchorY : this.currentFloorY;
            int y1 = y0 + type.height() - 1;

            BoundingBox parentBox = this.boxes.get(parentIdx);
            BoundingBox candidate = attach(parentBox, dir, cross, length, y0, y1);

            if (collides(this.boxes, candidate)) {
                return -1; // Omit conflicting optional rooms
            }

            int newIdx = this.boxes.size();
            this.types.add(type);
            this.tiers.add(tier);
            this.boxes.add(candidate);
            this.roomDoorways.add(EnumSet.noneOf(Direction.class));
            this.roomExits.add(null);

            // Register reciprocal doorway connection
            this.roomDoorways.get(parentIdx).add(dir);
            this.roomDoorways.get(newIdx).add(dir.getOpposite());
            this.roomExits.set(parentIdx, dir);

            return newIdx;
        }

        int attachDescent(int parentIdx, Direction dir, WardenDepthTier targetTier) {
            WardenRoomType type = WardenRoomType.DESCENT;
            int cross = type.rollCross(this.random);
            int length = type.rollLength(this.random);

            // DESCENT piece spans from upper floor level down to target floor level (FLOOR_DROP = 18)
            int y0 = this.currentFloorY - WardenDepthTier.FLOOR_DROP;
            int y1 = this.currentFloorY + type.height() - 1;

            BoundingBox parentBox = this.boxes.get(parentIdx);
            BoundingBox candidate = attach(parentBox, dir, cross, length, y0, y1);

            int newIdx = this.boxes.size();
            this.types.add(type);
            this.tiers.add(targetTier);
            this.boxes.add(candidate);
            this.roomDoorways.add(EnumSet.noneOf(Direction.class));
            this.roomExits.add(dir); // DESCENT exit direction

            // Register reciprocal doorways
            this.roomDoorways.get(parentIdx).add(dir);
            this.roomDoorways.get(newIdx).add(dir.getOpposite());
            this.roomExits.set(parentIdx, dir);

            // Advance working floor cursor down by FLOOR_DROP
            this.currentFloorY -= WardenDepthTier.FLOOR_DROP;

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

            return new WardenDepthsLayout(List.copyOf(rooms));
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
