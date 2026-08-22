package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementIds;
import com.ember.duality.equipment.EquipmentRarity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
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
 * Thunderheart — a Light weapon that fills with Energize as it swings and spends a full heart on one
 * amplified strike.
 *
 * <p>It shares Stormchain's random 10-to-25 fill on purpose and differs in the two things that matter. The
 * payoff is single-target rather than a chain, so the two Light weapons answer opposite questions about a
 * fight; and there is no cooldown, because the arm-then-spend cycle already is the limiter. Reaching a full
 * heart does not fire — it <em>arms</em>, and the next swing is the one that lands. That one-swing gap is
 * what makes "Energized" a state a player can see rather than an event they can only notice afterwards.
 *
 * <p>The whole mechanic is one integer. {@code energize >= ENERGIZE_FULL} is the armed state, checked before
 * anything is added, so the swing that fills the heart necessarily cannot also spend it. A separate boolean
 * flag would have been a second source of truth for the same fact, and two of those drift.
 */
public class ThunderheartItem extends SwordItem {

    /** A full heart. Stated out of this on the tooltip, so it is the scale the player reads. */
    public static final int ENERGIZE_FULL = 100;

    /**
     * Energize gained per landed hit, rolled inclusively between the two.
     *
     * <p>The same range as Stormchain's charge, which is deliberate: they are the same resource behaving the
     * same way, and giving them different fill rates would have implied a difference that is not there. What
     * differs is the swing rate spending it — this weapon is slower, so the same 5.7 average hits take 4.07
     * seconds here against Stormchain's 3.2.
     */
    private static final int ENERGIZE_PER_HIT_MIN = 10;
    private static final int ENERGIZE_PER_HIT_MAX = 25;

    /**
     * Bonus damage the Energized strike adds, as magic rather than physical.
     *
     * <p>Paced by the fill plus the one armed swing: 5.7 hits to fill at 1.4 swings a second is 4.07 seconds,
     * and the armed swing makes it roughly 4.8. Twelve damage on that cycle is 2.5 damage per second on top
     * of 14.0 of melee, for 16.5 total — above Leviathan's Fang's 16.25 and below the Aethernox Bow's 20.0,
     * which is where a second High-tier recipe belongs.
     *
     * <p>Twelve and not fourteen because of the instant, not the average. This weapon already has the largest
     * per-hit figure of the new melee line at 10.0, so an Energized strike is 22.0 in one moment — 11% of the
     * weakest vanilla boss's 200 health, just under the Eclipse Blade detonation's 12% ceiling. At fourteen it
     * would have been 24.0 and tied the Very High tier's biggest number, which is not a thing a High recipe
     * should be able to do.
     */
    private static final float ENERGIZED_DAMAGE = 12f;

    /**
     * The Light affliction the strike leaves, in ticks and intensity.
     *
     * <p>This is the one place the weapon's "light damage" is more than a colour: it feeds the existing
     * element system rather than a stat invented for it. One application per cycle on one target is also why
     * it is safe to do here and not on Stormchain's chain — four afflictions every discharge across four
     * entities is how a reaction system gets spammed, and one every 4.8 seconds is not.
     */
    private static final int LIGHT_DURATION = 60;
    private static final int LIGHT_INTENSITY = 1;

    /** Energize lives on the stack, so it is the weapon that is charged rather than its owner. */
    private static final String KEY_ENERGIZE = "duality_thunderheart_energize";

    /**
     * 10.0 damage at 1.4 swings a second.
     *
     * <p>The heaviest and slowest of the new weapons, and chosen against the others rather than in isolation:
     * Leviathan's Fang is 7.0 at 2.0, the Eclipse Blade 9.0 at 1.8, Stormchain 7.0 at 1.8. A fourth weapon
     * near 8 or 9 at 1.8 would have been the third weapon a player could not tell apart from the stat line,
     * which is precisely the complaint the blade's own damage bonus was raised to answer.
     */
    public ThunderheartItem() {
        super(Tiers.NETHERITE, 5, -2.6F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    /** Current Energize, clamped on read so a hand-edited tag cannot report an armed heart of 900. */
    public static int energize(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : Mth.clamp(tag.getInt(KEY_ENERGIZE), 0, ENERGIZE_FULL);
    }

    private static void setEnergize(ItemStack stack, int value) {
        stack.getOrCreateTag().putInt(KEY_ENERGIZE, Mth.clamp(value, 0, ENERGIZE_FULL));
    }

    /** Whether the next swing is the amplified one. Derived, never stored — see the class javadoc. */
    public static boolean isEnergized(ItemStack stack) {
        return energize(stack) >= ENERGIZE_FULL;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        // Checked before the gain, which is the entire arm-then-spend rule. Reversing these two lines would
        // let one swing both fill the heart and spend it, collapsing the armed state to nothing and making
        // the tooltip's Energized line a thing no player could ever be looking at.
        if (isEnergized(stack)) {
            setEnergize(stack, 0);

            // The swing that got here has already set the target's invulnerability window, so this instance
            // has to be pushed through it or it is discarded for being no bigger than the hit that caused it.
            DualityDamageTypes.through(target,
                    player.level().damageSources().indirectMagic(target, player), ENERGIZED_DAMAGE);

            // Dead targets are not afflicted. The strike above can be the killing blow, and applying a Light
            // affliction to a corpse would leave the element system holding state for an entity on its way out.
            if (target.isAlive()) {
                ElementAPI.addElement(target, ElementIds.LIGHT, LIGHT_DURATION, LIGHT_INTENSITY);
            }

            // Damage remains immediate, while the existing server-side particle architecture now presents
            // the release as a bounded compression sequence instead of an instantaneous burst.
            ThunderheartEvents.schedule(player, target);

            return super.hurtEnemy(stack, target, attacker);
        }

        int gained = ENERGIZE_PER_HIT_MIN
                + player.getRandom().nextInt(ENERGIZE_PER_HIT_MAX - ENERGIZE_PER_HIT_MIN + 1);
        int before = energize(stack);
        setEnergize(stack, before + gained);

        // The tell fires on the transition into armed, not on every swing while armed, because the state only
        // changes once and a cue repeated every hit is noise rather than information.
        if (!isEnergized(stack) || before >= ENERGIZE_FULL) {
            return super.hurtEnemy(stack, target, attacker);
        }
        spawnArmedTell(player.serverLevel(), player);

        return super.hurtEnemy(stack, target, attacker);
    }

    /** The heart filling: a close pulse on the wielder, since the state belongs to them and not to a target. */
    private void spawnArmedTell(ServerLevel level, ServerPlayer player) {
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8.0;
            level.sendParticles(ParticleTypes.END_ROD,
                    player.getX() + Math.cos(a) * 0.6,
                    player.getY() + 1.0,
                    player.getZ() + Math.sin(a) * 0.6,
                    1, 0.0, 0.02, 0.0, 0.0);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.LIGHT, EquipmentRarity.LEGENDARY);
        tooltip.add(Component.translatable("item.duality.thunderheart.tooltip.title")
                .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.thunderheart.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.thunderheart.tooltip.energize",
                        energize(stack), ENERGIZE_FULL)
                .withStyle(isEnergized(stack) ? ChatFormatting.YELLOW : ChatFormatting.WHITE));
        tooltip.add(Component.translatable("item.duality.thunderheart.tooltip.gain",
                        ENERGIZE_PER_HIT_MIN, ENERGIZE_PER_HIT_MAX)
                .withStyle(ChatFormatting.DARK_GRAY));
        if (isEnergized(stack)) {
            tooltip.add(Component.translatable("item.duality.thunderheart.tooltip.armed")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }
        tooltip.add(Component.translatable("item.duality.thunderheart.tooltip.strike",
                        plain(ENERGIZED_DAMAGE))
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.duality.thunderheart.tooltip.light",
                        LIGHT_DURATION / 20)
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.thunderheart.tooltip.reset")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    /** An armed heart glints, so the state is legible in the hotbar and not only on the tooltip. */
    @Override
    public boolean isFoil(ItemStack stack) {
        return isEnergized(stack);
    }

    private static String plain(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }
}
