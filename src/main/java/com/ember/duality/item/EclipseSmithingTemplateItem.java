package com.ember.duality.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SmithingTemplateItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class EclipseSmithingTemplateItem extends SmithingTemplateItem {

    private static final ChatFormatting TITLE = ChatFormatting.LIGHT_PURPLE;
    private static final ChatFormatting DESC = ChatFormatting.GRAY;

    private static final Component ECLIPSE_UPGRADE = Component.translatable(
            "item.duality.smithing_template.eclipse_upgrade.applies_to").withStyle(DESC);
    private static final Component ECLIPSE_INGREDIENTS = Component.translatable(
            "item.duality.smithing_template.eclipse_upgrade.ingredients").withStyle(DESC);
    private static final Component ECLIPSE_UPGRADE_DESC = Component.translatable(
            "upgrade.duality.eclipse_upgrade").withStyle(TITLE);
    private static final Component ECLIPSE_BASE_SLOT = Component.translatable(
            "item.duality.smithing_template.eclipse_upgrade.base_slot_description");
    private static final Component ECLIPSE_ADDITIONS_SLOT = Component.translatable(
            "item.duality.smithing_template.eclipse_upgrade.additions_slot_description");

    private static final ResourceLocation EMPTY_SLOT_SWORD = new ResourceLocation("minecraft", "item/empty_slot_sword");
    private static final ResourceLocation EMPTY_SLOT_INGOT = new ResourceLocation("minecraft", "item/empty_slot_ingot");

    private static final List<ResourceLocation> BASE_SLOT_ICONS = List.of(EMPTY_SLOT_SWORD);
    private static final List<ResourceLocation> ADDITION_SLOT_ICONS = List.of(EMPTY_SLOT_INGOT);

    public EclipseSmithingTemplateItem() {
        super(ECLIPSE_UPGRADE, ECLIPSE_INGREDIENTS, ECLIPSE_UPGRADE_DESC,
                ECLIPSE_BASE_SLOT, ECLIPSE_ADDITIONS_SLOT,
                BASE_SLOT_ICONS, ADDITION_SLOT_ICONS);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("\"The convergence of light and darkness.\"").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
    }
}
