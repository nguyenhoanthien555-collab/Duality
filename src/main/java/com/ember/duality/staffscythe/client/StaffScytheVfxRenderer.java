package com.ember.duality.staffscythe.client;

import com.ember.duality.Duality;
import com.ember.duality.client.vfx.DualityVfxRenderTypes;
import com.ember.duality.staffscythe.EquinoxStaffScytheMechanics;
import com.ember.duality.staffscythe.StaffScytheVfxPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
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
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pure 3D volumetric light-streak VFX renderer for Equinox Staff-Scythe.
 *
 * <p>Rendered during {@link RenderLevelStageEvent.Stage#AFTER_ENTITIES} (before clouds and water)
 * using {@link DualityVfxRenderTypes#DARK_STREAK} and {@link DualityVfxRenderTypes#ADD_STREAK}
 * ({@code LEQUAL_DEPTH_TEST}, zero flat glowing PNG slabs, zero wall/cloud bleed-through).
 * Every sword, slash, helix beam, and Heaven's Gate ring is sculpted from crisp tapered 3D
 * diamond/ribbon geometry matching {@code EclipseSwordQiRenderer}.</p>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class StaffScytheVfxRenderer {

    private static final int MAX_ACTIVE = 128;
    private static final double CULL_DIST_SQ = 60.0 * 60.0;
    private static final List<Vfx> ACTIVE = new CopyOnWriteArrayList<>();
    private static final List<Vfx> VISIBLE_SCRATCH = new ArrayList<>(MAX_ACTIVE);
    private static final List<Vfx> EXPIRED_SCRATCH = new ArrayList<>(32);
    private static final Map<Integer, ClientRing> RINGS = new ConcurrentHashMap<>();

    // High-contrast ink + refined Xianxia light palette
    private static final float INK_R = 0.05f, INK_G = 0.03f, INK_B = 0.11f;
    private static final float GOLD_R = 1.00f, GOLD_G = 0.84f, GOLD_B = 0.42f;
    private static final float AMBER_R = 1.00f, AMBER_G = 0.62f, AMBER_B = 0.24f;
    private static final float WHITE_R = 1.00f, WHITE_G = 0.99f, WHITE_B = 0.96f;
    private static final float VIOLET_R = 0.72f, VIOLET_G = 0.36f, VIOLET_B = 1.00f;
    private static final float INDIGO_R = 0.34f, INDIGO_G = 0.20f, INDIGO_B = 0.86f;
    private static final float CYAN_R = 0.42f, CYAN_G = 0.92f, CYAN_B = 1.00f;

    private record Vfx(byte kind, double x, double y, double z, double tx, double ty, double tz,
                       boolean awakened, float power, long startTick, int lifeTicks) {}
    private record ClientRing(int swords, long expireTick, boolean awakened) {}

    private StaffScytheVfxRenderer() {}

    public static void enqueue(byte kind, double x, double y, double z,
                               double tx, double ty, double tz, boolean awakened, float power) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();

        if (kind == StaffScytheVfxPacket.KIND_SWORD_RING) {
            int entityId = (int) Math.round(tx);
            int dur = Math.max(20, (int) tz);
            RINGS.put(entityId, new ClientRing(Math.max(1, (int) power), now + dur, awakened));
            return;
        }
        if (kind == StaffScytheVfxPacket.KIND_SWORD_RING_CLEAR) {
            RINGS.remove((int) Math.round(tx));
            return;
        }

        while (ACTIVE.size() >= MAX_ACTIVE) {
            int dropIdx = 0;
            for (int i = 0; i < ACTIVE.size(); i++) {
                byte k = ACTIVE.get(i).kind;
                if (k != StaffScytheVfxPacket.KIND_SKY_GATE && k != StaffScytheVfxPacket.KIND_GIANT_SWORD) {
                    dropIdx = i;
                    break;
                }
            }
            ACTIVE.remove(dropIdx);
        }
        int life = switch (kind) {
            case StaffScytheVfxPacket.KIND_ASTRAL_BOLT -> 14;
            case StaffScytheVfxPacket.KIND_ECLIPSE_REAP -> 10;
            case StaffScytheVfxPacket.KIND_SCYTHE_CIRCLE -> 16;
            case StaffScytheVfxPacket.KIND_SWORD_FLIGHT -> 12;
            case StaffScytheVfxPacket.KIND_SWORD_PLANTED -> EquinoxStaffScytheMechanics.PLANTED_LIFE_TICKS;
            case StaffScytheVfxPacket.KIND_SKY_GATE -> 38;
            case StaffScytheVfxPacket.KIND_GIANT_SWORD -> 22;
            case StaffScytheVfxPacket.KIND_TOTAL_EQUINOX -> 22;
            case StaffScytheVfxPacket.KIND_TRANSFORM_STAFF, StaffScytheVfxPacket.KIND_TRANSFORM_SCYTHE -> 12;
            default -> 12;
        };
        ACTIVE.add(new Vfx(kind, x, y, z, tx, ty, tz, awakened, power, now, life));
    }

    public static void clear() {
        ACTIVE.clear();
        RINGS.clear();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        if (ACTIVE.isEmpty() && RINGS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        float partial = event.getPartialTick();
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.getPosition();
        PoseStack pose = event.getPoseStack();

        VISIBLE_SCRATCH.clear();
        EXPIRED_SCRATCH.clear();
        for (Vfx v : ACTIVE) {
            float rawAge = (now - v.startTick) + partial;
            if (now + 2 < v.startTick || rawAge >= v.lifeTicks) {
                EXPIRED_SCRATCH.add(v);
                continue;
            }
            double dx = v.x - cam.x, dy = v.y - cam.y, dz = v.z - cam.z;
            if (dx * dx + dy * dy + dz * dz > CULL_DIST_SQ) continue;
            VISIBLE_SCRATCH.add(v);
        }
        if (!EXPIRED_SCRATCH.isEmpty()) ACTIVE.removeAll(EXPIRED_SCRATCH);
        RINGS.entrySet().removeIf(e -> now > e.getValue().expireTick());
        if (VISIBLE_SCRATCH.isEmpty() && RINGS.isEmpty()) return;
        List<Vfx> visible = VISIBLE_SCRATCH;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4f mat = pose.last().pose();

        // PASS 1: Dark-obsidian razor cores & contrast spines (makes light streaks razor-sharp in daylight!)
        VertexConsumer darkVc = buffers.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
        for (Vfx v : visible) {
            float age = (now - v.startTick) + partial;
            float t = Mth.clamp(age / v.lifeTicks, 0.0F, 1.0F);
            float fade = 1.0F - t * t;
            float ox = (float) (v.x - cam.x), oy = (float) (v.y - cam.y), oz = (float) (v.z - cam.z);
            float ex = (float) (v.tx - cam.x), ey = (float) (v.ty - cam.y), ez = (float) (v.tz - cam.z);

            switch (v.kind) {
                case StaffScytheVfxPacket.KIND_ASTRAL_BOLT -> {
                    float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                    float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                    if (len < 0.05F) break;
                    float fx = dx / len, fy = dy / len, fz = dz / len;
                    float baseR = Math.min(0.40F, 0.09F + EquinoxStaffScytheMechanics.computeStaffBeamWidth(v.power) * 0.20F);
                    float w = baseR * (1.0F - t * 0.40F);
                    float originDist = Mth.sqrt(ox * ox + oy * oy + oz * oz);
                    float push = originDist < 1.35F ? Math.min(len * 0.45F, 1.35F - originDist) : 0.0F;
                    float bx = ox + fx * push, by = oy + fy * push, bz = oz + fz * push;
                    float closeFade = Mth.clamp((originDist + push) / 1.35F, 0.35F, 1.0F);
                    // Solid dark backing spine starts past near-plane (prevents see-through beam against sky/walls)
                    emitRibbonSegment(mat, darkVc, bx, by, bz, ex, ey, ez,
                            w * 0.62F, w * 0.36F, INK_R, INK_G, INK_B, fade * 0.50F * closeFade, fade * 0.28F);
                }
                case StaffScytheVfxPacket.KIND_ECLIPSE_REAP -> {
                    float yaw = (float) Math.atan2(v.tz - v.z, v.tx - v.x);
                    float r = 2.05F + easeOut(t) * 1.15F;
                    emitRazorCrescent(mat, darkVc, ox, oy + 0.12F, oz, yaw, r, 0.36F, 140.0F, 0.18F,
                            INK_R, INK_G, INK_B, fade * 0.68F);
                }
                case StaffScytheVfxPacket.KIND_SCYTHE_CIRCLE -> {
                    float intensity = EquinoxStaffScytheMechanics.computeScytheCircleIntensity(v.power);
                    float r = EquinoxStaffScytheMechanics.computeScytheCircleRadius(v.power) * (0.68F + 0.34F * easeOut(t));
                    float band = 0.28F + intensity * 0.42F;
                    float spin = age * 0.42F;
                    for (int k = 0; k < 3; k++) {
                        float yaw = spin + k * (Mth.TWO_PI / 3.0F);
                        emitRazorCrescent(mat, darkVc, ox, oy + 0.14F + k * 0.08F, oz, yaw, r, band, 132.0F,
                                (k - 1) * 0.10F, INK_R, INK_G, INK_B, fade * (0.48F + intensity * 0.30F));
                    }
                }
                case StaffScytheVfxPacket.KIND_SWORD_FLIGHT -> {
                    float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                    float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d < 0.05F) break;
                    float headT = Math.min(1.0F, easeOut(Math.min(1.0F, t * 1.35F)));
                    float hx = Mth.lerp(headT, ox, ex), hy = Mth.lerp(headT, oy, ey), hz = Mth.lerp(headT, oz, ez);
                    emitDiamondSword(mat, darkVc, hx, hy, hz, dx / d, dy / d, dz / d,
                            2.25F, 0.115F, 0.045F, INK_R, INK_G, INK_B, fade * 0.78F);
                }
                case StaffScytheVfxPacket.KIND_SWORD_PLANTED -> {
                    float pf = Math.min(1.0F, (v.lifeTicks - age) / 20.0F);
                    emitDiamondSword(mat, darkVc, ox, oy + 0.04F, oz, 0.08F, -0.99F, 0.06F,
                            2.15F, 0.105F, 0.042F, INK_R, INK_G, INK_B, pf * 0.80F);
                }
                case StaffScytheVfxPacket.KIND_GIANT_SWORD -> {
                    float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                    float d = Math.max(0.05F, Mth.sqrt(dx * dx + dy * dy + dz * dz));
                    float slam = Math.min(1.0F, t * 2.5F);
                    float len = Math.min(11.5F, Math.max(5.5F, d));
                    float w = 0.56F + Math.min(0.42F, v.power * 0.015F);
                    emitDiamondSword(mat, darkVc, Mth.lerp(slam, ox, ex), Mth.lerp(slam, oy, ey), Mth.lerp(slam, oz, ez),
                            dx / d, dy / d, dz / d, len, w, w * 0.36F, INK_R, INK_G, INK_B, fade * 0.86F);
                }
                default -> {}
            }
        }
        // Dark core swords for Aegis of Blades orbital rings so steel silhouettes pop in daylight
        for (Map.Entry<Integer, ClientRing> entry : RINGS.entrySet()) {
            var ent = mc.level.getEntity(entry.getKey());
            if (!(ent instanceof Player p)) continue;
            ClientRing cr = entry.getValue();
            float cx = (float) (Mth.lerp(partial, p.xo, p.getX()) - cam.x);
            float cy = (float) (Mth.lerp(partial, p.yo, p.getY()) + 1.15 - cam.y);
            float cz = (float) (Mth.lerp(partial, p.zo, p.getZ()) - cam.z);
            int total = Math.min(28, cr.swords);
            int innerN = total >= 8 ? Math.min(14, (total + 1) / 2) : total;
            int outerN = total - innerN;
            float time = now + partial;
            emitDiamondBladeRing(mat, darkVc, cx, cy, cz, innerN, 2.10F, time * 0.16F, 0.24F, 0.16F,
                    1.52F, 0.088F, 0.036F, INK_R, INK_G, INK_B, 0.78F);
            if (outerN > 0) {
                emitDiamondBladeRing(mat, darkVc, cx, cy + 0.18F, cz, outerN, 2.95F, -time * 0.115F, -0.29F, 0.20F,
                        1.72F, 0.095F, 0.038F, INK_R, INK_G, INK_B, 0.74F);
            }
        }
        buffers.endBatch(DualityVfxRenderTypes.DARK_STREAK);

        // PASS 2: Crisp volumetric additive light streaks, helical lasers, diamond blades & razor crescents
        VertexConsumer addVc = buffers.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        for (Vfx v : visible) {
            float age = (now - v.startTick) + partial;
            float t = Mth.clamp(age / v.lifeTicks, 0.0F, 1.0F);
            float fade = 1.0F - t * t;
            float ox = (float) (v.x - cam.x), oy = (float) (v.y - cam.y), oz = (float) (v.z - cam.z);
            float ex = (float) (v.tx - cam.x), ey = (float) (v.ty - cam.y), ez = (float) (v.tz - cam.z);

            switch (v.kind) {
                case StaffScytheVfxPacket.KIND_ASTRAL_BOLT -> {
                    float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                    float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                    if (len < 0.05F) break;
                    float fx = dx / len, fy = dy / len, fz = dz / len;
                    float baseR = Math.min(0.40F, 0.09F + EquinoxStaffScytheMechanics.computeStaffBeamWidth(v.power) * 0.20F);
                    float w = baseR * (1.05F - t * 0.45F);
                    // Push visual start safely past camera near-plane even if packet arrived close to eye
                    float originDist = Mth.sqrt(ox * ox + oy * oy + oz * oz);
                    float push = originDist < 1.35F ? Math.min(len * 0.45F, 1.35F - originDist) : 0.0F;
                    float bx = ox + fx * push, by = oy + fy * push, bz = oz + fz * push;
                    float bLen = Math.max(0.1F, len - push);
                    float closeFade = Mth.clamp((originDist + push) / 1.35F, 0.35F, 1.0F);
                    float cr = v.awakened ? CYAN_R : GOLD_R;
                    float cg = v.awakened ? CYAN_G : GOLD_G;
                    float cb = v.awakened ? CYAN_B : GOLD_B;

                    // Crisp narrow laser core + subtle outer sheath (NO screen-filling slab or hollow clip!)
                    emitRibbonSegment(mat, addVc, bx, by, bz, ex, ey, ez, w * 0.95F, w * 0.45F,
                            AMBER_R, AMBER_G, AMBER_B, fade * 0.54F * closeFade, fade * 0.28F);
                    emitRibbonSegment(mat, addVc, bx, by, bz, ex, ey, ez, w * 0.34F, w * 0.24F,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.96F * closeFade, fade * 0.78F);

                    // Dual true 3D corkscrew helical light-streaks wrapping around beam axis (starts cleanly ahead!)
                    int segs = Math.min(48, Math.max(14, (int) (bLen * 2.4F)));
                    float helixRad = w * 2.0F + 0.12F;
                    emitHelixRibbon(mat, addVc, bx, by, bz, fx, fy, fz, bLen, segs, helixRad,
                            2.4F * (bLen / 12.0F), age * 0.55F, 0.040F, cr, cg, cb, fade * 0.85F * closeFade);
                    emitHelixRibbon(mat, addVc, bx, by, bz, fx, fy, fz, bLen, segs, helixRad * 0.82F,
                            2.4F * (bLen / 12.0F), age * 0.55F + Mth.PI, 0.030F, WHITE_R, WHITE_G, WHITE_B, fade * 0.70F * closeFade);

                    // Compact geometric casting iris ring right at the Staff crystal tip (safely clear of camera!)
                    emitThinOrientedRing(mat, addVc, bx + fx * 0.25F, by + fy * 0.25F, bz + fz * 0.25F,
                            fx, fy, fz, 0.38F + easeOut(t) * 0.34F, 0.034F, 24, age * 0.18F, cr, cg, cb, fade * 0.88F * closeFade);
                    // Crisp impact star streaks
                    emitStarBurst(mat, addVc, ex, ey, ez, 8, 0.65F + easeOut(t) * 1.45F, 0.045F, age * 0.12F,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.90F);
                }
                case StaffScytheVfxPacket.KIND_ECLIPSE_REAP -> {
                    float yaw = (float) Math.atan2(v.tz - v.z, v.tx - v.x);
                    float r = 2.05F + easeOut(t) * 1.15F;
                    emitRazorCrescent(mat, addVc, ox, oy + 0.14F, oz, yaw, r, 0.46F, 144.0F, 0.18F,
                            VIOLET_R, VIOLET_G, VIOLET_B, fade * 0.82F);
                    emitRazorCrescent(mat, addVc, ox, oy + 0.17F, oz, yaw, r + 0.04F, 0.10F, 134.0F, 0.18F,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.96F);
                }
                case StaffScytheVfxPacket.KIND_SCYTHE_CIRCLE -> {
                    float intensity = EquinoxStaffScytheMechanics.computeScytheCircleIntensity(v.power);
                    float r = EquinoxStaffScytheMechanics.computeScytheCircleRadius(v.power) * (0.68F + 0.34F * easeOut(t));
                    float band = 0.24F + intensity * 0.46F;
                    float spin = age * 0.42F;
                    for (int k = 0; k < 3; k++) {
                        float yaw = spin + k * (Mth.TWO_PI / 3.0F);
                        float tilt = (k - 1) * 0.10F;
                        float yOff = oy + 0.16F + k * 0.08F;
                        emitRazorCrescent(mat, addVc, ox, yOff, oz, yaw, r, band, 138.0F, tilt,
                                k == 1 ? INDIGO_R : VIOLET_R, k == 1 ? INDIGO_G : VIOLET_G, k == 1 ? INDIGO_B : VIOLET_B,
                                fade * (0.62F + intensity * 0.30F));
                        emitRazorCrescent(mat, addVc, ox, yOff + 0.02F, oz, yaw + 0.08F, r + 0.05F, 0.09F, 128.0F, tilt,
                                WHITE_R, WHITE_G, WHITE_B, fade * 0.95F);
                        if (intensity >= 0.55F) {
                            emitRazorCrescent(mat, addVc, ox, yOff + 0.05F, oz, -yaw * 1.12F, r * 0.88F, 0.075F, 112.0F, -tilt,
                                    GOLD_R, GOLD_G, GOLD_B, fade * 0.82F);
                        }
                    }
                    // Whisper-thin outer shockwave hairline
                    emitThinFlatRing(mat, addVc, ox, oy + 0.08F, oz, r * 1.06F, 0.045F, 36,
                            VIOLET_R, VIOLET_G, VIOLET_B, fade * 0.58F);
                }
                case StaffScytheVfxPacket.KIND_SWORD_FLIGHT -> {
                    float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                    float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d < 0.05F) break;
                    float fx = dx / d, fy = dy / d, fz = dz / d;
                    boolean ret = (v.power >= 0.9F && v.power <= 1.2F);
                    float cr = ret ? VIOLET_R : (v.power >= 1.9F ? CYAN_R : GOLD_R);
                    float cg = ret ? VIOLET_G : (v.power >= 1.9F ? CYAN_G : GOLD_G);
                    float cb = ret ? VIOLET_B : (v.power >= 1.9F ? CYAN_B : GOLD_B);
                    float headT = Math.min(1.0F, easeOut(Math.min(1.0F, t * 1.35F)));
                    float tailT = Math.max(0.0F, headT - 0.58F);
                    float hx = Mth.lerp(headT, ox, ex), hy = Mth.lerp(headT, oy, ey), hz = Mth.lerp(headT, oz, ez);
                    float tx = Mth.lerp(tailT, ox, ex), ty = Mth.lerp(tailT, oy, ey), tz = Mth.lerp(tailT, oz, ez);
                    // Crisp tapered slipstream streak behind the blade
                    emitRibbonSegment(mat, addVc, tx, ty, tz, hx, hy, hz, 0.012F, 0.068F,
                            cr, cg, cb, 0.0F, fade * 0.68F);
                    // Glowing edge along real 3D diamond sword
                    emitDiamondSword(mat, addVc, hx, hy, hz, fx, fy, fz,
                            2.22F, 0.085F, 0.036F, cr, cg, cb, fade * 0.88F);
                    emitRibbonSegment(mat, addVc, hx - fx * 1.55F, hy - fy * 1.55F, hz - fz * 1.55F,
                            hx, hy, hz, 0.020F, 0.032F, WHITE_R, WHITE_G, WHITE_B, fade * 0.50F, fade * 0.96F);
                }
                case StaffScytheVfxPacket.KIND_SWORD_PLANTED -> {
                    float pf = Math.min(1.0F, (v.lifeTicks - age) / 20.0F);
                    float cr = v.awakened ? CYAN_R : GOLD_R;
                    float cg = v.awakened ? CYAN_G : GOLD_G;
                    float cb = v.awakened ? CYAN_B : GOLD_B;
                    emitDiamondSword(mat, addVc, ox, oy + 0.05F, oz, 0.08F, -0.99F, 0.06F,
                            2.12F, 0.075F, 0.032F, cr, cg, cb, pf * 0.85F);
                    emitThinFlatRing(mat, addVc, ox, oy + 0.04F, oz, 0.36F, 0.032F, 18, cr, cg, cb, pf * 0.52F);
                }
                case StaffScytheVfxPacket.KIND_SKY_GATE -> {
                    // Airy celestial wireframe Heaven's Gate (ZERO solid glowing PNG sticker blocking clouds!)
                    float env = Math.min(1.0F, t * 4.5F) * (1.0F - t * t);
                    float open = 0.40F + 0.60F * easeOut(Math.min(1.0F, t * 2.5F));
                    float r = Math.min(5.6F, 2.8F + v.power * 0.055F) * open;
                    float spin = age * 0.055F;
                    emitThinFlatRing(mat, addVc, ox, oy, oz, r, 0.095F, 36, GOLD_R, GOLD_G, GOLD_B, env * 0.90F);
                    emitThinFlatRing(mat, addVc, ox, oy + 0.25F, oz, r * 0.72F, 0.065F, 28, CYAN_R, CYAN_G, CYAN_B, env * 0.78F);
                    emitThinFlatRing(mat, addVc, ox, oy + 0.45F, oz, r * 0.40F, 0.055F, 20, WHITE_R, WHITE_G, WHITE_B, env * 0.88F);
                    // 8 delicate radial meridian ticks connecting outer & inner arcs
                    for (int i = 0; i < 8; i++) {
                        float a = spin + i * (Mth.TWO_PI / 8.0F);
                        float c = Mth.cos(a), s = Mth.sin(a);
                        emitRibbonSegment(mat, addVc,
                                ox + c * (r * 0.40F), oy + 0.05F, oz + s * (r * 0.40F),
                                ox + c * (r * 1.12F), oy + 0.05F, oz + s * (r * 1.12F),
                                0.032F, 0.012F, GOLD_R, GOLD_G, GOLD_B, env * 0.72F, 0.0F);
                    }
                    // Slender descending light-shaft rain accents
                    for (int i = 0; i < 6; i++) {
                        float a = -spin * 1.4F + i * (Mth.TWO_PI / 6.0F);
                        float sr = r * 0.52F;
                        float px = ox + Mth.cos(a) * sr;
                        float pz = oz + Mth.sin(a) * sr;
                        emitRibbonSegment(mat, addVc, px, oy, pz, px, oy - (3.5F + 4.5F * open), pz,
                                0.036F, 0.008F, CYAN_R, CYAN_G, CYAN_B, env * 0.42F, 0.0F);
                    }
                }
                case StaffScytheVfxPacket.KIND_GIANT_SWORD -> {
                    float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                    float d = Math.max(0.05F, Mth.sqrt(dx * dx + dy * dy + dz * dz));
                    float fx = dx / d, fy = dy / d, fz = dz / d;
                    float slam = Math.min(1.0F, t * 2.5F);
                    float tipX = Mth.lerp(slam, ox, ex), tipY = Mth.lerp(slam, oy, ey), tipZ = Mth.lerp(slam, oz, ez);
                    float len = Math.min(11.5F, Math.max(5.5F, d));
                    float w = (0.48F + Math.min(0.38F, v.power * 0.014F)) * (1.0F - t * 0.25F);
                    emitDiamondSword(mat, addVc, tipX, tipY, tipZ, fx, fy, fz,
                            len, w, w * 0.34F, CYAN_R, CYAN_G, CYAN_B, fade * 0.86F);
                    emitDiamondSword(mat, addVc, tipX, tipY, tipZ, fx, fy, fz,
                            len * 0.96F, w * 0.46F, w * 0.20F, WHITE_R, WHITE_G, WHITE_B, fade * 0.95F);
                    emitThinFlatRing(mat, addVc, ex, ey + 0.12F, ez, 1.2F + easeOut(t) * 4.5F, 0.09F, 32,
                            CYAN_R, CYAN_G, CYAN_B, fade * 0.82F);
                    emitStarBurst(mat, addVc, ex, ey + 0.25F, ez, 10, 1.5F + easeOut(t) * 3.8F, 0.075F, age * 0.08F,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.88F);
                }
                case StaffScytheVfxPacket.KIND_TRANSFORM_STAFF, StaffScytheVfxPacket.KIND_TRANSFORM_SCYTHE -> {
                    boolean staff = v.kind == StaffScytheVfxPacket.KIND_TRANSFORM_STAFF;
                    float cr = staff ? GOLD_R : VIOLET_R, cg = staff ? GOLD_G : VIOLET_G, cb = staff ? GOLD_B : VIOLET_B;
                    emitThinFlatRing(mat, addVc, ox, oy + 0.10F, oz, 0.7F + easeOut(t) * 2.2F, 0.065F, 28, cr, cg, cb, fade * 0.85F);
                }
                case StaffScytheVfxPacket.KIND_TOTAL_EQUINOX -> {
                    emitThinFlatRing(mat, addVc, ox, oy + 0.12F, oz, 1.0F + easeOut(t) * 4.2F, 0.085F, 32, CYAN_R, CYAN_G, CYAN_B, fade * 0.88F);
                    emitStarBurst(mat, addVc, ox, oy + 0.45F, oz, 8, 1.2F + easeOut(t) * 3.2F, 0.06F, age * 0.12F, WHITE_R, WHITE_G, WHITE_B, fade * 0.82F);
                }
                case StaffScytheVfxPacket.KIND_SWORD_SPARK -> {
                    emitStarBurst(mat, addVc, ox, oy, oz, 6, 0.35F + easeOut(t) * 0.85F, 0.036F, age * 0.22F, CYAN_R, CYAN_G, CYAN_B, fade * 0.92F);
                }
                default -> {}
            }
        }

        // Active Aegis of Blades: dual counter-rotating tilted rings of sculpted 3D diamond spirit blades
        for (Map.Entry<Integer, ClientRing> entry : RINGS.entrySet()) {
            var ent = mc.level.getEntity(entry.getKey());
            if (!(ent instanceof Player p)) continue;
            ClientRing cr = entry.getValue();
            float cx = (float) (Mth.lerp(partial, p.xo, p.getX()) - cam.x);
            float cy = (float) (Mth.lerp(partial, p.yo, p.getY()) + 1.15 - cam.y);
            float cz = (float) (Mth.lerp(partial, p.zo, p.getZ()) - cam.z);
            int total = Math.min(28, cr.swords);
            int innerN = total >= 8 ? Math.min(14, (total + 1) / 2) : total;
            int outerN = total - innerN;
            float time = now + partial;

            // Hairline tilted orbit guide rings so the sword formation reads cleanly without blinding clutter
            emitThinFlatRing(mat, addVc, cx, cy - 1.02F, cz, outerN > 0 ? 2.85F : 2.05F, 0.032F, 36,
                    cr.awakened ? CYAN_R : GOLD_R, cr.awakened ? CYAN_G : GOLD_G, cr.awakened ? CYAN_B : GOLD_B, 0.42F);

            emitDiamondBladeRing(mat, addVc, cx, cy, cz, innerN, 2.10F, time * 0.16F, 0.24F, 0.16F,
                    1.50F, 0.068F, 0.028F, GOLD_R, GOLD_G, GOLD_B, 0.88F);
            if (outerN > 0) {
                float or = cr.awakened ? CYAN_R : VIOLET_R;
                float og = cr.awakened ? CYAN_G : VIOLET_G;
                float ob = cr.awakened ? CYAN_B : VIOLET_B;
                emitDiamondBladeRing(mat, addVc, cx, cy + 0.18F, cz, outerN, 2.95F, -time * 0.115F, -0.29F, 0.20F,
                        1.70F, 0.072F, 0.030F, or, og, ob, 0.84F);
            }
        }
        buffers.endBatch(DualityVfxRenderTypes.ADD_STREAK);
    }

    /** True 4-bevel diamond sword blade + tapered tip + crossguard bar. */
    private static void emitDiamondSword(Matrix4f mat, VertexConsumer vc,
                                         float tipX, float tipY, float tipZ,
                                         float fx, float fy, float fz,
                                         float length, float halfW, float halfThick,
                                         float r, float g, float b, float a) {
        if (a <= 0.015F || length < 0.08F) return;
        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F, uy = 0.0F, uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLen; uy /= uLen; uz /= uLen;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;

        float guardDist = length * 0.76F;
        float gx = tipX - fx * guardDist, gy = tipY - fy * guardDist, gz = tipZ - fz * guardDist;
        float px = tipX - fx * length, py = tipY - fy * length, pz = tipZ - fz * length;

        // 4 diamond blade facets converging cleanly into the razor tip
        float ax = gx + ux * halfW, ay = gy + uy * halfW, az = gz + uz * halfW;
        float bx = gx - ux * halfW, by = gy - uy * halfW, bz = gz - uz * halfW;
        float cx = gx + vx * halfThick, cy = gy + vy * halfThick, cz = gz + vz * halfThick;
        float dx = gx - vx * halfThick, dy = gy - vy * halfThick, dz = gz - vz * halfThick;

        quad(mat, vc, ax, ay, az, cx, cy, cz, tipX, tipY, tipZ, tipX, tipY, tipZ, r, g, b, a);
        quad(mat, vc, cx, cy, cz, bx, by, bz, tipX, tipY, tipZ, tipX, tipY, tipZ, r, g, b, a * 0.85F);
        quad(mat, vc, bx, by, bz, dx, dy, dz, tipX, tipY, tipZ, tipX, tipY, tipZ, r, g, b, a * 0.78F);
        quad(mat, vc, dx, dy, dz, ax, ay, az, tipX, tipY, tipZ, tipX, tipY, tipZ, r, g, b, a * 0.92F);

        // Crossguard wing bar
        float gw = halfW * 2.55F, gt = halfThick * 0.85F;
        quad(mat, vc, gx - ux * gw - fx * gt, gy - uy * gw - fy * gt, gz - uz * gw - fz * gt,
                gx + ux * gw - fx * gt, gy + uy * gw - fy * gt, gz + uz * gw - fz * gt,
                gx + ux * gw + fx * gt, gy + uy * gw + fy * gt, gz + uz * gw + fz * gt,
                gx - ux * gw + fx * gt, gy - uy * gw + fy * gt, gz - uz * gw + fz * gt, r, g, b, a);
        // Slim hilt needle running cleanly to pommel
        emitRibbonSegment(mat, vc, px, py, pz, gx, gy, gz, halfW * 0.30F, halfW * 0.42F, r, g, b, a * 0.65F, a);
    }

    private static void emitDiamondBladeRing(Matrix4f mat, VertexConsumer vc,
                                             float cx, float cy, float cz,
                                             int count, float radius, float spin,
                                             float tiltX, float tiltZ,
                                             float len, float halfW, float halfThick,
                                             float r, float g, float b, float a) {
        if (count <= 0) return;
        float cosTX = Mth.cos(tiltX), sinTX = Mth.sin(tiltX);
        float cosTZ = Mth.cos(tiltZ), sinTZ = Mth.sin(tiltZ);
        for (int i = 0; i < count; i++) {
            float ang = spin + (i * Mth.TWO_PI / count);
            float lx = Mth.cos(ang) * radius, lz = Mth.sin(ang) * radius;
            float ly = -lz * sinTX, rz = lz * cosTX;
            float px = lx * cosTZ - ly * sinTZ, py = lx * sinTZ + ly * cosTZ;

            float tx = -Mth.sin(ang) * 0.90F + Mth.cos(ang) * 0.43F;
            float tz = Mth.cos(ang) * 0.90F + Mth.sin(ang) * 0.43F;
            float ty = -tz * sinTX, trz = tz * cosTX;
            float fx = tx * cosTZ - ty * sinTZ, fy = tx * sinTZ + ty * cosTZ, fz = trz;
            float fl = Math.max(1e-4F, Mth.sqrt(fx * fx + fy * fy + fz * fz));
            fx /= fl; fy /= fl; fz /= fl;

            emitDiamondSword(mat, vc,
                    cx + px + fx * (len * 0.48F), cy + py + fy * (len * 0.48F), cz + rz + fz * (len * 0.48F),
                    fx, fy, fz, len, halfW, halfThick, r, g, b, a);
        }
    }

    /** True razor-sharp curved light-slash blade tapering to needle tips via (1 - u^2)^1.75. */
    private static void emitRazorCrescent(Matrix4f mat, VertexConsumer vc,
                                          float cx, float cy, float cz,
                                          float aimYaw, float radius, float maxBand, float arcDeg,
                                          float tiltRad, float r, float g, float b, float a) {
        if (a <= 0.015F) return;
        int segs = 26;
        float arc = (float) Math.toRadians(arcDeg);
        float start = aimYaw - arc * 0.5F;
        for (int i = 0; i < segs; i++) {
            float f0 = (float) i / segs, f1 = (float) (i + 1) / segs;
            float u0 = f0 * 2.0F - 1.0F, u1 = f1 * 2.0F - 1.0F;
            float w0 = maxBand * (float) Math.pow(Math.max(0.0F, 1.0F - u0 * u0), 1.65);
            float w1 = maxBand * (float) Math.pow(Math.max(0.0F, 1.0F - u1 * u1), 1.65);
            float a0 = start + f0 * arc, a1 = start + f1 * arc;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float y0 = cy + u0 * tiltRad * radius, y1 = cy + u1 * tiltRad * radius;
            float rIn0 = Math.max(0.1F, radius - w0), rIn1 = Math.max(0.1F, radius - w1);
            float ea0 = a * (1.0F - Math.abs(u0) * 0.65F);
            float ea1 = a * (1.0F - Math.abs(u1) * 0.65F);

            vc.vertex(mat, cx + c0 * rIn0, y0, cz + s0 * rIn0).color(r, g, b, ea0 * 0.12F).endVertex();
            vc.vertex(mat, cx + c0 * radius, y0, cz + s0 * radius).color(r, g, b, ea0).endVertex();
            vc.vertex(mat, cx + c1 * radius, y1, cz + s1 * radius).color(r, g, b, ea1).endVertex();
            vc.vertex(mat, cx + c1 * rIn1, y1, cz + s1 * rIn1).color(r, g, b, ea1 * 0.12F).endVertex();
        }
    }

    /** True 3D corkscrew helical light-ribbon orbiting a laser axis. */
    private static void emitHelixRibbon(Matrix4f mat, VertexConsumer vc,
                                        float ox, float oy, float oz,
                                        float fx, float fy, float fz,
                                        float len, int segs, float radius, float turns,
                                        float phase, float halfW,
                                        float r, float g, float b, float a) {
        if (a <= 0.015F) return;
        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F, uy = 0.0F, uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
        float ul = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;

        float px = ox, py = oy, pz = oz;
        for (int i = 0; i <= segs; i++) {
            float u = (float) i / segs;
            float env = Mth.sin(u * Mth.PI);
            float rad = radius * (0.35F + 0.65F * env);
            float ang = phase + u * turns * Mth.TWO_PI;
            float c = Mth.cos(ang) * rad, s = Mth.sin(ang) * rad;
            float x = ox + fx * (u * len) + ux * c + vx * s;
            float y = oy + fy * (u * len) + uy * c + vy * s;
            float z = oz + fz * (u * len) + uz * c + vz * s;
            if (i > 0) {
                emitRibbonSegment(mat, vc, px, py, pz, x, y, z, halfW, halfW, r, g, b, a * 0.85F, a);
            }
            px = x; py = y; pz = z;
        }
    }

    private static void emitThinFlatRing(Matrix4f mat, VertexConsumer vc, float cx, float y, float cz,
                                         float radius, float width, int segs,
                                         float r, float g, float b, float a) {
        if (a <= 0.015F) return;
        float rIn = Math.max(0.05F, radius - width);
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs, a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(mat, cx + c0 * rIn, y, cz + s0 * rIn).color(r, g, b, a * 0.5F).endVertex();
            vc.vertex(mat, cx + c0 * radius, y, cz + s0 * radius).color(r, g, b, a).endVertex();
            vc.vertex(mat, cx + c1 * radius, y, cz + s1 * radius).color(r, g, b, a).endVertex();
            vc.vertex(mat, cx + c1 * rIn, y, cz + s1 * rIn).color(r, g, b, a * 0.5F).endVertex();
        }
    }

    private static void emitThinOrientedRing(Matrix4f mat, VertexConsumer vc, float cx, float cy, float cz,
                                             float nx, float ny, float nz, float radius, float width, int segs,
                                             float spin, float r, float g, float b, float a) {
        if (a <= 0.015F) return;
        float ux = Math.abs(ny) < 0.92F ? -nz : 1.0F, uy = 0.0F, uz = Math.abs(ny) < 0.92F ? nx : 0.0F;
        float ul = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        float vx = ny * uz - nz * uy, vy = nz * ux - nx * uz, vz = nx * uy - ny * ux;
        float rIn = Math.max(0.04F, radius - width);
        for (int i = 0; i < segs; i++) {
            float a0 = spin + i * Mth.TWO_PI / segs, a1 = spin + (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float d0x = ux * c0 + vx * s0, d0y = uy * c0 + vy * s0, d0z = uz * c0 + vz * s0;
            float d1x = ux * c1 + vx * s1, d1y = uy * c1 + vy * s1, d1z = uz * c1 + vz * s1;
            vc.vertex(mat, cx + d0x * rIn, cy + d0y * rIn, cz + d0z * rIn).color(r, g, b, a * 0.45F).endVertex();
            vc.vertex(mat, cx + d0x * radius, cy + d0y * radius, cz + d0z * radius).color(r, g, b, a).endVertex();
            vc.vertex(mat, cx + d1x * radius, cy + d1y * radius, cz + d1z * radius).color(r, g, b, a).endVertex();
            vc.vertex(mat, cx + d1x * rIn, cy + d1y * rIn, cz + d1z * rIn).color(r, g, b, a * 0.45F).endVertex();
        }
    }

    private static void emitStarBurst(Matrix4f mat, VertexConsumer vc, float cx, float cy, float cz,
                                      int rays, float len, float halfW, float spin,
                                      float r, float g, float b, float a) {
        if (a <= 0.015F) return;
        for (int i = 0; i < rays; i++) {
            float az = spin + i * (Mth.TWO_PI / rays);
            float el = ((i % 3) - 1) * 0.55F;
            float ce = Mth.cos(el);
            float dx = Mth.cos(az) * ce * len, dy = Mth.sin(el) * len, dz = Mth.sin(az) * ce * len;
            emitRibbonSegment(mat, vc, cx, cy, cz, cx + dx, cy + dy, cz + dz, halfW, 0.008F, r, g, b, a, 0.0F);
        }
    }

    private static void emitRibbonSegment(Matrix4f mat, VertexConsumer vc,
                                          float x0, float y0, float z0,
                                          float x1, float y1, float z1,
                                          float w0, float w1,
                                          float r, float g, float b, float a0, float a1) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4F) return;
        float fx = dx / len, fy = dy / len, fz = dz / len;
        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F, uy = 0.0F, uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
        float ul = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;

        vc.vertex(mat, x0 - ux * w0, y0 - uy * w0, z0 - uz * w0).color(r, g, b, a0).endVertex();
        vc.vertex(mat, x0 + ux * w0, y0 + uy * w0, z0 + uz * w0).color(r, g, b, a0).endVertex();
        vc.vertex(mat, x1 + ux * w1, y1 + uy * w1, z1 + uz * w1).color(r, g, b, a1).endVertex();
        vc.vertex(mat, x1 - ux * w1, y1 - uy * w1, z1 - uz * w1).color(r, g, b, a1).endVertex();

        vc.vertex(mat, x0 - vx * w0, y0 - vy * w0, z0 - vz * w0).color(r, g, b, a0).endVertex();
        vc.vertex(mat, x0 + vx * w0, y0 + vy * w0, z0 + vz * w0).color(r, g, b, a0).endVertex();
        vc.vertex(mat, x1 + vx * w1, y1 + vy * w1, z1 + vz * w1).color(r, g, b, a1).endVertex();
        vc.vertex(mat, x1 - vx * w1, y1 - vy * w1, z1 - vz * w1).color(r, g, b, a1).endVertex();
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

    private static float easeOut(float t) {
        float u = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - u * u * u;
    }
}
