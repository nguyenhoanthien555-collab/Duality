package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.trident.TridentAspectVfx;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Coded-geometry 3D additive + dark-core spectacle renderer for all 9 Sigils and 9 Rituals.
 * Hooked directly into {@code ClientElementNetworkHandler} with zero network protocol changes.
 * Designed to feel unmistakable, refined, and non-blinding (crisp geometry, restrained alpha).
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class SigilRitualVfxRenderer {

    private static final int MAX_ACTIVE = 24;

    private static final RenderStateShard.TransparencyStateShard ADDITIVE_ALPHA =
            new RenderStateShard.TransparencyStateShard(
                    "duality_sigil_ritual_add",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    });

    private static final RenderStateShard.TransparencyStateShard DARK_ALPHA =
            new RenderStateShard.TransparencyStateShard(
                    "duality_sigil_ritual_dark",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.defaultBlendFunc();
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    });

    private static final RenderType VFX_ADD = VfxState.create("duality_sigil_ritual_vfx_add", ADDITIVE_ALPHA);
    private static final RenderType VFX_DARK = VfxState.create("duality_sigil_ritual_vfx_dark", DARK_ALPHA);

    private static final class VfxState extends RenderType {
        private VfxState(String name, VertexFormat fmt, VertexFormat.Mode mode, int buf,
                         boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, fmt, mode, buf, affectsCrumbling, sortOnUpload, setup, clear);
        }

        static RenderType create(String name, RenderStateShard.TransparencyStateShard transparency) {
            return RenderType.create(
                    name,
                    DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS,
                    131_072,
                    false,
                    false,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_SHADER)
                            .setTextureState(NO_TEXTURE)
                            .setTransparencyState(transparency)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setCullState(NO_CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false));
        }
    }

    private record Effect(double x, double y, double z, String element, boolean ritual, long bornTick, int lifeTicks) {}

    private static final Deque<Effect> ACTIVE = new ArrayDeque<>(MAX_ACTIVE);

    private SigilRitualVfxRenderer() {}

    public static void onCast(double x, double y, double z, ResourceLocation elementId, ResourceLocation skillId) {
        if (skillId == null || elementId == null) return;
        String path = skillId.getPath();
        if (!path.endsWith("_sigil") && !path.endsWith("_ritual")) return;
        boolean ritual = path.endsWith("_ritual");
        enqueue(x, y, z, elementId.getPath(), ritual, ritual ? 110 : 18);
    }

    public static void onImpact(double x, double y, double z, ResourceLocation elementId, ResourceLocation skillId) {
        if (skillId == null || elementId == null) return;
        String path = skillId.getPath();
        if (!path.endsWith("_sigil") && !path.endsWith("_ritual")) return;
        boolean ritual = path.endsWith("_ritual");
        enqueue(x, y, z, elementId.getPath(), ritual, ritual ? 130 : 20);
    }

    private static void enqueue(double x, double y, double z, String element, boolean ritual, int lifeTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.pollFirst();
        }
        ACTIVE.addLast(new Effect(x, y, z, element, ritual, mc.level.getGameTime(), lifeTicks));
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
        ACTIVE.removeIf(e -> now - e.bornTick() >= e.lifeTicks());
        if (ACTIVE.isEmpty()) return;

        Matrix4f pose = event.getPoseStack().last().pose();
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // Dark-core contrast pass for Abyssal Sigil / Ritual
        boolean hasDark = ACTIVE.stream().anyMatch(e -> "darkness".equals(e.element()));
        if (hasDark) {
            VertexConsumer darkVc = buffers.getBuffer(VFX_DARK);
            for (Effect e : ACTIVE) {
                if (!"darkness".equals(e.element())) continue;
                float p = Mth.clamp(((now - e.bornTick()) + partial) / e.lifeTicks(), 0.0F, 1.0F);
                float env = envelope(p, e.ritual());
                float cx = (float) (e.x() - cam.x);
                float cy = (float) (e.y() - cam.y);
                float cz = (float) (e.z() - cam.z);
                float rad = e.ritual() ? 1.8F : 0.9F;
                emitGroundDisc(pose, darkVc, cx, cy + 0.04F, cz, rad * (e.ritual() ? 1.0F : (1.0F + p * 0.4F)),
                        0.05F, 0.01F, 0.12F, env * (e.ritual() ? 0.50F : 0.65F));
            }
            buffers.endBatch(VFX_DARK);
        }

        VertexConsumer vc = buffers.getBuffer(VFX_ADD);
        for (Effect e : ACTIVE) {
            float p = Mth.clamp(((now - e.bornTick()) + partial) / e.lifeTicks(), 0.0F, 1.0F);
            float ease = 1.0F - (1.0F - p) * (1.0F - p) * (1.0F - p);
            float env = envelope(p, e.ritual());
            float ageSec = ((now - e.bornTick()) + partial) / 20.0F;
            float cx = (float) (e.x() - cam.x);
            float cy = (float) (e.y() - cam.y);
            float cz = (float) (e.z() - cam.z);
            float[] rgb = TridentAspectVfx.rgb(colorFor(e.element()));
            float r = rgb[0], g = rgb[1], b = rgb[2];

            if (e.ritual()) {
                drawRitual(pose, vc, cx, cy, cz, e.element(), p, ease, env, ageSec, r, g, b);
            } else {
                drawSigil(pose, vc, cx, cy, cz, e.element(), p, ease, env, ageSec, r, g, b);
            }
        }
        buffers.endBatch(VFX_ADD);
    }

    private static void drawSigil(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                  String element, float p, float ease, float env, float ageSec,
                                  float r, float g, float b) {
        float rad = 0.7F + 2.5F * ease;
        // Crisp inscribed elemental crest wave on ground
        emitPolyRing(pose, vc, cx, cy + 0.12F, cz, sidesFor(element), rad, 0.16F * (1.0F - p * 0.55F),
                r, g, b, env * 0.72F, ageSec * 1.8F);
        emitPolyRing(pose, vc, cx, cy + 0.18F, cz, sidesFor(element), rad * 0.68F, 0.09F,
                1.0F, 0.98F, 0.92F, env * 0.52F, -ageSec * 2.4F);
        // Signature vertical flourish per element
        switch (element) {
            case "fire" -> emitSpikes(pose, vc, cx, cy + 0.08F, cz, 8, rad * 0.6F, 2.2F * (1.0F - p * 0.3F),
                    0.22F, 1.0F, 0.55F, 0.12F, env * 0.70F, ageSec * 1.2F);
            case "water" -> emitRing(pose, vc, cx, cy + 0.25F + ease * 1.1F, cz, rad * 0.85F, 0.12F,
                    0.45F, 0.88F, 1.0F, env * 0.65F);
            case "nature" -> emitSpikes(pose, vc, cx, cy + 0.08F, cz, 6, rad * 0.55F, 1.7F * ease,
                    0.18F, 0.55F, 0.95F, 0.42F, env * 0.62F, ageSec * 0.9F);
            case "lightning" -> emitJaggedPillar(pose, vc, cx, cy + 4.8F, cz, cx, cy + 0.1F, cz,
                    0.14F, (long) (ageSec * 15), 0.75F, 0.94F, 1.0F, env * 0.85F);
            case "ice" -> emitSpikes(pose, vc, cx, cy + 0.1F, cz, 6, rad * 0.72F, 1.9F * (1.0F - p * 0.2F),
                    0.16F, 0.80F, 0.96F, 1.0F, env * 0.72F, ageSec * 0.5F);
            case "earth" -> emitSpikes(pose, vc, cx, cy + 0.05F, cz, 5, rad * 0.65F, 1.85F * (1.0F - p * 0.25F),
                    0.30F, 0.88F, 0.68F, 0.40F, env * 0.75F, 0.0F);
            case "wind" -> {
                for (int i = 0; i < 2; i++) {
                    emitRing(pose, vc, cx, cy + 0.35F + i * 0.7F + ease * 0.8F, cz, rad * (0.8F - i * 0.2F),
                            0.10F, r, g, b, env * 0.64F);
                }
            }
            case "light" -> emitPillar(pose, vc, cx, cy + 0.05F, cz, 0.26F * (1.0F - p * 0.5F), 4.6F,
                    1.0F, 0.95F, 0.70F, env * 0.72F);
            case "darkness" -> emitRing(pose, vc, cx, cy + 0.22F, cz, Math.max(0.25F, 2.6F - 2.0F * ease),
                    0.18F, 0.68F, 0.26F, 1.0F, env * 0.78F);
            default -> {}
        }
    }

    private static void drawRitual(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                   String element, float p, float ease, float env, float ageSec,
                                   float r, float g, float b) {
        float domainR = 5.2F + 0.35F * Mth.sin(ageSec * 2.2F);
        // Grand multi-ringed sanctuary domain boundary
        emitPolyRing(pose, vc, cx, cy + 0.14F, cz, 32, domainR, 0.20F, r, g, b, env * 0.52F, ageSec * 0.35F);
        emitPolyRing(pose, vc, cx, cy + 0.22F, cz, sidesFor(element) * 2, domainR * 0.78F, 0.11F,
                1.0F, 0.98F, 0.92F, env * 0.38F, -ageSec * 0.52F);

        // Pulsing vertical sanctuary pillars around perimeter (4 cardinal beacons)
        for (int i = 0; i < 4; i++) {
            float a = ageSec * 0.45F + i * Mth.HALF_PI;
            float px = cx + Mth.cos(a) * domainR * 0.92F;
            float pz = cz + Mth.sin(a) * domainR * 0.92F;
            float h = 2.6F + 0.8F * Mth.sin(ageSec * 3.0F + i);
            emitPillar(pose, vc, px, cy + 0.10F, pz, 0.12F, h, r, g, b, env * 0.42F);
        }

        // Signature central domain monument
        switch (element) {
            case "light" -> {
                emitPillar(pose, vc, cx, cy + 0.10F, cz, 0.48F, 7.5F, 1.0F, 0.94F, 0.65F, env * 0.46F);
                emitRing(pose, vc, cx, cy + 2.8F + Mth.sin(ageSec * 2.0F) * 0.3F, cz, 2.2F, 0.14F,
                        1.0F, 0.98F, 0.78F, env * 0.48F);
            }
            case "nature" -> {
                emitSpikes(pose, vc, cx, cy + 0.10F, cz, 8, domainR * 0.55F, 2.1F + 0.5F * Mth.sin(ageSec * 2.4F),
                        0.20F, 0.48F, 0.96F, 0.44F, env * 0.45F, ageSec * 0.4F);
                emitRing(pose, vc, cx, cy + 0.65F, cz, domainR * 0.45F, 0.12F, 0.72F, 1.0F, 0.62F, env * 0.44F);
            }
            case "lightning" -> {
                float lx = cx + Mth.cos(ageSec * 3.2F) * 1.4F;
                float lz = cz + Mth.sin(ageSec * 2.7F) * 1.4F;
                emitJaggedPillar(pose, vc, lx, cy + 6.5F, lz, lx, cy + 0.1F, lz,
                        0.12F, (long) (ageSec * 12), 0.72F, 0.95F, 1.0F, env * 0.62F);
            }
            case "fire" -> emitSpikes(pose, vc, cx, cy + 0.10F, cz, 10, domainR * 0.62F,
                    2.6F + 0.7F * Mth.sin(ageSec * 4.0F), 0.28F, 1.0F, 0.46F, 0.10F, env * 0.50F, ageSec * 0.7F);
            case "wind" -> {
                for (int i = 0; i < 3; i++) {
                    float ry = cy + 0.5F + i * 1.35F + 0.25F * Mth.sin(ageSec * 3.0F + i);
                    emitRing(pose, vc, cx, ry, cz, domainR * (0.65F - i * 0.16F), 0.12F, r, g, b, env * 0.42F);
                }
            }
            case "ice" -> emitPolyRing(pose, vc, cx, cy + 0.9F, cz, 6, domainR * 0.62F, 0.16F,
                    0.82F, 0.96F, 1.0F, env * 0.50F, ageSec * 0.25F);
            case "earth" -> emitSpikes(pose, vc, cx, cy + 0.08F, cz, 6, domainR * 0.72F, 2.2F,
                    0.42F, 0.86F, 0.66F, 0.36F, env * 0.52F, 0.0F);
            case "water" -> emitRing(pose, vc, cx, cy + 0.45F + 0.35F * Mth.sin(ageSec * 2.5F), cz,
                    domainR * (0.5F + 0.4F * (ageSec % 1.0F)), 0.16F, 0.35F, 0.84F, 1.0F, env * 0.48F);
            case "darkness" -> emitRing(pose, vc, cx, cy + 1.1F, cz, domainR * 0.48F, 0.22F,
                    0.66F, 0.24F, 1.0F, env * 0.58F);
            default -> {}
        }
    }

    private static float envelope(float p, boolean ritual) {
        if (ritual) {
            if (p < 0.08F) return p / 0.08F;
            if (p > 0.82F) return (1.0F - p) / 0.18F;
            return 1.0F;
        }
        return (1.0F - p) * (1.0F - p * 0.25F);
    }

    private static int sidesFor(String element) {
        return switch (element) {
            case "earth" -> 4;
            case "nature" -> 5;
            case "ice" -> 6;
            case "fire" -> 7;
            case "darkness" -> 9;
            case "light" -> 12;
            default -> 24;
        };
    }

    private static int colorFor(String element) {
        return switch (element) {
            case "fire" -> 0xFF6A2A;
            case "water" -> 0x38B6FF;
            case "earth" -> 0xC69252;
            case "lightning" -> 0xFFE66D;
            case "ice" -> 0x9BE8FF;
            case "nature" -> 0x5AD66A;
            case "light" -> 0xFFF2A8;
            case "darkness" -> 0x9A4CE8;
            case "wind" -> 0x9AE8DE;
            default -> 0xFFFFFF;
        };
    }

    private static void emitRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                 float radius, float thickness, float r, float g, float b, float a) {
        emitPolyRing(pose, vc, cx, cy, cz, 24, radius, thickness, r, g, b, a, 0.0F);
    }

    private static void emitPolyRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                     int segs, float radius, float thickness,
                                     float r, float g, float b, float a, float rotOffset) {
        if (a <= 0.01F || radius <= 0.02F) return;
        float rIn = Math.max(0.01F, radius - thickness * 0.5F);
        float rOut = radius + thickness * 0.5F;
        for (int i = 0; i < segs; i++) {
            float a0 = rotOffset + (i / (float) segs) * Mth.TWO_PI;
            float a1 = rotOffset + ((i + 1) / (float) segs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(pose, cx + c0 * rIn, cy, cz + s0 * rIn).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx + c0 * rOut, cy, cz + s0 * rOut).color(r, g, b, a * 0.2F).endVertex();
            vc.vertex(pose, cx + c1 * rOut, cy, cz + s1 * rOut).color(r, g, b, a * 0.2F).endVertex();
            vc.vertex(pose, cx + c1 * rIn, cy, cz + s1 * rIn).color(r, g, b, a).endVertex();
        }
    }

    private static void emitGroundDisc(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                       float radius, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        int segs = 16;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            vc.vertex(pose, cx, cy, cz).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx + Mth.cos(a0) * radius, cy, cz + Mth.sin(a0) * radius).color(r, g, b, 0.0F).endVertex();
            vc.vertex(pose, cx + Mth.cos(a1) * radius, cy, cz + Mth.sin(a1) * radius).color(r, g, b, 0.0F).endVertex();
            vc.vertex(pose, cx, cy, cz).color(r, g, b, a).endVertex();
        }
    }

    private static void emitSpikes(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                   int count, float ringRadius, float height, float halfW,
                                   float r, float g, float b, float a, float rotOffset) {
        if (a <= 0.01F) return;
        for (int i = 0; i < count; i++) {
            float ang = rotOffset + (i / (float) count) * Mth.TWO_PI;
            float c = Mth.cos(ang), s = Mth.sin(ang);
            float bx = cx + c * ringRadius, bz = cz + s * ringRadius;
            float tx = -s * halfW, tz = c * halfW;
            vc.vertex(pose, bx - tx, cy, bz - tz).color(r, g, b, a).endVertex();
            vc.vertex(pose, bx + tx, cy, bz + tz).color(r, g, b, a).endVertex();
            vc.vertex(pose, bx, cy + height, bz).color(r, g, b, a * 0.06F).endVertex();
            vc.vertex(pose, bx, cy + height, bz).color(r, g, b, a * 0.06F).endVertex();
        }
    }

    private static void emitPillar(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                   float radius, float height, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        int segs = 8;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            float x0 = cx + Mth.cos(a0) * radius, z0 = cz + Mth.sin(a0) * radius;
            float x1 = cx + Mth.cos(a1) * radius, z1 = cz + Mth.sin(a1) * radius;
            vc.vertex(pose, x0, cy, z0).color(r, g, b, a).endVertex();
            vc.vertex(pose, x1, cy, z1).color(r, g, b, a).endVertex();
            vc.vertex(pose, x1, cy + height, z1).color(r, g, b, a * 0.05F).endVertex();
            vc.vertex(pose, x0, cy + height, z0).color(r, g, b, a * 0.05F).endVertex();
        }
    }

    private static void emitJaggedPillar(Matrix4f pose, VertexConsumer vc,
                                         float x0, float y0, float z0, float x1, float y1, float z1,
                                         float halfW, long seed, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        int segs = 8;
        float px = x0, py = y0, pz = z0;
        for (int i = 1; i <= segs; i++) {
            float t = i / (float) segs;
            float jit = (i == segs) ? 0.0F : 0.45F * (1.0F - Math.abs(t - 0.5F));
            long h = seed * 37L + i * 197L;
            float jx = (((h * 1103515245L + 12345L) & 0x7FF) / 1024.0F - 1.0F) * jit;
            float jz = (((h * 214013L + 2531011L) & 0x7FF) / 1024.0F - 1.0F) * jit;
            float nx = Mth.lerp(t, x0, x1) + jx;
            float ny = Mth.lerp(t, y0, y1);
            float nz = Mth.lerp(t, z0, z1) + jz;
            vc.vertex(pose, px - halfW, py, pz).color(r, g, b, a).endVertex();
            vc.vertex(pose, px + halfW, py, pz).color(r, g, b, a).endVertex();
            vc.vertex(pose, nx + halfW, ny, nz).color(r, g, b, a).endVertex();
            vc.vertex(pose, nx - halfW, ny, nz).color(r, g, b, a).endVertex();
            px = nx;
            py = ny;
            pz = nz;
        }
    }
}
