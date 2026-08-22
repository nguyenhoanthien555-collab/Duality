package com.ember.duality.loot;

import com.ember.duality.element.ElementIds;
import com.ember.duality.item.ElementCharmTier;
import com.ember.duality.registry.ModItems;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Global Loot Modifier injecting <em>at most one</em> Element Charm into structure and chest loot pools.
 *
 * <p>One roll per chest, one Charm out of it. That invariant is the whole point of this class now, and it
 * is why the roll is a single {@code nextFloat()} whose <em>position</em> decides the rung rather than a
 * threshold test repeated per outcome. This modifier used to loop the seven elements and roll each one
 * independently at 1%: a ~6.79% chance that some Charm appeared, but also a ~2.0% chance of two or more
 * in the same chest and a non-zero chance of all seven, which reads to a player as the tier being common
 * rather than as luck. {@link AddOneOfModifier} already existed for exactly this shape and says the same
 * thing in its own javadoc; this modifier is not that class only because a Charm roll additionally has to
 * choose a <em>rung</em>, which is a weighted choice rather than a uniform one.
 *
 * <p>The single roll partitions {@code [0, 1)} into three outcomes, so they are mutually exclusive by
 * construction rather than by a later guard:
 * <ul>
 *   <li>{@code [0, 0.025)} — a Charm <em>above</em> Basic, its rung read off the position of the roll
 *       inside that slice against {@link ElementCharmTier#getChestLootWeight()};</li>
 *   <li>{@code [0.025, chance)} — a Basic Charm;</li>
 *   <li>{@code [chance, 1)} — nothing.</li>
 * </ul>
 * At the shipped {@code chance} of 0.075 that is 2.5% above Basic and 5% Basic, for a 7.5% chance that a
 * chest holds a Charm at all. {@link ElementCharmTier#chestLootTier} owns the arithmetic, because it is
 * the only part of this that a headless test can execute — {@code LootContext} and the item registry are
 * both unavailable outside a running game.
 *
 * <p>Masterwork weighs zero in that table and therefore cannot come out of a chest at any rate. It is
 * craft-only by design: {@code ElementCharmUpgradeRecipe} is the sole route to it, up a ladder that costs
 * ten Greater Essences, a Prismatic Gem and a Titanium Plate from Basic.
 *
 * <p>Light and Darkness are deliberately absent from the element pool. They are the only two Charms
 * registered at EPIC rarity and the only two whose skills are not element-typed, and having them in a
 * generic chest pool meant the two rarest Charms had exactly the same acquisition story as Fire. They are
 * boss-exclusive — the Ender Dragon always yields the Light Charm and the Wither always yields the
 * Darkness Charm, through {@code light_charm_dragon} and {@code darkness_charm_wither}.
 */
public class AddElementCharmsModifier extends LootModifier {

    public static final Codec<AddElementCharmsModifier> CODEC = RecordCodecBuilder.create(inst ->
            codecStart(inst)
                    .and(Codec.FLOAT.fieldOf("chance").forGetter(m -> m.chance))
                    .apply(inst, AddElementCharmsModifier::new));

    /**
     * Total probability that one chest roll yields a Charm of any rung, above-Basic slice included.
     *
     * <p>Not a per-element rate and not a per-rung rate. It is the whole budget the single roll spends,
     * which is what makes "at most one Charm" a property of the number rather than of the loop that used
     * to consume it.
     */
    private final float chance;

    /**
     * The seven elements whose Charms a chest can hold, in {@code ModItems} registration order.
     *
     * <p>Element ids rather than Basic items, because the rung is chosen before the item is: the roll can
     * land on any of the four lower rungs and the ladder for each element is looked up by
     * {@link ModItems#getCharmVariant}, which is the same authority the upgrade recipe walks.
     */
    private static final List<ResourceLocation> ELEMENTS = List.of(
            ElementIds.WATER,
            ElementIds.FIRE,
            ElementIds.ICE,
            ElementIds.LIGHTNING,
            ElementIds.EARTH,
            ElementIds.NATURE,
            ElementIds.WIND
    );

    public AddElementCharmsModifier(LootItemCondition[] conditions, float chance) {
        super(conditions);
        this.chance = chance;
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        ResourceLocation tableId = context.getQueriedLootTableId();

        // Container tables only, matched on the "chests/" directory rather than on the word chest
        // appearing anywhere in the path. A substring test also matched minecraft:blocks/chest — the table
        // queried when a chest BLOCK is broken — so placing and breaking a crafted chest rolled the charm
        // pool, an unlimited farm from eight planks for items the design gates behind structure loot.
        // blocks/trapped_chest and blocks/ender_chest were matched the same way.
        //
        // Every vanilla container table lives under chests/ (chests/simple_dungeon, chests/end_city_treasure,
        // chests/bastion_treasure, ...) and so do this mod's own: duality:chests/warden_depths/{common,rare,
        // deep,boss}. The separate warden_depths clause this replaces was therefore redundant as well.
        if (tableId == null || !tableId.getPath().startsWith("chests/")) {
            return generatedLoot;
        }

        RandomSource random = context.getRandom();

        // The one and only roll. Its position inside the budget decides the rung as well as whether
        // anything drops at all, so there is no second draw that could contribute a second Charm, and no
        // ordering in which two rungs both succeed.
        ElementCharmTier tier = ElementCharmTier.chestLootTier(random.nextFloat(), this.chance);
        if (tier == null) {
            return generatedLoot;
        }

        // Which element is a separate, uniform choice: it cannot change how many Charms drop, only which
        // one, so it is drawn after the outcome has already been fixed at exactly one.
        Item charm = ModItems.getCharmVariant(ELEMENTS.get(random.nextInt(ELEMENTS.size())), tier);
        if (charm != null) {
            generatedLoot.add(new ItemStack(charm));
        }

        return generatedLoot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
