package com.ember.duality.item;

import com.ember.duality.element.ElementDefinition;
import com.ember.duality.element.ElementRegistry;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/**
 * Base class for Element Charms — collectible items that each grant a single active elemental skill.
 * Replaces the Vision skill library as the active-combat itemization model (Design Bible 17, section 4).
 *
 * <p>Charms occupy the {@code duality_element_charm} Curios slot: slot 0 is cast with G, slot 1 with H.
 *
 * <p>Deliberately does not extend {@link ArtifactItem}. That class refuses equipping when an item's
 * affinity opposes the player's Dominance, which would stop a Light-dominant player from using a
 * Dark-aligned Charm — contradicting Design Bible 17, section 1.1, where neither alignment is
 * morally superior. Charms therefore carry no equip restriction.
 */
public class ElementCharmItem extends Item implements ICurioItem {

    private final ResourceLocation elementId;
    private final ResourceLocation skillId;
    private final ElementCharmTier tier;

    public ElementCharmItem(@Nonnull ResourceLocation elementId, @Nonnull ResourceLocation skillId,
                            @Nonnull Rarity rarity) {
        this(elementId, skillId, rarity, ElementCharmTier.BASE);
    }

    public ElementCharmItem(@Nonnull ResourceLocation elementId, @Nonnull ResourceLocation skillId,
                            @Nonnull Rarity rarity, @Nonnull ElementCharmTier tier) {
        super(new Item.Properties().stacksTo(1).rarity(rarity));
        this.elementId = elementId;
        this.skillId = skillId;
        this.tier = tier == null ? ElementCharmTier.BASE : tier;
    }

    /** Skill this Charm casts, resolved against {@link ElementSkillRegistry} at call time. */
    public ResourceLocation getSkillId() {
        return skillId;
    }

    /**
     * Loaded skill definition, or null when unavailable.
     * Skills load through SkillLoader on the server only, so this is null on a dedicated-server client.
     */
    @Nullable
    public ElementSkill getSkill() {
        return ElementSkillRegistry.get(skillId);
    }

    /**
     * Element of this Charm. The loaded skill is authoritative; the element declared at registration
     * is the client-side fallback, since skill definitions are never synced to clients.
     */
    public ResourceLocation getElementId() {
        ElementSkill skill = getSkill();
        return skill != null ? skill.getElementId() : elementId;
    }

    public ElementCharmTier getTier() {
        return tier;
    }

    @Override
    public String getDescriptionId() {
        // Variants share the base Charm's localized name and description; the tier is added by
        // getName so upgrades never degrade into untranslated registry IDs.
        return "item.duality." + elementId.getPath() + "_charm";
    }

    @Override
    public Component getName(@Nonnull ItemStack stack) {
        Component baseName = Component.translatable(getDescriptionId());
        return switch (tier) {
            case BASE -> baseName;
            case PLUS -> baseName.copy().append("+");
            default -> Component.literal(tier.getDisplayPrefix()).append(baseName);
        };
    }

    public int getApplicationIntensityBonus() {
        return tier.getIntensityBonus();
    }

    public double getApplicationDurationMultiplier() {
        return tier.getDurationMultiplier();
    }

    /** Light/Dark/Neutral alignment of this Charm's element (Design Bible 17, section 2). */
    public String getAlignment() {
        return ElementRegistry.getAlignment(getElementId());
    }

    /**
     * Renders Element, Alignment, Skill Name, Base Damage and Base Cooldown (Sprint 3.0 decision D5).
     *
     * <p>Reads only registries already present on the calling side, so no packet is required.
     * {@link ElementRegistry} is filled during common setup and is therefore available to the client,
     * but skill definitions load from the datapack on the server alone. The three skill-derived lines
     * are consequently omitted when {@link #getSkill()} finds nothing, which is the case on a client
     * connected to a dedicated server.
     */
    @Override
    public void appendHoverText(@Nonnull ItemStack stack, @Nullable Level level,
                                @Nonnull List<Component> tooltip, @Nonnull TooltipFlag flag) {
        tooltip.add(label("tooltip.duality.charm.slot")
                .append(Component.translatable("tooltip.duality.charm.slot_value")
                        .withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD)));

        ResourceLocation id = getElementId();
        ElementDefinition element = ElementRegistry.get(id);
        MutableComponent elementName = element != null
                ? Component.translatable(element.getDisplayNameKey())
                : Component.literal(id.getPath());
        if (element != null) {
            elementName.withStyle(style -> style.withColor(TextColor.fromRgb(element.getColor())));
        }
        tooltip.add(label("tooltip.duality.charm.element").append(elementName));

        if (tier != ElementCharmTier.BASE) {
            tooltip.add(Component.literal(tier.getDisplayPrefix() + "Elemental Application")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }

        String alignment = getAlignment();
        ChatFormatting alignmentColor = switch (alignment) {
            case ElementRegistry.ALIGNMENT_LIGHT -> ChatFormatting.YELLOW;
            case ElementRegistry.ALIGNMENT_DARK -> ChatFormatting.DARK_PURPLE;
            default -> ChatFormatting.GRAY;
        };
        tooltip.add(label("tooltip.duality.charm.alignment")
                .append(Component.translatable("tooltip.duality.alignment." + alignment)
                        .withStyle(alignmentColor, ChatFormatting.BOLD)));

        ElementSkill skill = getSkill();
        if (skill != null) {
            tooltip.add(label("tooltip.duality.charm.skill")
                    .append(skill.getDisplayName().copy().withStyle(ChatFormatting.AQUA)));
            tooltip.add(label("tooltip.duality.charm.damage")
                    .append(Component.literal(oneDecimal(skill.getBaseDamage())).withStyle(ChatFormatting.RED)));
            tooltip.add(label("tooltip.duality.charm.cooldown")
                    .append(Component.translatable("tooltip.duality.charm.seconds",
                            oneDecimal(skill.getCooldownTicks() / 20.0)).withStyle(ChatFormatting.GOLD)));
        }

        tooltip.add(Component.empty());
        tooltip.add(Component.translatable(getDescriptionId() + ".desc"));
    }

    /** Grey "{@code <label>: }" prefix shared by every Charm tooltip line. */
    private static MutableComponent label(@Nonnull String labelKey) {
        return Component.translatable(labelKey).withStyle(ChatFormatting.GRAY).append(": ");
    }

    private static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
