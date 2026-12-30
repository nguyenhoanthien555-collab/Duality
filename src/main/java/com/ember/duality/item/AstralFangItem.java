package com.ember.duality.item;

import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.alignment.Affinity;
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
 * Astral Fang — a Light weapon whose whole output is a function of how much Light the wielder is actually
 * wearing.
 *
 * <p>It counts stacks through {@link AlignmentManager#getItemCounts(java.util.UUID)}, which is the one thing
 * worth being precise about. That method returns counts taken from the <em>active</em> equipment set, after
 * suppression, which the alignment system recomputes on every Curios poll. So three properties come for free
 * and none of them are implemented here: the count is data-driven from each item's declared affinity rather
 * than from a list of names this class would have to be edited to extend; it reacts to equipment changes
 * within a poll; and an item that is equipped but suppressed by the wielder's dominance does <em>not</em>
 * count, which is the EQUIPPED-is-not-ACTIVE rule the rest of the mod already obeys.
 *
 * <p>Counting by name instead would have been the obvious shortcut and it would have been wrong in all three
 * directions at once: silently stale as items are added, blind to suppression, and a second definition of
 * "is this a Light item" competing with the one the alignment system already owns.
 *
 * <p>The two percentage bonuses that are attributes — attack speed and physical damage — are applied by
 * {@link AstralFangEvents}, because an attribute modifier is a thing held on the player and reconciled, not
 * a number returned from a method. The third, the Light-damage bonus, is applied here, and what it applies to
 * is a deliberate narrowing: see {@link #LIGHT_ON_HIT}.
 */
public class AstralFangItem extends SwordItem {

    /** The ceiling on counted Light items. Five, so a full loadout is reachable but not open-ended. */
    public static final int MAX_STACKS = LegendaryRules.AstralFang.MAX_STACKS;

    /**
     * Per-stack bonuses. Attack speed and physical damage are attributes; the Light figure scales
     * {@link #LIGHT_ON_HIT}.
     *
     * <p>At the cap these are +40% attack speed, +25% physical and +30% Light, up from +25%, +17.5% and
     * +17.5%. The old rates asked the player to give up every Dark item in the mod and five equipment slots
     * for a quarter more swing speed, which is not a bargain anybody has to think about -- the commitment was
     * priced below what it costs. Public because the tooltip is not the only reader: {@link AstralFangEvents}
     * applies two of the three, and a weapon whose stated bonus and applied bonus come from different literals
     * is a weapon that will eventually advertise a number it does not give.
     */
    public static final float SPEED_PER_STACK = LegendaryRules.AstralFang.SPEED_PER_STACK;
    public static final float PHYSICAL_PER_STACK = LegendaryRules.AstralFang.PHYSICAL_PER_STACK;
    public static final float LIGHT_PER_STACK = LegendaryRules.AstralFang.LIGHT_PER_STACK;

    /**
     * Light-element damage dealt on every hit, before the per-stack bonus.
     *
     * <p>This exists because of a gap worth stating plainly rather than papering over. Nothing in the mod
     * classifies a {@link net.minecraft.world.damagesource.DamageSource} by element — {@code ElementAPI} is
     * an affliction system, so "Light damage" is not a cross-cutting quantity there is any hook to amplify.
     * The honest options were to invent that classification as a new subsystem, or to scope the bonus to Light
     * damage this weapon itself deals. The second is what this is: a small Light component on every hit, which
     * the Light bonus then scales, and which also gives the weapon a reason to be the Light weapon rather than
     * a stat stick with Light-coloured lore.
     *
     * <p>One damage to two and a half. One was small enough that the line existed mainly to justify the word
     * "Light" on the tooltip: 1.6 damage a second bare, and 2.35 at a full board, against a melee line the
     * weapon is deliberately bad at. Two and a half makes it the part of the weapon that is actually always
     * on -- 4.0 a second bare and 7.3 at the cap -- which is what a sustained-damage identity has to mean if
     * it is not going to be a burst weapon with different words.
     */
    private static final float LIGHT_ON_HIT = LegendaryRules.AstralFang.LIGHT_ON_HIT;

    /**
     * The affliction the Light component leaves, in ticks and intensity.
     *
     * <p>Two seconds to three. Every hit reapplies it, so the duration is not what makes the affliction
     * frequent -- what it changes is whether the affliction is still on the target during the gap after the
     * wielder stops swinging, which is the window anything else reacts into.
     */
    private static final int LIGHT_DURATION = LegendaryRules.AstralFang.LIGHT_DURATION;
    private static final int LIGHT_INTENSITY = LegendaryRules.AstralFang.LIGHT_INTENSITY;

    /**
     * 6.0 damage at 1.6 swings a second — the weakest line in the mod, and the wider total-DPS span of the
     * two Medium recipes on top of it.
     *
     * <p>Deliberately weak, because the stat line is not what this weapon is. Bare it is 9.6 damage a second
     * plus its Light component, or 13.6 total, which is worse than several of the weapons it sits beside; at
     * five Light items it is 7.5 a hit at 2.24 a second plus a scaled component, or 24.1. That 13.6-to-24.1
     * span is the mechanic, and it only exists if the bottom of it is genuinely low.
     *
     * <p>Diamond tier for the same reason Stormchain is: these are the two Medium-cost recipes and the tooltip
     * should say so. The ceiling landing just under the Eclipse Blade's 24.8 is intentional and it is the whole
     * of this weapon's buff — a Medium recipe is allowed to reach the mod's Legendary benchmark, but only by
     * spending five equipment slots on one alignment, giving up every Dark item in the mod to do it, and taking
     * none of it as burst. Every point of that 24.1 is continuous: there is no window, no cooldown and no
     * banked resource anywhere in this weapon, which is exactly what keeps it distinct from the three Light
     * weapons that all pay out in one moment.
     */
    /** v3.0.0 stat line & Starlight Lunge active skill tuning. */
    public static final float ATTACK_DAMAGE = 7.5f;
    public static final float ATTACK_SPEED = 1.9f;
    public static final int LUNGE_COOLDOWN_TICKS = 70;
    public static final double LUNGE_DISTANCE = 5.0D;

    public AstralFangItem() {
        super(Tiers.DIAMOND, 3, -2.1F, new Item.Properties()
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
            performStarlightLunge(serverLevel, serverPlayer);
        }
        player.getCooldowns().addCooldown(this, LUNGE_COOLDOWN_TICKS);
        player.swing(hand, true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private void performStarlightLunge(ServerLevel level, ServerPlayer player) {
        Vec3 start = player.getEyePosition().add(0, -0.35D, 0);
        Vec3 flatLook = new Vec3(player.getLookAngle().x, 0.0D, player.getLookAngle().z);
        if (flatLook.lengthSqr() < 1.0e-4D) flatLook = new Vec3(0.0D, 0.0D, 1.0D);
        flatLook = flatLook.normalize();
        Vec3 end = start.add(flatLook.scale(LUNGE_DISTANCE));

        player.setDeltaMovement(flatLook.x * 1.45D, Math.max(player.getDeltaMovement().y, 0.22D), flatLook.z * 1.45D);
        player.resetFallDistance();
        player.hurtMarked = true;

        int stacks = stacks(player);
        float dmg = (ATTACK_DAMAGE + LegendaryRules.AstralFang.lightOnHit(stacks)) * 1.5f;
        AABB corridor = new AABB(start, end).inflate(1.35D);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, corridor,
                e -> WeaponTargeting.isHostile(player, e))) {
            DualityDamageTypes.through(target,
                    level.damageSources().indirectMagic(null, player), dmg);
            if (target.isAlive()) {
                ElementAPI.addElement(target, ElementIds.LIGHT, LIGHT_DURATION, LIGHT_INTENSITY);
            }
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.ASTRAL_LUNGE.get(), SoundSource.PLAYERS, 0.95f, 1.15f);
        FactionWeaponVfxPacket.send(level, FactionWeaponVfxPacket.line(
                FactionWeaponVfxPacket.KIND_ASTRAL_LUNGE,
                start.x, start.y, start.z, end.x, end.y, end.z,
                player.getYRot(), 1.0f, Math.max(1, stacks)));
    }

    /**
     * How many Light stacks {@code player} currently has, capped.
     *
     * <p>The single source of truth for the count, read by this class, by {@link AstralFangEvents} and by the
     * tooltip. Three call sites computing it separately is how the applied bonus and the advertised bonus
     * come apart.
     */
    public static int stacks(Player player) {
        int light = AlignmentManager.getItemCounts(player.getUUID())[0];
        return LegendaryRules.AstralFang.clampStacks(light);
    }

    /** Whether {@code player} is holding a Fang in the hand whose attributes matter. */
    public static boolean isWielding(Player player) {
        return player.getMainHandItem().getItem() instanceof AstralFangItem;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);
        if (!target.isAlive()) return super.hurtEnemy(stack, target, attacker);

        int stacks = stacks(player);
        float light = LegendaryRules.AstralFang.lightOnHit(stacks);

        // Pushed through the swing's own invulnerability window, or it is discarded for being smaller than the
        // hit that caused it -- which, at one damage, it always would be.
        DualityDamageTypes.through(target,
                player.level().damageSources().indirectMagic(null, player), light);

        if (target.isAlive()) {
            ElementAPI.addElement(target, ElementIds.LIGHT, LIGHT_DURATION, LIGHT_INTENSITY);
        }

        // Scales with stacks so the wielder can read their own investment off the weapon rather than off a
        // tooltip they have to open. One particle at zero stacks, six at five.
        player.serverLevel().sendParticles(ParticleTypes.END_ROD,
                target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                1 + stacks, 0.15, 0.15, 0.15, 0.01);
        player.serverLevel().sendParticles(ParticleTypes.GLOW,
                target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                Math.max(1, stacks), 0.08, 0.12, 0.08, 0.01);

        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.LIGHT, EquipmentRarity.LEGENDARY);
        tooltip.add(Component.translatable("item.duality.astral_fang.tooltip.title")
                .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.astral_fang.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.astral_fang.tooltip.stacks.header", MAX_STACKS)
                .withStyle(ChatFormatting.WHITE));
        // The live count, and the reason it is worth a line of its own: every number above it is a rate, and a
        // rate is not what a player wants to know mid-fight. The board itself lives on the server -- see
        // LegendaryStacksClientData -- so this is the one line here that is not derivable on the client.
        int stacks = LegendaryRules.AstralFang.clampStacks(com.ember.duality.client.hud.LegendaryStacksClientData.astral());
        tooltip.add(Component.translatable("item.duality.astral_fang.tooltip.stacks.live",
                        stacks, MAX_STACKS, pct(SPEED_PER_STACK * stacks),
                        pctOne(PHYSICAL_PER_STACK * stacks), pctOne(LIGHT_PER_STACK * stacks))
                .withStyle(stacks > 0 ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.astral_fang.tooltip.stacks.speed",
                        pct(SPEED_PER_STACK), pct(SPEED_PER_STACK * MAX_STACKS))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.duality.astral_fang.tooltip.stacks.physical",
                        pctOne(PHYSICAL_PER_STACK), pctOne(PHYSICAL_PER_STACK * MAX_STACKS))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.duality.astral_fang.tooltip.stacks.light",
                        pctOne(LIGHT_PER_STACK), pctOne(LIGHT_PER_STACK * MAX_STACKS))
                .withStyle(ChatFormatting.YELLOW));

        // Stated, because a bonus that silently does not count a slot the player has filled is the single
        // most confusing thing this weapon could do. Suppression is a real rule of the alignment system and
        // this weapon is the first item whose numbers make it visible.
        tooltip.add(Component.translatable("item.duality.astral_fang.tooltip.stacks.active_only")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.astral_fang.tooltip.light_hit",
                        plain(LIGHT_ON_HIT))
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static String plain(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }

    /** {@code 0.08f} as "8". */
    private static int pct(float fraction) {
        return Math.round(fraction * 100f);
    }

    /**
     * {@code 0.05f} as "5", and {@code 0.175f} as "17.5".
     *
     * <p>Separate from {@link #pct} because a rate that is not a whole percentage has to survive to the
     * tooltip: rounding 3.5% per stack to 4% would advertise a cap of 18% that the weapon does not give, and
     * 4 x 5 does not equal 18 either, so the line would not even be self-consistent. The current rates all
     * happen to be whole numbers and this still renders them as whole numbers -- it is here so that changing
     * one of them cannot silently start lying.
     */
    private static String pctOne(float fraction) {
        float value = fraction * 100f;
        return value == Math.rint(value) ? String.valueOf((int) value) : String.format("%.1f", value);
    }
}
