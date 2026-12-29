package com.ember.duality.element.projectile.client;

import com.ember.duality.Duality;
import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.element.projectile.SkillProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Capped client-side ring-buffer ribbon trail renderer for {@link SkillProjectile}.
 *
 * <p>Replaces heavy per-tick particle wake spam with sleek, camera-independent tapered ribbon
 * strips that fade cleanly to zero alpha, work at {@code Particles: Minimal}, and self-prune on
 * entity removal, logout, and dimension change.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ProjectileTrailRenderer {

    private static final int MAX_TRACKED = 64;
    private static final int MAX_SAMPLES = 10;
    private static final double MAX_DISTANCE_SQR = 40.0 * 40.0;
    private static final double MIN_SAMPLE_STEP_SQR = 0.04;

    private static final Map<Integer, TrailBuffer> TRAILS = new LinkedHashMap<>();

    private static final class TrailBuffer {
        final double[] xs = new double[MAX_SAMPLES];
        final double[] ys = new double[MAX_SAMPLES];
        final double[] zs = new double[MAX_SAMPLES];
        int head = 0;
        int count = 0;
        int lastTick = -1;
        long lastSeenGameTime = 0L;

        void push(double x, double y, double z, int tick, long gameTime) {
            if (count > 0 && tick == lastTick) {
                int prev = (head - 1 + MAX_SAMPLES) % MAX_SAMPLES;
                double dx = x - xs[prev];
                double dy = y - ys[prev];
                double dz = z - zs[prev];
                if (dx * dx + dy * dy + dz * dz < MIN_SAMPLE_STEP_SQR) {
                    return;
                }
            }
            xs[head] = x;
            ys[head] = y;
            zs[head] = z;
            head = (head + 1) % MAX_SAMPLES;
            if (count < MAX_SAMPLES) count++;
            lastTick = tick;
            lastSeenGameTime = gameTime;
        }
    }

    private ProjectileTrailRenderer() {}

    /** Clears all cached trail buffers (called on logout and dimension change). */
    public static void clear() {
        TRAILS.clear();
    }

    /** Records the projectile's interpolated position into its capped ring buffer. */
    public static void recordSample(@Nonnull SkillProjectile entity, float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (entity.distanceToSqr(mc.player) > MAX_DISTANCE_SQR) return;

        int id = entity.getId();
        TrailBuffer buf = TRAILS.get(id);
        if (buf == null) {
            if (TRAILS.size() >= MAX_TRACKED) {
                Iterator<Integer> it = TRAILS.keySet().iterator();
                if (it.hasNext()) {
                    it.next();
                    it.remove();
                }
            }
            buf = new TrailBuffer();
            TRAILS.put(id, buf);
        }

        double x = Mth.lerp(partialTicks, entity.xOld, entity.getX());
        double y = Mth.lerp(partialTicks, entity.yOld, entity.getY());
        double z = Mth.lerp(partialTicks, entity.zOld, entity.getZ());
        buf.push(x, y, z, entity.tickCount, mc.level.getGameTime());
    }

    /** Compatibility entry point drawing the glow ribbon trail directly. */
    public static void renderTrail(
            @Nonnull SkillProjectile entity,
            float yaw,
            float partialTicks,
            @Nonnull PoseStack poseStack,
            @Nonnull MultiBufferSource buffer,
            int packedLight
    ) {
        recordSample(entity, partialTicks);
        Vec3 entPos = new Vec3(
                Mth.lerp(partialTicks, entity.xOld, entity.getX()),
                Mth.lerp(partialTicks, entity.yOld, entity.getY()),
                Mth.lerp(partialTicks, entity.zOld, entity.getZ()));
        String style = ProjectileRenderer.resolveStyle(entity);
        VertexConsumer glow = buffer.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        renderGlowTrail(entity, style, entPos, poseStack.last(), glow);
    }

    static void renderDarkTrail(@Nonnull SkillProjectile entity, String style,
                                Vec3 entPos, PoseStack.Pose pose, VertexConsumer dark) {
        if (!"shadow_bolt".equals(style) && !"void_orb".equals(style)) return;
        TrailBuffer buf = TRAILS.get(entity.getId());
        if (buf == null || buf.count < 2) return;
        emitRibbon(buf, entPos, pose, dark, 0.095, 0.04f, 0.01f, 0.07f, 0.42f);
    }

    static void renderGlowTrail(@Nonnull SkillProjectile entity, String style,
                                Vec3 entPos, PoseStack.Pose pose, VertexConsumer glow) {
        TrailBuffer buf = TRAILS.get(entity.getId());
        if (buf == null || buf.count < 2) return;
        float[] rgb = colorForStyle(style);
        double maxWidth = switch (style) {
            case "fireball", "void_orb" -> 0.14;
            case "water_blade", "wind_blade" -> 0.12;
            case "radiant_beam" -> 0.10;
            default -> 0.085;
        };
        float alpha = ("void_orb".equals(style) || "shadow_bolt".equals(style)) ? 0.22f : 0.26f;
        emitRibbon(buf, entPos, pose, glow, maxWidth, rgb[0], rgb[1], rgb[2], alpha);
    }

    private static void emitRibbon(TrailBuffer buf, Vec3 entPos, PoseStack.Pose pose,
                                   VertexConsumer consumer, double maxWidth,
                                   float r, float g, float b, float maxAlpha) {
        int n = buf.count;
        int startIdx = (buf.head - n + MAX_SAMPLES) % MAX_SAMPLES;

        for (int i = 0; i < n - 1; i++) {
            int i0 = (startIdx + i) % MAX_SAMPLES;
            int i1 = (startIdx + i + 1) % MAX_SAMPLES;

            float t0 = (float) i / (n - 1);
            float t1 = (float) (i + 1) / (n - 1);
            double w0 = maxWidth * 0.5 * t0;
            double w1 = maxWidth * 0.5 * t1;
            float a0 = maxAlpha * t0 * t0;
            float a1 = maxAlpha * t1 * t1;

            double x0 = buf.xs[i0] - entPos.x;
            double y0 = buf.ys[i0] - entPos.y;
            double z0 = buf.zs[i0] - entPos.z;

            double x1 = buf.xs[i1] - entPos.x;
            double y1 = buf.ys[i1] - entPos.y;
            double z1 = buf.zs[i1] - entPos.z;

            // Crossed horizontal & vertical strips so the ribbon reads smoothly from every angle.
            ReactionShapes.quadSingleAlpha(pose, consumer,
                    x0 - w0, y0, z0, a0,
                    x0 + w0, y0, z0, a0,
                    x1 + w1, y1, z1, a1,
                    x1 - w1, y1, z1, a1,
                    r, g, b);
            ReactionShapes.quadSingleAlpha(pose, consumer,
                    x0, y0 - w0, z0, a0 * 0.85f,
                    x0, y0 + w0, z0, a0 * 0.85f,
                    x1, y1 + w1, z1, a1 * 0.85f,
                    x1, y1 - w1, z1, a1 * 0.85f,
                    r, g, b);
        }
    }

    static float[] colorForStyle(String style) {
        return switch (style) {
            case "fireball" -> new float[]{1.00f, 0.48f, 0.10f};
            case "ice_spear" -> new float[]{0.62f, 0.94f, 1.00f};
            case "chain_bolt", "lightning_orb" -> new float[]{0.65f, 0.90f, 1.00f};
            case "water_blade" -> new float[]{0.28f, 0.78f, 1.00f};
            case "wind_blade" -> new float[]{0.76f, 0.98f, 0.90f};
            case "rock_spike" -> new float[]{0.82f, 0.62f, 0.30f};
            case "poison_dart" -> new float[]{0.66f, 0.96f, 0.24f};
            case "thorn_whip" -> new float[]{0.38f, 0.88f, 0.36f};
            case "holy_arrow" -> new float[]{1.00f, 0.92f, 0.56f};
            case "radiant_beam" -> new float[]{1.00f, 0.96f, 0.76f};
            case "shadow_bolt", "void_orb" -> new float[]{0.64f, 0.24f, 0.96f};
            default -> new float[]{0.70f, 0.58f, 1.00f};
        };
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof SkillProjectile) {
            TRAILS.remove(event.getEntity().getId());
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || TRAILS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            TRAILS.clear();
            return;
        }
        long now = mc.level.getGameTime();
        TRAILS.values().removeIf(buf -> now - buf.lastSeenGameTime > 20L);
    }
}
