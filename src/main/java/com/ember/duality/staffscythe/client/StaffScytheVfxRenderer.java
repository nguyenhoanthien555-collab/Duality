package com.ember.duality.staffscythe.client;

import com.ember.duality.Duality;
import com.ember.duality.staffscythe.StaffScytheVfxPacket;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Layered dark-core + additive VFX renderer for Equinox Staff-Scythe:
 * <ul>
 *   <li>{@code KIND_ASTRAL_BOLT}: tapered golden ray + diamond star flare + trailing muzzle ring.</li>
 *   <li>{@code KIND_ECLIPSE_REAP}: 160° double-crescent violet-gold razor arc + dark void inner slash + expanding shockwave ticks.</li>
 *   <li>{@code KIND_HARMONIC_SURGE}: counter-rotating Solar/Lunar ground sigil rings + ascending light streaks.</li>
 *   <li>{@code KIND_TRANSFORM_STAFF} / {@code KIND_TRANSFORM_SCYTHE}: concentric eclipse ring + vertical flash.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class StaffScytheVfxRenderer {

    private static final int MAX_ACTIVE = 32;
    private static final double CULL_DIST_SQ = 64.0 * 64.0;
    private static final List<Vfx> ACTIVE = new CopyOnWriteArrayList<>();

    private record Vfx(byte kind, double x, double y, double z, double tx, double ty, double tz,
                       boolean awakened, long startTick, int lifeTicks) {}

    private StaffScytheVfxRenderer() {}

    public static void enqueue(byte kind, double x, double y, double z,
                               double tx, double ty, double tz, boolean awakened) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.remove(0);
        int life = switch (kind) {
            case StaffScytheVfxPacket.KIND_ASTRAL_BOLT -> 10;
            case StaffScytheVfxPacket.KIND_ECLIPSE_REAP -> 12;
            case StaffScytheVfxPacket.KIND_HARMONIC_SURGE -> 26;
            default -> 14;
        };
        ACTIVE.add(new Vfx(kind, x, y, z, tx, ty, tz, awakened, mc.level.getGameTime(), life));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        float partial = event.getPartialTick();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        PoseStack pose = event.getPoseStack();

        // Prune expired / invalid-age effects and distance-cull before both passes
        List<Vfx> visible = new ArrayList<>(ACTIVE.size());
        for (Vfx v : ACTIVE) {
            float age = (now - v.startTick) + partial;
            if (age < 0.0F || age >= v.lifeTicks) {
                ACTIVE.remove(v);
                continue;
            }
            double dx = v.x - cam.x;
            double dy = v.y - cam.y;
            double dz = v.z - cam.z;
            if (dx * dx + dy * dy + dz * dz > CULL_DIST_SQ) {
                continue;
            }
            visible.add(v);
        }
        if (visible.isEmpty()) return;

        RenderSystem.enableBlend();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        try {
            // PASS 1: Dark-core alpha-blended void silhouette layer (gives crisp contrast in daylight)
            RenderSystem.defaultBlendFunc();
            for (Vfx v : visible) {
                float t = Mth.clamp(((now - v.startTick) + partial) / v.lifeTicks, 0.0F, 1.0F);
                float fade = (1.0F - t) * (1.0F - t * 0.25F);
                if (v.kind != StaffScytheVfxPacket.KIND_ECLIPSE_REAP
                        && v.kind != StaffScytheVfxPacket.KIND_HARMONIC_SURGE
                        && v.kind != StaffScytheVfxPacket.KIND_TRANSFORM_SCYTHE) {
                    continue;
                }
                pose.pushPose();
                BufferBuilder buf = Tesselator.getInstance().getBuilder();
                try {
                    pose.translate(v.x - cam.x, v.y - cam.y, v.z - cam.z);
                    Matrix4f mat = pose.last().pose();
                    buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

                    switch (v.kind) {
                        case StaffScytheVfxPacket.KIND_ECLIPSE_REAP -> {
                            float spanDist = (float) Math.hypot(v.tx - v.x, v.tz - v.z);
                            float scale = Mth.clamp(spanDist / 4.0F, 0.56F, 1.15F);
                            float yaw = (float) Math.atan2(v.tz - v.z, v.tx - v.x);
                            float rVoid = (2.25F + t * 1.95F) * scale;
                            emitCrescentArc(buf, mat, yaw, rVoid, 160.0F, 0.14F, 0.52F * scale,
                                    14, 6, 28, (int) (fade * 215));
                        }
                        case StaffScytheVfxPacket.KIND_HARMONIC_SURGE -> {
                            float r = 0.55F + t * 1.85F;
                            emitRing(buf, mat, Math.max(0.15F, r - 0.35F), r + 0.35F, 0.04F,
                                    18, 10, 32, (int) (fade * 145));
                        }
                        case StaffScytheVfxPacket.KIND_TRANSFORM_SCYTHE -> {
                            float r = 0.38F + t * 1.45F;
                            emitRing(buf, mat, Math.max(0.12F, r - 0.24F), r + 0.24F, 0.0F,
                                    14, 6, 26, (int) (fade * 185));
                        }
                        default -> {}
                    }
                } finally {
                    if (buf.building()) {
                        Tesselator.getInstance().end();
                    }
                    pose.popPose();
                }
            }

            // PASS 2: Additive luminous energy pass
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            for (Vfx v : visible) {
                float t = Mth.clamp(((now - v.startTick) + partial) / v.lifeTicks, 0.0F, 1.0F);
                float a = (1.0F - t) * (v.awakened ? 0.80F : 0.72F);

                pose.pushPose();
                BufferBuilder buf = Tesselator.getInstance().getBuilder();
                try {
                    pose.translate(v.x - cam.x, v.y - cam.y, v.z - cam.z);
                    Matrix4f mat = pose.last().pose();
                    buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

                    switch (v.kind) {
                        case StaffScytheVfxPacket.KIND_ASTRAL_BOLT -> {
                            float dx = (float) (v.tx - v.x);
                            float dy = (float) (v.ty - v.y);
                            float dz = (float) (v.tz - v.z);
                            float wCore = 0.065F * (1.0F - t * 0.55F);
                            float wHalo = 0.16F * (1.0F - t * 0.45F);
                            // Tapered golden outer halo + white-gold inner beam
                            emitTaperedBeam(buf, mat, dx, dy, dz, wHalo, 255, 198, 78, (int) (a * 175));
                            emitTaperedBeam(buf, mat, dx, dy, dz, wCore, 255, 250, 214, (int) (a * 255));
                            // Diamond star flare at muzzle and impact point
                            float flareR = (0.34F + t * 0.28F) * (1.0F - t * 0.35F);
                            emitDiamondStar(buf, mat, 0.0F, 0.0F, 0.0F, flareR * 0.78F, 255, 234, 148, (int) (a * 235));
                            emitDiamondStar(buf, mat, dx, dy, dz, flareR * 1.25F, 255, 244, 186, (int) (a * 250));
                            // Trailing muzzle ring perpendicular to shot direction
                            float ringR = 0.16F + t * 0.55F;
                            emitOrientedRing(buf, mat, dx, dy, dz, 0.35F, ringR, ringR + 0.12F,
                                    255, 212, 98, (int) (a * 215));
                        }
                        case StaffScytheVfxPacket.KIND_ECLIPSE_REAP -> {
                            float spanDist = (float) Math.hypot(v.tx - v.x, v.tz - v.z);
                            float scale = Mth.clamp(spanDist / 4.0F, 0.56F, 1.15F);
                            float yaw = (float) Math.atan2(v.tz - v.z, v.tx - v.x);
                            float rOuter = (2.85F + t * 2.25F) * scale;
                            float rInner = (2.35F + t * 1.95F) * scale;
                            // Double-crescent violet-silver + burnished-gold razor arcs
                            emitCrescentArc(buf, mat, yaw, rOuter, 160.0F, 0.22F, 0.58F * scale,
                                    186, 108, 255, (int) (a * 255));
                            emitCrescentArc(buf, mat, yaw, rOuter + 0.14F * scale, 152.0F, 0.24F, 0.22F * scale,
                                    244, 230, 255, (int) (a * 235));
                            emitCrescentArc(buf, mat, yaw, rInner, 144.0F, 0.06F, 0.32F * scale,
                                    252, 206, 92, (int) (a * 220));
                            // Expanding radial shockwave ticks along the 160 deg sweep
                            emitShockwaveTicks(buf, mat, yaw, rOuter + 0.15F * scale, 160.0F, 0.18F,
                                    0.55F * scale * (0.4F + t * 0.9F), 10,
                                    228, 178, 255, (int) (a * 220));
                        }
                        case StaffScytheVfxPacket.KIND_HARMONIC_SURGE -> {
                            float rSolar = 0.65F + t * 2.05F;
                            float rLunar = 0.48F + t * 1.65F;
                            // Counter-rotating Solar (gold) & Lunar (violet) ground sigil rings
                            emitSigilRing(buf, mat, rSolar, rSolar + 0.24F, 0.08F, t * 2.4F, 8,
                                    255, 212, 92, (int) (a * 245));
                            emitSigilRing(buf, mat, rLunar, rLunar + 0.20F, 0.26F, -t * 3.0F, 8,
                                    184, 106, 255, (int) (a * 230));
                            // Ascending alternating gold/violet light streaks
                            emitAscendingStreaks(buf, mat, t, rLunar * 0.85F, 12, a);
                        }
                        case StaffScytheVfxPacket.KIND_TRANSFORM_STAFF -> {
                            float r1 = 0.38F + t * 1.55F;
                            float r2 = 0.22F + t * 1.05F;
                            emitRing(buf, mat, r1, r1 + 0.20F, 0.0F, 255, 214, 96, (int) (a * 240));
                            emitRing(buf, mat, r2, r2 + 0.14F, 0.18F, 255, 248, 200, (int) (a * 220));
                            emitVerticalFlash(buf, mat, 0.18F * (1.0F - t * 0.65F), 1.9F + t * 0.8F,
                                    255, 234, 146, (int) (a * 240));
                        }
                        default -> {
                            float r1 = 0.38F + t * 1.55F;
                            float r2 = 0.22F + t * 1.05F;
                            emitRing(buf, mat, r1, r1 + 0.20F, 0.0F, 182, 102, 255, (int) (a * 240));
                            emitRing(buf, mat, r2, r2 + 0.14F, 0.18F, 252, 206, 98, (int) (a * 215));
                            emitVerticalFlash(buf, mat, 0.18F * (1.0F - t * 0.65F), 1.9F + t * 0.8F,
                                    204, 140, 255, (int) (a * 235));
                        }
                    }
                } finally {
                    if (buf.building()) {
                        Tesselator.getInstance().end();
                    }
                    pose.popPose();
                }
            }
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    private static void emitTaperedBeam(BufferBuilder buf, Matrix4f mat, float dx, float dy, float dz, float hw,
                                        int r, int g, int b, int a) {
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0e-4F) return;
        float nx = dx / len, ny = dy / len, nz = dz / len;
        // Orthonormal basis perpendicular to beam axis
        float ux = Math.abs(ny) < 0.9F ? 0.0F : 1.0F;
        float uy = Math.abs(ny) < 0.9F ? 1.0F : 0.0F;
        float uz = 0.0F;
        float rx = ny * uz - nz * uy;
        float ry = nz * ux - nx * uz;
        float rz = nx * uy - ny * ux;
        float rl = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (rl < 1.0e-4F) return;
        rx /= rl; ry /= rl; rz /= rl;
        float bx = ry * nz - rz * ny;
        float by = rz * nx - rx * nz;
        float bz = rx * ny - ry * nx;

        // 2 crossed planes tapering cleanly to a bright tip
        float tip = hw * 0.28F;
        emitBeamPlane(buf, mat, dx, dy, dz, rx * hw, ry * hw, rz * hw, rx * tip, ry * tip, rz * tip, r, g, b, a);
        emitBeamPlane(buf, mat, dx, dy, dz, bx * hw, by * hw, bz * hw, bx * tip, by * tip, bz * tip, r, g, b, a);
    }

    private static void emitBeamPlane(BufferBuilder buf, Matrix4f mat, float dx, float dy, float dz,
                                      float ox, float oy, float oz, float tx, float ty, float tz,
                                      int r, int g, int b, int a) {
        buf.vertex(mat, -ox, -oy, -oz).color(r, g, b, a).endVertex();
        buf.vertex(mat, ox, oy, oz).color(r, g, b, a).endVertex();
        buf.vertex(mat, dx + tx, dy + ty, dz + tz).color(255, 255, 240, a / 3).endVertex();
        buf.vertex(mat, dx - tx, dy - ty, dz - tz).color(255, 255, 240, a / 3).endVertex();
    }

    private static void emitDiamondStar(BufferBuilder buf, Matrix4f mat, float cx, float cy, float cz, float rad,
                                        int r, int g, int b, int a) {
        float w = rad * 0.22F;
        // 3 axial crossed diamond spikes (X, Y, Z)
        emitSpikeQuad(buf, mat, cx, cy, cz, rad, 0, 0, 0, w, 0, r, g, b, a);
        emitSpikeQuad(buf, mat, cx, cy, cz, 0, rad, 0, w, 0, 0, r, g, b, a);
        emitSpikeQuad(buf, mat, cx, cy, cz, 0, 0, rad, 0, w, 0, r, g, b, a);
    }

    private static void emitSpikeQuad(BufferBuilder buf, Matrix4f mat, float cx, float cy, float cz,
                                      float ax, float ay, float az, float wx, float wy, float wz,
                                      int r, int g, int b, int a) {
        buf.vertex(mat, cx - ax, cy - ay, cz - az).color(r, g, b, 0).endVertex();
        buf.vertex(mat, cx + wx, cy + wy, cz + wz).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx + ax, cy + ay, cz + az).color(r, g, b, 0).endVertex();
        buf.vertex(mat, cx - wx, cy - wy, cz - wz).color(r, g, b, a).endVertex();
    }

    private static void emitOrientedRing(BufferBuilder buf, Matrix4f mat, float dx, float dy, float dz,
                                         float distAlong, float inner, float outer,
                                         int r, int g, int b, int a) {
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0e-4F) return;
        float nx = dx / len, ny = dy / len, nz = dz / len;
        float cx = nx * distAlong, cy = ny * distAlong, cz = nz * distAlong;
        float ux = Math.abs(ny) < 0.9F ? 0.0F : 1.0F;
        float uy = Math.abs(ny) < 0.9F ? 1.0F : 0.0F;
        float uz = 0.0F;
        float rx = ny * uz - nz * uy;
        float ry = nz * ux - nx * uz;
        float rz = nx * uy - ny * ux;
        float rl = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (rl < 1.0e-4F) return;
        rx /= rl; ry /= rl; rz /= rl;
        float bx = ry * nz - rz * ny;
        float by = rz * nx - rx * nz;
        float bz = rx * ny - ry * nx;

        int segs = 18;
        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs;
            double a1 = (i + 1) * Math.PI * 2.0 / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float d0x = rx * c0 + bx * s0, d0y = ry * c0 + by * s0, d0z = rz * c0 + bz * s0;
            float d1x = rx * c1 + bx * s1, d1y = ry * c1 + by * s1, d1z = rz * c1 + bz * s1;
            buf.vertex(mat, cx + d0x * inner, cy + d0y * inner, cz + d0z * inner).color(r, g, b, a).endVertex();
            buf.vertex(mat, cx + d0x * outer, cy + d0y * outer, cz + d0z * outer).color(r, g, b, 0).endVertex();
            buf.vertex(mat, cx + d1x * outer, cy + d1y * outer, cz + d1z * outer).color(r, g, b, 0).endVertex();
            buf.vertex(mat, cx + d1x * inner, cy + d1y * inner, cz + d1z * inner).color(r, g, b, a).endVertex();
        }
    }

    private static void emitCrescentArc(BufferBuilder buf, Matrix4f mat, float centerYaw, float radius,
                                        float degSpan, float y, float maxHalfWidth,
                                        int r, int g, int b, int a) {
        int segs = 24;
        double half = Math.toRadians(degSpan * 0.5F);
        for (int i = 0; i < segs; i++) {
            float u0 = i / (float) segs;
            float u1 = (i + 1) / (float) segs;
            double a0 = centerYaw - half + u0 * half * 2.0;
            double a1 = centerYaw - half + u1 * half * 2.0;
            float w0 = (float) Math.sin(u0 * Math.PI) * maxHalfWidth;
            float w1 = (float) Math.sin(u1 * Math.PI) * maxHalfWidth;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            buf.vertex(mat, c0 * (radius - w0), y, s0 * (radius - w0)).color(r, g, b, 0).endVertex();
            buf.vertex(mat, c0 * (radius + w0), y, s0 * (radius + w0)).color(r, g, b, a).endVertex();
            buf.vertex(mat, c1 * (radius + w1), y, s1 * (radius + w1)).color(r, g, b, a).endVertex();
            buf.vertex(mat, c1 * (radius - w1), y, s1 * (radius - w1)).color(r, g, b, 0).endVertex();
        }
    }

    private static void emitShockwaveTicks(BufferBuilder buf, Matrix4f mat, float centerYaw, float baseR,
                                           float degSpan, float y, float tickLen, int count,
                                           int r, int g, int b, int a) {
        double half = Math.toRadians(degSpan * 0.5F);
        float hw = 0.055F;
        for (int i = 0; i < count; i++) {
            float u = (i + 0.5F) / count;
            double ang = centerYaw - half + u * half * 2.0;
            float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
            float px = -s * hw, pz = c * hw;
            float r0 = baseR;
            float r1 = baseR + tickLen * (0.65F + 0.35F * (float) Math.sin(u * Math.PI));
            buf.vertex(mat, c * r0 - px, y, s * r0 - pz).color(r, g, b, a).endVertex();
            buf.vertex(mat, c * r0 + px, y, s * r0 + pz).color(r, g, b, a).endVertex();
            buf.vertex(mat, c * r1 + px * 0.2F, y + 0.04F, s * r1 + pz * 0.2F).color(r, g, b, 0).endVertex();
            buf.vertex(mat, c * r1 - px * 0.2F, y + 0.04F, s * r1 - pz * 0.2F).color(r, g, b, 0).endVertex();
        }
    }

    private static void emitSigilRing(BufferBuilder buf, Matrix4f mat, float inner, float outer, float y,
                                      float rotOffset, int ticks, int r, int g, int b, int a) {
        emitRing(buf, mat, inner, outer, y, r, g, b, a);
        // Geometric sigil cardinal/diagonal rune ticks
        float hw = 0.045F;
        for (int i = 0; i < ticks; i++) {
            double ang = rotOffset + i * Math.PI * 2.0 / ticks;
            float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
            float px = -s * hw, pz = c * hw;
            float r0 = inner * 0.72F;
            float r1 = outer + 0.28F;
            buf.vertex(mat, c * r0 - px, y + 0.01F, s * r0 - pz).color(r, g, b, 0).endVertex();
            buf.vertex(mat, c * r0 + px, y + 0.01F, s * r0 + pz).color(r, g, b, 0).endVertex();
            buf.vertex(mat, c * r1 + px, y + 0.01F, s * r1 + pz).color(r, g, b, a).endVertex();
            buf.vertex(mat, c * r1 - px, y + 0.01F, s * r1 - pz).color(r, g, b, a).endVertex();
        }
    }

    private static void emitAscendingStreaks(BufferBuilder buf, Matrix4f mat, float t, float radius,
                                             int count, float alpha) {
        float hw = 0.045F;
        for (int i = 0; i < count; i++) {
            double ang = i * Math.PI * 2.0 / count + t * (i % 2 == 0 ? 0.9 : -0.9);
            float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
            float cx = c * radius, cz = s * radius;
            float y0 = t * (1.2F + (i % 3) * 0.45F);
            float y1 = y0 + 0.85F * (1.0F - t * 0.45F);
            boolean solar = (i % 2 == 0);
            int r = solar ? 255 : 196;
            int g = solar ? 218 : 124;
            int b = solar ? 104 : 255;
            int a = (int) (alpha * 225);
            buf.vertex(mat, cx - hw, y0, cz).color(r, g, b, 0).endVertex();
            buf.vertex(mat, cx + hw, y0, cz).color(r, g, b, 0).endVertex();
            buf.vertex(mat, cx + hw * 0.4F, y1, cz).color(r, g, b, a).endVertex();
            buf.vertex(mat, cx - hw * 0.4F, y1, cz).color(r, g, b, a).endVertex();

            buf.vertex(mat, cx, y0, cz - hw).color(r, g, b, 0).endVertex();
            buf.vertex(mat, cx, y0, cz + hw).color(r, g, b, 0).endVertex();
            buf.vertex(mat, cx, y1, cz + hw * 0.4F).color(r, g, b, a).endVertex();
            buf.vertex(mat, cx, y1, cz - hw * 0.4F).color(r, g, b, a).endVertex();
        }
    }

    private static void emitVerticalFlash(BufferBuilder buf, Matrix4f mat, float hw, float halfHeight,
                                          int r, int g, int b, int a) {
        buf.vertex(mat, -hw, -halfHeight * 0.4F, 0).color(r, g, b, 0).endVertex();
        buf.vertex(mat, hw, -halfHeight * 0.4F, 0).color(r, g, b, 0).endVertex();
        buf.vertex(mat, hw, 0.2F, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, -hw, 0.2F, 0).color(r, g, b, a).endVertex();

        buf.vertex(mat, -hw, 0.2F, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, hw, 0.2F, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, hw * 0.2F, halfHeight, 0).color(r, g, b, 0).endVertex();
        buf.vertex(mat, -hw * 0.2F, halfHeight, 0).color(r, g, b, 0).endVertex();

        buf.vertex(mat, 0, -halfHeight * 0.4F, -hw).color(r, g, b, 0).endVertex();
        buf.vertex(mat, 0, -halfHeight * 0.4F, hw).color(r, g, b, 0).endVertex();
        buf.vertex(mat, 0, 0.2F, hw).color(r, g, b, a).endVertex();
        buf.vertex(mat, 0, 0.2F, -hw).color(r, g, b, a).endVertex();

        buf.vertex(mat, 0, 0.2F, -hw).color(r, g, b, a).endVertex();
        buf.vertex(mat, 0, 0.2F, hw).color(r, g, b, a).endVertex();
        buf.vertex(mat, 0, halfHeight, hw * 0.2F).color(r, g, b, 0).endVertex();
        buf.vertex(mat, 0, halfHeight, -hw * 0.2F).color(r, g, b, 0).endVertex();
    }

    private static void emitRing(BufferBuilder buf, Matrix4f mat, float inner, float outer, float y,
                                 int r, int g, int b, int a) {
        int segs = 28;
        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs;
            double a1 = (i + 1) * Math.PI * 2.0 / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            buf.vertex(mat, c0 * inner, y, s0 * inner).color(r, g, b, a).endVertex();
            buf.vertex(mat, c0 * outer, y, s0 * outer).color(r, g, b, 0).endVertex();
            buf.vertex(mat, c1 * outer, y, s1 * outer).color(r, g, b, 0).endVertex();
            buf.vertex(mat, c1 * inner, y, s1 * inner).color(r, g, b, a).endVertex();
        }
    }
}
