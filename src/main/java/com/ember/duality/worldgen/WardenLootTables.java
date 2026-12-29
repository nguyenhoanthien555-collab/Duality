package com.ember.duality.worldgen;

import com.ember.duality.Duality;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Which loot table a Warden Depths room's chest draws from, and the seed it draws with.
 * <p>
 * Reward tiers are the progression tiers: one table per {@link WardenDepthTier} that holds content, so a
 * room's rewards follow the same depth model as its mobs and nothing new has to be recorded on the piece.
 * The tables themselves are data — {@code data/duality/loot_tables/chests/warden_depths/} — so weights,
 * pool counts and drop chances are tuned there without touching dungeon generation. This class only maps
 * a tier to a table id.
 * <p>
 * Counterpart to {@link WardenSpawnTable}: that one decides what a room fights, this one what it pays.
 */
public final class WardenLootTables {

    /** Early-floor rewards: dungeon staples with a light chance at Duality crafting material. */
    public static final ResourceLocation COMMON = table("common");
    /** Mid-floor rewards: better vanilla stock, artifact cores, a real shot at refined material. */
    public static final ResourceLocation DEEP = table("deep");
    /** Deep-floor rewards: relic fragments, cores, and a chance at a finished artifact or relic. */
    public static final ResourceLocation RARE = table("rare");
    /** Boss-area vault rewards: dark artifacts, relics, abyssal essence, and endgame materials (distinct from the dragon's trophy drops). */
    public static final ResourceLocation BOSS = table("boss");

    /** Mixed into the room origin so adjacent rooms do not draw near-identical sequences. */
    private static final long SEED_MIX = 0x9E3779B97F4A7C15L;

    private WardenLootTables() {
    }

    private static ResourceLocation table(String name) {
        return new ResourceLocation(Duality.MOD_ID, "chests/warden_depths/" + name);
    }

    /**
     * The table a room of {@code tier} rewards from, or null for a tier that holds no rewards.
     * A null answer is the signal not to place a chest at all.
     *
     * <p>The table names sit one rung ahead of the tier names — MID draws {@code deep}, DEEP draws
     * {@code rare} — so this mapping reads like an off-by-one and is not one. Verified against the table
     * contents: {@code common} is dungeon staples, {@code deep} is refined material and artifact cores,
     * {@code rare} is elemental/divine cores with a shot at a finished relic, {@code boss} is the dark
     * dungeon vault hoard (essences, netherite, echo shards, and abyssal artifacts/relics — distinct
     * from the Warden Dragon's trophy drop table). That is four ascending bands across four ascending
     * tiers, correctly paired. Aligning the names would mean renaming the loot table files, which
     * changes their resource ids, so the offset is documented here instead of "corrected" into a real bug.
     */
    public static ResourceLocation forTier(WardenDepthTier tier) {
        return switch (tier) {
            case EARLY -> COMMON;
            case MID -> DEEP;
            case DEEP -> RARE;
            case BOSS -> BOSS;
            default -> null;
        };
    }

    /**
     * Random for placing and seeding a room's chest, fixed by the room's own origin.
     * <p>
     * A room's piece is post-processed once per chunk it touches, each pass carrying a different chunk
     * random. Deriving from the origin instead keeps the chest in one spot with one loot seed however the
     * chunks are written, which is what stops a room that straddles a border from being paid twice.
     */
    public static RandomSource rewardRandom(BoundingBox room) {
        long origin = new BlockPos(room.minX(), room.minY(), room.minZ()).asLong();
        return RandomSource.create(origin * SEED_MIX);
    }
}
