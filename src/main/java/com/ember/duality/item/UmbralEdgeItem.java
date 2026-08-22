package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.equipment.EquipmentRarity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
 * Umbral Edge — a Darkness weapon that hits hardest at the end of a fight and disappears when it finishes one.
 *
 * <p>Umbral Strike scales on the fraction of health the target is missing, not on the amount. That distinction
 * is the whole balance of the weapon. Scaling on the amount would have made it a boss weapon and nothing else:
 * a 500-health Warden at half health is missing 250, and any per-point coefficient large enough to matter
 * against a 20-health zombie would be catastrophic against that. On the fraction, a target at 10% health is
 * worth the same multiplier whether it is a zombie or the Warden, the ceiling is a fixed 14 regardless of the
 * pool, and the weapon reads the same way in every fight.
 *
 * <p>The takedown reward is handled by {@link UmbralEdgeEvents}, which also owns the concealment state, because
 * concealment is a thing that happens to a player over time rather than a number this class can return.
 */
public class UmbralEdgeItem extends SwordItem {

    /**
     * Umbral Strike's floor, and the most the missing-health term can add on top of it.
     *
     * <p>4 against a target at full health, rising to 14 against one on the edge of death. Paced by the
     * cooldown at roughly 2.5 damage per second on average, on top of 13.3 of melee — 15.8 total, below
     * Thunderheart's 16.5, Leviathan's Fang's 16.25, Abyssal Cleaver's 16.1 and Bloodfire Reaver's 15.9,
     * which is where the fifth of the seven High-tier melee weapons sits.
     *
     * <p>14 is also the largest instant it can add, for 21 with the swing that carries it: 10.5% of the weakest
     * vanilla boss's 200 health. Lower than the Eclipse Blade's 12% ceiling, which is deliberate — this is the
     * weapon that is best when the target is nearly dead, and a weapon like that should not also have the
     * biggest number in the mod.
     */
    private static final float UMBRAL_BASE = 4f;
    private static final float UMBRAL_MAX_BONUS = 10f;

    /** Umbral Strike's cooldown, in ticks. */
    private static final int COOLDOWN_TICKS = 80;

    /** Cooldown stamp on the wielder, and the claim stamp on whatever they hit. */
    private static final String KEY_COOLDOWN = "duality_umbral_cooldown";
    static final String KEY_MARK = "duality_umbral_mark";

    /**
     * How long a hit leaves a claim on a target, in ticks.
     *
     * <p>Five seconds. This is what makes the takedown an assist rather than a last-hit race: a wielder who
     * fought something and did not land the final blow still earns the concealment, and a wielder who wandered
     * past a dying mob five seconds ago does not.
     */
    static final int RECENT_TICKS = 100;

    /**
     * 7.0 damage at 1.9 swings a second.
     *
     * <p>A shade faster than the Eclipse Blade and two full points weaker per hit. The Edge's output is meant to
     * arrive at the end of a fight rather than across it, so the base line is unremarkable on purpose — if the
     * stat line were also strong the missing-health scaling would be a bonus on top of a good weapon instead of
     * the reason to carry this one.
     */
    public UmbralEdgeItem() {
        super(Tiers.NETHERITE, 2, -2.1F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    /** Umbral Strike's damage against a target at the given health fraction. */
    public static float strikeDamage(float missingFraction) {
        float clamped = Math.max(0f, Math.min(1f, missingFraction));
        return UMBRAL_BASE + UMBRAL_MAX_BONUS * clamped;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        long now = player.level().getGameTime();

        // The claim is stamped even when the target is already dying and even when the strike is on cooldown,
        // because it is not part of the strike -- it is the record that this wielder was in this fight, and a
        // wielder whose killing blow lands while the strike is cooling has still earned their takedown.
        WeaponStacks.add(target, KEY_MARK, player.getUUID(), now, 1, RECENT_TICKS);

        if (!target.isAlive()) return super.hurtEnemy(stack, target, attacker);
        if (!WeaponStacks.ready(player, KEY_COOLDOWN, now, COOLDOWN_TICKS)) {
            return super.hurtEnemy(stack, target, attacker);
        }

        // Read after the swing has landed, which is the correct moment: hurtEnemy runs post-damage, so the
        // fraction already reflects the hit that triggered the strike and a target the swing brought low is
        // scaled on where it actually is rather than where it was.
        float max = target.getMaxHealth();
        float missing = max <= 0f ? 0f : 1f - (target.getHealth() / max);
        float damage = strikeDamage(missing);

        WeaponStacks.stamp(player, KEY_COOLDOWN, now);
        DualityDamageTypes.through(target,
                player.level().damageSources().indirectMagic(target, player), damage);
        spawnStrikeVfx(player.serverLevel(), target, missing);

        return super.hurtEnemy(stack, target, attacker);
    }

    /**
     * The strike: a collapsing shell of smoke whose tightness reads the target's remaining health.
     *
     * <p>Radius shrinks as the target weakens, so the shape carries the one number the mechanic runs on. A
     * fixed-size burst would have told the player a strike happened while hiding whether it was worth 4 or 14,
     * which is the only thing about it they can act on.
     */
    private void spawnStrikeVfx(ServerLevel level, LivingEntity target, float missingFraction) {
        double radius = 1.2 - 0.8 * missingFraction;
        int count = 10 + (int) (10 * missingFraction);

        for (int i = 0; i < count; i++) {
            double a = Math.PI * 2 * i / count;
            level.sendParticles(ParticleTypes.SMOKE,
                    target.getX() + Math.cos(a) * radius,
                    target.getY() + target.getBbHeight() * 0.5,
                    target.getZ() + Math.sin(a) * radius,
                    1, 0.0, 0.0, 0.0, 0.02);
        }
        level.sendParticles(ParticleTypes.SCULK_SOUL,
                target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                2, 0.1, 0.1, 0.1, 0.01);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.DARK, EquipmentRarity.LEGENDARY);
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.title")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        // Both ends of the range are stated. "Scales with missing health" is exactly the phrasing the Eclipse
        // Blade shipped for its own scaling passive, and it left players unable to tell whether the mechanic
        // was worth building around or worth ignoring.
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.strike.header",
                        plain(UMBRAL_BASE), plain(UMBRAL_BASE + UMBRAL_MAX_BONUS))
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.strike.fraction")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.strike.cooldown",
                        String.format("%.1f", COOLDOWN_TICKS / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.conceal.header",
                        String.format("%.1f", UmbralEdgeEvents.CONCEAL_TICKS / 20.0))
                .withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.conceal.assist",
                        RECENT_TICKS / 20)
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.conceal.breaks")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static String plain(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }
}
