package com.ember.duality.imbue;

import com.ember.duality.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Cleanses temporary oil coatings or permanent runestone sockets from a weapon. */
public class PurifyingWhetstoneItem extends Item {

    public PurifyingWhetstoneItem() {
        super(new Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stone = player.getItemInHand(hand);
        if (!com.ember.duality.registry.DualityConfig.imbueEnabled()) {
            return InteractionResultHolder.pass(stone);
        }
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND
                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack weapon = player.getItemInHand(otherHand);
        if (!ElementalImbueHelper.hasAnyImbue(weapon)) {
            return InteractionResultHolder.pass(stone);
        }
        if (!level.isClientSide()) {
            ElementalImbueHelper.clearAll(weapon);
            if (!player.getAbilities().instabuild) {
                stone.shrink(1);
            }
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.IMBUE_PURIFY.get(), SoundSource.PLAYERS, 0.85F, 1.1F);
            player.displayClientMessage(Component.translatable("message.duality.imbue.purified")
                    .withStyle(ChatFormatting.AQUA), true);
        }
        return InteractionResultHolder.sidedSuccess(stone, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.duality.purifying_whetstone.desc")
                .withStyle(ChatFormatting.GRAY));
    }
}
