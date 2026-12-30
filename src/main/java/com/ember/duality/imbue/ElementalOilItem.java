package com.ember.duality.imbue;

import com.ember.duality.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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

/** Temporary 3-minute / 60-hit elemental oil coating applicable to any vanilla or modded weapon. */
public class ElementalOilItem extends Item {

    private final ResourceLocation elementId;

    public ElementalOilItem(ResourceLocation elementId) {
        super(new Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
        this.elementId = elementId;
    }

    public ResourceLocation getElementId() {
        return elementId;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack oil = player.getItemInHand(hand);
        if (!com.ember.duality.registry.DualityConfig.imbueEnabled()) {
            return InteractionResultHolder.pass(oil);
        }
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND
                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack weapon = player.getItemInHand(otherHand);
        if (!ElementalImbueHelper.isImbuableWeapon(weapon)) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.duality.imbue.hold_weapon")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResultHolder.pass(oil);
        }
        if (!level.isClientSide()) {
            ElementalImbueHelper.applyTemporary(weapon, elementId, level.getGameTime());
            if (!player.getAbilities().instabuild) {
                oil.shrink(1);
            }
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.IMBUE_APPLY.get(), SoundSource.PLAYERS, 0.85F, 1.05F);
            player.displayClientMessage(Component.translatable("message.duality.imbue.applied_temp",
                            ElementalImbueHelper.displayName(elementId))
                    .withStyle(ChatFormatting.GOLD), true);
        }
        return InteractionResultHolder.sidedSuccess(oil, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.duality.oil.desc",
                        ElementalImbueHelper.displayName(elementId))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.duality.oil.use")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
