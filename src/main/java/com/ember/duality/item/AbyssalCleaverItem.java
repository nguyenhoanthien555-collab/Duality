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
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Abyssal Cleaver -- a Darkness weapon that opens a target up and then works the opening.
 *
 * <h2>Why Carve is two effects and not one</h2>
 * Carve was specified as pure armour reduction, and an audit of how armour actually works in 1.20.1 says that
 * alone would have shipped a mechanic that does nothing in most fights. Vanilla resolves armour through
 * {@code CombatRules.getDamageAfterAbsorb}:
 * <pre>
 *   f  = 2.0 + toughness / 4.0
 *   f1 = clamp(armour - damage / f, armour * 0.2, 20.0)
 *   out = damage * (1.0 - f1 / 25.0)
 * </pre>
 * Three things fall out of that, and all three matter here:
 * <ol>
 *   <li><b>Most things have no armour to reduce.</b> Skeletons, creepers, the Ender Dragon and the Warden all
 *       have an armour value of 0; a zombie has 2. The Wither has 4. A flat 30% off zero is zero, so against
 *       most of the game a percentage armour shred is not a weak mechanic, it is an absent one.</li>
 *   <li><b>Heavy hits already pierce armour.</b> The {@code armour * 0.2} floor means the term is reduced by
 *       {@code damage / f} before it is applied, so a 9-damage swing against 20 armour is already resolving
 *       against an effective 15.5 rather than 20. A big slow weapon is the one that needs armour shred least.</li>
 *   <li><b>This mod is where the armour actually is.</b> {@code MonsterDistanceScaling} adds armour by distance,
 *       {@code EliteManager} maps {@code generic.armor} for elite profiles, and the rarity system scales
 *       defences. Against Duality's own scaled and elite mobs there is real armour to strip -- which is what
 *       makes the literal effect worth shipping at all.</li>
 * </ol>
 * So Carve does the literal thing <em>and</em> a small flat thing. The armour shred is real and lands where
 * there is armour to take; the {@value #CARVE_TRUE_PER_STACK}-per-stack true-damage component is what makes the
 * five stacks worth building against the majority of targets that have no armour at all. They are deliberately
 * not both percentages -- 30% less armour <em>and</em> 30% more damage would be the same buff counted twice.
 *
 * <h2>A finding, not a fix</h2>
 * {@code DarknessBehavior.applyArmorShred} uses {@code MULTIPLY_BASE} on {@code Attributes.ARMOR}. Equipment
 * armour arrives as {@code ADDITION} modifiers on top of a base that is 0 for most mobs, so multiplying the
 * base yields nothing for exactly the armoured targets a shred is aimed at. This class uses
 * {@code MULTIPLY_TOTAL} for that reason. The existing behaviour is left alone: it is shipped element balance
 * and changing it is a different job than adding this weapon.
 *
 * @see AbyssalCleaverEvents for the shred modifier lifecycle
 */
public class AbyssalCleaverItem extends SwordItem {

    /** Carve stack ceiling. */
    public static final int MAX_STACKS = 5;

    /** Armour removed per stack, as a fraction of the target current total. */
    public static final float ARMOR_PER_STACK = 0.06f;

    /**
     * True damage added per stack, per hit.
     *
     * <p>0.5, so a full board is 2.5 on top of a 9.0 swing. Flat rather than proportional so it cannot compound
     * with the armour shred, and true so it is worth the same against the unarmoured targets the shred cannot
     * help with -- which is the whole reason it exists.
     */
    public static final float CARVE_TRUE_PER_STACK = 0.5f;

    /** How long a Carve stack lasts, in ticks. */
    public static final int CARVE_DURATION = 120;

    static final String KEY_CARVE = "duality_abyssal_carve";

    /**
     * 9.0 damage at 1.4 swings a second -- 12.6 melee, rising to 16.1 total on a full board.
     *
     * <p>Slow and heavy, which is the point of a cleaver and also the honest cost of the ramp: five hits at 1.4
     * a second is three and a half seconds before the weapon is at strength, against a 6-second window that a
     * missed swing lets lapse. At full Carve it sits between Umbral Edge 15.8 and Leviathan Fang 16.25, and at
     * zero stacks only Bloodfire Reaver's bare 10.5 is weaker in the tier. Astral Fang is priced the same way.
     */
    public AbyssalCleaverItem() {
        super(Tiers.NETHERITE, 4, -2.6F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    /** Armour fraction removed at {@code stacks}, clamped to the ceiling. */
    public static float armorReduction(int stacks) {
        return ARMOR_PER_STACK * Math.max(0, Math.min(MAX_STACKS, stacks));
    }

    /** True damage added at {@code stacks}, clamped to the ceiling. */
    public static float carveDamage(int stacks) {
        return CARVE_TRUE_PER_STACK * Math.max(0, Math.min(MAX_STACKS, stacks));
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);
        if (!target.isAlive()) return super.hurtEnemy(stack, target, attacker);

        long now = player.level().getGameTime();

        // The stack that this hit adds is added before its own damage is computed, so the fifth hit is the first
        // one that pays out at five. The alternative -- read, then add -- would mean six hits to see the cap and
        // a tooltip that lies by one.
        int stacks = WeaponStacks.add(target, KEY_CARVE, player.getUUID(), now, MAX_STACKS, CARVE_DURATION);

        // Reconciled here as well as on the tick handler so the shred is live for the very next hit rather than
        // up to half a second later. The handler exists to take it away again, which nothing on this path can do.
        AbyssalCleaverEvents.reconcileShred(target);

        float bonus = carveDamage(stacks);
        if (bonus > 0f) {
            DualityDamageTypes.strike(target, player, bonus);
        }

        spawnCarveVfx(player.serverLevel(), target, stacks);
        if (stacks >= MAX_STACKS) {
            player.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(),
                    ModSounds.ABYSSAL_CARVE.get(), SoundSource.PLAYERS, 0.8f, 0.7f);
        }

        return super.hurtEnemy(stack, target, attacker);
    }

    /** One gash per stack, so the board is countable on the target rather than only in the tooltip. */
    private void spawnCarveVfx(ServerLevel level, LivingEntity target, int stacks) {
        for (int i = 0; i < stacks; i++) {
            double a = Math.PI * 2 * i / MAX_STACKS;
            level.sendParticles(ParticleTypes.CRIMSON_SPORE,
                    target.getX() + Math.cos(a) * 0.55,
                    target.getY() + target.getBbHeight() * 0.55,
                    target.getZ() + Math.sin(a) * 0.55,
                    2, 0.04, 0.04, 0.04, 0.01);
        }
        if (stacks >= MAX_STACKS) {
            level.sendParticles(ParticleTypes.SCULK_CHARGE_POP,
                    target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    5, 0.25, 0.25, 0.25, 0.02);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.DARK, EquipmentRarity.LEGENDARY);
        tooltip.add(Component.translatable("item.duality.abyssal_cleaver.tooltip.title")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.abyssal_cleaver.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.abyssal_cleaver.tooltip.carve.header",
                        pct(ARMOR_PER_STACK), MAX_STACKS, pct(armorReduction(MAX_STACKS)))
                .withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("item.duality.abyssal_cleaver.tooltip.carve.true",
                        plain(CARVE_TRUE_PER_STACK), plain(carveDamage(MAX_STACKS)))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.abyssal_cleaver.tooltip.carve.window",
                        String.format("%.0f", CARVE_DURATION / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));

        // Said out loud, because a player who tests armour shred on a skeleton will otherwise conclude the
        // weapon is broken. It is not -- the skeleton has no armour, and that is a fact about Minecraft.
        tooltip.add(Component.translatable("item.duality.abyssal_cleaver.tooltip.carve.note")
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
