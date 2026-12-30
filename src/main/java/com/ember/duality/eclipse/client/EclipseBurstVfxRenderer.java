package com.ember.duality.eclipse.client;

import com.ember.duality.Duality;
import com.ember.duality.eclipse.EclipseVisualState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Celestial 7-layer coded-geometry 3D world-space Eclipse Burst VFX rendered during
 * {@link RenderLevelStageEvent.Stage#AFTER_PARTICLES} so it reads brilliantly in broad daylight
 * and on Minimal particles without blinding the player.
 *
 * <ol>
 *   <li><b>Feathered Obsidian Totality Core</b>: deep midnight-indigo void disc with soft penumbra
 *       fade + dark-void fracture slash on Lunar/Equilibrium detonations.</li>
 *   <li><b>Diamond-Ring Corona &amp; Solar Prominences</b>: tight white-gold rim hugging totality,
 *       soft outer glow, radiating flame-petal flares, and dual Baily's Beads 4-point star flashes.</li>
 *   <li><b>Multi-Tier Crescent Blade-Cleaves</b>: dramatic sweeping arc with outer bloom, mid
 *       blade, and razor-sharp white-hot cutting edge (twin counter-tilted X-crescents on Full
 *       Alignment / Equilibrium Collapse).</li>
 *   <li><b>Twin 3D Astrolabe Orbital Rings</b>: counter-rotating tilted rings framing the burst.</li>
 *   <li><b>Grounded Eclipse Sigil &amp; Double Shockwave</b>: concentric expanding ground rings
 *       with rotating 8-point compass diamond ticks.</li>
 *   <li><b>Celestial Zenith/Nadir Lance</b>: vertical solar spire, lunar shadow spike, or both on
 *       Equilibrium Collapse.</li>
 *   <li><b>Radial Star Shards</b>: elongated swirling diamond sparks alternating Solar &amp; Lunar.</li>
 * </ol>
 *
 * <p>Bounded at {@link #MAX_ACTIVE}; call {@link #clear()} from {@code RendererManager.onClientLogout}.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class EclipseBurstVfxRenderer {

    public static final int MAX_ACTIVE = 16;
    private static final int BASE_LIFE_TICKS = 13;
    private static final int TOTAL_LIFE_TICKS = 17;
    private static final int DISC_SEGMENTS = 28;
    private static final int RING_SEGMENTS = 32;
    private static final int ARC_SEGMENTS = 22;

    private record BurstInstance(double x, double y, double z, float yaw, float pitch,
                                 EclipseVisualState state, int markCount, int stage,
                                 boolean fullAlign, boolean equilibrium,
                                 long bornTick, float rollSign) {}

    private static final Deque<BurstInstance> ACTIVE = new ArrayDeque<>(MAX_ACTIVE);

    private EclipseBurstVfxRenderer() {}

    public static void enqueue(double x, double y, double z, float yaw, float pitch,
                               EclipseVisualState state, int markCount, int stage,
                               boolean fullAlign, boolean equilibrium) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.pollFirst();
        }
        long now = mc.level.getGameTime();
        float rollSign = ((now + ACTIVE.size()) & 1L) == 0L ? 1.0F : -1.0F;
        ACTIVE.addLast(new BurstInstance(
                x, y, z, yaw, pitch,
                state != null ? state : EclipseVisualState.BALANCED,
                Mth.clamp(markCount, 1, 5),
                Mth.clamp(stage, 1, 3),
                fullAlign, equilibrium, now, rollSign));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (ACTIVE.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }

        long now = mc.level.getGameTime();
        ACTIVE.removeIf(b -> now - b.bornTick() >= lifeTicksOf(b));
        if (ACTIVE.isEmpty()) return;

        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        float partialTick = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4f pose = poseStack.last().pose();

        // Pass 1: Feathered midnight-obsidian eclipse shadow core & void fracture.
        VertexConsumer darkConsumer = buffers.getBuffer(EclipseBladeRenderTypes.VFX_DARK_CORE);
        for (BurstInstance b : ACTIVE) {
            float p = progressOf(b, now, partialTick);
            drawDarkCore(pose, darkConsumer, cam, b, p);
        }
        buffers.endBatch(EclipseBladeRenderTypes.VFX_DARK_CORE);

        // Pass 2: True alpha-additive corona, prominences, diamond flash, crescents, astrolabe, sigil & shards.
        VertexConsumer addConsumer = buffers.getBuffer(EclipseBladeRenderTypes.VFX_ADDITIVE);
        for (BurstInstance b : ACTIVE) {
            float p = progressOf(b, now, partialTick);
            drawBurstAdditive(pose, addConsumer, cam, b, p);
        }
        buffers.endBatch(EclipseBladeRenderTypes.VFX_ADDITIVE);
    }

    private static int lifeTicksOf(BurstInstance b) {
        return (b.fullAlign() || b.equilibrium()) ? TOTAL_LIFE_TICKS : BASE_LIFE_TICKS;
    }

    private static float progressOf(BurstInstance b, long now, float partialTick) {
        return Mth.clamp(((now - b.bornTick()) + partialTick) / lifeTicksOf(b), 0.0F, 1.0F);
    }

    private static float scaleOf(BurstInstance b) {
        float markScale = 0.70F + 0.10F * b.markCount();
        float stageScale = 1.0F + 0.11F * (b.stage() - 1);
        float climax = (b.fullAlign() || b.equilibrium()) ? 1.18F : 1.0F;
        return markScale * stageScale * climax;
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    private static float easeOutQuart(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv * inv;
    }

    private static void drawDarkCore(Matrix4f pose, VertexConsumer vc, Vec3 cam, BurstInstance b, float p) {
        float[] c = cameraOffset(b, cam, 0.78D);
        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        billboardBasis(b.x(), b.y(), b.z(), cam, right, up);

        float s = scaleOf(b);
        float ease = easeOutCubic(p);

        // Quick expansion into dramatic totality hold, then clean eclipse implosion dissolve.
        float innerR;
        if (p < 0.24F) {
            innerR = Mth.lerp(easeOutCubic(p / 0.24F), 0.10F, 0.56F) * s;
        } else if (p < 0.58F) {
            innerR = Mth.lerp((p - 0.24F) / 0.34F, 0.56F, 0.61F) * s;
        } else {
            innerR = Mth.lerp((p - 0.58F) / 0.42F, 0.61F, 0.08F) * s;
        }
        float alpha = (1.0F - p * p) * 0.94F;

        // Solid deep midnight-indigo core (not flat gray).
        emitDisc(pose, vc, c[0], c[1], c[2], right, up, innerR,
                0.035F, 0.012F, 0.085F, alpha, alpha * 0.92F);
        // Feathered outer penumbra ring dissolves softly into the additive corona.
        emitFeatheredRing(pose, vc, c[0], c[1], c[2], right, up,
                innerR, innerR + 0.26F * s * (1.0F - p * 0.35F),
                0.06F, 0.015F, 0.14F, alpha * 0.76F, 0.0F);

        // Dark void cleave silhouette slicing diagonally behind the bright crescent!
        float slashAng = (30.0F * b.rollSign()) * Mth.DEG_TO_RAD;
        float slashAlpha = (b.state() == EclipseVisualState.LUNAR || b.equilibrium() || b.fullAlign())
                ? alpha * 0.80F : alpha * 0.42F;
        emitDiamondRibbon(pose, vc, c[0], c[1], c[2], right, up, slashAng,
                2.05F * s * (0.55F + 0.55F * ease), 0.16F * s * (1.0F - p * 0.68F),
                0.04F, 0.012F, 0.10F, slashAlpha);
        if (b.fullAlign() || b.equilibrium()) {
            emitDiamondRibbon(pose, vc, c[0], c[1], c[2], right, up, slashAng + Mth.HALF_PI * 0.92F,
                    1.80F * s * (0.50F + 0.55F * ease), 0.12F * s * (1.0F - p * 0.72F),
                    0.05F, 0.015F, 0.12F, slashAlpha * 0.72F);
        }
    }

    private static void drawBurstAdditive(Matrix4f pose, VertexConsumer vc, Vec3 cam, BurstInstance b, float p) {
        float[] c = cameraOffset(b, cam, 0.81D);
        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        billboardBasis(b.x(), b.y(), b.z(), cam, right, up);

        float s = scaleOf(b);
        float ease = easeOutCubic(p);
        float fastEase = easeOutQuart(p);
        float fade = (1.0F - p) * (1.0F - p * 0.25F);
        float snapPeak = p < 0.22F ? p / 0.22F : Mth.clamp(1.0F - (p - 0.22F) / 0.42F, 0.0F, 1.0F);

        // Rich saturated palette for strong contrast even in bright midday skies.
        float pr, pg, pb; // Primary aura (gold or royal violet)
        float sr, sg, sb; // Secondary counter-tone
        float hr, hg, hb; // White-hot inner edge
        switch (b.state()) {
            case SOLAR -> {
                pr = 1.00F; pg = 0.66F; pb = 0.12F;
                sr = 1.00F; sg = 0.88F; sb = 0.40F;
                hr = 1.00F; hg = 0.98F; hb = 0.86F;
            }
            case LUNAR -> {
                pr = 0.62F; pg = 0.18F; pb = 1.00F;
                sr = 0.88F; sg = 0.48F; sb = 1.00F;
                hr = 0.96F; hg = 0.90F; hb = 1.00F;
            }
            default -> {
                // Equilibrium / Balanced: Solar amber-gold vs Royal cosmic violet!
                pr = 1.00F; pg = 0.70F; pb = 0.14F;
                sr = 0.64F; sg = 0.20F; sb = 1.00F;
                hr = 1.00F; hg = 0.97F; hb = 0.92F;
            }
        }

        // ---- Layer 2: Diamond-Ring Corona & Solar Prominence Flares ----
        float coreEdgeR = (p < 0.24F)
                ? Mth.lerp(easeOutCubic(p / 0.24F), 0.12F, 0.56F) * s
                : Mth.lerp((p - 0.24F) / 0.76F, 0.56F, 0.96F) * s;
        // Razor-sharp inner totality rim hugging the dark moon edge.
        emitFeatheredRing(pose, vc, c[0], c[1], c[2], right, up,
                coreEdgeR * 0.96F, coreEdgeR + 0.095F * s, hr, hg, hb, fade * 0.92F, 0.0F);
        // Primary saturated corona bloom hugging just outside the white rim.
        emitFeatheredRing(pose, vc, c[0], c[1], c[2], right, up,
                coreEdgeR * 0.98F, coreEdgeR + (0.34F + 0.30F * ease) * s,
                pr, pg, pb, fade * 0.70F, 0.0F);
        // Secondary cosmic outer halo ring expanding faster.
        float haloR = (0.62F + 0.98F * ease) * s;
        emitFeatheredRing(pose, vc, c[0], c[1], c[2], right, up,
                haloR - 0.06F * s, haloR + 0.16F * s * (1.0F - p * 0.55F),
                sr, sg, sb, fade * 0.44F, 0.0F);

        // Solar prominence flare petals radiating from the eclipse rim.
        int flares = (b.fullAlign() || b.equilibrium()) ? 12 : 8;
        float flareSpin = p * 0.45F * b.rollSign();
        for (int i = 0; i < flares; i++) {
            float ang = flareSpin + i * (Mth.TWO_PI / flares);
            boolean alt = (i & 1) == 1;
            float baseLen = (alt ? 0.42F : 0.68F) * s * (0.65F + 0.55F * ease);
            float baseW = (alt ? 0.075F : 0.115F) * s * (1.0F - p * 0.60F);
            emitFlarePetal(pose, vc, c[0], c[1], c[2], right, up, ang,
                    coreEdgeR * 0.95F, baseLen, baseW,
                    alt ? sr : pr, alt ? sg : pg, alt ? sb : pb, fade * (alt ? 0.58F : 0.72F));
        }

        // Baily's Beads — opposing 4-point diamond star flashes perched on the eclipse horizon rim!
        if (snapPeak > 0.01F) {
            float beadAng1 = (32.0F * b.rollSign()) * Mth.DEG_TO_RAD;
            float beadAng2 = beadAng1 + Mth.PI;
            float beadR = coreEdgeR * 1.02F;
            for (int k = 0; k < 2; k++) {
                float ba = k == 0 ? beadAng1 : beadAng2;
                float bc = Mth.cos(ba), bs = Mth.sin(ba);
                float bx = c[0] + (right.x * bc + up.x * bs) * beadR;
                float by = c[1] + (right.y * bc + up.y * bs) * beadR;
                float bz = c[2] + (right.z * bc + up.z * bs) * beadR;
                float starLen = (k == 0 ? 0.72F : 0.54F) * s * (0.55F + 0.65F * snapPeak);
                float starW = 0.048F * s * snapPeak;
                emitStarFlash(pose, vc, bx, by, bz, right, up, ba * 0.5F, starLen, starW,
                        hr, hg, hb, snapPeak * 0.90F);
                emitStarFlash(pose, vc, bx, by, bz, right, up, ba * 0.5F + Mth.PI * 0.25F,
                        starLen * 0.55F, starW * 0.85F,
                        k == 0 ? pr : sr, k == 0 ? pg : sg, k == 0 ? pb : sb, snapPeak * 0.74F);
            }
        }

        // ---- Layer 3: Multi-Tier Dramatic Crescent Blade-Cleaves ----
        float tilt = (28.0F * b.rollSign()) * Mth.DEG_TO_RAD + p * 0.62F * b.rollSign();
        float sweep = (b.fullAlign() || b.equilibrium()) ? 112.0F * Mth.DEG_TO_RAD : 92.0F * Mth.DEG_TO_RAD;
        float arcR = (0.86F + 1.18F * fastEase) * s;
        float arcW = (0.36F + 0.08F * b.stage()) * s * (1.0F - p * 0.52F);

        emitCrescentBlade(pose, vc, c[0], c[1], c[2], right, up, tilt, -sweep, sweep,
                arcR, arcW, pr, pg, pb, hr, hg, hb, fade * 0.82F);

        if (b.fullAlign() || b.equilibrium()) {
            float tilt2 = tilt + Mth.PI - p * 1.15F * b.rollSign();
            emitCrescentBlade(pose, vc, c[0], c[1], c[2], right, up, tilt2, -sweep * 0.95F, sweep * 0.95F,
                    arcR * 0.90F, arcW * 0.86F, sr, sg, sb, hr, hg, hb, fade * 0.78F);
        }

        // ---- Layer 4: Twin 3D Tilted Astrolabe Orbital Rings ----
        float ox = (float) (b.x() - cam.x);
        float oy = (float) (b.y() - cam.y);
        float oz = (float) (b.z() - cam.z);
        float orbitR = (0.98F + 0.92F * ease) * s;
        float orbitW = 0.085F * s * (1.0F - p * 0.58F);
        float spinY = p * 2.1F * b.rollSign();
        drawTiltedRing(pose, vc, ox, oy, oz, 34.0F * Mth.DEG_TO_RAD, spinY,
                orbitR, orbitW, pr, pg, pb, fade * 0.62F);
        drawTiltedRing(pose, vc, ox, oy, oz, -34.0F * Mth.DEG_TO_RAD, -spinY * 1.15F,
                orbitR * 1.08F, orbitW * 0.80F, sr, sg, sb, fade * 0.56F);

        // ---- Layer 5: Grounded Eclipse Sigil & Double Shockwave ----
        float gy = (float) (b.y() - 0.82D - cam.y);
        Vector3f worldX = new Vector3f(1.0F, 0.0F, 0.0F);
        Vector3f worldZ = new Vector3f(0.0F, 0.0F, 1.0F);
        float shockR = (0.58F + 2.55F * fastEase) * s;
        float shockW = 0.24F * s * (1.0F - p * 0.66F);
        emitFeatheredRing(pose, vc, ox, gy, oz, worldX, worldZ,
                Math.max(0.04F, shockR - shockW), shockR + shockW * 0.45F,
                pr, pg, pb, fade * 0.62F, 0.0F);
        emitFeatheredRing(pose, vc, ox, gy + 0.06F, oz, worldX, worldZ,
                Math.max(0.04F, shockR * 0.72F - shockW * 0.45F), shockR * 0.72F + shockW * 0.35F,
                sr, sg, sb, fade * 0.52F, 0.0F);
        // 8 rotating compass diamond ticks along the ground sigil!
        int ticks = 8;
        float tickRot = p * 0.85F * b.rollSign();
        for (int i = 0; i < ticks; i++) {
            float ta = tickRot + i * (Mth.TWO_PI / ticks);
            boolean alt = (i & 1) == 1;
            emitSpark(pose, vc, ox, gy + 0.04F, oz, worldX, worldZ, ta,
                    shockR * 0.66F, 0.42F * s * (1.0F - p * 0.45F), 0.055F * s * (1.0F - p * 0.55F),
                    alt ? sr : pr, alt ? sg : pg, alt ? sb : pb, fade * 0.66F);
        }

        // ---- Layer 6: Celestial Zenith / Nadir Lance ----
        float lanceH = (2.15F + 0.65F * b.stage()) * (0.45F + 0.75F * ease) * (1.0F - p * 0.35F);
        float lanceW = 0.13F * s * (1.0F - p * 0.70F);
        Vector3f worldUp = new Vector3f(0.0F, 1.0F, 0.0F);
        if (b.state() != EclipseVisualState.LUNAR) {
            emitLance(pose, vc, ox, gy + 0.25F, oz, right, worldUp, lanceH, lanceW, pr, pg, pb, fade * 0.50F);
            emitLance(pose, vc, ox, gy + 0.25F, oz, right, worldUp, lanceH * 0.90F, lanceW * 0.34F, hr, hg, hb, fade * 0.64F);
        }
        if (b.state() != EclipseVisualState.SOLAR) {
            emitLance(pose, vc, ox, oy + 0.45F, oz, right, worldUp, -lanceH * 0.62F, lanceW * 0.85F, sr, sg, sb, fade * 0.44F);
        }

        // ---- Layer 7: Radial Swirling Star Shards ----
        int sparks = 10 + b.markCount() + (b.equilibrium() ? 4 : 0);
        for (int i = 0; i < sparks; i++) {
            float ang = tilt * 0.5F + i * (Mth.TWO_PI / sparks) + p * 0.38F * ((i & 1) == 0 ? 1.0F : -1.0F);
            float speedMul = (i % 3 == 0) ? 1.25F : (i % 3 == 1) ? 0.95F : 0.78F;
            float dist0 = (0.34F + 1.68F * fastEase * speedMul) * s;
            float sparkLen = (0.42F + 0.14F * b.stage()) * (1.0F - p * 0.50F);
            boolean useAlt = (i & 1) == 0;
            emitSpark(pose, vc, c[0], c[1], c[2], right, up, ang, dist0, sparkLen,
                    0.036F * (1.0F - p * 0.52F),
                    useAlt ? sr : pr, useAlt ? sg : pg, useAlt ? sb : pb, fade * 0.88F);
        }
    }

    private static float[] cameraOffset(BurstInstance b, Vec3 cam, double pull) {
        double dx = cam.x - b.x();
        double dy = cam.y - b.y();
        double dz = cam.z - b.z();
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double shift = dist > 1.0e-4D ? Math.min(pull, dist * 0.48D) : 0.0D;
        double inv = dist > 1.0e-4D ? shift / dist : 0.0D;
        return new float[]{
                (float) (b.x() + dx * inv - cam.x),
                (float) (b.y() + dy * inv - cam.y),
                (float) (b.z() + dz * inv - cam.z)
        };
    }

    private static void billboardBasis(double x, double y, double z, Vec3 cam,
                                       Vector3f right, Vector3f up) {
        Vector3f toCam = new Vector3f((float) (cam.x - x), (float) (cam.y - y), (float) (cam.z - z));
        if (toCam.lengthSquared() < 1.0e-6F) {
            right.set(1.0F, 0.0F, 0.0F);
            up.set(0.0F, 1.0F, 0.0F);
            return;
        }
        toCam.normalize();
        Vector3f refUp = Math.abs(toCam.y) > 0.94F ? new Vector3f(1.0F, 0.0F, 0.0F) : new Vector3f(0.0F, 1.0F, 0.0F);
        right.set(refUp).cross(toCam).normalize();
        up.set(toCam).cross(right).normalize();
    }

    private static void drawTiltedRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                       float tiltX, float spinY, float radius, float thickness,
                                       float r, float g, float b, float a) {
        float cosY = Mth.cos(spinY), sinY = Mth.sin(spinY);
        float cosX = Mth.cos(tiltX), sinX = Mth.sin(tiltX);
        // Basis vectors after rotating horizontal XZ plane by tiltX then spinY.
        Vector3f u = new Vector3f(cosY, 0.0F, sinY);
        Vector3f v = new Vector3f(-sinY * cosX, sinX, cosY * cosX);
        emitFeatheredRing(pose, vc, cx, cy, cz, u, v,
                Math.max(0.04F, radius - thickness * 0.5F), radius + thickness * 0.5F,
                r, g, b, a, 0.0F);
    }

    private static void emitDisc(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                 Vector3f right, Vector3f up, float radius,
                                 float r, float g, float b, float aCenter, float aRim) {
        for (int i = 0; i < DISC_SEGMENTS; i++) {
            float a0 = i * Mth.TWO_PI / DISC_SEGMENTS;
            float a1 = (i + 1) * Mth.TWO_PI / DISC_SEGMENTS;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float x0 = right.x * c0 + up.x * s0, y0 = right.y * c0 + up.y * s0, z0 = right.z * c0 + up.z * s0;
            float x1 = right.x * c1 + up.x * s1, y1 = right.y * c1 + up.y * s1, z1 = right.z * c1 + up.z * s1;
            vc.vertex(pose, cx, cy, cz).color(r, g, b, aCenter).endVertex();
            vc.vertex(pose, cx + x0 * radius, cy + y0 * radius, cz + z0 * radius).color(r, g, b, aRim).endVertex();
            vc.vertex(pose, cx + x1 * radius, cy + y1 * radius, cz + z1 * radius).color(r, g, b, aRim).endVertex();
            vc.vertex(pose, cx, cy, cz).color(r, g, b, aCenter).endVertex();
        }
    }

    private static void emitFeatheredRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                          Vector3f right, Vector3f up, float rIn, float rOut,
                                          float r, float g, float b, float aIn, float aOut) {
        float inner = Math.max(0.02F, rIn);
        float outer = Math.max(inner + 0.01F, rOut);
        for (int i = 0; i < RING_SEGMENTS; i++) {
            float a0 = i * Mth.TWO_PI / RING_SEGMENTS;
            float a1 = (i + 1) * Mth.TWO_PI / RING_SEGMENTS;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float x0 = right.x * c0 + up.x * s0, y0 = right.y * c0 + up.y * s0, z0 = right.z * c0 + up.z * s0;
            float x1 = right.x * c1 + up.x * s1, y1 = right.y * c1 + up.y * s1, z1 = right.z * c1 + up.z * s1;
            vc.vertex(pose, cx + x0 * inner, cy + y0 * inner, cz + z0 * inner).color(r, g, b, aIn).endVertex();
            vc.vertex(pose, cx + x0 * outer, cy + y0 * outer, cz + z0 * outer).color(r, g, b, aOut).endVertex();
            vc.vertex(pose, cx + x1 * outer, cy + y1 * outer, cz + z1 * outer).color(r, g, b, aOut).endVertex();
            vc.vertex(pose, cx + x1 * inner, cy + y1 * inner, cz + z1 * inner).color(r, g, b, aIn).endVertex();
        }
    }

    private static void emitCrescentBlade(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                          Vector3f right, Vector3f up, float tilt, float startAng, float endAng,
                                          float radius, float peakWidth,
                                          float pr, float pg, float pb,
                                          float hr, float hg, float hb, float a) {
        // Outer rich bloom arc + inner white-hot cutting edge filament.
        emitArcRibbon(pose, vc, cx, cy, cz, right, up, tilt, startAng, endAng,
                radius, peakWidth, pr, pg, pb, a * 0.85F);
        emitArcRibbon(pose, vc, cx, cy, cz, right, up, tilt, startAng * 0.94F, endAng * 0.94F,
                radius + peakWidth * 0.22F, peakWidth * 0.30F, hr, hg, hb, Math.min(0.95F, a * 1.12F));
    }

    private static void emitArcRibbon(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                      Vector3f right, Vector3f up, float tilt, float startAng, float endAng,
                                      float radius, float peakWidth, float r, float g, float b, float a) {
        for (int i = 0; i < ARC_SEGMENTS; i++) {
            float t0 = i / (float) ARC_SEGMENTS;
            float t1 = (i + 1) / (float) ARC_SEGMENTS;
            float a0 = tilt + Mth.lerp(t0, startAng, endAng);
            float a1 = tilt + Mth.lerp(t1, startAng, endAng);
            float s0p = Mth.sin(t0 * Mth.PI);
            float s1p = Mth.sin(t1 * Mth.PI);
            float w0 = peakWidth * s0p * s0p * 0.85F + peakWidth * 0.15F * s0p;
            float w1 = peakWidth * s1p * s1p * 0.85F + peakWidth * 0.15F * s1p;

            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float x0 = right.x * c0 + up.x * s0, y0 = right.y * c0 + up.y * s0, z0 = right.z * c0 + up.z * s0;
            float x1 = right.x * c1 + up.x * s1, y1 = right.y * c1 + up.y * s1, z1 = right.z * c1 + up.z * s1;

            float rIn0 = Math.max(0.05F, radius - w0 * 0.55F);
            float rOut0 = radius + w0 * 0.45F;
            float rIn1 = Math.max(0.05F, radius - w1 * 0.55F);
            float rOut1 = radius + w1 * 0.45F;

            vc.vertex(pose, cx + x0 * rIn0, cy + y0 * rIn0, cz + z0 * rIn0).color(r, g, b, 0.0F).endVertex();
            vc.vertex(pose, cx + x0 * rOut0, cy + y0 * rOut0, cz + z0 * rOut0).color(r, g, b, a * s0p).endVertex();
            vc.vertex(pose, cx + x1 * rOut1, cy + y1 * rOut1, cz + z1 * rOut1).color(r, g, b, a * s1p).endVertex();
            vc.vertex(pose, cx + x1 * rIn1, cy + y1 * rIn1, cz + z1 * rIn1).color(r, g, b, 0.0F).endVertex();
        }
    }

    private static void emitDiamondRibbon(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                          Vector3f right, Vector3f up, float angle, float halfLen, float halfW,
                                          float r, float g, float b, float a) {
        float ca = Mth.cos(angle), sa = Mth.sin(angle);
        float dx = right.x * ca + up.x * sa;
        float dy = right.y * ca + up.y * sa;
        float dz = right.z * ca + up.z * sa;
        float nx = -right.x * sa + up.x * ca;
        float ny = -right.y * sa + up.y * ca;
        float nz = -right.z * sa + up.z * ca;

        vc.vertex(pose, cx - dx * halfLen, cy - dy * halfLen, cz - dz * halfLen).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, cx + nx * halfW, cy + ny * halfW, cz + nz * halfW).color(r, g, b, a).endVertex();
        vc.vertex(pose, cx + dx * halfLen, cy + dy * halfLen, cz + dz * halfLen).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, cx - nx * halfW, cy - ny * halfW, cz - nz * halfW).color(r, g, b, a).endVertex();
    }

    private static void emitFlarePetal(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                       Vector3f right, Vector3f up, float ang, float baseR,
                                       float length, float halfBaseW, float r, float g, float b, float a) {
        float ca = Mth.cos(ang), sa = Mth.sin(ang);
        float dx = right.x * ca + up.x * sa;
        float dy = right.y * ca + up.y * sa;
        float dz = right.z * ca + up.z * sa;
        float nx = -right.x * sa + up.x * ca;
        float ny = -right.y * sa + up.y * ca;
        float nz = -right.z * sa + up.z * ca;

        float bx = cx + dx * baseR, by = cy + dy * baseR, bz = cz + dz * baseR;
        float tx = cx + dx * (baseR + length), ty = cy + dy * (baseR + length), tz = cz + dz * (baseR + length);
        vc.vertex(pose, bx - nx * halfBaseW, by - ny * halfBaseW, bz - nz * halfBaseW).color(r, g, b, a).endVertex();
        vc.vertex(pose, bx + nx * halfBaseW, by + ny * halfBaseW, bz + nz * halfBaseW).color(r, g, b, a).endVertex();
        vc.vertex(pose, tx, ty, tz).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, bx - nx * halfBaseW, by - ny * halfBaseW, bz - nz * halfBaseW).color(r, g, b, a).endVertex();
    }

    private static void emitStarFlash(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                      Vector3f right, Vector3f up, float rot, float halfLen, float halfW,
                                      float r, float g, float b, float a) {
        emitDiamondRibbon(pose, vc, cx, cy, cz, right, up, rot, halfLen, halfW, r, g, b, a);
        emitDiamondRibbon(pose, vc, cx, cy, cz, right, up, rot + Mth.HALF_PI, halfLen, halfW, r, g, b, a);
    }

    private static void emitLance(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                  Vector3f side, Vector3f axis, float height, float halfBaseW,
                                  float r, float g, float b, float a) {
        float tx = cx + axis.x * height, ty = cy + axis.y * height, tz = cz + axis.z * height;
        vc.vertex(pose, cx - side.x * halfBaseW, cy - side.y * halfBaseW, cz - side.z * halfBaseW).color(r, g, b, a).endVertex();
        vc.vertex(pose, cx + side.x * halfBaseW, cy + side.y * halfBaseW, cz + side.z * halfBaseW).color(r, g, b, a).endVertex();
        vc.vertex(pose, tx, ty, tz).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, cx - side.x * halfBaseW, cy - side.y * halfBaseW, cz - side.z * halfBaseW).color(r, g, b, a).endVertex();
    }

    private static void emitSpark(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                  Vector3f right, Vector3f up, float ang, float startDist,
                                  float len, float halfW, float r, float g, float b, float a) {
        float ca = Mth.cos(ang), sa = Mth.sin(ang);
        float dx = right.x * ca + up.x * sa;
        float dy = right.y * ca + up.y * sa;
        float dz = right.z * ca + up.z * sa;
        float nx = -right.x * sa + up.x * ca;
        float ny = -right.y * sa + up.y * ca;
        float nz = -right.z * sa + up.z * ca;

        float sx = cx + dx * startDist, sy = cy + dy * startDist, sz = cz + dz * startDist;
        float mx = cx + dx * (startDist + len * 0.42F), my = cy + dy * (startDist + len * 0.42F), mz = cz + dz * (startDist + len * 0.42F);
        float ex = cx + dx * (startDist + len), ey = cy + dy * (startDist + len), ez = cz + dz * (startDist + len);

        vc.vertex(pose, sx, sy, sz).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, mx + nx * halfW, my + ny * halfW, mz + nz * halfW).color(r, g, b, a).endVertex();
        vc.vertex(pose, ex, ey, ez).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, mx - nx * halfW, my - ny * halfW, mz - nz * halfW).color(r, g, b, a).endVertex();
    }
}
