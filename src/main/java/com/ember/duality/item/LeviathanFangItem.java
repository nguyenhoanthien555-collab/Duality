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
 * Leviathan's Fang — a Light weapon that counts its own hits on a target and spends the sixth on damage
 * armour cannot stop, sized to what the target is.
 *
 * <p>The counter is per target <em>and</em> per wielder, held by {@link WeaponStacks}, and it lapses if the
 * player stops hitting. That combination is the whole mechanic: the payoff is not a cooldown that ticks
 * down while its owner does something else, it is a reward for staying on one enemy long enough to finish
 * the count. Switching targets does not lose the progress already made on the first one, which is what
 * makes it a commitment rather than a punishment.
 *
 * <p>The reward is {@link DualityDamageTypes#TRUE_STRIKE}, which is why the type had to exist at all. A
 * flat bonus that armour reduced would have been worth least against exactly the enemies worth spending
 * six hits on, and the weapon would have read as a worse sword with extra steps.
 *
 * <p>Ignoring armour was not enough on its own, and that is what this rework fixes. Almost nothing in this
 * game wears armour — a skeleton, a creeper, the Ender Dragon and the Warden all have zero — so "armour
 * cannot stop it" was a promise the game had no way to keep, and against the durable targets the count exists
 * to reward, a flat 18 was 9% of the smallest vanilla boss and under 2% of the largest. The payoff now scales
 * with what the target is: {@link LegendaryRules.Leviathan#deepWound} adds a share of the target's maximum
 * health on top of the flat floor, to a hard ceiling. Against an ordinary mob that is the 18 it always was;
 * against something with a health bar worth six committed hits it is the weapon's identity finally paying out.
 */
public class LeviathanFangItem extends SwordItem {

    /**
     * Hits on one target before the Fang spends them.
     *
     * <p>Six rather than eight. Eight is 4.0 seconds of uninterrupted commitment to a single enemy at this
     * weapon's swing rate, longer than most fights in the mod last against one target; six is 3.0, and that is
     * the difference between a mechanic that fires in a real fight and one a player only reads about on the
     * tooltip. Held in {@link LegendaryRules.Leviathan} with the rest of the tuning, where a test can reach it.
     */
    private static final int HITS_TO_PROC = LegendaryRules.Leviathan.HITS_TO_PROC;

    /**
     * The flat floor of Deep Wound, before the target's own size is added.
     *
     * <p>Unchanged at 18, deliberately. An ordinary mob is meant to see exactly the strike it always saw; the
     * buff is meant to arrive where the old number was worthless, not everywhere at once.
     */
    private static final float TRUE_DAMAGE_BASE = LegendaryRules.Leviathan.TRUE_DAMAGE_BASE;

    /** Share of the target's maximum health Deep Wound adds on top of the floor. */
    private static final float MAX_HEALTH_FRACTION = LegendaryRules.Leviathan.MAX_HEALTH_FRACTION;

    /**
     * Ceiling on one Deep Wound.
     *
     * <p>The cap is what makes a percentage of maximum health safe here. Without it the strike would grow
     * without bound against any modded entity with a large pool, and a true-damage instance that scales forever
     * is a weapon that trivialises exactly the fights it was priced against. The ceiling is reached at 700
     * maximum health, above every vanilla boss, so the curve is live across the range the mod actually contains
     * and flat beyond it.
     */
    private static final float TRUE_DAMAGE_CAP = LegendaryRules.Leviathan.TRUE_DAMAGE_CAP;

    /**
     * Cooldown on the proc, in ticks, per wielder rather than per target.
     *
     * <p>Eight seconds down to six. The cooldown was always the real pace limiter rather than the count — six
     * hits take 3.0 seconds and the lockout took eight — so shortening the count alone would have bought
     * almost nothing. Together they move Deep Wound from once every 8 seconds to once every 6.
     */
    private static final int COOLDOWN_TICKS = LegendaryRules.Leviathan.COOLDOWN_TICKS;

    /**
     * How long the count survives without a follow-up hit, in ticks.
     *
     * <p>Five seconds against a three second fill — more slack relative to the work than the old six against
     * four, and still shorter than the cooldown. That inequality is load-bearing: a window that outlasted the
     * lockout would let hits bank straight through it, and Deep Wound would land on the first swing after every
     * cooldown with no commitment asked for at all.
     */
    private static final int WINDOW_TICKS = LegendaryRules.Leviathan.WINDOW_TICKS;

    /** Counter store on the target, and the cooldown stamp on the wielder. */
    private static final String KEY_HITS = "duality_leviathan_hits";
    private static final String KEY_COOLDOWN = "duality_leviathan_cooldown";

    /**
     * 7.0 damage at 2.0 swings a second.
     *
     * <p>Deliberately the fastest bare swing of the new melee weapons at 2.0 a second, on a 7.0 per hit that
     * only Astral Fang's 6.0 undercuts. The Fang needs six hits to do the thing it exists for, so a slow
     * heavy line would have made its own mechanic unreachable in a fight shorter than the window; and it
     * needs to be visibly worse than the Eclipse Blade on the tooltip, because it is a cheaper recipe and its
     * advantage is conditional rather than flat. 14.0 melee against the blade's 16.2 is that difference
     * stated honestly.
     */
    /** v3.0.0 stat line & Maelstrom Riptide active skill tuning. */
    public static final float ATTACK_DAMAGE = 9.5f;
    public static final float ATTACK_SPEED = 2.0f;
    public static final int RIPTIDE_COOLDOWN_TICKS = 100;
    public static final double RIPTIDE_RADIUS = 6.0D;
    public static final int RIPTIDE_DETONATE_STACKS = 4;

    public LeviathanFangItem() {
        super(Tiers.NETHERITE, 5, -2.0F, new Item.Properties()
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
            performMaelstromRiptide(serverLevel, serverPlayer);
        }
        player.getCooldowns().addCooldown(this, RIPTIDE_COOLDOWN_TICKS);
        player.swing(hand, true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private void performMaelstromRiptide(ServerLevel level, ServerPlayer player) {
        long now = level.getGameTime();
        Vec3 center = player.position();
        AABB box = player.getBoundingBox().inflate(RIPTIDE_RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> WeaponTargeting.isHostile(player, e))) {
            Vec3 pull = center.subtract(target.position());
            double len = pull.horizontalDistance();
            if (len > 0.3D) {
                target.setDeltaMovement(target.getDeltaMovement().add(pull.x / len * 0.65D, 0.16D, pull.z / len * 0.65D));
                target.hurtMarked = true;
            }
            int stacks = WeaponStacks.stacks(target, KEY_HITS, player.getUUID(), now);
            if (stacks >= RIPTIDE_DETONATE_STACKS) {
                DualityDamageTypes.strike(target, player,
                        LegendaryRules.Leviathan.deepWound(target.getMaxHealth()));
                if (target.isAlive()) {
                    ElementAPI.addElement(target, ElementIds.WATER, 100, 1,
                            AfflictionSource.weapon(player.getUUID(), new ResourceLocation("duality", "leviathan_fang")));
                }
                WeaponStacks.clear(target, KEY_HITS, player.getUUID());
                spawnProcVfx(level, target);
                level.playSound(null, target.getX(), target.getY(), target.getZ(),
                        ModSounds.LEVIATHAN_PIERCE.get(), SoundSource.PLAYERS, 0.85f, 1.1f);
            } else if (target.isAlive()) {
                ElementAPI.addElement(target, ElementIds.WATER, 80, 1,
                        AfflictionSource.weapon(player.getUUID(), new ResourceLocation("duality", "leviathan_fang")));
            }
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.LEVIATHAN_RIPTIDE.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
        FactionWeaponVfxPacket.send(level, FactionWeaponVfxPacket.point(
                FactionWeaponVfxPacket.KIND_LEVIATHAN_RIPTIDE,
                player.getX(), player.getY() + 0.1D, player.getZ(), player.getYRot(), 1.0f, 5));
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        // hurtEnemy runs after the swing's own damage has landed, so the target may already be dead. Both
        // halves of the mechanic are pointless on a corpse, and the cooldown half is worse than pointless:
        // spending six seconds of proc on something that is already falling over is the kind of loss a
        // player cannot see the cause of.
        if (!target.isAlive()) return super.hurtEnemy(stack, target, attacker);

        long now = player.level().getGameTime();
        int hits = WeaponStacks.add(target, KEY_HITS, player.getUUID(), now, HITS_TO_PROC, WINDOW_TICKS);

        if (LegendaryRules.Leviathan.procs(hits, WeaponStacks.ready(player, KEY_COOLDOWN, now, COOLDOWN_TICKS))) {
            // Read at the moment of the strike, off the target being struck. A value cached when the count
            // started would be wrong for anything whose maximum health changes mid-fight, which the Boss
            // Framework's phase transitions do.
            DualityDamageTypes.strike(target, player,
                    LegendaryRules.Leviathan.deepWound(target.getMaxHealth()));
            if (target.isAlive()) {
                ElementAPI.addElement(target, ElementIds.WATER, 100, 1,
                        AfflictionSource.weapon(player.getUUID(), new ResourceLocation("duality", "leviathan_fang")));
            }

            // Cleared rather than decremented, and only on a proc that actually fired. A hit that finishes
            // the count while the cooldown is still running leaves the count standing at the cap, so the
            // wielder keeps the progress they earned and spends it the moment the proc returns -- but the
            // cap means they cannot bank a second one by holding the sixth hit.
            WeaponStacks.clear(target, KEY_HITS, player.getUUID());
            WeaponStacks.stamp(player, KEY_COOLDOWN, now);
            spawnProcVfx(player.serverLevel(), target);

            player.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    ModSounds.LEVIATHAN_PIERCE.get(), SoundSource.PLAYERS, 0.9f, 1.0f);
        } else if (LegendaryRules.Leviathan.readyTell(hits)) {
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
     * The fifth hit's tell: one more and the next swing spends the count.
     *
     * <p>State-driven rather than ambient. The Fang's mechanic is invisible without it — a player has no way
     * to count to six in a fight — and a tell that fired every hit would be noise rather than information.
     */
    private void spawnReadyTell(ServerLevel level, LivingEntity target) {
        Vec3 at = target.position().add(0, target.getBbHeight() * 0.6, 0);
        level.sendParticles(ParticleTypes.GLOW, at.x, at.y, at.z, 4, 0.25, 0.25, 0.25, 0.0);
    }

    /** A quiet target lock while the six-hit counter is being built. */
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
                        plain(TRUE_DAMAGE_BASE), pct(MAX_HEALTH_FRACTION), plain(TRUE_DAMAGE_CAP))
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

    /** {@code 0.06f} as "6", for the share-of-health line. */
    private static int pct(float fraction) {
        return Math.round(fraction * 100f);
    }
}
