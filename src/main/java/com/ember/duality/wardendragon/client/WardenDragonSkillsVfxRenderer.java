package com.ember.duality.wardendragon.client;

import com.ember.duality.Duality;
import com.ember.duality.client.vfx.DualityVfxRenderTypes;
import com.ember.duality.entity.mob.V4MobVfxPacket;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pure 3D depth-tested Sovereign Deep-Abyss VFX renderer for Warden Dragon's redesigned active boss skills,
 * engineered to the exact 3-pass architectural standard of {@code DawnSeraphVfxRenderer}:
 * <ol>
 *   <li>{@link DualityVfxRenderTypes#SOLID_STREAK}: Opaque faceted 3D Obsidian-Sculk monoliths,
 *       barbed Abyssal Void Spears, black-hole singularity cores, and tumbling obsidian debris.</li>
 *   <li>{@link DualityVfxRenderTypes#DARK_STREAK}: Deep obsidian-abyssal contrast mantles, hex seals,
 *       accretion discs, and shockwave domes for razor readability even against bright daylight skies.</li>
 *   <li>{@link DualityVfxRenderTypes#ADD_STREAK}: Colossal 8-sided volumetric sonic plasma cylinders,
 *       counter-spiraling 3D helices, 3-axis runic jaw apertures, expanding sonic compression torus rings,
 *       sky-piercing abyssal pillars, and jagged sculk-lightning arcs.</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class WardenDragonSkillsVfxRenderer {

    private static final int MAX_ACTIVE = 64;
    private static final double CULL_DIST_SQ = 144.0 * 144.0;

    // Cohesive Deep-Abyssal Palette (Dark Rival to Solariel's Pearl-Gold Cathedral)
    private static final float OBSIDIAN_R = 0.05f, OBSIDIAN_G = 0.07f, OBSIDIAN_B = 0.13f;
    private static final float BASALT_R = 0.09f, BASALT_G = 0.14f, BASALT_B = 0.22f;
    private static final float INK_R = 0.03f, INK_G = 0.05f, INK_B = 0.11f;
    private static final float VOID_R = 0.34f, VOID_G = 0.16f, VOID_B = 0.88f;
    private static final float INDIGO_R = 0.12f, INDIGO_G = 0.26f, INDIGO_B = 0.78f;
    private static final float TEAL_R = 0.10f, TEAL_G = 0.94f, TEAL_B = 0.86f;
    private static final float SOUL_R = 0.88f, SOUL_G = 1.00f, SOUL_B = 0.98f;

    private static final float[] SHADE_6 = {1.00f, 0.90f, 0.76f, 0.68f, 0.78f, 0.92f};

    private static final List<Fx> ACTIVE = new CopyOnWriteArrayList<>();
    private static final List<Fx> VISIBLE = new ArrayList<>(MAX_ACTIVE);
    private static final List<Fx> EXPIRED = new ArrayList<>(24);

    private record Fx(byte kind, double x, double y, double z,
                      double tx, double ty, double tz,
                      int argb, long startTick, int lifeTicks) {}

    private WardenDragonSkillsVfxRenderer() {}

    public static void enqueue(byte kind, double x, double y, double z,
                               double tx, double ty, double tz, int argb) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        int life = switch (kind) {
            case V4MobVfxPacket.KIND_WD_ANTIAIR_SONIC -> 38;     // 18t charge + 20t cataclysmic blast
            case V4MobVfxPacket.KIND_WD_BURROW_ERUPTION -> ty < 0.5 ? 15 : 28;
            case V4MobVfxPacket.KIND_WD_SEEKING_ORB -> 24;       // 8t dorsal hover lock + 16t void spear flight
            case V4MobVfxPacket.KIND_WD_GRAVITY_DRAG -> 38;      // 24t singularity pull + 14t collapse implosion
            case V4MobVfxPacket.KIND_WD_ECHO_NOVA -> 34;         // Sovereign Echo Nova dome & sky arcs
            default -> 24;
        };
        ACTIVE.add(new Fx(kind, x, y, z, tx, ty, tz, argb, mc.level.getGameTime(), life));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        long now = mc.level.getGameTime();
        float partial = event.getPartialTick();
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.getPosition();
        Matrix4f mat = event.getPoseStack().last().pose();

        VISIBLE.clear();
        EXPIRED.clear();
        for (Fx fx : ACTIVE) {
            float rawAge = (now - fx.startTick) + partial;
            if (now + 2 < fx.startTick || rawAge >= fx.lifeTicks) {
                EXPIRED.add(fx);
                continue;
            }
            double dx = fx.x - cam.x, dy = fx.y - cam.y, dz = fx.z - cam.z;
            if (dx * dx + dy * dy + dz * dz > CULL_DIST_SQ) {
                double tdx = fx.tx - cam.x, tdy = fx.ty - cam.y, tdz = fx.tz - cam.z;
                if (tdx * tdx + tdy * tdy + tdz * tdz > CULL_DIST_SQ) continue;
            }
            VISIBLE.add(fx);
        }
        if (!EXPIRED.isEmpty()) ACTIVE.removeAll(EXPIRED);
        if (VISIBLE.isEmpty()) return;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // PASS 1: Opaque sculpted 3D Obsidian-Sculk monoliths, Abyssal Void Spears & singularity cores
        VertexConsumer solidVc = buffers.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);
        for (int i = 0, n = VISIBLE.size(); i < n; i++) {
            Fx fx = VISIBLE.get(i);
            float age = (now - fx.startTick) + partial;
            renderSolidPass(mat, solidVc, fx, cam, age, Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F));
        }
        buffers.endBatch(DualityVfxRenderTypes.SOLID_STREAK);

        // PASS 2: Deep obsidian-abyssal contrast sheaths, hex seals & shadow domes
        VertexConsumer darkVc = buffers.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
        for (int i = 0, n = VISIBLE.size(); i < n; i++) {
            Fx fx = VISIBLE.get(i);
            float age = (now - fx.startTick) + partial;
            renderDarkPass(mat, darkVc, fx, cam, age, Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F));
        }
        buffers.endBatch(DualityVfxRenderTypes.DARK_STREAK);

        // PASS 3: Volumetric 8-sided beams, double helices, runic apertures, pillars & sculk lightning
        VertexConsumer addVc = buffers.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        for (int i = 0, n = VISIBLE.size(); i < n; i++) {
            Fx fx = VISIBLE.get(i);
            float age = (now - fx.startTick) + partial;
            renderAdditivePass(mat, addVc, fx, cam, age, Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F));
        }
        buffers.endBatch(DualityVfxRenderTypes.ADD_STREAK);
    }

    // =========================================================================
    // PASS 1 — SOLID_STREAK (Sculpted 3D Obsidian Monoliths, Void Spears, Cores)
    // =========================================================================

    private static void renderSolidPass(Matrix4f mat, VertexConsumer vc, Fx fx, Vec3 cam, float age, float t) {
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float ex = (float) (fx.tx - cam.x), ey = (float) (fx.ty - cam.y), ez = (float) (fx.tz - cam.z);

        switch (fx.kind) {
            case V4MobVfxPacket.KIND_WD_ANTIAIR_SONIC -> {
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                float nx = dx / d, ny = dy / d, nz = dz / d;
                float[] basis = orthoBasis(nx, ny, nz);

                if (age < 18.0F) {
                    // Charge: dark obsidian singularity core + 6 orbiting faceted crystal plates converging at jaw
                    float cp = age / 18.0F;
                    float coreR = 0.25F + 0.72F * easeOut(cp);
                    emitSolidOctaSphere(mat, vc, ox, oy, oz, coreR, age * 0.14F, OBSIDIAN_R, OBSIDIAN_G, OBSIDIAN_B);
                    float orbitR = Mth.lerp(cp, 3.2F, 1.05F);
                    for (int i = 0; i < 6; i++) {
                        float ang = age * 0.16F + i * (Mth.TWO_PI / 6.0F);
                        float c = Mth.cos(ang), s = Mth.sin(ang);
                        float sx = ox + (basis[0] * c + basis[3] * s) * orbitR;
                        float sy = oy + (basis[1] * c + basis[4] * s) * orbitR;
                        float sz = oz + (basis[2] * c + basis[5] * s) * orbitR;
                        emitSculptedCrystalSpire(mat, vc, sx, sy, sz, -nx, -ny, -nz,
                                1.35F * (0.4F + 0.6F * cp), 0.24F, 5, BASALT_R, BASALT_G, BASALT_B);
                    }
                } else {
                    // Blast: 8 faceted obsidian-sculk shards blown radially out from muzzle & target impact!
                    float bp = Mth.clamp((age - 18.0F) / 20.0F, 0.0F, 1.0F);
                    if (bp > 0.88F) return;
                    float shrink = 1.0F - bp / 0.88F;
                    for (int i = 0; i < 8; i++) {
                        float ang = i * (Mth.TWO_PI / 8.0F) + 0.3F;
                        float c = Mth.cos(ang), s = Mth.sin(ang);
                        float rad = 1.1F + easeOut(bp) * 4.4F;
                        float rx = basis[0] * c + basis[3] * s;
                        float ry = basis[1] * c + basis[4] * s;
                        float rz = basis[2] * c + basis[5] * s;
                        emitSculptedCrystalSpire(mat, vc,
                                ex + rx * rad * 0.6F, ey + ry * rad * 0.6F, ez + rz * rad * 0.6F,
                                rx, ry, rz, 2.2F * shrink, 0.28F * shrink, 5,
                                BASALT_R, BASALT_G, BASALT_B);
                    }
                }
            }
            case V4MobVfxPacket.KIND_WD_BURROW_ERUPTION -> {
                if (fx.ty < 0.5) return; // Warning phase uses dark/add seals only
                if (t > 0.92F) return;
                float grow = t < 0.20F ? easeOut(t / 0.20F) : 1.0F;
                float shrink = t > 0.72F ? 1.0F - (t - 0.72F) / 0.20F : 1.0F;
                float s = grow * shrink;
                // Colossal 9m sculpted 6-sided Abyssal Obsidian Monolith!
                emitSculptedCrystalSpire(mat, vc, ox, oy - 0.2F, oz, 0.0F, 1.0F, 0.0F,
                        9.0F * s, 1.15F * (0.45F + 0.55F * s), 6, OBSIDIAN_R, OBSIDIAN_G, OBSIDIAN_B);
                // 4 angled faceted crystal buttress fangs flanking the central monolith
                for (int i = 0; i < 4; i++) {
                    float a = i * (Mth.TWO_PI * 0.25F) + (float) ((fx.startTick * 0.37) % 6.28);
                    float c = Mth.cos(a), sn = Mth.sin(a);
                    emitSculptedCrystalSpire(mat, vc,
                            ox + c * 1.35F, oy - 0.1F, oz + sn * 1.35F,
                            c * 0.36F, 1.0F, sn * 0.36F,
                            4.8F * s, 0.58F * (0.45F + 0.55F * s), 5, BASALT_R, BASALT_G, BASALT_B);
                }
            }
            case V4MobVfxPacket.KIND_WD_SEEKING_ORB -> {
                // Sculpted 3D Abyssal Void Spear (rival to Solariel's Golden Angelic Lance!)
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                float nx = dx / d, ny = dy / d, nz = dz / d;
                if (age < 8.0F) {
                    float appear = easeOut(Mth.clamp(age / 5.0F, 0.0F, 1.0F));
                    float pull = Mth.clamp((age - 4.0F) / 4.0F, 0.0F, 1.0F) * 0.85F;
                    float adv = 1.4F * appear - pull;
                    emitSculptedAbyssalSpear(mat, vc,
                            ox + nx * adv, oy + ny * adv, oz + nz * adv,
                            nx, ny, nz, 4.4F * appear, 0.11F * appear, 0.38F * appear);
                } else {
                    float fp = Mth.clamp((age - 8.0F) / 11.0F, 0.0F, 1.0F);
                    float tailFade = age > 19.0F ? 1.0F - (age - 19.0F) / 5.0F : 1.0F;
                    if (tailFade <= 0.05F) return;
                    float arcY = 0.95F * 4.0F * fp * (1.0F - fp);
                    float hx = Mth.lerp(fp, ox, ex);
                    float hy = Mth.lerp(fp, oy, ey) + arcY;
                    float hz = Mth.lerp(fp, oz, ez);
                    // Derivative tangent for authentic curved spear pitch!
                    float dyCurve = dy + 0.95F * 4.0F * (1.0F - 2.0F * fp);
                    float tl = Mth.sqrt(dx * dx + dyCurve * dyCurve + dz * dz);
                    emitSculptedAbyssalSpear(mat, vc, hx, hy, hz,
                            dx / tl, dyCurve / tl, dz / tl,
                            4.8F * (0.45F + 0.55F * tailFade), 0.12F * tailFade, 0.42F * tailFade);
                }
            }
            case V4MobVfxPacket.KIND_WD_GRAVITY_DRAG -> {
                // Opaque pitch-black Singularity Core Sphere + 6 tumbling obsidian monolith shards orbiting inward!
                float cy = oy + 1.85F;
                if (age < 24.0F) {
                    float p = age / 24.0F;
                    float coreR = 0.55F + 0.85F * easeOut(Math.min(1.0F, p * 1.8F)) + 0.12F * Mth.sin(age * 0.6F);
                    emitSolidOctaSphere(mat, vc, ox, cy, oz, coreR, age * 0.15F, 0.02F, 0.03F, 0.07F);
                    for (int i = 0; i < 6; i++) {
                        float phase = ((age * 0.06F) + i / 6.0F) % 1.0F;
                        float rad = Mth.lerp(phase, 5.2F, 1.2F);
                        float ang = age * 0.24F + i * (Mth.TWO_PI / 6.0F);
                        float sy = cy + Mth.sin(ang * 1.3F + i) * 1.8F * (1.0F - phase * 0.6F);
                        emitSolidOctaSphere(mat, vc,
                                ox + Mth.cos(ang) * rad, sy, oz + Mth.sin(ang) * rad,
                                0.34F * (1.0F - phase * 0.35F), age * 0.3F + i,
                                BASALT_R, BASALT_G, BASALT_B);
                    }
                } else {
                    float cp = Mth.clamp((age - 24.0F) / 14.0F, 0.0F, 1.0F);
                    if (cp < 0.45F) {
                        float r = 1.4F * (1.0F - cp / 0.45F);
                        emitSolidOctaSphere(mat, vc, ox, cy, oz, r, age * 0.4F, 0.02F, 0.03F, 0.07F);
                    }
                }
            }
            case V4MobVfxPacket.KIND_WD_ECHO_NOVA -> {
                // Ring of 12 sculpted obsidian spikes erupting around the Sovereign Dragon
                if (t > 0.85F) return;
                float grow = t < 0.18F ? easeOut(t / 0.18F) : 1.0F;
                float shrink = t > 0.62F ? 1.0F - (t - 0.62F) / 0.23F : 1.0F;
                float s = grow * shrink;
                float ringR = 5.2F + easeOut(Math.min(1.0F, t * 2.2F)) * 5.8F;
                for (int i = 0; i < 12; i++) {
                    float a = i * (Mth.TWO_PI / 12.0F);
                    float c = Mth.cos(a), sn = Mth.sin(a);
                    emitSculptedCrystalSpire(mat, vc,
                            ox + c * ringR, oy, oz + sn * ringR,
                            c * 0.45F, 1.0F, sn * 0.45F,
                            5.2F * s, 0.62F * s, 5, OBSIDIAN_R, OBSIDIAN_G, OBSIDIAN_B);
                }
            }
            default -> {}
        }
    }

    // =========================================================================
    // PASS 2 — DARK_STREAK (Obsidian Contrast Mantles, Hex Seals, Shadow Domes)
    // =========================================================================

    private static void renderDarkPass(Matrix4f mat, VertexConsumer vc, Fx fx, Vec3 cam, float age, float t) {
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float ex = (float) (fx.tx - cam.x), ey = (float) (fx.ty - cam.y), ez = (float) (fx.tz - cam.z);

        switch (fx.kind) {
            case V4MobVfxPacket.KIND_WD_ANTIAIR_SONIC -> {
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                float nx = dx / d, ny = dy / d, nz = dz / d;
                float[] basis = orthoBasis(nx, ny, nz);

                if (age < 18.0F) {
                    float cp = age / 18.0F;
                    // Counter-rotating obsidian runic jaw rings (high contrast against sky!)
                    emitOrientedRing(mat, vc, ox, oy, oz, basis, 2.0F * (0.4F + 0.6F * cp), 2.55F * (0.4F + 0.6F * cp),
                            12, age * 0.08F, INK_R, INK_G, INK_B, 0.68F * cp);
                    emitOrientedRing(mat, vc, ox, oy, oz, basis, 3.2F * (0.5F + 0.5F * cp), 3.65F * (0.5F + 0.5F * cp),
                            6, -age * 0.10F, INK_R, INK_G, INK_B, 0.58F * cp);
                } else {
                    float bp = Mth.clamp((age - 18.0F) / 20.0F, 0.0F, 1.0F);
                    float fade = (1.0F - bp) * (1.0F - bp * 0.35F);
                    float len = d + 4.5F;
                    // Rich abyssal-indigo contrast mantle framing the incandescent beam without muddying the core!
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, nx, ny, nz, len,
                            0.92F * fade + 0.25F, 1.95F * fade + 0.45F, 10,
                            0.02F, 0.04F, 0.14F, 0.36F * fade);
                    emitDarkSphere(mat, vc, ex, ey, ez, (1.2F + 2.8F * easeOut(bp)), 8, 12,
                            0.02F, 0.04F, 0.14F, 0.32F * fade);
                }
            }
            case V4MobVfxPacket.KIND_WD_BURROW_ERUPTION -> {
                float rad = (float) Math.max(2.4, fx.tx);
                if (fx.ty < 0.5) {
                    emitFlatRing(mat, vc, ox, oy + 0.04F, oz, rad * 0.72F, rad * 1.12F, 6, age * 0.07F,
                            INK_R, INK_G, INK_B, 0.66F * (0.4F + 0.6F * t));
                    emitFlatRing(mat, vc, ox, oy + 0.05F, oz, 0.1F, rad * 0.72F, 6, -age * 0.05F,
                            INK_R, INK_G, INK_B, 0.35F * (0.4F + 0.6F * t));
                } else {
                    float fade = 1.0F - t * t;
                    emitFlatRing(mat, vc, ox, oy + 0.05F, oz, 0.2F, rad * (0.95F + 0.45F * easeOut(t)), 24, 0.0F,
                            INK_R, INK_G, INK_B, 0.62F * fade);
                }
            }
            case V4MobVfxPacket.KIND_WD_SEEKING_ORB -> {
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                float nx = dx / d, ny = dy / d, nz = dz / d;
                float[] basis = orthoBasis(nx, ny, nz);
                float fade = 1.0F - t * t;
                emitOrientedRing(mat, vc, ox, oy, oz, basis, 0.85F, 1.35F, 6, age * 0.12F,
                        INK_R, INK_G, INK_B, 0.58F * fade);
                if (age >= 8.0F) {
                    float fp = Mth.clamp((age - 8.0F) / 11.0F, 0.0F, 1.0F);
                    float tailP = Mth.clamp(fp - 0.55F, 0.0F, 1.0F);
                    float x0 = Mth.lerp(tailP, ox, ex), y0 = Mth.lerp(tailP, oy, ey) + 0.95F * 4.0F * tailP * (1.0F - tailP), z0 = Mth.lerp(tailP, oz, ez);
                    float x1 = Mth.lerp(fp, ox, ex), y1 = Mth.lerp(fp, oy, ey) + 0.95F * 4.0F * fp * (1.0F - fp), z1 = Mth.lerp(fp, oz, ez);
                    float sdx = x1 - x0, sdy = y1 - y0, sdz = z1 - z0;
                    float sl = Mth.sqrt(sdx * sdx + sdy * sdy + sdz * sdz);
                    if (sl > 0.08F) {
                        emitVolumetricBeamCylinder(mat, vc, x0, y0, z0, sdx / sl, sdy / sl, sdz / sl, sl,
                                0.12F, 0.42F, 8, INK_R, INK_G, INK_B, 0.54F * fade);
                    }
                }
            }
            case V4MobVfxPacket.KIND_WD_GRAVITY_DRAG -> {
                float rad = (float) Math.max(4.2, fx.tx);
                float cy = oy + 1.85F;
                if (age < 24.0F) {
                    float env = Math.min(1.0F, age / 4.0F);
                    // Swirling obsidian black-hole accretion disc + tilted orbital eclipse rings
                    emitFlatRing(mat, vc, ox, cy, oz, 1.35F, rad * 1.05F, 32, age * 0.08F,
                            INK_R, INK_G, INK_B, 0.58F * env);
                    emitTiltedRing(mat, vc, ox, cy, oz, 2.2F, 2.85F, 0.55F, age * 0.11F, 24,
                            INK_R, INK_G, INK_B, 0.56F * env);
                    emitTiltedRing(mat, vc, ox, cy, oz, 3.2F, 3.75F, -0.62F, -age * 0.09F, 24,
                            INK_R, INK_G, INK_B, 0.52F * env);
                } else {
                    float cp = Mth.clamp((age - 24.0F) / 14.0F, 0.0F, 1.0F);
                    float fade = 1.0F - cp * cp;
                    emitDarkSphere(mat, vc, ox, cy, oz, 1.2F + easeOut(cp) * (rad * 1.35F), 10, 16,
                            INK_R, INK_G, INK_B, 0.46F * fade);
                }
            }
            case V4MobVfxPacket.KIND_WD_ECHO_NOVA -> {
                float maxR = (float) Math.max(14.0, fx.tx);
                float fade = 1.0F - t * t;
                float r = 2.0F + easeOut(t) * maxR;
                emitFlatRing(mat, vc, ox, oy + 0.06F, oz, Math.max(0.4F, r - 1.8F), r + 0.4F, 40, 0.0F,
                        INK_R, INK_G, INK_B, 0.60F * fade);
                emitDarkHemisphere(mat, vc, ox, oy, oz, r * 0.92F, 8, 20,
                        INK_R, INK_G, INK_B, 0.34F * fade);
            }
            default -> {}
        }
    }

    // =========================================================================
    // PASS 3 — ADD_STREAK (8-Sided Volumetric Beams, Double Helices, Pillars, Arcs)
    // =========================================================================

    private static void renderAdditivePass(Matrix4f mat, VertexConsumer vc, Fx fx, Vec3 cam, float age, float t) {
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float ex = (float) (fx.tx - cam.x), ey = (float) (fx.ty - cam.y), ez = (float) (fx.tz - cam.z);

        switch (fx.kind) {
            case V4MobVfxPacket.KIND_WD_ANTIAIR_SONIC -> {
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                float nx = dx / d, ny = dy / d, nz = dz / d;
                float[] basis = orthoBasis(nx, ny, nz);

                if (age < 18.0F) {
                    float cp = age / 18.0F;
                    float pulse = 0.72F + 0.28F * Mth.sin(age * 0.85F);
                    // Dual rotating glowing Sculk-Teal & Void-Violet Runic Jaw Aperture Rings
                    emitOrientedRing(mat, vc, ox, oy, oz, basis, 1.85F * (0.4F + 0.6F * cp), 2.15F * (0.4F + 0.6F * cp),
                            12, age * 0.14F, TEAL_R, TEAL_G, TEAL_B, 0.88F * cp * pulse);
                    emitOrientedRing(mat, vc, ox, oy, oz, basis, 3.05F * (0.5F + 0.5F * cp), 3.32F * (0.5F + 0.5F * cp),
                            6, -age * 0.18F, VOID_R, VOID_G, VOID_B, 0.76F * cp);
                    emitOrientedRing(mat, vc, ox, oy, oz, basis, 0.85F * cp, 1.08F * cp,
                            16, age * 0.22F, SOUL_R, SOUL_G, SOUL_B, 0.92F * cp);
                    // Crisp converging targeting laser beam + spiraling charge threads
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, nx, ny, nz, d,
                            0.08F + 0.14F * cp, 0.12F + 0.22F * cp, 8,
                            TEAL_R, TEAL_G, TEAL_B, 0.42F + 0.42F * cp);
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, nx, ny, nz, d,
                            0.04F + 0.06F * cp, 0.05F + 0.08F * cp, 6,
                            SOUL_R, SOUL_G, SOUL_B, 0.55F + 0.35F * cp);
                    // 3 converging energy threads feeding the jaw core
                    for (int k = 0; k < 3; k++) {
                        float a = age * 0.25F + k * (Mth.TWO_PI / 3.0F);
                        float rOut = 3.5F * (1.0F - 0.35F * cp);
                        float sx = ox + (basis[0] * Mth.cos(a) + basis[3] * Mth.sin(a)) * rOut;
                        float sy = oy + (basis[1] * Mth.cos(a) + basis[4] * Mth.sin(a)) * rOut;
                        float sz = oz + (basis[2] * Mth.cos(a) + basis[5] * Mth.sin(a)) * rOut;
                        emitJaggedArc3D(mat, vc, sx, sy, sz, ox, oy, oz, 0.12F, (int) (age + k * 19),
                                k == 0 ? SOUL_R : TEAL_R, k == 0 ? SOUL_G : TEAL_G, k == 0 ? SOUL_B : TEAL_B, 0.85F * cp);
                    }
                } else {
                    // COLOSSAL VOLUMETRIC 3D ABYSSAL OBLITERATION CANNON!
                    float bp = Mth.clamp((age - 18.0F) / 20.0F, 0.0F, 1.0F);
                    float fade = (1.0F - bp * bp);
                    float len = d + 4.5F;

                    // 3 concentric 8-sided tapered volumetric plasma cylinders (Blazing Soul Core -> Sculk Teal -> Void Violet)
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, nx, ny, nz, len,
                            0.52F * fade + 0.14F, 1.02F * fade + 0.20F, 10,
                            SOUL_R, SOUL_G, SOUL_B, 0.98F * fade);
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, nx, ny, nz, len,
                            0.88F * fade + 0.22F, 1.65F * fade + 0.32F, 12,
                            TEAL_R, TEAL_G, TEAL_B, 0.72F * fade);
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, nx, ny, nz, len,
                            1.22F * fade + 0.28F, 2.28F * fade + 0.44F, 12,
                            VOID_R, VOID_G, VOID_B, 0.42F * fade);

                    // Twin counter-spiraling 3D double-helix ribbons racing down the beam!
                    emitBeamHelix3D(mat, vc, ox, oy, oz, nx, ny, nz, basis, len,
                            0.85F, 1.95F, 3.5F, 0.34F * fade + 0.08F, age * 0.55F, 32,
                            SOUL_R, SOUL_G, SOUL_B, 0.94F * fade);
                    emitBeamHelix3D(mat, vc, ox, oy, oz, nx, ny, nz, basis, len,
                            1.05F, 2.25F, 3.0F, 0.38F * fade + 0.10F, -age * 0.48F + Mth.PI, 32,
                            TEAL_R, TEAL_G, TEAL_B, 0.86F * fade);

                    // 7 expanding 3D sonic compression torus rings firing along the beam axis!
                    for (int i = 0; i < 7; i++) {
                        float rp = (bp * 1.45F + i / 7.0F) % 1.0F;
                        float dist = 0.8F + rp * (len - 1.0F);
                        float ringR = 0.95F + rp * 2.15F;
                        float aRing = Mth.sin(rp * Mth.PI) * fade * 0.88F;
                        float cx = ox + nx * dist, cy = oy + ny * dist, cz = oz + nz * dist;
                        emitOrientedRing(mat, vc, cx, cy, cz, basis, ringR, ringR + 0.32F, 18, age * 0.2F + i,
                                i % 2 == 0 ? SOUL_R : TEAL_R, i % 2 == 0 ? SOUL_G : TEAL_G,
                                i % 2 == 0 ? SOUL_B : TEAL_B, aRing);
                    }

                    // Jaw recoil sigil + 3-axis detonation starburst & lightning arcs at target impact!
                    float muzzleR = 2.4F + easeOut(bp) * 2.6F;
                    emitOrientedRing(mat, vc, ox + nx * 0.4F, oy + ny * 0.4F, oz + nz * 0.4F, basis,
                            muzzleR - 0.35F, muzzleR, 18, age * 0.12F, TEAL_R, TEAL_G, TEAL_B, 0.82F * fade);

                    float impactR = 1.4F + easeOut(bp) * 4.2F;
                    emitFlatRing(mat, vc, ex, ey, ez, impactR - 0.55F, impactR, 28, age * 0.15F,
                            SOUL_R, SOUL_G, SOUL_B, 0.90F * fade);
                    emitTiltedRing(mat, vc, ex, ey, ez, impactR * 0.78F, impactR * 0.98F, 0.75F, age * 0.22F, 24,
                            TEAL_R, TEAL_G, TEAL_B, 0.84F * fade);
                    emitTiltedRing(mat, vc, ex, ey, ez, impactR * 0.65F, impactR * 0.85F, -0.75F, -age * 0.22F, 24,
                            VOID_R, VOID_G, VOID_B, 0.72F * fade);
                    for (int k = 0; k < 4; k++) {
                        float a = k * Mth.HALF_PI + bp * 1.4F;
                        float lx = ex + (basis[0] * Mth.cos(a) + basis[3] * Mth.sin(a)) * impactR;
                        float ly = ey + (basis[1] * Mth.cos(a) + basis[4] * Mth.sin(a)) * impactR;
                        float lz = ez + (basis[2] * Mth.cos(a) + basis[5] * Mth.sin(a)) * impactR;
                        emitJaggedArc3D(mat, vc, ex, ey, ez, lx, ly, lz, 0.18F * fade, (int) (age + k * 23),
                                SOUL_R, SOUL_G, SOUL_B, 0.88F * fade);
                    }
                }
            }
            case V4MobVfxPacket.KIND_WD_BURROW_ERUPTION -> {
                float rad = (float) Math.max(2.4, fx.tx);
                if (fx.ty < 0.5) {
                    // Warning hex seal filling up + ascending cyan energy column
                    float pulse = 0.65F + 0.35F * t;
                    emitFlatRing(mat, vc, ox, oy + 0.08F, oz, rad * 0.82F, rad, 6, age * 0.07F,
                            TEAL_R, TEAL_G, TEAL_B, 0.85F * pulse);
                    emitFlatRing(mat, vc, ox, oy + 0.10F, oz, Math.max(0.1F, rad * t - 0.35F), Math.max(0.25F, rad * t),
                            18, 0.0F, SOUL_R, SOUL_G, SOUL_B, 0.82F * pulse);
                    emitVerticalPillar(mat, vc, ox, oy, oz, 10.5F * t, 0.28F + 0.45F * t, 10,
                            TEAL_R, TEAL_G, TEAL_B, 0.32F * pulse);
                } else {
                    // Cataclysmic 18m sky pillar + twin shock rings + 4 sculk lightning arcs!
                    float fade = 1.0F - t * t;
                    float pillarH = 18.0F * easeOut(Math.min(1.0F, t * 3.0F));
                    emitVerticalPillar(mat, vc, ox, oy, oz, pillarH, 0.55F * fade + 0.15F, 10,
                            SOUL_R, SOUL_G, SOUL_B, 0.72F * fade);
                    emitVerticalPillar(mat, vc, ox, oy, oz, pillarH * 0.92F, 1.35F * fade + 0.30F, 12,
                            TEAL_R, TEAL_G, TEAL_B, 0.38F * fade);
                    emitVerticalPillar(mat, vc, ox, oy, oz, pillarH * 0.84F, 2.10F * fade + 0.40F, 12,
                            VOID_R, VOID_G, VOID_B, 0.22F * fade);

                    float r1 = rad * (0.45F + 1.05F * easeOut(t));
                    emitFlatRing(mat, vc, ox, oy + 0.12F, oz, Math.max(0.2F, r1 - 0.75F), r1, 32, 0.0F,
                            TEAL_R, TEAL_G, TEAL_B, 0.92F * fade);
                    emitFlatRing(mat, vc, ox, oy + 0.35F, oz, Math.max(0.2F, r1 * 0.72F - 0.35F), r1 * 0.72F, 28, 0.0F,
                            SOUL_R, SOUL_G, SOUL_B, 0.86F * fade);

                    for (int k = 0; k < 4; k++) {
                        float a = k * Mth.HALF_PI + age * 0.06F;
                        emitJaggedArc3D(mat, vc, ox, oy + 7.5F * fade, oz,
                                ox + Mth.cos(a) * r1 * 0.85F, oy + 0.3F, oz + Mth.sin(a) * r1 * 0.85F,
                                0.18F * fade, (int) (fx.startTick + k * 17 + age),
                                TEAL_R, TEAL_G, TEAL_B, 0.84F * fade);
                    }
                }
            }
            case V4MobVfxPacket.KIND_WD_SEEKING_ORB -> {
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                float nx = dx / d, ny = dy / d, nz = dz / d;
                float[] basis = orthoBasis(nx, ny, nz);
                float fade = 1.0F - t * t;

                // Glowing hex launch sigil behind the Abyssal Void Spear
                emitOrientedRing(mat, vc, ox, oy, oz, basis, 0.95F, 1.25F, 6, age * 0.16F,
                        TEAL_R, TEAL_G, TEAL_B, 0.82F * fade);
                if (age >= 8.0F) {
                    float fp = Mth.clamp((age - 8.0F) / 11.0F, 0.0F, 1.0F);
                    float tailP = Mth.clamp(fp - 0.65F, 0.0F, 1.0F);
                    for (int i = 0; i < 6; i++) {
                        float u0 = Mth.lerp(i / 6.0F, tailP, fp);
                        float u1 = Mth.lerp((i + 1) / 6.0F, tailP, fp);
                        float x0 = Mth.lerp(u0, ox, ex), y0 = Mth.lerp(u0, oy, ey) + 0.95F * 4.0F * u0 * (1.0F - u0), z0 = Mth.lerp(u0, oz, ez);
                        float x1 = Mth.lerp(u1, ox, ex), y1 = Mth.lerp(u1, oy, ey) + 0.95F * 4.0F * u1 * (1.0F - u1), z1 = Mth.lerp(u1, oz, ez);
                        float sdx = x1 - x0, sdy = y1 - y0, sdz = z1 - z0;
                        float sl = Mth.sqrt(sdx * sdx + sdy * sdy + sdz * sdz);
                        if (sl > 0.05F) {
                            float frac = (i + 1) / 6.0F;
                            emitVolumetricBeamCylinder(mat, vc, x0, y0, z0, sdx / sl, sdy / sl, sdz / sl, sl,
                                    0.12F * frac, 0.24F * frac, 6, TEAL_R, TEAL_G, TEAL_B, 0.78F * fade * frac);
                            emitVolumetricBeamCylinder(mat, vc, x0, y0, z0, sdx / sl, sdy / sl, sdz / sl, sl,
                                    0.05F * frac, 0.10F * frac, 6, SOUL_R, SOUL_G, SOUL_B, 0.90F * fade * frac);
                        }
                    }
                    // Impact starburst when spear hits target
                    if (age >= 18.0F) {
                        float ip = Mth.clamp((age - 18.0F) / 6.0F, 0.0F, 1.0F);
                        float iFade = 1.0F - ip * ip;
                        float ir = 0.6F + easeOut(ip) * 2.8F;
                        emitFlatRing(mat, vc, ex, ey, ez, Math.max(0.1F, ir - 0.45F), ir, 24, age * 0.2F,
                                SOUL_R, SOUL_G, SOUL_B, 0.92F * iFade);
                        emitTiltedRing(mat, vc, ex, ey, ez, ir * 0.75F, ir, 0.85F, -age * 0.25F, 20,
                                TEAL_R, TEAL_G, TEAL_B, 0.85F * iFade);
                    }
                }
            }
            case V4MobVfxPacket.KIND_WD_GRAVITY_DRAG -> {
                float rad = (float) Math.max(4.2, fx.tx);
                float cy = oy + 1.85F;
                if (age < 24.0F) {
                    float env = Math.min(1.0F, age / 4.0F);
                    // Blinding cyan-white Event Horizon photon ring + dual tilted void rings
                    emitFlatRing(mat, vc, ox, cy, oz, 1.25F, 1.65F, 32, age * 0.18F,
                            SOUL_R, SOUL_G, SOUL_B, 0.94F * env);
                    emitTiltedRing(mat, vc, ox, cy, oz, 2.35F, 2.65F, 0.55F, age * 0.14F, 28,
                            TEAL_R, TEAL_G, TEAL_B, 0.84F * env);
                    emitTiltedRing(mat, vc, ox, cy, oz, 3.35F, 3.65F, -0.62F, -age * 0.12F, 28,
                            VOID_R, VOID_G, VOID_B, 0.78F * env);

                    // Contracting inward gravity suction rings!
                    for (int k = 0; k < 2; k++) {
                        float pull = 1.0F - (((age * 0.10F) + k * 0.5F) % 1.0F);
                        float pr = 1.35F + rad * pull;
                        emitFlatRing(mat, vc, ox, cy + (pull - 0.5F) * 2.4F, oz, Math.max(0.2F, pr - 0.42F), pr, 28, 0.0F,
                                k == 0 ? TEAL_R : VOID_R, k == 0 ? TEAL_G : VOID_G, k == 0 ? TEAL_B : VOID_B,
                                0.82F * env * (1.0F - pull));
                    }
                    // 4 vertical spiraling suction ribbons feeding the black hole
                    for (int s = 0; s < 4; s++) {
                        float baseA = age * 0.22F + s * Mth.HALF_PI;
                        emitVerticalHelix(mat, vc, ox, oy - 0.5F, oz, 5.2F, rad * 0.95F, 1.25F, 1.6F, 0.24F, baseA, 20,
                                s % 2 == 0 ? TEAL_R : VOID_R, s % 2 == 0 ? TEAL_G : VOID_G, s % 2 == 0 ? TEAL_B : VOID_B,
                                0.72F * env);
                    }
                } else {
                    // Supernova Abyssal Collapse Implosion!
                    float cp = Mth.clamp((age - 24.0F) / 14.0F, 0.0F, 1.0F);
                    float fade = 1.0F - cp * cp;
                    float r = 1.0F + easeOut(cp) * (rad * 1.45F);
                    emitVerticalPillar(mat, vc, ox, oy - 0.5F, oz, 22.0F * easeOut(Math.min(1.0F, cp * 2.8F)),
                            0.75F * fade + 0.15F, 12, SOUL_R, SOUL_G, SOUL_B, 0.80F * fade);
                    emitVerticalPillar(mat, vc, ox, oy - 0.5F, oz, 20.0F * easeOut(Math.min(1.0F, cp * 2.8F)),
                            1.85F * fade + 0.30F, 14, VOID_R, VOID_G, VOID_B, 0.42F * fade);
                    emitFlatRing(mat, vc, ox, cy, oz, Math.max(0.2F, r - 0.85F), r, 36, 0.0F,
                            SOUL_R, SOUL_G, SOUL_B, 0.92F * fade);
                    emitTiltedRing(mat, vc, ox, cy, oz, Math.max(0.2F, r * 0.85F - 0.55F), r * 0.85F, 0.7F, age * 0.2F, 30,
                            TEAL_R, TEAL_G, TEAL_B, 0.86F * fade);
                    for (int k = 0; k < 6; k++) {
                        float a = k * (Mth.TWO_PI / 6.0F) + cp;
                        emitJaggedArc3D(mat, vc, ox, cy, oz,
                                ox + Mth.cos(a) * r, cy + (k % 2 == 0 ? 2.8F : -1.8F), oz + Mth.sin(a) * r,
                                0.22F * fade, (int) (age + k * 29),
                                k % 2 == 0 ? SOUL_R : TEAL_R, k % 2 == 0 ? SOUL_G : TEAL_G, k % 2 == 0 ? SOUL_B : TEAL_B,
                                0.88F * fade);
                    }
                }
            }
            case V4MobVfxPacket.KIND_WD_ECHO_NOVA -> {
                float maxR = (float) Math.max(14.0, fx.tx);
                float fade = 1.0F - t * t;
                float r = 2.4F + easeOut(t) * maxR;

                // Central 26m Abyssal Sovereign Sky Beacon
                emitVerticalPillar(mat, vc, ox, oy, oz, 26.0F * easeOut(Math.min(1.0F, t * 3.0F)),
                        1.05F * fade + 0.20F, 14, SOUL_R, SOUL_G, SOUL_B, 0.76F * fade);
                emitVerticalPillar(mat, vc, ox, oy, oz, 24.0F * easeOut(Math.min(1.0F, t * 3.0F)),
                        2.35F * fade + 0.40F, 16, TEAL_R, TEAL_G, TEAL_B, 0.36F * fade);

                // Expanding Cathedral Horizon Rings (ground + elevated aerial ring + tilted void rings)
                emitFlatRing(mat, vc, ox, oy + 0.16F, oz, Math.max(0.4F, r - 1.25F), r, 44, 0.0F,
                        TEAL_R, TEAL_G, TEAL_B, 0.94F * fade);
                emitFlatRing(mat, vc, ox, oy + 0.45F, oz, Math.max(0.4F, r - 0.55F), r, 44, 0.0F,
                        SOUL_R, SOUL_G, SOUL_B, 0.90F * fade);
                emitFlatRing(mat, vc, ox, oy + 4.5F * easeOut(t), oz, Math.max(0.4F, r * 0.85F - 0.75F), r * 0.85F, 40, age * 0.08F,
                        VOID_R, VOID_G, VOID_B, 0.78F * fade);
                emitTiltedRing(mat, vc, ox, oy + 3.2F, oz, Math.max(0.4F, r * 0.75F - 0.55F), r * 0.75F, 0.48F, age * 0.12F, 36,
                        TEAL_R, TEAL_G, TEAL_B, 0.76F * fade);

                // 8 Towering Jagged Sculk-Lightning Sky Arcs lashing outward & upward (+10m into air!)
                for (int k = 0; k < 8; k++) {
                    float a = k * (Mth.TWO_PI / 8.0F) + age * 0.04F;
                    float arcH = (k % 2 == 0) ? 9.5F : 4.2F;
                    emitJaggedArc3D(mat, vc, ox, oy + 3.6F, oz,
                            ox + Mth.cos(a) * r * 0.95F, oy + arcH, oz + Mth.sin(a) * r * 0.95F,
                            0.26F * fade + 0.06F, (int) (fx.startTick + k * 31 + age),
                            k % 2 == 0 ? SOUL_R : TEAL_R, k % 2 == 0 ? SOUL_G : TEAL_G, k % 2 == 0 ? SOUL_B : TEAL_B,
                            0.90F * fade);
                }
            }
            default -> {}
        }
    }

    // =========================================================================
    // SCULPTED 3D GEOMETRY PRIMITIVES (Pure VertexConsumer, Zero Allocation)
    // =========================================================================

    /**
     * Sculpted 3D Abyssal Dragonbone & Obsidian Void Spear (dark counterpart to Solariel's Golden Lance):
     * 6-sided faceted obsidian shaft + glowing teal collar + winged dark barbs + razor diamond spearhead.
     */
    private static void emitSculptedAbyssalSpear(Matrix4f mat, VertexConsumer vc,
                                                 float tipX, float tipY, float tipZ,
                                                 float dx, float dy, float dz,
                                                 float totalLen, float shaftR, float headW) {
        if (totalLen < 0.15F || shaftR < 0.01F) return;
        float[] b = orthoBasis(dx, dy, dz);
        float rx = b[0], ry = b[1], rz = b[2];
        float ux = b[3], uy = b[4], uz = b[5];

        // Positions backward from tip along -dir
        float headLen = totalLen * 0.34F;
        float collarLen = totalLen * 0.08F;
        float neckX = tipX - dx * headLen, neckY = tipY - dy * headLen, neckZ = tipZ - dz * headLen;
        float colX = neckX - dx * collarLen, colY = neckY - dy * collarLen, colZ = neckZ - dz * collarLen;
        float tailX = tipX - dx * totalLen, tailY = tipY - dy * totalLen, tailZ = tipZ - dz * totalLen;

        // 1) Razor 4-sided glowing Soul-Cyan & Obsidian Diamond Spearhead (tip -> neck)
        for (int i = 0; i < 4; i++) {
            float a0 = i * Mth.HALF_PI, a1 = (i + 1) * Mth.HALF_PI;
            float w0 = (i % 2 == 0) ? headW : headW * 0.52F;
            float w1 = ((i + 1) % 2 == 0) ? headW : headW * 0.52F;
            float c0 = Mth.cos(a0) * w0, s0 = Mth.sin(a0) * w0;
            float c1 = Mth.cos(a1) * w1, s1 = Mth.sin(a1) * w1;
            float nx0 = neckX + rx * c0 + ux * s0, ny0 = neckY + ry * c0 + uy * s0, nz0 = neckZ + rz * c0 + uz * s0;
            float nx1 = neckX + rx * c1 + ux * s1, ny1 = neckY + ry * c1 + uy * s1, nz1 = neckZ + rz * c1 + uz * s1;
            float sh = SHADE_6[i];
            // Front gleaming teal-ice spear blade
            quad(mat, vc, nx0, ny0, nz0, nx1, ny1, nz1, tipX, tipY, tipZ, tipX, tipY, tipZ,
                    TEAL_R * sh * 0.9F + 0.15F, TEAL_G * sh, TEAL_B * sh, 1.0F);
            // Back tapered barb into collar
            quad(mat, vc, nx1, ny1, nz1, nx0, ny0, nz0,
                    colX + rx * (c0 * 0.35F) + ux * (s0 * 0.35F),
                    colY + ry * (c0 * 0.35F) + uy * (s0 * 0.35F),
                    colZ + rz * (c0 * 0.35F) + uz * (s0 * 0.35F),
                    colX + rx * (c1 * 0.35F) + ux * (s1 * 0.35F),
                    colY + ry * (c1 * 0.35F) + uy * (s1 * 0.35F),
                    colZ + rz * (c1 * 0.35F) + uz * (s1 * 0.35F),
                    OBSIDIAN_R * sh, OBSIDIAN_G * sh, OBSIDIAN_B * sh, 1.0F);
        }

        // 2) Winged Abyssal Cross-Barbs projecting outward from collar
        for (int side = -1; side <= 1; side += 2) {
            float wx = rx * side, wy = ry * side, wz = rz * side;
            float barbTipX = colX - dx * (headLen * 0.45F) + wx * (headW * 1.95F);
            float barbTipY = colY - dy * (headLen * 0.45F) + wy * (headW * 1.95F);
            float barbTipZ = colZ - dz * (headLen * 0.45F) + wz * (headW * 1.95F);
            float b0x = neckX + wx * (shaftR * 1.1F), b0y = neckY + wy * (shaftR * 1.1F), b0z = neckZ + wz * (shaftR * 1.1F);
            float b1x = colX - dx * (collarLen * 1.4F) + wx * (shaftR * 1.1F);
            float b1y = colY - dy * (collarLen * 1.4F) + wy * (shaftR * 1.1F);
            float b1z = colZ - dz * (collarLen * 1.4F) + wz * (shaftR * 1.1F);
            quad(mat, vc, b0x, b0y, b0z, b1x, b1y, b1z, barbTipX, barbTipY, barbTipZ, barbTipX, barbTipY, barbTipZ,
                    BASALT_R * 1.2F, BASALT_G * 1.5F, BASALT_B * 1.8F, 1.0F);
        }

        // 3) 6-sided Dark Obsidian Shaft tapering to sharp rear pommel
        for (int i = 0; i < 6; i++) {
            float a0 = i * (Mth.TWO_PI / 6.0F), a1 = (i + 1) * (Mth.TWO_PI / 6.0F);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float sh = SHADE_6[i];
            float p0x = colX + (rx * c0 + ux * s0) * shaftR;
            float p0y = colY + (ry * c0 + uy * s0) * shaftR;
            float p0z = colZ + (rz * c0 + uz * s0) * shaftR;
            float p1x = colX + (rx * c1 + ux * s1) * shaftR;
            float p1y = colY + (ry * c1 + uy * s1) * shaftR;
            float p1z = colZ + (rz * c1 + uz * s1) * shaftR;
            float tR = shaftR * 0.42F;
            float q0x = tailX + (rx * c0 + ux * s0) * tR;
            float q0y = tailY + (ry * c0 + uy * s0) * tR;
            float q0z = tailZ + (rz * c0 + uz * s0) * tR;
            float q1x = tailX + (rx * c1 + ux * s1) * tR;
            float q1y = tailY + (ry * c1 + uy * s1) * tR;
            float q1z = tailZ + (rz * c1 + uz * s1) * tR;
            quad(mat, vc, p0x, p0y, p0z, p1x, p1y, p1z, q1x, q1y, q1z, q0x, q0y, q0z,
                    OBSIDIAN_R * sh * 1.4F, OBSIDIAN_G * sh * 1.6F, OBSIDIAN_B * sh * 2.0F, 1.0F);
        }
    }

    /** Closed 3D faceted obsidian-sculk crystal obelisk (shaft + shoulder + sharp pyramid apex). */
    private static void emitSculptedCrystalSpire(Matrix4f mat, VertexConsumer vc,
                                                 float bx, float by, float bz,
                                                 float dx, float dy, float dz,
                                                 float len, float rad, int sides,
                                                 float r, float g, float b) {
        if (len < 0.08F || rad < 0.03F) return;
        float dl = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        float nx = dx / dl, ny = dy / dl, nz = dz / dl;
        float[] basis = orthoBasis(nx, ny, nz);
        float rx = basis[0], ry = basis[1], rz = basis[2];
        float ux = basis[3], uy = basis[4], uz = basis[5];

        float shH = len * 0.62F;
        float shR = rad * 0.66F;
        float shX = bx + nx * shH, shY = by + ny * shH, shZ = bz + nz * shH;
        float tipX = bx + nx * len, tipY = by + ny * len, tipZ = bz + nz * len;

        for (int i = 0; i < sides; i++) {
            float a0 = i * Mth.TWO_PI / sides, a1 = (i + 1) * Mth.TWO_PI / sides;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float shade = SHADE_6[i % 6];

            float b0x = bx + (rx * c0 + ux * s0) * rad;
            float b0y = by + (ry * c0 + uy * s0) * rad;
            float b0z = bz + (rz * c0 + uz * s0) * rad;
            float b1x = bx + (rx * c1 + ux * s1) * rad;
            float b1y = by + (ry * c1 + uy * s1) * rad;
            float b1z = bz + (rz * c1 + uz * s1) * rad;

            float m0x = shX + (rx * c0 + ux * s0) * shR;
            float m0y = shY + (ry * c0 + uy * s0) * shR;
            float m0z = shZ + (rz * c0 + uz * s0) * shR;
            float m1x = shX + (rx * c1 + ux * s1) * shR;
            float m1y = shY + (ry * c1 + uy * s1) * shR;
            float m1z = shZ + (rz * c1 + uz * s1) * shR;

            quad(mat, vc, b0x, b0y, b0z, b1x, b1y, b1z, m1x, m1y, m1z, m0x, m0y, m0z,
                    r * shade, g * shade, b * shade, 1.0F);
            // Bright crystalline cyan-tinted bevel toward sharp apex
            quad(mat, vc, m0x, m0y, m0z, m1x, m1y, m1z, tipX, tipY, tipZ, tipX, tipY, tipZ,
                    (r + 0.08F) * shade, (g + 0.32F) * shade, (b + 0.38F) * shade, 1.0F);
        }
    }

    /** Faceted 3D opaque octa-crystal sphere for singularity cores & jaw singularities. */
    private static void emitSolidOctaSphere(Matrix4f mat, VertexConsumer vc,
                                            float cx, float cy, float cz, float rad, float spin,
                                            float r, float g, float b) {
        if (rad < 0.04F) return;
        int segs = 8;
        float topY = cy + rad, botY = cy - rad;
        float midR = rad * 0.96F;
        for (int i = 0; i < segs; i++) {
            float a0 = spin + i * Mth.TWO_PI / segs;
            float a1 = spin + (i + 1) * Mth.TWO_PI / segs;
            float x0 = cx + Mth.cos(a0) * midR, z0 = cz + Mth.sin(a0) * midR;
            float x1 = cx + Mth.cos(a1) * midR, z1 = cz + Mth.sin(a1) * midR;
            float sh = SHADE_6[i % 6];
            quad(mat, vc, x0, cy, z0, x1, cy, z1, cx, topY, cz, cx, topY, cz, r * sh, g * sh, b * sh, 1.0F);
            quad(mat, vc, x1, cy, z1, x0, cy, z0, cx, botY, cz, cx, botY, cz, r * sh * 0.8F, g * sh * 0.8F, b * sh * 0.8F, 1.0F);
        }
    }

    /** 3D 8..12-sided volumetric tapered cylinder beam oriented along arbitrary 3D vector (nx, ny, nz). */
    private static void emitVolumetricBeamCylinder(Matrix4f mat, VertexConsumer vc,
                                                   float ox, float oy, float oz,
                                                   float nx, float ny, float nz, float len,
                                                   float r0, float r1, int segs,
                                                   float cr, float cg, float cb, float ca) {
        if (ca <= 0.01F || len <= 0.04F) return;
        float[] basis = orthoBasis(nx, ny, nz);
        float rx = basis[0], ry = basis[1], rz = basis[2];
        float ux = basis[3], uy = basis[4], uz = basis[5];
        float ex = ox + nx * len, ey = oy + ny * len, ez = oz + nz * len;

        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs, a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float dx0 = rx * c0 + ux * s0, dy0 = ry * c0 + uy * s0, dz0 = rz * c0 + uz * s0;
            float dx1 = rx * c1 + ux * s1, dy1 = ry * c1 + uy * s1, dz1 = rz * c1 + uz * s1;
            quad(mat, vc,
                    ox + dx0 * r0, oy + dy0 * r0, oz + dz0 * r0,
                    ox + dx1 * r0, oy + dy1 * r0, oz + dz1 * r0,
                    ex + dx1 * r1, ey + dy1 * r1, ez + dz1 * r1,
                    ex + dx0 * r1, ey + dy0 * r1, ez + dz0 * r1,
                    cr, cg, cb, ca);
        }
    }

    /** 3D spiraling helix ribbon winding around an arbitrary 3D beam axis. */
    private static void emitBeamHelix3D(Matrix4f mat, VertexConsumer vc,
                                        float ox, float oy, float oz,
                                        float nx, float ny, float nz, float[] basis,
                                        float len, float r0, float r1, float turns, float width,
                                        float phase, int segs,
                                        float cr, float cg, float cb, float ca) {
        if (ca <= 0.01F || len <= 0.1F) return;
        float rx = basis[0], ry = basis[1], rz = basis[2];
        float ux = basis[3], uy = basis[4], uz = basis[5];
        float hw = width * 0.5F;
        for (int i = 0; i < segs; i++) {
            float u0 = (float) i / segs, u1 = (float) (i + 1) / segs;
            float a0 = phase + Mth.TWO_PI * turns * u0;
            float a1 = phase + Mth.TWO_PI * turns * u1;
            float rad0 = Mth.lerp(u0, r0, r1), rad1 = Mth.lerp(u1, r0, r1);
            float d0 = len * u0, d1 = len * u1;
            float dir0x = rx * Mth.cos(a0) + ux * Mth.sin(a0);
            float dir0y = ry * Mth.cos(a0) + uy * Mth.sin(a0);
            float dir0z = rz * Mth.cos(a0) + uz * Mth.sin(a0);
            float dir1x = rx * Mth.cos(a1) + ux * Mth.sin(a1);
            float dir1y = ry * Mth.cos(a1) + uy * Mth.sin(a1);
            float dir1z = rz * Mth.cos(a1) + uz * Mth.sin(a1);

            float p0x = ox + nx * d0 + dir0x * rad0, p0y = oy + ny * d0 + dir0y * rad0, p0z = oz + nz * d0 + dir0z * rad0;
            float p1x = ox + nx * d1 + dir1x * rad1, p1y = oy + ny * d1 + dir1y * rad1, p1z = oz + nz * d1 + dir1z * rad1;
            float alpha = ca * Mth.sin(Mth.PI * (u0 + u1) * 0.5F);
            quad(mat, vc,
                    p0x - dir0x * hw, p0y - dir0y * hw, p0z - dir0z * hw,
                    p0x + dir0x * hw, p0y + dir0y * hw, p0z + dir0z * hw,
                    p1x + dir1x * hw, p1y + dir1y * hw, p1z + dir1z * hw,
                    p1x - dir1x * hw, p1y - dir1y * hw, p1z - dir1z * hw,
                    cr, cg, cb, alpha);
        }
    }

    /** Vertical volumetric sky-piercing energy pillar (fades gracefully toward apex). */
    private static void emitVerticalPillar(Matrix4f mat, VertexConsumer vc,
                                           float cx, float yBot, float cz,
                                           float height, float rad, int segs,
                                           float cr, float cg, float cb, float ca) {
        if (ca <= 0.01F || height <= 0.1F) return;
        float yTop = yBot + height;
        float topA = ca * 0.12F;
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs, a1 = (i + 1) * Mth.TWO_PI / segs;
            float x0 = cx + Mth.cos(a0) * rad, z0 = cz + Mth.sin(a0) * rad;
            float x1 = cx + Mth.cos(a1) * rad, z1 = cz + Mth.sin(a1) * rad;
            vc.vertex(mat, x0, yBot, z0).color(cr, cg, cb, ca).endVertex();
            vc.vertex(mat, x1, yBot, z1).color(cr, cg, cb, ca).endVertex();
            vc.vertex(mat, x1, yTop, z1).color(cr, cg, cb, topA).endVertex();
            vc.vertex(mat, x0, yTop, z0).color(cr, cg, cb, topA).endVertex();
        }
    }

    /** Vertical helical vortex ribbon (for Abyssal Singularity suction). */
    private static void emitVerticalHelix(Matrix4f mat, VertexConsumer vc,
                                          float cx, float yBot, float cz,
                                          float height, float rBot, float rTop, float turns, float width,
                                          float phase, int segs,
                                          float cr, float cg, float cb, float ca) {
        if (ca <= 0.01F) return;
        float hw = width * 0.5F;
        for (int i = 0; i < segs; i++) {
            float u0 = (float) i / segs, u1 = (float) (i + 1) / segs;
            float a0 = phase + Mth.TWO_PI * turns * u0;
            float a1 = phase + Mth.TWO_PI * turns * u1;
            float r0 = Mth.lerp(u0, rBot, rTop), r1 = Mth.lerp(u1, rBot, rTop);
            float x0 = cx + Mth.cos(a0) * r0, y0 = yBot + height * u0, z0 = cz + Mth.sin(a0) * r0;
            float x1 = cx + Mth.cos(a1) * r1, y1 = yBot + height * u1, z1 = cz + Mth.sin(a1) * r1;
            float alpha = ca * Mth.sin(Mth.PI * (u0 + u1) * 0.5F);
            quad(mat, vc, x0, y0 - hw, z0, x0, y0 + hw, z0, x1, y1 + hw, z1, x1, y1 - hw, z1, cr, cg, cb, alpha);
        }
    }

    /** Flat horizontal ring/seal with controllable segment count (6 = hex seal, 32 = smooth ring). */
    private static void emitFlatRing(Matrix4f mat, VertexConsumer vc,
                                     float cx, float y, float cz,
                                     float rIn, float rOut, int segs, float spin,
                                     float cr, float cg, float cb, float ca) {
        if (ca <= 0.01F || rOut <= rIn) return;
        for (int i = 0; i < segs; i++) {
            float a0 = spin + i * Mth.TWO_PI / segs;
            float a1 = spin + (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            quad(mat, vc,
                    cx + c0 * rIn, y, cz + s0 * rIn,
                    cx + c0 * rOut, y, cz + s0 * rOut,
                    cx + c1 * rOut, y, cz + s1 * rOut,
                    cx + c1 * rIn, y, cz + s1 * rIn,
                    cr, cg, cb, ca);
        }
    }

    /** Tilted 3D orbital ring (for abyssal eclipse armillaries & detonation rings). */
    private static void emitTiltedRing(Matrix4f mat, VertexConsumer vc,
                                       float cx, float cy, float cz,
                                       float rIn, float rOut, float tiltRad, float spin, int segs,
                                       float cr, float cg, float cb, float ca) {
        if (ca <= 0.01F || rOut <= rIn) return;
        float ct = Mth.cos(tiltRad), st = Mth.sin(tiltRad);
        for (int i = 0; i < segs; i++) {
            float a0 = spin + i * Mth.TWO_PI / segs;
            float a1 = spin + (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            quad(mat, vc,
                    cx + c0 * rIn, cy + s0 * rIn * st, cz + s0 * rIn * ct,
                    cx + c0 * rOut, cy + s0 * rOut * st, cz + s0 * rOut * ct,
                    cx + c1 * rOut, cy + s1 * rOut * st, cz + s1 * rOut * ct,
                    cx + c1 * rIn, cy + s1 * rIn * st, cz + s1 * rIn * ct,
                    cr, cg, cb, ca);
        }
    }

    /** Ring lying in the plane perpendicular to an arbitrary 3D beam axis. */
    private static void emitOrientedRing(Matrix4f mat, VertexConsumer vc,
                                         float cx, float cy, float cz, float[] basis,
                                         float rIn, float rOut, int segs, float spin,
                                         float cr, float cg, float cb, float ca) {
        if (ca <= 0.01F || rOut <= rIn) return;
        float rx = basis[0], ry = basis[1], rz = basis[2];
        float ux = basis[3], uy = basis[4], uz = basis[5];
        for (int i = 0; i < segs; i++) {
            float a0 = spin + i * Mth.TWO_PI / segs;
            float a1 = spin + (i + 1) * Mth.TWO_PI / segs;
            float d0x = rx * Mth.cos(a0) + ux * Mth.sin(a0);
            float d0y = ry * Mth.cos(a0) + uy * Mth.sin(a0);
            float d0z = rz * Mth.cos(a0) + uz * Mth.sin(a0);
            float d1x = rx * Mth.cos(a1) + ux * Mth.sin(a1);
            float d1y = ry * Mth.cos(a1) + uy * Mth.sin(a1);
            float d1z = rz * Mth.cos(a1) + uz * Mth.sin(a1);
            quad(mat, vc,
                    cx + d0x * rIn, cy + d0y * rIn, cz + d0z * rIn,
                    cx + d0x * rOut, cy + d0y * rOut, cz + d0z * rOut,
                    cx + d1x * rOut, cy + d1y * rOut, cz + d1z * rOut,
                    cx + d1x * rIn, cy + d1y * rIn, cz + d1z * rIn,
                    cr, cg, cb, ca);
        }
    }

    /** Jagged 3D volumetric sculk-lightning arc between two 3D points. */
    private static void emitJaggedArc3D(Matrix4f mat, VertexConsumer vc,
                                        float x0, float y0, float z0,
                                        float x1, float y1, float z1,
                                        float radius, int seed,
                                        float cr, float cg, float cb, float ca) {
        if (ca <= 0.01F) return;
        int segs = 7;
        float px = x0, py = y0, pz = z0;
        for (int i = 1; i <= segs; i++) {
            float u = (float) i / segs;
            float jitter = (i == segs) ? 0.0F : 0.65F * Mth.sin(u * Mth.PI);
            float h1 = Mth.sin((seed + i * 31) * 1.9F);
            float h2 = Mth.cos((seed + i * 17) * 2.7F);
            float nx = Mth.lerp(u, x0, x1) + h1 * jitter;
            float ny = Mth.lerp(u, y0, y1) + h2 * jitter * 0.7F;
            float nz = Mth.lerp(u, z0, z1) - h2 * jitter;
            float sdx = nx - px, sdy = ny - py, sdz = nz - pz;
            float sl = Mth.sqrt(sdx * sdx + sdy * sdy + sdz * sdz);
            if (sl > 0.03F) {
                emitVolumetricBeamCylinder(mat, vc, px, py, pz, sdx / sl, sdy / sl, sdz / sl, sl,
                        radius, radius * 0.85F, 5, cr, cg, cb, ca);
            }
            px = nx; py = ny; pz = nz;
        }
    }

    /** Translucent dark sphere shell for impact shadows & abyssal implosion domes. */
    private static void emitDarkSphere(Matrix4f mat, VertexConsumer vc,
                                       float cx, float cy, float cz, float rad, int latBands, int lonBands,
                                       float cr, float cg, float cb, float ca) {
        if (ca <= 0.01F || rad <= 0.05F) return;
        for (int lat = 0; lat < latBands; lat++) {
            float th0 = Mth.PI * lat / latBands;
            float th1 = Mth.PI * (lat + 1) / latBands;
            float y0 = cy + Mth.cos(th0) * rad, y1 = cy + Mth.cos(th1) * rad;
            float r0 = Mth.sin(th0) * rad, r1 = Mth.sin(th1) * rad;
            for (int lon = 0; lon < lonBands; lon++) {
                float ph0 = Mth.TWO_PI * lon / lonBands;
                float ph1 = Mth.TWO_PI * (lon + 1) / lonBands;
                quad(mat, vc,
                        cx + Mth.cos(ph0) * r0, y0, cz + Mth.sin(ph0) * r0,
                        cx + Mth.cos(ph1) * r0, y0, cz + Mth.sin(ph1) * r0,
                        cx + Mth.cos(ph1) * r1, y1, cz + Mth.sin(ph1) * r1,
                        cx + Mth.cos(ph0) * r1, y1, cz + Mth.sin(ph0) * r1,
                        cr, cg, cb, ca);
            }
        }
    }

    /** Translucent dark hemisphere dome grounded at (cx, cy, cz). */
    private static void emitDarkHemisphere(Matrix4f mat, VertexConsumer vc,
                                           float cx, float cy, float cz, float rad, int latBands, int lonBands,
                                           float cr, float cg, float cb, float ca) {
        if (ca <= 0.01F || rad <= 0.05F) return;
        for (int lat = 0; lat < latBands; lat++) {
            float th0 = Mth.HALF_PI * lat / latBands;
            float th1 = Mth.HALF_PI * (lat + 1) / latBands;
            float y0 = cy + Mth.cos(th0) * rad, y1 = cy + Mth.cos(th1) * rad;
            float r0 = Mth.sin(th0) * rad, r1 = Mth.sin(th1) * rad;
            float a = ca * (0.35F + 0.65F * Mth.sin(th0));
            for (int lon = 0; lon < lonBands; lon++) {
                float ph0 = Mth.TWO_PI * lon / lonBands;
                float ph1 = Mth.TWO_PI * (lon + 1) / lonBands;
                quad(mat, vc,
                        cx + Mth.cos(ph0) * r0, y0, cz + Mth.sin(ph0) * r0,
                        cx + Mth.cos(ph1) * r0, y0, cz + Mth.sin(ph1) * r0,
                        cx + Mth.cos(ph1) * r1, y1, cz + Mth.sin(ph1) * r1,
                        cx + Mth.cos(ph0) * r1, y1, cz + Mth.sin(ph0) * r1,
                        cr, cg, cb, a);
            }
        }
    }

    private static float[] orthoBasis(float nx, float ny, float nz) {
        float ax = Math.abs(ny) < 0.92F ? -nz : 1.0F;
        float ay = 0.0F;
        float az = Math.abs(ny) < 0.92F ? nx : 0.0F;
        float al = Mth.sqrt(ax * ax + ay * ay + az * az);
        float rx = ax / al, ry = ay / al, rz = az / al;
        float ux = ny * rz - nz * ry;
        float uy = nz * rx - nx * rz;
        float uz = nx * ry - ny * rx;
        return new float[]{rx, ry, rz, ux, uy, uz};
    }

    private static void quad(Matrix4f mat, VertexConsumer vc,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float r, float g, float b, float a) {
        vc.vertex(mat, x0, y0, z0).color(r, g, b, a).endVertex();
        vc.vertex(mat, x1, y1, z1).color(r, g, b, a).endVertex();
        vc.vertex(mat, x2, y2, z2).color(r, g, b, a).endVertex();
        vc.vertex(mat, x3, y3, z3).color(r, g, b, a).endVertex();
    }

    private static float easeOut(float x) {
        float inv = 1.0F - Mth.clamp(x, 0.0F, 1.0F);
        return 1.0F - inv * inv * inv;
    }
}
