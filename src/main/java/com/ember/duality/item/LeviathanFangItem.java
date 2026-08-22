package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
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
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Leviathan's Fang — a Light weapon that counts its own hits on a target and spends the eighth on damage
 * armour cannot stop.
 *
 * <p>The counter is per target <em>and</em> per wielder, held by {@link WeaponStacks}, and it lapses if the
 * player stops hitting. That combination is the whole mechanic: the payoff is not a cooldown that ticks
 * down while its owner does something else, it is a reward for staying on one enemy long enough to finish
 * the count. Switching targets does not lose the progress already made on the first one, which is what
 * makes it a commitment rather than a punishment.
 *
 * <p>The reward is {@link DualityDamageTypes#TRUE_STRIKE}, which is why the type had to exist at all. A
 * flat bonus that armour reduced would have been worth least against exactly the enemies worth spending
 * eight hits on, and the weapon would have read as a worse sword with extra steps. Ignoring armour instead
 * inverts the curve: against an unarmoured mob the eighth hit is worth exactly the 18 points a flat bonus
 * would have been, and against a heavily armoured one it is worth more than the seven that set it up.
 */
public class LeviathanFangItem extends SwordItem {

    /** Hits on one target before the Fang spends them. */
    private static final int HITS_TO_PROC = 8;

    /**
     * True damage the eighth hit adds.
     *
     * <p>Paced by the cooldown rather than by the count: eight hits take 4.0 seconds at this weapon's swing
     * rate, which is half the 8 second cooldown, so the cooldown is the real limit and 18 damage every 8
     * seconds is 2.25 damage per second on top of 14.0 of melee. That puts the Fang at 16.25 against the
     * Aethernox Bow's 20.0 and the Eclipse Blade's 24.84, which is where a High-tier recipe belongs
     * underneath two Very High ones.
     *
     * <p>The largest instant it can produce is 25.0 — one 7.0 swing plus this — against the weakest vanilla
     * boss's 200 health, so 12.5%, in line with the blade's 12% detonation ceiling. Nothing multiplies it:
     * the strike is a separate damage instance with {@code scaling: never}, so difficulty does not touch it
     * and no on-hit handler in the mod reads a true-strike source as a melee swing.
     */
    private static final float TRUE_DAMAGE = 18f;

    /** Cooldown on the proc, in ticks, per wielder rather than per target. */
    private static final int COOLDOWN_TICKS = 160;

    /**
     * How long the count survives without a follow-up hit, in ticks.
     *
     * <p>Six seconds against a four second fill. Tight enough that the count is a record of a fight in
     * progress rather than a balance a player can leave lying on a mob and come back to, and loose enough
     * that one missed swing or one dodge does not throw the whole thing away.
     */
    private static final int WINDOW_TICKS = 120;

    /** Counter store on the target, and the cooldown stamp on the wielder. */
    private static final String KEY_HITS = "duality_leviathan_hits";
    private static final String KEY_COOLDOWN = "duality_leviathan_cooldown";

    /**
     * 7.0 damage at 2.0 swings a second.
     *
     * <p>Deliberately the fastest bare swing of the new melee weapons at 2.0 a second, on a 7.0 per hit that
     * only Astral Fang's 6.0 undercuts. The Fang needs eight hits to do the thing it exists for, so a slow
     * heavy line would have made its own mechanic unreachable in a fight shorter than the window; and it
     * needs to be visibly worse than the Eclipse Blade on the tooltip, because it is a cheaper recipe and its
     * advantage is conditional rather than flat. 14.0 melee against the blade's 16.2 is that difference
     * stated honestly.
     */
    public LeviathanFangItem() {
        super(Tiers.NETHERITE, 2, -2.0F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        // hurtEnemy runs after the swing's own damage has landed, so the target may already be dead. Both
        // halves of the mechanic are pointless on a corpse, and the cooldown half is worse than pointless:
        // spending eight seconds of proc on something that is already falling over is the kind of loss a
        // player cannot see the cause of.
        if (!target.isAlive()) return super.hurtEnemy(stack, target, attacker);

        long now = player.level().getGameTime();
        int hits = WeaponStacks.add(target, KEY_HITS, player.getUUID(), now, HITS_TO_PROC, WINDOW_TICKS);

        if (hits >= HITS_TO_PROC && WeaponStacks.ready(player, KEY_COOLDOWN, now, COOLDOWN_TICKS)) {
            DualityDamageTypes.strike(target, player, TRUE_DAMAGE);

            // Cleared rather than decremented, and only on a proc that actually fired. A hit that finishes
            // the count while the cooldown is still running leaves the count standing at the cap, so the
            // wielder keeps the progress they earned and spends it the moment the proc returns -- but the
            // cap means they cannot bank a second one by holding the eighth hit.
            WeaponStacks.clear(target, KEY_HITS, player.getUUID());
            WeaponStacks.stamp(player, KEY_COOLDOWN, now);
            spawnProcVfx(player.serverLevel(), target);

            player.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    ModSounds.LEVIATHAN_PIERCE.get(), SoundSource.PLAYERS, 0.9f, 1.0f);
        } else if (hits == HITS_TO_PROC - 1) {
            spawnReadyTell(player.serverLevel(), target);
        } else {
            spawnChargeTell(player.serverLevel(), target, hits);
        }

        return super.hurtEnemy(stack, target, attacker);
    }

    /**
     * The proc: a fang driven through the target and a ring closing under it.
     *
     * <p>Two shapes rather than a scatter, because the player needs to read "that hit was the different one"
     * from the shape alone at the moment it happens. The line is vertical and tight to the hitbox so it
     * cannot be confused with the Eclipse Blade's counter-rotating orbit, and the ring is at the feet where
     * nothing else in the mod draws.
     */
    private void spawnProcVfx(ServerLevel level, LivingEntity target) {
        double h = target.getBbHeight();
        level.sendParticles(ParticleTypes.FLASH,
                target.getX(), target.getY() + h * 0.55, target.getZ(), 1, 0, 0, 0, 0);
        for (int i = 0; i < 10; i++) {
            double t = i / 9.0;
            level.sendParticles(ParticleTypes.END_ROD,
                    target.getX(), target.getY() + h * t, target.getZ(),
                    1, 0.05, 0.02, 0.05, 0.01);
            if (i % 2 == 0) {
                level.sendParticles(ParticleTypes.BUBBLE,
                        target.getX(), target.getY() + h * t, target.getZ(),
                        1, 0.08, 0.04, 0.08, 0.01);
            }
        }

        double radius = target.getBbWidth() * 0.9;
        for (int i = 0; i < 14; i++) {
            double a = Math.PI * 2 * i / 14.0;
            level.sendParticles(ParticleTypes.GLOW,
                    target.getX() + Math.cos(a) * radius,
                    target.getY() + 0.1,
                    target.getZ() + Math.sin(a) * radius,
                    1, 0.0, 0.02, 0.0, 0.0);
        }
        level.sendParticles(ParticleTypes.GLOW,
                target.getX(), target.getY() + h * 0.55, target.getZ(),
                8, 0.35, h * 0.35, 0.35, 0.02);
    }

    /**
     * The seventh hit's tell: one more and the next swing spends the count.
     *
     * <p>State-driven rather than ambient. The Fang's mechanic is invisible without it — a player has no way
     * to count to eight in a fight — and a tell that fired every hit would be noise rather than information.
     */
    private void spawnReadyTell(ServerLevel level, LivingEntity target) {
        Vec3 at = target.position().add(0, target.getBbHeight() * 0.6, 0);
        level.sendParticles(ParticleTypes.GLOW, at.x, at.y, at.z, 4, 0.25, 0.25, 0.25, 0.0);
    }

    /** A quiet target lock while the eight-hit counter is being built. */
    private void spawnChargeTell(ServerLevel level, LivingEntity target, int hits) {
        Vec3 at = target.position().add(0, target.getBbHeight() * 0.55, 0);
        level.sendParticles(ParticleTypes.GLOW, at.x, at.y, at.z,
                1, 0.10 + hits * 0.02, 0.10, 0.10 + hits * 0.02, 0.0);
        level.sendParticles(ParticleTypes.BUBBLE, at.x, at.y, at.z,
                1, 0.12, 0.12, 0.12, 0.01);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.LIGHT, EquipmentRarity.LEGENDARY);
        tooltip.add(Component.translatable("item.duality.leviathans_fang.tooltip.title")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.leviathans_fang.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        // Every number the mechanic runs on is stated, and every one of them is read from the constant
        // above rather than written into the language file. The Eclipse Blade shipped for a while with a
        // detonation whose size appeared nowhere on the tooltip; the only reliable fix is for the text to
        // have no numbers of its own to go stale.
        tooltip.add(Component.translatable("item.duality.leviathans_fang.tooltip.count.header", HITS_TO_PROC)
                .withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.translatable("item.duality.leviathans_fang.tooltip.count.true_damage",
                        plain(TRUE_DAMAGE))
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.duality.leviathans_fang.tooltip.count.pierces")
                .withStyle(ChatFormatting.DARK_AQUA));
        tooltip.add(Component.translatable("item.duality.leviathans_fang.tooltip.count.window",
                        String.format("%.1f", WINDOW_TICKS / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.leviathans_fang.tooltip.count.cooldown",
                        String.format("%.1f", COOLDOWN_TICKS / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.leviathans_fang.tooltip.count.per_target")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    /** {@code 18f} as "18", so a whole number does not reach the tooltip with a decimal point on it. */
    private static String plain(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }
}
