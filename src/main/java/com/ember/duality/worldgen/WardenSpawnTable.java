package com.ember.duality.worldgen;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

import java.util.List;

/**
 * The numbers behind Warden Depths combat rooms: which mobs a tier can field, how many of them, and
 * how many are raised to elite.
 * <p>
 * This is the tuning seam. Difficulty changes belong here, and nothing in this class is consulted
 * while planning or building rooms — so the worldgen side never has to change alongside it.
 * <p>
 * Rosters are vanilla mob types on purpose. Duality has no hostile entities of its own; its mob
 * identity comes from the rarity and elite systems layered on top, which
 * {@link WardenDepthsCombatTracker} routes these spawns through.
 * <p>
 * Not every type here has an elite profile registered — {@code WITHER_SKELETON} has none — so a room's
 * champions are chosen among the types that do rather than among the first mobs rolled. That choice lives
 * in {@link WardenDepthsSpawner}, which is the only place that knows which mobs it actually placed.
 * <p>
 * Weighting is by repetition: a type listed twice is drawn twice as often as one listed once, which keeps
 * {@link Wave#pick} a flat draw and the rosters readable as the composition of a room.
 */
public final class WardenSpawnTable {

    /** What one combat room of a tier fields. */
    public record Wave(List<EntityType<? extends Mob>> roster, int minCount, int maxCount, int champions) {

        public int rollCount(RandomSource random) {
            return random.nextIntBetweenInclusive(this.minCount, this.maxCount);
        }

        public EntityType<? extends Mob> pick(RandomSource random) {
            return this.roster.get(random.nextInt(this.roster.size()));
        }
    }

    /**
     * The cathedral's garrison: the castle's fallen host, standing between the player and the surface boss.
     * <p>
     * The largest wave in the dungeon by some distance, because the cathedral is the largest room and a
     * handful of mobs scattered across a nave forty blocks wide reads as an empty church rather than as an
     * occupied one. Zombies dominate — over half the roster — with the mix kept deliberately narrow: the
     * garrison should read as one host, not as a menagerie.
     * <p>
     * No creepers. The cathedral is where the surface boss is fought, and an arena that rearranges itself
     * mid-fight is not the encounter this room was built for.
     */
    private static final Wave ENTRANCE_WAVE = new Wave(
            List.of(EntityType.ZOMBIE, EntityType.ZOMBIE, EntityType.ZOMBIE, EntityType.ZOMBIE, EntityType.ZOMBIE,
                    EntityType.SKELETON, EntityType.SKELETON,
                    EntityType.VINDICATOR,
                    EntityType.SPIDER),
            10, 14, 2);

    private static final Wave EARLY_WAVE = new Wave(
            List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER),
            3, 4, 0);

    private static final Wave MID_WAVE = new Wave(
            List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.WITCH),
            4, 5, 1);

    private static final Wave DEEP_WAVE = new Wave(
            List.of(EntityType.SKELETON, EntityType.SPIDER, EntityType.VINDICATOR, EntityType.WITHER_SKELETON),
            5, 6, 2);

    /**
     * Tiers without a wave field nothing. That is the boss tier: its chamber holds the final boss, which
     * {@code WardenDepthsBossController} raises, and its gate holds nothing at all.
     * <p>
     * Corridors are empty for a different reason — {@code WardenRoomType.isCombatRoom()} never offers one to
     * be garrisoned — so nothing here needs to keep the spine clear.
     */
    private static final Wave NO_WAVE = new Wave(List.of(), 0, 0, 0);

    private WardenSpawnTable() {
    }

    /** The wave a combat room on {@code tier} fields. Never null; check {@link Wave#roster()} for empty. */
    public static Wave forTier(WardenDepthTier tier) {
        return switch (tier) {
            case ENTRANCE -> ENTRANCE_WAVE;
            case EARLY -> EARLY_WAVE;
            case MID -> MID_WAVE;
            case DEEP -> DEEP_WAVE;
            default -> NO_WAVE;
        };
    }
}
