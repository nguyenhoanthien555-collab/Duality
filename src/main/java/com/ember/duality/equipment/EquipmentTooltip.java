package com.ember.duality.equipment;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.equipment.effect.ConditionSpec;
import com.ember.duality.equipment.effect.EquipmentCondition;
import com.ember.duality.equipment.effect.EquipmentConditionRegistry;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import com.ember.duality.equipment.effect.EquipmentEffectTypeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders an equipment tooltip from its profile.
 *
 * <p>Authored text wins wherever it exists: a {@code .desc}, {@code .origin} or {@code .lore} key
 * present in the language file is the item's design contract and is shown verbatim. Where no key is
 * authored, the tooltip is generated from the same data the engine executes — effect lines come from
 * {@link EquipmentEffectType#describe}, so an item's advertised behaviour and its actual behaviour
 * cannot drift apart.
 *
 * <p>This replaces two parallel systems: a hardcoded client-side table that covered roughly half the
 * items and blanked the rest, and unconditional translation keys that were emitted for every item but
 * authored for only some, so uncovered items rendered raw key text.
 */
public final class EquipmentTooltip {

    private static final Map<TagKey<Item>, String> CURIO_SLOT_LABELS = buildSlotLabels();

    private EquipmentTooltip() {
    }

    private static Map<TagKey<Item>, String> buildSlotLabels() {
        Map<TagKey<Item>, String> map = new LinkedHashMap<>();
        map.put(slotTag("duality_artifact"), "Artifact");
        map.put(slotTag("duality_relic"), "Relic");
        map.put(slotTag("duality_book"), "Book");
        map.put(slotTag("duality_necklace"), "Necklace");
        map.put(slotTag("duality_ring"), "Ring");
        map.put(slotTag("duality_charm"), "Charm");
        map.put(slotTag("duality_element_charm"), "Element Charm");
        return map;
    }

    private static TagKey<Item> slotTag(String path) {
        return TagKey.create(Registries.ITEM, new ResourceLocation("curios", path));
    }

    private static String resolveValidSlotsLabel(@Nonnull ResourceLocation itemId, @Nonnull String fallback) {
        Item item = ForgeRegistries.ITEMS.getValue(itemId);
        if (item == null) {
            return fallback;
        }
        List<String> matches = new ArrayList<>();
        for (Map.Entry<TagKey<Item>, String> entry : CURIO_SLOT_LABELS.entrySet()) {
            if (item.builtInRegistryHolder().is(entry.getKey())) {
                matches.add(entry.getValue());
            }
        }
        return matches.isEmpty() ? fallback : String.join(", ", matches);
    }

    /** Appends the full tooltip for an equipment item. No-op when the id has no profile. */
    public static void append(@Nonnull ResourceLocation itemId,
                              @Nonnull String translationRoot,
                              @Nonnull String slotLabel,
                              @Nonnull ChatFormatting slotColor,
                              @Nonnull List<Component> tooltip) {
        EquipmentProfile profile = EquipmentProfileLookup.find(itemId);
        if (profile == null) {
            return;
        }

        // Curios API already renders the primary single-slot header ("Slot: Artifact" / "Slot: Relic").
        // Only emit our own line when an item fits multiple Curios slots so single-slot tooltips never duplicate.
        String resolvedSlots = resolveValidSlotsLabel(itemId, slotLabel);
        if (resolvedSlots.contains(",")) {
            tooltip.add(Component.literal("Slots: ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(resolvedSlots).withStyle(slotColor, ChatFormatting.BOLD)));
        }

        EquipmentRarity rarity = profile.rarity();
        tooltip.add(Component.literal("Rarity: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(rarity.label()).withStyle(rarity.color(), ChatFormatting.BOLD)));

        tooltip.add(affinityLine(profile.affinity()));

        // An authored origin line already carries its own "Origin:" prefix, so it is emitted as-is.
        String originKey = translationRoot + ".origin";
        if (hasTranslation(originKey)) {
            tooltip.add(Component.translatable(originKey)
                    .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
        } else {
            String origin = profile.getOriginLabel();
            if (!origin.isEmpty()) {
                tooltip.add(Component.literal("Origin: ").withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(origin).withStyle(ChatFormatting.DARK_AQUA)));
            }
        }

        appendBehaviour(itemId, translationRoot, profile, tooltip);

        String curse = profile.getCurse();
        if (!curse.isEmpty()) {
            tooltip.add(Component.literal("Curse: ").withStyle(ChatFormatting.DARK_RED)
                    .append(Component.literal(curse).withStyle(ChatFormatting.RED)));
        }

        appendLore(translationRoot, profile, tooltip);
    }

    /**
     * Renders what the item does, preferring authored text over generated text.
     *
     * <p>An authored {@code .desc} is the item's design contract and is shown verbatim. Only when no
     * such key exists does the engine describe itself from its own effects — which is what stops the
     * ~30 items that never had a {@code .desc} from rendering a raw translation key.
     */
    private static void appendBehaviour(@Nonnull ResourceLocation itemId,
                                        @Nonnull String translationRoot,
                                        @Nonnull EquipmentProfile profile,
                                        @Nonnull List<Component> tooltip) {
        String descKey = translationRoot + ".desc";
        if (hasTranslation(descKey)) {
            tooltip.add(Component.empty());
            tooltip.add(Component.translatable(descKey).withStyle(ChatFormatting.GREEN));
            return;
        }

        List<Component> effects = describeEffects(itemId);
        if (!effects.isEmpty()) {
            tooltip.add(Component.empty());
            tooltip.addAll(effects);
            return;
        }

        String summary = profile.getPassiveSummary();
        if (!summary.isEmpty()) {
            tooltip.add(Component.empty());
            tooltip.add(Component.literal(summary).withStyle(ChatFormatting.GREEN));
        }
    }

    private static void appendLore(@Nonnull String translationRoot,
                                   @Nonnull EquipmentProfile profile,
                                   @Nonnull List<Component> tooltip) {
        String loreKey = translationRoot + ".lore";
        if (hasTranslation(loreKey)) {
            tooltip.add(Component.empty());
            tooltip.add(Component.translatable(loreKey)
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            return;
        }
        String description = profile.getDescription();
        if (!description.isEmpty()) {
            tooltip.add(Component.empty());
            tooltip.add(Component.literal(description)
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
    }

    /**
     * Whether a translation key is actually authored. Emitting a key that no language file defines
     * renders the raw key to the player, which is the defect this guard exists to prevent.
     */
    private static boolean hasTranslation(@Nonnull String key) {
        return Language.getInstance().has(key);
    }

    /** Effect lines produced by the effect types themselves, in declaration order. */
    @Nonnull
    public static List<Component> describeEffects(@Nonnull ResourceLocation itemId) {
        List<Component> lines = new ArrayList<>();
        for (EquipmentEffect effect : EquipmentProfileLookup.effectsOf(itemId)) {
            if (effect.isSilent()) {
                // The item states this behaviour elsewhere — the Curse line, or a companion effect.
                // Describing it again would print the same mechanic twice.
                continue;
            }
            String qualifier = qualifierOf(effect);
            if (effect.hasDescription()) {
                // An authored key wins: content can always override generated wording, and honouring
                // it here is what keeps descriptionKey from being a dead field.
                lines.add(qualify(Component.translatable(effect.descriptionKey())
                        .withStyle(ChatFormatting.GREEN), qualifier));
                continue;
            }
            EquipmentEffectType type = EquipmentEffectTypeRegistry.get(effect.typeId());
            if (type == null) {
                continue;
            }
            for (Component line : type.describe(effect)) {
                lines.add(qualify(line.copy(), qualifier));
            }
        }
        return lines;
    }

    /**
     * Joins every condition's own qualifier, so a gated effect never advertises itself as
     * unconditional. The conditions describe themselves; the tooltip only assembles them.
     */
    @Nonnull
    private static String qualifierOf(@Nonnull EquipmentEffect effect) {
        StringBuilder joined = new StringBuilder();
        for (ConditionSpec spec : effect.conditions()) {
            EquipmentCondition condition = EquipmentConditionRegistry.get(spec.conditionId());
            if (condition == null) {
                continue;
            }
            String text = condition.describe(spec.params());
            if (text.isEmpty()) {
                continue;
            }
            if (joined.length() > 0) {
                joined.append(", ");
            }
            joined.append(text);
        }
        return joined.toString();
    }

    private static Component qualify(@Nonnull MutableComponent line, @Nonnull String qualifier) {
        if (qualifier.isEmpty()) {
            return line;
        }
        return line.append(Component.literal(" (" + qualifier + ")").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component affinityLine(Affinity affinity) {
        return switch (affinity) {
            case LIGHT -> Component.literal("Alignment: ☀ LIGHT")
                    .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
            case DARK -> Component.literal("Alignment: 🌙 DARK")
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD);
            case BALANCED -> Component.literal("Alignment: ☯ BALANCED")
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
            case NEUTRAL -> Component.literal("Alignment: ⚖ NEUTRAL")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD);
        };
    }
}
