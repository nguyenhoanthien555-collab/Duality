package com.ember.duality.client.tooltip;

import com.ember.duality.Duality;
import com.ember.duality.alignment.Affinity;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.equipment.EquipmentProfile;
import com.ember.duality.equipment.EquipmentProfileLookup;
import com.ember.duality.item.ElementCharmItem;
import com.ember.duality.item.TheCallOfGodItem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Client-side tooltip additions that the items themselves cannot make.
 *
 * <p>Item identity — rarity, alignment, origin, effects, curse, lore — is rendered by the items
 * themselves from their profiles. Two things are left over, and they are all this class does: how the
 * viewing player's own alignment interacts with the item they are looking at, which depends on client
 * state no item can see, and the authored {@code .desc} line of a plain crafting material, which has
 * no item class of its own to render it.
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
            // No lore line here. The relic renders its own from item.duality.the_call_of_god.lore, and
            // this one used to be appended underneath it: the tooltip carried two different flavour
            // texts, the second calling the relic "unknown" directly below its stated origin and
            // passives. The abilities block stays, because it is player-state dependent — those six
            // behaviours are gated on hasRelicEquipped(), which is exactly what this item sets.
            if (Screen.hasShiftDown()) buildAbilities(tip);
            else tip.add(Component.literal("Hold Shift for abilities").withStyle(ChatFormatting.YELLOW));
            return;
        }

        var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        if (key == null || !key.getNamespace().equals(Duality.MOD_ID)) return;
        EquipmentProfile profile = EquipmentProfileLookup.find(key);
        if (profile == null) {
            appendMaterialDescription(item, tip);
            return;
        }

        appendAlignmentAdvice(tip, profile);
    }

    /**
     * Renders the authored {@code .desc} line for a crafting material.
     *
     * <p>Twenty materials had a written {@code .desc} in the language file that nothing ever read: they
     * are plain {@link net.minecraft.world.item.Item} registrations, so no {@code appendHoverText} of
     * theirs emitted it and they had no {@link EquipmentProfile} for {@code EquipmentTooltip} to find.
     * The text said what each material is for — which boss drops it, which recipe wants it — and none
     * of it reached the player.
     *
     * <p>Items that already render their own description are excluded rather than de-duplicated:
     * {@link ElementCharmItem} does so for every Charm, Sigil and Ritual focus, and appending here as
     * well would print the same sentence twice.
     */
    private static void appendMaterialDescription(net.minecraft.world.item.Item item, List<Component> tip) {
        if (item instanceof ElementCharmItem) {
            return;
        }
        String descKey = item.getDescriptionId() + ".desc";
        if (!Language.getInstance().has(descKey)) {
            return;
        }
        tip.add(Component.translatable(descKey).withStyle(ChatFormatting.GRAY));
    }

    /**
     * Whether the viewing player can currently equip this item. Dominance and rarity gating are enforced in
     * {@code canEquip}; this surfaces that rule before the player tries.
     */
    private static void appendAlignmentAdvice(List<Component> tip, EquipmentProfile profile) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || profile == null || profile.affinity() == Affinity.NEUTRAL) {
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

        String rejection = AlignmentManager.validateEquipment(mc.player.getUUID(), profile);
        if (rejection != null) {
            tip.add(Component.literal("✗ " + rejection).withStyle(ChatFormatting.RED));
        } else {
            tip.add(Component.literal("✓ Can equip").withStyle(ChatFormatting.GREEN));
        }

        // Equipped is not the same as active. The gate above is consulted once, when the item is
        // put on; dominance is re-evaluated every poll, so an item that was perfectly equippable
        // can be inert now. Only shown when it actually is.
        if (profile.affinity().isSuppressedBy(dom)) {
            tip.add(Component.translatable("tooltip.duality.alignment.incompatible")
                    .withStyle(ChatFormatting.RED));
        }
    }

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
