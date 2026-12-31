package com.ember.duality.skilltree;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * Craftable consumable that shatters a player's committed Skill Tree path, refunding 100% of
 * earned Skill Points, unlocking all 12 branches, and stripping all transient stat modifiers.
 *
 * <p>Requires a 1.0-second hold ({@value #HOLD_USE_TICKS} ticks) so players never reset their
 * committed build accidentally.</p>
 */
public class ReincarnationSealItem extends Item {

    public static final int HOLD_USE_TICKS = 20;

    public ReincarnationSealItem() {
        super(new Item.Properties()
                .stacksTo(16)
                .rarity(Rarity.EPIC)
                .fireResistant());
    }

    @Override
    public int getUseDuration(@Nonnull ItemStack stack) {
        return HOLD_USE_TICKS;
    }

    @Override
    @Nonnull
    public UseAnim getUseAnimation(@Nonnull ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public boolean isFoil(@Nonnull ItemStack stack) {
        return true;
    }

    @Override
    @Nonnull
    public InteractionResultHolder<ItemStack> use(@Nonnull Level level,
                                                  @Nonnull Player player,
                                                  @Nonnull InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            PlayerSkillTreeData data = SkillTreeManager.get(serverPlayer);
            if (!data.hasCommittedBranch() && data.getUnlockedNodeCount() == 0) {
                serverPlayer.displayClientMessage(
                        Component.literal("You have not committed to a Skill Path yet."), true);
                return InteractionResultHolder.fail(stack);
            }
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    @Nonnull
    public ItemStack finishUsingItem(@Nonnull ItemStack stack,
                                     @Nonnull Level level,
                                     @Nonnull LivingEntity entity) {
        if (!level.isClientSide() && entity instanceof ServerPlayer serverPlayer) {
            PlayerSkillTreeData data = SkillTreeManager.get(serverPlayer);
            if (!data.hasCommittedBranch() && data.getUnlockedNodeCount() == 0) {
                serverPlayer.displayClientMessage(
                        Component.literal("You have not committed to a Skill Path yet."), true);
                return stack;
            }

            SkillTreeManager.resetPlayerTree(serverPlayer);
            if (!serverPlayer.getAbilities().instabuild) {
                stack.shrink(1);
            }

            ServerLevel serverLevel = serverPlayer.serverLevel();
            double cx = serverPlayer.getX();
            double cy = serverPlayer.getY() + 1.0;
            double cz = serverPlayer.getZ();
            serverLevel.sendParticles(ParticleTypes.END_ROD, cx, cy, cz, 26, 0.45, 0.55, 0.45, 0.08);
            serverLevel.sendParticles(ParticleTypes.ENCHANT, cx, cy, cz, 32, 0.6, 0.6, 0.6, 0.25);
            serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, cx, cy, cz, 18, 0.4, 0.5, 0.4, 0.05);

            level.playSound(null, cx, cy, cz,
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.35f);
            level.playSound(null, cx, cy, cz,
                    SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.65f, 1.45f);

            serverPlayer.displayClientMessage(
                    Component.literal("Reincarnation Seal shattered — all Skill Points refunded and paths unlocked."),
                    true);
        }
        return stack;
    }

    @Override
    public void appendHoverText(@Nonnull ItemStack stack,
                                @Nullable Level level,
                                @Nonnull List<Component> tooltip,
                                @Nonnull TooltipFlag flag) {
        tooltip.add(Component.literal("Hold right-click (1.0s) to shatter the seal.")
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("Refunds 100% of earned Skill Points and unlocks all 12 Paths.")
                .withStyle(ChatFormatting.GRAY));
    }
}
