package com.ember.duality.client.tooltip;

import com.ember.duality.Duality;
import com.ember.duality.alignment.AlignmentManager;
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
import java.util.Map;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ModTooltips {

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        var item = event.getItemStack().getItem();
        List<Component> tip = event.getToolTip();

        if (item instanceof TheCallOfGodItem) {
            tip.clear();
            tip.add(Component.literal("The Call of God").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
            tip.add(lore("An unknown relic. Two forces exist within."));
            if (Screen.hasShiftDown()) buildAbilities(tip);
            else tip.add(Component.literal("Hold Shift for abilities").withStyle(ChatFormatting.YELLOW));
            return;
        }

        var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        if (key == null || !key.getNamespace().equals(Duality.MOD_ID)) return;
        ItemInfo info = ITEMS.get(key.getPath());
        if (info == null) return;

        tip.clear();
        tip.add(Component.literal(info.name).withStyle(info.rarityColor, ChatFormatting.BOLD));
        if (info.lore != null) tip.add(lore(info.lore));
        tip.add(Component.empty());
        tip.add(stat("Rarity: ", info.rarity, info.rarityColor));
        tip.add(stat("Origin: ", info.origin, ChatFormatting.GRAY));
        if (info.alignment != null) tip.add(stat("Alignment: ", info.alignment, ChatFormatting.WHITE));
        tip.add(Component.empty());
        if (info.ability != null) tip.add(ability(info.ability));
        if (info.curse != null) tip.add(curse(info.curse));
        tip.add(Component.empty());
        tip.add(Component.literal("Equip in Curios slot").withStyle(ChatFormatting.DARK_GRAY));

        // Dynamic alignment info
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && info.alignment != null && !info.alignment.equals("Neutral")) {
            var dom = AlignmentManager.getDominance(mc.player.getUUID());
            var data = AlignmentManager.get(mc.player.getUUID());
            int effDiff = data.getEffectiveDiff();
            String itemAlign = info.alignment.toLowerCase();

            tip.add(Component.empty());
            tip.add(Component.literal("── Your Alignment ──").withStyle(ChatFormatting.DARK_GRAY));
            tip.add(Component.literal("Dominance: ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(dom.name()).withStyle(
                        dom == AlignmentManager.Dominance.LIGHT ? ChatFormatting.GOLD :
                        dom == AlignmentManager.Dominance.DARK ? ChatFormatting.DARK_PURPLE :
                        ChatFormatting.WHITE)));
            tip.add(Component.literal("Eff. Diff: ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(String.valueOf(effDiff)).withStyle(ChatFormatting.WHITE)));

            boolean blocked = (dom == AlignmentManager.Dominance.LIGHT && itemAlign.equals("dark"))
                           || (dom == AlignmentManager.Dominance.DARK && itemAlign.equals("light"));
            if (blocked) {
                tip.add(Component.literal("✗ Blocked by dominance").withStyle(ChatFormatting.RED));
            } else if (itemAlign.equals("balanced")) {
                tip.add(Component.literal("✓ Always equippable (Balance)").withStyle(ChatFormatting.GREEN));
            } else {
                tip.add(Component.literal("✓ Can equip").withStyle(ChatFormatting.GREEN));
            }
        }
    }

    private record ItemInfo(String name, String lore, String rarity, String origin, String alignment,
                            String ability, String curse, ChatFormatting rarityColor) {}

    private static MutableComponent lore(String s) { return Component.literal(s).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC); }
    private static MutableComponent stat(String label, String value, ChatFormatting c) { return Component.literal(label).withStyle(ChatFormatting.GRAY).append(Component.literal(value).withStyle(c)); }
    private static MutableComponent ability(String s) { return Component.literal(s).withStyle(ChatFormatting.GREEN); }
    private static MutableComponent curse(String s) { return Component.literal(s).withStyle(ChatFormatting.RED); }

    private static final Map<String, ItemInfo> ITEMS = Map.ofEntries(
        Map.entry("golden_gospel", new ItemInfo("The Golden Gospel", "A holy book radiating divine light.", "Rare", "Crafted", "Light",
            "+10% Light Damage, +10% Defense, +8% Speed", "-15% Dark Resistance", ChatFormatting.GOLD)),
        Map.entry("the_isolation", new ItemInfo("The Isolation", "A forbidden grimoire bound in shadow.", "Rare", "Crafted", "Dark",
            "+12% Darkness Damage, Knockback Resist", "-15% Light Resistance", ChatFormatting.DARK_PURPLE)),
        Map.entry("duality_codex", new ItemInfo("Duality Codex", "Light and darkness bound as one.", "Epic", "Crafted", "Balanced",
            "+10% Light Damage, +10% Dark Damage, +10% Defense", null, ChatFormatting.AQUA)),
        Map.entry("shadow_fragment", new ItemInfo("Shadow Fragment", "A shard of pure shadow essence.", "Rare", "Crafted", "Dark",
            "+10% Darkness Damage, +8% Speed", "-10% Light Resistance", ChatFormatting.DARK_PURPLE)),
        Map.entry("holy_emblem", new ItemInfo("Holy Emblem", "An emblem blessed with sacred light.", "Rare", "Crafted", "Light",
            "+10% Light Damage, +10% Defense", "-10% Dark Resistance", ChatFormatting.GOLD)),
        Map.entry("warden_heart", new ItemInfo("Warden Heart", "The still-beating heart of the Warden.", "Epic", "Boss: Warden", "Dark",
            "+12% Darkness Damage, +4 Max Health", null, ChatFormatting.DARK_PURPLE)),
        Map.entry("elemental_core", new ItemInfo("Elemental Core", "A core humming with balanced energy.", "Rare", "Crafted", "Neutral",
            "+8% Damage, +10% Defense, Knockback Resist", "-5% Light Res, -5% Dark Res", ChatFormatting.BLUE)),
        Map.entry("ancient_memory", new ItemInfo("Ancient Memory", "A fragment from a bygone era.", "Uncommon", "Dungeon Loot", "Neutral",
            "+15% Experience Gain", null, ChatFormatting.GREEN)),
        Map.entry("eclipse_fragment", new ItemInfo("Eclipse Fragment", "Half sun, half moon — eternal twilight.", "Epic", "End City", "Balanced",
            "+10% Light Damage, +10% Dark Damage", null, ChatFormatting.AQUA)),
        Map.entry("abyssal_memory", new ItemInfo("Abyssal Memory", "Ancient crystal humming with void energy.", "Rare", "Bastion", "Dark",
            "+10% Darkness Damage, Knockback Resist", null, ChatFormatting.DARK_PURPLE)),
        Map.entry("abyssal_crown", new ItemInfo("Abyssal Crown", "A crown of forgotten kings of the deep.", "Epic", "Dungeon Boss", "Dark",
            "+12% Dark Damage, +4 Max Health, +2 Armor Toughness", "-10% Healing", ChatFormatting.DARK_PURPLE)),
        Map.entry("saint_halo", new ItemInfo("Saint's Broken Halo", "A shattered halo holding divine power.", "Epic", "Dungeon Boss", "Light",
            "+12% Light Damage, +15% Defense, +8% Speed", "Damage reduces Light power", ChatFormatting.GOLD)),
        Map.entry("warrior_oath", new ItemInfo("Warrior's Last Oath", "The final vow of a warrior.", "Epic", "Dungeon Boss", "Neutral",
            "+15% Defense, +4 Max Health, Knockback Resist", "Cannot retreat below 30% HP", ChatFormatting.RED)),
        Map.entry("darkness_core", new ItemInfo("Darkness Core", "The Warden's essence.", "Legendary", "Boss: Warden", "Dark",
            "+15% Darkness Damage", null, ChatFormatting.DARK_PURPLE)),
        Map.entry("nether_soul", new ItemInfo("Nether Soul", "The Wither's soul.", "Legendary", "Boss: Wither", "Dark",
            "+12% Darkness Damage", null, ChatFormatting.RED)),
        Map.entry("dragon_essence", new ItemInfo("Dragon Essence", "The last dragon's essence.", "Mythic", "Boss: Ender Dragon", "Balanced",
            "+18% Universal Damage", null, ChatFormatting.LIGHT_PURPLE)),
        Map.entry("void_crystal", new ItemInfo("Void Crystal", "Grants void immunity.", "Epic", "Dungeon Loot", "Dark",
            "+10% Damage, Void Immunity", null, ChatFormatting.DARK_BLUE)),
        Map.entry("duality_fragment", new ItemInfo("Duality Fragment", "Harmonizes light and darkness.", "Mythic", "End City", "Balanced",
            "+12% Balanced Damage", null, ChatFormatting.AQUA)),
        Map.entry("celestial_core", new ItemInfo("Celestial Core", "Massively amplifies holy power.", "Legendary", "Ancient City", "Light",
            "+15% Light Damage", null, ChatFormatting.GOLD)),
        Map.entry("origin_fragment", new ItemInfo("Origin Fragment", "The first shard. Perfect sync.", "Mythic", "Ancient City", "Balanced",
            "+15% Universal Damage", null, ChatFormatting.AQUA)),
        Map.entry("artifact_core", new ItemInfo("Artifact Core", "Used to craft Duality artifacts.", "Common", "Crafted", null, null, null, ChatFormatting.GRAY)),
        Map.entry("relic_fragment", new ItemInfo("Relic Fragment", "Used to craft legendary relics.", "Epic", "Dungeon Loot", null, null, null, ChatFormatting.GRAY))
    );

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
