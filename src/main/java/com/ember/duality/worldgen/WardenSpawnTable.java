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
 * {@link WardenDepthsCombatTracker} routes these spawns through. Every type listed here has at least
 * one profile in {@code EliteRegistry}, so a champion always has something to become.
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

    private static final Wave EARLY_WAVE = new Wave(
            List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER),
            3, 4, 0);

    private static final Wave MID_WAVE = new Wave(
            List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.WITCH),
            4, 5, 1);

    private static final Wave DEEP_WAVE = new Wave(
            List.of(EntityType.SKELETON, EntityType.SPIDER, EntityType.VINDICATOR, EntityType.WITHER_SKELETON),
            5, 6, 2);

    /** Tiers without a wave field nothing. Keeps the entrance, corridors and the boss floor empty. */
    private static final Wave NO_WAVE = new Wave(List.of(), 0, 0, 0);

    private WardenSpawnTable() {
    }

    /** The wave a combat room on {@code tier} fields. Never null; check {@link Wave#roster()} for empty. */
    public static Wave forTier(WardenDepthTier tier) {
        return switch (tier) {
            case EARLY -> EARLY_WAVE;
            case MID -> MID_WAVE;
            case DEEP -> DEEP_WAVE;
            default -> NO_WAVE;
        };
    }
}
