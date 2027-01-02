package com.ember.duality.mob.rarity;

import com.ember.duality.Duality;
import com.ember.duality.alignment.Affinity;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.registry.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Materialises rarity-tier loot when a rarity-tagged mob dies. This is the sole authority for
 * turning a rarity or elite kill into real {@link ItemStack}s — the presentation-only Loot
 * Framework that once mirrored these drops (describing them but never spawning them) was removed
 * on 2026-09-28, so nothing else on the common side answers a mob death with an item.
 *
 * <p><strong>What it hooks.</strong> There is exactly one Forge event designed for this —
 * {@link LivingDropsEvent} — and this is its only subscriber in the mod. It reads the rarity
 * already stored on the entity by {@code MobRarityManager} and appends stacks to the drop list the
 * game is about to spawn. It does not touch boss loot ({@code BossManager} spawns those signature
 * items directly) nor the Global Loot Modifiers (which target chests, not mobs).
 *
 * <p><strong>Every tier drops.</strong> Design Bible 10 §5.1 asks that a kill always be a record:
 * Common and Uncommon now yield the starter artifacts and low-tier relics at modest odds, Rare
 * through Epic yield materials and essences, and the two apex tiers yield equippable artifacts and
 * relics. There is no junk rung — the bottom of the ladder drops real, if basic, gear.
 *
 * <p><strong>Chance bands and the apex guarantee.</strong> Each tier has a minimum and maximum
 * chance; the actual chance scales across that band with the killer's Looting level (0..III). The
 * two apex tiers are special (Design Bible 10 §5.2): a Legendary or Godlike kill always yields at
 * least one guaranteed signature piece from its pool, and Looting then scales how many extra rolls
 * land on top. Every drop is player-kill gated, so rarity loot rewards the fight rather than
 * farming fall damage or mob-on-mob kills.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class MobRarityLoot {

    /** Starter artifacts — the Common band. Basic gear, the bottom rung of the ladder. */
    private static final List<RegistryObject<Item>> COMMON_POOL = List.of(
            ModItems.DAWN_EMBER, ModItems.PILGRIMS_CHARM, ModItems.ASHEN_CINDER,
            ModItems.GRAVE_TOKEN, ModItems.TWIN_COIN, ModItems.EQUINOX_COMPASS,
            ModItems.SUNBEAD_ROSARY, ModItems.SEXTONS_FILE
    );

    /** Low-tier relics and upper starters — the Uncommon band. */
    private static final List<RegistryObject<Item>> UNCOMMON_POOL = List.of(
            ModItems.KINDLED_WICK, ModItems.MORNING_CENSER, ModItems.UMBRA_MOTE,
            ModItems.DIRGE_BELL, ModItems.LEVEL_STONE, ModItems.WAYFARERS_KNOT,
            ModItems.RELIQUARY_CANDLE, ModItems.GRAVEWAKE_CENSER, ModItems.CONCORD_SEAL
    );

    /** Common-tier crafting materials — the Rare band. */
    private static final List<RegistryObject<Item>> RARE_POOL = List.of(
            ModItems.LUNAR_DUST, ModItems.CHRONO_FRAGMENT, ModItems.AETHERIC_WEAVE,
            ModItems.TITANIUM_PLATE, ModItems.SOUL_INFUSED_LEATHER, ModItems.CELESTIAL_STRING,
            ModItems.RADIANT_CRYSTAL, ModItems.SACRED_ALLOY, ModItems.ANCIENT_MECHANISM
    );

    /** Higher-grade non-legendary materials and essences — the Epic band. */
    private static final List<RegistryObject<Item>> EPIC_POOL = List.of(
            ModItems.TITANIUM_PLATE, ModItems.SACRED_ALLOY, ModItems.RADIANT_CRYSTAL,
            ModItems.ANCIENT_MECHANISM, ModItems.SOUL_INFUSED_LEATHER, ModItems.ARTIFACT_CORE,
            ModItems.CORRUPTED_ESSENCE, ModItems.BLESSED_ESSENCE
    );

    /**
     * Legendary crafting materials — exclusively obtainable from crafting, boss kills,
     * or slaying normal mobs of LEGENDARY / GODLIKE rarity tier (never dungeon chests!).
     */
    private static final List<RegistryObject<Item>> LEGENDARY_MATERIAL_POOL = List.of(
            ModItems.SOLAR_ESSENCE, ModItems.VOID_SHARD, ModItems.CELESTIAL_INGOT,
            ModItems.ABYSSAL_FORGE_CORE, ModItems.PRISMATIC_GEM,
            ModItems.DIVINE_CORE, ModItems.CORRUPTED_CORE,
            ModItems.DUALITY_FRAGMENT, ModItems.ORIGIN_FRAGMENT, ModItems.ECLIPSE_FRAGMENT
    );

    /** Equippable artifacts — the Legendary band. */
    private static final List<RegistryObject<Item>> LEGENDARY_POOL = List.of(
            ModItems.SUNFIRE_EMBLEM, ModItems.VOID_HEART, ModItems.CELESTIAL_CHARM,
            ModItems.ABYSSAL_TALISMAN, ModItems.CHRONO_PENDANT, ModItems.AETHER_RING,
            ModItems.SHADOW_BAND, ModItems.SOUL_GEM, ModItems.HOLY_CREST,
            ModItems.DARK_AMULET, ModItems.RELIC_FRAGMENT,
            ModItems.LIGHTNING_ORB, ModItems.FROST_CRYSTAL
    );

    /** Relics and apex artifacts — the Godlike band (boss-craftable capstones excluded). */
    private static final List<RegistryObject<Item>> GODLIKE_POOL = List.of(
            ModItems.RELIC_OF_SOL, ModItems.RELIC_OF_LUNA, ModItems.RELIC_OF_AETHER,
            ModItems.RELIC_OF_ABYSS, ModItems.RELIC_OF_TIME, ModItems.RELIC_OF_WAR,
            ModItems.RELIC_OF_STORMS, ModItems.RELIC_OF_FROST, ModItems.RELIC_OF_FLAMES,
            ModItems.RELIC_OF_BLOOD, ModItems.RELIC_OF_LIGHTNING, ModItems.RELIC_OF_SHADOWS,
            ModItems.EQUINOX_CROWN, ModItems.TITAN_CORE, ModItems.PHANTOM_MIRROR,
            ModItems.RELIC_OF_PEACE
    );

    private MobRarityLoot() {}

    /**
     * Delegates to {@link MobRarityRollCalculator#isBossExclusiveItem(ResourceLocation)} so
     * random rarity mobs never roll boss-exclusive items.
     */
    static boolean isBossExclusiveItem(ResourceLocation itemId) {
        return MobRarityRollCalculator.isBossExclusiveItem(itemId);
    }

    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) return;
        if (!MobRarityManager.hasRarity(entity)) return;

        // Every rarity-tagged mob can drop now — Common and Uncommon included. The old
        // "Rare or better" gate was the hole that left the bottom two tiers dropping nothing.
        MobRarity rarity = MobRarityManager.getRarity(entity);

        // Player-kill gated: rarity loot is a reward for the fight, not a farmable
        // by-product of fall damage, cacti, or mob-on-mob kills.
        if (!(event.getSource().getEntity() instanceof ServerPlayer)) return;

        List<RegistryObject<Item>> pool = filterByOrigin(
                filterOutBossExclusives(poolFor(rarity)), originAffinity(entity));
        if (pool.isEmpty()) return;

        int looting = event.getLootingLevel();
        double chance = chanceFor(rarity, looting);
        RandomSource random = entity.getRandom();
        int dropped;

        if (rarity.isAtLeast(MobRarity.LEGENDARY)) {
            // Guaranteed signature Legendary Material drop for LEGENDARY (1x) and GODLIKE (1-2x) mobs,
            // plus one guaranteed artifact/relic piece from the tier pool.
            List<RegistryObject<Item>> matPool = filterByOrigin(
                    filterOutBossExclusives(LEGENDARY_MATERIAL_POOL), originAffinity(entity));
            dropped = 0;
            if (!matPool.isEmpty()) {
                addDrop(event, entity, new ItemStack(matPool.get(random.nextInt(matPool.size())).get()));
                dropped++;
                if (rarity == MobRarity.GODLIKE && random.nextDouble() < 0.65) {
                    addDrop(event, entity, new ItemStack(matPool.get(random.nextInt(matPool.size())).get()));
                    dropped++;
                }
            }
            addDrop(event, entity, new ItemStack(pool.get(random.nextInt(pool.size())).get()));
            dropped++;
            int extras = rollCount(rarity);
            for (int i = 0; i < extras; i++) {
                if (random.nextDouble() >= chance) continue;
                addDrop(event, entity, new ItemStack(pool.get(random.nextInt(pool.size())).get()));
                dropped++;
            }
        } else {
            // Common through Epic: a single chance-gated roll. Modest at the bottom, but never
            // nothing — the band's minimum is what a plain kill is worth, its maximum what
            // Looting III earns.
            if (random.nextDouble() >= chance) return;
            addDrop(event, entity, new ItemStack(pool.get(random.nextInt(pool.size())).get()));
            dropped = 1;
        }

        Duality.LOGGER.debug("Rarity loot: {} dropped {}x from {} pool (looting={}, chance={})",
                entity.getType().getDescriptionId(), dropped, rarity, looting, chance);
    }

    /** Chance band per tier, scaled across the band by Looting (0..3). */
    private static double chanceFor(MobRarity rarity, int looting) {
        double[] band = switch (rarity) {
            case COMMON -> new double[]{0.008, 0.025};
            case UNCOMMON -> new double[]{0.02, 0.06};
            case RARE -> new double[]{0.06, 0.18};
            case EPIC -> new double[]{0.12, 0.28};
            case LEGENDARY -> new double[]{0.20, 0.38};
            case GODLIKE -> new double[]{0.25, 0.45};
        };
        double t = Math.min(1.0, Math.max(0, looting) / 3.0);
        return band[0] + (band[1] - band[0]) * t;
    }

    private static List<RegistryObject<Item>> poolFor(MobRarity rarity) {
        return switch (rarity) {
            case COMMON -> COMMON_POOL;
            case UNCOMMON -> UNCOMMON_POOL;
            case RARE -> RARE_POOL;
            case EPIC -> EPIC_POOL;
            case LEGENDARY -> LEGENDARY_POOL;
            case GODLIKE -> GODLIKE_POOL;
        };
    }

    private static int rollCount(MobRarity rarity) {
        return switch (rarity) {
            case LEGENDARY -> 1;
            case GODLIKE -> 1;
            default -> 1;
        };
    }

    private static List<RegistryObject<Item>> filterOutBossExclusives(List<RegistryObject<Item>> pool) {
        List<RegistryObject<Item>> allowed = new ArrayList<>(pool.size());
        for (RegistryObject<Item> item : pool) {
            if (!isBossExclusiveItem(item.getId())) {
                allowed.add(item);
            }
        }
        return allowed;
    }

    /**
     * Append a stack to the drop list rather than spawning it directly, so it flows through the
     * same path as vanilla drops — keepInventory, drop collection, and other mods' handlers all
     * still see it.
     */
    private static void addDrop(LivingDropsEvent event, LivingEntity entity, ItemStack stack) {
        ItemEntity drop = new ItemEntity(entity.level(),
                entity.getX(), entity.getY() + 0.5, entity.getZ(), stack);
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }

    /**
     * The alignment a mob's drops inherit from what it is. The Warden and the Warden Dragon are
     * creatures of the dark, so their hauls must not include Light relics - a saint's halo off a
     * thing of the abyss is the tonal miss the alignment economy exists to prevent. Every other mob
     * reads {@link Affinity#NEUTRAL}, which {@link #filterByOrigin} treats as no restriction.
     */
    private static Affinity originAffinity(LivingEntity entity) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (id != null && (id.equals(new ResourceLocation("minecraft", "warden"))
                || id.equals(new ResourceLocation(Duality.MOD_ID, "warden_dragon")))) {
            return Affinity.DARK;
        }
        return Affinity.NEUTRAL;
    }

    /**
     * Hands a dark creature its dark and neutral pieces, never its opposite polarity. A LIGHT or DARK
     * origin forbids the other pole; NEUTRAL and BALANCED origins restrict nothing and return the pool
     * untouched. If the filter would empty the pool - a tier that happens to hold only the forbidden
     * polarity - the full pool is handed back rather than dropping nothing, so origin filtering can
     * only narrow a haul, never erase it.
     */
    private static List<RegistryObject<Item>> filterByOrigin(
            List<RegistryObject<Item>> pool, Affinity origin) {
        if (origin != Affinity.LIGHT && origin != Affinity.DARK) {
            return pool;
        }
        Affinity forbidden = origin == Affinity.DARK ? Affinity.LIGHT : Affinity.DARK;
        List<RegistryObject<Item>> filtered = new ArrayList<>();
        for (RegistryObject<Item> item : pool) {
            if (AlignmentManager.affinityOf(item.getId()) != forbidden) {
                filtered.add(item);
            }
        }
        return filtered.isEmpty() ? pool : filtered;
    }
}
