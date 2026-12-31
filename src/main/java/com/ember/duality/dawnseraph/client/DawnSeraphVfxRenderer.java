package com.ember.duality.dawnseraph.client;

import com.ember.duality.Duality;
import com.ember.duality.dawnseraph.SolarielVfxPacket;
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
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * AAA textured angelic VFX renderer for Dawn Seraph (Solariel).
 *
 * <p>Inspired by Elden Ring (Miquella), FFXIV (Innocence), and ULTRAKILL (Gabriel):
 * <ul>
 *   <li>High-resolution supersampled sacred geometry textures (zero raw untextured yellow blocks).</li>
 *   <li>Batched per-texture rendering passes (minimum GL state switches, silky frame times).</li>
 *   <li>Contraction &rarr; razor-sharp flash &rarr; delicate feather afterglow choreography.</li>
 *   <li>Palette: Alabaster White, Unalloyed Champagne Gold, Pale Sky-Cyan sanctuary veil,
 *       whisper-thin Sapphire-Ink/Bronze contrast backing, Sacred Amethyst shatter shards.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class DawnSeraphVfxRenderer {

    private static final int MAX_ACTIVE = 36;
    private static final int MAX_FEATHERS = 64;
    private static final double CULL_DIST_SQ = 96.0 * 96.0;

    private static final ResourceLocation TEX_MANDALA =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_mandala.png");
    private static final ResourceLocation TEX_HALO =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_halo_seal.png");
    private static final ResourceLocation TEX_BEAM =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_beam.png");
    private static final ResourceLocation TEX_SLASH =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_slash.png");
    private static final ResourceLocation TEX_FEATHER =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_feather.png");
    private static final ResourceLocation TEX_STARFLARE =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_starflare.png");

    // AAA Angelic Palette
    private static final int WHITE_R = 255, WHITE_G = 253, WHITE_B = 246;
    private static final int GOLD_R = 248, GOLD_G = 214, GOLD_B = 134;
    private static final int CYAN_R = 166, CYAN_G = 224, CYAN_B = 255;
    private static final int INK_R = 22, INK_G = 20, INK_B = 42;
    private static final int BRONZE_R = 86, BRONZE_G = 62, BRONZE_B = 28;
    private static final int AMETHYST_R = 182, AMETHYST_G = 132, AMETHYST_B = 252;

    private static final List<Fx> ACTIVE = new CopyOnWriteArrayList<>();
    private static final List<Feather> FEATHERS = new CopyOnWriteArrayList<>();
    private static final Random RNG = new Random(0x5E2A91L);

    private record Fx(byte kind, double x, double y, double z, double tx, double ty, double tz,
                      float param, long startTick, int lifeTicks) {}

    private record Feather(double x, double y, double z, double vx, double vy, double vz,
                           float roll, float rollSpeed, float size, float swayPhase,
                           boolean goldTint, long startTick, int lifeTicks) {}

    private DawnSeraphVfxRenderer() {}

    public static void enqueue(byte kind, double x, double y, double z,
                               double tx, double ty, double tz, float param) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        int life = switch (kind) {
            case SolarielVfxPacket.KIND_SWEEP -> 16;
            case SolarielVfxPacket.KIND_THRUST -> 18;
            case SolarielVfxPacket.KIND_HALO_BARRAGE -> 30;
            case SolarielVfxPacket.KIND_PYLON_BEAM -> 20;
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> 32;
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> 44;
            case SolarielVfxPacket.KIND_AEGIS_SHATTER -> 26;
            case SolarielVfxPacket.KIND_PHASE_PUSH -> 24;
            case SolarielVfxPacket.KIND_CROSS_LANCE -> 30;
            case SolarielVfxPacket.KIND_PILLAR_RING -> 34;
            case SolarielVfxPacket.KIND_AEGIS_DOME -> 24;
            case SolarielVfxPacket.KIND_SKY_MANDALA -> 36;
            default -> 18;
        };
        ACTIVE.add(new Fx(kind, x, y, z, tx, ty, tz, param, now, life));

        // Spawn delicate cascading angelic feathers matched to each skill's scale
        switch (kind) {
            case SolarielVfxPacket.KIND_SWEEP -> spawnFeathers(x, y, z, 8, 2.8, 0.08, now, 34);
            case SolarielVfxPacket.KIND_THRUST -> spawnFeathers(x, y, z, 8, 1.4, 0.09, now, 32);
            case SolarielVfxPacket.KIND_HALO_BARRAGE -> spawnFeathers(x, y + 0.6, z, 10, 2.4, 0.06, now, 38);
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> spawnFeathers(x, y + 2.4, z, 10, 2.0, 0.05, now, 42);
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> spawnFeathers(x, y + 4.0, z, 26, 7.5, 0.07, now, 58);
            case SolarielVfxPacket.KIND_AEGIS_SHATTER -> spawnFeathers(x, y, z, 16, 2.2, 0.14, now, 44);
            case SolarielVfxPacket.KIND_PHASE_PUSH -> spawnFeathers(x, y + 0.5, z, 24, 3.6, 0.13, now, 52);
            case SolarielVfxPacket.KIND_CROSS_LANCE -> spawnFeathers(x, y + 1.2, z, 12, 5.0, 0.07, now, 42);
            default -> {}
        }
    }

    private static void spawnFeathers(double cx, double cy, double cz, int count,
                                      double spread, double speed, long now, int baseLife) {
        for (int i = 0; i < count; i++) {
            while (FEATHERS.size() >= MAX_FEATHERS) {
                FEATHERS.remove(0);
            }
            double ang = RNG.nextDouble() * Math.PI * 2.0;
            double rad = Math.sqrt(RNG.nextDouble()) * spread;
            double x = cx + Math.cos(ang) * rad;
            double y = cy + (RNG.nextDouble() - 0.25) * 1.4;
            double z = cz + Math.sin(ang) * rad;
            double vx = Math.cos(ang) * speed * (0.4 + RNG.nextDouble() * 0.9);
            double vy = -0.025 + RNG.nextDouble() * 0.065;
            double vz = Math.sin(ang) * speed * (0.4 + RNG.nextDouble() * 0.9);
            float roll = (float) (RNG.nextDouble() * Math.PI * 2.0);
            float rollSpd = (float) ((RNG.nextDouble() - 0.5) * 0.14);
            float size = 0.24F + RNG.nextFloat() * 0.26F;
            float sway = (float) (RNG.nextDouble() * Math.PI * 2.0);
            boolean gold = RNG.nextFloat() < 0.42F;
            int life = baseLife + RNG.nextInt(18);
            FEATHERS.add(new Feather(x, y, z, vx, vy, vz, roll, rollSpd, size, sway, gold, now, life));
        }
    }

    public static void clear() {
        ACTIVE.clear();
        FEATHERS.clear();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (ACTIVE.isEmpty() && FEATHERS.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        float partial = event.getPartialTick();
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.getPosition();
        PoseStack pose = event.getPoseStack();

        // Camera basis vectors for razor-clean billboards & tumbled feathers
        Vector3f camRight = new Vector3f(1, 0, 0).rotate(camera.rotation());
        Vector3f camUp = new Vector3f(0, 1, 0).rotate(camera.rotation());

        List<Fx> visible = new ArrayList<>(ACTIVE.size());
        for (Fx fx : ACTIVE) {
            float age = (now - fx.startTick) + partial;
            if (age < 0.0F || age >= fx.lifeTicks) {
                ACTIVE.remove(fx);
                continue;
            }
            double dx = fx.x - cam.x, dy = fx.y - cam.y, dz = fx.z - cam.z;
            if (dx * dx + dy * dy + dz * dz > CULL_DIST_SQ) continue;
            visible.add(fx);
        }

        List<Feather> visFeathers = new ArrayList<>(FEATHERS.size());
        for (Feather f : FEATHERS) {
            float age = (now - f.startTick) + partial;
            if (age < 0.0F || age >= f.lifeTicks) {
                FEATHERS.remove(f);
                continue;
            }
            double dx = f.x - cam.x, dy = f.y - cam.y, dz = f.z - cam.z;
            if (dx * dx + dy * dy + dz * dz > CULL_DIST_SQ) continue;
            visFeathers.add(f);
        }

        if (visible.isEmpty() && visFeathers.isEmpty()) return;

        pose.pushPose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();

        RenderSystem.enableBlend();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        try {
            Matrix4f mat = pose.last().pose();

            // -----------------------------------------------------------------
            // PASS 1 (DARK INK / BRONZE BACKING — crisp legibility in daylight)
            // -----------------------------------------------------------------
            if (!visible.isEmpty()) {
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);

                flushTexBatch(tess, buf, TEX_MANDALA, () -> {
                    for (Fx fx : visible) emitMandalaDark(buf, mat, cam, fx, now, partial);
                });
                flushTexBatch(tess, buf, TEX_HALO, () -> {
                    for (Fx fx : visible) emitHaloDark(buf, mat, cam, fx, now, partial);
                });
                // Solid translucent contrast strips for Cross-Lance & Judgment zones
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                flushColorBatch(tess, buf, () -> {
                    for (Fx fx : visible) emitSolidDark(buf, mat, cam, fx, now, partial);
                });

                // -------------------------------------------------------------
                // PASS 2 (LUMINOUS ADDITIVE TEXTURED PASS — 1 batch per texture)
                // -------------------------------------------------------------
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);

                flushTexBatch(tess, buf, TEX_MANDALA, () -> {
                    for (Fx fx : visible) emitMandalaAdd(buf, mat, cam, fx, now, partial);
                });
                flushTexBatch(tess, buf, TEX_HALO, () -> {
                    for (Fx fx : visible) emitHaloAdd(buf, mat, cam, fx, now, partial);
                });
                flushTexBatch(tess, buf, TEX_BEAM, () -> {
                    for (Fx fx : visible) emitBeamAdd(buf, mat, cam, camRight, camUp, fx, now, partial);
                });
                flushTexBatch(tess, buf, TEX_SLASH, () -> {
                    for (Fx fx : visible) emitSlashAdd(buf, mat, cam, fx, now, partial);
                });
                flushTexBatch(tess, buf, TEX_STARFLARE, () -> {
                    for (Fx fx : visible) emitStarflareAdd(buf, mat, cam, camRight, camUp, fx, now, partial);
                });

                // Sculpted 3D diamond Light Spears & Amethyst/Gold Aegis shards
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                flushColorBatch(tess, buf, () -> {
                    for (Fx fx : visible) emitSolidLight(buf, mat, cam, fx, now, partial);
                });
            }

            // -----------------------------------------------------------------
            // PASS 3 (DELICATE TUMBLING ANGEL FEATHERS — normal alpha blend)
            // -----------------------------------------------------------------
            if (!visFeathers.isEmpty()) {
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                flushTexBatch(tess, buf, TEX_FEATHER, () -> {
                    for (Feather f : visFeathers) {
                        emitFeather(buf, mat, cam, camRight, camUp, f, now, partial);
                    }
                });
            }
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

    private static void flushTexBatch(Tesselator tess, BufferBuilder buf, ResourceLocation tex, Runnable emitter) {
        RenderSystem.setShaderTexture(0, tex);
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        try {
            emitter.run();
        } finally {
            if (buf.building()) {
                tess.end();
            }
        }
    }

    private static void flushColorBatch(Tesselator tess, BufferBuilder buf, Runnable emitter) {
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        try {
            emitter.run();
        } finally {
            if (buf.building()) {
                tess.end();
            }
        }
    }

    // =========================================================================
    // MANDALA PASSES (seraph_mandala.png)
    // =========================================================================
    private static void emitMandalaDark(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);

        switch (fx.kind) {
            case SolarielVfxPacket.KIND_SKY_MANDALA -> {
                float env = smoothFade(t, 0.12F, 0.25F);
                float r = Math.max(3.5F, fx.param) * (0.72F + 0.28F * Mth.clamp(t / 0.18F, 0.0F, 1.0F));
                emitFlatDisc(buf, mat, ox, oy - 0.02F, oz, r * 1.02F, age * 0.028F,
                        INK_R, INK_G, INK_B, alpha(env * 0.34F));
            }
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> {
                boolean impact = t >= 0.68F;
                float fade = impact ? 1.0F - Mth.clamp((t - 0.68F) / 0.32F, 0.0F, 1.0F) : 1.0F;
                float open = Mth.clamp(t / 0.18F, 0.0F, 1.0F);
                float r = Math.max(2.6F, fx.param) * (0.55F + 0.45F * easeOut(open));
                emitFlatDisc(buf, mat, ox, oy + 0.04F, oz, r * 1.04F, age * 0.045F,
                        INK_R, INK_G, INK_B, alpha(fade * 0.42F));
            }
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> {
                float fade = t >= 0.85F ? 1.0F - (t - 0.85F) / 0.15F : 1.0F;
                emitFlatDisc(buf, mat, ox, oy + 0.04F, oz, 18.2F, age * 0.015F,
                        INK_R, INK_G, INK_B, alpha(fade * 0.30F));
                emitFlatDisc(buf, mat, ox, oy + 0.05F, oz, 5.55F, -age * 0.028F,
                        BRONZE_R, BRONZE_G, BRONZE_B, alpha(fade * 0.34F));
            }
            case SolarielVfxPacket.KIND_PHASE_PUSH -> {
                float fade = (1.0F - t * t);
                float r = 1.6F + easeOut(t) * Math.max(6.5F, fx.param);
                emitFlatDisc(buf, mat, ox, oy - 0.35F, oz, r, age * 0.04F,
                        BRONZE_R, BRONZE_G, BRONZE_B, alpha(fade * 0.34F));
            }
            default -> {}
        }
    }

    private static void emitMandalaAdd(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);

        switch (fx.kind) {
            case SolarielVfxPacket.KIND_SKY_MANDALA -> {
                float env = smoothFade(t, 0.12F, 0.25F);
                float r = Math.max(3.5F, fx.param) * (0.72F + 0.28F * easeOut(Mth.clamp(t / 0.18F, 0.0F, 1.0F)));
                emitFlatDisc(buf, mat, ox, oy, oz, r, age * 0.028F,
                        GOLD_R, GOLD_G, GOLD_B, alpha(env * 0.58F));
                emitFlatDisc(buf, mat, ox, oy + 0.04F, oz, r * 0.68F, -age * 0.042F,
                        CYAN_R, CYAN_G, CYAN_B, alpha(env * 0.30F));
            }
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> {
                float fade = t >= 0.68F ? 1.0F - Mth.clamp((t - 0.68F) / 0.32F, 0.0F, 1.0F) : 1.0F;
                float open = easeOut(Mth.clamp(t / 0.18F, 0.0F, 1.0F));
                float r = Math.max(2.6F, fx.param) * (0.55F + 0.45F * open);
                emitFlatDisc(buf, mat, ox, oy + 0.06F, oz, r, age * 0.045F,
                        GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.68F));
                emitFlatDisc(buf, mat, ox, oy + 0.08F, oz, r * 0.72F, -age * 0.06F,
                        WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.42F));
            }
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> {
                float fade = t >= 0.85F ? 1.0F - (t - 0.85F) / 0.15F : 1.0F;
                float open = easeOut(Mth.clamp(t / 0.16F, 0.0F, 1.0F));
                // Outer crisp architectural cathedral seal
                emitFlatDisc(buf, mat, ox, oy + 0.07F, oz, 18.0F * (0.7F + 0.3F * open), age * 0.015F,
                        GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.56F));
                // Pale sky-cyan sanctuary seal marking the safe zone (5.5..9.0m)
                emitFlatDisc(buf, mat, ox, oy + 0.10F, oz, 9.2F, -age * 0.022F,
                        CYAN_R, CYAN_G, CYAN_B, alpha(fade * 0.52F));
                // ARPG 0%->100% expanding inner warning fill leading cleanly to detonation (t=0..0.85)
                if (t < 0.85F) {
                    float fill = Mth.clamp(t / 0.85F, 0.0F, 1.0F);
                    boolean flash = fill > 0.90F;
                    emitFlatDisc(buf, mat, ox, oy + 0.12F, oz, 5.45F * Math.max(0.08F, fill), age * 0.07F,
                            flash ? WHITE_R : GOLD_R, flash ? WHITE_G : GOLD_G, flash ? WHITE_B : GOLD_B,
                            alpha(flash ? 0.82F : (0.35F + 0.35F * fill)));
                }
            }
            case SolarielVfxPacket.KIND_PHASE_PUSH -> {
                float fade = 1.0F - t * t;
                float r = 1.6F + easeOut(t) * Math.max(6.5F, fx.param);
                emitFlatDisc(buf, mat, ox, oy - 0.30F, oz, r, age * 0.04F,
                        GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.62F));
                emitFlatDisc(buf, mat, ox, oy + 0.15F, oz, r * 0.72F, -age * 0.06F,
                        WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.45F));
            }
            default -> {}
        }
    }

    // =========================================================================
    // HALO SEAL PASSES (seraph_halo_seal.png)
    // =========================================================================
    private static void emitHaloDark(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float dx = (float) (fx.tx - fx.x), dy = (float) (fx.ty - fx.y), dz = (float) (fx.tz - fx.z);

        switch (fx.kind) {
            case SolarielVfxPacket.KIND_HALO_BARRAGE -> {
                float env = smoothFade(t, 0.10F, 0.22F);
                Vec3 aim = normOr(dx, dy, dz, 0, 0, 1);
                for (int i = 0; i < 5; i++) {
                    Vec3 portal = barragePortalOffset(aim, i);
                    emitOrientedDisc(buf, mat,
                            ox + (float) portal.x, oy + (float) portal.y, oz + (float) portal.z,
                            (float) aim.x, (float) aim.y, (float) aim.z,
                            0.95F, age * 0.09F + i * 0.6F,
                            INK_R, INK_G, INK_B, alpha(env * 0.42F));
                }
            }
            case SolarielVfxPacket.KIND_PILLAR_RING -> {
                float env = smoothFade(t, 0.12F, 0.22F);
                float maxR = Math.max(8.0F, fx.param);
                float radius = 2.5F + (maxR - 2.5F) * t;
                double baseAng = Math.atan2(dz, dx);
                double rot = baseAng + age * 0.045;
                for (int i = 0; i < 6; i++) {
                    double ang = rot + i * (Math.PI * 2.0 / 6.0);
                    float px = ox + (float) (Math.cos(ang) * radius);
                    float pz = oz + (float) (Math.sin(ang) * radius);
                    emitFlatDisc(buf, mat, px, oy + 0.06F, pz, 1.55F, age * 0.06F,
                            INK_R, INK_G, INK_B, alpha(env * 0.36F));
                }
            }
            default -> {}
        }
    }

    private static void emitHaloAdd(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float dx = (float) (fx.tx - fx.x), dy = (float) (fx.ty - fx.y), dz = (float) (fx.tz - fx.z);

        switch (fx.kind) {
            case SolarielVfxPacket.KIND_THRUST -> {
                Vec3 aim = normOr(dx, dy, dz, 0, 0, 1);
                float fade = 1.0F - t * t;
                if (t < 0.61F) {
                    float c = t / 0.61F;
                    float r = Mth.lerp(c, 2.2F, 0.85F);
                    emitOrientedDisc(buf, mat, ox, oy, oz, (float) aim.x, (float) aim.y, (float) aim.z,
                            r, age * 0.14F, GOLD_R, GOLD_G, GOLD_B, alpha(0.35F + 0.35F * c));
                } else {
                    float s = (t - 0.61F) / 0.39F;
                    for (int k = 0; k < 3; k++) {
                        float dist = 1.4F + k * 3.8F;
                        float rr = 0.65F + s * (1.55F + k * 0.25F);
                        emitOrientedDisc(buf, mat,
                                ox + (float) aim.x * dist, oy + (float) aim.y * dist, oz + (float) aim.z * dist,
                                (float) aim.x, (float) aim.y, (float) aim.z,
                                rr, age * 0.12F + k, GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.62F));
                    }
                }
            }
            case SolarielVfxPacket.KIND_HALO_BARRAGE -> {
                float env = smoothFade(t, 0.10F, 0.22F);
                Vec3 aim = normOr(dx, dy, dz, 0, 0, 1);
                for (int i = 0; i < 5; i++) {
                    Vec3 portal = barragePortalOffset(aim, i);
                    float launchT = 0.46F + i * 0.068F;
                    float pulse = t >= launchT ? 1.32F : (0.85F + 0.25F * Mth.clamp(t / 0.25F, 0.0F, 1.0F));
                    emitOrientedDisc(buf, mat,
                            ox + (float) portal.x, oy + (float) portal.y, oz + (float) portal.z,
                            (float) aim.x, (float) aim.y, (float) aim.z,
                            1.15F * pulse, age * 0.09F + i * 0.6F,
                            GOLD_R, GOLD_G, GOLD_B, alpha(env * 0.82F));
                }
            }
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> {
                float fade = t >= 0.68F ? 1.0F - Mth.clamp((t - 0.68F) / 0.32F, 0.0F, 1.0F) : 1.0F;
                float rMax = Math.max(2.6F, fx.param);
                // ARPG 0%->100% expanding inner fill ring matching exact impact radius & timing
                float fill = Mth.clamp(t / 0.68F, 0.0F, 1.0F);
                boolean flash = t >= 0.60F && t < 0.68F;
                float r = t < 0.68F ? Math.max(0.25F, rMax * fill) : rMax * (1.0F + (t - 0.68F) * 0.55F);
                emitFlatDisc(buf, mat, ox, oy + 0.10F, oz, r, -age * 0.10F,
                        flash ? WHITE_R : CYAN_R, flash ? WHITE_G : CYAN_G, flash ? WHITE_B : CYAN_B,
                        alpha(fade * (flash ? 0.88F : 0.72F)));
                // Sky portal ring high above
                emitFlatDisc(buf, mat, ox, oy + 20.5F, oz, 2.4F, age * 0.08F,
                        GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.60F));
            }
            case SolarielVfxPacket.KIND_PILLAR_RING -> {
                float env = smoothFade(t, 0.12F, 0.22F);
                float maxR = Math.max(8.0F, fx.param);
                float radius = 2.5F + (maxR - 2.5F) * t;
                double baseAng = Math.atan2(dz, dx);
                double rot = baseAng + age * 0.045;
                for (int i = 0; i < 6; i++) {
                    double ang = rot + i * (Math.PI * 2.0 / 6.0);
                    float px = ox + (float) (Math.cos(ang) * radius);
                    float pz = oz + (float) (Math.sin(ang) * radius);
                    emitFlatDisc(buf, mat, px, oy + 0.10F, pz, 1.50F, age * 0.08F + i,
                            GOLD_R, GOLD_G, GOLD_B, alpha(env * 0.72F));
                }
            }
            case SolarielVfxPacket.KIND_AEGIS_DOME -> {
                float env = (float) Math.sin(t * Math.PI);
                float r = Math.max(2.2F, fx.param);
                emitFlatDisc(buf, mat, ox, oy - 0.8F, oz, r * 1.15F, age * 0.06F,
                        GOLD_R, GOLD_G, GOLD_B, alpha(env * 0.52F));
                emitFlatDisc(buf, mat, ox, oy + 1.0F, oz, r * 0.92F, -age * 0.09F,
                        CYAN_R, CYAN_G, CYAN_B, alpha(env * 0.42F));
                emitOrientedDisc(buf, mat, ox, oy + 0.2F, oz, 0.707F, 0.35F, 0.61F,
                        r * 0.98F, age * 0.07F, WHITE_R, WHITE_G, WHITE_B, alpha(env * 0.36F));
                emitOrientedDisc(buf, mat, ox, oy + 0.2F, oz, -0.707F, 0.35F, 0.61F,
                        r * 0.98F, -age * 0.07F, GOLD_R, GOLD_G, GOLD_B, alpha(env * 0.36F));
            }
            case SolarielVfxPacket.KIND_SKY_MANDALA -> {
                float env = smoothFade(t, 0.12F, 0.25F);
                float r = Math.max(3.5F, fx.param) * 0.52F;
                emitFlatDisc(buf, mat, ox, oy + 0.08F, oz, r, -age * 0.08F,
                        WHITE_R, WHITE_G, WHITE_B, alpha(env * 0.48F));
            }
            default -> {}
        }
    }

    // =========================================================================
    // BEAM PASSES (seraph_beam.png — slender woven purifying light columns)
    // =========================================================================
    private static void emitBeamAdd(BufferBuilder buf, Matrix4f mat, Vec3 cam,
                                    Vector3f camRight, Vector3f camUp, Fx fx, long now, float partial) {
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float dx = (float) (fx.tx - fx.x), dy = (float) (fx.ty - fx.y), dz = (float) (fx.tz - fx.z);

        switch (fx.kind) {
            case SolarielVfxPacket.KIND_THRUST -> {
                if (t < 0.61F) {
                    // Whisper-thin sightline anticipation thread
                    float c = t / 0.61F;
                    emitSegmentBeam(buf, mat, ox, oy, oz, ox + dx, oy + dy, oz + dz, 0.14F,
                            GOLD_R, GOLD_G, GOLD_B, alpha(0.28F + 0.30F * c));
                } else {
                    float s = (t - 0.61F) / 0.39F;
                    float fade = 1.0F - s * s;
                    float w = 0.85F * (1.0F - s * 0.45F);
                    emitSegmentBeam(buf, mat, ox, oy, oz, ox + dx, oy + dy, oz + dz, w,
                            GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.72F));
                    emitSegmentBeam(buf, mat, ox, oy, oz, ox + dx, oy + dy, oz + dz, w * 0.38F,
                            WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.85F));
                }
            }
            case SolarielVfxPacket.KIND_HALO_BARRAGE -> {
                Vec3 aim = normOr(dx, dy, dz, 0, 0, 1);
                double baseYaw = Math.atan2(aim.z, aim.x);
                double pitchY = aim.y;
                double horizScale = Math.sqrt(Math.max(0.05, 1.0 - pitchY * pitchY));
                double[] spreadDeg = {-32.0, -16.0, 0.0, 16.0, 32.0};
                for (int i = 0; i < 5; i++) {
                    Vec3 portal = barragePortalOffset(aim, i);
                    double yaw = baseYaw + Math.toRadians(spreadDeg[i]);
                    float rx = (float) (Math.cos(yaw) * horizScale);
                    float ry = (float) pitchY;
                    float rz = (float) (Math.sin(yaw) * horizScale);
                    float sx = ox + (float) portal.x, sy = oy + (float) portal.y, sz = oz + (float) portal.z;
                    float launchT = 0.46F + i * 0.068F;
                    if (t < launchT) {
                        // Hairline aiming sight-thread while spear materializes
                        emitSegmentBeam(buf, mat, sx, sy, sz, sx + rx * 20.0F, sy + ry * 20.0F, sz + rz * 20.0F,
                                0.075F, GOLD_R, GOLD_G, GOLD_B, alpha(0.28F));
                    } else {
                        float lf = Mth.clamp((t - launchT) / 0.28F, 0.0F, 1.0F);
                        float fade = 1.0F - lf * lf;
                        float len = 22.0F * Math.min(1.0F, lf * 2.8F + 0.15F);
                        emitSegmentBeam(buf, mat, sx, sy, sz, sx + rx * len, sy + ry * len, sz + rz * len,
                                0.46F * (1.0F - lf * 0.45F), GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.72F));
                        emitSegmentBeam(buf, mat, sx, sy, sz, sx + rx * len, sy + ry * len, sz + rz * len,
                                0.18F * (1.0F - lf * 0.45F), WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.85F));
                    }
                }
            }
            case SolarielVfxPacket.KIND_PYLON_BEAM -> {
                float env = (float) Math.sin(t * Math.PI);
                emitSegmentBeam(buf, mat, ox, oy, oz, ox + dx, oy + dy, oz + dz, 0.34F,
                        GOLD_R, GOLD_G, GOLD_B, alpha(env * 0.56F));
                emitSegmentBeam(buf, mat, ox, oy, oz, ox + dx, oy + dy, oz + dz, 0.14F,
                        WHITE_R, WHITE_G, WHITE_B, alpha(env * 0.72F));
            }
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> {
                if (t < 0.68F) {
                    // Slender heavenly guidance thread descending from sky portal
                    emitVerticalCrossBeam(buf, mat, ox, oy, oz, 21.0F, 0.22F,
                            CYAN_R, CYAN_G, CYAN_B, alpha(0.28F + 0.25F * (t / 0.68F)));
                } else {
                    float s = (t - 0.68F) / 0.32F;
                    float fade = 1.0F - s * s;
                    float hw = 1.55F * (1.0F - s * 0.55F);
                    emitVerticalCrossBeam(buf, mat, ox, oy, oz, 24.0F, hw,
                            GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.78F));
                    emitVerticalCrossBeam(buf, mat, ox, oy, oz, 24.0F, hw * 0.42F,
                            WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.88F));
                }
            }
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> {
                if (t < 0.85F) {
                    // Whisper-thin rising golden threads around sanctuary boundary (5.5..9.0m)
                    float env = Mth.clamp(t / 0.20F, 0.0F, 1.0F);
                    for (int i = 0; i < 12; i++) {
                        double ang = i * (Math.PI * 2.0 / 12.0) + age * 0.015;
                        float px = ox + (float) (Math.cos(ang) * 9.0);
                        float pz = oz + (float) (Math.sin(ang) * 9.0);
                        emitVerticalCrossBeam(buf, mat, px, oy, pz, 2.2F, 0.26F,
                                CYAN_R, CYAN_G, CYAN_B, alpha(env * 0.24F));
                    }
                } else {
                    float s = (t - 0.85F) / 0.15F;
                    float fade = 1.0F - s * s;
                    // One awe-inspiring slender cathedral purifying pillar at the center
                    float hw = 2.65F * (1.0F - s * 0.38F);
                    emitVerticalCrossBeam(buf, mat, ox, oy, oz, 32.0F, hw,
                            GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.74F));
                    emitVerticalCrossBeam(buf, mat, ox, oy, oz, 32.0F, hw * 0.45F,
                            WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.88F));
                    // 12 slender outer purifying lances ringing the outer danger zone (13.8m)
                    for (int i = 0; i < 12; i++) {
                        double ang = i * (Math.PI * 2.0 / 12.0) + age * 0.02;
                        float px = ox + (float) (Math.cos(ang) * 13.8);
                        float pz = oz + (float) (Math.sin(ang) * 13.8);
                        emitVerticalCrossBeam(buf, mat, px, oy, pz, 22.0F, 0.85F * (1.0F - s * 0.4F),
                                i % 2 == 0 ? GOLD_R : CYAN_R,
                                i % 2 == 0 ? GOLD_G : CYAN_G,
                                i % 2 == 0 ? GOLD_B : CYAN_B,
                                alpha(fade * 0.56F));
                    }
                }
            }
            case SolarielVfxPacket.KIND_CROSS_LANCE -> {
                float halfLen = Math.max(10.0F, fx.param);
                float yaw1 = (float) Math.atan2(dz, dx);
                float yaw2 = yaw1 + (float) (Math.PI * 0.5);
                if (t >= 0.62F) {
                    float s = (t - 0.62F) / 0.38F;
                    float fade = 1.0F - s * s;
                    for (float yaw : new float[]{yaw1, yaw2}) {
                        float cx = Mth.cos(yaw) * halfLen, sz = Mth.sin(yaw) * halfLen;
                        // Sleek horizontal woven beam cutting across the arena
                        emitSegmentBeam(buf, mat, ox - cx, oy + 0.9F, oz - sz,
                                ox + cx, oy + 0.9F, oz + sz, 1.45F * (1.0F - s * 0.4F),
                                GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.72F));
                        emitSegmentBeam(buf, mat, ox - cx, oy + 0.9F, oz - sz,
                                ox + cx, oy + 0.9F, oz + sz, 0.52F * (1.0F - s * 0.4F),
                                WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.88F));
                        // Tall vertical woven light curtain wall along each X arm
                        emitBeamWall(buf, mat, ox - cx, oy, oz - sz, ox + cx, oy, oz + sz,
                                5.6F * (1.0F - s * 0.35F), CYAN_R, CYAN_G, CYAN_B, alpha(fade * 0.36F));
                    }
                }
            }
            case SolarielVfxPacket.KIND_PILLAR_RING -> {
                float env = smoothFade(t, 0.12F, 0.22F);
                float maxR = Math.max(8.0F, fx.param);
                float radius = 2.5F + (maxR - 2.5F) * t;
                double baseAng = Math.atan2(dz, dx);
                double rot = baseAng + age * 0.045;
                for (int i = 0; i < 6; i++) {
                    double ang = rot + i * (Math.PI * 2.0 / 6.0);
                    float px = ox + (float) (Math.cos(ang) * radius);
                    float pz = oz + (float) (Math.sin(ang) * radius);
                    emitVerticalCrossBeam(buf, mat, px, oy, pz, 9.5F, 0.82F,
                            GOLD_R, GOLD_G, GOLD_B, alpha(env * 0.68F));
                    emitVerticalCrossBeam(buf, mat, px, oy, pz, 9.5F, 0.34F,
                            WHITE_R, WHITE_G, WHITE_B, alpha(env * 0.82F));
                }
            }
            default -> {}
        }
    }

    // =========================================================================
    // SLASH PASS (seraph_slash.png — razor crescent cleave)
    // =========================================================================
    private static void emitSlashAdd(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        if (fx.kind != SolarielVfxPacket.KIND_SWEEP) return;
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float aimYaw = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
        float radius = Math.max(3.6F, fx.param);

        if (t < 0.48F) {
            // Clear 0%->100% filling golden crescent warning arc before the cleave snaps
            float p = t / 0.48F;
            boolean flash = p > 0.80F;
            emitTexturedArc(buf, mat, ox, oy, oz, aimYaw, radius * 0.96F, 0.38F + 1.15F * p, 148.0F,
                    0.0F, 0.12F, flash ? WHITE_R : GOLD_R, flash ? WHITE_G : GOLD_G, flash ? WHITE_B : GOLD_B,
                    alpha(0.32F + 0.42F * p));
        } else {
            float s = (t - 0.48F) / 0.52F;
            float fade = 1.0F - s * s;
            float sweepShift = (s - 0.35F) * 0.55F;
            // Double razor crescent sweep (champagne gold + pure alabaster outer blade)
            emitTexturedArc(buf, mat, ox, oy, oz, aimYaw + sweepShift, radius * (0.95F + s * 0.18F),
                    2.15F, 156.0F, 0.14F, 0.0F, GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.78F));
            emitTexturedArc(buf, mat, ox, oy + 0.06F, oz, aimYaw + sweepShift * 1.15F, radius * (1.00F + s * 0.20F),
                    1.15F, 148.0F, -0.08F, 0.04F, WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.88F));
        }
    }

    // =========================================================================
    // STARFLARE PASS (seraph_starflare.png — anamorphic 4-point celestial glares)
    // =========================================================================
    private static void emitStarflareAdd(BufferBuilder buf, Matrix4f mat, Vec3 cam,
                                         Vector3f right, Vector3f up, Fx fx, long now, float partial) {
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float dx = (float) (fx.tx - fx.x), dy = (float) (fx.ty - fx.y), dz = (float) (fx.tz - fx.z);

        switch (fx.kind) {
            case SolarielVfxPacket.KIND_SWEEP -> {
                if (t < 0.50F) {
                    float sz = 0.75F + (t / 0.50F) * 1.25F;
                    emitBillboard(buf, mat, ox, oy + 0.3F, oz, right, up, sz, age * 0.06F,
                            WHITE_R, WHITE_G, WHITE_B, alpha(0.75F));
                }
            }
            case SolarielVfxPacket.KIND_THRUST -> {
                float sz = t < 0.61F ? (0.8F + (t / 0.61F) * 1.9F) : (2.6F * (1.0F - (t - 0.61F) / 0.39F));
                emitBillboard(buf, mat, ox, oy, oz, right, up, sz, age * 0.08F,
                        WHITE_R, WHITE_G, WHITE_B, alpha(0.82F));
                if (t >= 0.61F) {
                    float s = (t - 0.61F) / 0.39F;
                    emitBillboard(buf, mat, ox + dx, oy + dy, oz + dz, right, up, 2.2F * (1.0F - s * 0.5F),
                            -age * 0.1F, GOLD_R, GOLD_G, GOLD_B, alpha((1.0F - s) * 0.78F));
                }
            }
            case SolarielVfxPacket.KIND_HALO_BARRAGE -> {
                Vec3 aim = normOr(dx, dy, dz, 0, 0, 1);
                float env = smoothFade(t, 0.10F, 0.25F);
                for (int i = 0; i < 5; i++) {
                    Vec3 p = barragePortalOffset(aim, i);
                    float launchT = 0.46F + i * 0.068F;
                    float sz = Math.abs(t - launchT) < 0.08F ? 1.55F : 0.72F;
                    emitBillboard(buf, mat, ox + (float) p.x, oy + (float) p.y, oz + (float) p.z,
                            right, up, sz, age * 0.05F + i, WHITE_R, WHITE_G, WHITE_B, alpha(env * 0.80F));
                }
            }
            case SolarielVfxPacket.KIND_PYLON_BEAM -> {
                // 3 luminous motes flowing smoothly from crystal Pylon to Solariel
                float env = (float) Math.sin(t * Math.PI);
                for (int k = 0; k < 3; k++) {
                    float u = (t + k / 3.0F) % 1.0F;
                    emitBillboard(buf, mat, ox + dx * u, oy + dy * u, oz + dz * u,
                            right, up, 0.62F, u * 4.0F, WHITE_R, WHITE_G, WHITE_B, alpha(env * 0.82F));
                }
            }
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> {
                if (t >= 0.68F) {
                    float s = (t - 0.68F) / 0.32F;
                    emitBillboard(buf, mat, ox, oy + 0.55F, oz, right, up, 3.2F * (1.0F - s * 0.45F),
                            0.0F, WHITE_R, WHITE_G, WHITE_B, alpha((1.0F - s) * 0.86F));
                }
            }
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> {
                if (t >= 0.72F && t < 0.85F) {
                    float c = (t - 0.72F) / 0.13F;
                    emitBillboard(buf, mat, ox, oy + 1.8F, oz, right, up, 1.8F + c * 3.8F,
                            c * 1.4F, WHITE_R, WHITE_G, WHITE_B, alpha(0.45F + 0.45F * c));
                } else if (t >= 0.85F) {
                    float s = (t - 0.85F) / 0.15F;
                    emitBillboard(buf, mat, ox, oy + 2.2F, oz, right, up, 5.8F * (1.0F - s * 0.45F),
                            0.0F, WHITE_R, WHITE_G, WHITE_B, alpha((1.0F - s) * 0.88F));
                }
            }
            case SolarielVfxPacket.KIND_CROSS_LANCE -> {
                if (t >= 0.62F) {
                    float s = (t - 0.62F) / 0.38F;
                    emitBillboard(buf, mat, ox, oy + 1.1F, oz, right, up, 3.8F * (1.0F - s * 0.45F),
                            age * 0.04F, WHITE_R, WHITE_G, WHITE_B, alpha((1.0F - s) * 0.85F));
                }
            }
            case SolarielVfxPacket.KIND_PILLAR_RING -> {
                float env = smoothFade(t, 0.12F, 0.22F);
                float maxR = Math.max(8.0F, fx.param);
                float radius = 2.5F + (maxR - 2.5F) * t;
                double baseAng = Math.atan2(dz, dx);
                double rot = baseAng + age * 0.045;
                for (int i = 0; i < 6; i++) {
                    double ang = rot + i * (Math.PI * 2.0 / 6.0);
                    float px = ox + (float) (Math.cos(ang) * radius);
                    float pz = oz + (float) (Math.sin(ang) * radius);
                    emitBillboard(buf, mat, px, oy + 9.2F, pz, right, up, 1.35F,
                            age * 0.07F + i, WHITE_R, WHITE_G, WHITE_B, alpha(env * 0.78F));
                }
            }
            case SolarielVfxPacket.KIND_AEGIS_SHATTER -> {
                float fade = 1.0F - t * t;
                emitBillboard(buf, mat, ox, oy, oz, right, up, 2.8F * (0.4F + t * 0.9F),
                        age * 0.09F, AMETHYST_R, AMETHYST_G, AMETHYST_B, alpha(fade * 0.80F));
                emitBillboard(buf, mat, ox, oy, oz, right, up, 1.8F * (1.0F - t * 0.5F),
                        -age * 0.12F, WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.86F));
            }
            case SolarielVfxPacket.KIND_SKY_MANDALA -> {
                float env = smoothFade(t, 0.12F, 0.25F);
                emitBillboard(buf, mat, ox, oy, oz, right, up, 2.1F, age * 0.04F,
                        WHITE_R, WHITE_G, WHITE_B, alpha(env * 0.62F));
            }
            default -> {}
        }
    }

    // =========================================================================
    // SOLID 3D FACETED PASSES (spears, sapphire architectural lines, glass shards)
    // =========================================================================
    private static void emitSolidDark(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float dx = (float) (fx.tx - fx.x), dz = (float) (fx.tz - fx.z);

        if (fx.kind == SolarielVfxPacket.KIND_CROSS_LANCE) {
            float halfLen = Math.max(10.0F, fx.param);
            float yaw1 = (float) Math.atan2(dz, dx);
            float fade = t >= 0.62F ? 1.0F - (t - 0.62F) / 0.38F : 1.0F;
            for (float yaw : new float[]{yaw1, yaw1 + (float) (Math.PI * 0.5)}) {
                emitFloorStrip(buf, mat, ox, oy + 0.06F, oz, yaw, halfLen, 1.65F,
                        INK_R, INK_G, INK_B, alpha(fade * 0.36F));
            }
        } else if (fx.kind == SolarielVfxPacket.KIND_AEGIS_SHATTER) {
            float fade = 1.0F - t * t;
            float expand = 0.5F + easeOut(t) * Math.max(2.5F, fx.param);
            for (int i = 0; i < 14; i++) {
                double a = i * (Math.PI * 2.0 / 14.0) + t * 1.1;
                double el = ((i % 3) - 1) * 0.52;
                float dist = expand * (0.72F + 0.28F * (i % 2));
                emitDiamondShard(buf, mat,
                        ox + (float) (Math.cos(a) * Math.cos(el) * dist),
                        oy + (float) (Math.sin(el) * dist + 0.35F * t),
                        oz + (float) (Math.sin(a) * Math.cos(el) * dist),
                        0.42F * (1.0F - t * 0.35F), (float) (a + t * 4.5),
                        INK_R, INK_G, INK_B, alpha(fade * 0.56F));
            }
        }
    }

    private static void emitSolidLight(BufferBuilder buf, Matrix4f mat, Vec3 cam, Fx fx, long now, float partial) {
        float age = (now - fx.startTick) + partial;
        float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float dx = (float) (fx.tx - fx.x), dy = (float) (fx.ty - fx.y), dz = (float) (fx.tz - fx.z);

        switch (fx.kind) {
            case SolarielVfxPacket.KIND_THRUST -> {
                if (t >= 0.58F) {
                    Vec3 aim = normOr(dx, dy, dz, 0, 0, 1);
                    float s = (t - 0.58F) / 0.42F;
                    float travel = Math.min(13.0F, s * 28.0F);
                    float sx = ox + (float) aim.x * travel;
                    float sy = oy + (float) aim.y * travel;
                    float sz = oz + (float) aim.z * travel;
                    emitDiamondSpear(buf, mat, sx, sy, sz, (float) aim.x, (float) aim.y, (float) aim.z,
                            3.6F, 0.26F, WHITE_R, WHITE_G, WHITE_B, alpha((1.0F - s) * 0.90F));
                }
            }
            case SolarielVfxPacket.KIND_HALO_BARRAGE -> {
                Vec3 aim = normOr(dx, dy, dz, 0, 0, 1);
                double baseYaw = Math.atan2(aim.z, aim.x);
                double pitchY = aim.y;
                double horizScale = Math.sqrt(Math.max(0.05, 1.0 - pitchY * pitchY));
                double[] spreadDeg = {-32.0, -16.0, 0.0, 16.0, 32.0};
                for (int i = 0; i < 5; i++) {
                    Vec3 p = barragePortalOffset(aim, i);
                    double yaw = baseYaw + Math.toRadians(spreadDeg[i]);
                    float rx = (float) (Math.cos(yaw) * horizScale);
                    float ry = (float) pitchY;
                    float rz = (float) (Math.sin(yaw) * horizScale);
                    float launchT = 0.46F + i * 0.068F;
                    if (t < launchT) {
                        // Bolder crystal-clear 3D diamond spear hovering in portal
                        float form = Mth.clamp(t / 0.22F, 0.0F, 1.0F);
                        emitDiamondSpear(buf, mat,
                                ox + (float) p.x, oy + (float) p.y, oz + (float) p.z,
                                rx, ry, rz, 3.4F * form, 0.24F,
                                WHITE_R, WHITE_G, WHITE_B, alpha(0.92F * form));
                    } else {
                        float lf = Mth.clamp((t - launchT) / 0.28F, 0.0F, 1.0F);
                        float dist = lf * 22.0F;
                        emitDiamondSpear(buf, mat,
                                ox + (float) p.x + rx * dist,
                                oy + (float) p.y + ry * dist,
                                oz + (float) p.z + rz * dist,
                                rx, ry, rz, 3.8F, 0.24F,
                                GOLD_R, GOLD_G, GOLD_B, alpha((1.0F - lf) * 0.94F));
                    }
                }
            }
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> {
                float fade = t >= 0.85F ? 1.0F - (t - 0.85F) / 0.15F : 1.0F;
                // Delicate translucent pale sky-cyan sanctuary veil (5.5..9.0m, ZERO toxic green!)
                emitVerticalCurtain(buf, mat, ox, oy, oz, 5.5F, 1.25F, 36,
                        CYAN_R, CYAN_G, CYAN_B, alpha(fade * 0.22F));
                emitVerticalCurtain(buf, mat, ox, oy, oz, 9.0F, 1.25F, 40,
                        CYAN_R, CYAN_G, CYAN_B, alpha(fade * 0.22F));
            }
            case SolarielVfxPacket.KIND_CROSS_LANCE -> {
                float halfLen = Math.max(10.0F, fx.param);
                float yaw1 = (float) Math.atan2(dz, dx);
                float fade = t >= 0.62F ? 1.0F - (t - 0.62F) / 0.38F : 1.0F;
                float fillT = Mth.clamp(t / 0.62F, 0.0F, 1.0F);
                boolean flash = t >= 0.54F && t < 0.62F;
                float innerHw = t >= 0.62F ? 0.95F : (0.14F + 1.48F * fillT);
                for (float yaw : new float[]{yaw1, yaw1 + (float) (Math.PI * 0.5)}) {
                    // Expanding ARPG 0%->100% champagne-white fill strip inside fixed sapphire X-lane
                    emitFloorStrip(buf, mat, ox, oy + 0.09F, oz, yaw, halfLen, innerHw,
                            flash ? WHITE_R : GOLD_R, flash ? WHITE_G : GOLD_G, flash ? WHITE_B : GOLD_B,
                            alpha(fade * (flash ? 0.82F : 0.48F)));
                    emitFloorStrip(buf, mat, ox, oy + 0.11F, oz, yaw, halfLen, 0.12F,
                            WHITE_R, WHITE_G, WHITE_B, alpha(fade * 0.80F));
                }
            }
            case SolarielVfxPacket.KIND_AEGIS_SHATTER -> {
                float fade = 1.0F - t * t;
                float expand = 0.5F + easeOut(t) * Math.max(2.5F, fx.param);
                for (int i = 0; i < 14; i++) {
                    double a = i * (Math.PI * 2.0 / 14.0) + t * 1.1;
                    double el = ((i % 3) - 1) * 0.52;
                    float dist = expand * (0.72F + 0.28F * (i % 2));
                    boolean isAm = (i % 2 == 0);
                    emitDiamondShard(buf, mat,
                            ox + (float) (Math.cos(a) * Math.cos(el) * dist),
                            oy + (float) (Math.sin(el) * dist + 0.35F * t),
                            oz + (float) (Math.sin(a) * Math.cos(el) * dist),
                            0.32F * (1.0F - t * 0.35F), (float) (a + t * 4.5),
                            isAm ? AMETHYST_R : GOLD_R,
                            isAm ? AMETHYST_G : GOLD_G,
                            isAm ? AMETHYST_B : GOLD_B,
                            alpha(fade * 0.76F));
                }
            }
            default -> {}
        }
    }

    // =========================================================================
    // FEATHER PARTICLE PASS (seraph_feather.png)
    // =========================================================================
    private static void emitFeather(BufferBuilder buf, Matrix4f mat, Vec3 cam,
                                    Vector3f camRight, Vector3f camUp, Feather f, long now, float partial) {
        float age = (now - f.startTick) + partial;
        float t = Mth.clamp(age / f.lifeTicks, 0.0F, 1.0F);
        float fade = t < 0.12F ? (t / 0.12F) : (1.0F - (t - 0.12F) / 0.88F);
        // Gentle fluttering drift & downward gravity deceleration
        double sway = Math.sin(age * 0.14 + f.swayPhase) * 0.28;
        float px = (float) (f.x + f.vx * age * 0.92 + sway - cam.x);
        float py = (float) (f.y + f.vy * age - 0.0022 * age * age - cam.y);
        float pz = (float) (f.z + f.vz * age * 0.92 + sway * 0.65 - cam.z);

        int r = f.goldTint ? GOLD_R : WHITE_R;
        int g = f.goldTint ? GOLD_G : WHITE_G;
        int b = f.goldTint ? GOLD_B : WHITE_B;
        float roll = f.roll + f.rollSpeed * age + (float) Math.sin(age * 0.16 + f.swayPhase) * 0.35F;
        emitBillboard(buf, mat, px, py, pz, camRight, camUp, f.size, roll, r, g, b, alpha(fade * 0.88F));
    }

    // =========================================================================
    // Low-level Geometry Emitters
    // =========================================================================
    private static Vec3 barragePortalOffset(Vec3 aim, int idx) {
        // Arrange 5 summoning rings in a clean elevated angelic halo arc behind Solariel
        Vec3 right = new Vec3(-aim.z, 0.0, aim.x);
        if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
        else right = right.normalize();
        double u = (idx - 2) * 0.42; // -0.84..+0.84
        double xOff = Math.sin(u) * 3.1;
        double yOff = Math.cos(u) * 1.9 + 0.55;
        return right.scale(xOff).add(-aim.x * 1.15, yOff, -aim.z * 1.15);
    }

    private static Vec3 normOr(double x, double y, double z, double fx, double fy, double fz) {
        double ls = x * x + y * y + z * z;
        if (ls < 1e-6) return new Vec3(fx, fy, fz);
        double inv = 1.0 / Math.sqrt(ls);
        return new Vec3(x * inv, y * inv, z * inv);
    }

    private static float easeOut(float t) {
        float u = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - u * u * u;
    }

    private static float smoothFade(float t, float inEnd, float outLen) {
        float in = Mth.clamp(t / Math.max(0.01F, inEnd), 0.0F, 1.0F);
        float out = Mth.clamp((1.0F - t) / Math.max(0.01F, outLen), 0.0F, 1.0F);
        return in * out;
    }

    private static int alpha(float a) {
        return Mth.clamp((int) (a * 255.0F), 0, 255);
    }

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
        if (len < 1e-4F) return;
        float fx = nx / len, fy = ny / len, fz = nz / len;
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
        // Orthogonal pair of textured beam planes (clean from every 360 deg camera angle)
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

    private static void emitBeamWall(BufferBuilder buf, Matrix4f mat,
                                     float x0, float y0, float z0,
                                     float x1, float y1, float z1,
                                     float height, int cr, int cg, int cb, int ca) {
        if (ca <= 1) return;
        // Map U vertically so soft Gaussian falloff fades nicely into sky & ground
        buf.vertex(mat, x0, y0, z0).uv(0.25F, 0).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, x1, y1, z1).uv(0.25F, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, x1, y1 + height, z1).uv(0.95F, 1).color(cr, cg, cb, 0).endVertex();
        buf.vertex(mat, x0, y0 + height, z0).uv(0.95F, 0).color(cr, cg, cb, 0).endVertex();
    }

    private static void emitTexturedArc(BufferBuilder buf, Matrix4f mat, float cx, float cy, float cz,
                                        float aimYaw, float radius, float width, float arcDeg,
                                        float tiltRad, float yOff, int cr, int cg, int cb, int ca) {
        if (ca <= 1) return;
        int segs = 20;
        float arc = (float) Math.toRadians(arcDeg);
        float start = aimYaw - arc * 0.5F;
        for (int i = 0; i < segs; i++) {
            float u0 = (float) i / segs, u1 = (float) (i + 1) / segs;
            float a0 = start + u0 * arc, a1 = start + u1 * arc;
            float rIn = radius - width, rOut = radius;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float y0 = cy + yOff + (u0 - 0.5F) * tiltRad * radius;
            float y1 = cy + yOff + (u1 - 0.5F) * tiltRad * radius;
            buf.vertex(mat, cx + c0 * rIn, y0, cz + s0 * rIn).uv(u0, 0).color(cr, cg, cb, ca).endVertex();
            buf.vertex(mat, cx + c0 * rOut, y0, cz + s0 * rOut).uv(u0, 1).color(cr, cg, cb, ca).endVertex();
            buf.vertex(mat, cx + c1 * rOut, y1, cz + s1 * rOut).uv(u1, 1).color(cr, cg, cb, ca).endVertex();
            buf.vertex(mat, cx + c1 * rIn, y1, cz + s1 * rIn).uv(u1, 0).color(cr, cg, cb, ca).endVertex();
        }
    }

    private static void emitDiamondSpear(BufferBuilder buf, Matrix4f mat,
                                         float cx, float cy, float cz,
                                         float dx, float dy, float dz,
                                         float length, float halfW,
                                         int cr, int cg, int cb, int ca) {
        if (ca <= 1) return;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4F) return;
        float fx = dx / len, fy = dy / len, fz = dz / len;
        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F, uy = 0.0F, uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux = (ux / uLen) * halfW; uy = (uy / uLen) * halfW; uz = (uz / uLen) * halfW;
        float vx = (fy * uz - fz * uy), vy = (fz * ux - fx * uz), vz = (fx * uy - fy * ux);

        float tipX = cx + fx * (length * 0.65F), tipY = cy + fy * (length * 0.65F), tipZ = cz + fz * (length * 0.65F);
        float tailX = cx - fx * (length * 0.35F), tailY = cy - fy * (length * 0.35F), tailZ = cz - fz * (length * 0.35F);

        // Sleek 4-faceted diamond blade spearhead (tip -> 4 mid shoulders -> tail)
        float[][] ring = {
            {cx + ux, cy + uy, cz + uz},
            {cx + vx, cy + vy, cz + vz},
            {cx - ux, cy - uy, cz - uz},
            {cx - vx, cy - vy, cz - vz},
        };
        int tailA = Math.max(0, ca / 4);
        for (int i = 0; i < 4; i++) {
            float[] a = ring[i];
            float[] b = ring[(i + 1) & 3];
            buf.vertex(mat, tipX, tipY, tipZ).color(WHITE_R, WHITE_G, WHITE_B, ca).endVertex();
            buf.vertex(mat, a[0], a[1], a[2]).color(cr, cg, cb, ca).endVertex();
            buf.vertex(mat, b[0], b[1], b[2]).color(cr, cg, cb, ca).endVertex();
            buf.vertex(mat, tailX, tailY, tailZ).color(cr, cg, cb, tailA).endVertex();
        }
    }

    private static void emitDiamondShard(BufferBuilder buf, Matrix4f mat, float cx, float cy, float cz,
                                         float size, float spin, int r, int g, int b, int a) {
        if (a <= 1) return;
        float c = Mth.cos(spin) * size, s = Mth.sin(spin) * size;
        float h = size * 1.45F;
        buf.vertex(mat, cx - c, cy, cz - s).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx, cy + h, cz).color(WHITE_R, WHITE_G, WHITE_B, a).endVertex();
        buf.vertex(mat, cx + c, cy, cz + s).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx, cy - h, cz).color(r, g, b, Math.max(0, a / 2)).endVertex();
    }

    private static void emitFloorStrip(BufferBuilder buf, Matrix4f mat, float ox, float y, float oz,
                                       float yaw, float halfLen, float halfWidth,
                                       int r, int g, int b, int a) {
        if (a <= 1) return;
        float cx = Mth.cos(yaw), sz = Mth.sin(yaw);
        float px = -sz * halfWidth, pz = cx * halfWidth;
        float x0 = ox - cx * halfLen, z0 = oz - sz * halfLen;
        float x1 = ox + cx * halfLen, z1 = oz + sz * halfLen;
        buf.vertex(mat, x0 - px, y, z0 - pz).color(r, g, b, a).endVertex();
        buf.vertex(mat, x0 + px, y, z0 + pz).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1 + px, y, z1 + pz).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1 - px, y, z1 - pz).color(r, g, b, a).endVertex();
    }

    private static void emitVerticalCurtain(BufferBuilder buf, Matrix4f mat, float cx, float yBot, float cz,
                                            float radius, float height, int segs,
                                            int r, int g, int b, int aBot) {
        if (aBot <= 1) return;
        float yTop = yBot + height;
        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs;
            double a1 = (i + 1) * Math.PI * 2.0 / segs;
            float c0 = (float) Math.cos(a0) * radius, s0 = (float) Math.sin(a0) * radius;
            float c1 = (float) Math.cos(a1) * radius, s1 = (float) Math.sin(a1) * radius;
            buf.vertex(mat, cx + c0, yBot, cz + s0).color(r, g, b, aBot).endVertex();
            buf.vertex(mat, cx + c1, yBot, cz + s1).color(r, g, b, aBot).endVertex();
            buf.vertex(mat, cx + c1, yTop, cz + s1).color(r, g, b, 0).endVertex();
            buf.vertex(mat, cx + c0, yTop, cz + s0).color(r, g, b, 0).endVertex();
        }
    }
}
