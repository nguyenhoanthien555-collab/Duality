package com.ember.duality.client.tooltip;

import com.ember.duality.Duality;
import com.ember.duality.alignment.Affinity;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.equipment.EquipmentProfile;
import com.ember.duality.equipment.EquipmentProfileLookup;
import com.ember.duality.item.TheCallOfGodItem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Client-side tooltip additions that depend on player state.
 *
 * <p>Item identity — rarity, alignment, origin, effects, curse, lore — is rendered by the items
 * themselves from their profiles. This class only appends what a profile cannot know: how the
 * viewing player's own alignment interacts with the item they are looking at.
 *
 * <p>It previously owned a hardcoded table of ~22 items and called {@code tip.clear()}, which both
 * duplicated profile data and blanked the tooltip of every item the table did not cover. That table
 * is gone; its authored provenance strings now live on the profiles.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ModTooltips {

    private ModTooltips() {
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        var item = event.getItemStack().getItem();
        List<Component> tip = event.getToolTip();

        if (item instanceof TheCallOfGodItem) {
            tip.add(lore("An unknown relic. Two forces exist within."));
            if (Screen.hasShiftDown()) buildAbilities(tip);
            else tip.add(Component.literal("Hold Shift for abilities").withStyle(ChatFormatting.YELLOW));
            return;
        }

        var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        if (key == null || !key.getNamespace().equals(Duality.MOD_ID)) return;
        EquipmentProfile profile = EquipmentProfileLookup.find(key);
        if (profile == null) return;

        appendAlignmentAdvice(tip, profile.affinity());
    }

    /**
     * Whether the viewing player can currently equip this item. Dominance gating is enforced in
     * {@code canEquip}; this only surfaces that rule before the player tries.
     */
    private static void appendAlignmentAdvice(List<Component> tip, Affinity affinity) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || affinity == Affinity.NEUTRAL) {
            return;
        }
        var dom = AlignmentManager.getDominance(mc.player.getUUID());
        int effDiff = AlignmentManager.get(mc.player.getUUID()).getEffectiveDiff();

        tip.add(Component.empty());
        tip.add(Component.literal("── Your Alignment ──").withStyle(ChatFormatting.DARK_GRAY));
        tip.add(Component.literal("Dominance: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(dom.name()).withStyle(
                    dom == AlignmentManager.Dominance.LIGHT ? ChatFormatting.GOLD :
                    dom == AlignmentManager.Dominance.DARK ? ChatFormatting.DARK_PURPLE :
                    ChatFormatting.WHITE)));
        tip.add(Component.literal("Eff. Diff: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(String.valueOf(effDiff)).withStyle(ChatFormatting.WHITE)));

        if (affinity.isBlockedBy(dom)) {
            tip.add(Component.literal("✗ Blocked by dominance").withStyle(ChatFormatting.RED));
        } else if (affinity == Affinity.BALANCED) {
            tip.add(Component.literal("✓ Always equippable (Balance)").withStyle(ChatFormatting.GREEN));
        } else {
            tip.add(Component.literal("✓ Can equip").withStyle(ChatFormatting.GREEN));
        }
    }

    private static MutableComponent lore(String s) { return Component.literal(s).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC); }

    private static void buildAbilities(List<Component> tip) {
        tip.add(Component.empty());
        tip.add(Component.literal("Holy:").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        tip.add(Component.literal("  Divine Smite — every 3rd hit explodes").withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal("  Sacred Ground — stand still to heal allies").withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal("  Divine Presence — allies regen nearby").withStyle(ChatFormatting.GRAY));
        tip.add(Component.empty());
        tip.add(Component.literal("Unholy:").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
        tip.add(Component.literal("  Corruption Mark — 15% chance per hit").withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal("  Soul Eater — heal on kill").withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal("  Corrupted Power — more dmg, less healing").withStyle(ChatFormatting.GRAY));
    }
}
