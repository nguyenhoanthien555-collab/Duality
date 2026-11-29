package com.ember.duality.client.spellcircle;

import com.ember.duality.Duality;
import com.ember.duality.element.network.S2CSpellCirclePacket;
import com.ember.duality.element.skill.circle.SpellCircleDefinition;
import com.ember.duality.element.skill.circle.SpellCircleLayer;
import com.ember.duality.element.skill.circle.SpellCirclePhase;
import com.ember.duality.element.skill.circle.SpellCirclePlane;
import com.ember.duality.element.skill.circle.SpellCircleRegistry;
import com.ember.duality.element.skill.circle.SpellCircleRung;
import com.ember.duality.element.skill.circle.SpellGlyphs;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws Duality's magic circles: five layers of procedural geometry, composed per element and per spell.
 *
 * <p>Nothing here is a texture, an item, a block, a font glyph or a cloud of vanilla particles. A circle
 * is quads generated from {@link SpellCircleGeometry} — rings, radial fringes, stroked sigils from
 * {@link SpellGlyphs}, star polygons and a core disc — laid out by the numbers in a
 * {@link SpellCircleDefinition}. One renderer therefore covers every element and every spell: the
 * definition supplies colour, stroke weight, layer radii, glyph sequence, symmetry and spin, and the
 * casting phase supplies alpha, scale and how much of the glyph ring has been written.
 *
 * <p>The layers, outward in: ARCANE CORE, SPELL SYMBOL, INNER RING with its chord lattice, GLYPH RING,
 * OUTER RING with its tick fringe. Each layer carries its own signed spin rate, so they counter-rotate
 * against one another and a circle never reads as a single rigid stamp.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class SpellCircleRenderer {

    /** One circle per caster: the server permits one active cast per entity, so a new one replaces the old. */
    private static final Map<Integer, ActiveSpellCircle> ACTIVE = new ConcurrentHashMap<>();

    /** Ticks the circle takes to fade in at the start of a charge. */
    private static final float FADE_IN_TICKS = 3.0f;
    /** Fringe depth, as a fraction of radius. Drawn inward so a circle never exceeds the area it promises. */
    private static final float TICK_DEPTH = 0.055f;
    private static final float TWO_PI = (float) (Math.PI * 2.0);
    private static final float HALF_PI = (float) (Math.PI * 0.5);
    /** Per-caster start angle stride, so two circles cast at once never spin in lockstep. */
    private static final float GOLDEN_ANGLE = 2.39996323f;
    private static final int CORE_SEGMENTS = 24;

    private SpellCircleRenderer() {}

    /**
     * Applies a phase the server reported.
     *
     * <p>A charge always starts a fresh circle. A release or cancellation updates the circle already on
     * screen, and creates one only when none exists — which is the instant-cast case, where there was no
     * channel to charge and the circle exists purely to flare at the moment the spell resolves.
     */
    public static void accept(S2CSpellCirclePacket packet) {
        if (packet == null) return;

        SpellCircleDefinition definition = SpellCircleRegistry.byId(packet.circleId());
        if (definition == null) return;

        ActiveSpellCircle circle = ACTIVE.get(packet.casterEntityId());
        if (circle == null || packet.phase() == SpellCirclePhase.CHARGING
                || circle.definition != definition) {
            circle = new ActiveSpellCircle(packet.casterEntityId(), definition, packet.plane(),
                    packet.position(), packet.yaw(), packet.pitch(), packet.radius(),
                    packet.charmRung());
            ACTIVE.put(packet.casterEntityId(), circle);
        }
        circle.enterPhase(packet.phase(), packet.startTick(), packet.endTick());
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            ACTIVE.clear();
            return;
        }

        long gameTime = level.getGameTime();
        Iterator<ActiveSpellCircle> iterator = ACTIVE.values().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().expired(gameTime)) iterator.remove();
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE.clear();
    }

    /**
     * A dimension change or respawn replaces the client player and the level under it.
     *
     * <p>Anchors are world positions in the level they were stamped in, so a charge still inside its
     * window when the player leaves that level would otherwise keep drawing at those coordinates in the
     * new one until its grace ran out. Dropping the visuals is safe because nothing here is state the
     * server needs back: the next packet re-creates whatever is still casting.
     */
    @SubscribeEvent
    public static void onPlayerCloned(ClientPlayerNetworkEvent.Clone event) {
        ACTIVE.clear();
    }

    /** Test and teardown support. */
    public static void clear() {
        ACTIVE.clear();
    }

    /**
     * Charge progress 0..1 for a caster's charging circle, or -1 when that caster has none.
     *
     * <p>Exists so other client visuals can follow the cast window the server actually stamped instead of
     * counting their own ticks. Nothing gameplay-facing reads this: it reports what is being drawn.
     */
    public static float chargeProgressFor(int casterEntityId) {
        ActiveSpellCircle circle = ACTIVE.get(casterEntityId);
        if (circle == null || circle.phase() != SpellCirclePhase.CHARGING) return -1.0f;

        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return -1.0f;
        return circle.chargeProgress(level.getGameTime(), 0.0f);
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (ACTIVE.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        long gameTime = level.getGameTime();
        float partialTick = event.getPartialTick();
        Vec3 camera = event.getCamera().getPosition();

        PoseStack stack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(SpellCircleRenderTypes.SPELL_CIRCLE);

        for (ActiveSpellCircle circle : ACTIVE.values()) {
            drawCircle(consumer, stack, circle, level, camera, gameTime, partialTick);
        }

        // A custom render type is not in the buffer source's fixed flush map, so end its batch here.
        buffers.endBatch(SpellCircleRenderTypes.SPELL_CIRCLE);
    }

    private static void drawCircle(VertexConsumer consumer, PoseStack stack, ActiveSpellCircle circle,
                                   ClientLevel level, Vec3 camera, long gameTime, float partialTick) {
        float alpha = alphaFor(circle, gameTime, partialTick);
        if (alpha <= 0.01f) return;

        float charge = circle.chargeProgress(gameTime, partialTick);
        float scale = circle.radius * scaleFor(circle, charge, gameTime, partialTick);
        if (scale <= 0.0f) return;

        Vec3 position = circle.renderPosition(level, partialTick);

        stack.pushPose();
        stack.translate(position.x - camera.x, position.y - camera.y, position.z - camera.z);
        orient(stack, circle, level, partialTick);
        stack.scale(scale, scale, scale);

        drawLayers(consumer, stack.last().pose(), circle, charge, alpha,
                (gameTime + partialTick) / 20.0f);

        stack.popPose();
    }

    /**
     * Turns the circle's local XY plane to face the way its plane means.
     *
     * <p>Ground circles lie flat, so the local plane's normal is rotated onto +Y. Upright circles face the
     * caster, so the normal is rotated onto the reverse of their look direction — a yaw of 180° minus the
     * caster's own, then a pitch, which lands the plane square to the eye that is casting through it.
     */
    private static void orient(PoseStack stack, ActiveSpellCircle circle, ClientLevel level, float partialTick) {
        if (circle.plane == SpellCirclePlane.VERTICAL_AIM) {
            stack.mulPose(Axis.YP.rotationDegrees(180.0f - circle.renderYaw(level, partialTick)));
            stack.mulPose(Axis.XP.rotationDegrees(-circle.renderPitch(level, partialTick)));
        } else {
            stack.mulPose(Axis.XP.rotationDegrees(-90.0f));
        }
    }

    /**
     * Opacity for this frame, driven entirely by the phase window the server stamped.
     *
     * <p>A charge fades in over a few ticks and then holds: the circle is a promise that stays legible
     * for as long as the channel lasts. A release decays slowly at first so the flare reads as a beat
     * rather than a blink. A cancellation just goes out.
     */
    private static float alphaFor(ActiveSpellCircle circle, long gameTime, float partialTick) {
        float progress = circle.phaseProgress(gameTime, partialTick);
        return switch (circle.phase()) {
            case CHARGING -> Math.min(1.0f, circle.phaseElapsedTicks(gameTime, partialTick) / FADE_IN_TICKS);
            case RELEASE -> Math.max(0.0f, 1.0f - progress * progress);
            case CANCELLED -> Math.max(0.0f, 1.0f - progress) * 0.85f;
        };
    }

    /**
     * Uniform scale for this frame, as a multiple of the circle's authored radius.
     *
     * <p>A charging circle draws itself slightly small and tightens to true size as it completes, so the
     * footprint only claims its full area once the cast is actually ready. A release overshoots outward;
     * a cancellation collapses inward. Both keep the reading honest: outward means it happened.
     */
    private static float scaleFor(ActiveSpellCircle circle, float charge, long gameTime, float partialTick) {
        float progress = circle.phaseProgress(gameTime, partialTick);
        return switch (circle.phase()) {
            case CHARGING -> 0.84f + 0.16f * easeOut(charge);
            case RELEASE -> 1.0f + 0.42f * easeOut(progress);
            case CANCELLED -> 1.0f - 0.3f * progress;
        };
    }

    /** Decelerating 0..1 ease. Used for every transition so nothing arrives at a linear rate. */
    private static float easeOut(float t) {
        float clamped = Math.max(0.0f, Math.min(1.0f, t));
        float inverse = 1.0f - clamped;
        return 1.0f - inverse * inverse * inverse;
    }

    /**
     * Emits every layer of one circle into the shared buffer.
     *
     * <p>Layer order is inside-out only for readability; all five land in the same additive batch, so the
     * order they are written in does not decide what reads on top. What separates them is radius, colour
     * and spin: each layer takes its own signed rate from the definition, so the fringe, the sigils, the
     * lattice and the symbol all turn against one another and the circle never looks like one stamp.
     *
     * <p>The Charm's rung enters here and nowhere else, as three scalars from {@link SpellCircleRung}:
     * line weight, fringe density and how fast those layers turn against one another. It is applied to
     * the authored values rather than baked into the definitions so one circle per spell still covers
     * every rung, and it is deliberately absent from {@code scaleFor} — the footprint is the skill's
     * area, and a Masterwork Charm inscribes it harder rather than claiming more ground.
     */
    private static void drawLayers(VertexConsumer vc, Matrix4f pose, ActiveSpellCircle circle,
                                   float charge, float alpha, float seconds) {
        SpellCircleDefinition def = circle.definition;
        SpellCirclePhase phase = circle.phase();
        int rung = circle.charmRung;
        int segments = def.arcSegments();
        float stroke = def.strokeWidth() * SpellCircleRung.strokeMultiplier(rung);
        int ticks = SpellCircleRung.tickCount(def.tickCount(), rung);
        int primary = def.primaryColor();
        int accent = def.accentColor();

        // The rung scales each layer's rate and leaves its sign alone, so a higher rung winds the same
        // counter-rotation faster instead of reversing any part of it.
        float spin = SpellCircleRung.spinMultiplier(rung);
        float base = (circle.casterEntityId * GOLDEN_ANGLE) % TWO_PI;
        float outer = base + TWO_PI * def.outerSpinHz() * spin * seconds;
        float glyph = base + TWO_PI * def.glyphSpinHz() * spin * seconds;
        float inner = base + TWO_PI * def.innerSpinHz() * spin * seconds;
        float symbol = base + TWO_PI * def.symbolSpinHz() * spin * seconds;

        outerRing(vc, pose, phase, charge, alpha, outer, segments, stroke, ticks, primary, accent);
        ringStack(vc, pose, def, reveal(def, phase, charge, SpellCircleLayer.RING_STACK, alpha),
                outer, segments, stroke, primary, accent);
        glyphRing(vc, pose, def, phase, charge, alpha, glyph, stroke, accent);
        innerRing(vc, pose, def, reveal(def, phase, charge, SpellCircleLayer.INNER_RING, alpha),
                inner, segments, stroke, primary, accent);
        spellSymbol(vc, pose, def, reveal(def, phase, charge, SpellCircleLayer.SPELL_SYMBOL, alpha),
                symbol, stroke, primary);
        arcaneCore(vc, pose, def, reveal(def, phase, charge, SpellCircleLayer.ARCANE_CORE, alpha),
                charge, seconds, inner, stroke);
    }

    /**
     * This frame's opacity for one layer, after the definition's activation schedule.
     *
     * <p>The schedule lives on {@link SpellCircleLayer} rather than here so it is the same data a test
     * can assert against without a render context. For a circle that did not opt in this returns the
     * frame alpha unchanged, which is why nothing that existed before this draws differently.
     */
    private static float reveal(SpellCircleDefinition def, SpellCirclePhase phase, float charge,
                                SpellCircleLayer layer, float alpha) {
        return alpha * layer.reveal(def, phase, charge);
    }

    /**
     * CONCENTRIC RINGS: a stack of lines laid inside the boundary, each turning against the last.
     *
     * <p>What separates a ritual-grade circle from a spell-grade one without simply making it wider.
     * Counter-rotating neighbours at accelerating rates read as machinery being wound rather than as one
     * ring drawn several times; alternating the palette keeps the stack from muddying into a filled disc.
     *
     * <p>Skipped entirely at {@code ringCount == 0}, which is every circle that predates it.
     */
    private static void ringStack(VertexConsumer vc, Matrix4f pose, SpellCircleDefinition def,
                                  float alpha, float rotation, int segments, float stroke,
                                  int primary, int accent) {
        int count = def.ringCount();
        if (count <= 0 || alpha <= 0.01f) return;

        float spacing = def.ringSpacing();
        float floor = def.innerRadius() + spacing * 0.5f;

        for (int i = 1; i <= count; i++) {
            float radius = 1.0f - spacing * i;
            // Stop before colliding with the inner ring: overlapping lines read as a smear, not depth.
            if (radius <= floor) break;

            boolean even = (i & 1) == 0;
            SpellCircleGeometry.ring(vc, pose, radius, stroke * (even ? 0.45f : 0.6f),
                    Math.max(24, segments / 2), even ? accent : primary,
                    alpha * (0.75f - 0.07f * i), rotation * (even ? -(1.0f + 0.3f * i) : (1.0f + 0.18f * i)));
        }
    }

    /**
     * OUTER RING: the boundary, a companion line, and a fringe of ticks turned inward.
     *
     * <p>While charging, the companion line is the charge readout — it writes round from the ring's own
     * start angle as the channel fills, which is why {@code arcRing} exists. A circle that has already
     * released or been cancelled has nothing left to report, so the line closes.
     *
     * <p>The fringe count arrives already scaled for the Charm's rung. The fringe is drawn inward from
     * the boundary, so a denser one reads as a more elaborate inscription without the circle ever
     * covering more ground than the spell will.
     */
    private static void outerRing(VertexConsumer vc, Matrix4f pose,
                                  SpellCirclePhase phase, float charge, float alpha, float rotation,
                                  int segments, float stroke, int ticks, int primary, int accent) {
        SpellCircleGeometry.ring(vc, pose, 1.0f, stroke, segments, primary, alpha, rotation);

        float companion = 1.0f - TICK_DEPTH * 1.7f;
        if (phase == SpellCirclePhase.CHARGING) {
            float swept = TWO_PI * Math.max(0.0f, Math.min(1.0f, charge));
            SpellCircleGeometry.arcRing(vc, pose, companion, stroke * 0.6f, segments, accent, alpha,
                    rotation, swept);
        } else {
            SpellCircleGeometry.ring(vc, pose, companion, stroke * 0.6f, segments, accent, alpha * 0.8f, -rotation);
        }

        SpellCircleGeometry.radialTicks(vc, pose, 1.0f - TICK_DEPTH, TICK_DEPTH, stroke * 0.85f,
                ticks, accent, alpha * 0.85f, rotation);
    }

    /**
     * GLYPH RING: the spell's word, written one sigil at a time as the cast charges.
     *
     * <p>Each sigil is turned so its own up axis points out of the circle, which is what keeps a ring of
     * marks reading as writing rather than as scattered debris. The sigil currently being written sits at
     * full alpha and the ones behind it settle back, so the ring shows how far the channel has come even
     * when the caster cannot see the outer readout.
     */
    private static void glyphRing(VertexConsumer vc, Matrix4f pose, SpellCircleDefinition def,
                                  SpellCirclePhase phase, float charge, float alpha,
                                  float rotation, float stroke, int accent) {
        int total = def.glyphCount();
        if (total <= 0) return;

        int revealed = def.revealedGlyphs(charge, phase);
        float step = TWO_PI / total;
        float radius = def.glyphRingRadius();

        for (int i = 0; i < revealed; i++) {
            float angle = rotation + step * i;
            boolean writing = phase == SpellCirclePhase.CHARGING && i == revealed - 1;
            SpellCircleGeometry.glyph(vc, pose, SpellGlyphs.strokes(def.glyphAt(i)),
                    (float) Math.cos(angle) * radius, (float) Math.sin(angle) * radius,
                    def.glyphScale(), angle - HALF_PI, stroke * 0.9f,
                    accent, alpha * (writing ? 1.0f : 0.8f));
        }
    }

    /** INNER RING: a tighter line, with the element's chord lattice strung across it. */
    private static void innerRing(VertexConsumer vc, Matrix4f pose, SpellCircleDefinition def,
                                  float alpha, float rotation, int segments, float stroke,
                                  int primary, int accent) {
        float radius = def.innerRadius();
        SpellCircleGeometry.ring(vc, pose, radius, stroke * 0.8f, Math.max(24, segments / 2),
                primary, alpha * 0.9f, rotation);
        if (def.chordCount() >= 3) {
            SpellCircleGeometry.chordLattice(vc, pose, radius, def.chordCount(), stroke * 0.6f,
                    accent, alpha * 0.55f, -rotation);
        }
    }

    /**
     * SPELL SYMBOL: the star figure at the middle, and the layer that carries spell identity.
     *
     * <p>Two spells of one element share a palette and a stroke weight and are still told apart here: the
     * {@code {points/skip}} pair is authored per spell, and a {@code {12/5}} figure looks nothing like the
     * {@code {12/1}} dodecagon it shares a vertex count with.
     */
    private static void spellSymbol(VertexConsumer vc, Matrix4f pose, SpellCircleDefinition def,
                                    float alpha, float rotation, float stroke, int primary) {
        if (def.symbolPoints() < 3) return;
        SpellCircleGeometry.starPolygon(vc, pose, def.symbolPoints(), def.symbolSkip(),
                def.symbolRadius(), stroke * 0.95f, primary, alpha * 0.95f, rotation);
    }

    /**
     * ARCANE CORE: a breathing disc, ringed by a thin containment line.
     *
     * <p>The disc's opacity rises with the charge rather than its radius, so a circle gathers light in the
     * middle as it fills without the core creeping outward into the symbol.
     */
    private static void arcaneCore(VertexConsumer vc, Matrix4f pose, SpellCircleDefinition def,
                                   float alpha, float charge, float seconds, float rotation, float stroke) {
        float pulse = 1.0f + 0.13f * (float) Math.sin(TWO_PI * def.corePulseHz() * seconds);
        float radius = def.coreRadius() * pulse;
        int color = def.coreColor();

        SpellCircleGeometry.disc(vc, pose, radius, CORE_SEGMENTS, color, alpha * (0.3f + 0.35f * charge));
        SpellCircleGeometry.ring(vc, pose, radius * 1.4f, stroke * 0.7f, CORE_SEGMENTS,
                color, alpha * 0.75f, rotation);
    }
}
