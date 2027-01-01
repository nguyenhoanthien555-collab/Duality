package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.relic.RelicWhisper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurio.DropRule;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import java.util.UUID;

public class TheCallOfGodItem extends Item implements ICurioItem {

    // The tooltip is formatted from these rather than restating them, so a change to the relic's
    // attributes cannot leave the tooltip quietly describing the old numbers.
    private static final double LUCK_BONUS = 2.0;
    private static final double REACH_BONUS = 1.0;
    private static final double KNOCKBACK_RESISTANCE = 0.20;
    private static final double SPEED_BONUS = 0.10;
    private static final double ATTACK_SPEED_BONUS = 0.15;

    private static final Component EQUIP_MESSAGE =
            Component.translatable("item.duality.the_call_of_god.equip_message")
                    .withStyle(ChatFormatting.BOLD, ChatFormatting.WHITE);

    public TheCallOfGodItem() {
        super(new Item.Properties()
                .stacksTo(1)
                .rarity(Rarity.EPIC)
                .fireResistant());
    }

    @Override
    public void onEquip(SlotContext slotContext, ItemStack prevStack, ItemStack stack) {
        LivingEntity entity = slotContext.entity();
        if (entity == null) return;

        Duality.LOGGER.info("The Call of God equipped by {}", entity.getName().getString());

        entity.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            data.setRelicEquipped(true);
        });

        if (!entity.level().isClientSide()) {
            entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.2F, 0.6F);

            if (entity instanceof ServerPlayer player) {
                ServerLevel sl = player.serverLevel();
                long gameTime = sl.getGameTime();

                entity.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
                    if (!data.hasReceivedEquipMessage()) {
                        data.markEquipMessageReceived();
                        player.displayClientMessage(EQUIP_MESSAGE, true);
                        RelicWhisper.onFirstEquip(player);

                        // Priority 7: Toast, Sound, Chronicle, Codex, Particles
                        com.ember.duality.worldmemory.WorldMemoryData.get(sl).addChronicleEntry(
                                "Bound to Divine Will", "Equipped The Call of God for the first time.", gameTime);
                        com.ember.duality.codex.CodexMemoryData.get(sl).completeEntry(
                                "the_call_of_god", com.ember.duality.codex.CodexCategory.RELICS);

                        ModNetwork.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player),
                                new com.ember.duality.network.S2CDiscoveryNotificationPacket("LEGENDARY RELIC BOUND", "The Call of God", 0xFFD700));

                        sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.2, player.getZ(),
                                30, 0.5, 0.8, 0.5, 0.05);
                        sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.2f);
                    }
                });
                ModNetwork.syncDualityData(player);
            }
        }
    }

    @Override
    public void onUnequip(SlotContext slotContext, ItemStack newStack, ItemStack stack) {
        LivingEntity entity = slotContext.entity();
        if (entity == null) return;

        entity.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            data.setRelicEquipped(false);
            if (entity instanceof ServerPlayer player) {
                DualityCapability.clearStateModifiers(player, data);
            }
        });

        if (entity instanceof ServerPlayer player) {
            ModNetwork.syncDualityData(player);
        }
    }

    @Override
    public boolean canUnequip(SlotContext slotContext, ItemStack stack) {
        return false;
    }

    @Override
    public boolean canEquip(SlotContext slotContext, ItemStack stack) {
        if (slotContext.entity() instanceof net.minecraft.world.entity.player.Player player) {
            boolean alreadyEquipped = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player)
                    .map(inv -> !inv.findCurios(stack.getItem()).isEmpty())
                    .orElse(false);
            if (alreadyEquipped) return false;
        }
        return true;
    }

    @Override
    public DropRule getDropRule(SlotContext slotContext, DamageSource source, int lootingLevel,
                                boolean recentlyHit, ItemStack stack) {
        return DropRule.ALWAYS_KEEP;
    }

    @Override
    public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
        // Prevent equipping more than one Call of God
        if (slotContext.entity() instanceof net.minecraft.world.entity.player.Player player) {
            boolean alreadyEquipped = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player)
                    .map(inv -> inv.findCurios(stack.getItem()).size() > 0)
                    .orElse(false);
            if (alreadyEquipped) {
                player.displayClientMessage(
                        Component.translatable("item.duality.the_call_of_god.already_equipped")
                                .withStyle(ChatFormatting.RED), true);
                return false;
            }
        }
        return true;
    }

    @Override
    public com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier> getAttributeModifiers(SlotContext slotContext, UUID uuid, ItemStack stack) {
        com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier> modifiers = com.google.common.collect.HashMultimap.create();
        modifiers.put(net.minecraft.world.entity.ai.attributes.Attributes.LUCK, new net.minecraft.world.entity.ai.attributes.AttributeModifier(uuid, "TheCallOfGod Luck", LUCK_BONUS, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
        modifiers.put(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE, new net.minecraft.world.entity.ai.attributes.AttributeModifier(uuid, "TheCallOfGod KB Resist", KNOCKBACK_RESISTANCE, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
        modifiers.put(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, new net.minecraft.world.entity.ai.attributes.AttributeModifier(uuid, "TheCallOfGod Speed", SPEED_BONUS, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_BASE));
        modifiers.put(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED, new net.minecraft.world.entity.ai.attributes.AttributeModifier(uuid, "TheCallOfGod AtkSpeed", ATTACK_SPEED_BONUS, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_BASE));
        if (net.minecraftforge.common.ForgeMod.BLOCK_REACH.get() != null) {
            modifiers.put(net.minecraftforge.common.ForgeMod.BLOCK_REACH.get(), new net.minecraft.world.entity.ai.attributes.AttributeModifier(uuid, "TheCallOfGod BlockReach", REACH_BONUS, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
        }
        if (net.minecraftforge.common.ForgeMod.ENTITY_REACH.get() != null) {
            modifiers.put(net.minecraftforge.common.ForgeMod.ENTITY_REACH.get(), new net.minecraft.world.entity.ai.attributes.AttributeModifier(uuid, "TheCallOfGod EntityReach", REACH_BONUS, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
        }
        return modifiers;
    }

    /** Trims a modifier value to the shortest form that still reads as a number, e.g. 2.0 -> "2". */
    private static String amount(double value) {
        return value == Math.rint(value)
                ? String.valueOf((long) value)
                : String.format(java.util.Locale.ROOT, "%.2f", value);
    }

    private static String percent(double multiplier) {
        return String.valueOf(Math.round(multiplier * 100.0));
    }

    @Override
    public void appendHoverText(ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        // No name line here: Minecraft already draws the item's name directly above this text, so adding
        // it again showed "The Call of God" twice on every hover.
        tooltip.add(Component.translatable("item.duality.the_call_of_god.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.duality.the_call_of_god.origin")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.the_call_of_god.passives")
                .withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("item.duality.the_call_of_god.passives.utility",
                        amount(LUCK_BONUS), amount(REACH_BONUS))
                .withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.translatable("item.duality.the_call_of_god.passives.combat",
                        // A flat addition on a 0..1 attribute, so it is stated as a flat value. Calling
                        // it "+20%" read as a relative buff, which is not what ADDITION does.
                        amount(KNOCKBACK_RESISTANCE), percent(SPEED_BONUS), percent(ATTACK_SPEED_BONUS))
                .withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.the_call_of_god.slot")
                .withStyle(ChatFormatting.LIGHT_PURPLE)
                .append(Component.translatable("item.duality.the_call_of_god.binds")
                        .withStyle(ChatFormatting.DARK_RED)));
        tooltip.add(Component.translatable("item.duality.the_call_of_god.unlocks")
                .withStyle(ChatFormatting.GRAY));
    }
}
