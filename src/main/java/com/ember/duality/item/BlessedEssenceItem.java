package com.ember.duality.item;

import com.ember.duality.capability.DualityCapability;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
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

import javax.annotation.Nullable;
import java.util.List;

public class BlessedEssenceItem extends Item {

    public BlessedEssenceItem() {
        super(new Item.Properties().stacksTo(8).rarity(Rarity.UNCOMMON));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            sp.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
                data.setSoulCorruption(Math.max(0, data.getSoulCorruption() - 25));
                com.ember.duality.network.ModNetwork.syncState(sp, data);
            });

            stack.shrink(1);
            level.playSound(null, player.blockPosition(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.6f);
            player.displayClientMessage(
                    Component.literal("Blessed essence purifies your soul (-25 Corruption).")
                            .withStyle(ChatFormatting.GOLD), true);
        }
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Consumable").withStyle(ChatFormatting.YELLOW, ChatFormatting.ITALIC));
        tooltip.add(Component.literal("Cleanses 25 Soul Corruption on use.").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("\"Pure divine essence harvested from celestial light.\"").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
