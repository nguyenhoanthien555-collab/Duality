package com.ember.duality.element.skill.circle;

import javax.annotation.Nonnull;

/**
 * The order a circle's layers come alive in while it charges.
 *
 * <p>A cast has always had four readable moments — the circle forms, the inscription is spoken into it,
 * the spell takes its final shape, and it discharges — but until now the only layer that showed them was
 * the glyph ring, because every other layer was drawn at full strength from the first frame. A circle
 * that is already complete when it appears reads as an instant cast no matter how long the channel is,
 * which is exactly the wrong signal for a long one.
 *
 * <p>This is a derivation, not a lifecycle. The phase and the charge progress are the same two values
 * {@code SpellCirclePhase} and the existing charge packet already carry; nothing new is tracked, nothing
 * new is sent, and no state machine is added. Each layer simply states the charge window it fades in
 * over, so:
 *
 * <ul>
 *   <li><b>FORMATION</b> — outer ring and the concentric stack establish the footprint.</li>
 *   <li><b>INVOCATION</b> — glyphs write themselves and the inner lattice lights.</li>
 *   <li><b>MANIFESTATION</b> — the spell symbol resolves and the core ignites into the release.</li>
 * </ul>
 *
 * <p>Bands only apply to a definition that opted in with {@code progressiveLayers}, so every circle
 * authored before this — every Basic Charm and every Sigil — draws exactly as it did.
 */
public enum SpellCircleLayer {

    /** The footprint. Present from the first frame: the player must see immediately where the cast is. */
    OUTER_RING(0.0f, 0.0f),

    /** Concentric ring stack, laid down under the outer ring as the formation settles. */
    RING_STACK(0.04f, 0.34f),

    /** Inner ring and its chord lattice: the structure the inscription is bound to. */
    INNER_RING(0.30f, 0.62f),

    /** The spell's own symbol, resolving only once the inscription is nearly complete. */
    SPELL_SYMBOL(0.56f, 0.86f),

    /** The core, igniting last so the brightest thing on the circle is the imminent release. */
    ARCANE_CORE(0.72f, 1.0f);

    private final float from;
    private final float to;

    SpellCircleLayer(float from, float to) {
        this.from = from;
        this.to = to;
    }

    /** Charge progress at which this layer begins to appear. */
    public float from() { return from; }

    /** Charge progress at which this layer is fully present. */
    public float to() { return to; }

    /**
     * How present this layer is, from 0 (not yet drawn) to 1 (fully drawn).
     *
     * <p>Always 1 outside a charge: a release or a cancellation is an instant, and a circle that faded
     * its layers back out on release would swallow the very moment it exists to sell. Also always 1 for
     * a definition that did not opt in, which is what keeps existing circles byte-for-byte unchanged.
     */
    public float reveal(@Nonnull SpellCircleDefinition definition, @Nonnull SpellCirclePhase phase,
                        float chargeProgress) {
        if (definition == null || !definition.progressiveLayers()) return 1.0f;
        if (phase != SpellCirclePhase.CHARGING) return 1.0f;
        if (to <= from) return 1.0f;

        float clamped = Math.max(0.0f, Math.min(1.0f, chargeProgress));
        if (clamped <= from) return 0.0f;
        if (clamped >= to) return 1.0f;

        float t = (clamped - from) / (to - from);
        // Eased so a layer arrives with a swell rather than a linear wipe.
        return t * t * (3.0f - 2.0f * t);
    }
}
