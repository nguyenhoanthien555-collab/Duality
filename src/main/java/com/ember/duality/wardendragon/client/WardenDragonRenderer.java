package com.ember.duality.wardendragon.client;

import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.wardendragon.WardenDragonAttack;
import com.ember.duality.wardendragon.WardenDragonEntity;
import com.ember.duality.wardendragon.client.mesh.WeightedMeshEntityRenderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Production renderer for the activated full G1 weighted mesh, plus the telegraph overlay: the true
 * danger shape of the attack the server says is winding up, drawn as coded geometry through
 * {@link RenderType#lightning()}.
 *
 * <p>WHY THE OVERLAY IS GEOMETRY AND WHY IT IS SERVER-AUTHORITATIVE. The fight always had authored
 * telegraphs - wind-up windows, a charge cue, server particle rings - but the owner's client runs
 * particles at Minimal, and {@code LevelRenderer#addParticleInternal} drops every non-forced particle
 * at that setting, so the entire visual half of the warning was invisible and every attack read as
 * arriving from nowhere. The overlay draws quads in the render pass instead, which no options-screen
 * setting can switch off - the same finding that moved the reaction visuals onto this path - and it
 * reads only what the server published: the synched telegraph attack and, where the damage lands
 * somewhere other than at the dragon, the synched anchor. The client guesses nothing about the
 * animation clock, so the shape the player sees and the volume the server resolves cannot disagree.
 *
 * <p>THE SHAPE IS THE VOLUME. Radials draw a rim ring at their own reach with a faint fill;
 * directional attacks draw four concentric bands spanning the authored arc width, hottest at the
 * rim; scaled second markers add the expansion ring at the scaled radius; anchored casts and the
 * two-clip wind-up draw at the anchor - the wind-up drawing its partner's landing zone, which is
 * the entire idea of a dive: the rise shows where the impact will come down. The arc's heading is
 * the body's interpolated yaw plus the attack's own axis offset, and its width is the same
 * {@code acos(arcDot)} the impact volume and the selection brain use, so all three read one shape.
 *
 * <p>The overlay is ground geometry in world blocks, drawn after {@code super.render} on the entry
 * pose - the render scale that brings the mesh down to its hitbox applies inside {@code super}'s
 * own pushed frame and is balanced by the time it returns, so the overlay neither inherits the
 * scale nor disturbs the G1 pipeline.
 */
public final class WardenDragonRenderer
        extends WeightedMeshEntityRenderer<WardenDragonEntity> {

    /** The sculk teal every telegraph shape breathes in. */
    private static final float TELEGRAPH_RED = 0.30F;
    private static final float TELEGRAPH_GREEN = 0.95F;
    private static final float TELEGRAPH_BLUE = 0.80F;

    /** How far off the ground the shapes sit: above the terrain, below the dragon's feet geometry. */
    private static final double GROUND_LIFT = 0.08D;

    /** The arc band alphas, inner to rim - the rim is the true edge, so the rim is the loudest. */
    private static final float[] BAND_ALPHAS = {0.14F, 0.22F, 0.32F, 0.55F};

    public WardenDragonRenderer(EntityRendererProvider.Context context) {
        super(context, new WardenDragonModel(), true);
        // GeckoLib applies this through preRender -> scaleModelForRender, which scales the pose
        // stack before any bone is walked - so it reaches both skinning paths: the CPU emitter and
        // the GPU pipeline's pose uniform both read poseStack.last() after it.
        withScale(WardenDragonEntity.RENDER_SCALE, WardenDragonEntity.RENDER_SCALE);
    }

    @Override
    public void render(WardenDragonEntity entity, float entityYaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);

        WardenDragonAttack telegraph = entity.telegraphAttack();
        if (telegraph == null) {
            return;
        }
        // A wind-up's promise is its partner's landing zone: the dive rise draws the impact half's
        // volume at the captured anchor, not its own marker-less body.
        WardenDragonAttack shape = telegraph;
        if (telegraph.followUpClip() != null) {
            WardenDragonAttack partner = WardenDragonAttack.byClip(telegraph.followUpClip());
            if (partner != null) {
                shape = partner;
            }
        }
        this.drawTelegraph(entity, shape, entity.telegraphAnchor(), partialTicks, poseStack, buffer);
    }

    /**
     * Faces the mesh the way the fight does. The G1 source is authored looking down +Z, but a mob's
     * forward is -Z: {@code getYRot()} - which the damage volumes and the target-facing brain both
     * read - points the head-on arc one way while the unturned mesh showed its tail. Everything that
     * deals or aims damage already agreed with the yaw; only the drawn body disagreed, so the fix is a
     * half-turn on the mesh alone. This runs inside {@code super.render}'s pushed frame and is undone
     * before it returns, so the telegraph overlay - drawn afterwards on the entry pose - is untouched.
     */
    @Override
    protected void applyRotations(WardenDragonEntity animatable, PoseStack poseStack,
                                  float ageInTicks, float rotationYaw, float partialTick) {
        super.applyRotations(animatable, poseStack, ageInTicks, rotationYaw, partialTick);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
    }

    /**
     * Draws the attack's danger shape: at the anchor when one was published - the anchored casts and
     * the wind-ups, the only attacks whose damage arrives somewhere other than at the dragon - and at
     * the dragon's own feet otherwise.
     */
    private void drawTelegraph(WardenDragonEntity entity, WardenDragonAttack attack,
                               @Nullable Vec3 anchor, float partialTicks,
                               PoseStack poseStack, MultiBufferSource buffer) {
        VertexConsumer consumer = buffer.getBuffer(RenderType.lightning());
        float time = entity.tickCount + partialTicks;
        float breathe = 0.55F + 0.25F * Mth.sin(time * 0.35F);
        double reach = attack.horizontalReach(entity.getBbWidth());

        if (anchor != null) {
            poseStack.pushPose();
            poseStack.translate(
                    anchor.x - Mth.lerp(partialTicks, entity.xOld, entity.getX()),
                    anchor.y - Mth.lerp(partialTicks, entity.yOld, entity.getY()),
                    anchor.z - Mth.lerp(partialTicks, entity.zOld, entity.getZ()));
        }
        PoseStack.Pose pose = poseStack.last();
        try {
            if (attack.isRadial()) {
                this.drawRadial(consumer, pose, reach, attack.secondaryReachScale(), breathe);
            } else {
                this.drawDirectional(consumer, pose, entity, attack, reach, partialTicks, breathe);
            }
        } finally {
            if (anchor != null) {
                poseStack.popPose();
            }
        }
    }

    /** A radial's footprint: faint fill to the reach, hot rim at the edge, expansion ring if scaled. */
    private void drawRadial(VertexConsumer consumer, PoseStack.Pose pose, double reach,
                            double secondaryReachScale, float breathe) {
        double rimThickness = Math.max(0.3D, reach * 0.05D);
        ReactionShapes.disc(pose, consumer, GROUND_LIFT, reach - rimThickness, 40,
                TELEGRAPH_RED, TELEGRAPH_GREEN, TELEGRAPH_BLUE, 0.25F * breathe);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT, reach - rimThickness, reach, 40,
                TELEGRAPH_RED, TELEGRAPH_GREEN, TELEGRAPH_BLUE, 0.55F * breathe);
        if (secondaryReachScale > 1.0D) {
            double outer = reach * secondaryReachScale;
            ReactionShapes.ring(pose, consumer, GROUND_LIFT, outer - rimThickness * 0.6D, outer, 48,
                    TELEGRAPH_RED, TELEGRAPH_GREEN, TELEGRAPH_BLUE, 0.30F * breathe);
        }
    }

    /**
     * A directional's lane: four concentric bands of the authored arc width. The heading is the
     * body's interpolated yaw plus the attack's own axis offset; the width is the same
     * {@code acos(arcDot)} the impact volume tests with, so the band's edge is the true damage edge.
     */
    private void drawDirectional(VertexConsumer consumer, PoseStack.Pose pose,
                                 WardenDragonEntity entity, WardenDragonAttack attack,
                                 double reach, float partialTicks, float breathe) {
        float bodyYaw = Mth.rotLerp(partialTicks, entity.yBodyRotO, entity.yBodyRot);
        // directionFromRotation lays (x, z) as (-sin(yaw), cos(yaw)); the shape library lays angles
        // as (cos(a), sin(a)), so the axis the volume points along is yaw + 90 in its convention.
        double axisAngle = Math.toRadians(bodyYaw + attack.axisOffsetDegrees() + 90.0D);
        double halfWidth = Math.acos(Math.min(1.0D, attack.arcDot()));
        for (int band = 0; band < BAND_ALPHAS.length; band++) {
            double outer = reach * (0.4D + 0.2D * band);
            ReactionShapes.arc(pose, consumer, GROUND_LIFT, outer, reach * 0.2D,
                    axisAngle - halfWidth, 2.0D * halfWidth, 24,
                    TELEGRAPH_RED, TELEGRAPH_GREEN, TELEGRAPH_BLUE, BAND_ALPHAS[band] * breathe);
        }
    }
}
