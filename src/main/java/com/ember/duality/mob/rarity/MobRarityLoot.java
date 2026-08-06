package com.ember.duality.mob.rarity;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

/**
 * Materialises rarity-tier loot when a rarity-tagged mob dies.
 *
 * <p><strong>Why this class exists.</strong> Before Sprint 36 nothing in the mod ever turned a
 * rarity or elite kill into an actual {@link ItemStack}. {@code MobRarityEvents.onMobDeath} only
 * credited souls; {@code EliteManager} posted {@code EliteDefeated}, which reached
 * {@code LootManager.generateFromTags} and produced {@code LootResult} objects — but every
 * subscriber of {@code LootEvents.LootGenerated} is presentation-only (sound, VFX, UI, client
 * router), and {@code LootDefinition} carries no item identity at all. The entire pipeline could
 * describe a drop but never spawn one. Meanwhile no {@code LivingDropsEvent} subscriber existed
 * anywhere in the codebase, and the 35 Global Loot Modifiers all target chests rather than mobs.
 * The result players saw: a Godlike Zombie dropped nothing but vanilla Rotten Flesh.
 *
 * <p>This is the missing link, and deliberately the smallest one that closes the gap: it hooks the
 * single Forge event designed for exactly this, reads the rarity already stored on the entity, and
 * appends stacks to the drop list the game is about to spawn. It does not replace, duplicate or
 * reroute the existing Loot Framework — that framework remains the authority for boss and
 * tag-driven loot, and its presentation events are untouched.
 *
 * <p><strong>Drop chance bands.</strong> Each tier has a minimum and maximum chance; the actual
 * chance scales across that band with the killer's Looting level. Rare therefore drops nothing
 * without Looting and reaches its ceiling at Looting III, which is what makes the bottom of the
 * band meaningful rather than dead config.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class MobRarityLoot {

    /** Common-tier crafting materials — the Rare band. */
    private static final List<RegistryObject<Item>> RARE_POOL = List.of(
            ModItems.LUNAR_DUST, ModItems.CHRONO_FRAGMENT, ModItems.AETHERIC_WEAVE,
            ModItems.TITANIUM_PLATE, ModItems.SOUL_INFUSED_LEATHER, ModItems.CELESTIAL_STRING,
            ModItems.RADIANT_CRYSTAL, ModItems.SACRED_ALLOY, ModItems.ANCIENT_MECHANISM
    );

    /** Higher-grade materials and essences — the Epic band. */
    private static final List<RegistryObject<Item>> EPIC_POOL = List.of(
            ModItems.SOLAR_ESSENCE, ModItems.VOID_SHARD, ModItems.CELESTIAL_INGOT,
            ModItems.ABYSSAL_FORGE_CORE, ModItems.PRISMATIC_GEM, ModItems.ARTIFACT_CORE,
            ModItems.CORRUPTED_ESSENCE, ModItems.BLESSED_ESSENCE
    );

    /** Equippable artifacts — the Legendary band. */
    private static final List<RegistryObject<Item>> LEGENDARY_POOL = List.of(
            ModItems.SUNFIRE_EMBLEM, ModItems.VOID_HEART, ModItems.CELESTIAL_CHARM,
            ModItems.ABYSSAL_TALISMAN, ModItems.CHRONO_PENDANT, ModItems.AETHER_RING,
            ModItems.SHADOW_BAND, ModItems.SOUL_GEM, ModItems.HOLY_CREST,
            ModItems.DARK_AMULET, ModItems.RELIC_FRAGMENT
    );

    /** Relics and apex artifacts — the Godlike band. */
    private static final List<RegistryObject<Item>> GODLIKE_POOL = List.of(
            ModItems.RELIC_OF_SOL, ModItems.RELIC_OF_LUNA, ModItems.RELIC_OF_AETHER,
            ModItems.RELIC_OF_ABYSS, ModItems.RELIC_OF_TIME, ModItems.RELIC_OF_WAR,
            ModItems.RELIC_OF_STORMS, ModItems.RELIC_OF_FROST, ModItems.RELIC_OF_FLAMES,
            ModItems.RELIC_OF_BLOOD, ModItems.RELIC_OF_LIGHTNING, ModItems.RELIC_OF_SHADOWS,
            ModItems.EQUINOX_CROWN, ModItems.TITAN_CORE, ModItems.PHANTOM_MIRROR
    );

    private MobRarityLoot() {}

    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) return;
        if (!MobRarityManager.hasRarity(entity)) return;

        MobRarity rarity = MobRarityManager.getRarity(entity);
        if (!rarity.isAtLeast(MobRarity.RARE)) return;

        // Player-kill gated: rarity loot is a reward for the fight, not a farmable
        // by-product of fall damage, cacti, or mob-on-mob kills.
        if (!(event.getSource().getEntity() instanceof ServerPlayer)) return;

        int looting = event.getLootingLevel();
        List<RegistryObject<Item>> pool = poolFor(rarity);
        if (pool.isEmpty()) return;

        double chance = chanceFor(rarity, looting);
        RandomSource random = entity.getRandom();
        if (random.nextDouble() >= chance) return;

        // Higher tiers roll more than one item so a Godlike kill reads as a haul.
        int rolls = rollCount(rarity);
        for (int i = 0; i < rolls; i++) {
            Item item = pool.get(random.nextInt(pool.size())).get();
            addDrop(event, entity, new ItemStack(item));
        }

        Duality.LOGGER.debug("Rarity loot: {} dropped {}x from {} pool (looting={}, chance={})",
                entity.getType().getDescriptionId(), rolls, rarity, looting, chance);
    }

    /** Chance band per tier, scaled across the band by Looting (0..3). */
    private static double chanceFor(MobRarity rarity, int looting) {
        double[] band = switch (rarity) {
            case RARE -> new double[]{0.00, 0.45};
            case EPIC -> new double[]{0.20, 0.45};
            case LEGENDARY -> new double[]{0.45, 0.60};
            case GODLIKE -> new double[]{0.50, 0.60};
            default -> null;
        };
        if (band == null) return 0.0;
        double t = Math.min(1.0, Math.max(0, looting) / 3.0);
        return band[0] + (band[1] - band[0]) * t;
    }

    private static List<RegistryObject<Item>> poolFor(MobRarity rarity) {
        return switch (rarity) {
            case RARE -> RARE_POOL;
            case EPIC -> EPIC_POOL;
            case LEGENDARY -> LEGENDARY_POOL;
            case GODLIKE -> GODLIKE_POOL;
            default -> List.of();
        };
    }

    private static int rollCount(MobRarity rarity) {
        return switch (rarity) {
            case LEGENDARY -> 2;
            case GODLIKE -> 3;
            default -> 1;
        };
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
}
