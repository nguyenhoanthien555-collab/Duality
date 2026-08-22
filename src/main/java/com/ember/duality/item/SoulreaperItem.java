package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.boss.BossAPI;
import com.ember.duality.equipment.EquipmentRarity;
import com.ember.duality.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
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
 * Soulreaper -- a Darkness weapon that finishes what a fight has already decided, and feeds on the finish.
 *
 * <p>Reap is an execute: below a health threshold the target is killed outright rather than whittled, and the
 * wielder is healed for it. That is the whole weapon, and it is deliberately the <em>second-weakest</em> total
 * output in the High tier -- see the constructor. An execute adds almost no damage that was not already going to happen;
 * what it actually buys is certainty and sustain, and pricing it as if it bought damage would have made it the
 * only High-tier weapon worth carrying.
 *
 * <p>Two independent safeguards keep it from becoming a boss-deleter, and they pull in the same direction rather
 * than cancelling out:
 * <ul>
 *   <li>The threshold is <em>lower</em> against a boss ({@value #BOSS_THRESHOLD} vs
 *       {@value #NORMAL_THRESHOLD}), so a boss enters the window later than a zombie does.</li>
 *   <li>The reap can never remove more than {@value #EXECUTE_CAP} health in one instant. Against anything whose
 *       remaining pool exceeds that, the reap lands as {@value #EXECUTE_CAP} true damage and the target
 *       <em>survives</em>. This is the safeguard that actually holds, because it is stated in absolute health
 *       rather than as a fraction and so does not scale with a modded boss pool.</li>
 * </ul>
 * A percentage-only execute is the trap here: 5% of a 2000-health modded boss is a 100-damage instant, which is
 * four times the largest number anywhere else in the mod. The absolute cap is what makes the mechanic safe
 * against pools this mod has never seen.
 */
public class SoulreaperItem extends SwordItem {

    /** Health fraction at or below which a normal target can be reaped. */
    public static final float NORMAL_THRESHOLD = 0.05f;

    /**
     * Health fraction at or below which a boss can be reaped.
     *
     * <p>Stricter than the normal threshold, not looser. A boss fight is long and the last 5% of it is a real
     * phase that the encounter design is entitled to; 3% is a finisher on a boss that is already over.
     */
    public static final float BOSS_THRESHOLD = 0.03f;

    /**
     * The most health one reap may remove, in absolute points.
     *
     * <p>20 is a deliberate ceiling rather than a tuning value. Against the Eclipse Blade 24 and Leviathan Fang
     * 25 instants the reap is smaller, and unlike those it only ever lands on something already nearly dead.
     * Anything whose remaining pool exceeds 20 takes 20 and lives, which is the honest behaviour and is what
     * the tooltip says.
     */
    public static final float EXECUTE_CAP = 20f;

    /**
     * Health returned to the wielder on a reap.
     *
     * <p>Two hearts, paced by the cooldown at roughly 0.8 health a second in a crowd and far less against a
     * single target. This is what the weapon trades its damage for.
     */
    private static final float SOUL_HEAL = 4f;

    /** Reap cooldown, in ticks. */
    private static final int COOLDOWN_TICKS = 100;

    private static final String KEY_COOLDOWN = "duality_soulreaper_cooldown";

    /**
     * 8.0 damage at 1.7 swings a second -- 13.6 melee, and 13.6 total.
     *
     * <p>The second-lowest total in the High tier, above only Everguard's 12.8 and below Umbral Edge 15.8,
     * Leviathan Fang 16.25 and Thunderheart 16.5, and it is credited with no proc DPS at all. That is not an oversight. A reap only fires on a target
     * already under 5% health, which the next ordinary swing would have killed anyway, so counting it as damage
     * would be counting the same damage twice. The weapon is paid instead in {@value #SOUL_HEAL} health per
     * finish and in the certainty that a runner does not escape at one heart.
     */
    public SoulreaperItem() {
        super(Tiers.NETHERITE, 3, -2.3F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    /** The health fraction at or below which {@code target} can be reaped. */
    public static float thresholdFor(LivingEntity target) {
        return BossAPI.isBoss(target) ? BOSS_THRESHOLD : NORMAL_THRESHOLD;
    }

    /** Whether {@code target} is inside its reap window right now. */
    public static boolean isReapable(LivingEntity target) {
        float max = target.getMaxHealth();
        if (max <= 0f) return false;
        return target.getHealth() / max <= thresholdFor(target);
    }

    /**
     * How much true damage a reap deals against a target sitting on {@code remaining} effective health.
     *
     * <p>{@code remaining} is health <em>plus absorption</em>, because true damage bypasses armour and
     * resistance but not absorption hearts -- a boss phase that grants absorption would otherwise survive a
     * guaranteed execute at full yellow, which is exactly the kind of quiet failure that makes a mechanic feel
     * broken rather than balanced.
     *
     * <p>One point of overkill above the requirement, so float rounding cannot leave a target alive on a
     * fraction of a heart. Capped unconditionally.
     */
    public static float reapDamage(float remaining) {
        return Math.min(EXECUTE_CAP, Math.max(0f, remaining) + 1f);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        // hurtEnemy runs after the swing damage has landed, so a target the swing already killed arrives here
        // dead. Returning early means a 5-second cooldown is never spent on a corpse, and the health fraction
        // read below is the one the player can actually see on the health bar.
        if (!target.isAlive()) return super.hurtEnemy(stack, target, attacker);

        long now = player.level().getGameTime();
        if (!isReapable(target)) {
            return super.hurtEnemy(stack, target, attacker);
        }
        if (!WeaponStacks.ready(player, KEY_COOLDOWN, now, COOLDOWN_TICKS)) {
            return super.hurtEnemy(stack, target, attacker);
        }

        float remaining = target.getHealth() + target.getAbsorptionAmount();
        float damage = reapDamage(remaining);

        WeaponStacks.stamp(player, KEY_COOLDOWN, now);
        DualityDamageTypes.strike(target, player, damage);

        // Healed on the reap landing, not on the target dying. Against a pool larger than the cap the reap is a
        // capped hit that the target survives, and the wielder has still spent their cooldown on it -- paying
        // the cost and receiving nothing would make the weapon feel broken precisely in the fights it is most
        // wanted for.
        player.heal(SOUL_HEAL);

        spawnReapVfx(player.serverLevel(), target);
        player.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(),
                ModSounds.SOULREAPER_EXECUTE.get(), SoundSource.PLAYERS, 0.9f, 0.8f);

        return super.hurtEnemy(stack, target, attacker);
    }

    /** A rising column of soul flame -- the harvest, read upward rather than outward. */
    private void spawnReapVfx(ServerLevel level, LivingEntity target) {
        double radius = Math.max(0.5, target.getBbWidth() * 0.8);
        double centerY = target.getY() + target.getBbHeight() * 0.55;
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2.0 * i / 12.0;
            level.sendParticles(ParticleTypes.SOUL,
                    target.getX() + Math.cos(a) * radius,
                    centerY + Math.sin(a * 2.0) * 0.2,
                    target.getZ() + Math.sin(a) * radius,
                    1, -Math.cos(a) * 0.08, 0.04, -Math.sin(a) * 0.08, 0.02);
        }
        for (int i = 0; i < 12; i++) {
            level.sendParticles(ParticleTypes.SOUL,
                    target.getX(), target.getY() + target.getBbHeight() * (i / 12.0), target.getZ(),
                    1, 0.18, 0.0, 0.18, 0.04);
        }
        level.sendParticles(ParticleTypes.SCULK_SOUL,
                target.getX(), target.getY() + target.getBbHeight() * 0.7, target.getZ(),
                4, 0.2, 0.2, 0.2, 0.02);
        level.sendParticles(ParticleTypes.FLASH,
                target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                1, 0, 0, 0, 0);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.DARK, EquipmentRarity.LEGENDARY);
        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.title")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.reap.header",
                        pct(NORMAL_THRESHOLD))
                .withStyle(ChatFormatting.DARK_GREEN));
        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.reap.boss",
                        pct(BOSS_THRESHOLD))
                .withStyle(ChatFormatting.DARK_GRAY));

        // The cap is stated, and stated as the limit it is. A tooltip that promised an execute and then quietly
        // failed to kill a high-health boss would read as a bug every single time it happened.
        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.reap.cap",
                        plain(EXECUTE_CAP))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.reap.heal",
                        plain(SOUL_HEAL / 2f))
                .withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.reap.cooldown",
                        String.format("%.1f", COOLDOWN_TICKS / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static String plain(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }

    private static String pct(float fraction) {
        float p = fraction * 100f;
        return p == Math.rint(p) ? String.valueOf((int) p) : String.valueOf(p);
    }
}
