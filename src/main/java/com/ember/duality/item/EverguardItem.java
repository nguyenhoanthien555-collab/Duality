package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.equipment.EquipmentRarity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Everguard -- a Balance weapon that answers being hit by becoming harder to hit again.
 *
 * <p>Brace gains a stack every time its owner takes damage, to a ceiling of {@value #MAX_STACKS}, and each
 * stack is worth {@value #PER_STACK} of the owner's Armor, Armor Toughness and Knockback Resistance. The board
 * clears when the fight ends. Where the Voidforged Aegis builds on a clock and pays in flat damage reduction,
 * this one builds on punishment and pays through the vanilla armour system -- two Balance defensives that feel
 * different in the hand rather than two spellings of the same buff.
 *
 * <h2>Three attributes, three operations</h2>
 * "+5% of each" reads like one instruction and is three, because the three attributes have three different
 * shapes and a single operation would silently do nothing on two of them:
 * <ul>
 *   <li><b>{@code ARMOR} -- MULTIPLY_TOTAL.</b> A player's armour attribute has a base of 0 and receives its
 *       real value as {@code ADDITION} modifiers from worn equipment. Multiplying the base would be a
 *       percentage of nothing; multiplying the total is a percentage of the armour actually worn.</li>
 *   <li><b>{@code ARMOR_TOUGHNESS} -- MULTIPLY_TOTAL,</b> for the same reason and with the same shape. This is
 *       the stat that does the most work here: toughness is not capped anywhere in the damage formula, and it
 *       enters as {@code f = 2.0 + toughness / 4.0}, the divisor that decides how much of the armour term a
 *       big hit is allowed to pierce.</li>
 *   <li><b>{@code KNOCKBACK_RESISTANCE} -- ADDITION.</b> This one is the trap. A player's knockback resistance
 *       is 0.0 and stays 0.0 without deliberate gear, so {@code MULTIPLY_TOTAL} would multiply zero by 1.25
 *       forever and the line would never do anything at all. It is also already expressed on a 0-to-1 scale,
 *       which means {@value #PER_STACK} added <em>is</em> 5% -- the addition is the percentage.</li>
 * </ul>
 *
 * <h2>What the armour line is actually worth at 20 armour</h2>
 * Vanilla clamps the armour term at 20, which is what a full netherite set already provides, so it is fair to
 * ask whether the armour half of this weapon does anything for the players who own it. It does, and the reason
 * is the other half of the same clamp:
 * <pre>
 *   f1 = clamp(armour - damage / f, armour * 0.2, 20.0)
 * </pre>
 * The armour term is reduced by {@code damage / f} <em>before</em> it is clamped. A player sitting at exactly
 * 20 armour taking a 10-damage hit through 12 toughness resolves against 18, not 20 -- the difference is
 * armour pierce. Raising armour to 25 makes that same hit resolve against the full 20. So the armour line is
 * worth full value below the cap and is worth pierce protection above it, and it is never worth nothing.
 *
 * @see EverguardEvents for the stack lifecycle and the modifiers
 */
public class EverguardItem extends SwordItem {

    /** Brace stack ceiling. Five hits taken. */
    public static final int MAX_STACKS = 5;

    /**
     * Fraction of Armor and Armor Toughness added per stack, and the flat Knockback Resistance added per
     * stack. {@value #MAX_STACKS} stacks is +25% of each, as specified.
     */
    public static final float PER_STACK = 0.05f;

    /**
     * How long a stack survives without another hit landing, in ticks.
     *
     * <p>Ten seconds -- deliberately longer than the five-second combat window, so the ordinary end of a fight
     * is what clears the board and this timer only matters in the unusual case of a long fight in which the
     * wielder is not being hit at all. A player who has not been touched in ten seconds is not bracing for
     * anything, and letting the board persist through that would make Brace a permanent buff on anyone who
     * took one hit at the start of a boss fight.
     */
    public static final int STACK_DURATION = 200;

    static final String KEY_BRACE = "duality_everguard_brace";

    /**
     * 8.0 damage at 1.6 swings a second -- 12.8 melee, and 12.8 total.
     *
     * <p>Exactly a vanilla netherite sword, and exactly the bare Godslayer's Pride. High tier rather than Very
     * High because +25% of three defensive stats is a smaller promise than the Aegis's flat 30%, and because
     * this board has to be paid for in damage taken before it exists -- a weapon that only works once the
     * wielder is already losing. No proc DPS is credited because there is no proc: everything Brace does, it
     * does through attributes the vanilla armour formula reads.
     */
    public EverguardItem() {
        super(Tiers.NETHERITE, 3, -2.4F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    /**
     * The fraction owed to {@code stacks}, clamped to the ceiling.
     *
     * <p>One function for all three attributes, because the specification asks for one number. The operations
     * differ; the magnitude does not.
     */
    public static float bonusFraction(int stacks) {
        return PER_STACK * Math.max(0, Math.min(MAX_STACKS, stacks));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.BALANCED, EquipmentRarity.LEGENDARY);
        tooltip.add(Component.translatable("item.duality.everguard.tooltip.title")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.everguard.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.everguard.tooltip.brace.header",
                        pct(PER_STACK), MAX_STACKS, pct(bonusFraction(MAX_STACKS)))
                .withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("item.duality.everguard.tooltip.brace.stats")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.duality.everguard.tooltip.brace.reset",
                        String.format("%.0f", CombatState.COMBAT_WINDOW / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.everguard.tooltip.brace.window",
                        String.format("%.0f", STACK_DURATION / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));

        // Stated because it is the one thing about this weapon a player can measure and get wrong. Somebody in
        // full netherite who watches their armour bar not move will conclude the weapon is broken; it is not,
        // the bar simply does not draw the pierce protection they just bought.
        tooltip.add(Component.translatable("item.duality.everguard.tooltip.brace.note")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    private static String pct(float fraction) {
        float p = fraction * 100f;
        return p == Math.rint(p) ? String.valueOf((int) p) : String.valueOf(p);
    }
}
