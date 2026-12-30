package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.equipment.EquipmentRarity;
import com.ember.duality.registry.ModItems;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.weapon3d.FactionWeaponVfxPacket;
import com.ember.duality.weapon3d.client.VoidforgedAegisGeoRenderer;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.ToolActions;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Voidforged Aegis -- a Balance weapon that gets harder to kill the longer the fight runs.
 *
 * <p>Void Ward builds one stack for each successful block while its wielder is in combat, to a ceiling of
 * {@value #MAX_STACKS}, and the whole board drops the moment the fight ends. The defensive ramp is therefore
 * tied to the Aegis doing its job rather than to passive elapsed time.
 *
 * <h2>Why the bonuses are damage reduction and not armour points</h2>
 * The specification asks for bonus armour and magic resistance. Implemented literally, as a percentage
 * modifier on {@code Attributes.ARMOR}, the armour half would do <em>nothing whatsoever</em> for the players
 * who own this weapon. Vanilla resolves armour through {@code CombatRules.getDamageAfterAbsorb}:
 * <pre>
 *   f  = 2.0 + toughness / 4.0
 *   f1 = clamp(armour - damage / f, armour * 0.2, 20.0)
 *   out = damage * (1.0 - f1 / 25.0)
 * </pre>
 * The armour term is <b>clamped at 20</b>, which is exactly what a full set of netherite already provides.
 * A player in end-game armour is at the cap, so +42% of it is +8.4 points of a value that is thrown away
 * before it is used. A Very High tier weapon whose defensive line silently stops working the moment the
 * wielder finishes their armour set would be worse than one that made no promise at all.
 *
 * <p>So Void Ward is a flat percentage reduction applied to incoming damage, in two branches that between
 * them cover the whole damage space exactly once:
 * <ul>
 *   <li><b>{@value #ARMOR_PER_STACK} per stack against damage armour can see.</b> Multiplicative on top of
 *       whatever the wielder's armour already did, which is what "bonus armour" means once it is honest about
 *       being a separate term.</li>
 *   <li><b>{@value #MAGIC_PER_STACK} per stack against damage that bypasses armour.</b> This is the
 *       definition of the magic-resistance half, and it is not an arbitrary one: the set of damage types
 *       tagged {@code bypasses_armor} is precisely the set armour cannot help with. Witch potions, wither
 *       decay, sonic booms and this mod's own {@code duality:true_strike} all land there.</li>
 * </ul>
 * Any one damage instance is in one branch or the other, never both, so the two lines cannot compound into an
 * 84% reduction no matter how the damage is composed. That is the "no absurd multiplicative stacking"
 * requirement discharged by construction rather than by a clamp bolted on afterwards.
 *
 * <p>What it does <em>not</em> do is stack with itself. One term, applied once, per damage instance, capped
 * at {@value #MAX_STACKS} stacks. Holding one in each hand is worth exactly one board.
 *
 * <h2>What the buff moved, and what it deliberately did not</h2>
 * Six stacks of 7% rather than five of 6%, on a window of {@value #STACK_DURATION} ticks rather than 60. A full
 * board is 42% instead of 30%. Nothing about the shape changed: still one stamp-free counter, still one branch
 * per hit, still cleared the moment the fight ends, still built only by blocks that actually connected.
 *
 * <p>The rate is where the old numbers were wrong. Every stack has to be bought by standing still with the
 * weapon raised while something hits it, which means the board is paid for in the wielder's own offence -- six
 * blocks is six swings not taken. 30% for that was a bad trade against simply killing the thing faster, and it
 * was a worse trade than it looked: a hit that reaches a player in full netherite has already been through the
 * vanilla armour curve, so 30% of it was 30% of a number that was mostly gone. Worked through: 30 raw damage
 * against 20 armour and 12 toughness lands as 13.2, and the old board took that to 9.24 where the new one takes
 * it to 7.66.
 *
 * <p>42% and not more because this is the one defensive line in the set that has no branch it does nothing
 * against. The Everguard's board is larger against a heavy physical hit -- 55% off that same 30-damage swing --
 * and worth exactly zero against wither decay, a sonic boom or a witch's potion, all of which bypass armour
 * entirely. This one is worth 42% against every one of them. A uniform reduction should be the smaller number,
 * and the two weapons stay different answers to pressure rather than two sizes of one.
 *
 * @see VoidforgedAegisEvents for the ramp and the reduction
 */
public class VoidforgedAegisItem extends ShieldItem implements GeoItem {

    // Pure-shield defensive attributes (ZERO sword attack damage!), reconciled once by VoidforgedAegisEvents
    // so swapping hands with 'F' never wipes stats and dual-wielding never stacks twice.
    public static final double BONUS_ARMOR = 4.0;
    public static final double BONUS_TOUGHNESS = 3.0;
    public static final double BONUS_KB_RES = 0.15;
    static final UUID SHIELD_ARMOR_UUID = UUID.fromString("a19f0e44-5b2c-4d30-9f1a-77e800a3c101");
    static final UUID SHIELD_TOUGH_UUID = UUID.fromString("a19f0e44-5b2c-4d30-9f1a-77e800a3c102");
    static final UUID SHIELD_KB_UUID = UUID.fromString("a19f0e44-5b2c-4d30-9f1a-77e800a3c103");
    static final String KEY_SLAM_CD = "duality_aegis_slam_cd";

    // Forgiving Aegis Perfect Parry window (+8t bonus -> 19t total / 14t = 0.70s real blockable window!)
    public static final int AEGIS_PARRY_WINDOW_BONUS_TICKS = 8;
    public static final int AEGIS_PARRY_COOLDOWN_TICKS = 24;
    public static final float PARRY_REFLECT_FRACTION = 0.35f;
    public static final float PARRY_REFLECT_MIN = 6.0f;
    public static final float PARRY_REFLECT_MAX = 24.0f;
    public static final float PARRY_ABSORPTION_GRANT = 4.0f;
    public static final float PARRY_ABSORPTION_CAP = 12.0f;
    public static final int PARRY_STAGGER_TICKS = 50;

    public static final int SLAM_COOLDOWN_TICKS = 100;
    public static final double SLAM_RADIUS = 5.5D;

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_BLOCK = RawAnimation.begin().thenLoop("block");
    private static final RawAnimation ANIM_PARRY_PULSE = RawAnimation.begin().thenPlay("parry_pulse");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /**
     * Void Ward stack ceiling.
     *
     * <p>Five to six. One more block of ramp, for a board worth reaching -- and the sixth block is cheap in the
     * fight this weapon is for, because a fight in which the wielder has already blocked five times is a fight
     * that is still hitting them.
     */
    public static final int MAX_STACKS = LegendaryRules.Aegis.MAX_STACKS;

    /**
     * Reduction per stack against damage armour applies to, as a fraction.
     *
     * <p>0.07, so a full board is 42%. Stated separately from the magic branch even though the two numbers
     * are currently equal, because they are answers to different questions and a future balance pass has no
     * reason to have to move both together.
     */
    public static final float ARMOR_PER_STACK = LegendaryRules.Aegis.ARMOR_PER_STACK;

    /** Reduction per stack against damage that bypasses armour, as a fraction. */
    public static final float MAGIC_PER_STACK = LegendaryRules.Aegis.MAGIC_PER_STACK;

    /**
     * How long a stack survives without being refreshed, in ticks.
     *
     * <p>Long enough for a player to maintain a defensive exchange, and short enough to drain if the player
     * stops blocking before the explicit combat reset runs.
     *
     * <p>Three seconds to five, which is the smallest of the three changes and the one that makes the other two
     * work. The board is assembled a block at a time and a block only happens when something swings, so a
     * three-second window meant six blocks had to arrive inside three seconds of each other -- the larger board
     * would have been unreachable against anything with a slower attack than a zombie. Five seconds also lines
     * the window up with the combat window, so the explicit reset on leaving a fight is what ends the board
     * rather than the two clocks racing.
     */
    public static final int STACK_DURATION = LegendaryRules.Aegis.STACK_DURATION;

    /**
     * Extra Void Ward stacks a perfect parry banks on top of the one every block earns.
     *
     * <p>The doubling: block +1, parry +2 total. Stated as the extra so the block grant remains the single
     * definition of a normal block's rate -- see {@link VoidforgedAegisEvents#onPerfectParry}.
     */
    public static final int PARRY_BONUS_STACKS = LegendaryRules.Aegis.PARRY_BONUS_STACKS;

    static final String KEY_WARD = "duality_void_ward";

    /**
     * 8.0 damage at 1.8 swings a second -- 14.4 melee, and 14.4 total.
     *
     * <p>The highest raw melee number of the eleven faction weapons -- only the Eclipse Blade's 16.2 is
     * higher -- and the only weapon above High tier with no offensive proc at all. Both halves of that are
     * deliberate. It sits at Very High because 42% damage reduction on demand is worth a tier by itself; it
     * is credited with no proc DPS because it has none; and it is given the highest raw melee of the eleven
     * so that a defensive weapon is not also a damage downgrade, which is the usual reason nobody carries
     * one.
     *
     * <p>The stat line did not move in the buff and was not meant to. Everything that changed is on the ward,
     * which is the half a wielder gives up swings to build.
     *
     * <p>14.4 is still comfortably under the Aethernox Bow's pinned 20.0 and the Eclipse Blade's 24.84. The
     * two Very High weapons that out-damage it do so mostly through procs, and neither can survive what this
     * one can.
     */
    public VoidforgedAegisItem() {
        super(new Item.Properties()
                .durability(2400).stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    /** Expose the vanilla shield use presentation explicitly. */
    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BLOCK;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public boolean isValidRepairItem(ItemStack toRepair, ItemStack repair) {
        return repair.is(ModItems.ABYSSAL_INGOT.get()) || repair.is(Items.NETHERITE_INGOT);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (attacker instanceof Player player && !player.level().isClientSide()) {
            CombatState.markCombat(player);
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            long now = level.getGameTime();
            if (!WeaponStacks.ready(player, KEY_SLAM_CD, now, SLAM_COOLDOWN_TICKS)) {
                return InteractionResultHolder.fail(stack);
            }
            if (!level.isClientSide && level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
                // Separate cooldown from vanilla ItemCooldowns so Slam never locks out right-click blocking/parrying.
                WeaponStacks.stamp(player, KEY_SLAM_CD, now);
                performVoidRetributionSlam(serverLevel, serverPlayer);
            }
            player.swing(hand, true);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    private void performVoidRetributionSlam(ServerLevel level, ServerPlayer player) {
        int stacks = VoidforgedAegisEvents.stacks(player);
        WeaponStacks.clear(player, KEY_WARD, player.getUUID());
        CombatState.markCombat(player);

        float damage = 6.0f + stacks * 3.5f;
        AABB box = player.getBoundingBox().inflate(SLAM_RADIUS);
        Vec3 center = player.position();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> EclipseBladeItem.isDetonatableTarget(player, e))) {
            DualityDamageTypes.through(target,
                    level.damageSources().indirectMagic(null, player), damage);
            if (target.isAlive()) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 2, false, true, true));
                Vec3 pull = center.subtract(target.position());
                double len = pull.horizontalDistance();
                if (len > 0.2D) {
                    target.setDeltaMovement(target.getDeltaMovement().add(pull.x / len * 0.35D, 0.12D, pull.z / len * 0.35D));
                    target.hurtMarked = true;
                }
            }
        }
        float shieldRestore = Math.min(14.0f, Math.max(4.0f, 4.0f + stacks * 1.7f));
        player.setAbsorptionAmount(Math.max(player.getAbsorptionAmount(), shieldRestore));
        if (stacks > 0) {
            player.heal(Math.min(6.0f, stacks * 1.0f));
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.AEGIS_SLAM.get(), SoundSource.PLAYERS, 1.0f, 0.9f);
        FactionWeaponVfxPacket.send(level, FactionWeaponVfxPacket.point(
                FactionWeaponVfxPacket.KIND_AEGIS_SLAM,
                player.getX(), player.getY() + 0.15D, player.getZ(),
                player.getYRot(), 1.1f, Math.max(1, stacks)));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private final BlockEntityWithoutLevelRenderer renderer =
                    new VoidforgedAegisGeoRenderer();

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return this.renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 3, this::aegisAnimation)
                .triggerableAnim("parry_pulse", ANIM_PARRY_PULSE));
    }

    private PlayState aegisAnimation(AnimationState<VoidforgedAegisItem> state) {
        boolean blocking = false;
        net.minecraft.world.entity.Entity entity = state.getData(software.bernie.geckolib.constant.DataTickets.ENTITY);
        ItemStack stack = state.getData(software.bernie.geckolib.constant.DataTickets.ITEMSTACK);
        if (entity instanceof LivingEntity living && living.isUsingItem() && stack != null
                && living.getUseItem() == stack) {
            blocking = true;
        }
        state.setAndContinue(blocking ? ANIM_BLOCK : ANIM_IDLE);
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ToolAction toolAction) {
        return ToolActions.DEFAULT_SHIELD_ACTIONS.contains(toolAction)
                || ToolActions.SHIELD_BLOCK.equals(toolAction);
    }

    /** Fraction removed from armour-visible damage at {@code stacks}, clamped to the ceiling. */
    public static float physicalReduction(int stacks) {
        return LegendaryRules.Aegis.physicalReduction(stacks);
    }

    /** Fraction removed from armour-bypassing damage at {@code stacks}, clamped to the ceiling. */
    public static float magicReduction(int stacks) {
        return LegendaryRules.Aegis.magicReduction(stacks);
    }

    /**
     * The one reduction that applies to a damage instance, chosen by branch.
     *
     * <p>A single entry point on purpose: there is no call shape in which a caller can accidentally apply
     * both branches to the same hit, because there is no call shape that returns both. The ternary is spelled
     * out here rather than delegated so that the mutual exclusion is visible in the class that advertises it.
     */
    public static float reductionFor(boolean bypassesArmor, int stacks) {
        return bypassesArmor ? magicReduction(stacks) : physicalReduction(stacks);
    }

    /** {@code amount} after the reduction owed to {@code stacks}, never below zero. */
    public static float reduce(float amount, boolean bypassesArmor, int stacks) {
        return LegendaryRules.Aegis.reduce(amount, bypassesArmor, stacks);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.BALANCED, EquipmentRarity.LEGENDARY,
                FactionWeaponTooltip.ItemType.SHIELDING);
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.title")
                .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.ward.header",
                        MAX_STACKS, String.format("%.0f", STACK_DURATION / 20.0))
                .withStyle(ChatFormatting.AQUA));
        // The live count, and the reason it is worth a line of its own: every number above it is a rate, and a
        // rate is not what a player wants to know mid-fight. The board itself lives on the server -- see
        // LegendaryStacksClientData -- so this is the one line here that is not derivable on the client.
        int ward = LegendaryRules.Aegis.clampStacks(com.ember.duality.client.hud.LegendaryStacksClientData.ward());
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.ward.live",
                        ward, MAX_STACKS, pct(physicalReduction(ward)), pct(magicReduction(ward)))
                .withStyle(ward > 0 ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.ward.physical",
                        pct(ARMOR_PER_STACK), pct(physicalReduction(MAX_STACKS)))
                .withStyle(ChatFormatting.BLUE));
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.ward.magic",
                        pct(MAGIC_PER_STACK), pct(magicReduction(MAX_STACKS)))
                .withStyle(ChatFormatting.BLUE));
        // The parry rate, stated against the block rate it doubles: a player who reads the window deserves to
        // know the read is worth twice a raise-and-hold.
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.ward.parry",
                        1 + PARRY_BONUS_STACKS)
                .withStyle(ChatFormatting.AQUA));

        // Both of the next two lines exist because a player will otherwise reach the wrong conclusion. The
        // first: the board vanishing on its own looks like a bug unless the reset is stated. The second: the
        // two percentages never adding up is a promise, not an omission.
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.ward.reset",
                        String.format("%.0f", CombatState.COMBAT_WINDOW / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.voidforged_aegis.tooltip.ward.note")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    private static String pct(float fraction) {
        float p = fraction * 100f;
        return p == Math.rint(p) ? String.valueOf((int) p) : String.valueOf(p);
    }
}
