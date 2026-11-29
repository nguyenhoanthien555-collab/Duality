package com.ember.duality.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The next-forge section of a legendary weapon's tooltip.
 *
 * <p>The forge bench itself is invisible: {@link LegendaryUpgradeRecipe} is a grid recipe, so the
 * only in-game record of what the next rung costs has been the crafting recipe book — which a
 * player will never find, because the recipe has no JSON ingredients to show. A weapon that
 * displays "Forge Stage 1/3" owes the player the two rungs above it, or the line is a claim about
 * a path with no visible door.
 *
 * <p>Everything rendered here comes from {@link LegendaryUpgradeRecipe#nextRungs}, which reads the
 * same step table the bench matches against — the tooltip cannot advertise a rung the grid would
 * refuse, and a rebalance of the costs moves both at once. This class holds no numbers and no
 * player-facing English: every line is a lang key, and every figure is passed in as an argument.
 */
public final class ForgeTooltip {

    private ForgeTooltip() {}

    /**
     * Appends the next-rung lines for this weapon stack.
     *
     * <p>At the top stage this adds nothing — a weapon that has finished its ladder has no next
     * rung to teach, and a "you are done" line is content, not a path. A stack that is not a
     * legendary weapon adds nothing either.
     */
    public static void appendNextForge(List<Component> tooltip, ItemStack weapon) {
        List<LegendaryUpgradeRecipe.ForgeStep> rungs = LegendaryUpgradeRecipe.nextRungs(weapon);
        if (rungs.isEmpty()) return;

        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("tooltip.duality.forge.next.header")
                .withStyle(ChatFormatting.DARK_AQUA));

        for (LegendaryUpgradeRecipe.ForgeStep rung : rungs) {
            String branchKey = rung.toBranch() == null
                    ? "tooltip.duality.forge.next.stage"
                    : "tooltip.duality.forge.next.branch";
            tooltip.add(Component.translatable(branchKey,
                            rung.toStage(), LegendaryStage.STAGE_ABSOLUTE,
                            branchName(rung.toBranch()))
                    .withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.translatable("tooltip.duality.forge.next.cost",
                            describeCost(rung.cost()))
                    .withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.duality.forge.next.how")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    /** The branch word for a rung's own lang arg, or the empty string for the unbranched template. */
    private static String branchName(String branch) {
        if (branch == null) return "";
        return LegendaryStage.BRANCH_HOLY.equals(branch) ? "holy"
                : LegendaryStage.BRANCH_UNHOLY.equals(branch) ? "unholy" : branch;
    }

    /**
     * "1 Divine Core + 2 Prismatic Gem + 1 Greater Essence" — names and counts straight off the
     * cost map, ordered deterministically so two renders of the same rung read identically.
     */
    private static Component describeCost(Map<net.minecraft.world.item.Item, Integer> cost) {
        List<Map.Entry<net.minecraft.world.item.Item, Integer>> entries = new ArrayList<>(cost.entrySet());
        entries.sort((a, b) -> String.valueOf(a.getKey()).compareTo(String.valueOf(b.getKey())));

        Component joined = null;
        for (Map.Entry<net.minecraft.world.item.Item, Integer> entry : entries) {
            Component piece = Component.literal(entry.getValue() + " ")
                    .append(entry.getKey().getName(new ItemStack(entry.getKey())));
            joined = joined == null ? piece : joined.copy().append(" + ").append(piece);
        }
        return joined == null ? Component.literal("") : joined;
    }
}
