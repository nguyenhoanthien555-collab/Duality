package com.ember.duality.saber.client;

import com.ember.duality.Duality;
import com.ember.duality.saber.SaberArc;
import com.ember.duality.saber.SaberAttackState;
import com.ember.duality.saber.SaberSlashPacket;
import com.ember.duality.saber.SaberTier;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Secret Saber's slash trail — a swept ribbon that follows the blade's actual trajectory.
 *
 * <p>The trail is geometry, not particles, for the same reason the reaction visuals are: a quad
 * drawn in the render pass survives the client's particle setting, and a slash that vanished at
 * {@code particles: Minimal} would be the weapon's whole identity gone. It is built the way the
 * brief demands — the blade's transform is sampled along {@link SaberArc}'s curve through the
 * active window, and every consecutive pair of samples becomes one quad of the swept surface:
 *
 * <pre>
 * base[0]──────base[1]──────base[2]      (the hilt anchor's path)
 *    ╲            ╲            ╲
 *     ╲   quad0    ╲   quad1    ╲        (the blade plane, swept)
 *      ╲            ╲            ╲
 *    tip[0]──────tip[1]──────tip[2]      (the blade tip's path)
 * </pre>
 *
 * <p><b>Variant colour is one parameter.</b> GREEN renders additively through
 * {@link RenderType#lightning()} — the house language for energy, the same path the reaction
 * rings use. BLACK cannot be additive (additive blending cannot darken, so a black additive quad
 * is invisible), so the black tier renders through the one custom translucent type
 * ({@link SaberRenderTypes#SABER_TRAIL}): a near-black body with a thin white-hot additive edge,
 * which reads as black energy rather than a hole. One renderer, one ribbon builder, two materials.
 *
 * <p><b>Cost.</b> The record list is pruned during render (no tick handler, no allocation while
 * idle): a wielder not swinging costs one empty-list check. Bounded on every axis — at most
 * {@link #MAX_ACTIVE} live slashes, {@link SaberArc#SAMPLES} samples each, one small record per
 * swing, records die with the swing plus a short fade.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class SaberTrailRenderer {

    /** Concurrent live slashes this renderer will hold. Oldest pruned first. */
    public static final int MAX_ACTIVE = 16;

    /**
     * How long a finished swing's ribbon lingers, in ticks past {@link SaberAttackState#TOTAL_TICKS}.
     * The fade-out tail of the visual — short, so the trail reads as motion, not as smoke.
     */
    public static final int FADE_TICKS = 3;

    /** Reusable sample buffers — per-frame allocation is zero once these exist. */
    private static final Vec3[] BASE_SAMPLES = new Vec3[SaberArc.SAMPLES];
    private static final Vec3[] TIP_SAMPLES = new Vec3[SaberArc.SAMPLES];

    private static final List<Slash> ACTIVE = new ArrayList<>();

    /** One live slash: everything the ribbon needs, all of it derived from the packet. */
    private record Slash(UUID wielderId, SaberAttackState.SlashDirection direction,
                         SaberTier tier, long startTick) {}

    private SaberTrailRenderer() {}

    // ------------------------------------------------------------------
    // Ingest
    // ------------------------------------------------------------------

    /**
     * The packet entry point — {@code SaberSlashPacket.handle} calls this on the client. One swing
     * in, one record out; the record's age is computed from the level's game time at render, so a
     * late-arriving packet still renders the correct slice of the swing.
     */
    public static void onSwing(SaberSlashPacket packet) {
        if (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        ACTIVE.add(new Slash(packet.wielderId(), packet.direction(), packet.tier(), packet.startTick()));
    }

    /** Drops every live slash — client logout, so records never leak into the next world. */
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
        ACTIVE.removeIf(slash ->
                now - slash.startTick() >= SaberAttackState.TOTAL_TICKS + FADE_TICKS);
        if (ACTIVE.isEmpty()) return;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer additive = buffers.getBuffer(RenderType.lightning());
        VertexConsumer dark = buffers.getBuffer(SaberRenderTypes.SABER_TRAIL);
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();

        for (Slash slash : ACTIVE) {
            // The wielder is always a player (the swing trigger is player input); the fallback to
            // arbitrary entities does not exist on the client lookup, and none is needed.
            Entity wielder = level.getPlayerByUUID(slash.wielderId());
            if (wielder == null) continue;

            float age = (now - slash.startTick()) + event.getPartialTick();
            renderRibbon(pose, additive, dark, camera, wielder, slash, age);
        }

        buffers.endBatch(RenderType.lightning());
        buffers.endBatch(SaberRenderTypes.SABER_TRAIL);
    }

    /**
     * One slash's ribbon: sample the blade's trajectory across the <em>whole</em> arc, weight each
     * segment by how recently the blade passed through it, and fade the whole ribbon with age.
     *
     * <p>The per-segment weighting is what makes the ribbon read as motion rather than as a static
     * arc decal: the trail is brightest just behind the blade's current position and darkens
     * toward both ends of the sweep, exactly the way a real afterimage behaves.
     */
    private static void renderRibbon(PoseStack pose, VertexConsumer additive, VertexConsumer dark,
                                     Vec3 camera, Entity wielder, Slash slash, float age) {
        // Progress through the whole swing, for fade; and through the arc, for segment weighting.
        float total = SaberAttackState.TOTAL_TICKS + FADE_TICKS;
        float lifeT = Math.min(1.0f, age / total);
        float fade = 1.0f - lifeT;
        if (fade <= 0.0f) return;

        sampleTrajectory(wielder, slash.direction());

        int color = slash.tier().energyColor();
        float red = ((color >> 16) & 0xFF) / 255.0f;
        float green = ((color >> 8) & 0xFF) / 255.0f;
        float blue = (color & 0xFF) / 255.0f;

        // The blade's current position through the arc, for the trailing-brightness weighting.
        double arcT = Math.max(0.0, Math.min(1.0,
                (age - SaberAttackState.WINDUP_TICKS) / (double) SaberAttackState.ACTIVE_TICKS));

        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);

        for (int i = 0; i < SaberArc.SAMPLES - 1; i++) {
            // Segment midpoint progress through the arc; brightness peaks where the blade is now.
            double segT = (i + 0.5) / (double) (SaberArc.SAMPLES - 1);
            double distance = Math.abs(segT - arcT);
            // A soft triangular falloff behind the blade's current arc position.
            float segment = (float) Math.max(0.12, 1.0 - distance * 1.6);

            // Taper toward both ends of the sweep: the ribbon narrows at the wind-up and the
            // follow-through, widest at mid-swing where the blade moves fastest.
            float taper = (float) (Math.sin(Math.PI * segT) * 0.75 + 0.25);

            float alpha = fade * segment * taper;

            Vec3 baseA = BASE_SAMPLES[i];
            Vec3 tipA = TIP_SAMPLES[i];
            Vec3 baseB = BASE_SAMPLES[i + 1];
            Vec3 tipB = TIP_SAMPLES[i + 1];

            if (slash.tier() == SaberTier.BLACK) {
                // BLACK: the body is truly dark through the translucent pass, with a thin
                // white-hot additive edge strip along the blade-tip side of every segment — a
                // zero-width degenerate quad renders nothing, so the edge is a real strip,
                // 12% of the blade length in from the tip line.
                Vec3 edgeA = tipA.lerp(baseA, 0.12);
                Vec3 edgeB = tipB.lerp(baseB, 0.12);
                quad(dark, baseA, tipA, tipB, baseB,
                        red, green, blue, alpha * 0.85f);
                quad(additive, tipA, edgeA, edgeB, tipB,
                        1.0f, 1.0f, 1.0f, alpha * 0.5f);
            } else {
                // GREEN: the whole ribbon is additive energy, core-whitened at the current
                // blade position by the segment weighting.
                float whiten = segment * 0.45f;
                quad(additive, baseA, tipA, tipB, baseB,
                        Math.min(1.0f, red + whiten),
                        Math.min(1.0f, green + whiten),
                        Math.min(1.0f, blue + whiten),
                        alpha);
            }
        }

        pose.popPose();
    }

    /**
     * Samples the blade's base (hilt anchor) and tip through the full arc into the shared buffers.
     *
     * <p>The anchor rides the wielder's body: eye height minus a hand's offset, out to the right
     * of centre the way a main-hand hilt sits. The blade direction is the wielder's look vector
     * rotated by {@link SaberArc#yawAt}/{@link SaberArc#pitchAt} — the same curve the animation
     * clips keyframe — extended to {@link SaberArc#BLADE_LENGTH}.
     */
    private static void sampleTrajectory(Entity wielder, SaberAttackState.SlashDirection direction) {
        double anchorY = wielder.getEyeHeight() - 0.3;
        Vec3 look = wielder.getLookAngle();
        // The wielder's facing yaw/pitch, recovered from the look vector so the sample math uses
        // exactly the render-facing basis.
        float yaw = (float) (Math.toDegrees(Math.atan2(-look.x, look.z)));
        float pitch = (float) (Math.toDegrees(-Math.asin(Mth.clamp(look.y, -1.0, 1.0))));

        for (int i = 0; i < SaberArc.SAMPLES; i++) {
            double t = i / (double) (SaberArc.SAMPLES - 1);
            double yawDeg = yaw + SaberArc.yawAt(direction, t);
            double pitchDeg = Mth.clamp(pitch + SaberArc.pitchAt(direction, t), -89.0, 89.0);

            double yawRad = Math.toRadians(yawDeg);
            double pitchRad = Math.toRadians(pitchDeg);
            double cosPitch = Math.cos(pitchRad);
            Vec3 dir = new Vec3(
                    -Math.sin(yawRad) * cosPitch,
                    -Math.sin(pitchRad),
                    Math.cos(yawRad) * cosPitch);

            // The hilt anchor: slightly out to the right (main hand) and following the arc's yaw
            // only loosely — the hand travels less than the tip does, which is what makes the
            // ribbon read as a sword sweep rather than a radar dial.
            double anchorYawDeg = yaw + SaberArc.yawAt(direction, t) * 0.25;
            double anchorYawRad = Math.toRadians(anchorYawDeg);
            Vec3 base = wielder.position().add(
                    -Math.sin(anchorYawRad) * 0.4,
                    anchorY,
                    Math.cos(anchorYawRad) * 0.4);

            BASE_SAMPLES[i] = base;
            TIP_SAMPLES[i] = base.add(dir.scale(SaberArc.BLADE_LENGTH));
        }
    }

    /**
     * One ribbon quad, emitted with both windings — {@code RenderType.lightning()} culls back
     * faces, and a trail seen from the far side of the swing must still render.
     */
    private static void quad(VertexConsumer consumer,
                             Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                             float red, float green, float blue, float alpha) {
        if (alpha <= 0.01f) return;
        consumer.vertex(a.x, a.y, a.z).color(red, green, blue, alpha).endVertex();
        consumer.vertex(b.x, b.y, b.z).color(red, green, blue, alpha).endVertex();
        consumer.vertex(c.x, c.y, c.z).color(red, green, blue, alpha).endVertex();
        consumer.vertex(d.x, d.y, d.z).color(red, green, blue, alpha).endVertex();

        consumer.vertex(d.x, d.y, d.z).color(red, green, blue, alpha).endVertex();
        consumer.vertex(c.x, c.y, c.z).color(red, green, blue, alpha).endVertex();
        consumer.vertex(b.x, b.y, b.z).color(red, green, blue, alpha).endVertex();
        consumer.vertex(a.x, a.y, a.z).color(red, green, blue, alpha).endVertex();
    }
}
