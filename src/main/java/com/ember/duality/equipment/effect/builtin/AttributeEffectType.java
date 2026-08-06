package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.AttributeContribution;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Applies one vanilla or modded attribute modifier while the item is equipped.
 *
 * <p>Replaces the former per-effect-type switch: every stat bonus is now this one type with
 * different params, so a new stat needs no engine change.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code attribute} — registry id, e.g. {@code minecraft:generic.armor} (required)</li>
 *   <li>{@code value} — modifier magnitude (default 0)</li>
 *   <li>{@code operation} — {@code ADDITION}, {@code MULTIPLY_BASE} or {@code MULTIPLY_TOTAL}
 *       (default {@code ADDITION})</li>
 *   <li>{@code slug} — discriminator when one item contributes several modifiers to the same
 *       attribute (default: the attribute path)</li>
 * </ul>
 */
public final class AttributeEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "attribute");
    public static final AttributeEffectType INSTANCE = new AttributeEffectType();

    private AttributeEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public void collectAttributes(@Nonnull EffectParams params, @Nonnull Consumer<AttributeContribution> sink) {
        ResourceLocation attributeId = params.getId("attribute");
        if (attributeId == null) {
            Duality.LOGGER.warn("{}: missing 'attribute' param; contribution skipped", ID);
            return;
        }
        Attribute attribute = ForgeRegistries.ATTRIBUTES.getValue(attributeId);
        if (attribute == null) {
            Duality.LOGGER.warn("{}: unknown attribute {}; contribution skipped", ID, attributeId);
            return;
        }
        double value = params.getDouble("value", 0.0);
        if (Math.abs(value) < 1.0e-6) {
            return;
        }
        AttributeModifier.Operation operation = parseOperation(params.getString("operation", "ADDITION"));
        String slug = params.getString("slug", attributeId.getPath());
        sink.accept(new AttributeContribution(attribute, value, operation, slug));
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        EffectParams params = effect.params();
        ResourceLocation attributeId = params.getId("attribute");
        double value = params.getDouble("value", 0.0);
        if (attributeId == null || Math.abs(value) < 1.0e-6) {
            return List.of();
        }
        boolean multiplicative = !"ADDITION".equalsIgnoreCase(params.getString("operation", "ADDITION"));
        String magnitude = multiplicative
                ? EffectDescriptions.percent(value)
                : EffectDescriptions.flat(value);
        String label = attributeLabel(attributeId);
        String text = magnitude + " " + label;
        return List.of(value < 0 ? EffectDescriptions.drawback(text) : EffectDescriptions.benefit(text));
    }

    /**
     * Prefers the attribute's own translation key so modded attributes read correctly and Duality
     * does not maintain its own name table.
     */
    private static String attributeLabel(@Nonnull ResourceLocation attributeId) {
        Attribute attribute = ForgeRegistries.ATTRIBUTES.getValue(attributeId);
        if (attribute != null) {
            return Component.translatable(attribute.getDescriptionId()).getString();
        }
        return EffectDescriptions.title(attributeId.getPath());
    }

    private static AttributeModifier.Operation parseOperation(@Nonnull String raw) {
        return switch (raw.toUpperCase(Locale.ROOT)) {
            case "MULTIPLY_BASE" -> AttributeModifier.Operation.MULTIPLY_BASE;
            case "MULTIPLY_TOTAL" -> AttributeModifier.Operation.MULTIPLY_TOTAL;
            default -> AttributeModifier.Operation.ADDITION;
        };
    }
}
