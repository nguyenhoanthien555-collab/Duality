package com.ember.duality.item;

import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.equipment.EquipmentProfile;
import com.ember.duality.equipment.EquipmentProfileLookup;
import com.ember.duality.equipment.EquipmentTooltip;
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
                EquipmentProfile profile = EquipmentProfileLookup.find(key);
                if (profile != null && !AlignmentManager.isEquippable(sp.getUUID(), profile)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Vanilla rarity comes from the profile rather than the fixed constructor value, so an UNCOMMON or
     * EPIC artifact no longer reports itself as RARE. The true Duality tier is still rendered on the
     * tooltip by {@link EquipmentTooltip}.
     */
    @Override
    public Rarity getRarity(ItemStack stack) {
        var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key != null) {
            EquipmentProfile profile = EquipmentProfileLookup.find(key);
            if (profile != null) {
                return profile.rarity().vanilla();
            }
        }
        return super.getRarity(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key == null) {
            return;
        }
        EquipmentTooltip.append(key, this.getDescriptionId(), "Duality Artifact",
                ChatFormatting.DARK_GREEN, tooltip);
    }
}

