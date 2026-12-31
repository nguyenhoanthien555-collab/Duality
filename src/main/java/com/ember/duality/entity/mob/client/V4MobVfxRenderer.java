package com.ember.duality.entity.mob.client;

import com.ember.duality.Duality;
import com.ember.duality.entity.mob.V4MobVfxPacket;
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
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe world-space 3D additive VFX renderer for all 4 v4.1.0 custom mobs
 * (Elemental Wisp, Umbral Stalker, Solar Sentinel, Astral Acolyte) covering all 12 packet kinds.
 * Uses gentle non-blinding alpha-weighted additive blending ({@code SRC_ALPHA, ONE}) and 64-block culling.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class V4MobVfxRenderer {

    private static final int MAX_ACTIVE = 48;
    private static final double CULL_DIST_SQR = 64.0 * 64.0;
    private static final List<Fx> ACTIVE = new CopyOnWriteArrayList<>();

    private record Fx(byte kind, double x, double y, double z,
                      double tx, double ty, double tz,
                      int argb, long startTick, int lifeTicks) {}

    private V4MobVfxRenderer() {}

    public static void enqueue(byte kind, double x, double y, double z,
                               double tx, double ty, double tz, int argb) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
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
            case V4MobVfxPacket.KIND_WISP_BOLT -> 11;
            case V4MobVfxPacket.KIND_WISP_NOVA -> ty < 0.5 ? 12 : 14;
            case V4MobVfxPacket.KIND_STALKER_BLINK -> 14;
            case V4MobVfxPacket.KIND_STALKER_X_SLASH -> 10;
            case V4MobVfxPacket.KIND_STALKER_REND_WAVE -> 11;
            case V4MobVfxPacket.KIND_SENTINEL_WARD -> 12;
            case V4MobVfxPacket.KIND_SENTINEL_SHATTER -> 18;
            case V4MobVfxPacket.KIND_SENTINEL_JOUST -> 18;
            case V4MobVfxPacket.KIND_SENTINEL_BASH -> 12;
            case V4MobVfxPacket.KIND_ACOLYTE_SIGIL -> 18;
            case V4MobVfxPacket.KIND_ACOLYTE_STARFALL -> 28; // 18t telegraph + 10t sky-pillar impact
            case V4MobVfxPacket.KIND_ACOLYTE_WARD_TETHER -> 18;
            default -> 12;
        };
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }

        long now = mc.level.getGameTime();
        float partial = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        try {
            for (Fx fx : ACTIVE) {
                float age = (now - fx.startTick) + partial;
                if (age >= fx.lifeTicks || age < -2.0F) {
                    ACTIVE.remove(fx);
                    continue;
                }
                double dxCam = fx.x - cam.x;
                double dyCam = fx.y - cam.y;
                double dzCam = fx.z - cam.z;
                if (dxCam * dxCam + dyCam * dyCam + dzCam * dzCam > CULL_DIST_SQR) {
                    continue;
                }

                float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
                int r = (fx.argb >> 16) & 0xFF;
                int g = (fx.argb >> 8) & 0xFF;
                int b = fx.argb & 0xFF;

                pose.pushPose();
                BufferBuilder buf = Tesselator.getInstance().getBuilder();
                try {
                    pose.translate(dxCam, dyCam, dzCam);
                    Matrix4f mat = pose.last().pose();
                    buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

                    switch (fx.kind) {
                        case V4MobVfxPacket.KIND_WISP_BOLT -> drawWispBolt(buf, mat, fx, t, r, g, b);
                        case V4MobVfxPacket.KIND_WISP_NOVA -> drawWispNova(buf, mat, fx, t, r, g, b);
                        case V4MobVfxPacket.KIND_STALKER_BLINK -> drawStalkerBlink(buf, mat, fx, t, r, g, b);
                        case V4MobVfxPacket.KIND_STALKER_X_SLASH -> drawStalkerXSlash(buf, mat, fx, t, r, g, b);
                        case V4MobVfxPacket.KIND_STALKER_REND_WAVE -> drawStalkerRendWave(buf, mat, fx, t, r, g, b);
                        case V4MobVfxPacket.KIND_SENTINEL_WARD -> drawSentinelWard(buf, mat, fx, t, r, g, b);
                        case V4MobVfxPacket.KIND_SENTINEL_SHATTER -> drawSentinelShatter(buf, mat, fx, t, r, g, b);
                        case V4MobVfxPacket.KIND_SENTINEL_JOUST -> drawSentinelJoust(buf, mat, fx, t, r, g, b);
                        case V4MobVfxPacket.KIND_SENTINEL_BASH -> drawSentinelBash(buf, mat, fx, t, r, g, b);
                        case V4MobVfxPacket.KIND_ACOLYTE_SIGIL -> drawAcolyteSigil(buf, mat, fx, t, r, g, b);
                        case V4MobVfxPacket.KIND_ACOLYTE_STARFALL -> drawAcolyteStarfall(buf, mat, fx, age, r, g, b);
                        case V4MobVfxPacket.KIND_ACOLYTE_WARD_TETHER -> drawAcolyteWardTether(buf, mat, fx, t, r, g, b);
                        default -> {}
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

    // -------------------------------------------------------------------------
    // 1. Wisp Resonance Orb Bolt: curved elemental arc + glowing orb head
    // -------------------------------------------------------------------------
    private static void drawWispBolt(BufferBuilder buf, Matrix4f mat, Fx fx, float t, int r, int g, int b) {
        float dx = (float) (fx.tx - fx.x);
        float dy = (float) (fx.ty - fx.y);
        float dz = (float) (fx.tz - fx.z);
        float arcHeight = 0.75F;
        float fade = (1.0F - t * 0.75F) * 0.65F;
        int alpha = (int) (fade * 255);

        // Ribbon trail along parabolic arc
        int segs = 12;
        float headT = Mth.clamp(t * 1.45F, 0.0F, 1.0F);
        float tailT = Mth.clamp(headT - 0.55F, 0.0F, 1.0F);
        for (int i = 0; i < segs; i++) {
            float u0 = Mth.lerp((float) i / segs, tailT, headT);
            float u1 = Mth.lerp((float) (i + 1) / segs, tailT, headT);
            float x0 = dx * u0, y0 = dy * u0 + 4.0F * arcHeight * u0 * (1.0F - u0), z0 = dz * u0;
            float x1 = dx * u1, y1 = dy * u1 + 4.0F * arcHeight * u1 * (1.0F - u1), z1 = dz * u1;
            float frac = (float) (i + 1) / segs;
            float hw = 0.05F + 0.11F * frac;
            int a0 = (int) (alpha * ((float) i / segs));
            int a1 = (int) (alpha * frac);
            emitRibbonSegment(buf, mat, x0, y0, z0, x1, y1, z1, hw, r, g, b, a0, a1);
        }

        // Bright orb cross at head position
        float hx = dx * headT;
        float hy = dy * headT + 4.0F * arcHeight * headT * (1.0F - headT);
        float hz = dz * headT;
        float orbR = 0.24F * (1.0F - t * 0.35F);
        emitStarFlare(buf, mat, hx, hy, hz, orbR, Math.min(255, r + 55), Math.min(255, g + 55), Math.min(255, b + 55),
                (int) (0.72F * (1.0F - t * 0.5F) * 255));
    }

    // -------------------------------------------------------------------------
    // 2. Wisp Harmonic Nova: telegraph ring (ty < 0.5) -> expanding shockwave (ty >= 0.5)
    // -------------------------------------------------------------------------
    private static void drawWispNova(BufferBuilder buf, Matrix4f mat, Fx fx, float t, int r, int g, int b) {
        float radius = (float) Math.max(1.5, fx.tx);
        if (fx.ty < 0.5) {
            // Telegraph phase: outer warning ring + contracting gather ring
            float pulse = 0.42F + 0.18F * Mth.sin(t * Mth.PI * 3.0F);
            int a = (int) (pulse * 255);
            emitFlatRing(buf, mat, radius - 0.18F, radius, -0.38F, 32, r, g, b, a, a / 3);
            float inner = radius * (1.0F - t * 0.85F);
            emitFlatRing(buf, mat, Math.max(0.15F, inner - 0.15F), inner, -0.32F, 24,
                    Math.min(255, r + 40), Math.min(255, g + 40), Math.min(255, b + 40), (int) (0.5F * 255), 0);
        } else {
            // Burst phase: expanding elemental shockwave ring + radial vertical fins
            float ease = easeOut(t);
            float fade = (1.0F - t) * 0.68F;
            int a = (int) (fade * 255);
            float curR = 0.4F + radius * ease;
            emitFlatRing(buf, mat, Math.max(0.1F, curR - 0.45F), curR, -0.25F, 32, r, g, b, a, a / 4);
            emitFlatRing(buf, mat, Math.max(0.1F, curR * 0.82F - 0.2F), curR * 0.82F, 0.2F * ease, 28,
                    Math.min(255, r + 50), Math.min(255, g + 50), Math.min(255, b + 50), (int) (a * 0.8F), 0);
            // 8 vertical energy fins radiating outward
            int fins = 8;
            for (int i = 0; i < fins; i++) {
                float ang = i * Mth.TWO_PI / fins + t * 0.5F;
                float c = Mth.cos(ang), s = Mth.sin(ang);
                float rIn = curR * 0.65F;
                float rOut = curR;
                float h = 0.55F * (1.0F - t * 0.6F);
                buf.vertex(mat, c * rIn, -h * 0.5F, s * rIn).color(r, g, b, 0).endVertex();
                buf.vertex(mat, c * rOut, -h, s * rOut).color(r, g, b, a).endVertex();
                buf.vertex(mat, c * rOut, h, s * rOut).color(r, g, b, a).endVertex();
                buf.vertex(mat, c * rIn, h * 0.5F, s * rIn).color(r, g, b, 0).endVertex();
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3. Stalker Shadowstep Blink: twin vertical violet rift rings + shadow streak
    // -------------------------------------------------------------------------
    private static void drawStalkerBlink(BufferBuilder buf, Matrix4f mat, Fx fx, float t, int r, int g, int b) {
        float dx = (float) (fx.tx - fx.x);
        float dy = (float) (fx.ty - fx.y);
        float dz = (float) (fx.tz - fx.z);
        float fade = (1.0F - t) * 0.65F;
        int a = (int) (fade * 255);

        // Departure vertical rift ring (shrinking)
        float depScale = 1.0F - t * 0.55F;
        emitVerticalRing(buf, mat, 0.0F, 0.0F, 0.0F, 0.55F * depScale, 0.95F * depScale, 20, r, g, b, a);
        // Arrival vertical rift ring (expanding)
        float arrScale = 0.45F + easeOut(t) * 0.85F;
        emitVerticalRing(buf, mat, dx, dy, dz, 0.65F * arrScale, 1.15F * arrScale, 24,
                Math.min(255, r + 35), Math.min(255, g + 25), 255, a);
        // Thin shadow streak linking departure and arrival
        emitRibbonSegment(buf, mat, 0, 0, 0, dx, dy, dz, 0.14F * (1.0F - t), r, g, b, a / 2, a);
    }

    // -------------------------------------------------------------------------
    // 4. Stalker Twin Mantis X-Slash: crisp crossed 3D violet-silver X-blade arcs
    // -------------------------------------------------------------------------
    private static void drawStalkerXSlash(BufferBuilder buf, Matrix4f mat, Fx fx, float t, int r, int g, int b) {
        float dirX = (float) fx.tx;
        float dirZ = (float) fx.tz;
        float len = Mth.sqrt(dirX * dirX + dirZ * dirZ);
        if (len < 1e-4F) {
            dirX = 0.0F;
            dirZ = 1.0F;
        } else {
            dirX /= len;
            dirZ /= len;
        }
        // Right vector perpendicular to facing direction
        float rightX = -dirZ;
        float rightZ = dirX;

        float ease = easeOut(t);
        float fade = (1.0F - t * t) * 0.7F;
        int a = (int) (fade * 255);
        int coreA = (int) (fade * 220);

        // Two crossed diagonal crescent blades (+38 deg and -38 deg)
        float span = 1.35F * (0.75F + 0.35F * ease);
        for (int blade = 0; blade < 2; blade++) {
            float sign = blade == 0 ? 1.0F : -1.0F;
            int segs = 10;
            for (int i = 0; i < segs; i++) {
                float u0 = ((float) i / segs) * 2.0F - 1.0F;
                float u1 = ((float) (i + 1) / segs) * 2.0F - 1.0F;
                float arch0 = (1.0F - u0 * u0) * 0.42F;
                float arch1 = (1.0F - u1 * u1) * 0.42F;
                float thick0 = (1.0F - Math.abs(u0)) * 0.24F;
                float thick1 = (1.0F - Math.abs(u1)) * 0.24F;

                float x0 = rightX * (u0 * span * 0.78F) + dirX * arch0;
                float y0 = u0 * span * 0.65F * sign;
                float z0 = rightZ * (u0 * span * 0.78F) + dirZ * arch0;

                float x1 = rightX * (u1 * span * 0.78F) + dirX * arch1;
                float y1 = u1 * span * 0.65F * sign;
                float z1 = rightZ * (u1 * span * 0.78F) + dirZ * arch1;

                // Outer violet-silver blade
                buf.vertex(mat, x0, y0, z0).color(235, 225, 255, coreA).endVertex();
                buf.vertex(mat, x0 - dirX * thick0, y0 - sign * thick0 * 0.35F, z0 - dirZ * thick0).color(r, g, b, 0).endVertex();
                buf.vertex(mat, x1 - dirX * thick1, y1 - sign * thick1 * 0.35F, z1 - dirZ * thick1).color(r, g, b, 0).endVertex();
                buf.vertex(mat, x1, y1, z1).color(235, 225, 255, coreA).endVertex();

                // Forward leading sheen
                buf.vertex(mat, x0 + dirX * (thick0 * 0.45F), y0, z0 + dirZ * (thick0 * 0.45F)).color(r, g, b, a).endVertex();
                buf.vertex(mat, x0, y0, z0).color(245, 238, 255, coreA).endVertex();
                buf.vertex(mat, x1, y1, z1).color(245, 238, 255, coreA).endVertex();
                buf.vertex(mat, x1 + dirX * (thick1 * 0.45F), y1, z1 + dirZ * (thick1 * 0.45F)).color(r, g, b, a).endVertex();
            }
        }
    }

    // -------------------------------------------------------------------------
    // 5. Stalker Abyssal Rend Wave: fast traveling horizontal void crescent blade
    // -------------------------------------------------------------------------
    private static void drawStalkerRendWave(BufferBuilder buf, Matrix4f mat, Fx fx, float t, int r, int g, int b) {
        float dx = (float) (fx.tx - fx.x);
        float dy = (float) (fx.ty - fx.y);
        float dz = (float) (fx.tz - fx.z);
        float horiz = Mth.sqrt(dx * dx + dz * dz);
        if (horiz < 1e-4F) return;
        float dirX = dx / horiz;
        float dirZ = dz / horiz;
        float rightX = -dirZ;
        float rightZ = dirX;

        float travel = easeOut(t);
        float cx = dx * travel;
        float cy = dy * travel;
        float cz = dz * travel;
        float fade = (1.0F - t * 0.85F) * 0.7F;
        int a = (int) (fade * 255);

        int segs = 12;
        float halfSpan = 1.45F;
        for (int i = 0; i < segs; i++) {
            float u0 = ((float) i / segs) * 2.0F - 1.0F;
            float u1 = ((float) (i + 1) / segs) * 2.0F - 1.0F;
            float fwd0 = (1.0F - u0 * u0) * 0.85F;
            float fwd1 = (1.0F - u1 * u1) * 0.85F;
            float trail0 = (1.0F - u0 * u0) * 0.75F + 0.15F;
            float trail1 = (1.0F - u1 * u1) * 0.75F + 0.15F;

            float lx0 = cx + rightX * (u0 * halfSpan) + dirX * fwd0;
            float lz0 = cz + rightZ * (u0 * halfSpan) + dirZ * fwd0;
            float lx1 = cx + rightX * (u1 * halfSpan) + dirX * fwd1;
            float lz1 = cz + rightZ * (u1 * halfSpan) + dirZ * fwd1;

            float tx0 = lx0 - dirX * trail0;
            float tz0 = lz0 - dirZ * trail0;
            float tx1 = lx1 - dirX * trail1;
            float tz1 = lz1 - dirZ * trail1;

            // Main horizontal crescent
            buf.vertex(mat, lx0, cy, lz0).color(220, 185, 255, a).endVertex();
            buf.vertex(mat, tx0, cy, tz0).color(r, g, b, 0).endVertex();
            buf.vertex(mat, tx1, cy, tz1).color(r, g, b, 0).endVertex();
            buf.vertex(mat, lx1, cy, lz1).color(220, 185, 255, a).endVertex();

            // Vertical thickness fin on leading edge
            buf.vertex(mat, lx0, cy + 0.18F, lz0).color(r, g, b, a / 2).endVertex();
            buf.vertex(mat, lx0, cy - 0.18F, lz0).color(r, g, b, a / 2).endVertex();
            buf.vertex(mat, lx1, cy - 0.18F, lz1).color(r, g, b, a / 2).endVertex();
            buf.vertex(mat, lx1, cy + 0.18F, lz1).color(r, g, b, a / 2).endVertex();
        }
    }

    // -------------------------------------------------------------------------
    // 6. Sentinel Aegis Ward: shimmering golden curved frontal shield arc
    // -------------------------------------------------------------------------
    private static void drawSentinelWard(BufferBuilder buf, Matrix4f mat, Fx fx, float t, int r, int g, int b) {
        float dirX = (float) fx.tx;
        float dirZ = (float) fx.tz;
        float len = Mth.sqrt(dirX * dirX + dirZ * dirZ);
        if (len < 1e-4F) {
            dirX = 0.0F;
            dirZ = 1.0F;
        } else {
            dirX /= len;
            dirZ /= len;
        }
        float baseYaw = (float) Math.atan2(dirZ, dirX);
        float fade = (1.0F - t) * 0.65F;
        int a = (int) (fade * 255);
        float rad = 1.15F + t * 0.25F;
        float halfH = 0.85F;

        int segs = 12;
        float arcHalf = 0.95F; // ~110 deg curved ward
        for (int i = 0; i < segs; i++) {
            float ang0 = baseYaw - arcHalf + (arcHalf * 2.0F) * i / segs;
            float ang1 = baseYaw - arcHalf + (arcHalf * 2.0F) * (i + 1) / segs;
            float c0 = Mth.cos(ang0), s0 = Mth.sin(ang0);
            float c1 = Mth.cos(ang1), s1 = Mth.sin(ang1);
            float edge0 = 1.0F - Math.abs(((float) i / segs) * 2.0F - 1.0F);
            float edge1 = 1.0F - Math.abs(((float) (i + 1) / segs) * 2.0F - 1.0F);
            int a0 = (int) (a * (0.3F + 0.7F * edge0));
            int a1 = (int) (a * (0.3F + 0.7F * edge1));

            buf.vertex(mat, c0 * rad, -halfH, s0 * rad).color(r, g, b, a0 / 2).endVertex();
            buf.vertex(mat, c0 * rad, halfH, s0 * rad).color(255, 248, 210, a0).endVertex();
            buf.vertex(mat, c1 * rad, halfH, s1 * rad).color(255, 248, 210, a1).endVertex();
            buf.vertex(mat, c1 * rad, -halfH, s1 * rad).color(r, g, b, a1 / 2).endVertex();
        }
    }

    // -------------------------------------------------------------------------
    // 7. Sentinel Shield Shatter: exploding golden shards + gold/violet shock rings
    // -------------------------------------------------------------------------
    private static void drawSentinelShatter(BufferBuilder buf, Matrix4f mat, Fx fx, float t, int r, int g, int b) {
        float maxR = (float) Math.max(2.0, fx.tx);
        float ease = easeOut(t);
        float fade = (1.0F - t) * 0.68F;
        int a = (int) (fade * 255);

        // Twin fracture rings (golden outer + violet darkness crack inner)
        emitFlatRing(buf, mat, 0.3F + ease * maxR, 0.65F + ease * maxR, 0.0F, 28, r, g, b, a, 0);
        emitFlatRing(buf, mat, 0.2F + ease * (maxR * 0.78F), 0.45F + ease * (maxR * 0.78F), 0.35F, 24,
                185, 110, 255, (int) (a * 0.85F), 0);

        // 10 radial golden diamond shards bursting outward
        int shards = 10;
        for (int i = 0; i < shards; i++) {
            float ang = i * Mth.TWO_PI / shards + 0.3F;
            float dist = 0.4F + ease * maxR * (0.8F + (i % 3) * 0.15F);
            float yOff = ((i % 3) - 1) * 0.45F + ease * 0.4F - t * t * 0.55F;
            float sx = Mth.cos(ang) * dist;
            float sz = Mth.sin(ang) * dist;
            float szHalf = 0.18F * (1.0F - t * 0.4F);
            float px = -Mth.sin(ang) * szHalf;
            float pz = Mth.cos(ang) * szHalf;
            buf.vertex(mat, sx - px, yOff, sz - pz).color(r, g, b, a).endVertex();
            buf.vertex(mat, sx, yOff + szHalf * 1.4F, sz).color(255, 250, 215, a).endVertex();
            buf.vertex(mat, sx + px, yOff, sz + pz).color(r, g, b, a).endVertex();
            buf.vertex(mat, sx, yOff - szHalf * 1.4F, sz).color(r, g, b, a / 2).endVertex();
        }
    }

    // -------------------------------------------------------------------------
    // 8. Sentinel Radiant Joust: glowing 16t ground lane + animated forward chevrons
    // -------------------------------------------------------------------------
    private static void drawSentinelJoust(BufferBuilder buf, Matrix4f mat, Fx fx, float t, int r, int g, int b) {
        float dx = (float) (fx.tx - fx.x);
        float dz = (float) (fx.tz - fx.z);
        float laneLen = Mth.sqrt(dx * dx + dz * dz);
        if (laneLen < 0.5F) return;
        float dirX = dx / laneLen;
        float dirZ = dz / laneLen;
        float rightX = -dirZ;
        float rightZ = dirX;

        float pulse = 0.45F + 0.18F * Mth.sin(t * Mth.PI * 5.0F);
        float fadeOut = t > 0.85F ? (1.0F - (t - 0.85F) / 0.15F) : 1.0F;
        int a = (int) (pulse * fadeOut * 255);
        int fillA = (int) (a * 0.28F);

        float hw = 0.95F;
        float borderW = 0.14F;
        float y = 0.04F;

        // Soft lane interior fill
        buf.vertex(mat, -rightX * hw, y, -rightZ * hw).color(r, g, b, fillA).endVertex();
        buf.vertex(mat, rightX * hw, y, rightZ * hw).color(r, g, b, fillA).endVertex();
        buf.vertex(mat, dx + rightX * hw, y, dz + rightZ * hw).color(r, g, b, fillA / 2).endVertex();
        buf.vertex(mat, dx - rightX * hw, y, dz - rightZ * hw).color(r, g, b, fillA / 2).endVertex();

        // Twin bright lane borders
        for (int side = -1; side <= 1; side += 2) {
            float o0 = side * (hw - borderW);
            float o1 = side * hw;
            buf.vertex(mat, rightX * o0, y + 0.02F, rightZ * o0).color(255, 245, 185, a).endVertex();
            buf.vertex(mat, rightX * o1, y + 0.02F, rightZ * o1).color(r, g, b, a).endVertex();
            buf.vertex(mat, dx + rightX * o1, y + 0.02F, dz + rightZ * o1).color(r, g, b, a).endVertex();
            buf.vertex(mat, dx + rightX * o0, y + 0.02F, dz + rightZ * o0).color(255, 245, 185, a).endVertex();
        }

        // 3 animated forward chevrons sliding along the lane
        for (int c = 0; c < 3; c++) {
            float u = (t * 2.2F + c / 3.0F) % 1.0F;
            float dist = 0.6F + u * Math.max(0.5F, laneLen - 1.2F);
            float tipX = dirX * (dist + 0.55F);
            float tipZ = dirZ * (dist + 0.55F);
            float baseX = dirX * dist;
            float baseZ = dirZ * dist;
            int ca = (int) (a * (1.0F - Math.abs(u - 0.5F) * 1.4F));
            for (int side = -1; side <= 1; side += 2) {
                float wx = rightX * (side * hw * 0.85F);
                float wz = rightZ * (side * hw * 0.85F);
                buf.vertex(mat, tipX, y + 0.04F, tipZ).color(255, 252, 220, ca).endVertex();
                buf.vertex(mat, tipX - dirX * 0.22F, y + 0.04F, tipZ - dirZ * 0.22F).color(r, g, b, ca).endVertex();
                buf.vertex(mat, baseX + wx - dirX * 0.22F, y + 0.04F, baseZ + wz - dirZ * 0.22F).color(r, g, b, ca / 2).endVertex();
                buf.vertex(mat, baseX + wx, y + 0.04F, baseZ + wz).color(255, 245, 190, ca).endVertex();
            }
        }
    }

    // -------------------------------------------------------------------------
    // 9. Sentinel Sunburst Shield Bash: expanding golden frontal shockwave cone
    // -------------------------------------------------------------------------
    private static void drawSentinelBash(BufferBuilder buf, Matrix4f mat, Fx fx, float t, int r, int g, int b) {
        float dirX = (float) fx.tx;
        float dirZ = (float) fx.tz;
        float len = Mth.sqrt(dirX * dirX + dirZ * dirZ);
        if (len < 1e-4F) {
            dirX = 0.0F;
            dirZ = 1.0F;
        } else {
            dirX /= len;
            dirZ /= len;
        }
        float baseYaw = (float) Math.atan2(dirZ, dirX);
        float ease = easeOut(t);
        float fade = (1.0F - t) * 0.68F;
        int a = (int) (fade * 255);

        float rOut = 0.7F + 3.4F * ease;
        float rIn = Math.max(0.25F, rOut - 0.75F);
        float halfCone = 0.95F; // ~110 deg frontal cone
        int segs = 14;
        for (int i = 0; i < segs; i++) {
            float a0 = baseYaw - halfCone + (halfCone * 2.0F) * i / segs;
            float a1 = baseYaw - halfCone + (halfCone * 2.0F) * (i + 1) / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            buf.vertex(mat, c0 * rIn, -0.15F, s0 * rIn).color(r, g, b, 0).endVertex();
            buf.vertex(mat, c0 * rOut, 0.05F, s0 * rOut).color(255, 248, 200, a).endVertex();
            buf.vertex(mat, c1 * rOut, 0.05F, s1 * rOut).color(255, 248, 200, a).endVertex();
            buf.vertex(mat, c1 * rIn, -0.15F, s1 * rIn).color(r, g, b, 0).endVertex();
        }

        // 5 radial sunburst rays inside the cone
        for (int k = -2; k <= 2; k++) {
            float ang = baseYaw + k * (halfCone * 0.42F);
            float c = Mth.cos(ang), s = Mth.sin(ang);
            float px = -s * 0.09F, pz = c * 0.09F;
            buf.vertex(mat, c * 0.4F - px, 0.0F, s * 0.4F - pz).color(255, 250, 215, a).endVertex();
            buf.vertex(mat, c * 0.4F + px, 0.0F, s * 0.4F + pz).color(255, 250, 215, a).endVertex();
            buf.vertex(mat, c * rOut + px * 0.3F, 0.08F, s * rOut + pz * 0.3F).color(r, g, b, 0).endVertex();
            buf.vertex(mat, c * rOut - px * 0.3F, 0.08F, s * rOut - pz * 0.3F).color(r, g, b, 0).endVertex();
        }
    }

    // -------------------------------------------------------------------------
    // 10. Acolyte Chant Sigil: celestial spinning outer ring + counter-rotating hexagram
    // -------------------------------------------------------------------------
    private static void drawAcolyteSigil(BufferBuilder buf, Matrix4f mat, Fx fx, float t, int r, int g, int b) {
        float rad = (float) Math.max(1.2, fx.tx);
        // Smooth fade in and out so 16t refreshes overlap seamlessly
        float env = t < 0.15F ? (t / 0.15F) : (t > 0.8F ? (1.0F - t) / 0.2F : 1.0F);
        int a = (int) (env * 0.56F * 255);

        emitFlatRing(buf, mat, rad - 0.12F, rad, 0.02F, 32, r, g, b, a, a / 2);
        emitFlatRing(buf, mat, rad * 0.45F - 0.08F, rad * 0.45F, 0.03F, 24, 255, 252, 225, a, 0);

        // Inscribed 6-pointed star (2 counter-rotating equilateral triangles)
        float spin = t * Mth.PI * 0.8F;
        for (int tri = 0; tri < 2; tri++) {
            float rot = tri == 0 ? spin : -spin + Mth.PI / 3.0F;
            float tr = rad * 0.92F;
            for (int v = 0; v < 3; v++) {
                float a0 = rot + v * (Mth.TWO_PI / 3.0F);
                float a1 = rot + (v + 1) * (Mth.TWO_PI / 3.0F);
                emitFlatLine(buf, mat,
                        Mth.cos(a0) * tr, Mth.sin(a0) * tr,
                        Mth.cos(a1) * tr, Mth.sin(a1) * tr,
                        0.04F, 0.06F, r, g, b, a);
            }
        }
    }

    // -------------------------------------------------------------------------
    // 11. Acolyte Constellation Starfall: 18t telegraph ring -> 10t sky-pillar impact
    // -------------------------------------------------------------------------
    private static void drawAcolyteStarfall(BufferBuilder buf, Matrix4f mat, Fx fx, float age, int r, int g, int b) {
        float rad = (float) Math.max(1.2, fx.tx);
        float telegraphTicks = (float) Math.max(8.0, fx.ty);

        if (age < telegraphTicks) {
            // Telegraph phase: crisp ground warning ring + contracting countdown ring + sky guide thread
            float p = Mth.clamp(age / telegraphTicks, 0.0F, 1.0F);
            int a = (int) ((0.38F + 0.25F * p) * 255);
            emitFlatRing(buf, mat, rad - 0.16F, rad, 0.04F, 32, r, g, b, a, a / 3);
            float shrinkR = rad * (1.0F - p * 0.92F);
            emitFlatRing(buf, mat, Math.max(0.08F, shrinkR - 0.12F), shrinkR, 0.06F, 24,
                    255, 250, 215, (int) (0.58F * 255), 0);
            // Faint vertical starlight guide thread
            emitVerticalBeam(buf, mat, 0.0F, 16.0F, 0.08F, r, g, b, (int) (0.25F * p * 255));
        } else {
            // Impact phase: blazing vertical starlight sky-pillar + expanding shock ring + star flare
            float p = Mth.clamp((age - telegraphTicks) / 10.0F, 0.0F, 1.0F);
            float fade = (1.0F - p) * 0.72F;
            int a = (int) (fade * 255);
            float beamR = rad * 0.42F * (1.0F - p * 0.55F);
            emitVerticalBeam(buf, mat, 0.0F, 20.0F, beamR, r, g, b, a);
            emitVerticalBeam(buf, mat, 0.0F, 20.0F, beamR * 0.48F, 255, 254, 235, a);
            float ringR = rad * (0.85F + easeOut(p) * 0.55F);
            emitFlatRing(buf, mat, Math.max(0.1F, ringR - 0.35F), ringR, 0.08F, 32, r, g, b, a, 0);
            emitStarFlare(buf, mat, 0.0F, 0.65F, 0.0F, 0.95F * (1.0F - p * 0.4F), 255, 252, 225, a);
        }
    }

    // -------------------------------------------------------------------------
    // 12. Acolyte Astral Ward Tether: arched starlight link + traveling energy pulse
    // -------------------------------------------------------------------------
    private static void drawAcolyteWardTether(BufferBuilder buf, Matrix4f mat, Fx fx, float t, int r, int g, int b) {
        float dx = (float) (fx.tx - fx.x);
        float dy = (float) (fx.ty - fx.y);
        float dz = (float) (fx.tz - fx.z);
        float fade = (1.0F - t * 0.75F) * 0.6F;
        int a = (int) (fade * 255);
        float arch = 0.85F;

        int segs = 12;
        for (int i = 0; i < segs; i++) {
            float u0 = (float) i / segs;
            float u1 = (float) (i + 1) / segs;
            float x0 = dx * u0, y0 = dy * u0 + 4.0F * arch * u0 * (1.0F - u0), z0 = dz * u0;
            float x1 = dx * u1, y1 = dy * u1 + 4.0F * arch * u1 * (1.0F - u1), z1 = dz * u1;
            emitRibbonSegment(buf, mat, x0, y0, z0, x1, y1, z1, 0.08F, r, g, b, a, a);
        }

        // Traveling starlight pulse bead moving from Acolyte -> Sentinel
        float beadU = Mth.clamp(t * 1.25F, 0.0F, 1.0F);
        float bx = dx * beadU;
        float by = dy * beadU + 4.0F * arch * beadU * (1.0F - beadU);
        float bz = dz * beadU;
        emitStarFlare(buf, mat, bx, by, bz, 0.28F, 255, 252, 225, (int) (0.72F * (1.0F - t * 0.5F) * 255));

        // Radiant ward halo around the Sentinel end
        float haloR = 0.75F + t * 0.35F;
        emitFlatRingAt(buf, mat, dx, dy - 0.1F, dz, haloR - 0.15F, haloR, 20, r, g, b, a);
    }

    // =========================================================================
    // Geometry primitives
    // =========================================================================
    private static float easeOut(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    private static void emitFlatRing(BufferBuilder buf, Matrix4f mat, float inner, float outer, float y,
                                     int segs, int r, int g, int b, int aIn, int aOut) {
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            buf.vertex(mat, c0 * inner, y, s0 * inner).color(r, g, b, aIn).endVertex();
            buf.vertex(mat, c0 * outer, y, s0 * outer).color(r, g, b, aOut).endVertex();
            buf.vertex(mat, c1 * outer, y, s1 * outer).color(r, g, b, aOut).endVertex();
            buf.vertex(mat, c1 * inner, y, s1 * inner).color(r, g, b, aIn).endVertex();
        }
    }

    private static void emitFlatRingAt(BufferBuilder buf, Matrix4f mat, float cx, float cy, float cz,
                                       float inner, float outer, int segs, int r, int g, int b, int a) {
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            buf.vertex(mat, cx + c0 * inner, cy, cz + s0 * inner).color(r, g, b, a).endVertex();
            buf.vertex(mat, cx + c0 * outer, cy, cz + s0 * outer).color(r, g, b, a / 3).endVertex();
            buf.vertex(mat, cx + c1 * outer, cy, cz + s1 * outer).color(r, g, b, a / 3).endVertex();
            buf.vertex(mat, cx + c1 * inner, cy, cz + s1 * inner).color(r, g, b, a).endVertex();
        }
    }

    private static void emitVerticalRing(BufferBuilder buf, Matrix4f mat, float cx, float cy, float cz,
                                         float rx, float ry, int segs, int r, int g, int b, int a) {
        float thick = 0.16F;
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            // Two crossed vertical planes so the portal reads from any camera angle
            buf.vertex(mat, cx + c0 * rx, cy + s0 * ry, cz).color(r, g, b, a).endVertex();
            buf.vertex(mat, cx + c0 * (rx + thick), cy + s0 * (ry + thick), cz).color(r, g, b, 0).endVertex();
            buf.vertex(mat, cx + c1 * (rx + thick), cy + s1 * (ry + thick), cz).color(r, g, b, 0).endVertex();
            buf.vertex(mat, cx + c1 * rx, cy + s1 * ry, cz).color(r, g, b, a).endVertex();

            buf.vertex(mat, cx, cy + s0 * ry, cz + c0 * rx).color(r, g, b, a).endVertex();
            buf.vertex(mat, cx, cy + s0 * (ry + thick), cz + c0 * (rx + thick)).color(r, g, b, 0).endVertex();
            buf.vertex(mat, cx, cy + s1 * (ry + thick), cz + c1 * (rx + thick)).color(r, g, b, 0).endVertex();
            buf.vertex(mat, cx, cy + s1 * ry, cz + c1 * rx).color(r, g, b, a).endVertex();
        }
    }

    private static void emitFlatLine(BufferBuilder buf, Matrix4f mat,
                                     float x0, float z0, float x1, float z1,
                                     float y, float hw, int r, int g, int b, int a) {
        float dx = x1 - x0;
        float dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dz * dz);
        if (len < 1e-4F) return;
        float px = (-dz / len) * hw;
        float pz = (dx / len) * hw;
        buf.vertex(mat, x0 - px, y, z0 - pz).color(r, g, b, a).endVertex();
        buf.vertex(mat, x0 + px, y, z0 + pz).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1 + px, y, z1 + pz).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1 - px, y, z1 - pz).color(r, g, b, a).endVertex();
    }

    private static void emitRibbonSegment(BufferBuilder buf, Matrix4f mat,
                                          float x0, float y0, float z0,
                                          float x1, float y1, float z1,
                                          float hw, int r, int g, int b, int a0, int a1) {
        float dx = x1 - x0;
        float dz = z1 - z0;
        float horiz = Mth.sqrt(dx * dx + dz * dz);
        float px = horiz > 1e-4F ? (-dz / horiz) * hw : hw;
        float pz = horiz > 1e-4F ? (dx / horiz) * hw : 0.0F;

        // Horizontal ribbon
        buf.vertex(mat, x0 - px, y0, z0 - pz).color(r, g, b, a0).endVertex();
        buf.vertex(mat, x0 + px, y0, z0 + pz).color(r, g, b, a0).endVertex();
        buf.vertex(mat, x1 + px, y1, z1 + pz).color(r, g, b, a1).endVertex();
        buf.vertex(mat, x1 - px, y1, z1 - pz).color(r, g, b, a1).endVertex();

        // Crossed vertical ribbon
        buf.vertex(mat, x0, y0 - hw, z0).color(r, g, b, a0).endVertex();
        buf.vertex(mat, x0, y0 + hw, z0).color(r, g, b, a0).endVertex();
        buf.vertex(mat, x1, y1 + hw, z1).color(r, g, b, a1).endVertex();
        buf.vertex(mat, x1, y1 - hw, z1).color(r, g, b, a1).endVertex();
    }

    private static void emitVerticalBeam(BufferBuilder buf, Matrix4f mat, float y0, float y1, float hw,
                                         int r, int g, int b, int a) {
        // Two orthogonal vertical planes forming a crisp 3D pillar
        buf.vertex(mat, -hw, y0, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, hw, y0, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, hw, y1, 0).color(r, g, b, 0).endVertex();
        buf.vertex(mat, -hw, y1, 0).color(r, g, b, 0).endVertex();

        buf.vertex(mat, 0, y0, -hw).color(r, g, b, a).endVertex();
        buf.vertex(mat, 0, y0, hw).color(r, g, b, a).endVertex();
        buf.vertex(mat, 0, y1, hw).color(r, g, b, 0).endVertex();
        buf.vertex(mat, 0, y1, -hw).color(r, g, b, 0).endVertex();
    }

    private static void emitStarFlare(BufferBuilder buf, Matrix4f mat, float cx, float cy, float cz,
                                      float rad, int r, int g, int b, int a) {
        float w = rad * 0.22F;
        // X-axis ray
        buf.vertex(mat, cx - rad, cy, cz).color(r, g, b, 0).endVertex();
        buf.vertex(mat, cx, cy + w, cz).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx + rad, cy, cz).color(r, g, b, 0).endVertex();
        buf.vertex(mat, cx, cy - w, cz).color(r, g, b, a).endVertex();
        // Y-axis ray
        buf.vertex(mat, cx, cy - rad, cz).color(r, g, b, 0).endVertex();
        buf.vertex(mat, cx + w, cy, cz).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx, cy + rad, cz).color(r, g, b, 0).endVertex();
        buf.vertex(mat, cx - w, cy, cz).color(r, g, b, a).endVertex();
        // Z-axis ray
        buf.vertex(mat, cx, cy, cz - rad).color(r, g, b, 0).endVertex();
        buf.vertex(mat, cx, cy + w, cz).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx, cy, cz + rad).color(r, g, b, 0).endVertex();
        buf.vertex(mat, cx, cy - w, cz).color(r, g, b, a).endVertex();
    }
}
