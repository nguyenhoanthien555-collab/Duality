package com.ember.duality.saber;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The Secret Saber's variant tier, carried on the stack as a single string tag — the same shape as
 * {@link com.ember.duality.item.LegendaryStage}: the green saber as found, the black saber as upgraded,
 * and an untagged stack reading as the base variant so stacks saved before the tier existed are
 * unaffected.
 *
 * <p>Two variants, one weapon. The tier changes the <em>power</em> and the blade's colour identity —
 * green energy, then black energy — and nothing else: same hilt, same moveset, same animation
 * vocabulary, same hit windows, same combat role. It is deliberately not a ladder the way the Charm
 * rungs are; there is no rung above BLACK, because the upgrade is a single deliberate act rather than
 * progression currency.
 *
 * <p>The classification mystery is the identity: no element, no alignment. The tier does not carry an
 * element id and nothing in this package ever consults
 * {@code com.ember.duality.element.ElementAPI} — the saber is pure melee, outside the nine-element
 * economy on purpose, and the tooltip says so with question marks rather than a faction word.
 */
public enum SaberTier {

    /** The base form. The blade is GREEN — saturated, unmistakable, single-hued. */
    GREEN("green"),

    /** The upgraded form. The blade is BLACK — a near-black body edged in violet energy; power, not a new element. */
    BLACK("black");

    /** The stack tag key carrying the tier id. */
    public static final String TAG = "duality:saber_tier";

    private final String id;

    SaberTier(String id) {
        this.id = id;
    }

    /** The tier's serialized id, as stored in the stack tag. */
    public String id() {
        return this.id;
    }

    /**
     * The tier a stack carries, or {@link #GREEN} for a stack with no tag — the base form is the
     * untagged default, so a stack saved before tiers existed comes back as the green saber it
     * always visually was.
     */
    public static SaberTier of(@Nullable ItemStack stack) {
        if (stack == null) {
            return GREEN;
        }
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG)) {
            return GREEN;
        }
        return fromId(tag.getString(TAG));
    }

    /**
     * Tolerant id parse — an unknown id (a corrupted or future save) reads as the base tier rather
     * than throwing out of item deserialization. The house rule for every id read inside a load
     * path, learned the hard way by the codex memory and the Arbiter gate.
     */
    public static SaberTier fromId(@Nullable String id) {
        for (SaberTier tier : values()) {
            if (tier.id.equals(id)) {
                return tier;
            }
        }
        return GREEN;
    }

    /** Writes this tier onto {@code stack}'s tag. */
    public void applyTo(ItemStack stack) {
        stack.getOrCreateTag().putString(TAG, this.id);
    }

    /**
     * The variant's damage identity: a flat multiplier on the saber's melee line.
     *
     * <p>The upgrade is power, stated once, in one place. 1.5× keeps the black saber inside the
     * weapon's own speed identity — stronger in the same way, never a different weapon.
     */
    public float damageMultiplier() {
        return this == BLACK ? 1.5f : 1.0f;
    }

    /**
     * The variant's energy colour as 0xRRGGBB, the single source both the blade tint and the slash
     * trail read — the identity must be one number per tier so the blade and the trail it sheds can
     * never disagree.
     *
     * <p>GREEN is a strongly saturated green, deliberately not cyan or turquoise. BLACK is a very
     * dark core — a black energy blade reads by its near-black body against a bright world, and the
     * trail's additive rendering lifts its edges. The violet that edges the black blade is painted on
     * the texture's rim, not carried here: this number stays the near-black body and the trail it sheds.
     */
    public int energyColor() {
        return this == BLACK ? 0x0A0A0F : 0x2FFF2F;
    }

    /**
     * The combo beam / charged-slash energy colour as 0xRRGGBB — the source the beam projectile's render
     * and the charge glow read.
     *
     * <p>Deliberately <em>not</em> {@link #energyColor()}: Z's beam is the same saturated green as its
     * blade, but ZX's beam is a glowing <b>black-purple</b>, brighter and more saturated than the violet
     * that edges the blade. The purple identity runs from the blade's rim through to the thrown energy,
     * where the additive renderer lifts it into a full glow. One number per tier so the beam and the
     * charge glow can never disagree.
     */
    public int beamColor() {
        return this == BLACK ? 0x6A0DAD : 0x2FFF2F;
    }
}
