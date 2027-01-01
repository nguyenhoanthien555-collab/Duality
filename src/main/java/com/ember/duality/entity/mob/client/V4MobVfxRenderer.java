package com.ember.duality.entity.mob.client;

import com.ember.duality.Duality;
import com.ember.duality.entity.mob.MobAttackTiming;
import com.ember.duality.entity.mob.V4MobVfxPacket;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * AAA batched textured VFX renderer for all 4 Duality custom mobs
 * (Elemental Wisp, Umbral Stalker, Solar Sentinel, Astral Acolyte) covering all 12 packet kinds.
 *
 * <p>Reuses the supersampled {@code blur:true} sacred textures for razor-sharp, readable ARPG
 * 0%&rarr;100% progress-filling telegraphs, obsidian/sapphire dark contrast backing, and zero lag.</p>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class V4MobVfxRenderer {

    private static final int STARFALL_LIFE = MobAttackTiming.STARFALL + 10;
    private static final float IMPACT = (float) MobAttackTiming.STARFALL / STARFALL_LIFE;
    private static final int MAX_ACTIVE = 48;
    private static final double CULL_DIST_SQR = 64.0 * 64.0;

    private static final ResourceLocation TEX_MANDALA =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_mandala.png");
    private static final ResourceLocation TEX_HALO =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_halo_seal.png");
    private static final ResourceLocation TEX_BEAM =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_beam.png");
    private static final ResourceLocation TEX_SLASH =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_slash.png");
    private static final ResourceLocation TEX_STARFLARE =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_starflare.png");

    private static final int INK_R = 20, INK_G = 16, INK_B = 38;
    private static final int WHITE_R = 255, WHITE_G = 252, WHITE_B = 244;

    private static final List<Fx> ACTIVE = new CopyOnWriteArrayList<>();

    private record Fx(byte kind, double x, double y, double z,
                      double tx, double ty, double tz,
                      int argb, long startTick, int lifeTicks) {}

    private V4MobVfxRenderer() {}

    public static void enqueue(byte kind, double x, double y, double z,
                               double tx, double ty, double tz, int argb) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        // Nova and chant reserve tz for the caster id, ty < 0 cancels a warning.
        if (kind == V4MobVfxPacket.KIND_WISP_NOVA || kind == V4MobVfxPacket.KIND_ACOLYTE_SIGIL) {
            ACTIVE.removeIf(fx -> fx.kind == kind && fx.tz == tz && fx.ty == 0);
            if (ty < 0) return;
        }
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        ACTIVE.add(new Fx(kind, x, y, z, tx, ty, tz, argb, mc.level.getGameTime(), lifeTicksFor(kind, ty)));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    private static int lifeTicksFor(byte kind, double ty) {
        return switch (kind) {
            case V4MobVfxPacket.KIND_WISP_BOLT -> MobAttackTiming.BOLT_FLIGHT + 3;
            case V4MobVfxPacket.KIND_WISP_NOVA -> ty < 0.5 ? MobAttackTiming.NOVA : 14;
            case V4MobVfxPacket.KIND_STALKER_BLINK -> 14;
            case V4MobVfxPacket.KIND_STALKER_X_SLASH -> 10;
            case V4MobVfxPacket.KIND_STALKER_REND_WAVE -> MobAttackTiming.REND_FLIGHT + 3;
            case V4MobVfxPacket.KIND_SENTINEL_WARD -> 12;
            case V4MobVfxPacket.KIND_SENTINEL_SHATTER -> 18;
            case V4MobVfxPacket.KIND_SENTINEL_JOUST -> MobAttackTiming.JOUST_RELEASE;
            case V4MobVfxPacket.KIND_SENTINEL_BASH -> 12;
            case V4MobVfxPacket.KIND_ACOLYTE_SIGIL -> MobAttackTiming.CHANT;
            case V4MobVfxPacket.KIND_ACOLYTE_STARFALL -> STARFALL_LIFE;
            case V4MobVfxPacket.KIND_ACOLYTE_WARD_TETHER -> 18;
            default -> 12;
        };
    }

    private static final List<Fx> VISIBLE_SCRATCH = new ArrayList<>(32);
    private static final List<Fx> EXPIRED_SCRATCH = new ArrayList<>(16);

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }

        long now = mc.level.getGameTime();
        float partial = event.getPartialTick();
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        PoseStack pose = event.getPoseStack();
        Vector3f camRight = new Vector3f(1, 0, 0).rotate(camera.rotation());
        Vector3f camUp = new Vector3f(0, 1, 0).rotate(camera.rotation());

        VISIBLE_SCRATCH.clear();
        EXPIRED_SCRATCH.clear();
        for (Fx fx : ACTIVE) {
            float rawAge = (now - fx.startTick) + partial;
            if (now + 2 < fx.startTick || rawAge >= fx.lifeTicks) {
                EXPIRED_SCRATCH.add(fx);
                continue;
            }
            double dx = fx.x - cam.x, dy = fx.y - cam.y, dz = fx.z - cam.z;
            if (dx * dx + dy * dy + dz * dz > CULL_DIST_SQR) continue;
            VISIBLE_SCRATCH.add(fx);
        }
        if (!EXPIRED_SCRATCH.isEmpty()) ACTIVE.removeAll(EXPIRED_SCRATCH);
        if (VISIBLE_SCRATCH.isEmpty()) return;
        List<Fx> visible = VISIBLE_SCRATCH;

        pose.pushPose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_LEQUAL);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        try {
            Matrix4f mat = pose.last().pose();

            // PASS 1: Dark-ink backing for unmistakable daylight legibility
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            flushTex(tess, buf, TEX_HALO, () -> {
                for (Fx fx : visible) emitHaloDark(buf, mat, cam, fx, now, partial);
            });
            flushTex(tess, buf, TEX_MANDALA, () -> {
                for (Fx fx : visible) emitMandalaDark(buf, mat, cam, fx, now, partial);
            });
            flushTex(tess, buf, TEX_SLASH, () -> {
                for (Fx fx : visible) emitSlashDark(buf, mat, cam, fx, now, partial);
            });
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            flushColor(tess, buf, () -> {
                for (Fx fx : visible) emitSolidDark(buf, mat, cam, fx, now, partial);
            });

            // PASS 2: Luminous additive textured skills & progress-filling telegraphs
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            flushTex(tess, buf, TEX_MANDALA, () -> {
                for (Fx fx : visible) emitMandalaAdd(buf, mat, cam, fx, now, partial);
            });
            flushTex(tess, buf, TEX_HALO, () -> {
                for (Fx fx : visible) emitHaloAdd(buf, mat, cam, fx, now, partial);
            });
            flushTex(tess, buf, TEX_BEAM, () -> {
                for (Fx fx : visible) emitBeamAdd(buf, mat, cam, fx, now, partial);
            });
            flushTex(tess, buf, TEX_SLASH, () -> {
                for (Fx fx : visible) emitSlashAdd(buf, mat, cam, fx, now, partial);
            });
            flushTex(tess, buf, TEX_STARFLARE, () -> {
                for (Fx fx : visible) emitStarflareAdd(buf, mat, cam, camRight, camUp, fx, now, partial);
            });
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            flushColor(tess, buf, () -> {
                for (Fx fx : visible) emitSolidAdd(buf, mat, cam, fx, now, partial);
            });
        } finally {
            if (buf.building()) {
                tess.end();
            }
            pose.popPose();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    private static void flushTex(Tesselator tess, BufferBuilder buf, ResourceLocation tex, Runnable r) {
        RenderSystem.setShaderTexture(0, tex);
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        try {
            r.run();
        } finally {
            if (buf.building()) tess.end();
        }
    }

    private static void flushColor(Tesselator tess, BufferBuilder buf, Runnable r) {
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        try {
            r.run();
        } finally {
            if (buf.building()) tess.end();
        }
    }

    private static int rOf(int argb) { return (argb >> 16) & 0xFF; }
    private static int gOf(int argb) { return (argb >> 8) & 0xFF; }
    private static int bOf(int argb) { return argb & 0xFF; }
    private static int alpha(float a) { return Mth.clamp((int) (a * 255.0F), 0, 255); }
    private static float easeOut(float t) {
        float u = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - u * u * u;
    }

    // ---- MANDALA (Astral Acolyte chanting ground seal) ----
    private static void emitMandalaDark(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        if (fx.kind != V4MobVfxPacket.KIND_ACOLYTE_SIGIL) return;
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float env = (float) Math.sin(t * Math.PI);
        float r = (float) Math.max(1.8, fx.tx);
        emitFlatDisc(buf, mat, (float) (fx.x - cam.x), (float) (fx.y - cam.y + 0.04), (float) (fx.z - cam.z),
                r * 1.05F, age * 0.06F, INK_R, INK_G, INK_B, alpha(env * 0.40F));
    }

    private static void emitMandalaAdd(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        if (fx.kind != V4MobVfxPacket.KIND_ACOLYTE_SIGIL) return;
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float env = (float) Math.sin(t * Math.PI);
        float r = (float) Math.max(1.8, fx.tx);
        emitFlatDisc(buf, mat, (float) (fx.x - cam.x), (float) (fx.y - cam.y + 0.06), (float) (fx.z - cam.z),
                r, age * 0.06F, rOf(fx.argb), gOf(fx.argb), bOf(fx.argb), alpha(env * 0.78F));
    }

    // ---- HALO SEALS (Wisp Nova, Stalker Blink, Sentinel Ward, Acolyte Starfall) ----
    private static void emitHaloDark(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);

        switch (fx.kind) {
            case V4MobVfxPacket.KIND_WISP_NOVA -> {
                float rad = (float) Math.max(1.6, fx.tx);
                float fade = fx.ty < 0.5 ? 0.45F : (1.0F - t) * 0.40F;
                emitFlatDisc(buf, mat, ox, oy - 0.36F, oz, rad * 1.04F, age * 0.05F,
                        INK_R, INK_G, INK_B, alpha(fade));
            }
            case V4MobVfxPacket.KIND_ACOLYTE_STARFALL -> {
                float rad = (float) Math.max(1.4, fx.tx);
                float fade = t >= IMPACT ? (1.0F - (t - IMPACT) / (1.0F - IMPACT)) : 1.0F;
                emitFlatDisc(buf, mat, ox, oy + 0.03F, oz, rad * 1.06F, age * 0.05F,
                        INK_R, INK_G, INK_B, alpha(fade * 0.44F));
            }
            case V4MobVfxPacket.KIND_STALKER_BLINK -> {
                float fade = (1.0F - t) * 0.55F;
                float bdx = (float) (fx.tx - fx.x);
                float bdz = (float) (fx.tz - fx.z);
                emitOrientedDisc(buf, mat, ox, oy, oz, bdx, 0, bdz, 0.95F, age * 0.14F, INK_R, INK_G, INK_B, alpha(fade));
                emitOrientedDisc(buf, mat, (float) (fx.tx - cam.x), (float) (fx.ty - cam.y), (float) (fx.tz - cam.z),
                        bdx, 0, bdz, 1.05F, -age * 0.14F, INK_R, INK_G, INK_B, alpha(fade));
            }
            default -> {}
        }
    }

    private static void emitHaloAdd(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        int r = rOf(fx.argb), g = gOf(fx.argb), b = bOf(fx.argb);

        switch (fx.kind) {
            case V4MobVfxPacket.KIND_WISP_NOVA -> {
                float rad = (float) Math.max(1.6, fx.tx);
                if (fx.ty < 0.5) {
                    // ARPG 0%->100% expanding inner fill ring
                    emitFlatDisc(buf, mat, ox, oy - 0.34F, oz, rad, age * 0.05F, r, g, b, alpha(0.62F));
                    emitFlatDisc(buf, mat, ox, oy - 0.30F, oz, Math.max(0.2F, rad * t), -age * 0.10F,
                            t > 0.80F ? WHITE_R : r, t > 0.80F ? WHITE_G : g, t > 0.80F ? WHITE_B : b,
                            alpha(t > 0.80F ? 0.88F : 0.65F));
                } else {
                    float cr = 0.4F + rad * easeOut(t);
                    float fade = 1.0F - t * t;
                    emitFlatDisc(buf, mat, ox, oy - 0.25F, oz, cr, age * 0.08F, r, g, b, alpha(fade * 0.80F));
                }
            }
            case V4MobVfxPacket.KIND_STALKER_BLINK -> {
                float fade = 1.0F - t;
                emitOrientedDisc(buf, mat, ox, oy, oz, (float) (fx.tx - fx.x), 0, (float) (fx.tz - fx.z),
                        0.85F * (1.0F - t * 0.4F), age * 0.16F, r, g, b, alpha(fade * 0.78F));
                emitOrientedDisc(buf, mat, (float) (fx.tx - cam.x), (float) (fx.ty - cam.y), (float) (fx.tz - cam.z),
                        (float) (fx.tx - fx.x), 0, (float) (fx.tz - fx.z),
                        0.65F + easeOut(t) * 0.75F, -age * 0.16F, WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.72F));
            }
            case V4MobVfxPacket.KIND_SENTINEL_WARD -> {
                float fade = 1.0F - t * t;
                emitOrientedDisc(buf, mat, ox, oy, oz, (float) fx.tx, (float) fx.ty, (float) fx.tz,
                        0.85F + easeOut(t) * 0.75F, age * 0.10F, r, g, b, alpha(fade * 0.85F));
            }
            case V4MobVfxPacket.KIND_ACOLYTE_STARFALL -> {
                float rad = (float) Math.max(1.4, fx.tx);
                float fillT = IMPACT;
                float fade = t >= fillT ? (1.0F - (t - fillT) / (1.0F - fillT)) : 1.0F;
                emitFlatDisc(buf, mat, ox, oy + 0.06F, oz, rad, age * 0.05F, r, g, b, alpha(fade * 0.72F));
                if (t < fillT) {
                    float f = t / fillT;
                    boolean flash = f > 0.86F;
                    emitFlatDisc(buf, mat, ox, oy + 0.09F, oz, Math.max(0.2F, rad * f), -age * 0.11F,
                            flash ? WHITE_R : r, flash ? WHITE_G : g, flash ? WHITE_B : b,
                            alpha(flash ? 0.90F : 0.66F));
                }
            }
            default -> {}
        }
    }

    // ---- BEAMS (Wisp Bolt, Stalker Blink streak, Acolyte Starfall pillar & Ward tether) ----
    private static void emitBeamAdd(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float ex = (float) (fx.tx - cam.x), ey = (float) (fx.ty - cam.y), ez = (float) (fx.tz - cam.z);
        int r = rOf(fx.argb), g = gOf(fx.argb), b = bOf(fx.argb);

        switch (fx.kind) {
            case V4MobVfxPacket.KIND_WISP_BOLT -> {
                float headT = MobAttackTiming.progress(age, MobAttackTiming.BOLT_FLIGHT);
                float tailT = Mth.clamp(headT - 0.65F, 0.0F, 1.0F);
                int segs = 6;
                float fade = 1.0F - t * 0.75F;
                for (int i = 0; i < segs; i++) {
                    float u0 = Mth.lerp((float) i / segs, tailT, headT);
                    float u1 = Mth.lerp((float) (i + 1) / segs, tailT, headT);
                    float x0 = Mth.lerp(u0, ox, ex), y0 = Mth.lerp(u0, oy, ey) + 0.65F * 4.0F * u0 * (1 - u0), z0 = Mth.lerp(u0, oz, ez);
                    float x1 = Mth.lerp(u1, ox, ex), y1 = Mth.lerp(u1, oy, ey) + 0.65F * 4.0F * u1 * (1 - u1), z1 = Mth.lerp(u1, oz, ez);
                    emitSegmentBeam(buf, mat, x0, y0, z0, x1, y1, z1, 0.18F, r, g, b, alpha(fade * 0.78F));
                }
            }
            case V4MobVfxPacket.KIND_STALKER_BLINK -> {
                emitSegmentBeam(buf, mat, ox, oy, oz, ex, ey, ez, 0.28F * (1.0F - t), r, g, b, alpha((1.0F - t) * 0.72F));
            }
            case V4MobVfxPacket.KIND_ACOLYTE_WARD_TETHER -> {
                float env = (float) Math.sin(t * Math.PI);
                emitSegmentBeam(buf, mat, ox, oy, oz, ex, ey, ez, 0.26F, r, g, b, alpha(env * 0.68F));
                emitSegmentBeam(buf, mat, ox, oy, oz, ex, ey, ez, 0.10F, WHITE_R, WHITE_G, WHITE_B, alpha(env * 0.76F));
            }
            case V4MobVfxPacket.KIND_ACOLYTE_STARFALL -> {
                if (t >= IMPACT) {
                    float s = (t - IMPACT) / (1.0F - IMPACT);
                    float fade = 1.0F - s * s;
                    float hw = 0.92F * (1.0F - s * 0.45F);
                    emitVerticalCrossBeam(buf, mat, ox, oy, oz, 15.0F, hw, r, g, b, alpha(fade * 0.80F));
                    emitVerticalCrossBeam(buf, mat, ox, oy, oz, 15.0F, hw * 0.38F, WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.88F));
                } else {
                    emitVerticalCrossBeam(buf, mat, ox, oy, oz, 14.0F, 0.14F, r, g, b, alpha(0.28F + 0.24F * (t / IMPACT)));
                }
            }
            default -> {}
        }
    }

    // ---- SLASHES (Stalker X-Slash & Rend Wave, Sentinel Sunburst Bash) ----
    private static void emitSlashDark(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        if (fx.kind != V4MobVfxPacket.KIND_STALKER_REND_WAVE && fx.kind != V4MobVfxPacket.KIND_STALKER_X_SLASH) return;
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float fade = 1.0F - t * t;
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);

        if (fx.kind == V4MobVfxPacket.KIND_STALKER_REND_WAVE) {
            float mx = Mth.lerp(MobAttackTiming.progress(age, MobAttackTiming.REND_FLIGHT), ox, (float) (fx.tx - cam.x));
            float mz = Mth.lerp(MobAttackTiming.progress(age, MobAttackTiming.REND_FLIGHT), oz, (float) (fx.tz - cam.z));
            float yaw = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
            emitTexturedArc(buf, mat, mx, oy, mz, yaw, 1.75F, 1.15F, 128.0F, 0.0F, INK_R, INK_G, INK_B, alpha(fade * 0.68F));
        } else {
            float yaw = (float) Math.atan2(fx.tz, fx.tx);
            emitTexturedArc(buf, mat, ox, oy, oz, yaw, 1.45F, 0.85F, 130.0F, 0.52F, INK_R, INK_G, INK_B, alpha(fade * 0.62F));
            emitTexturedArc(buf, mat, ox, oy, oz, yaw, 1.45F, 0.85F, 130.0F, -0.52F, INK_R, INK_G, INK_B, alpha(fade * 0.62F));
        }
    }

    private static void emitSlashAdd(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float fade = 1.0F - t * t;
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        int r = rOf(fx.argb), g = gOf(fx.argb), b = bOf(fx.argb);

        switch (fx.kind) {
            case V4MobVfxPacket.KIND_STALKER_X_SLASH -> {
                float yaw = (float) Math.atan2(fx.tz, fx.tx);
                float rad = 1.25F + easeOut(t) * 0.45F;
                emitTexturedArc(buf, mat, ox, oy, oz, yaw, rad, 0.90F, 132.0F, 0.52F, r, g, b, alpha(fade * 0.86F));
                emitTexturedArc(buf, mat, ox, oy, oz, yaw, rad, 0.90F, 132.0F, -0.52F, WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.82F));
            }
            case V4MobVfxPacket.KIND_STALKER_REND_WAVE -> {
                float p = MobAttackTiming.progress(age, MobAttackTiming.REND_FLIGHT);
                float mx = Mth.lerp(p, ox, (float) (fx.tx - cam.x));
                float mz = Mth.lerp(p, oz, (float) (fx.tz - cam.z));
                float yaw = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
                emitTexturedArc(buf, mat, mx, oy + 0.04F, mz, yaw, 1.85F, 1.10F, 132.0F, 0.0F, r, g, b, alpha(fade * 0.88F));
                emitTexturedArc(buf, mat, mx, oy + 0.08F, mz, yaw, 1.90F, 0.52F, 124.0F, 0.0F, WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.78F));
            }
            case V4MobVfxPacket.KIND_SENTINEL_BASH -> {
                float yaw = (float) Math.atan2(fx.tz, fx.tx);
                float rad = 2.0F + easeOut(t) * 1.95F;
                emitTexturedArc(buf, mat, ox, oy, oz, yaw, rad, 1.35F, 132.0F, 0.08F, r, g, b, alpha(fade * 0.85F));
                emitTexturedArc(buf, mat, ox, oy + 0.05F, oz, yaw, rad + 0.1F, 0.55F, 124.0F, 0.08F, WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.82F));
            }
            default -> {}
        }
    }

    // ---- STARFLARES (Wisp orb head, Starfall impact burst, Ward tether beads, Sentinel Shatter) ----
    private static void emitStarflareAdd(BufferBuilder buf, Matrix4f mat, Vec3 cam,
                                         Vector3f right, Vector3f up, Fx fx, long now, float partial) {
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float ex = (float) (fx.tx - cam.x), ey = (float) (fx.ty - cam.y), ez = (float) (fx.tz - cam.z);
        int r = rOf(fx.argb), g = gOf(fx.argb), b = bOf(fx.argb);

        switch (fx.kind) {
            case V4MobVfxPacket.KIND_WISP_BOLT -> {
                float headT = MobAttackTiming.progress(age, MobAttackTiming.BOLT_FLIGHT);
                float hx = Mth.lerp(headT, ox, ex);
                float hy = Mth.lerp(headT, oy, ey) + 0.65F * 4.0F * headT * (1 - headT);
                float hz = Mth.lerp(headT, oz, ez);
                emitBillboard(buf, mat, hx, hy, hz, right, up, 0.42F * (1.0F - t * 0.25F), age * 0.14F,
                        WHITE_R, WHITE_G, WHITE_B, alpha((1.0F - t * 0.5F) * 0.62F));
            }
            case V4MobVfxPacket.KIND_ACOLYTE_WARD_TETHER -> {
                float env = (float) Math.sin(t * Math.PI);
                for (int k = 0; k < 2; k++) {
                    float u = (t + k * 0.5F) % 1.0F;
                    emitBillboard(buf, mat, Mth.lerp(u, ox, ex), Mth.lerp(u, oy, ey), Mth.lerp(u, oz, ez),
                            right, up, 0.45F, u * 5.0F, WHITE_R, WHITE_G, WHITE_B, alpha(env * 0.85F));
                }
            }
            case V4MobVfxPacket.KIND_ACOLYTE_STARFALL -> {
                if (t >= IMPACT) {
                    float s = (t - IMPACT) / (1.0F - IMPACT);
                    emitBillboard(buf, mat, ox, oy + 0.45F, oz, right, up, 1.9F * (1.0F - s * 0.4F),
                            0.0F, WHITE_R, WHITE_G, WHITE_B, alpha((1.0F - s) * 0.88F));
                }
            }
            case V4MobVfxPacket.KIND_SENTINEL_SHATTER -> {
                float fade = 1.0F - t * t;
                emitBillboard(buf, mat, ox, oy, oz, right, up, 2.0F * (0.4F + t * 0.7F),
                        age * 0.10F, r, g, b, alpha(fade * 0.85F));
            }
            case V4MobVfxPacket.KIND_SENTINEL_BASH -> {
                float fade = 1.0F - t;
                emitBillboard(buf, mat, ox + (float) fx.tx * 1.4F, oy, oz + (float) fx.tz * 1.4F,
                        right, up, 1.4F * (0.5F + t * 0.6F), 0.0F, WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.80F));
            }
            default -> {}
        }
    }

    // ---- SOLID ARPG PROGRESS-FILLING JOUST LANE (Solar Sentinel) ----
    private static void emitSolidDark(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        if (fx.kind != V4MobVfxPacket.KIND_SENTINEL_JOUST) return;
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float fade = 1.0F - t * 0.6F;
        emitLaneStrip(buf, mat,
                (float) (fx.x - cam.x), (float) (fx.y - cam.y + 0.05), (float) (fx.z - cam.z),
                (float) (fx.tx - cam.x), (float) (fx.tz - cam.z),
                0.98F, INK_R, INK_G, INK_B, alpha(fade * 0.42F));
    }

    private static void emitSolidAdd(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        if (fx.kind != V4MobVfxPacket.KIND_SENTINEL_JOUST) return;
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        int r = rOf(fx.argb), g = gOf(fx.argb), b = bOf(fx.argb);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y + 0.08), oz = (float) (fx.z - cam.z);
        float ex = (float) (fx.tx - cam.x), ez = (float) (fx.tz - cam.z);
        // Full outer lane outline + 0%->100% expanding inner fill bar!
        boolean flash = t > 0.78F;
        float fade = 1.0F - Math.max(0.0F, (t - 0.85F) / 0.15F);
        emitLaneStrip(buf, mat, ox, oy, oz, ex, ez, 0.90F, r, g, b, alpha(fade * 0.24F));
        float fill = Math.min(1.0F, t / 0.84F);
        emitLaneStrip(buf, mat, ox, oy + 0.02F, oz,
                Mth.lerp(fill, ox, ex), Mth.lerp(fill, oz, ez),
                0.76F, flash ? WHITE_R : r, flash ? WHITE_G : g, flash ? WHITE_B : b,
                alpha(fade * (flash ? 0.82F : 0.56F)));
    }

    // ---- Low-level primitives ----
    private static void emitFlatDisc(BufferBuilder buf, Matrix4f mat, float cx, float y, float cz,
                                     float r, float rot, int cr, int cg, int cb, int ca) {
        if (ca <= 1) return;
        float c = Mth.cos(rot) * r, s = Mth.sin(rot) * r;
        buf.vertex(mat, cx - c - s, y, cz - s + c).uv(0, 0).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, cx + c - s, y, cz + s + c).uv(1, 0).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, cx + c + s, y, cz + s - c).uv(1, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, cx - c + s, y, cz - s - c).uv(0, 1).color(cr, cg, cb, ca).endVertex();
    }

    private static void emitOrientedDisc(BufferBuilder buf, Matrix4f mat, float cx, float cy, float cz,
                                         float nx, float ny, float nz, float r, float rot,
                                         int cr, int cg, int cb, int ca) {
        if (ca <= 1) return;
        float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        float fx = len > 1e-4F ? nx / len : 0.0F, fy = len > 1e-4F ? ny / len : 0.0F, fz = len > 1e-4F ? nz / len : 1.0F;
        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F, uy = 0.0F, uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLen; uy /= uLen; uz /= uLen;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;
        float crR = Mth.cos(rot) * r, srR = Mth.sin(rot) * r;
        float rx = ux * crR + vx * srR, ry = uy * crR + vy * srR, rz = uz * crR + vz * srR;
        float tx = -ux * srR + vx * crR, ty = -uy * srR + vy * crR, tz = -uz * srR + vz * crR;
        buf.vertex(mat, cx - rx - tx, cy - ry - ty, cz - rz - tz).uv(0, 0).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, cx + rx - tx, cy + ry - ty, cz + rz - tz).uv(1, 0).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, cx + rx + tx, cy + ry + ty, cz + rz + tz).uv(1, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, cx - rx + tx, cy - ry + ty, cz - rz + tz).uv(0, 1).color(cr, cg, cb, ca).endVertex();
    }

    private static void emitBillboard(BufferBuilder buf, Matrix4f mat, float cx, float cy, float cz,
                                      Vector3f right, Vector3f up, float halfSize, float roll,
                                      int cr, int cg, int cb, int ca) {
        if (ca <= 1) return;
        float c = Mth.cos(roll) * halfSize, s = Mth.sin(roll) * halfSize;
        float rx = right.x * c + up.x * s, ry = right.y * c + up.y * s, rz = right.z * c + up.z * s;
        float ux = -right.x * s + up.x * c, uy = -right.y * s + up.y * c, uz = -right.z * s + up.z * c;
        buf.vertex(mat, cx - rx - ux, cy - ry - uy, cz - rz - uz).uv(0, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, cx + rx - ux, cy + ry - uy, cz + rz - uz).uv(1, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, cx + rx + ux, cy + ry + uy, cz + rz + uz).uv(1, 0).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, cx - rx + ux, cy - ry + uy, cz - rz + uz).uv(0, 0).color(cr, cg, cb, ca).endVertex();
    }

    private static void emitVerticalCrossBeam(BufferBuilder buf, Matrix4f mat, float cx, float yBot, float cz,
                                              float height, float halfW, int cr, int cg, int cb, int ca) {
        if (ca <= 1) return;
        float yTop = yBot + height;
        int topA = Math.max(0, ca / 5);
        buf.vertex(mat, cx - halfW, yBot, cz).uv(0, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, cx + halfW, yBot, cz).uv(1, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, cx + halfW, yTop, cz).uv(1, 0).color(cr, cg, cb, topA).endVertex();
        buf.vertex(mat, cx - halfW, yTop, cz).uv(0, 0).color(cr, cg, cb, topA).endVertex();
        buf.vertex(mat, cx, yBot, cz - halfW).uv(0, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, cx, yBot, cz + halfW).uv(1, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, cx, yTop, cz + halfW).uv(1, 0).color(cr, cg, cb, topA).endVertex();
        buf.vertex(mat, cx, yTop, cz - halfW).uv(0, 0).color(cr, cg, cb, topA).endVertex();
    }

    private static void emitSegmentBeam(BufferBuilder buf, Matrix4f mat,
                                        float x0, float y0, float z0,
                                        float x1, float y1, float z1,
                                        float halfW, int cr, int cg, int cb, int ca) {
        if (ca <= 1) return;
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4F) return;
        float fx = dx / len, fy = dy / len, fz = dz / len;
        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F, uy = 0.0F, uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux = (ux / uLen) * halfW; uy = (uy / uLen) * halfW; uz = (uz / uLen) * halfW;
        float vx = (fy * uz - fz * uy), vy = (fz * ux - fx * uz), vz = (fx * uy - fy * ux);
        int endA = Math.max(0, ca / 2);
        buf.vertex(mat, x0 - ux, y0 - uy, z0 - uz).uv(0, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, x0 + ux, y0 + uy, z0 + uz).uv(1, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, x1 + ux, y1 + uy, z1 + uz).uv(1, 0).color(cr, cg, cb, endA).endVertex();
        buf.vertex(mat, x1 - ux, y1 - uy, z1 - uz).uv(0, 0).color(cr, cg, cb, endA).endVertex();
        buf.vertex(mat, x0 - vx, y0 - vy, z0 - vz).uv(0, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, x0 + vx, y0 + vy, z0 + vz).uv(1, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, x1 + vx, y1 + vy, z1 + vz).uv(1, 0).color(cr, cg, cb, endA).endVertex();
        buf.vertex(mat, x1 - vx, y1 - vy, z1 - vz).uv(0, 0).color(cr, cg, cb, endA).endVertex();
    }

    private static void emitTexturedArc(BufferBuilder buf, Matrix4f mat, float cx, float cy, float cz,
                                        float aimYaw, float radius, float width, float arcDeg,
                                        float tiltRad, int cr, int cg, int cb, int ca) {
        if (ca <= 1) return;
        int segs = 16;
        float arc = (float) Math.toRadians(arcDeg);
        float start = aimYaw - arc * 0.5F;
        for (int i = 0; i < segs; i++) {
            float u0 = (float) i / segs, u1 = (float) (i + 1) / segs;
            float a0 = start + u0 * arc, a1 = start + u1 * arc;
            float rIn = radius - width, rOut = radius;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float y0 = cy + (u0 - 0.5F) * tiltRad * radius;
            float y1 = cy + (u1 - 0.5F) * tiltRad * radius;
            buf.vertex(mat, cx + c0 * rIn, y0, cz + s0 * rIn).uv(u0, 0).color(cr, cg, cb, ca).endVertex();
            buf.vertex(mat, cx + c0 * rOut, y0, cz + s0 * rOut).uv(u0, 1).color(cr, cg, cb, ca).endVertex();
            buf.vertex(mat, cx + c1 * rOut, y1, cz + s1 * rOut).uv(u1, 1).color(cr, cg, cb, ca).endVertex();
            buf.vertex(mat, cx + c1 * rIn, y1, cz + s1 * rIn).uv(u1, 0).color(cr, cg, cb, ca).endVertex();
        }
    }

    private static void emitLaneStrip(BufferBuilder buf, Matrix4f mat, float x0, float y, float z0,
                                      float x1, float z1, float halfW, int r, int g, int b, int a) {
        if (a <= 1) return;
        float dx = x1 - x0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dz * dz);
        if (len < 1e-4F) return;
        float px = (-dz / len) * halfW, pz = (dx / len) * halfW;
        buf.vertex(mat, x0 - px, y, z0 - pz).color(r, g, b, a).endVertex();
        buf.vertex(mat, x0 + px, y, z0 + pz).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1 + px, y, z1 + pz).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1 - px, y, z1 - pz).color(r, g, b, a).endVertex();
    }
}
