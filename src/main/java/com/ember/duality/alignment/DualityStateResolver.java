package com.ember.duality.alignment;

import com.ember.duality.capability.DualityCapability;
import com.ember.duality.state.DualityState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The single authority for "which side of the Duality is this player currently on".
 *
 * <p>The rule used to live only inside {@code AethernoxBowItem.resolveState}. Eclipse Armor reacts to
 * the same three states, and a second copy of the rule is a second chance for the bow and the armour to
 * disagree about what the player is — the mistake {@link AlignmentManager#isBlockedByDominance} already
 * exists to avoid for equip gating. The mapping is extracted here unchanged, with the pure half split
 * out so it can be exercised without a Minecraft runtime.
 */
public final class DualityStateResolver {

    /**
     * The three sides equipment can react to.
     *
     * <p>Distinct from {@link DualityState}, which is the relic's two-sided Holy/Unholy toggle and has
     * no equilibrium to report, and from {@link AlignmentManager.Dominance}, which describes a loadout
     * rather than a player.
     */
    public enum ResonantState {
        LIGHT,
        BALANCED,
        DARK;

        public boolean isLight() {
            return this == LIGHT;
        }

        public boolean isDark() {
            return this == DARK;
        }

        public boolean isBalanced() {
            return this == BALANCED;
        }
    }

    private DualityStateResolver() {}

    /**
     * Alignment equipment decides first, and only when the player is actually wearing some: an empty
     * loadout reads {0,0,0} from {@link AlignmentManager#getItemCounts}, and dominance would answer
     * BALANCED for it. Falling through to the relic's two-sided state instead is what keeps Equilibrium
     * something a player builds toward rather than something they get by owning nothing.
     *
     * <p>Pure so the three branches are testable headless. {@code unholyRelicState} is the relic answer
     * for the no-gear fallback: true when the player's capability reports {@link DualityState#UNHOLY}.
     *
     * @param lightItems       count of equipped Light-affinity equipment
     * @param darkItems        count of equipped Dark-affinity equipment
     * @param balanceItems     count of equipped Balanced-affinity equipment
     * @param dominance        the loadout's dominance, or null when it has not been computed yet
     * @param unholyRelicState whether the relic capability currently reads Unholy
     */
    @Nonnull
    public static ResonantState fromCounts(int lightItems, int darkItems, int balanceItems,
                                           @Nullable AlignmentManager.Dominance dominance,
                                           boolean unholyRelicState) {
        boolean hasAlignmentGear = lightItems > 0 || darkItems > 0 || balanceItems > 0;
        if (hasAlignmentGear && dominance != null) {
            return switch (dominance) {
                case LIGHT -> ResonantState.LIGHT;
                case DARK -> ResonantState.DARK;
                case BALANCED -> ResonantState.BALANCED;
            };
        }
        return unholyRelicState ? ResonantState.DARK : ResonantState.LIGHT;
    }

    /** The state a player is currently in. Defaults to {@link ResonantState#LIGHT} for a null player. */
    @Nonnull
    public static ResonantState resolve(@Nullable Player player) {
        if (player == null) return ResonantState.LIGHT;
        int[] counts = AlignmentManager.getItemCounts(player.getUUID());
        int light = counts == null ? 0 : counts[0];
        int dark = counts == null ? 0 : counts[1];
        int balance = counts == null ? 0 : counts[2];
        return fromCounts(light, dark, balance,
                AlignmentManager.getDominance(player.getUUID()),
                isUnholyRelicState(player));
    }

    /** {@link #resolve(Player)} for anything living; non-players have no loadout and read LIGHT. */
    @Nonnull
    public static ResonantState resolve(@Nullable LivingEntity entity) {
        return entity instanceof Player player ? resolve(player) : ResonantState.LIGHT;
    }

    private static boolean isUnholyRelicState(Player player) {
        return player.getCapability(DualityCapability.PLAYER_DUALITY_DATA)
                .map(data -> data.getActiveState() == DualityState.UNHOLY)
                .orElse(false);
    }
}
