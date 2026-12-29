package com.ember.duality.item;

import com.ember.duality.element.ElementDefinition;
import com.ember.duality.element.ElementRegistry;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import com.ember.duality.element.skill.ElementSkillRegistry;
import com.ember.duality.element.skill.client.ClientSkillData;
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
        this(elementId, skillId, rarity, ElementCharmTier.BASIC);
    }

    public ElementCharmItem(@Nonnull ResourceLocation elementId, @Nonnull ResourceLocation skillId,
                            @Nonnull Rarity rarity, @Nonnull ElementCharmTier tier) {
        super(new Item.Properties().stacksTo(1).rarity(rarity));
        this.elementId = elementId;
        this.skillId = skillId;
        this.tier = tier == null ? ElementCharmTier.BASIC : tier;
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
        String nameKey = tier.getNameKey();
        // The tier key takes the base name as an argument rather than prefixing it, so a translator
        // can place the qualifier wherever their language needs it.
        return nameKey == null ? baseName : Component.translatable(nameKey, baseName);
    }

    public int getApplicationIntensityBonus() {
        return tier.getIntensityBonus();
    }

    public double getApplicationDurationMultiplier() {
        return tier.getDurationMultiplier();
    }

    /** Cooldown multiplier this Charm's tier grants the skill it casts. At most 1. */
    public double getCooldownMultiplier() {
        return tier.getCooldownMultiplier();
    }

    /** Mana-cost multiplier this Charm's tier imposes on the skill it casts. At least 1. */
    public double getManaCostMultiplier() {
        return tier.getManaCostMultiplier();
    }

    /** Power multiplier this Charm's tier grants the skill it casts. At least 1. */
    public double getPowerMultiplier() {
        return tier.getPowerMultiplier();
    }

    /** Light/Dark/Neutral alignment of this Charm's element (Design Bible 17, section 2). */
    public String getAlignment() {
        return ElementRegistry.getAlignment(getElementId());
    }

    /**
     * Renders Tier, Element, Alignment, Skill Name, Base Damage, Cast Time, Cooldown and Mana Cost.
     *
     * <p>Reads only registries already present on the calling side, so no packet is required.
     * {@link ElementRegistry} is filled during common setup and is therefore available to the client,
     * but skill definitions load from the datapack on the server alone. The five skill-derived lines
     * are consequently omitted when {@link #getSkill()} finds nothing, which is the case on a client
     * connected to a dedicated server.
     *
     * <p>The damage, cast time, cooldown and mana figures are the tier-scaled ones, computed through the
     * same {@link ElementSkillContext} helpers the executor and the effect pipeline use, so the tooltip
     * quotes the numbers the game will actually apply rather than a list price the player never pays and a
     * baseline damage no rung above Basic ever deals.
     *
     * <p>Cast time is printed because above Basic it stops being zero. Every Charm skill is authored
     * instant, so the wind-up a rung adds is the whole of what the player will feel there, and a tooltip
     * that advertised a cheaper, stronger spell while silently adding a window they can be knocked out of
     * would be describing a different item than the one in the slot.
     */
    @Override
    public void appendHoverText(@Nonnull ItemStack stack, @Nullable Level level,
                                @Nonnull List<Component> tooltip, @Nonnull TooltipFlag flag) {
        if (showsTierRung()) {
            tooltip.add(label("tooltip.duality.charm.tier")
                    .append(Component.translatable(tier.getTierNameKey())
                            .withStyle(tierColor(), ChatFormatting.BOLD))
                    .append(Component.literal(" (" + tier.getRung() + "/" + ElementCharmTier.rungCount() + ")")
                            .withStyle(ChatFormatting.DARK_GRAY)));
        }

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

        String applicationKey = tier.getApplicationKey();
        if (applicationKey != null) {
            // The intensity and duration figures are read off the tier rather than written into the
            // translation, so the line cannot say "+2" while the enum grants +3.
            tooltip.add(Component.translatable(applicationKey,
                            tier.getIntensityBonus(), oneDecimal(tier.getDurationMultiplier()))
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
            appendSkillLines(tooltip, skill.getDisplayName().copy(),
                    skill.getBaseDamage(), skill.getCastTimeTicks(), skill.isInstant(),
                    skill.getCooldownTicks(), skill.getManaCost());
        } else if (level == null || level.isClientSide()) {
            ClientSkillData.SkillSummary summary = ClientSkillData.getSkillSummary(skillId);
            if (summary != null) {
                appendSkillLines(tooltip, Component.literal(summary.displayName()),
                        summary.baseDamage(), summary.castTimeTicks(), summary.isInstant(),
                        summary.cooldownTicks(), summary.manaCost());
            }
        }

        tooltip.add(Component.empty());
        tooltip.add(Component.translatable(getDescriptionId() + ".desc"));
    }

    private void appendSkillLines(@Nonnull List<Component> tooltip, @Nonnull MutableComponent name,
                                  double baseDamage, int baseCastTimeTicks, boolean isInstant,
                                  int baseCooldownTicks, double baseManaCost) {
        tooltip.add(label("tooltip.duality.charm.skill")
                .append(name.withStyle(ChatFormatting.AQUA)));
        tooltip.add(label("tooltip.duality.charm.damage")
                .append(Component.literal(oneDecimal(ElementSkillContext.scalePower(
                        baseDamage, tier.getPowerMultiplier()))).withStyle(ChatFormatting.RED)));
        int castTimeTicks = ElementSkillContext.scaleCastTimeTicks(
                baseCastTimeTicks, isInstant, tier.getCastTimeBonusTicks());
        tooltip.add(label("tooltip.duality.charm.cast_time")
                .append(castTimeTicks <= 0
                        ? Component.translatable("tooltip.duality.charm.instant")
                                .withStyle(ChatFormatting.GREEN)
                        : Component.translatable("tooltip.duality.charm.seconds",
                                oneDecimal(castTimeTicks / 20.0)).withStyle(ChatFormatting.YELLOW)));
        int cooldownTicks = ElementSkillContext.scaleCooldownTicks(
                baseCooldownTicks, tier.getCooldownMultiplier());
        tooltip.add(label("tooltip.duality.charm.cooldown")
                .append(Component.translatable("tooltip.duality.charm.seconds",
                        oneDecimal(cooldownTicks / 20.0)).withStyle(ChatFormatting.GOLD)));
        double manaCost = ElementSkillContext.scaleManaCost(
                baseManaCost, tier.getManaCostMultiplier());
        tooltip.add(label("tooltip.duality.charm.mana")
                .append(Component.literal(oneDecimal(manaCost)).withStyle(ChatFormatting.BLUE)));
    }

    /** Colour of the tier name on the rung line, so the ladder reads at a glance. */
    private ChatFormatting tierColor() {
        return switch (tier) {
            case BASIC -> ChatFormatting.GRAY;
            case IMPROVED -> ChatFormatting.WHITE;
            case ADVANCED -> ChatFormatting.AQUA;
            case SUPERIOR -> ChatFormatting.LIGHT_PURPLE;
            case MASTERWORK -> ChatFormatting.GOLD;
        };
    }

    /**
     * Whether this item sits on the Charm tier ladder and should print its rung.
     *
     * <p>Subclasses that reuse this class purely for its cast path — a Sigil, a Ritual — are registered
     * at {@link ElementCharmTier#BASIC} because the ladder does not apply to them, so they turn this off
     * rather than advertise a rung they do not occupy.
     */
    protected boolean showsTierRung() {
        return true;
    }

    /** Grey "{@code <label>: }" prefix shared by every Charm tooltip line. */
    private static MutableComponent label(@Nonnull String labelKey) {
        return Component.translatable(labelKey).withStyle(ChatFormatting.GRAY).append(": ");
    }

    private static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
