package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.equipment.EquipmentRarity;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.weapon3d.FactionWeaponVfxPacket;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
 * Everguard -- a Balance weapon that answers being hit by becoming harder to hit again.
 *
 * <p>Brace gains a stack every time its owner takes damage, to a ceiling of {@value #MAX_STACKS}, and each
 * stack is worth {@value #PER_STACK} of the owner's Armor, Armor Toughness and Knockback Resistance. The board
 * clears when the fight ends. Where the Voidforged Aegis builds on a clock and pays in flat damage reduction,
 * this one builds on punishment and pays through the vanilla armour system -- two Balance defensives that feel
 * different in the hand rather than two spellings of the same buff.
 *
 * <p>Six stacks of 8% rather than five of 5%, which is a full board of +48% instead of +25%. The old rate was
 * the problem this weapon had: every one of the three stats it raises is a percentage of a number the wielder
 * brought with them, so 25% of a real armour set was two or three points -- inside the noise of the vanilla
 * absorption curve, and therefore invisible in exactly the fight it was supposed to be surviving. A defensive
 * passive that cannot be felt is not a conservative defensive passive, it is a decoration.
 *
 * <h2>Three attributes, three operations</h2>
 * "+8% of each" reads like one instruction and is three, because the three attributes have three different
 * shapes and a single operation would silently do nothing on two of them:
 * <ul>
 *   <li><b>{@code ARMOR} -- MULTIPLY_TOTAL.</b> A player's armour attribute has a base of 0 and receives its
 *       real value as {@code ADDITION} modifiers from worn equipment. Multiplying the base would be a
 *       percentage of nothing; multiplying the total is a percentage of the armour actually worn.</li>
 *   <li><b>{@code ARMOR_TOUGHNESS} -- MULTIPLY_TOTAL,</b> for the same reason and with the same shape. This is
 *       the stat that does the most work here: toughness is not capped anywhere in the damage formula, and it
 *       enters as {@code f = 2.0 + toughness / 4.0}, the divisor that decides how much of the armour term a
 *       big hit is allowed to pierce.</li>
 *   <li><b>{@code KNOCKBACK_RESISTANCE} -- ADDITION.</b> This one is the trap. A player's knockback resistance
 *       is 0.0 and stays 0.0 without deliberate gear, so {@code MULTIPLY_TOTAL} would multiply zero by 1.48
 *       forever and the line would never do anything at all. It is also already expressed on a 0-to-1 scale,
 *       which means {@value #PER_STACK} added <em>is</em> 8% -- the addition is the percentage.</li>
 * </ul>
 *
 * <h2>What the armour line is actually worth at 20 armour</h2>
 * Vanilla clamps the armour term at 20, which is what a full netherite set already provides, so it is fair to
 * ask whether the armour half of this weapon does anything for the players who own it. It does, and the reason
 * is the other half of the same clamp:
 * <pre>
 *   f1 = clamp(armour - damage / f, armour * 0.2, 20.0)
 * </pre>
 * The armour term is reduced by {@code damage / f} <em>before</em> it is clamped. A player sitting at exactly
 * 20 armour taking a 10-damage hit through 12 toughness resolves against 18, not 20 -- the difference is
 * armour pierce. Raising armour to 29.6 makes that same hit resolve against the full 20. So the armour line is
 * worth full value below the cap and is worth pierce protection above it, and it is never worth nothing.
 *
 * <p>The buff is most of what changed here, and it is worth being exact about how much. Take the same player
 * at 20 armour and 12 toughness, hit for 30. Bare, {@code f} is 5.0, the armour term resolves to
 * {@code 20 - 6 = 14}, and 30 damage becomes 13.2. At a full Brace board the armour is 29.6 and the toughness
 * 17.76, so {@code f} is 6.44, the term resolves to {@code 29.6 - 4.66 = 24.9}, clamps to 20, and the same hit
 * becomes 6.0 -- a 55% cut where the old board's 25 armour and 15 toughness gave 32%. Above 20 base armour the
 * headline number does not move at all and the whole gain is pierce: at 29.6 armour a hit has to exceed 48
 * damage through that toughness before it starts eating into the cap.
 *
 * @see EverguardEvents for the stack lifecycle and the modifiers
 */
public class EverguardItem extends SwordItem {

    /**
     * Brace stack ceiling. Six hits taken.
     *
     * <p>Five to six. One more hit of ramp is the right place to pay for a much larger board: the thing this
     * weapon is for is the fight that is going badly, and in that fight a sixth hit arrives.
     */
    public static final int MAX_STACKS = LegendaryRules.Everguard.MAX_STACKS;

    /**
     * Fraction of Armor and Armor Toughness added per stack, and the flat Knockback Resistance added per
     * stack. {@value #MAX_STACKS} stacks is +48% of each.
     */
    public static final float PER_STACK = LegendaryRules.Everguard.PER_STACK;

    /**
     * How long a stack survives without another hit landing, in ticks.
     *
     * <p>Twelve seconds -- deliberately longer than the five-second combat window, so the ordinary end of a
     * fight is what clears the board and this timer only matters in the unusual case of a long fight in which
     * the wielder is not being hit at all. A player who has not been touched in twelve seconds is not bracing
     * for anything, and letting the board persist through that would make Brace a permanent buff on anyone who
     * took one hit at the start of a boss fight.
     *
     * <p>Ten to twelve, which is the smallest of the three changes and the only one that is not really a buff:
     * a sixth stack takes longer to assemble than a fifth did, and a window that expired mid-assembly would
     * have made the larger board unreachable in the slow, heavy fights it is meant for.
     */
    public static final int STACK_DURATION = LegendaryRules.Everguard.STACK_DURATION;

    /**
     * Brace stacks a perfect parry banks while this weapon is held, in either hand.
     *
     * <p>A parry is worth more than a hit merely survived, and without this grant it would be worth less to this
     * weapon than one: a fully negated hit never reaches the damage event Brace feeds on. See
     * {@link EverguardEvents#onPerfectParry} for the grant and the reasoning.
     */
    public static final int PARRY_STACKS = LegendaryRules.Everguard.PARRY_STACKS;

    static final String KEY_BRACE = "duality_everguard_brace";

    /**
     * 8.0 damage at 1.6 swings a second -- 12.8 melee, and 12.8 total.
     *
     * <p>Exactly a vanilla netherite sword, and exactly the bare Godslayer's Pride. The stat line did not move
     * and is not meant to: this is the one weapon in the set whose whole passive is spent on staying alive, and
     * it is priced as the lowest offensive output of the eleven because of it. No proc DPS is credited because
     * there is no proc: everything Brace does, it does through attributes the vanilla armour formula reads.
     *
     * <p>Against the Aegis, the other Balance defensive: that one is a flat 42% off a hit for a hundred ticks
     * at a time and it has a shield's blocking on top, where this is +48% of stats the wielder has to have
     * brought, has to be paid for in six hits taken, and buys nothing at all in the first second of a fight.
     * Two different answers to pressure rather than two sizes of the same one.
     */
    /** v3.2.0 Oathbound Vanguard Blade stats (zero parry mechanics). */
    public static final float ATTACK_DAMAGE = 9.0f;
    public static final float ATTACK_SPEED = 1.75f;
    public static final int BRACE_COMBAT_WINDOW = 200;
    public static final float MELEE_DMG_PER_STACK = 0.06f;
    public static final int RALLY_COOLDOWN_TICKS = 110;
    public static final double RALLY_RADIUS = 6.5D;
    public static final float RALLY_BASE_DAMAGE = 10.0f;
    public static final float RALLY_DAMAGE_PER_STACK = 2.5f;
    public static final float RALLY_ABSORPTION_BASE = 4.0f;
    public static final float RALLY_ABSORPTION_PER_STACK = 1.5f;
    public static final float RALLY_MAX_ABSORPTION = 13.0f;
    static final String KEY_HIT_GAIN_CD = "duality_everguard_hit_cd";

    public EverguardItem() {
        super(Tiers.NETHERITE, 4, -2.25F, new Item.Properties()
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

    /** Pure helper: Sovereign Banner Cleave absorption grant (4 + 1.5 per Resolve stack, max 13). */
    public static float rallyAbsorptionFor(int stacks) {
        int clamped = Math.max(0, Math.min(MAX_STACKS, stacks));
        return Math.min(RALLY_MAX_ABSORPTION, RALLY_ABSORPTION_BASE + clamped * RALLY_ABSORPTION_PER_STACK);
    }

    /** Pure helper: Oathbound Vanguard bonus melee damage fraction (+6% per Resolve stack, max +36%). */
    public static float meleeDamageBonus(int stacks) {
        int clamped = Math.max(0, Math.min(MAX_STACKS, stacks));
        return clamped * MELEE_DMG_PER_STACK;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (attacker instanceof ServerPlayer player && !player.level().isClientSide()) {
            CombatState.markCombat(player);
            long now = player.level().getGameTime();
            if (WeaponStacks.ready(player, KEY_HIT_GAIN_CD, now, 12)) {
                WeaponStacks.stamp(player, KEY_HIT_GAIN_CD, now);
                int after = WeaponStacks.add(player, KEY_BRACE, player.getUUID(), now, MAX_STACKS, STACK_DURATION);
                EverguardEvents.reconcile(player, after);
            }
        }
        return super.hurtEnemy(stack, target, attacker);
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
            performBastionRally(serverLevel, serverPlayer);
        }
        player.getCooldowns().addCooldown(this, RALLY_COOLDOWN_TICKS);
        player.swing(hand, true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private void performBastionRally(ServerLevel level, ServerPlayer player) {
        int stacks = EverguardEvents.stacks(player);
        WeaponStacks.clear(player, KEY_BRACE, player.getUUID());
        EverguardEvents.reconcile(player, 0);
        CombatState.markCombat(player);

        float absorption = rallyAbsorptionFor(stacks);
        float cleaveDmg = RALLY_BASE_DAMAGE + stacks * RALLY_DAMAGE_PER_STACK;
        player.setAbsorptionAmount(Math.max(player.getAbsorptionAmount(), absorption));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 0, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, false, true, true));

        AABB box = player.getBoundingBox().inflate(RALLY_RADIUS);
        Vec3 center = player.position();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (entity == player) continue;
            if (WeaponTargeting.isAlly(player, entity)) {
                entity.setAbsorptionAmount(Math.max(entity.getAbsorptionAmount(), absorption));
                entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 0, false, true, true));
                entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, false, true, true));
            } else if (EclipseBladeItem.isDetonatableTarget(player, entity)) {
                DualityDamageTypes.through(entity, level.damageSources().mobAttack(player), cleaveDmg * 0.65f);
                if (entity.isAlive()) {
                    DualityDamageTypes.through(entity, level.damageSources().indirectMagic(null, player), cleaveDmg * 0.35f);
                }
                if (entity.isAlive()) {
                    entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1, false, true, true));
                    entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, false, true, true));
                    Vec3 push = entity.position().subtract(center);
                    double len = push.horizontalDistance();
                    if (len > 0.1D) {
                        entity.setDeltaMovement(entity.getDeltaMovement().add(push.x / len * 0.55D, 0.18D, push.z / len * 0.55D));
                        entity.hurtMarked = true;
                    }
                }
            }
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.EVERGUARD_RALLY.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
        FactionWeaponVfxPacket.send(level, FactionWeaponVfxPacket.point(
                FactionWeaponVfxPacket.KIND_EVERGUARD_RALLY,
                player.getX(), player.getY() + 0.15D, player.getZ(),
                player.getYRot(), 1.08f, Math.max(1, stacks)));
    }

    /**
     * The fraction owed to {@code stacks}, clamped to the ceiling.
     *
     * <p>One function for all three attributes, because the specification asks for one number. The operations
     * differ; the magnitude does not.
     */
    public static float bonusFraction(int stacks) {
        return LegendaryRules.Everguard.bonusFraction(stacks);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.BALANCED, EquipmentRarity.LEGENDARY);
        tooltip.add(Component.translatable("item.duality.everguard.tooltip.title")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.everguard.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.everguard.tooltip.brace.header",
                        pct(PER_STACK), MAX_STACKS, pct(bonusFraction(MAX_STACKS)))
                .withStyle(ChatFormatting.YELLOW));
        // The live count, and the reason it is worth a line of its own: every number above it is a rate, and a
        // rate is not what a player wants to know mid-fight. The board itself lives on the server -- see
        // LegendaryStacksClientData -- so this is the one line here that is not derivable on the client.
        int brace = Math.max(0, Math.min(MAX_STACKS, com.ember.duality.client.hud.LegendaryStacksClientData.brace()));
        tooltip.add(Component.translatable("item.duality.everguard.tooltip.brace.live",
                        brace, MAX_STACKS, pct(bonusFraction(brace)))
                .withStyle(brace > 0 ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.everguard.tooltip.brace.stats")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.duality.everguard.tooltip.brace.reset",
                        String.format("%.0f", CombatState.COMBAT_WINDOW / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.everguard.tooltip.brace.window",
                        String.format("%.0f", STACK_DURATION / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.everguard.tooltip.brace.note")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    private static String pct(float fraction) {
        float p = fraction * 100f;
        return p == Math.rint(p) ? String.valueOf((int) p) : String.valueOf(p);
    }
}
