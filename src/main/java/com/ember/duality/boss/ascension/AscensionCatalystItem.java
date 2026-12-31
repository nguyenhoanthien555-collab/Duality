package com.ember.duality.boss.ascension;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * Endgame rematch item that summons either Ascended Solariel or Ascended Warden Dragon.
 *
 * <ul>
 *   <li><b>Sneak + Right-Click:</b> Cycles target boss (Auto -> Ascended Solariel -> Ascended Warden Dragon).</li>
 *   <li><b>Right-Click:</b> Consumes 1 catalyst and summons the chosen Ascended boss with safe spawn clearance.</li>
 * </ul>
 */
public class AscensionCatalystItem extends Item {

    public static final String NBT_TARGET = "ascension_target";
    private static final int USE_COOLDOWN_TICKS = 60;

    public AscensionCatalystItem() {
        super(new Item.Properties()
                .stacksTo(16)
                .rarity(Rarity.EPIC)
                .fireResistant());
    }

    @Override
    public boolean isFoil(@Nonnull ItemStack stack) {
        return true;
    }

    public static AscensionMath.TargetMode getTargetMode(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return AscensionMath.TargetMode.AUTO;
        }
        return AscensionMath.TargetMode.fromId(stack.getTag().getString(NBT_TARGET));
    }

    public static void setTargetMode(ItemStack stack, AscensionMath.TargetMode mode) {
        stack.getOrCreateTag().putString(NBT_TARGET, mode.id());
    }

    @Override
    @Nonnull
    public InteractionResultHolder<ItemStack> use(@Nonnull Level level,
                                                  @Nonnull Player player,
                                                  @Nonnull InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.success(stack);
        }
        if (!(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.pass(stack);
        }

        // Sneak + Right-Click cycles target boss override
        if (sp.isShiftKeyDown()) {
            AscensionMath.TargetMode next = getTargetMode(stack).next();
            setTargetMode(stack, next);
            level.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, 1.3F);
            sp.displayClientMessage(Component.literal("Ascension Target: " + next.label())
                    .withStyle(ChatFormatting.GOLD), true);
            return InteractionResultHolder.consume(stack);
        }

        AscensionMath.TargetMode mode = getTargetMode(stack);
        boolean isEnd = sl.dimension() == Level.END;
        boolean summonDragon = AscensionMath.resolvesToWardenDragon(mode, isEnd, sp.getY());

        Vec3 look = sp.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() < 1.0E-4) {
            flat = new Vec3(0.0, 0.0, 1.0);
        } else {
            flat = flat.normalize();
        }
        double dist = summonDragon ? 8.0 : 7.0;
        BlockPos candidate = BlockPos.containing(
                sp.getX() + flat.x * dist,
                sp.getY() + (summonDragon ? 0.5 : 2.5),
                sp.getZ() + flat.z * dist);

        // Nudge upward up to 8 blocks to guarantee safe 3-block air clearance
        boolean foundClear = false;
        for (int dy = 0; dy <= 8; dy++) {
            BlockPos check = candidate.above(dy);
            if (sl.isEmptyBlock(check) && sl.isEmptyBlock(check.above()) && sl.isEmptyBlock(check.above(2))) {
                candidate = check;
                foundClear = true;
                break;
            }
        }
        if (!foundClear) {
            sp.displayClientMessage(Component.literal("Not enough open space to summon an Ascended boss.")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        boolean spawned = AscensionBossHandler.spawnAscendedBoss(sl, sp, candidate, summonDragon);
        if (!spawned) {
            sp.displayClientMessage(Component.literal("Unable to summon Ascended Boss at this location.")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        if (!sp.getAbilities().instabuild) {
            stack.shrink(1);
        }
        sp.getCooldowns().addCooldown(this, USE_COOLDOWN_TICKS);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(@Nonnull ItemStack stack,
                                @Nullable Level level,
                                @Nonnull List<Component> tooltip,
                                @Nonnull TooltipFlag flag) {
        AscensionMath.TargetMode mode = getTargetMode(stack);
        tooltip.add(Component.literal("Target: " + mode.label())
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("Right-Click to summon an Ascended Mythic Boss rematch.")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.literal("Sneak + Right-Click to toggle: Auto / Solariel / Warden Dragon.")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Auto: End or Y < 0 summons Ascended Warden Dragon; otherwise Ascended Solariel.")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.literal("Ascended Bosses: 1.6x effective durability, +20% damage, guaranteed Astral Tempering Core & Reincarnation Seal.")
                .withStyle(ChatFormatting.AQUA));
    }
}
