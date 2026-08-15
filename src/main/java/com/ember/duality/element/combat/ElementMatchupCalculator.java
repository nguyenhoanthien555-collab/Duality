package com.ember.duality.element.combat;

import com.ember.duality.Duality;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.ElementAPI;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Optional;
import java.util.Set;

/**
 * Elemental Alignment Matchup Engine.
 *
 * <p>Combat Matchup Rules:
 * <ul>
 *   <li><b>LIGHT vs DARK:</b> 2.0x multiplier</li>
 *   <li><b>DARK vs LIGHT:</b> 2.0x multiplier</li>
 *   <li><b>LIGHT vs LIGHT:</b> 1.0x multiplier</li>
 *   <li><b>DARK vs DARK:</b> 1.0x multiplier</li>
 *   <li><b>NEUTRAL vs Any:</b> 1.0x multiplier</li>
 * </ul>
 */
public final class ElementMatchupCalculator {

    public enum Alignment {
        LIGHT,
        DARK,
        NEUTRAL
    }

    private static final Set<ResourceLocation> LIGHT_ELEMENTS = Set.of(
            new ResourceLocation(Duality.MOD_ID, "water"),
            new ResourceLocation(Duality.MOD_ID, "earth"),
            new ResourceLocation(Duality.MOD_ID, "nature"),
            new ResourceLocation(Duality.MOD_ID, "lightning"),
            new ResourceLocation(Duality.MOD_ID, "light")
    );

    private static final Set<ResourceLocation> DARK_ELEMENTS = Set.of(
            new ResourceLocation(Duality.MOD_ID, "fire"),
            new ResourceLocation(Duality.MOD_ID, "ice"),
            new ResourceLocation(Duality.MOD_ID, "darkness")
    );

    private ElementMatchupCalculator() {}

    /**
     * Calculates the damage multiplier for an attack from {@code attacker} against {@code target}.
     */
    public static float calculateMatchupMultiplier(@Nullable LivingEntity attacker, @Nullable LivingEntity target) {
        if (attacker == null || target == null) return 1.0f;

        Alignment attackerAlignment = getEntityAlignment(attacker);
        Alignment targetAlignment = getEntityAlignment(target);

        return getMatchupMultiplier(attackerAlignment, targetAlignment);
    }

    /**
     * Calculates multiplier between two elemental alignments.
     */
    public static float getMatchupMultiplier(@Nonnull Alignment attacker, @Nonnull Alignment target) {
        if (attacker == Alignment.LIGHT && target == Alignment.DARK) return 2.0f;
        if (attacker == Alignment.DARK && target == Alignment.LIGHT) return 2.0f;
        return 1.0f;
    }

    /**
     * Maps an element ID to its corresponding alignment.
     */
    @Nonnull
    public static Alignment getElementAlignment(@Nullable ResourceLocation elementId) {
        if (elementId == null) return Alignment.NEUTRAL;
        if (LIGHT_ELEMENTS.contains(elementId)) return Alignment.LIGHT;
        if (DARK_ELEMENTS.contains(elementId)) return Alignment.DARK;
        return Alignment.NEUTRAL;
    }

    /**
     * Resolves the current elemental alignment of a living entity.
     */
    @Nonnull
    public static Alignment getEntityAlignment(@Nonnull LivingEntity entity) {
        if (entity instanceof Player player) {
            AlignmentManager.Dominance dominance = AlignmentManager.getDominance(player.getUUID());
            if (dominance == AlignmentManager.Dominance.LIGHT) return Alignment.LIGHT;
            if (dominance == AlignmentManager.Dominance.DARK) return Alignment.DARK;

            // For Balanced dominance, check active element afflictions
            Optional<AfflictionSnapshot> active = ElementAPI.getHighestPriority(player);
            if (active.isPresent()) {
                return getElementAlignment(active.get().elementId());
            }
            return Alignment.NEUTRAL;
        }

        // 1. Check persistent NBT tag "duality:element"
        CompoundTag tag = entity.getPersistentData();
        if (tag.contains("duality:element")) {
            String elemStr = tag.getString("duality:element");
            ResourceLocation elementId = ResourceLocation.tryParse(elemStr);
            if (elementId != null) {
                return getElementAlignment(elementId);
            }
        }

        // 2. Check active element afflictions on entity
        Optional<AfflictionSnapshot> active = ElementAPI.getHighestPriority(entity);
        if (active.isPresent()) {
            return getElementAlignment(active.get().elementId());
        }

        // 3. Entity-type default alignment heuristics
        if (entity instanceof IronGolem || entity instanceof SnowGolem || entity instanceof Villager || entity instanceof Allay) {
            return Alignment.LIGHT;
        }

        // Default hostile mobs to DARK element affinity
        if (entity instanceof Enemy) {
            return Alignment.DARK;
        }

        return Alignment.NEUTRAL;
    }
}
