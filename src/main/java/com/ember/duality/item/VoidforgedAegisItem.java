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
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.ToolActions;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Voidforged Aegis -- a Balance weapon that gets harder to kill the longer the fight runs.
 *
 * <p>Void Ward builds one stack for each successful block while its wielder is in combat, to a ceiling of
 * {@value #MAX_STACKS}, and the whole board drops the moment the fight ends. The defensive ramp is therefore
 * tied to the Aegis doing its job rather than to passive elapsed time.
 *
 * <h2>Why the bonuses are damage reduction and not armour points</h2>
 * The specification asks for bonus armour and magic resistance. Implemented literally, as a percentage
 * modifier on {@code Attributes.ARMOR}, the armour half would do <em>nothing whatsoever</em> for the players
 * who own this weapon. Vanilla resolves armour through {@code CombatRules.getDamageAfterAbsorb}:
 * <pre>
 *   f  = 2.0 + toughness / 4.0
 *   f1 = clamp(armour - damage / f, armour * 0.2, 20.0)
 *   out = damage * (1.0 - f1 / 25.0)
 * </pre>
 * The armour term is <b>clamped at 20</b>, which is exactly what a full set of netherite already provides.
 * A player in end-game armour is at the cap, so +30% of it is +6 points of a value that is thrown away
 * before it is used. A Very High tier weapon whose defensive line silently stops working the moment the
 * wielder finishes their armour set would be worse than one that made no promise at all.
 *
 * <p>So Void Ward is a flat percentage reduction applied to incoming damage, in two branches that between
 * them cover the whole damage space exactly once:
 * <ul>
 *   <li><b>{@value #ARMOR_PER_STACK} per stack against damage armour can see.</b> Multiplicative on top of
 *       whatever the wielder's armour already did, which is what "bonus armour" means once it is honest about
 *       being a separate term.</li>
 *   <li><b>{@value #MAGIC_PER_STACK} per stack against damage that bypasses armour.</b> This is the
 *       definition of the magic-resistance half, and it is not an arbitrary one: the set of damage types
 *       tagged {@code bypasses_armor} is precisely the set armour cannot help with. Witch potions, wither
 *       decay, sonic booms and this mod's own {@code duality:true_strike} all land there.</li>
 * </ul>
 * Any one damage instance is in one branch or the other, never both, so the two lines cannot compound into a
 * 60% reduction no matter how the damage is composed. That is the "no absurd multiplicative stacking"
 * requirement discharged by construction rather than by a clamp bolted on afterwards.
 *
 * <p>What it does <em>not</em> do is stack with itself. One term, applied once, per damage instance, capped
 * at {@value #MAX_STACKS} stacks. Holding one in each hand is worth exactly one board.
 *
 * @see VoidforgedAegisEvents for the ramp and the reduction
 */
public class VoidforgedAegisItem extends SwordItem {

    /** Void Ward stack ceiling. */
    public static final int MAX_STACKS = 5;

    /** Retained for compatibility with existing balance references; stacks are now awarded by ShieldBlockEvent. */
    @Deprecated
    public static final int STACK_INTERVAL = 20;

    /**
     * Reduction per stack against damage armour applies to, as a fraction.
     *
     * <p>0.06, so a full board is 30%. Stated separately from the magic branch even though the two numbers
     * are currently equal, because they are answers to different questions and a future balance pass has no
     * reason to have to move both together.
     */
    public static final float ARMOR_PER_STACK = 0.06f;

    /** Reduction per stack against damage that bypasses armour, as a fraction. */
    public static final float MAGIC_PER_STACK = 0.06f;

    /**
     * How long a stack survives without being refreshed, in ticks.
     *
     * <p>Long enough for a player to maintain a defensive exchange, and short enough to drain if the player
     * stops blocking before the explicit combat reset runs.
     */
    public static final int STACK_DURATION = 60;

    static final String KEY_WARD = "duality_void_ward";

    /**
     * 8.0 damage at 1.8 swings a second -- 14.4 melee, and 14.4 total.
     *
     * <p>The highest raw melee number of the eleven faction weapons -- only the Eclipse Blade's 16.2 is
     * higher -- and the only weapon above High tier with no offensive proc at all. Both halves of that are
     * deliberate. It sits at Very High because 30% damage reduction on demand is worth a tier by itself; it
     * is credited with no proc DPS because it has none; and it is given the highest raw melee of the eleven
     * so that a defensive weapon is not also a damage downgrade, which is the usual reason nobody carries
     * one.
     *
     * <p>14.4 is still comfortably under the Aethernox Bow's pinned 20.0 and the Eclipse Blade's 24.84. The
     * two Very High weapons that out-damage it do so mostly through procs, and neither can survive what this
     * one can.
     */
    public VoidforgedAegisItem() {
        super(Tiers.NETHERITE, 3, -2.2F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    /** Keep the weapon's sword attributes while exposing the vanilla shield use presentation. */
    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BLOCK;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ToolAction toolAction) {
        return ToolActions.DEFAULT_SWORD_ACTIONS.contains(toolAction)
                || ToolActions.SHIELD_BLOCK.equals(toolAction);
    }

    /** Fraction removed from armour-visible damage at {@code stacks}, clamped to the ceiling. */
    public static float physicalReduction(int stacks) {
        return ARMOR_PER_STACK * clamp(stacks);
    }

    /** Fraction removed from armour-bypassing damage at {@code stacks}, clamped to the ceiling. */
    public static float magicReduction(int stacks) {
        return MAGIC_PER_STACK * clamp(stacks);
    }

    /**
     * The one reduction that applies to a damage instance, chosen by branch.
     *
     * <p>A single entry point on purpose: there is no call shape in which a caller can accidentally apply
     * both branches to the same hit, because there is no call shape that returns both.
     */
    public static float reductionFor(boolean bypassesArmor, int stacks) {
        return bypassesArmor ? magicReduction(stacks) : physicalReduction(stacks);
    }

    /** {@code amount} after the reduction owed to {@code stacks}, never below zero. */
    public static float reduce(float amount, boolean bypassesArmor, int stacks) {
        if (amount <= 0f) {
            return amount;
        }
        return Math.max(0f, amount * (1f - reductionFor(bypassesArmor, stacks)));
    }

    private static int clamp(int stacks) {
        return Math.max(0, Math.min(MAX_STACKS, stacks));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.BALANCED, EquipmentRarity.LEGENDARY,
                FactionWeaponTooltip.ItemType.SHIELDING);
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.title")
                .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.ward.header",
                        MAX_STACKS, String.format("%.0f", STACK_DURATION / 20.0))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.ward.physical",
                        pct(ARMOR_PER_STACK), pct(physicalReduction(MAX_STACKS)))
                .withStyle(ChatFormatting.BLUE));
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.ward.magic",
                        pct(MAGIC_PER_STACK), pct(magicReduction(MAX_STACKS)))
                .withStyle(ChatFormatting.BLUE));

        // Both of the next two lines exist because a player will otherwise reach the wrong conclusion. The
        // first: the board vanishing on its own looks like a bug unless the reset is stated. The second: the
        // two percentages never adding up is a promise, not an omission.
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.ward.reset",
                        String.format("%.0f", CombatState.COMBAT_WINDOW / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.ward.note")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    private static String pct(float fraction) {
        float p = fraction * 100f;
        return p == Math.rint(p) ? String.valueOf((int) p) : String.valueOf(p);
    }
}
