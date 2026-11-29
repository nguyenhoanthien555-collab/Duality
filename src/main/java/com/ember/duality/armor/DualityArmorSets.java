package com.ember.duality.armor;

import com.ember.duality.alignment.DualityStateResolver;
import com.ember.duality.alignment.DualityStateResolver.ResonantState;
import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.Map;

/**
 * Reads what a wearer currently has on, and turns it into numbers.
 *
 * <p>Nothing here can reject a piece of armour, and there is deliberately no method that could: the only
 * question this class ever asks about a stack is "which tier is it", never "may this player wear it".
 * Armour is not a Curio, so it never reaches {@link com.ember.duality.alignment.AlignmentValidator}'s
 * {@code CurioChangeEvent} handler either — between those two facts, alignment cannot gate armour even
 * by accident.
 *
 * <p>Scaled bonuses accumulate a quarter per worn piece, so a mixed loadout mixes identities. Full-set
 * passives require all four slots to hold the same tier.
 */
public final class DualityArmorSets {

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private DualityArmorSets() {}

    /** The Duality tier of one stack, or null when the stack is not Duality armour. */
    @Nullable
    public static DualityArmorTier tierOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return stack.getItem() instanceof DualityArmorItem armor ? armor.tier() : null;
    }

    /** How many pieces of each Duality tier {@code entity} is wearing. Empty for a wearer of none. */
    @Nonnull
    public static Map<DualityArmorTier, Integer> wornPieces(@Nullable LivingEntity entity) {
        Map<DualityArmorTier, Integer> counts = new EnumMap<>(DualityArmorTier.class);
        if (entity == null) return counts;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            DualityArmorTier tier = tierOf(entity.getItemBySlot(slot));
            if (tier != null) {
                counts.merge(tier, 1, Integer::sum);
            }
        }
        return counts;
    }

    /**
     * The tier {@code entity} is wearing a complete four-piece set of, or null.
     *
     * <p>This is the gate on every full-set passive, including the Heavy movement penalty. Three Heavy
     * pieces and one Celestial boot is not a Heavy set and pays none of Heavy's cost.
     */
    @Nullable
    public static DualityArmorTier fullSetTier(@Nullable LivingEntity entity) {
        if (entity == null) return null;
        DualityArmorTier first = null;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            DualityArmorTier tier = tierOf(entity.getItemBySlot(slot));
            if (tier == null) return null;
            if (first == null) {
                first = tier;
            } else if (first != tier) {
                return null;
            }
        }
        return first;
    }

    public static boolean hasFullSet(@Nullable LivingEntity entity, @Nullable DualityArmorTier tier) {
        return tier != null && fullSetTier(entity) == tier;
    }

    /**
     * The full-set passives active on {@code entity}, or {@link DualityArmorPassives#NONE}.
     *
     * <p>Eclipse resolves against the wearer's live Duality state here, which is why the same four
     * pieces answer differently for a Light and a Dark player.
     */
    @Nonnull
    public static DualityArmorPassives fullSetPassives(@Nullable LivingEntity entity) {
        DualityArmorTier tier = fullSetTier(entity);
        if (tier == null) return DualityArmorPassives.NONE;
        return tier.passives(stateOf(entity));
    }

    /**
     * Outgoing element damage bonus from armour, as {@code damage * (1 + result)}.
     *
     * <p>Accumulated per piece rather than per set so partial armour still does something, and so a
     * two-and-two split reads as half of each identity instead of nothing.
     */
    public static double damageBonus(@Nullable LivingEntity entity, @Nullable ResourceLocation elementId) {
        if (elementId == null) return 0.0;
        boolean light = ElementIds.LIGHT.equals(elementId);
        boolean dark = ElementIds.DARKNESS.equals(elementId);
        if (!light && !dark) return 0.0;

        ResonantState state = stateOf(entity);
        double total = 0.0;
        for (Map.Entry<DualityArmorTier, Integer> entry : wornPieces(entity).entrySet()) {
            DualityArmorPassives passives = entry.getKey().passives(state);
            double perPiece = (light ? passives.lightDamage() : passives.darkDamage()) / 4.0;
            total += perPiece * entry.getValue();
        }
        return total;
    }

    /**
     * Incoming element resistance from armour. Signed the way the element pipeline expects: callers apply
     * it as {@code multiplier * (1 - result)}, so a positive figure reduces incoming damage.
     */
    public static double resistanceBonus(@Nullable LivingEntity entity, @Nullable ResourceLocation elementId) {
        if (elementId == null) return 0.0;
        boolean light = ElementIds.LIGHT.equals(elementId);
        boolean dark = ElementIds.DARKNESS.equals(elementId);
        if (!light && !dark) return 0.0;

        ResonantState state = stateOf(entity);
        double total = 0.0;
        for (Map.Entry<DualityArmorTier, Integer> entry : wornPieces(entity).entrySet()) {
            DualityArmorPassives passives = entry.getKey().passives(state);
            double perPiece = (light ? passives.lightResistance() : passives.darkResistance()) / 4.0;
            total += perPiece * entry.getValue();
        }
        return total;
    }

    /**
     * The wearer's live Duality state, or {@link ResonantState#BALANCED} for anything that is not a
     * player. Only Eclipse consults it; every other tier answers the same profile regardless.
     */
    @Nonnull
    static ResonantState stateOf(@Nullable LivingEntity entity) {
        return entity instanceof Player player
                ? DualityStateResolver.resolve(player)
                : ResonantState.BALANCED;
    }
}
