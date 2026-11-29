package com.ember.duality.element.skill.circle;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * Immutable visual grammar for one magic circle: what the renderer draws, not what the spell does.
 *
 * <p>Deliberately carries no gameplay values. Damage, cooldown, mana, range, radius, element
 * application and reactions all stay in {@link com.ember.duality.element.skill.ElementSkill} and the
 * existing element pipeline; this record only describes geometry, colour and motion so a circle can
 * be authored per element and per spell without a renderer class per spell.
 *
 * <p>Radii are fractions of the circle's world radius (1.0 = outer edge), angles are in degrees and
 * spin rates are revolutions per second (signed: negative spins counter-clockwise). Colours are
 * 0xRRGGBB; alpha is supplied per frame by the casting phase, not authored here.
 */
public record SpellCircleDefinition(
        @Nonnull ResourceLocation id,
        @Nonnull ResourceLocation elementId,
        int primaryColor,
        int accentColor,
        int coreColor,
        float strokeWidth,
        int arcSegments,
        float outerSpinHz,
        int tickCount,
        @Nonnull int[] glyphs,
        float glyphRingRadius,
        float glyphSpinHz,
        float glyphScale,
        float innerRadius,
        float innerSpinHz,
        int chordCount,
        int symbolPoints,
        int symbolSkip,
        float symbolRadius,
        float symbolSpinHz,
        float coreRadius,
        float corePulseHz,
        int ringCount,
        float ringSpacing,
        boolean progressiveLayers
) {
    public SpellCircleDefinition {
        Objects.requireNonNull(id, "Circle id cannot be null");
        Objects.requireNonNull(elementId, "Element id cannot be null");
        glyphs = glyphs == null ? new int[0] : glyphs.clone();
        strokeWidth = Math.max(0.002f, strokeWidth);
        arcSegments = Math.max(12, arcSegments);
        glyphRingRadius = clampFraction(glyphRingRadius, 0.78f);
        glyphScale = Math.max(0.01f, glyphScale);
        innerRadius = clampFraction(innerRadius, 0.55f);
        symbolRadius = clampFraction(symbolRadius, 0.34f);
        coreRadius = clampFraction(coreRadius, 0.16f);
        tickCount = Math.max(0, tickCount);
        chordCount = Math.max(0, chordCount);
        symbolPoints = symbolPoints < 3 ? 0 : symbolPoints;
        symbolSkip = Math.max(1, symbolSkip);
        ringCount = Math.max(0, Math.min(MAX_CONCENTRIC_RINGS, ringCount));
        ringSpacing = !Float.isFinite(ringSpacing) || ringSpacing <= 0.0f ? 0.1f : Math.min(0.4f, ringSpacing);
    }

    /**
     * Ceiling on the concentric ring stack.
     *
     * <p>The stack is drawn per frame per active circle, so this is the one place the geometry budget of
     * an authored circle is bounded. Six rings is already denser than anything legible at a distance.
     */
    public static final int MAX_CONCENTRIC_RINGS = 6;

    private static float clampFraction(float value, float fallback) {
        if (!Float.isFinite(value) || value <= 0.0f) return fallback;
        return Math.min(1.0f, value);
    }

    /** Defensive copy: records expose the array reference, and the renderer must not be able to mutate a definition. */
    @Override
    @Nonnull
    public int[] glyphs() {
        return glyphs.clone();
    }

    /**
     * Number of glyphs in the ring.
     *
     * <p>Paired with {@link #glyphAt(int)} so the renderer can walk the ring without the array copy
     * {@link #glyphs()} makes — this runs for every glyph of every active circle, every frame.
     */
    public int glyphCount() {
        return glyphs.length;
    }

    /** Sigil index at a ring position; out-of-range positions fall back to the first glyph. */
    public int glyphAt(int index) {
        if (glyphs.length == 0) return 0;
        if (index < 0 || index >= glyphs.length) return glyphs[0];
        return glyphs[index];
    }

    /** Number of glyphs revealed at the given charge progress, so a circle writes itself as it charges. */
    public int revealedGlyphs(float chargeProgress, @Nonnull SpellCirclePhase phase) {
        if (glyphs.length == 0) return 0;
        if (phase != SpellCirclePhase.CHARGING) return glyphs.length;
        float clamped = Math.max(0.0f, Math.min(1.0f, chargeProgress));
        return Math.max(1, (int) Math.ceil(clamped * glyphs.length));
    }

    public static Builder builder(@Nonnull ResourceLocation id, @Nonnull ResourceLocation elementId) {
        return new Builder(id, elementId);
    }

    /**
     * Mutable builder. Every field has a usable default so an authored circle only states what makes
     * it distinct from its element's baseline.
     */
    public static final class Builder {
        private final ResourceLocation id;
        private final ResourceLocation elementId;
        private int primaryColor = 0xFFFFFF;
        private int accentColor = 0xFFFFFF;
        private int coreColor = 0xFFFFFF;
        private float strokeWidth = 0.018f;
        private int arcSegments = 96;
        private float outerSpinHz = 0.08f;
        private int tickCount = 24;
        private int[] glyphs = new int[0];
        private float glyphRingRadius = 0.78f;
        private float glyphSpinHz = -0.12f;
        private float glyphScale = 0.11f;
        private float innerRadius = 0.55f;
        private float innerSpinHz = 0.18f;
        private int chordCount = 0;
        private int symbolPoints = 0;
        private int symbolSkip = 2;
        private float symbolRadius = 0.34f;
        private float symbolSpinHz = -0.05f;
        private float coreRadius = 0.16f;
        private float corePulseHz = 0.9f;
        private int ringCount = 0;
        private float ringSpacing = 0.1f;
        private boolean progressiveLayers = false;

        private Builder(@Nonnull ResourceLocation id, @Nonnull ResourceLocation elementId) {
            this.id = Objects.requireNonNull(id);
            this.elementId = Objects.requireNonNull(elementId);
        }

        public Builder colors(int primary, int accent, int core) {
            this.primaryColor = primary;
            this.accentColor = accent;
            this.coreColor = core;
            return this;
        }

        public Builder stroke(float width) { this.strokeWidth = width; return this; }
        public Builder arcSegments(int segments) { this.arcSegments = segments; return this; }
        public Builder outerRing(float spinHz, int ticks) { this.outerSpinHz = spinHz; this.tickCount = ticks; return this; }
        public Builder glyphRing(float radius, float spinHz, float scale, int... glyphIndices) {
            this.glyphRingRadius = radius;
            this.glyphSpinHz = spinHz;
            this.glyphScale = scale;
            this.glyphs = glyphIndices == null ? new int[0] : glyphIndices.clone();
            return this;
        }
        public Builder innerRing(float radius, float spinHz, int chords) {
            this.innerRadius = radius;
            this.innerSpinHz = spinHz;
            this.chordCount = chords;
            return this;
        }
        public Builder symbol(int points, int skip, float radius, float spinHz) {
            this.symbolPoints = points;
            this.symbolSkip = skip;
            this.symbolRadius = radius;
            this.symbolSpinHz = spinHz;
            return this;
        }
        public Builder core(float radius, float pulseHz) { this.coreRadius = radius; this.corePulseHz = pulseHz; return this; }

        /**
         * A stack of concentric rings inside the outer ring, each spinning against the last.
         *
         * <p>The cheap half of "more impressive without simply being bigger": depth in the same
         * footprint. Zero rings — every circle authored before this — draws the single outer ring it
         * always did.
         */
        public Builder ringStack(int count, float spacing) {
            this.ringCount = count;
            this.ringSpacing = spacing;
            return this;
        }

        /** Opts this circle into layer-by-layer activation across the channel. See {@link SpellCircleLayer}. */
        public Builder progressiveLayers(boolean progressive) {
            this.progressiveLayers = progressive;
            return this;
        }

        public SpellCircleDefinition build() {
            return new SpellCircleDefinition(id, elementId, primaryColor, accentColor, coreColor,
                    strokeWidth, arcSegments, outerSpinHz, tickCount, glyphs, glyphRingRadius,
                    glyphSpinHz, glyphScale, innerRadius, innerSpinHz, chordCount, symbolPoints,
                    symbolSkip, symbolRadius, symbolSpinHz, coreRadius, corePulseHz,
                    ringCount, ringSpacing, progressiveLayers);
        }

        /** Copies this builder so an element baseline can be varied per spell without repeating it. */
        public Builder copyFor(@Nonnull ResourceLocation newId) {
            Builder copy = new Builder(newId, elementId);
            copy.primaryColor = primaryColor;
            copy.accentColor = accentColor;
            copy.coreColor = coreColor;
            copy.strokeWidth = strokeWidth;
            copy.arcSegments = arcSegments;
            copy.outerSpinHz = outerSpinHz;
            copy.tickCount = tickCount;
            copy.glyphs = glyphs.clone();
            copy.glyphRingRadius = glyphRingRadius;
            copy.glyphSpinHz = glyphSpinHz;
            copy.glyphScale = glyphScale;
            copy.innerRadius = innerRadius;
            copy.innerSpinHz = innerSpinHz;
            copy.chordCount = chordCount;
            copy.symbolPoints = symbolPoints;
            copy.symbolSkip = symbolSkip;
            copy.symbolRadius = symbolRadius;
            copy.symbolSpinHz = symbolSpinHz;
            copy.coreRadius = coreRadius;
            copy.corePulseHz = corePulseHz;
            copy.ringCount = ringCount;
            copy.ringSpacing = ringSpacing;
            copy.progressiveLayers = progressiveLayers;
            return copy;
        }
    }
}
