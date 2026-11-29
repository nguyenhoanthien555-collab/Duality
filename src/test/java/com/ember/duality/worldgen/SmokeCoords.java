package com.ember.duality.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.io.PrintWriter;
import java.util.List;

/**
 * Dumps the planned layout of a real dungeon so a running server can be probed at the exact
 * coordinates the planner intends. Not an assertion — a coordinate source for the manual
 * worldgen smoke test.
 */
public class SmokeCoords {

    @Test
    public void dump() throws Exception {
        long levelSeed = 4815162342L;
        ChunkPos found = new ChunkPos(-640 >> 4, -1536 >> 4);

        try (PrintWriter out = new PrintWriter("build/reports/smoke_coords.txt", "UTF-8")) {
            out.println("locateShard=" + found);
            List<ChunkPos> owners = WardenDepthsSiting.dungeonsReaching(levelSeed, found);
            out.println("dungeonsReachingThatShard=" + owners);
            if (owners.isEmpty()) return;

            ChunkPos dungeon = owners.get(0);
            long layoutSeed = WardenDepthsSiting.layoutSeed(levelSeed, dungeon);
            // Plan at Y=0 so every printed Y is an offset from the real anchor Y.
            WardenDepthsLayout layout = WardenDepthsGenerator.plan(layoutSeed,
                    new BlockPos(dungeon.getMinBlockX(), 0, dungeon.getMinBlockZ()));
            out.printf("dungeonChunk=%s anchorXZ=(%d,%d) layoutSeed=%d rooms=%d%n",
                    dungeon, dungeon.getMinBlockX(), dungeon.getMinBlockZ(), layoutSeed, layout.rooms().size());
            BoundingBox all = layout.bounds();
            out.printf("footprintXZ=[%d..%d]x[%d..%d] chunkX=%d..%d chunkZ=%d..%d%n",
                    all.minX(), all.maxX(), all.minZ(), all.maxZ(),
                    all.minX() >> 4, all.maxX() >> 4, all.minZ() >> 4, all.maxZ() >> 4);

            out.println("# idx type tier shardX shardZ minX minYoff minZ maxX maxYoff maxZ doorways exit");
            for (int i = 0; i < layout.rooms().size(); i++) {
                WardenDepthsLayout.Room r = layout.rooms().get(i);
                BoundingBox b = r.bounds();
                ChunkPos shard = WardenDepthsSiting.shardFor(b);
                out.printf("%d %s %s %d %d %d %d %d %d %d %d %s %s%n",
                        i, r.type(), r.tier(), shard.x, shard.z,
                        b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ(),
                        r.doorways(), r.exit());
            }
        }
    }
}
