package com.ember.duality.item;

import com.ember.duality.alignment.AlignmentManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Base class for all Duality Curios-slot Artifacts.
 * Implements ICurioItem for Curios API compatibility.
 */
public class ArtifactItem extends Item implements ICurioItem {

    public ArtifactItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
    }

    @Override
    public boolean canEquip(SlotContext slotContext, ItemStack stack) {
        if (slotContext.entity() instanceof ServerPlayer sp) {
            var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (key != null) {
                String affinity = AlignmentManager.getItemAffinity(key.toString());
                AlignmentManager.Dominance dom = AlignmentManager.getDominance(sp.getUUID());
                if ("dark".equals(affinity) && dom == AlignmentManager.Dominance.LIGHT) return false;
                if ("light".equals(affinity) && dom == AlignmentManager.Dominance.DARK) return false;
            }
        }
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        String itemId = key != null ? key.toString() : "";
        String affinity = AlignmentManager.getItemAffinity(itemId);

        // Slot Type
        tooltip.add(Component.literal("Slot: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal("Duality Artifact").withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD)));

        // Alignment Tag
        Component alignComp = switch (affinity) {
            case "light" -> Component.literal("Alignment: ☀ LIGHT").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
            case "dark" -> Component.literal("Alignment: 🌙 DARK").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD);
            case "balanced" -> Component.literal("Alignment: ☯ BALANCED").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
            default -> Component.literal("Alignment: ⚖ NEUTRAL").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD);
        };
        tooltip.add(alignComp);
        tooltip.add(Component.empty());

        // Effect Description
        String descKey = this.getDescriptionId() + ".desc";
        tooltip.add(Component.translatable(descKey).withStyle(ChatFormatting.GREEN));

        // Origin Tag
        String originKey = this.getDescriptionId() + ".origin";
        tooltip.add(Component.translatable(originKey).withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));

        // Lore Text
        String loreKey = this.getDescriptionId() + ".lore";
        tooltip.add(Component.translatable(loreKey).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}

