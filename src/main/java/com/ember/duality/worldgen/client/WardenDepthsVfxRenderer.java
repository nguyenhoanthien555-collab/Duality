package com.ember.duality.worldgen.client;

import com.ember.duality.Duality;
import com.ember.duality.worldgen.WardenDepthsVfxPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Coded-geometry atmospheric VFX renderer for Warden Depths milestones.
 * <p>
 * Draws crisp additive geometry through {@link RenderType#lightning()} at
 * {@link RenderLevelStageEvent.Stage#AFTER_PARTICLES}, so dungeon feedback reads clearly in
 * darkness and at {@code particles: Minimal}. Zero allocations/work when no effects are active.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class WardenDepthsVfxRenderer {

    private static final int MAX_ACTIVE = 32;
    private static final int RING_SEGMENTS = 48;
    private static final int BEACON_SEGMENTS = 16;

    private static final List<ActiveEffect> ACTIVE = new java.util.concurrent.CopyOnWriteArrayList<>();

    private WardenDepthsVfxRenderer() {
    }

    /** Queues a new effect instance from the S2C packet handler. */
    public static void spawn(WardenDepthsVfxPacket.Type type, BlockPos pos, int radius) {
        if (type == null || pos == null) {
            return;
        }
        int duration = switch (type) {
            case SEAL_SHATTER -> 36;
            case ROOM_CLEAR_BEACON -> 200;
            case ARENA_ENTER -> 50;
            case AWAKEN_PULSE -> 70;
        };
        if (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        ACTIVE.add(new ActiveEffect(type, Vec3.atCenterOf(pos), Math.max(1.0F, radius), duration));
        com.ember.duality.worldgen.wardendepths.client.WardenDepthsAtmosphereHandler.notifyDepthsCue(pos);
    }

    /** Clears all queued dungeon effects (call on logout / dimension reset). */
    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) {
            return;
        }
        Iterator<ActiveEffect> it = ACTIVE.iterator();
        while (it.hasNext()) {
            ActiveEffect effect = it.next();
            effect.age++;
            if (effect.age >= effect.duration) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ACTIVE.isEmpty()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        float partialTick = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(RenderType.lightning());

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f matrix = poseStack.last().pose();

        for (int i = 0; i < ACTIVE.size(); i++) {
            ActiveEffect effect = ACTIVE.get(i);
            float t = Math.min(1.0F, (effect.age + partialTick) / effect.duration);
            switch (effect.type) {
                case SEAL_SHATTER -> renderSealShatter(consumer, matrix, effect.center, effect.radius, t);
                case ROOM_CLEAR_BEACON -> renderRoomClearBeacon(consumer, matrix, effect.center, t, effect.age + partialTick);
                case ARENA_ENTER -> renderArenaEnter(consumer, matrix, effect.center, effect.radius, t);
                case AWAKEN_PULSE -> renderAwakenPulse(consumer, matrix, effect.center, effect.radius, t);
            }
        }

        poseStack.popPose();
        buffers.endBatch(RenderType.lightning());
    }

    private static void renderSealShatter(VertexConsumer vc, Matrix4f m, Vec3 c, float maxR, float t) {
        float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float alpha = (1.0F - t) * (1.0F - t);
        float rOuter = 0.6F + maxR * ease;
        float rInner = Math.max(0.2F, rOuter - 0.55F * (1.0F - 0.4F * t));

        // Primary horizontal sculk-teal shockwave ring.
        drawHorizontalRing(vc, m, c.x, c.y, c.z, rInner, rOuter, 0.18F, 0.92F, 0.86F, 0.78F * alpha);
        // Secondary faster inner flash ring.
        float rFast = 0.4F + maxR * 0.65F * ease;
        drawHorizontalRing(vc, m, c.x, c.y + 0.15, c.z, Math.max(0.1F, rFast - 0.25F), rFast,
                0.75F, 1.0F, 0.96F, 0.55F * alpha);
        // Vertical rupture ring facing Z and X for unmistakable 3D volume inside narrow doorways.
        drawVerticalRing(vc, m, c.x, c.y, c.z, rInner * 0.85F, rOuter * 0.85F, 0.12F, 0.72F, 0.78F, 0.52F * alpha, false);
        drawVerticalRing(vc, m, c.x, c.y, c.z, rInner * 0.85F, rOuter * 0.85F, 0.12F, 0.72F, 0.78F, 0.40F * alpha, true);

        // Eight outward shard ribbons.
        for (int i = 0; i < 8; i++) {
            double ang = i * (Math.PI * 0.25D) + 0.2D;
            double dx = Math.cos(ang);
            double dz = Math.sin(ang);
            float d0 = 0.4F + maxR * 0.55F * ease;
            float d1 = d0 + 1.4F * (1.0F - 0.45F * t);
            float w = 0.14F * (1.0F - 0.5F * t);
            double px = -dz * w;
            double pz = dx * w;
            float yOff = 0.3F * (float) Math.sin(ang * 3.0D) * ease;
            emitQuad(vc, m,
                    (float) (c.x + dx * d0 - px), (float) (c.y + yOff - 0.08F), (float) (c.z + dz * d0 - pz),
                    (float) (c.x + dx * d0 + px), (float) (c.y + yOff + 0.08F), (float) (c.z + dz * d0 + pz),
                    (float) (c.x + dx * d1 + px * 0.25F), (float) (c.y + yOff + 0.02F), (float) (c.z + dz * d1 + pz * 0.25F),
                    (float) (c.x + dx * d1 - px * 0.25F), (float) (c.y + yOff - 0.02F), (float) (c.z + dz * d1 - pz * 0.25F),
                    0.55F, 1.0F, 0.92F, 0.72F * alpha);
        }
    }

    private static void renderRoomClearBeacon(VertexConsumer vc, Matrix4f m, Vec3 c, float t, float ticks) {
        float fadeIn = Math.min(1.0F, t * 20.0F);
        float fadeOut = t > 0.80F ? Math.max(0.0F, (1.0F - t) / 0.20F) : 1.0F;
        float pulse = 0.82F + 0.18F * (float) Math.sin(ticks * 0.18F);
        float alpha = fadeIn * fadeOut;

        float baseY = (float) c.y - 0.35F;
        float height = 14.0F * (0.4F + 0.6F * Math.min(1.0F, t * 12.0F));
        // Slender inner core + soft outer emerald-sculk sheath.
        drawBeamColumn(vc, m, c.x, baseY, c.z, 0.09F, 0.04F, height, 0.62F, 1.0F, 0.90F, 0.50F * alpha * pulse);
        drawBeamColumn(vc, m, c.x, baseY, c.z, 0.24F, 0.12F, height * 0.92F, 0.12F, 0.85F, 0.68F, 0.22F * alpha);

        // Gentle pulsing base halo ring.
        float haloR = 0.85F + 0.35F * (float) Math.sin(ticks * 0.12F);
        drawHorizontalRing(vc, m, c.x, baseY + 0.08D, c.z, haloR - 0.16F, haloR,
                0.20F, 0.95F, 0.76F, 0.38F * alpha);
    }

    private static void renderArenaEnter(VertexConsumer vc, Matrix4f m, Vec3 c, float maxR, float t) {
        float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float fade = t < 0.15F ? t / 0.15F : (1.0F - t) / 0.85F;
        float r1 = 1.2F + maxR * ease;
        float r2 = 0.8F + maxR * 0.68F * ease;

        // Restrained double rune ring (sculk cyan + faint gold accent).
        drawHorizontalRing(vc, m, c.x, c.y - 0.45D, c.z, Math.max(0.2F, r1 - 0.32F), r1,
                0.15F, 0.78F, 0.82F, 0.46F * fade);
        drawHorizontalRing(vc, m, c.x, c.y - 0.38D, c.z, Math.max(0.2F, r2 - 0.16F), r2,
                0.85F, 0.72F, 0.32F, 0.30F * fade);
    }

    private static void renderAwakenPulse(VertexConsumer vc, Matrix4f m, Vec3 c, float maxR, float t) {
        float ease = 1.0F - (1.0F - t) * (1.0F - t);
        float fade = t < 0.12F ? t / 0.12F : (1.0F - t) / 0.88F;
        float r = 1.5F + maxR * 0.85F * ease;
        drawHorizontalRing(vc, m, c.x, c.y + 0.1D, c.z, Math.max(0.2F, r - 0.45F), r,
                0.16F, 0.62F, 0.72F, 0.38F * fade);
        drawHorizontalRing(vc, m, c.x, c.y + 1.8D * ease, c.z, Math.max(0.2F, r * 0.6F - 0.25F), r * 0.6F,
                0.28F, 0.82F, 0.86F, 0.22F * fade);
    }

    private static void drawHorizontalRing(VertexConsumer vc, Matrix4f m,
                                           double cx, double cy, double cz,
                                           float innerR, float outerR,
                                           float r, float g, float b, float a) {
        if (a <= 0.005F) {
            return;
        }
        float y = (float) cy;
        for (int i = 0; i < RING_SEGMENTS; i++) {
            double a0 = (Math.PI * 2.0D * i) / RING_SEGMENTS;
            double a1 = (Math.PI * 2.0D * (i + 1)) / RING_SEGMENTS;
            float cos0 = (float) Math.cos(a0);
            float sin0 = (float) Math.sin(a0);
            float cos1 = (float) Math.cos(a1);
            float sin1 = (float) Math.sin(a1);

            float ix0 = (float) cx + cos0 * innerR;
            float iz0 = (float) cz + sin0 * innerR;
            float ox0 = (float) cx + cos0 * outerR;
            float oz0 = (float) cz + sin0 * outerR;
            float ix1 = (float) cx + cos1 * innerR;
            float iz1 = (float) cz + sin1 * innerR;
            float ox1 = (float) cx + cos1 * outerR;
            float oz1 = (float) cz + sin1 * outerR;

            emitQuad(vc, m, ix0, y, iz0, ox0, y, oz0, ox1, y, oz1, ix1, y, iz1, r, g, b, a);
        }
    }

    private static void drawVerticalRing(VertexConsumer vc, Matrix4f m,
                                         double cx, double cy, double cz,
                                         float innerR, float outerR,
                                         float r, float g, float b, float a, boolean rotateY90) {
        if (a <= 0.005F) {
            return;
        }
        for (int i = 0; i < RING_SEGMENTS; i++) {
            double a0 = (Math.PI * 2.0D * i) / RING_SEGMENTS;
            double a1 = (Math.PI * 2.0D * (i + 1)) / RING_SEGMENTS;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);

            float y0i = (float) cy + s0 * innerR;
            float y0o = (float) cy + s0 * outerR;
            float y1i = (float) cy + s1 * innerR;
            float y1o = (float) cy + s1 * outerR;

            if (!rotateY90) {
                emitQuad(vc, m,
                        (float) cx + c0 * innerR, y0i, (float) cz,
                        (float) cx + c0 * outerR, y0o, (float) cz,
                        (float) cx + c1 * outerR, y1o, (float) cz,
                        (float) cx + c1 * innerR, y1i, (float) cz,
                        r, g, b, a);
            } else {
                emitQuad(vc, m,
                        (float) cx, y0i, (float) cz + c0 * innerR,
                        (float) cx, y0o, (float) cz + c0 * outerR,
                        (float) cx, y1o, (float) cz + c1 * outerR,
                        (float) cx, y1i, (float) cz + c1 * innerR,
                        r, g, b, a);
            }
        }
    }

    private static void drawBeamColumn(VertexConsumer vc, Matrix4f m,
                                       double cx, double y0, double cz,
                                       float rBottom, float rTop, float height,
                                       float r, float g, float b, float a) {
        if (a <= 0.005F) {
            return;
        }
        float yb = (float) y0;
        float yt = yb + height;
        for (int i = 0; i < BEACON_SEGMENTS; i++) {
            double a0 = (Math.PI * 2.0D * i) / BEACON_SEGMENTS;
            double a1 = (Math.PI * 2.0D * (i + 1)) / BEACON_SEGMENTS;
            float cos0 = (float) Math.cos(a0);
            float sin0 = (float) Math.sin(a0);
            float cos1 = (float) Math.cos(a1);
            float sin1 = (float) Math.sin(a1);

            vc.vertex(m, (float) cx + cos0 * rBottom, yb, (float) cz + sin0 * rBottom).color(r, g, b, a).endVertex();
            vc.vertex(m, (float) cx + cos1 * rBottom, yb, (float) cz + sin1 * rBottom).color(r, g, b, a).endVertex();
            vc.vertex(m, (float) cx + cos1 * rTop, yt, (float) cz + sin1 * rTop).color(r, g, b, 0.0F).endVertex();
            vc.vertex(m, (float) cx + cos0 * rTop, yt, (float) cz + sin0 * rTop).color(r, g, b, 0.0F).endVertex();
        }
    }

    private static void emitQuad(VertexConsumer vc, Matrix4f m,
                                 float x0, float y0, float z0,
                                 float x1, float y1, float z1,
                                 float x2, float y2, float z2,
                                 float x3, float y3, float z3,
                                 float r, float g, float b, float a) {
        vc.vertex(m, x0, y0, z0).color(r, g, b, a).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, a).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, a).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, a).endVertex();
    }

    private static final class ActiveEffect {
        final WardenDepthsVfxPacket.Type type;
        final Vec3 center;
        final float radius;
        final int duration;
        int age;

        ActiveEffect(WardenDepthsVfxPacket.Type type, Vec3 center, float radius, int duration) {
            this.type = type;
            this.center = center;
            this.radius = radius;
            this.duration = duration;
        }
    }
}
