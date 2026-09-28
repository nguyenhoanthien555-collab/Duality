package com.ember.duality.saber.client;

import com.ember.duality.Duality;
import com.ember.duality.saber.SaberPlungeImpactPacket;
import com.ember.duality.saber.SaberRules;
import com.ember.duality.saber.SaberTier;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * The Secret Saber's plunge shockwave — a single ground ring that expands outward from a landing slam.
 *
 * <p>The plunge slam ({@link com.ember.duality.saber.SaberCombat#plungeImpact}) is a heavy AoE resolved
 * server-side; without a visual it lands audibly but invisibly, so the ring is what makes the slam
 * <em>read</em>. It is geometry, not particles — the same reason the slash trail is: a quad drawn in the
 * render pass survives {@code particles: Minimal}, where a particle burst would vanish.
 *
 * <p><b>One restrained ring, honestly sized.</b> The ring expands from the impact centre out to exactly
 * {@link SaberRules#PLUNGE_RADIUS} — the same radius the slam's AoE uses — so it is a truthful telegraph of
 * what was hit, not decoration. It eases outward (fast then settling), fades over {@link #LIFE_TICKS}, and is
 * gone: no lingering smoke, no second ring, no column. Rendered additively through
 * {@link RenderType#lightning()} in the tier's beam colour (green for Z, glowing black-purple for ZX) — the
 * same house energy language and the same colour source as the combo beam, so a plunge and a beam of the
 * same saber glow alike.
 *
 * <p><b>Cost.</b> Bounded and pruned exactly like {@link SaberTrailRenderer}: at most {@link #MAX_ACTIVE}
 * live rings, pruned during render, no tick handler, no allocation while idle — an idle frame costs one
 * empty-list check.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class SaberPlungeRingRenderer {

    /** Concurrent live rings this renderer will hold. Oldest pruned first — plunges are rare, this is ample. */
    public static final int MAX_ACTIVE = 8;

    /** How long a ring lives, in ticks — short, so the shockwave reads as an impact, not a puddle. */
    public static final int LIFE_TICKS = 12;

    /** Circle resolution: segments around the ring. 32 reads smooth without being a vertex sink. */
    private static final int SEGMENTS = 32;

    /** The ring's radial thickness as a fraction of its current radius — a band, not a hairline. */
    private static final float BAND_FRACTION = 0.18f;

    /** Lifted a hair off the ground so the ring never z-fights the block it slammed into. */
    private static final float Y_LIFT = 0.06f;

    private static final List<Ring> ACTIVE = new ArrayList<>();

    /** One live ring: where the slam landed, which tier's colour, and when it started (for age). */
    private record Ring(double x, double y, double z, SaberTier tier, long startTick) {}

    private SaberPlungeRingRenderer() {}

    // ------------------------------------------------------------------
    // Ingest
    // ------------------------------------------------------------------

    /** The packet entry point — {@link SaberPlungeImpactPacket#handle} calls this on the client. */
    public static void onImpact(SaberPlungeImpactPacket packet) {
        if (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        Minecraft mc = Minecraft.getInstance();
        long now = mc.level != null ? mc.level.getGameTime() : 0L;
        ACTIVE.add(new Ring(packet.x(), packet.y(), packet.z(), packet.tier(), now));
    }

    /** Drops every live ring — client logout, so records never leak into the next world. */
    public static void clear() {
        ACTIVE.clear();
    }

    // ------------------------------------------------------------------
    // Render
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        long now = level.getGameTime();
        ACTIVE.removeIf(ring -> now - ring.startTick() >= LIFE_TICKS);
        if (ACTIVE.isEmpty()) return;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer additive = buffers.getBuffer(RenderType.lightning());
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();

        for (Ring ring : ACTIVE) {
            float age = (now - ring.startTick()) + event.getPartialTick();
            renderRing(pose, additive, camera, ring, age);
        }

        buffers.endBatch(RenderType.lightning());
    }

    /**
     * One ring: an expanding horizontal band, eased outward and faded with age.
     *
     * <p>The radius eases out (a fast leading edge that settles as it reaches the slam's radius), so the
     * ring reads as a shockwave leaving the impact rather than a circle inflating at constant speed. The
     * band is a thin annulus — {@link #BAND_FRACTION} of the current radius — bright at the leading edge.
     */
    private static void renderRing(PoseStack pose, VertexConsumer additive, Vec3 camera, Ring ring, float age) {
        float lifeT = Math.min(1.0f, age / (float) LIFE_TICKS);
        // Ease-out radius: 1 - (1 - t)^2, so the leading edge is fast then settles at PLUNGE_RADIUS.
        float ease = 1.0f - (1.0f - lifeT) * (1.0f - lifeT);
        float outer = (float) SaberRules.PLUNGE_RADIUS * ease;
        if (outer <= 0.01f) return;
        float inner = Math.max(0.0f, outer * (1.0f - BAND_FRACTION));

        // Fade the whole ring out over its life; a soft in-ramp on the very first tick avoids a hard pop.
        float alpha = (1.0f - lifeT) * Math.min(1.0f, lifeT * 4.0f) * 0.7f;
        if (alpha <= 0.01f) return;

        int color = ring.tier().beamColor();
        float red = ((color >> 16) & 0xFF) / 255.0f;
        float green = ((color >> 8) & 0xFF) / 255.0f;
        float blue = (color & 0xFF) / 255.0f;

        double cx = ring.x() - camera.x;
        double cy = ring.y() + Y_LIFT - camera.y;
        double cz = ring.z() - camera.z;

        pose.pushPose();
        org.joml.Matrix4f matrix = pose.last().pose();

        // A flat annulus: for each segment, two triangles between the inner and outer edge. Wound both
        // ways so the ring is visible from above and below — lightning() culls back faces.
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = (i / (double) SEGMENTS) * Math.PI * 2.0;
            double a1 = ((i + 1) / (double) SEGMENTS) * Math.PI * 2.0;
            float cos0 = (float) Math.cos(a0), sin0 = (float) Math.sin(a0);
            float cos1 = (float) Math.cos(a1), sin1 = (float) Math.sin(a1);

            float ix0 = (float) (cx + cos0 * inner), iz0 = (float) (cz + sin0 * inner);
            float ox0 = (float) (cx + cos0 * outer), oz0 = (float) (cz + sin0 * outer);
            float ix1 = (float) (cx + cos1 * inner), iz1 = (float) (cz + sin1 * inner);
            float ox1 = (float) (cx + cos1 * outer), oz1 = (float) (cz + sin1 * outer);
            float y = (float) cy;

            // Inner edge dimmer, outer (leading) edge brighter — the shockwave's face.
            quad(additive, matrix,
                    ix0, y, iz0, ox0, y, oz0, ox1, y, oz1, ix1, y, iz1,
                    red, green, blue, alpha);
        }

        pose.popPose();
    }

    /**
     * One ring-band quad, emitted with both windings — {@link RenderType#lightning()} culls back faces, and
     * a ground ring seen from below (a wielder looking up through it) must still render.
     */
    private static void quad(VertexConsumer vc, org.joml.Matrix4f m,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float r, float g, float b, float a) {
        vc.vertex(m, ax, ay, az).color(r, g, b, a).endVertex();
        vc.vertex(m, bx, by, bz).color(r, g, b, a).endVertex();
        vc.vertex(m, cx, cy, cz).color(r, g, b, a).endVertex();
        vc.vertex(m, dx, dy, dz).color(r, g, b, a).endVertex();

        vc.vertex(m, dx, dy, dz).color(r, g, b, a).endVertex();
        vc.vertex(m, cx, cy, cz).color(r, g, b, a).endVertex();
        vc.vertex(m, bx, by, bz).color(r, g, b, a).endVertex();
        vc.vertex(m, ax, ay, az).color(r, g, b, a).endVertex();
    }
}
