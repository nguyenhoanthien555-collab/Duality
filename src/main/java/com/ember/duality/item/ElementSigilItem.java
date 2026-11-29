package com.ember.duality.item;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import javax.annotation.Nonnull;

/**
 * A Sigil: the tier above a Basic Charm in the Element Charm line.
 *
 * <p>Deliberately a {@link ElementCharmItem} subclass rather than a parallel item type. Everything a
 * castable charm needs already keys off that type — the {@code duality_element_charm} Curios slot, the
 * {@code instanceof} resolution in the player skill controller, the server-side mana and cooldown path,
 * and the tooltip — so a Sigil inherits the whole authoritative cast path and adds no second one. What
 * makes it a Sigil is the skill it points at, not new machinery here.
 *
 * <p>The tier ladder ({@code ElementCharmTier}) is a different axis and is left alone: it scales
 * <em>elemental application</em> and cast economy on a charm, and a Sigil is always registered at
 * {@code BASIC} on that axis. A Sigil's advantage lives entirely in its authored skill — target mode,
 * aura depth, cast channel, cost — which is what keeps Basic Charms and their upgrades untouched.
 *
 * <p>Because the name is authored per Sigil rather than derived from the element, this overrides the
 * charm's description id: without it an Infernal Sigil would render as "Fire Charm" and read its
 * tooltip out of the charm's language keys.
 */
public class ElementSigilItem extends ElementCharmItem {

    private final String nameKey;

    public ElementSigilItem(@Nonnull ResourceLocation elementId, @Nonnull ResourceLocation skillId,
                            @Nonnull Rarity rarity, @Nonnull String nameKey) {
        super(elementId, skillId, rarity, ElementCharmTier.BASIC);
        this.nameKey = nameKey;
    }

    @Override
    public String getDescriptionId() {
        return nameKey;
    }

    /**
     * No rung line. A Sigil sits at {@code BASIC} only because the tier axis does not apply to it, and
     * printing "Basic (1/5)" would claim it is the bottom of a ladder it is not on at all.
     */
    @Override
    protected boolean showsTierRung() {
        return false;
    }

    /** Its own name, undecorated: the charm tier prefixes do not apply to a Sigil. */
    @Override
    public Component getName(@Nonnull ItemStack stack) {
        return Component.translatable(nameKey);
    }
}
