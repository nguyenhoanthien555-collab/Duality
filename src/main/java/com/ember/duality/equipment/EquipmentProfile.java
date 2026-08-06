package com.ember.duality.equipment;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.alignment.AlignmentWeight;
import com.ember.duality.equipment.effect.EquipmentEffect;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * The contract the equipment engine consumes. Artifacts and relics differ in flavour, rarity curve
 * and acquisition, but the engine treats them identically — so it depends on this, never on the
 * concrete profile classes.
 *
 * <p>Implementing this is what makes a profile authoritative: once the engine reads behaviour from
 * here, a side table of hardcoded behaviour (the former {@code RELIC_EFFECTS} map) has nothing left
 * to do.
 */
public interface EquipmentProfile {

    /** Registry id, matching the item's registry name. */
    @Nonnull
    ResourceLocation getEquipmentId();

    /** Human-readable name used in logs and tooltips. */
    @Nonnull
    String getDisplayName();

    /** Rarity token: {@code COMMON}, {@code UNCOMMON}, {@code RARE}, {@code EPIC}, {@code LEGENDARY}, {@code MYTHIC}. */
    @Nonnull
    String getRarity();

    /**
     * Legacy string effect ids, retained so existing registrations keep working. Resolved into
     * typed effects by {@code EquipmentEffectResolver}.
     */
    @Nonnull
    List<String> getEffects();

    /** Typed effects declared directly on this profile. */
    @Nonnull
    List<EquipmentEffect> getEquipmentEffects();

    // ===== PRESENTATION =====
    // Tooltips are a gameplay contract, so they are rendered from the profile rather than from a
    // parallel table. These are defaulted because not every equipment family carries every field.

    /** Flavour text. Empty when the profile declares none. */
    @Nonnull
    default String getDescription() {
        return "";
    }

    /** Alignment token: {@code light}, {@code dark}, {@code balanced} or {@code neutral}. */
    @Nonnull
    default String getAffinity() {
        return "neutral";
    }

    /**
     * The parsed affinity, tolerant of the alias spellings used by authored content.
     *
     * <p>Readers should prefer this over {@link #getAffinity()}: artifacts author {@code "darkness"}
     * where the engine derives {@code "dark"}, and each string comparison against a raw token is a
     * chance to miss one of the two.
     */
    @Nonnull
    default Affinity affinity() {
        return Affinity.fromToken(getAffinity());
    }

    /** Where the item comes from, already human-readable. */
    @Nonnull
    default String getOriginLabel() {
        return "";
    }

    /** One-line summary of what wearing this does. Empty when the profile declares none. */
    @Nonnull
    default String getPassiveSummary() {
        return "";
    }

    /** Declared drawback, or empty when the item has none. */
    @Nonnull
    default String getCurse() {
        return "";
    }

    /**
     * How strongly wearing this item pulls its owner toward Light, Dark or Balance.
     *
     * <p>Alignment weight used to live in a hardcoded table inside the alignment engine, keyed by
     * item id — a second definition of each item, maintained by hand, that silently contributed
     * nothing for any item the table forgot. Declaring it here makes the profile the only place an
     * item is defined.
     *
     * <p>Defaults to {@link AlignmentWeight#NONE}: an item that declares no weight does not move
     * alignment, which is the correct reading for genuinely neutral equipment.
     */
    @Nonnull
    default AlignmentWeight alignmentWeight() {
        return AlignmentWeight.NONE;
    }

    /** Parsed rarity tier. */
    @Nonnull
    default EquipmentRarity rarity() {
        return EquipmentRarity.fromString(getRarity());
    }
}
