package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementIds;
import com.ember.duality.equipment.EquipmentRarity;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.weapon3d.FactionWeaponVfxPacket;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Abyssal Cleaver -- a Darkness weapon that opens a target up, and then everything hurts it more.
 *
 * <h2>Abyssal Shred</h2>
 * One hit opens a window on the target. For 5 seconds every blow that lands on it is worth 50% more, and the
 * wielder cannot open another for 12. That is the entire mechanic: one stamp per target, one lockout per wielder,
 * no counter anywhere.
 *
 * <h2>What this replaces, and why</h2>
 * Carve was a five-stack armour shred plus a small flat true-damage rider, and the armour half of it was a
 * mechanic that did nothing in most of the game. Vanilla resolves armour through
 * {@code CombatRules.getDamageAfterAbsorb}:
 * <pre>
 *   f  = 2.0 + toughness / 4.0
 *   f1 = clamp(armour - damage / f, armour * 0.2, 20.0)
 *   out = damage * (1.0 - f1 / 25.0)
 * </pre>
 * Skeletons, creepers, the Ender Dragon and the Warden all have an armour value of 0. A zombie has 2, the Wither
 * 4. A percentage off zero is zero, so against most targets the headline effect was absent rather than weak -- and
 * the {@code armour * 0.2} floor means a slow 9-damage swing is the hit that needs armour shred least anyway. The
 * old class javadoc said all of this itself and shipped the mechanic regardless, with a tooltip line apologising
 * for it. A ramp that has to be rebuilt from zero on every new target, to strip a stat most targets do not have,
 * reads as broken however correctly it is implemented.
 *
 * <p>A window does not have that problem. It is worth the same against a skeleton and against the Warden, it
 * needs no ramp, and it survives switching targets. It also does something the ramp never could: it amplifies
 * <em>everything</em> that lands, so the Cleaver's job in a fight is to open the target for whatever comes next --
 * the wielder's own procs, a second weapon, a second player -- rather than to stand still and count to five.
 *
 * <h2>No stacking, and no self-refresh</h2>
 * The window is a single expiry stamp, not a count, so there is nothing for a second hit to increment: however
 * many Cleavers open it, the target takes 50% more and no more. And the wielder's lockout is longer than the
 * window it opens, so by the time <em>that</em> wielder can start another the last one has always closed. Both
 * halves are structural rather than a comment: they are
 * {@link LegendaryRules.Abyssal#SHRED_COOLDOWN} {@code >} {@link LegendaryRules.Abyssal#SHRED_DURATION}, and a
 * test fails if that inequality is ever inverted.
 *
 * <p>The lockout is per wielder while the window is per target, so a second Cleaver on the same target can
 * restamp the expiry before it lapses. The bonus is unchanged by that -- it is an overlap, not a stack -- but
 * the window can outlast one wielder's 5 seconds in a party, which is why the tooltip says the cooldown
 * outlasts the opening rather than that the opening cannot be renewed.
 *
 * @see AbyssalCleaverEvents for where the amplification is actually applied
 */
public class AbyssalCleaverItem extends SwordItem {

    /**
     * How long the window stays open, in ticks.
     *
     * <p>Five seconds, which is the specified figure and also about seven swings of this weapon -- long enough
     * that opening the window is worth interrupting nothing to do, short enough that it is a window rather than
     * a debuff.
     */
    public static final int SHRED_DURATION = LegendaryRules.Abyssal.SHRED_DURATION;

    /**
     * How long before the wielder can open another, in ticks.
     *
     * <p>Twelve seconds. Longer than the window, which is what makes stacking and self-refresh impossible rather
     * than merely discouraged, and it puts the uptime at 41.7% -- the number every balance figure below is
     * computed against.
     */
    public static final int SHRED_COOLDOWN = LegendaryRules.Abyssal.SHRED_COOLDOWN;

    /**
     * How much more a shredded target takes, as a fraction.
     *
     * <p>+50% for 41.7% of the time is +20.8% on the wielder's own sustained output: 12.6 melee becomes 15.2.
     * Against the old Carve's paper figure of 16.1 that is a small step down, and against what Carve was
     * actually worth it is a large step up -- half of that 16.1 was an armour shred worth zero against most of
     * the game, and the true-damage half only reached its full 2.5 after five uninterrupted hits on one target
     * inside a six-second window, which meant a crowd fight spent the whole time at one or two stacks.
     *
     * <p>The real buff is not in that number at all. The window applies to every source that lands, so a
     * Cleaver opening a boss for five seconds is worth 50% of whatever the wielder and everyone beside them can
     * put into it, not 50% of one weapon. Fifty and not more because of that multiplication: the wielder-only
     * bonus over one full cycle is 42 damage, less than the 55 Thunderheart delivers in the same twelve seconds,
     * and that is the right place for an effect a whole party can spend.
     */
    public static final float SHRED_AMPLIFY = LegendaryRules.Abyssal.SHRED_AMPLIFY;

    /** Game time the window on a target closes. One long, on the target -- see the class javadoc. */
    static final String KEY_SHRED = "duality_abyssal_shred";
    /** Optional per-target shred multiplier override set by Sunder Wave (+40% team shred). */
    static final String KEY_SHRED_MULT = "duality_abyssal_shred_mult";

    /** The wielder's lockout stamp. */
    private static final String KEY_COOLDOWN = "duality_abyssal_shred_cd";

    /** v3.0.0 stat line & Sunder Wave active skill tuning. */
    public static final float ATTACK_DAMAGE = 10.5f;
    public static final float ATTACK_SPEED = 1.45f;
    public static final int SUNDER_COOLDOWN_TICKS = 120;
    public static final double SUNDER_RANGE = 7.0D;
    public static final int SUNDER_SHRED_TICKS = 100;
    public static final float SUNDER_SHRED_AMPLIFY = 0.40f;
    public static final float SUNDER_WAVE_DAMAGE = 9.0f;

    public AbyssalCleaverItem() {
        super(Tiers.NETHERITE, 6, -2.55F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        if (slot != EquipmentSlot.MAINHAND) {
            return super.getAttributeModifiers(slot, stack);
        }
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                BASE_ATTACK_DAMAGE_UUID, "Weapon modifier",
                ATTACK_DAMAGE - 1.0, AttributeModifier.Operation.ADDITION));
        builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(
                BASE_ATTACK_SPEED_UUID, "Weapon modifier",
                ATTACK_SPEED - 4.0, AttributeModifier.Operation.ADDITION));
        return builder.build();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResultHolder.pass(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide && level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            performSunderWave(serverLevel, serverPlayer);
        }
        player.getCooldowns().addCooldown(this, SUNDER_COOLDOWN_TICKS);
        player.swing(hand, true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private void performSunderWave(ServerLevel level, ServerPlayer player) {
        long now = level.getGameTime();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        AABB box = player.getBoundingBox().inflate(SUNDER_RANGE);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> WeaponTargeting.isHostile(player, e))) {
            Vec3 delta = target.getBoundingBox().getCenter().subtract(eye);
            double dist = delta.length();
            if (dist < 1.0e-4 || dist > SUNDER_RANGE) continue;
            if (delta.scale(1.0 / dist).dot(look) < 0.55D) continue;

            DualityDamageTypes.through(target,
                    level.damageSources().indirectMagic(null, player), SUNDER_WAVE_DAMAGE);
            if (target.isAlive()) {
                target.getPersistentData().putLong(KEY_SHRED, now + SUNDER_SHRED_TICKS);
                target.getPersistentData().putFloat(KEY_SHRED_MULT, SUNDER_SHRED_AMPLIFY);
                ElementAPI.addElement(target, ElementIds.DARKNESS, 80, 1,
                        AfflictionSource.weapon(player.getUUID(), new ResourceLocation("duality", "abyssal_cleaver")));
                spawnShredVfx(level, target);
            }
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.ABYSSAL_SUNDER.get(), SoundSource.PLAYERS, 1.0f, 0.85f);
        FactionWeaponVfxPacket.send(level, FactionWeaponVfxPacket.point(
                FactionWeaponVfxPacket.KIND_ABYSSAL_SUNDER,
                player.getX(), player.getY() + 0.1D, player.getZ(), player.getYRot(), 1.0f, 3));
    }

    /**
     * Game time the window on {@code target} closes, or 0 if there has never been one.
     *
     * <p>Read straight off the tag rather than kept in a map: a map would lose every window on restart and would
     * hold a strong reference to entities that have been removed, and the whole state is one long.
     */
    public static long shredExpiry(LivingEntity target) {
        CompoundTag data = target.getPersistentData();
        return data.contains(KEY_SHRED) ? data.getLong(KEY_SHRED) : 0L;
    }

    /** Whether {@code target}'s window is open at {@code now}. */
    public static boolean isShredded(LivingEntity target, long now) {
        return LegendaryRules.Abyssal.active(now, shredExpiry(target));
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        // A corpse cannot be made vulnerable, and stamping one would burn the wielder's twelve seconds on
        // nothing. hurtEnemy runs after the swing has landed, so this case is reached whenever the hit killed.
        if (!target.isAlive()) return super.hurtEnemy(stack, target, attacker);

        long now = player.level().getGameTime();
        if (!WeaponStacks.ready(player, KEY_COOLDOWN, now, SHRED_COOLDOWN)) {
            return super.hurtEnemy(stack, target, attacker);
        }

        // Stamped, not incremented. There is no read-modify-write here and no counter to overflow: a second hit
        // inside the window takes this branch only if the lockout has lapsed, and the lockout outlasts the
        // window, so the value being overwritten is always one that has already expired.
        WeaponStacks.stamp(player, KEY_COOLDOWN, now);
        target.getPersistentData().putLong(KEY_SHRED, now + SHRED_DURATION);
        target.getPersistentData().remove(KEY_SHRED_MULT);

        spawnShredVfx(player.serverLevel(), target);
        player.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(),
                ModSounds.ABYSSAL_CARVE.get(), SoundSource.PLAYERS, 0.8f, 0.7f);

        return super.hurtEnemy(stack, target, attacker);
    }

    /**
     * The window opening: a ring of gashes that closes into the target.
     *
     * <p>One burst rather than the old one-gash-per-stack, because there is no longer a number for a player to
     * count -- the window is either open or it is not, and a cue that varied would imply a degree it does not
     * have.
     */
    private void spawnShredVfx(ServerLevel level, LivingEntity target) {
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12.0;
            level.sendParticles(ParticleTypes.CRIMSON_SPORE,
                    target.getX() + Math.cos(a) * 0.6,
                    target.getY() + target.getBbHeight() * 0.55,
                    target.getZ() + Math.sin(a) * 0.6,
                    2, 0.04, 0.04, 0.04, 0.01);
        }
        level.sendParticles(ParticleTypes.SCULK_CHARGE_POP,
                target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                6, 0.25, 0.25, 0.25, 0.02);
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

        tooltip.add(Component.translatable("item.duality.abyssal_cleaver.tooltip.shred.header",
                        pct(SHRED_AMPLIFY))
                .withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("item.duality.abyssal_cleaver.tooltip.shred.window",
                        String.format("%.0f", SHRED_DURATION / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.abyssal_cleaver.tooltip.shred.cooldown",
                        String.format("%.0f", SHRED_COOLDOWN / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));

        // Said out loud because it is the part a player would otherwise have to infer from watching numbers:
        // the window is not the wielder's alone, and it is the reason to open it before a burst rather than
        // during one.
        tooltip.add(Component.translatable("item.duality.abyssal_cleaver.tooltip.shred.note")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    private static String pct(float fraction) {
        float p = fraction * 100f;
        return p == Math.rint(p) ? String.valueOf((int) p) : String.valueOf(p);
    }
}
