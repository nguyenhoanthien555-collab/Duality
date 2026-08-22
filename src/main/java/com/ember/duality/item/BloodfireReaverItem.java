package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.equipment.EquipmentRarity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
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
 * Bloodfire Reaver -- a Balance weapon that accelerates, and then hits twice for one swing.
 *
 * <p>Two ramps stacked on each other. <b>Seething Strike</b> gains a stack on every hit, to
 * {@value #SEETHING_MAX}, each worth {@value #SEETHING_PER_STACK} attack speed. Once Seething is full, hits
 * also build <b>Phantom</b>, to {@value #PHANTOM_MAX}; the next hit after that consumes both Phantom stacks and
 * a <b>Phantom Hit</b> lands on the same target {@value #PHANTOM_DELAY} ticks later.
 *
 * <h2>The recursion audit</h2>
 * This weapon is the one place in the whole set where a proc creates something that looks like an attack, so
 * the ways that could go wrong were worked through before it was written. There are four barriers, and they are
 * independent -- no single mistake in one of them opens the loop.
 * <ol>
 *   <li><b>A Phantom Hit is not a swing, structurally.</b> It is delivered as a damage instance through
 *       {@code DualityDamageTypes.strike} plus one element application. It never calls
 *       {@code Item#hurtEnemy}, never calls {@code Player#attack}, and never touches an
 *       {@code ItemStack}. Every line of stack-building on this weapon lives inside {@code hurtEnemy}, so the
 *       Phantom Hit cannot build a Seething stack or a Phantom stack. This is the barrier that matters: it is a
 *       property of where the code is, not of a flag that could be read in the wrong order.</li>
 *   <li><b>Phantom stacks are consumed before the hit is scheduled.</b> The condition that fired the proc is
 *       already false by the time anything is queued, so a second swing arriving in the same tick finds an
 *       empty board rather than a full one.</li>
 *   <li><b>The pending slot holds one Phantom Hit, not a queue.</b> Scheduling writes a single compound; a
 *       second schedule overwrites the first rather than appending to it. Even a pathological path that got
 *       past the first two barriers could not accumulate phantoms -- the store has no room to accumulate in.</li>
 *   <li><b>The slot is cleared before the hit is delivered, not after.</b> If delivering damage somehow
 *       re-entered the tick handler, there would be no pending phantom left for it to find.</li>
 * </ol>
 *
 * <h2>What "applies on-hit effects" is scoped to, and why</h2>
 * Read at its widest, "the Phantom Hit applies on-hit effects" would mean replaying every on-hit proc the
 * wielder has. That reading is rejected, because the same requirement that asks for it also forbids
 * multiplying every legendary proc -- and it is genuinely the same sentence describing both. Replaying the
 * wielder's procs would fire an Eclipse Blade detonation, a Leviathan's Fang true strike and a Godslayer's
 * Pride bonus off one phantom, each of which has its own cooldown and its own reaction, and it would do it
 * from a code path none of those weapons can see.
 *
 * <p>So the Phantom Hit applies a fixed, enumerated pair: {@value #PHANTOM_DAMAGE} true damage, and one Fire
 * affliction attributed to this weapon. Nothing is delegated, nothing is discovered by reflection, and the set
 * cannot grow when another weapon is added to the mod. Duplicate reaction spam is bounded by the same fact --
 * one application, from one source id, at most once per phantom, and a phantom costs six hits to reach and
 * three to repeat.
 *
 * <h2>Why the attack-speed modifier is one modifier and not four</h2>
 * Vanilla applies each {@code MULTIPLY_TOTAL} modifier in turn, so four separate 8% modifiers compound to
 * 1.08<sup>4</sup> = +36.05%, not the +32% the tooltip promises. A single modifier reconciled to
 * {@code 0.08 x stacks} is +32% exactly. The operation must also be {@code MULTIPLY_TOTAL} rather than
 * {@code MULTIPLY_BASE}: the attack-speed attribute has a base of 4.0 and the sword subtracts
 * {@value #SWING_MODIFIER} from it as an {@code ADDITION}, so multiplying the base would take 8% of 4.0 and
 * add it to a total of 1.5 -- a 21% speed increase advertised as 8%.
 *
 * @see BloodfireReaverEvents for the ramps, the schedule and the delivery
 */
public class BloodfireReaverItem extends SwordItem {

    /** Seething Strike stack ceiling. */
    public static final int SEETHING_MAX = 4;

    /** Attack speed added per Seething stack, as a fraction of the wielder's current total. */
    public static final float SEETHING_PER_STACK = 0.08f;

    /** How long a Seething stack lasts without another hit, in ticks. Three seconds. */
    public static final int SEETHING_DURATION = 60;

    /** Phantom stack ceiling. Two, and the second one is spent immediately. */
    public static final int PHANTOM_MAX = 2;

    /** How long a Phantom stack lasts, in ticks. Six seconds. */
    public static final int PHANTOM_DURATION = 120;

    /**
     * Delay between the consuming swing and the Phantom Hit, in ticks.
     *
     * <p>Three ticks -- 0.15 seconds, as specified. Short enough to read as one strike with an echo rather than
     * two separate attacks, long enough that the two damage numbers do not overlap on screen.
     */
    public static final int PHANTOM_DELAY = 3;

    /** True damage a Phantom Hit deals. */
    public static final float PHANTOM_DAMAGE = 3.0f;

    /** Intensity of the Fire affliction a Phantom Hit applies. */
    public static final int PHANTOM_ELEMENT_INTENSITY = 1;

    /** Duration of the Fire affliction a Phantom Hit applies, in ticks. */
    public static final int PHANTOM_ELEMENT_DURATION = 60;

    /**
     * The furthest a Phantom Hit may travel from the wielder to land, in blocks.
     *
     * <p>Eight. The pending slot stores the target by network id, and the three-tick gap is time enough for a
     * target to die and -- in principle -- for that id to belong to something else. A distance check is the
     * cheap guard that keeps a phantom from ever landing on a bystander somewhere across the chunk.
     */
    public static final double PHANTOM_RANGE = 8.0;

    /** The swing-speed modifier this weapon applies, quoted in the class javadoc. */
    static final float SWING_MODIFIER = 2.5F;

    static final String KEY_SEETHING = "duality_bloodfire_seething";
    static final String KEY_PHANTOM = "duality_bloodfire_phantom";
    static final String KEY_PENDING = "duality_bloodfire_pending";

    /**
     * 7.0 damage at 1.5 swings a second bare -- 10.5 melee, the lowest raw output of any High-tier weapon.
     *
     * <p>Priced from the top of its ramp rather than the bottom, because unlike the Cleaver's this ramp feeds
     * itself: attack speed makes the next stack arrive sooner. At full Seething it swings at 1.98 a second for
     * 13.86 melee, and a Phantom Hit lands roughly every third hit from then on -- {@value #PHANTOM_DAMAGE}
     * true damage at about one every 1.5 seconds is 2.0, for 15.9 total.
     *
     * <p>That places it between Umbral Edge's 15.8 and Abyssal Cleaver's 16.1 at full ramp, and well below
     * both while ramping. It is deliberately the slowest starter and the biggest climber in the tier.
     */
    public BloodfireReaverItem() {
        super(Tiers.NETHERITE, 2, -SWING_MODIFIER, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    /** Attack-speed fraction owed to {@code stacks}, clamped to the ceiling. */
    public static float attackSpeedBonus(int stacks) {
        return SEETHING_PER_STACK * Math.max(0, Math.min(SEETHING_MAX, stacks));
    }

    /** Whether {@code seething} is a full board, and so whether Phantom may build. */
    public static boolean seethingFull(int seething) {
        return seething >= SEETHING_MAX;
    }

    /** Whether {@code phantom} stacks are enough for the next hit to consume them. */
    public static boolean phantomReady(int phantom) {
        return phantom >= PHANTOM_MAX;
    }

    /**
     * Both ramps, and the only place on this weapon where a stack is ever created.
     *
     * <p>The ordering inside is the recursion audit made concrete. Phantom stacks are cleared <em>before</em>
     * the Phantom Hit is scheduled, so the condition that fired the proc is already false; and the schedule
     * itself only records an intent for the tick handler to act on, so nothing is delivered from inside a
     * damage event that is still resolving.
     */
    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        // hurtEnemy runs after the swing's damage has landed, so a target the swing killed arrives here dead.
        // A ramp that built off corpses would let a player enter a boss fight at full Seething by farming
        // chickens on the way in, which is the whole thing the windows are supposed to prevent.
        if (!target.isAlive()) return super.hurtEnemy(stack, target, attacker);

        long now = player.level().getGameTime();

        int seething = WeaponStacks.add(player, KEY_SEETHING, player.getUUID(), now,
                SEETHING_MAX, SEETHING_DURATION);
        BloodfireReaverEvents.reconcileSpeed(player, seething);

        boolean fired = false;
        if (seethingFull(seething)) {
            int phantom = WeaponStacks.stacks(player, KEY_PHANTOM, player.getUUID(), now);
            if (phantomReady(phantom)) {
                // Consumed first, scheduled second. Barrier two of the four in the class javadoc.
                WeaponStacks.clear(player, KEY_PHANTOM, player.getUUID());
                BloodfireReaverEvents.schedule(player, target, now);
                fired = true;
            } else {
                WeaponStacks.add(player, KEY_PHANTOM, player.getUUID(), now, PHANTOM_MAX, PHANTOM_DURATION);
            }
        }

        BloodfireReaverEvents.spawnSwingVfx(player.serverLevel(), player, target, seething, fired);
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.BALANCED, EquipmentRarity.LEGENDARY);
        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.title")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.seething.header",
                        pct(SEETHING_PER_STACK), SEETHING_MAX, pct(attackSpeedBonus(SEETHING_MAX)))
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.seething.window",
                        String.format("%.0f", SEETHING_DURATION / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.phantom.header",
                        PHANTOM_MAX, String.format("%.0f", PHANTOM_DURATION / 20.0))
                .withStyle(ChatFormatting.DARK_RED));
        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.phantom.hit",
                        plain(PHANTOM_DAMAGE), String.format("%.2f", PHANTOM_DELAY / 20.0))
                .withStyle(ChatFormatting.RED));

        // Said plainly, because this is the line a player would otherwise have to infer from watching numbers.
        // A Phantom Hit is its own small fixed strike; it is not a second copy of everything else you carry.
        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.phantom.note")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    private static String plain(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }

    private static String pct(float fraction) {
        float p = fraction * 100f;
        return p == Math.rint(p) ? String.valueOf((int) p) : String.valueOf(p);
    }
}
