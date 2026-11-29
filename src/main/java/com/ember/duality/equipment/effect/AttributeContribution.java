package com.ember.duality.equipment.effect;

import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import javax.annotation.Nonnull;

/**
 * A single attribute modifier an effect wants applied while its item is equipped.
 *
 * <p>The {@code slug} participates in the modifier UUID seed alongside the source item id, which is
 * what allows one item to declare several contributions to the same attribute without them
 * colliding and silently overwriting each other.
 *
 * @param attribute the target attribute
 * @param value     the modifier value, in whatever units {@code operation} implies
 * @param operation ADDITION for flat units, MULTIPLY_BASE for a fraction of the base value
 * @param slug      short stable discriminator, unique within one item's contribution set
 */
public record AttributeContribution(@Nonnull Attribute attribute,
                                    double value,
                                    @Nonnull AttributeModifier.Operation operation,
                                    @Nonnull String slug) {
}
