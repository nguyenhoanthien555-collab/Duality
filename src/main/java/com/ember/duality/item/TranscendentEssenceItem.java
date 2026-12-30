package com.ember.duality.item;

import com.ember.duality.capability.DualityCapability;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import com.ember.duality.element.skill.controller.PlayerSkillState;
import com.ember.duality.network.ModNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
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

import javax.annotation.Nullable;
import java.util.List;

/**
 * Transcendent Essence — purifying elixir & Eclipse Stage II branch-swap catalyst.
 *
 * <p>Right-clicking consumes the essence to purge all Soul Corruption back to 0, restore full HP,
 * and refill Elemental Mana. Alternatively, combine with a Stage II Eclipse Blade at a Smithing
 * Table to convert between Ascendant (Solar) and Descendant (Lunar) paths without reforging.
 */
public class TranscendentEssenceItem extends Item {

    public TranscendentEssenceItem() {
        super(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            sp.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
                data.setSoulCorruption(0);
                ModNetwork.syncState(sp, data);
            });
            sp.setHealth(sp.getMaxHealth());
            PlayerSkillState skillState = PlayerSkillController.getState(sp);
            skillState.setCurrentMana(skillState.getMaxMana());
            PlayerSkillController.syncToClient(sp);

            level.playSound(null, sp.blockPosition(),
                    SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7f, 1.35f);
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.END_ROD,
                        sp.getX(), sp.getY() + 1.0, sp.getZ(),
                        24, 0.55, 0.75, 0.55, 0.06);
                sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        sp.getX(), sp.getY() + 1.0, sp.getZ(),
                        12, 0.45, 0.6, 0.45, 0.04);
            }
            sp.sendSystemMessage(Component.literal("Transcendent Essence purges your corruption and restores your spirit.")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
            if (!sp.getAbilities().instabuild) {
                stack.shrink(1);
            }
            sp.getCooldowns().addCooldown(this, 40);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Purification & Reforging Catalyst").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.literal("Right-click: Purge Soul Corruption to 0, restore full HP & Mana.")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Crafting Table: Convert Eclipse Blade Stage II (Ascendant ↔ Descendant).")
                .withStyle(ChatFormatting.AQUA));
    }
}
