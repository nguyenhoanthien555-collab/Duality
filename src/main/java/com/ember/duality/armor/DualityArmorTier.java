package com.ember.duality.armor;

import com.ember.duality.Duality;
import com.ember.duality.alignment.DualityStateResolver.ResonantState;
import com.ember.duality.registry.ModItems;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.LazyLoadedValue;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.Ingredient;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * Every rung of the Duality armour ladder, and the single authority for its numbers.
 *
 * <p>The ladder, in order:
 * <pre>
 *   vanilla → GILDED → REINFORCED_IRON → REINFORCED_DIAMOND → REINFORCED_NETHERITE
 *           → CELESTIAL | EQUILIBRIUM | UNHOLY
 *           → HEAVY_CELESTIAL | HEAVY_EQUILIBRIUM | HEAVY_UNHOLY
 *           → ECLIPSE
 * </pre>
 * Eleven tiers, and Eclipse is the last one. There is no Eclipse II, no Heavy Eclipse, and nothing
 * above it: Eclipse being unique is the point of it.
 *
 * <p>Implements {@link ArmorMaterial} directly, the way vanilla's own {@code ArmorMaterials} enum does,
 * so a tier and its material are the same object and cannot drift apart.
 *
 * <h2>On the defence totals</h2>
 * Vanilla's {@code CombatRules.getDamageAfterAbsorb} clamps the armour term at 20 points, so the totals
 * above roughly 20 do <em>not</em> keep scaling linearly — Heavy's 42 and Eclipse's 84 are past the
 * clamp. That is deliberate and is why toughness climbs so much faster than defence up the ladder:
 * toughness is uncapped and is what actually separates the top tiers, exactly as vanilla already relies
 * on it to separate netherite from diamond. Do not "fix" the high defence values by lowering them to fit
 * under the clamp; they set the armour bar, the toughness and the set-level
 * {@link DualityArmorPassives#damageReduction()} do the scaling.
 */
public enum DualityArmorTier implements ArmorMaterial {

    // ===== LAYER 1: reinforced conventional plate. No alignment or elemental passives; modest full-set +Max Health on reinforced sets. =====
    //
    // Each of these four costs 24 blocks of its material, so each has to read as obviously worth
    // forging next to the vanilla set it replaces. The figures are chosen per tier rather than by one
    // shared multiplier, because a flat multiplier hands the cheapest tier the largest relative gain
    // and the most expensive tier the smallest — which is backwards.
    //
    //   tier                   armour        toughness     chest durability    enchantability
    //   gilded                 18 (gold 11)  1.5 (0.0)     29120 (gold 112)    22 (gold 25)
    //   reinforced_iron        24 (iron 15)  2.5 (0.0)     32800 (iron 240)    12 (iron 9)
    //   reinforced_diamond     29 (dia 20)   4.0 (2.0)     36480 (dia 528)     14 (dia 10)
    //   reinforced_netherite   33 (neth 20)  5.5 (3.0)     40000 (neth 592)    17 (neth 15)
    //
    // Durability gained over the vanilla counterpart rises in absolute terms along the ladder — +29008,
    // +32560, +35952, +39408 — so the later and more expensive forge is also the bigger jump. Gilded is the
    // one deliberate trade downwards: it keeps most of gold's enchantability but not all of it,
    // because gold's 25 is the highest in the game and gilded is a starter rung, not a specialist.
    //
    // Ceiling: reinforced_netherite stops below every Layer 2 set on all three axes — 33 against 37
    // armour, 5.5 against 6.5 toughness, 2500 against 2700 durability. Forging the best conventional
    // plate must not be a substitute for committing to a Duality state.

    /** Upgraded vanilla gold: gold's enchantability without gold's paper durability. */
    GILDED("gilded", ArmorAlignment.NONE, Rarity.COMMON, false, false,
            3, 7, 5, 3, 1.5f, 0.0f, 1820, 22,
            SoundEvents.ARMOR_EQUIP_GOLD, () -> Ingredient.of(Items.GOLD_INGOT),
            DualityArmorPassives.NONE),

    REINFORCED_IRON("reinforced_iron", ArmorAlignment.NONE, Rarity.COMMON, false, false,
            4, 9, 7, 4, 2.5f, 0.0f, 2050, 12,
            SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.of(Items.IRON_INGOT),
            new DualityArmorPassives(
                    0.0, 0.0, 0.0, 0.0,
                    0.0, 0f, 0, 0.0, 0f, 0.0, 0.0, false, false, 2.0)),

    REINFORCED_DIAMOND("reinforced_diamond", ArmorAlignment.NONE, Rarity.UNCOMMON, false, false,
            5, 11, 8, 5, 4.0f, 0.0f, 2280, 14,
            SoundEvents.ARMOR_EQUIP_DIAMOND, () -> Ingredient.of(Items.DIAMOND),
            new DualityArmorPassives(
                    0.0, 0.0, 0.0, 0.0,
                    0.0, 0f, 0, 0.0, 0f, 0.0, 0.0, false, false, 2.0)),

    /**
     * Reached through vanilla smithing rather than a block recipe, so the netherite economy stays the
     * one every other mod and every player already understands.
     */
    REINFORCED_NETHERITE("reinforced_netherite", ArmorAlignment.NONE, Rarity.RARE, true, false,
            6, 12, 9, 6, 5.5f, 0.1f, 2500, 17,
            SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.of(Items.NETHERITE_INGOT),
            new DualityArmorPassives(
                    0.0, 0.0, 0.0, 0.0,
                    0.0, 0f, 0, 0.0, 0f, 0.0, 0.0, false, false, 4.0)),

    // ===== LAYER 2: the three Duality states. =====

    /** Holy defence, protection, sustain. Modest sustain by design — a trickle, not a fountain. */
    CELESTIAL("celestial", ArmorAlignment.LIGHT, Rarity.RARE, true, true,
            7, 13, 10, 7, 7.0f, 0.15f, 2700, 18,
            SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.of(ModItems.BLESSED_ESSENCE.get()),
            new DualityArmorPassives(
                    0.15, 0.00,   // Light damage / Dark damage
                    0.20, 0.00,   // Light resistance / Dark resistance
                    0.07,         // all-damage reduction
                    1.0f, 50,     // 1 hp every 2.5s
                    0.00, 0f,     // no lifesteal
                    0.0,          // no attack bonus
                    0.0,          // no movement change
                    false, false,
                    6.0)),        // +6 Max Health

    /**
     * Versatility. Every individual figure here is weaker than the matching specialist figure on
     * Celestial or Unholy — that is the whole balance of the set, and it is why doing everything does
     * not make it the strongest armour in the game.
     */
    EQUILIBRIUM("equilibrium", ArmorAlignment.NEUTRAL, Rarity.RARE, true, true,
            7, 13, 10, 7, 6.5f, 0.10f, 2700, 18,
            SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.of(ModItems.PRISMATIC_GEM.get()),
            new DualityArmorPassives(
                    0.06, 0.06,   // both, and each below Celestial's 0.15 / Unholy's 0.15
                    0.10, 0.10,   // both, and each below the specialists' 0.20
                    0.06,
                    0f, 0,
                    0.00, 0f,
                    1.0,
                    0.06,         // light footwork is the versatile set's own perk
                    false, false,
                    6.0)),        // +6 Max Health

    /** Dark offence and sustain. Lifesteal is capped per strike so it cannot outrun incoming damage. */
    UNHOLY("unholy", ArmorAlignment.DARK, Rarity.RARE, true, true,
            7, 13, 10, 7, 7.0f, 0.15f, 2700, 18,
            SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.of(ModItems.CORRUPTED_ESSENCE.get()),
            new DualityArmorPassives(
                    0.00, 0.15,
                    0.00, 0.20,
                    0.07,
                    0f, 0,
                    0.10, 3.0f,   // 10% of melee dealt, at most 3 hp a swing
                    2.0,
                    0.0,
                    true, false,
                    6.0)),        // +6 Max Health

    // ===== LAYER 3: Heavy variants. Same identities, more of everything, and a real cost. =====
    //
    // HEAVY_MOVEMENT_PENALTY is written class-qualified below. The simple name would be an illegal
    // forward reference (JLS 8.3.3) because the field is declared after these constants — enum constants
    // must come first in the body — while the qualified form is resolved at compile time to the literal
    // because the field is a constant variable (JLS 13.1). Same value, and it stays declared next to the
    // ladder it belongs to.

    HEAVY_CELESTIAL("heavy_celestial", ArmorAlignment.LIGHT, Rarity.EPIC, true, true,
            8, 15, 11, 8, 11.0f, 0.30f, 2900, 15,
            SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.of(ModItems.TITANIUM_PLATE.get()),
            new DualityArmorPassives(
                    0.22, 0.00,
                    0.28, 0.00,
                    0.12,
                    1.5f, 40,
                    0.00, 0f,
                    1.0,
                    DualityArmorTier.HEAVY_MOVEMENT_PENALTY,
                    false, false,
                    10.0)),

    HEAVY_EQUILIBRIUM("heavy_equilibrium", ArmorAlignment.NEUTRAL, Rarity.EPIC, true, true,
            8, 15, 11, 8, 10.0f, 0.25f, 2900, 15,
            SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.of(ModItems.TITANIUM_PLATE.get()),
            new DualityArmorPassives(
                    0.10, 0.10,
                    0.18, 0.18,
                    0.10,
                    0f, 0,
                    0.00, 0f,
                    1.5,
                    DualityArmorTier.HEAVY_MOVEMENT_PENALTY,
                    false, false,
                    10.0)),

    HEAVY_UNHOLY("heavy_unholy", ArmorAlignment.DARK, Rarity.EPIC, true, true,
            8, 15, 11, 8, 11.0f, 0.30f, 2900, 15,
            SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.of(ModItems.TITANIUM_PLATE.get()),
            new DualityArmorPassives(
                    0.00, 0.22,
                    0.00, 0.28,
                    0.12,
                    0f, 0,
                    0.14, 4.0f,
                    3.0,
                    DualityArmorTier.HEAVY_MOVEMENT_PENALTY,
                    true, false,
                    10.0)),

    // ===== LAYER 4: Eclipse. The end of the ladder. =====

    /**
     * Declares no side. {@link #passives(ResonantState)} reads the wearer's live Duality state through
     * {@link com.ember.duality.alignment.DualityStateResolver} — the same authority the Aethernox Bow
     * reads — so the same plate is a different set of passives on a Light, Equilibrium, or Dark player.
     *
     * <p>Carries no movement penalty. Eclipse is not a Heavy tier and does not inherit its cost.
     */
    ECLIPSE("eclipse", ArmorAlignment.RESONANT, Rarity.EPIC, true, true,
            16, 30, 22, 16, 18.0f, 0.40f, 3125, 20,
            SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.of(ModItems.ECLIPSE_WHETSTONE.get()),
            // Placeholder for the enum field; the live answer comes from passives(ResonantState).
            DualityArmorPassives.NONE);

    /**
     * The Heavy movement cost, as a multiplicative factor. Charged once for a complete Heavy set and
     * never per piece — a quarter of it on each boot is a different, much worse mechanic.
     */
    public static final double HEAVY_MOVEMENT_PENALTY = -0.05;

    /** Eclipse's Light-state profile: the recovery and protection end of the set. */
    private static final DualityArmorPassives ECLIPSE_LIGHT = new DualityArmorPassives(
            0.30, 0.00,
            0.35, 0.00,
            0.10,
            1.5f, 30,
            0.00, 0f,
            0.0,
            0.0,
            false, true,
            14.0);

    /**
     * Eclipse's Equilibrium profile: both sides at once, the heaviest flat mitigation of the three, and
     * the absorption pulse {@link DualityArmorEvents} runs for this state alone.
     */
    private static final DualityArmorPassives ECLIPSE_BALANCED = new DualityArmorPassives(
            0.18, 0.18,
            0.22, 0.22,
            0.16,
            1.0f, 40,
            0.08, 2.5f,
            1.0,
            0.0,
            false, true,
            14.0);

    /** Eclipse's Dark-state profile: the offensive-sustain end of the set. */
    private static final DualityArmorPassives ECLIPSE_DARK = new DualityArmorPassives(
            0.00, 0.30,
            0.00, 0.35,
            0.10,
            0f, 0,
            0.18, 5.0f,
            3.0,
            0.0,
            true, true,
            14.0);

    private static final int[] BASE_DURABILITY = {11, 16, 15, 13}; // HELMET, CHESTPLATE, LEGGINGS, BOOTS

    private final String id;
    private final ArmorAlignment alignment;
    private final Rarity rarity;
    private final boolean fireResistant;
    private final boolean animated;
    private final int[] defense;
    private final float toughness;
    private final float knockbackResistance;
    private final int durabilityMultiplier;
    private final int enchantmentValue;
    private final SoundEvent equipSound;
    private final LazyLoadedValue<Ingredient> repairIngredient;
    private final DualityArmorPassives passives;

    DualityArmorTier(String id, ArmorAlignment alignment, Rarity rarity,
                     boolean fireResistant, boolean animated,
                     int helmet, int chestplate, int leggings, int boots,
                     float toughness, float knockbackResistance,
                     int durabilityMultiplier, int enchantmentValue,
                     SoundEvent equipSound, Supplier<Ingredient> repairIngredient,
                     DualityArmorPassives passives) {
        this.id = id;
        this.alignment = alignment;
        this.rarity = rarity;
        this.fireResistant = fireResistant;
        this.animated = animated;
        this.defense = new int[]{helmet, chestplate, leggings, boots};
        this.toughness = toughness;
        this.knockbackResistance = knockbackResistance;
        this.durabilityMultiplier = durabilityMultiplier;
        this.enchantmentValue = enchantmentValue;
        this.equipSound = equipSound;
        this.repairIngredient = new LazyLoadedValue<>(repairIngredient);
        this.passives = passives;
    }

    // ===== ArmorMaterial =====

    /**
     * Namespaced so vanilla's own layer-path derivation lands in this mod's assets:
     * {@code HumanoidArmorLayer} splits this on {@code ':'} and formats
     * {@code duality:textures/models/armor/<id>_layer_N.png}.
     */
    @Override
    public String getName() {
        return Duality.MOD_ID + ":" + id;
    }

    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
        return BASE_DURABILITY[type.ordinal()] * durabilityMultiplier;
    }

    @Override
    public int getDefenseForType(ArmorItem.Type type) {
        return defense[type.ordinal()];
    }

    @Override
    public int getEnchantmentValue() {
        return enchantmentValue;
    }

    @Override
    public SoundEvent getEquipSound() {
        return equipSound;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return repairIngredient.get();
    }

    @Override
    public float getToughness() {
        return toughness;
    }

    @Override
    public float getKnockbackResistance() {
        return knockbackResistance;
    }

    // ===== Duality =====

    /** Registry path prefix. {@code "celestial"} yields {@code celestial_helmet} and friends. */
    public String id() {
        return id;
    }

    public ArmorAlignment alignment() {
        return alignment;
    }

    public Rarity rarity() {
        return rarity;
    }

    public boolean isFireResistant() {
        return fireResistant;
    }

    /** Whether the worn texture cycles frames. True for every Duality set, false for Layer 1. */
    public boolean isAnimated() {
        return animated;
    }

    /** Whether this tier pays {@link #HEAVY_MOVEMENT_PENALTY} for a complete set. */
    public boolean isHeavy() {
        return passives.movementSpeedFactor() < 0.0;
    }

    /**
     * The passives this tier grants a wearer in {@code state}.
     *
     * <p>Only Eclipse reads the argument. Every other tier declares a fixed side and answers the same
     * profile whatever the wearer currently is — Celestial is holy plate on a Dark player too, which is
     * the point of armour never being gated.
     */
    @Nonnull
    public DualityArmorPassives passives(@Nullable ResonantState state) {
        if (this != ECLIPSE) {
            return passives;
        }
        ResonantState resolved = state == null ? ResonantState.BALANCED : state;
        return switch (resolved) {
            case LIGHT -> ECLIPSE_LIGHT;
            case BALANCED -> ECLIPSE_BALANCED;
            case DARK -> ECLIPSE_DARK;
        };
    }

    /** Total defence points for a complete set, for tooltips and tests. */
    public int totalDefense() {
        return defense[0] + defense[1] + defense[2] + defense[3];
    }

    /** The tier with this registry prefix, or null. */
    @Nullable
    public static DualityArmorTier byId(@Nullable String id) {
        if (id == null) return null;
        for (DualityArmorTier tier : values()) {
            if (tier.id.equals(id)) return tier;
        }
        return null;
    }
}
