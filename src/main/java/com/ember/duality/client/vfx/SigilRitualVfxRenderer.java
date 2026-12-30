package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.trident.TridentAspectVfx;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Nine completely unique, zero-shared-template 3D monuments for Duality's Ritual Cataclysms
 * (plus crisp distinct elemental Sigil glyphs).
 *
 * <p>Every Ritual has its own silhouette, color story, and choreography — NO generic vertical
 * tube or forced perimeter ring:
 * <ul>
 *   <li><b>FIRE:</b> Megumin Crimson Explosion — tilted sky rune sigils, billowing multi-layered
 *       crimson/amber/gold fireball plume, tapered volcanic stem &amp; mushroom cap, Mach ground
 *       shockwaves, and 18 ballistic arcing ember streaks.</li>
 *   <li><b>WATER:</b> Abyssal Maelstrom — wide sunken swirling whirlpool bowl, 6 curved
 *       inward-spiraling wave arms, and 4 crashing outer tsunami wall arcs.</li>
 *   <li><b>EARTH:</b> Tectonic Rupture — 12 jagged magma-lit ground fissures tearing outward and
 *       3 concentric crowns of outward-tilted basalt-gold monolith spires.</li>
 *   <li><b>LIGHTNING:</b> Heavenly Rail-Tempest — dark overhead storm anvil ring, 1 titanic
 *       branching mega-bolt with real sub-branches, 5 staggered satellite strikes, and a low
 *       ground-hugging arcing web.</li>
 *   <li><b>ICE:</b> Glacier Cathedral — 6 curving gothic diamond-prism glacier arches meeting
 *       overhead above an etched 6-point snowflake mandala &amp; drifting crystal shards.</li>
 *   <li><b>NATURE:</b> World-Tree Awakening — 5 gnarled outward-arching emerald root tendrils
 *       cradling a huge 2-tier blooming 16-petal lotus canopy opening smoothly over time.</li>
 *   <li><b>LIGHT:</b> Judgment of Dawn — 3 orthogonal rotating golden armillary gimbal rings,
 *       6 wide feathered seraphim light-wings fanning 14 blocks, and a razor-thin dawn lance.</li>
 *   <li><b>DARKNESS:</b> Event Horizon Eclipse — colossal obsidian black-hole sphere, tilted 28°
 *       relativistic accretion disc, curved gravitational lensing halo, and inward void tendrils.</li>
 *   <li><b>WIND:</b> Sky-Splitter Cyclone — swaying tilted S-curve tornado funnel built from
 *       continuous twisting wind-shear ribbons plus 14 orbiting razor wind-blades.</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class SigilRitualVfxRenderer {

    private static final int MAX_ACTIVE = 16;

    private static final RenderType VFX_ADD = Types.create("duality_ritual_add_v4", Types.ADDITIVE_ALPHA, false);
    private static final RenderType VFX_DARK = Types.create("duality_ritual_dark_v4", Types.DARK_ALPHA, true);

    private static final class Types extends RenderType {
        private static final TransparencyStateShard ADDITIVE_ALPHA =
                new TransparencyStateShard(
                        "duality_sigil_ritual_add_v4",
                        () -> {
                            RenderSystem.enableBlend();
                            RenderSystem.blendFuncSeparate(
                                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                        },
                        () -> {
                            RenderSystem.disableBlend();
                            RenderSystem.defaultBlendFunc();
                        });

        private static final TransparencyStateShard DARK_ALPHA =
                new TransparencyStateShard(
                        "duality_sigil_ritual_dark_v4",
                        () -> {
                            RenderSystem.enableBlend();
                            RenderSystem.defaultBlendFunc();
                        },
                        () -> {
                            RenderSystem.disableBlend();
                            RenderSystem.defaultBlendFunc();
                        });

        private Types(String name, VertexFormat fmt, VertexFormat.Mode mode, int bufSize,
                      boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, fmt, mode, bufSize, affectsCrumbling, sortOnUpload, setup, clear);
        }

        private static RenderType create(String name, TransparencyStateShard trans, boolean sortOnUpload) {
            return RenderType.create(
                    name,
                    DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS,
                    1_048_576,
                    false,
                    sortOnUpload,
                    CompositeState.builder()
                            .setShaderState(POSITION_COLOR_SHADER)
                            .setTextureState(NO_TEXTURE)
                            .setTransparencyState(trans)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setCullState(NO_CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false));
        }
    }

    private record Effect(double x, double y, double z, String element,
                          boolean ritual, boolean channeling, long bornTick, int lifeTicks) {}

    private static final List<Effect> ACTIVE = new CopyOnWriteArrayList<>();

    private SigilRitualVfxRenderer() {}

    public static void onCast(double x, double y, double z, ResourceLocation elementId, ResourceLocation skillId) {
        if (skillId == null || elementId == null) return;
        String path = skillId.getPath();
        if (!path.endsWith("_sigil") && !path.endsWith("_ritual")) return;
        boolean ritual = path.endsWith("_ritual");
        enqueue(x, y, z, elementId.getPath(), ritual, true, ritual ? 90 : 20);
    }

    public static void onImpact(double x, double y, double z, ResourceLocation elementId, ResourceLocation skillId) {
        if (skillId == null || elementId == null) return;
        String path = skillId.getPath();
        if (!path.endsWith("_sigil") && !path.endsWith("_ritual")) return;
        boolean ritual = path.endsWith("_ritual");
        if (ritual) {
            RitualCameraShake.trigger(x, y, z, 1.0F, 26);
        }
        enqueue(x, y, z, elementId.getPath(), ritual, false, ritual ? 155 : 24);
    }

    private static void enqueue(double x, double y, double z, String element,
                                boolean ritual, boolean channeling, int lifeTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        ACTIVE.add(new Effect(x, y, z, element, ritual, channeling, mc.level.getGameTime(), lifeTicks));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onClone(ClientPlayerNetworkEvent.Clone event) {
        clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (ACTIVE.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            clear();
            return;
        }
        long now = mc.level.getGameTime();
        ACTIVE.removeIf(e -> now - e.bornTick() >= e.lifeTicks());
        if (ACTIVE.isEmpty()) return;

        Matrix4f pose = event.getPoseStack().last().pose();
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // Pass 1: rich opaque/translucent dark matter, soot plumes, storm clouds, black hole cores, basalt spires
        VertexConsumer darkVc = buffers.getBuffer(VFX_DARK);
        boolean anyDark = false;
        for (Effect e : ACTIVE) {
            float p = Mth.clamp(((now - e.bornTick()) + partial) / e.lifeTicks(), 0.0F, 1.0F);
            float ease = easeOutCubic(p);
            float env = envelope(p, e.ritual(), e.channeling());
            float ageSec = ((now - e.bornTick()) + partial) / 20.0F;
            float cx = (float) (e.x() - cam.x);
            float cy = (float) (e.y() - cam.y);
            float cz = (float) (e.z() - cam.z);

            if (e.ritual() && !e.channeling()) {
                anyDark |= drawRitualDarkPass(pose, darkVc, cx, cy, cz, e.element(), p, ease, env, ageSec);
            } else if (!e.ritual() && "darkness".equals(e.element())) {
                emitGroundDisc(pose, darkVc, cx, cy + 0.05F, cz, 2.2F + p * 1.6F,
                        0.04F, 0.01F, 0.10F, env * 0.62F);
                anyDark = true;
            }
        }
        if (anyDark) {
            buffers.endBatch(VFX_DARK);
        }

        // Pass 2: crisp element-authentic additive geometry
        VertexConsumer vc = buffers.getBuffer(VFX_ADD);
        for (Effect e : ACTIVE) {
            float p = Mth.clamp(((now - e.bornTick()) + partial) / e.lifeTicks(), 0.0F, 1.0F);
            float ease = easeOutCubic(p);
            float env = envelope(p, e.ritual(), e.channeling());
            float ageSec = ((now - e.bornTick()) + partial) / 20.0F;
            float cx = (float) (e.x() - cam.x);
            float cy = (float) (e.y() - cam.y);
            float cz = (float) (e.z() - cam.z);

            if (e.ritual()) {
                if (e.channeling()) {
                    drawRitualChannel(pose, vc, cx, cy, cz, e.element(), p, ease, env, ageSec);
                } else {
                    drawRitualAdditivePass(pose, vc, cx, cy, cz, e.element(), p, ease, env, ageSec);
                }
            } else {
                drawSigil(pose, vc, cx, cy, cz, e.element(), p, ease, env, ageSec);
            }
        }
        buffers.endBatch(VFX_ADD);
    }

    // ------------------------------------------------------------------
    // Pass 1 — Dark silhouettes / volcanic soot / basalt / storm clouds / black hole
    // ------------------------------------------------------------------

    private static boolean drawRitualDarkPass(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                              String element, float p, float ease, float env, float ageSec) {
        float boom = easeOutCubic(Mth.clamp(p / 0.30F, 0.0F, 1.0F));
        return switch (element) {
            case "fire" -> {
                // Scorched ground crater + dark volcanic crimson-soot mushroom cap & billowing stem clusters
                emitGroundDisc(pose, vc, cx, cy + 0.04F, cz, 5.5F + 6.5F * boom,
                        0.12F, 0.02F, 0.01F, env * 0.72F);
                // Billowing outer soot fireball clusters rising as the explosion blooms
                float stemH = 2.0F + 13.0F * ease;
                for (int i = 0; i < 6; i++) {
                    float a = i * (Mth.TWO_PI / 6.0F) + ageSec * 0.35F;
                    float cr = 1.8F + 2.4F * boom;
                    emitSolidSphere(pose, vc,
                            cx + Mth.cos(a) * cr, cy + 1.2F + (i % 2) * 1.1F + ease * 2.2F, cz + Mth.sin(a) * cr,
                            1.8F + 1.6F * boom, 10, 6, 0.16F, 0.02F, 0.01F, env * 0.62F);
                }
                // High dark mushroom cap rim wrapping the golden-crimson explosion crown
                float capY = cy + stemH;
                for (int i = 0; i < 8; i++) {
                    float a = i * (Mth.TWO_PI / 8.0F) - ageSec * 0.28F;
                    float cr = 4.6F + 4.0F * ease;
                    emitSolidSphere(pose, vc,
                            cx + Mth.cos(a) * cr, capY, cz + Mth.sin(a) * cr,
                            2.4F + 2.1F * ease, 10, 6, 0.22F, 0.03F, 0.01F, env * 0.65F);
                }
                yield true;
            }
            case "water" -> {
                // Deep abyssal whirlpool eye on the ground
                emitGroundDisc(pose, vc, cx, cy + 0.06F, cz, 10.5F + 2.5F * boom,
                        0.01F, 0.09F, 0.22F, env * 0.68F);
                emitGroundDisc(pose, vc, cx, cy + 0.12F, cz, 4.2F,
                        0.005F, 0.03F, 0.09F, env * 0.85F);
                yield true;
            }
            case "earth" -> {
                // Obsidian shattered crater + dark basalt outer spire monoliths tilted outward!
                emitGroundDisc(pose, vc, cx, cy + 0.04F, cz, 11.0F * boom + 2.0F,
                        0.08F, 0.05F, 0.03F, env * 0.72F);
                for (int i = 0; i < 8; i++) {
                    float a = i * (Mth.TWO_PI / 8.0F);
                    float rad = 4.5F + (i % 2) * 2.8F;
                    float h = (7.5F + (i % 3) * 2.5F) * boom;
                    emitTiltedSpire(pose, vc, cx + Mth.cos(a) * rad, cy, cz + Mth.sin(a) * rad,
                            a, 0.34F + (i % 2) * 0.14F, h, 0.95F,
                            0.14F, 0.10F, 0.08F, env * 0.90F);
                }
                yield true;
            }
            case "lightning" -> {
                // Brooding dark storm anvil clouds high overhead at y+20..24
                for (int i = 0; i < 9; i++) {
                    float a = i * (Mth.TWO_PI / 9.0F) + ageSec * 0.25F;
                    float rr = (i == 0) ? 0.0F : 5.8F + (i % 2) * 2.8F;
                    float sx = cx + Mth.cos(a) * rr;
                    float sz = cz + Mth.sin(a) * rr;
                    emitEllipsoid(pose, vc, sx, cy + 21.5F + (i % 2) * 1.4F, sz,
                            4.2F, 1.45F, 4.2F, 10, 5,
                            0.05F, 0.06F, 0.14F, env * 0.80F);
                }
                yield true;
            }
            case "ice" -> {
                // Deep frost shadow disc grounding the gothic glacier arches
                emitGroundDisc(pose, vc, cx, cy + 0.05F, cz, 9.5F,
                        0.04F, 0.14F, 0.26F, env * 0.56F);
                yield true;
            }
            case "nature" -> {
                // Rich forest-earth moss bed cradling the World-Tree roots
                emitGroundDisc(pose, vc, cx, cy + 0.05F, cz, 9.2F * boom + 1.5F,
                        0.03F, 0.14F, 0.05F, env * 0.62F);
                yield true;
            }
            case "darkness" -> {
                // Colossal true obsidian Event Horizon black hole + dark gravitational well
                float coreR = 2.65F + 0.85F * Mth.sin(p * Mth.PI);
                emitSolidSphere(pose, vc, cx, cy + 4.8F, cz, coreR, 18, 12,
                        0.015F, 0.005F, 0.035F, env * 0.96F);
                emitGroundDisc(pose, vc, cx, cy + 0.05F, cz, 10.5F,
                        0.02F, 0.005F, 0.05F, env * 0.72F);
                yield true;
            }
            case "wind" -> {
                // Subtle turbulent shadow beneath tornado touchdown
                emitGroundDisc(pose, vc, cx, cy + 0.05F, cz, 7.5F,
                        0.06F, 0.12F, 0.13F, env * 0.45F);
                yield true;
            }
            default -> false;
        };
    }

    // ------------------------------------------------------------------
    // Pass 2 — 9 Completely Distinct Additive Monuments
    // ------------------------------------------------------------------

    private static void drawRitualAdditivePass(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                               String element, float p, float ease, float env, float ageSec) {
        switch (element) {
            case "fire" -> drawFireExplosion(pose, vc, cx, cy, cz, p, ease, env, ageSec);
            case "water" -> drawWaterMaelstrom(pose, vc, cx, cy, cz, p, ease, env, ageSec);
            case "earth" -> drawEarthTectonicRupture(pose, vc, cx, cy, cz, p, ease, env, ageSec);
            case "lightning" -> drawLightningRailTempest(pose, vc, cx, cy, cz, p, ease, env, ageSec);
            case "ice" -> drawIceGlacierCathedral(pose, vc, cx, cy, cz, p, ease, env, ageSec);
            case "nature" -> drawNatureWorldTree(pose, vc, cx, cy, cz, p, ease, env, ageSec);
            case "light" -> drawLightSeraphimJudgment(pose, vc, cx, cy, cz, p, ease, env, ageSec);
            case "darkness" -> drawDarknessEventHorizon(pose, vc, cx, cy, cz, p, ease, env, ageSec);
            case "wind" -> drawWindCycloneFunnel(pose, vc, cx, cy, cz, p, ease, env, ageSec);
            default -> {}
        }
    }

    /** 1. FIRE — Megumin Crimson-Gold Explosion (layered fireballs, inverted hourglass plume, Mach rings, ballistic sparks). */
    private static void drawFireExplosion(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                          float p, float ease, float env, float ageSec) {
        float snap = easeOutCubic(Mth.clamp(p / 0.16F, 0.0F, 1.0F));
        float boom = easeOutCubic(Mth.clamp(p / 0.34F, 0.0F, 1.0F));
        float flash = (1.0F - Mth.clamp(p / 0.18F, 0.0F, 1.0F));

        // 3 tilted counter-spinning sky rune arrays hovering high above the blast
        emitTiltedRing(pose, vc, cx, cy + 19.5F, cz, 10.5F, 0.34F, 12,
                0.18F, -0.10F, ageSec * 1.1F, 1.0F, 0.32F, 0.06F, env * 0.65F);
        emitTiltedRing(pose, vc, cx, cy + 23.5F, cz, 7.2F, 0.28F, 7,
                -0.14F, 0.16F, -ageSec * 1.8F, 1.0F, 0.68F, 0.16F, env * 0.62F);
        emitTiltedRing(pose, vc, cx, cy + 26.8F, cz, 4.4F, 0.22F, 5,
                0.10F, 0.12F, ageSec * 2.5F, 1.0F, 0.90F, 0.42F, env * 0.58F);

        // Inverted hourglass volcanic stem (wide base -> narrow waist -> blooming crimson crown)
        float stemH = 2.5F + 13.5F * ease;
        emitTaperedTube(pose, vc, cx, cy + 0.15F, cz, 3.8F + 1.5F * boom, 1.35F + 0.6F * boom, stemH * 0.55F,
                14, 0.98F, 0.22F, 0.03F, env * 0.46F);
        emitTaperedTube(pose, vc, cx, cy + stemH * 0.50F, cz, 1.35F + 0.6F * boom, 5.8F + 3.4F * ease, stemH * 0.52F,
                14, 1.0F, 0.42F, 0.06F, env * 0.44F);

        // Inner blazing crimson/amber fireball cluster at ground zero (NO glassy sphere shell!)
        emitSolidSphere(pose, vc, cx, cy + 2.4F + ease * 1.8F, cz, 2.2F + 2.8F * snap,
                12, 7, 1.0F, 0.34F, 0.04F, env * 0.52F);
        if (flash > 0.02F) {
            emitSolidSphere(pose, vc, cx, cy + 2.0F, cz, 1.6F + 2.1F * snap,
                    10, 6, 1.0F, 0.92F, 0.55F, flash * 0.68F);
        }

        // Mushroom crown glowing inner orange-gold fireballs nestled beneath dark soot rim
        for (int i = 0; i < 6; i++) {
            float a = i * (Mth.TWO_PI / 6.0F) + ageSec * 0.45F;
            float cr = 2.6F + 3.2F * ease;
            emitSolidSphere(pose, vc, cx + Mth.cos(a) * cr, cy + stemH - 0.6F, cz + Mth.sin(a) * cr,
                    1.8F + 1.5F * ease, 9, 5, 1.0F, 0.54F, 0.08F, env * 0.52F);
        }

        // Twin blazing fast Mach ground shockwave rings rushing outward
        float sw1 = 1.4F + 15.5F * boom;
        float sw2 = 0.8F + 11.2F * ease;
        emitFlatRing(pose, vc, cx, cy + 0.25F, cz, 32, sw1, 0.72F * (1.0F - p * 0.55F),
                1.0F, 0.36F, 0.05F, env * 0.68F, 0.0F);
        emitFlatRing(pose, vc, cx, cy + 0.48F, cz, 28, sw2, 0.42F,
                1.0F, 0.82F, 0.28F, env * 0.56F, 0.0F);

        // 18 ballistic parabolic ember streaks flung violently outward from the blast crater
        for (int i = 0; i < 18; i++) {
            float a = i * (Mth.TWO_PI / 18.0F) + (i % 3) * 0.14F;
            float spd = 8.0F + (i % 4) * 3.0F;
            float hPeak = 5.5F + (i % 3) * 3.2F;
            float t0 = Math.max(0.0F, p - 0.14F);
            float t1 = Math.min(1.0F, p + 0.02F);
            float r0 = spd * t0, y0 = cy + 0.6F + hPeak * 4.0F * t0 * (1.0F - t0);
            float r1 = spd * t1, y1 = cy + 0.6F + hPeak * 4.0F * t1 * (1.0F - t1);
            if (y1 >= cy) {
                emitStreak(pose, vc,
                        cx + Mth.cos(a) * r0, y0, cz + Mth.sin(a) * r0,
                        cx + Mth.cos(a) * r1, y1, cz + Mth.sin(a) * r1,
                        0.16F, 1.0F, (i % 2 == 0) ? 0.78F : 0.36F, 0.08F, env * 0.78F);
            }
        }
    }

    /** 2. WATER — Abyssal Maelstrom (wide sunken whirlpool, 6 spiraling wave arms, 4 crashing tsunami walls). */
    private static void drawWaterMaelstrom(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                           float p, float ease, float env, float ageSec) {
        // 6 sweeping curved spiral whirlpool arms rushing inward toward the sunken abyssal eye
        for (int arm = 0; arm < 6; arm++) {
            float baseA = ageSec * 2.4F + arm * (Mth.TWO_PI / 6.0F);
            int steps = 16;
            for (int i = 0; i < steps; i++) {
                float f0 = i / (float) steps, f1 = (i + 1) / (float) steps;
                float r0 = 1.6F + f0 * 10.2F, r1 = 1.6F + f1 * 10.2F;
                float a0 = baseA + f0 * 2.2F, a1 = baseA + f1 * 2.2F;
                float y0 = cy + 0.15F + f0 * f0 * 2.4F, y1 = cy + 0.15F + f1 * f1 * 2.4F;
                float hw = 0.28F + f0 * 0.42F;
                float x0 = cx + Mth.cos(a0) * r0, z0 = cz + Mth.sin(a0) * r0;
                float x1 = cx + Mth.cos(a1) * r1, z1 = cz + Mth.sin(a1) * r1;
                float nx = -Mth.sin(a0) * hw, nz = Mth.cos(a0) * hw;
                float cR = 0.12F + (1.0F - f0) * 0.55F;
                float cG = 0.58F + (1.0F - f0) * 0.36F;
                vc.vertex(pose, x0 - nx, y0, z0 - nz).color(cR, cG, 1.0F, env * 0.56F).endVertex();
                vc.vertex(pose, x0 + nx, y0 + hw * 0.45F, z0 + nz).color(0.76F, 0.96F, 1.0F, env * 0.62F).endVertex();
                vc.vertex(pose, x1 + nx, y1 + hw * 0.45F, z1 + nz).color(0.76F, 0.96F, 1.0F, env * 0.50F).endVertex();
                vc.vertex(pose, x1 - nx, y1, z1 - nz).color(cR, cG, 1.0F, env * 0.42F).endVertex();
            }
        }
        // 4 massive outer crashing tsunami wall arcs curling inward over the whirlpool rim
        float waveRise = Mth.sin(Mth.clamp(p * 1.4F, 0.0F, 1.0F) * Mth.PI);
        for (int w = 0; w < 4; w++) {
            float startA = ageSec * 0.9F + w * Mth.HALF_PI;
            int segs = 12;
            float wallR = 9.5F - 2.6F * ease;
            float wallH = 3.2F + 5.8F * waveRise;
            for (int i = 0; i < segs; i++) {
                float u0 = i / (float) segs, u1 = (i + 1) / (float) segs;
                float a0 = startA + u0 * 1.05F, a1 = startA + u1 * 1.05F;
                float taper0 = Mth.sin(u0 * Mth.PI), taper1 = Mth.sin(u1 * Mth.PI);
                float h0 = wallH * taper0, h1 = wallH * taper1;
                float curl0 = wallR - h0 * 0.34F, curl1 = wallR - h1 * 0.34F;
                vc.vertex(pose, cx + Mth.cos(a0) * wallR, cy + 0.1F, cz + Mth.sin(a0) * wallR)
                        .color(0.06F, 0.45F, 0.88F, env * 0.52F).endVertex();
                vc.vertex(pose, cx + Mth.cos(a1) * wallR, cy + 0.1F, cz + Mth.sin(a1) * wallR)
                        .color(0.06F, 0.45F, 0.88F, env * 0.52F).endVertex();
                vc.vertex(pose, cx + Mth.cos(a1) * curl1, cy + 0.1F + h1, cz + Mth.sin(a1) * curl1)
                        .color(0.75F, 0.96F, 1.0F, env * 0.68F).endVertex();
                vc.vertex(pose, cx + Mth.cos(a0) * curl0, cy + 0.1F + h0, cz + Mth.sin(a0) * curl0)
                        .color(0.75F, 0.96F, 1.0F, env * 0.68F).endVertex();
            }
        }
    }

    /** 3. EARTH — Tectonic Rupture (12 magma-lit jagged ground fissures + glowing gold-rimmed tilted monolith crowns). */
    private static void drawEarthTectonicRupture(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                                 float p, float ease, float env, float ageSec) {
        float boom = easeOutCubic(Mth.clamp(p / 0.25F, 0.0F, 1.0F));
        // 12 jagged magma-glowing ground fissure cracks tearing across the terrain
        for (int i = 0; i < 12; i++) {
            float baseA = i * (Mth.TWO_PI / 12.0F);
            float reach = (8.5F + (i % 3) * 2.5F) * boom;
            float px = cx, pz = cz;
            for (int s = 1; s <= 5; s++) {
                float f = s / 5.0F;
                float jit = (s == 5) ? 0.0F : (((i * 37 + s * 19) % 7) - 3) * 0.22F;
                float nx = cx + Mth.cos(baseA) * reach * f - Mth.sin(baseA) * jit;
                float nz = cz + Mth.sin(baseA) * reach * f + Mth.cos(baseA) * jit;
                emitGroundLine(pose, vc, px, cy + 0.18F, pz, nx, cy + 0.18F, nz,
                        0.28F * (1.15F - f * 0.65F), 1.0F, 0.62F, 0.14F, env * 0.80F);
                px = nx;
                pz = nz;
            }
        }
        // Bright molten gold edges tracing the 8 tilted basalt monolith spires
        for (int i = 0; i < 8; i++) {
            float a = i * (Mth.TWO_PI / 8.0F);
            float rad = 4.5F + (i % 2) * 2.8F;
            float h = (7.5F + (i % 3) * 2.5F) * boom;
            emitTiltedSpire(pose, vc, cx + Mth.cos(a) * rad, cy + 0.08F, cz + Mth.sin(a) * rad,
                    a, 0.34F + (i % 2) * 0.14F, h, 0.42F,
                    1.0F, 0.72F, 0.20F, env * 0.65F);
        }
        // Heavy hexagonal dust/amber seismic shock ring
        emitFlatRing(pose, vc, cx, cy + 0.35F, cz, 6, 2.0F + 11.5F * boom, 0.55F,
                0.92F, 0.66F, 0.24F, env * 0.62F, 0.0F);
    }

    /** 4. LIGHTNING — Heavenly Rail-Tempest (branching mega-bolt + 5 staggered satellite strikes + ground arc web). */
    private static void drawLightningRailTempest(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                                 float p, float ease, float env, float ageSec) {
        long frameSeed = (long) (ageSec * 15.0F);
        // Main titanic branching bolt from overhead dark storm anvil (y+21)
        emitBranchingBolt(pose, vc, cx, cy + 21.5F, cz, cx, cy + 0.1F, cz,
                0.42F, frameSeed, 0.55F, 0.90F, 1.0F, env * 0.78F, true);
        emitBranchingBolt(pose, vc, cx, cy + 21.5F, cz, cx, cy + 0.1F, cz,
                0.18F, frameSeed, 1.0F, 1.0F, 0.90F, env * 0.92F, false);

        // 5 staggered satellite bolts slamming around the storm perimeter
        float[] px = new float[5], pz = new float[5];
        for (int i = 0; i < 5; i++) {
            float a = i * (Mth.TWO_PI / 5.0F) + 0.3F;
            px[i] = cx + Mth.cos(a) * 6.8F;
            pz[i] = cz + Mth.sin(a) * 6.8F;
            float phase = (p * 3.0F + i * 0.22F) % 1.0F;
            float boltA = phase < 0.45F ? (1.0F - phase / 0.45F) * env * 0.85F : 0.0F;
            if (boltA > 0.04F) {
                emitBranchingBolt(pose, vc, px[i] * 0.75F + cx * 0.25F, cy + 21.0F, pz[i] * 0.75F + cz * 0.25F,
                        px[i], cy + 0.1F, pz[i], 0.22F, frameSeed + i * 31L,
                        0.68F, 0.94F, 1.0F, boltA, true);
            }
            // Ground-hugging star web linking perimeter strikes to epicenter
            emitJaggedGroundArc(pose, vc, cx, cy + 0.28F, cz, px[i], cy + 0.28F, pz[i],
                    0.16F, frameSeed + i * 17L, 1.0F, 0.94F, 0.45F, env * 0.62F);
        }
        // Internal sheet-lightning flashes pulsing inside the dark cloud ring
        float flash = Math.max(0.0F, Mth.sin(ageSec * 19.0F));
        emitFlatRing(pose, vc, cx, cy + 20.6F, cz, 20, 7.2F, 1.8F,
                0.70F, 0.88F, 1.0F, env * 0.25F * flash, ageSec * 0.5F);
    }

    /** 5. ICE — Glacier Cathedral (6 gothic curved prism arches meeting aloft + 6-point snowflake mandala). */
    private static void drawIceGlacierCathedral(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                                float p, float ease, float env, float ageSec) {
        float boom = easeOutCubic(Mth.clamp(p / 0.30F, 0.0F, 1.0F));
        // 6 colossal curving gothic glacier arches rising from r=8.8b to converge near apex y+15.5b
        for (int i = 0; i < 6; i++) {
            float a = i * (Mth.TWO_PI / 6.0F) + ageSec * 0.06F;
            float ca = Mth.cos(a), sa = Mth.sin(a);
            float tx = -sa, tz = ca;
            int segs = 10;
            for (int s = 0; s < segs; s++) {
                float f0 = s / (float) segs, f1 = (s + 1) / (float) segs;
                float r0 = (8.8F - f0 * f0 * 8.1F) * boom;
                float r1 = (8.8F - f1 * f1 * 8.1F) * boom;
                float y0 = cy + f0 * 15.5F * boom, y1 = cy + f1 * 15.5F * boom;
                float hw0 = 0.72F * (1.0F - f0 * 0.65F), hw1 = 0.72F * (1.0F - f1 * 0.65F);
                float x0 = cx + ca * r0, z0 = cz + sa * r0;
                float x1 = cx + ca * r1, z1 = cz + sa * r1;
                vc.vertex(pose, x0 - tx * hw0, y0, z0 - tz * hw0).color(0.42F, 0.84F, 1.0F, env * 0.56F).endVertex();
                vc.vertex(pose, x0 + tx * hw0, y0, z0 + tz * hw0).color(0.88F, 0.99F, 1.0F, env * 0.68F).endVertex();
                vc.vertex(pose, x1 + tx * hw1, y1, z1 + tz * hw1).color(0.88F, 0.99F, 1.0F, env * 0.58F).endVertex();
                vc.vertex(pose, x1 - tx * hw1, y1, z1 - tz * hw1).color(0.42F, 0.84F, 1.0F, env * 0.44F).endVertex();
            }
        }
        // Etched 6-point geometric snowflake crystal mandala flat on the ground
        for (int i = 0; i < 6; i++) {
            float a = i * (Mth.TWO_PI / 6.0F);
            float ex = cx + Mth.cos(a) * 10.2F * boom, ez = cz + Mth.sin(a) * 10.2F * boom;
            emitGroundLine(pose, vc, cx, cy + 0.16F, cz, ex, cy + 0.16F, ez,
                    0.22F, 0.78F, 0.96F, 1.0F, env * 0.72F);
            // Branching snowflake chevrons
            float bx = cx + Mth.cos(a) * 6.2F * boom, bz = cz + Mth.sin(a) * 6.2F * boom;
            for (int side = -1; side <= 1; side += 2) {
                float ba = a + side * 0.78F;
                emitGroundLine(pose, vc, bx, cy + 0.18F, bz,
                        bx + Mth.cos(ba) * 2.6F * boom, cy + 0.18F, bz + Mth.sin(ba) * 2.6F * boom,
                        0.16F, 0.90F, 1.0F, 1.0F, env * 0.65F);
            }
        }
        // Suspended mid-air frozen hexagonal shard plane rotating slowly
        emitFlatRing(pose, vc, cx, cy + 4.8F, cz, 6, 5.2F * boom, 0.24F,
                0.82F, 0.98F, 1.0F, env * 0.60F, ageSec * 0.4F);
    }

    /** 6. NATURE — World-Tree Awakening (5 gnarled arching root tendrils + 2-tier blooming 16-petal lotus canopy). */
    private static void drawNatureWorldTree(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                            float p, float ease, float env, float ageSec) {
        float open = easeOutCubic(Mth.clamp(p / 0.40F, 0.0F, 1.0F));
        // 5 gnarled emerald-gold arching root tendrils cradling the center sanctuary
        for (int i = 0; i < 5; i++) {
            float baseA = i * (Mth.TWO_PI / 5.0F) + ageSec * 0.12F;
            int segs = 12;
            for (int s = 0; s < segs; s++) {
                float f0 = s / (float) segs, f1 = (s + 1) / (float) segs;
                float r0 = (1.2F + 9.2F * f0) * open, r1 = (1.2F + 9.2F * f1) * open;
                float y0 = cy + 0.2F + Mth.sin(f0 * Mth.PI) * 5.2F * open;
                float y1 = cy + 0.2F + Mth.sin(f1 * Mth.PI) * 5.2F * open;
                float a0 = baseA + Mth.sin(f0 * 4.5F) * 0.18F;
                float a1 = baseA + Mth.sin(f1 * 4.5F) * 0.18F;
                emitStreak(pose, vc,
                        cx + Mth.cos(a0) * r0, y0, cz + Mth.sin(a0) * r0,
                        cx + Mth.cos(a1) * r1, y1, cz + Mth.sin(a1) * r1,
                        0.32F * (1.1F - f0 * 0.65F), 0.22F, 0.88F, 0.34F, env * 0.66F);
            }
        }
        // Giant 2-tier blooming lotus canopy (8 outer emerald petals + 8 inner jade-gold petals opening smoothly)
        for (int tier = 0; tier < 2; tier++) {
            int petals = 8;
            float baseY = cy + (tier == 0 ? 0.55F : 2.1F);
            float pLen = (tier == 0 ? 8.8F : 5.4F) * open;
            float tiltUp = (tier == 0 ? 0.28F : 0.72F) * (1.15F - open * 0.38F);
            float rC = tier == 0 ? 0.24F : 0.72F;
            float gC = tier == 0 ? 0.92F : 1.0F;
            float bC = tier == 0 ? 0.42F : 0.52F;
            for (int i = 0; i < petals; i++) {
                float a = i * (Mth.TWO_PI / petals) + tier * (Mth.PI / petals) + ageSec * (tier == 0 ? 0.22F : -0.35F);
                emitPetal(pose, vc, cx, baseY, cz, a, pLen, pLen * 0.32F, pLen * tiltUp,
                        rC, gC, bC, env * 0.58F);
            }
        }
    }

    /** 7. LIGHT — Judgment of Dawn (3 orthogonal golden armillary gimbal rings + 6 feathered seraphim light-wings). */
    private static void drawLightSeraphimJudgment(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                                  float p, float ease, float env, float ageSec) {
        float boom = easeOutCubic(Mth.clamp(p / 0.28F, 0.0F, 1.0F));
        float gy = cy + 6.2F + Mth.sin(ageSec * 1.4F) * 0.45F;

        // 3 huge tilted intersecting golden armillary gimbal rings rotating on orthogonal 3D axes
        emitTiltedRing(pose, vc, cx, gy, cz, 5.4F * boom + 0.8F, 0.26F, 28,
                ageSec * 0.95F, 0.25F, ageSec * 0.4F, 1.0F, 0.88F, 0.36F, env * 0.72F);
        emitTiltedRing(pose, vc, cx, gy, cz, 6.8F * boom + 0.8F, 0.22F, 28,
                -0.35F, ageSec * 0.78F, -ageSec * 0.55F, 1.0F, 0.96F, 0.68F, env * 0.64F);
        emitTiltedRing(pose, vc, cx, gy, cz, 8.2F * boom + 0.8F, 0.18F, 32,
                0.78F, -ageSec * 0.55F, ageSec * 0.82F, 1.0F, 0.84F, 0.28F, env * 0.56F);

        // 6 wide sweeping feathered seraphim light-wings fanning 14 blocks around the axis
        for (int i = 0; i < 6; i++) {
            float a = i * (Mth.TWO_PI / 6.0F) + ageSec * 0.16F;
            float wingOpen = 0.65F + 0.35F * boom;
            for (int f = 0; f < 4; f++) {
                float len = (6.8F - f * 1.05F) * wingOpen;
                float lift = (3.8F - f * 1.25F) * wingOpen;
                float spreadA = a + (f * 0.08F);
                emitStreak(pose, vc,
                        cx + Mth.cos(a) * 1.4F, gy + 0.4F - f * 0.45F, cz + Mth.sin(a) * 1.4F,
                        cx + Mth.cos(spreadA) * (1.4F + len), gy + lift, cz + Mth.sin(spreadA) * (1.4F + len),
                        0.42F - f * 0.06F, 1.0F, 0.94F, 0.62F, env * (0.64F - f * 0.10F));
            }
        }
        // Razor-thin sacred orbital lance bisecting the center (crisp gold-ivory, NOT fat pink tube!)
        emitTaperedTube(pose, vc, cx, cy + 0.05F, cz, 0.52F, 0.28F, 34.0F * boom + 1.0F,
                10, 1.0F, 0.96F, 0.72F, env * 0.54F);
    }

    /** 8. DARKNESS — Event Horizon Eclipse (tilted 28° relativistic accretion disc + lensing halo + void tendrils). */
    private static void drawDarknessEventHorizon(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                                 float p, float ease, float env, float ageSec) {
        float by = cy + 4.8F;
        float rOpen = easeOutCubic(Mth.clamp(p / 0.28F, 0.0F, 1.0F));
        // Tilted 28° Keplerian accretion disc (inner white-violet photon ring -> deep electric indigo outer)
        emitTiltedRing(pose, vc, cx, by, cz, 3.25F + 0.5F * rOpen, 0.52F, 32,
                0.48F, 0.18F, ageSec * 1.6F, 0.96F, 0.78F, 1.0F, env * 0.86F);
        emitTiltedRing(pose, vc, cx, by, cz, 4.9F + 2.2F * rOpen, 1.35F, 32,
                0.48F, 0.18F, ageSec * 1.1F, 0.62F, 0.16F, 1.0F, env * 0.64F);
        emitTiltedRing(pose, vc, cx, by, cz, 7.2F + 3.2F * rOpen, 0.95F, 32,
                0.48F, 0.18F, -ageSec * 0.75F, 0.34F, 0.06F, 0.78F, env * 0.52F);

        // Curved gravitational lensing halo arching perpendicular above & below the black hole
        emitTiltedRing(pose, vc, cx, by, cz, 3.6F + 0.6F * rOpen, 0.34F, 28,
                1.52F, ageSec * 0.25F, 0.18F, 0.78F, 0.36F, 1.0F, env * 0.68F);

        // 8 inward-ripping curved void tendrils sucked off the ground INTO the event horizon!
        for (int i = 0; i < 8; i++) {
            float baseA = ageSec * 1.3F + i * (Mth.TWO_PI / 8.0F);
            int segs = 10;
            for (int s = 0; s < segs; s++) {
                float f0 = s / (float) segs, f1 = (s + 1) / (float) segs;
                float r0 = (1.0F - f0) * 9.8F + f0 * 2.2F;
                float r1 = (1.0F - f1) * 9.8F + f1 * 2.2F;
                float y0 = cy + 0.2F + f0 * f0 * 4.6F;
                float y1 = cy + 0.2F + f1 * f1 * 4.6F;
                float a0 = baseA + f0 * 1.4F, a1 = baseA + f1 * 1.4F;
                emitStreak(pose, vc,
                        cx + Mth.cos(a0) * r0, y0, cz + Mth.sin(a0) * r0,
                        cx + Mth.cos(a1) * r1, y1, cz + Mth.sin(a1) * r1,
                        0.18F * (0.4F + f0 * 0.8F), 0.74F, 0.20F, 1.0F, env * 0.62F);
            }
        }
    }

    /** 9. WIND — Sky-Splitter Cyclone (tilted swaying S-curve tornado funnel + 14 orbiting razor wind-blades). */
    private static void drawWindCycloneFunnel(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                              float p, float ease, float env, float ageSec) {
        // Continuous swaying S-curve tornado funnel built from 6 spiraling wind-shear ribbons
        for (int rib = 0; rib < 6; rib++) {
            float baseA = ageSec * 4.2F + rib * (Mth.TWO_PI / 6.0F);
            int segs = 18;
            for (int s = 0; s < segs; s++) {
                float f0 = s / (float) segs, f1 = (s + 1) / (float) segs;
                float y0 = cy + 0.2F + f0 * 27.0F, y1 = cy + 0.2F + f1 * 27.0F;
                float swayX0 = Mth.sin(ageSec * 2.2F + f0 * 3.8F) * (f0 * 2.6F);
                float swayX1 = Mth.sin(ageSec * 2.2F + f1 * 3.8F) * (f1 * 2.6F);
                float swayZ0 = Mth.cos(ageSec * 1.9F + f0 * 3.1F) * (f0 * 2.0F);
                float swayZ1 = Mth.cos(ageSec * 1.9F + f1 * 3.1F) * (f1 * 2.0F);
                float r0 = 1.4F + f0 * f0 * 9.8F, r1 = 1.4F + f1 * f1 * 9.8F;
                float a0 = baseA + f0 * 6.5F, a1 = baseA + f1 * 6.5F;
                emitStreak(pose, vc,
                        cx + swayX0 + Mth.cos(a0) * r0, y0, cz + swayZ0 + Mth.sin(a0) * r0,
                        cx + swayX1 + Mth.cos(a1) * r1, y1, cz + swayZ1 + Mth.sin(a1) * r1,
                        0.28F + f0 * 0.42F, 0.56F, 0.96F, 0.90F, env * (0.60F - f0 * 0.22F));
            }
        }
        // 14 orbiting horizontal razor wind-blades whipping outward around the lower cyclone
        for (int i = 0; i < 14; i++) {
            float f = (i / 14.0F);
            float a = ageSec * (3.8F + (i % 3) * 0.9F) + i * 0.95F;
            float r = 2.6F + f * 7.8F;
            float by = cy + 0.6F + f * 12.5F;
            emitStreak(pose, vc,
                    cx + Mth.cos(a) * r, by, cz + Mth.sin(a) * r,
                    cx + Mth.cos(a + 0.42F) * r, by + 0.35F, cz + Mth.sin(a + 0.42F) * r,
                    0.18F, 0.86F, 1.0F, 0.98F, env * 0.68F);
        }
    }

    // ------------------------------------------------------------------
    // Channeling & Crisp Distinct Sigil Glyphs
    // ------------------------------------------------------------------

    private static void drawRitualChannel(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                          String element, float p, float ease, float env, float ageSec) {
        float[] rgb = TridentAspectVfx.rgb(colorFor(element));
        float r = rgb[0], g = rgb[1], b = rgb[2];
        float groundR = 7.5F + 0.4F * Mth.sin(ageSec * 3.0F);
        emitFlatRing(pose, vc, cx, cy + 0.14F, cz, 32, groundR, 0.26F, r, g, b, env * 0.55F, ageSec * 0.6F);
        emitTiltedRing(pose, vc, cx, cy + 17.5F, cz, 9.2F * (0.65F + 0.35F * ease), 0.34F, 24,
                0.08F, -0.06F, -ageSec * 1.1F, r, g, b, env * 0.60F);
        for (int i = 0; i < 6; i++) {
            float a = ageSec * 0.9F + i * (Mth.TWO_PI / 6.0F);
            float rad = groundR * (0.95F - 0.55F * ease);
            emitStreak(pose, vc,
                    cx + Mth.cos(a) * rad, cy + 0.15F, cz + Mth.sin(a) * rad,
                    cx + Mth.cos(a) * rad * 0.45F, cy + 17.5F, cz + Mth.sin(a) * rad * 0.45F,
                    0.12F, r, g, b, env * 0.38F);
        }
    }

    private static void drawSigil(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                  String element, float p, float ease, float env, float ageSec) {
        float[] rgb = TridentAspectVfx.rgb(colorFor(element));
        float r = rgb[0], g = rgb[1], b = rgb[2];
        float rad = 1.0F + 3.6F * ease;
        emitFlatRing(pose, vc, cx, cy + 0.12F, cz, sidesFor(element), rad, 0.22F * (1.0F - p * 0.45F),
                r, g, b, env * 0.78F, ageSec * 2.2F);
        emitFlatRing(pose, vc, cx, cy + 0.19F, cz, sidesFor(element) * 2, rad * 0.68F, 0.12F,
                1.0F, 0.98F, 0.92F, env * 0.56F, -ageSec * 2.8F);
        switch (element) {
            case "fire" -> {
                for (int i = 0; i < 8; i++) {
                    float a = ageSec * 1.4F + i * (Mth.TWO_PI / 8.0F);
                    emitStreak(pose, vc, cx + Mth.cos(a) * rad * 0.55F, cy + 0.1F, cz + Mth.sin(a) * rad * 0.55F,
                            cx + Mth.cos(a) * rad * 0.95F, cy + 2.8F * ease, cz + Mth.sin(a) * rad * 0.95F,
                            0.20F, 1.0F, 0.45F, 0.08F, env * 0.76F);
                }
            }
            case "water" -> {
                emitFlatRing(pose, vc, cx, cy + 0.3F + ease * 1.4F, cz, 24, rad * 0.88F, 0.18F, 0.35F, 0.86F, 1.0F, env * 0.72F, 0.0F);
                emitFlatRing(pose, vc, cx, cy + 0.7F + ease * 0.8F, cz, 24, rad * 0.58F, 0.14F, 0.72F, 0.96F, 1.0F, env * 0.58F, 0.0F);
            }
            case "lightning" -> emitBranchingBolt(pose, vc, cx, cy + 7.2F, cz, cx, cy + 0.1F, cz,
                    0.18F, (long) (ageSec * 16), 0.78F, 0.95F, 1.0F, env * 0.88F, true);
            case "ice" -> {
                for (int i = 0; i < 6; i++) {
                    float a = ageSec * 0.6F + i * (Mth.TWO_PI / 6.0F);
                    emitGroundLine(pose, vc, cx, cy + 0.16F, cz, cx + Mth.cos(a) * rad, cy + 0.16F, cz + Mth.sin(a) * rad,
                            0.14F, 0.78F, 0.96F, 1.0F, env * 0.75F);
                }
            }
            case "earth" -> {
                for (int i = 0; i < 6; i++) {
                    float a = i * (Mth.TWO_PI / 6.0F);
                    emitTiltedSpire(pose, vc, cx + Mth.cos(a) * rad * 0.65F, cy, cz + Mth.sin(a) * rad * 0.65F,
                            a, 0.25F, 2.6F * ease, 0.34F, 0.88F, 0.66F, 0.34F, env * 0.76F);
                }
            }
            case "nature" -> {
                for (int i = 0; i < 6; i++) {
                    float a = ageSec * 0.8F + i * (Mth.TWO_PI / 6.0F);
                    emitPetal(pose, vc, cx, cy + 0.25F, cz, a, rad * 0.92F, 0.68F, 1.2F * ease,
                            0.42F, 0.96F, 0.44F, env * 0.68F);
                }
            }
            case "light" -> emitTiltedRing(pose, vc, cx, cy + 1.8F, cz, rad * 0.72F, 0.18F, 20,
                    0.55F, ageSec * 1.8F, 0.25F, 1.0F, 0.95F, 0.65F, env * 0.78F);
            case "darkness" -> emitTiltedRing(pose, vc, cx, cy + 0.95F, cz, Math.max(0.4F, 4.0F - 3.1F * ease), 0.26F, 22,
                    0.35F, 0.0F, ageSec * 2.2F, 0.72F, 0.24F, 1.0F, env * 0.80F);
            case "wind" -> {
                for (int i = 0; i < 3; i++) {
                    emitTiltedRing(pose, vc, cx, cy + 0.4F + i * 0.75F + ease * 0.8F, cz,
                            rad * (0.85F - i * 0.18F), 0.14F, 18, 0.14F, -0.10F, ageSec * 3.0F + i, r, g, b, env * 0.66F);
                }
            }
            default -> {}
        }
    }

    // ------------------------------------------------------------------
    // Geometry Primitives
    // ------------------------------------------------------------------

    private static float easeOutCubic(float t) {
        float inv = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - inv * inv * inv;
    }

    private static float envelope(float p, boolean ritual, boolean channeling) {
        if (ritual) {
            if (channeling) {
                return Mth.clamp(p / 0.12F, 0.0F, 1.0F) * (1.0F - Mth.clamp((p - 0.85F) / 0.15F, 0.0F, 1.0F));
            }
            if (p < 0.05F) return p / 0.05F;
            if (p > 0.68F) return (1.0F - p) / 0.32F;
            return 1.0F;
        }
        return (1.0F - p) * (1.0F - p * 0.22F);
    }

    private static int sidesFor(String element) {
        return switch (element) {
            case "earth" -> 4;
            case "nature" -> 5;
            case "ice" -> 6;
            case "fire" -> 7;
            case "darkness" -> 9;
            case "light" -> 12;
            default -> 24;
        };
    }

    private static int colorFor(String element) {
        return switch (element) {
            case "fire" -> 0xFF4E08;
            case "water" -> 0x26A8FF;
            case "earth" -> 0xD09848;
            case "lightning" -> 0xFFE66D;
            case "ice" -> 0x92EAFF;
            case "nature" -> 0x4CE060;
            case "light" -> 0xFFE97E;
            case "darkness" -> 0x9A38F0;
            case "wind" -> 0x86EDE0;
            default -> 0xFFFFFF;
        };
    }

    private static void emitFlatRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                     int segs, float radius, float thickness,
                                     float r, float g, float b, float a, float rotOffset) {
        if (a <= 0.01F || radius <= 0.02F) return;
        float rIn = Math.max(0.01F, radius - thickness * 0.5F);
        float rOut = radius + thickness * 0.5F;
        for (int i = 0; i < segs; i++) {
            float a0 = rotOffset + (i / (float) segs) * Mth.TWO_PI;
            float a1 = rotOffset + ((i + 1) / (float) segs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(pose, cx + c0 * rIn, cy, cz + s0 * rIn).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx + c0 * rOut, cy, cz + s0 * rOut).color(r, g, b, a * 0.18F).endVertex();
            vc.vertex(pose, cx + c1 * rOut, cy, cz + s1 * rOut).color(r, g, b, a * 0.18F).endVertex();
            vc.vertex(pose, cx + c1 * rIn, cy, cz + s1 * rIn).color(r, g, b, a).endVertex();
        }
    }

    private static void emitTiltedRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                       float radius, float thickness, int segs,
                                       float rxRad, float ryRad, float rzRad,
                                       float r, float g, float b, float a) {
        if (a <= 0.01F || radius <= 0.02F) return;
        Quaternionf q = new Quaternionf().rotateYXZ(ryRad, rxRad, rzRad);
        Vector3f v0 = new Vector3f(), v1 = new Vector3f(), v2 = new Vector3f(), v3 = new Vector3f();
        float rIn = Math.max(0.01F, radius - thickness * 0.5F);
        float rOut = radius + thickness * 0.5F;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            v0.set(c0 * rIn, 0.0F, s0 * rIn).rotate(q).add(cx, cy, cz);
            v1.set(c0 * rOut, 0.0F, s0 * rOut).rotate(q).add(cx, cy, cz);
            v2.set(c1 * rOut, 0.0F, s1 * rOut).rotate(q).add(cx, cy, cz);
            v3.set(c1 * rIn, 0.0F, s1 * rIn).rotate(q).add(cx, cy, cz);
            vc.vertex(pose, v0.x, v0.y, v0.z).color(r, g, b, a).endVertex();
            vc.vertex(pose, v1.x, v1.y, v1.z).color(r, g, b, a * 0.20F).endVertex();
            vc.vertex(pose, v2.x, v2.y, v2.z).color(r, g, b, a * 0.20F).endVertex();
            vc.vertex(pose, v3.x, v3.y, v3.z).color(r, g, b, a).endVertex();
        }
    }

    private static void emitGroundDisc(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                       float radius, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        int segs = 22;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            vc.vertex(pose, cx, cy, cz).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx + Mth.cos(a0) * radius, cy, cz + Mth.sin(a0) * radius).color(r, g, b, 0.0F).endVertex();
            vc.vertex(pose, cx + Mth.cos(a1) * radius, cy, cz + Mth.sin(a1) * radius).color(r, g, b, 0.0F).endVertex();
            vc.vertex(pose, cx, cy, cz).color(r, g, b, a).endVertex();
        }
    }

    private static void emitGroundLine(Matrix4f pose, VertexConsumer vc,
                                       float x0, float y0, float z0, float x1, float y1, float z1,
                                       float halfW, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        float dx = x1 - x0, dz = z1 - z0;
        float len = Math.max(0.001F, (float) Math.hypot(dx, dz));
        float px = -dz / len * halfW, pz = dx / len * halfW;
        vc.vertex(pose, x0 - px, y0, z0 - pz).color(r, g, b, a).endVertex();
        vc.vertex(pose, x0 + px, y0, z0 + pz).color(r, g, b, a).endVertex();
        vc.vertex(pose, x1 + px, y1, z1 + pz).color(r, g, b, a * 0.25F).endVertex();
        vc.vertex(pose, x1 - px, y1, z1 - pz).color(r, g, b, a * 0.25F).endVertex();
    }

    private static void emitStreak(Matrix4f pose, VertexConsumer vc,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   float halfW, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        Vector3f dir = new Vector3f(dx, dy, dz);
        if (dir.lengthSquared() < 1.0e-6F) return;
        dir.normalize();
        Vector3f side = new Vector3f(-dir.z, 0.0F, dir.x);
        if (side.lengthSquared() < 1.0e-4F) side.set(1.0F, 0.0F, 0.0F);
        side.normalize().mul(halfW);
        Vector3f up = new Vector3f(side).cross(dir).normalize().mul(halfW);
        // Crossed twin quads so streaks read cleanly from EVERY camera angle
        vc.vertex(pose, x0 - side.x, y0 - side.y, z0 - side.z).color(r, g, b, a).endVertex();
        vc.vertex(pose, x0 + side.x, y0 + side.y, z0 + side.z).color(r, g, b, a).endVertex();
        vc.vertex(pose, x1 + side.x, y1 + side.y, z1 + side.z).color(r, g, b, a * 0.15F).endVertex();
        vc.vertex(pose, x1 - side.x, y1 - side.y, z1 - side.z).color(r, g, b, a * 0.15F).endVertex();

        vc.vertex(pose, x0 - up.x, y0 - up.y, z0 - up.z).color(r, g, b, a).endVertex();
        vc.vertex(pose, x0 + up.x, y0 + up.y, z0 + up.z).color(r, g, b, a).endVertex();
        vc.vertex(pose, x1 + up.x, y1 + up.y, z1 + up.z).color(r, g, b, a * 0.15F).endVertex();
        vc.vertex(pose, x1 - up.x, y1 - up.y, z1 - up.z).color(r, g, b, a * 0.15F).endVertex();
    }

    private static void emitSolidSphere(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                        float radius, int slices, int stacks,
                                        float r, float g, float b, float a) {
        emitEllipsoid(pose, vc, cx, cy, cz, radius, radius, radius, slices, stacks, r, g, b, a);
    }

    private static void emitEllipsoid(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                      float rx, float ry, float rz, int slices, int stacks,
                                      float r, float g, float b, float a) {
        if (a <= 0.01F || rx <= 0.05F) return;
        for (int st = 0; st < stacks; st++) {
            float phi0 = -Mth.HALF_PI + (st / (float) stacks) * Mth.PI;
            float phi1 = -Mth.HALF_PI + ((st + 1) / (float) stacks) * Mth.PI;
            float y0 = cy + Mth.sin(phi0) * ry, r0 = Mth.cos(phi0);
            float y1 = cy + Mth.sin(phi1) * ry, r1 = Mth.cos(phi1);
            for (int sl = 0; sl < slices; sl++) {
                float t0 = (sl / (float) slices) * Mth.TWO_PI;
                float t1 = ((sl + 1) / (float) slices) * Mth.TWO_PI;
                vc.vertex(pose, cx + Mth.cos(t0) * r0 * rx, y0, cz + Mth.sin(t0) * r0 * rz).color(r, g, b, a).endVertex();
                vc.vertex(pose, cx + Mth.cos(t1) * r0 * rx, y0, cz + Mth.sin(t1) * r0 * rz).color(r, g, b, a).endVertex();
                vc.vertex(pose, cx + Mth.cos(t1) * r1 * rx, y1, cz + Mth.sin(t1) * r1 * rz).color(r, g, b, a).endVertex();
                vc.vertex(pose, cx + Mth.cos(t0) * r1 * rx, y1, cz + Mth.sin(t0) * r1 * rz).color(r, g, b, a).endVertex();
            }
        }
    }

    private static void emitTaperedTube(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                        float rBot, float rTop, float height, int segs,
                                        float r, float g, float b, float a) {
        if (a <= 0.01F || height <= 0.05F) return;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(pose, cx + c0 * rBot, cy, cz + s0 * rBot).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx + c1 * rBot, cy, cz + s1 * rBot).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx + c1 * rTop, cy + height, cz + s1 * rTop).color(r, g, b, a * 0.25F).endVertex();
            vc.vertex(pose, cx + c0 * rTop, cy + height, cz + s0 * rTop).color(r, g, b, a * 0.25F).endVertex();
        }
    }

    private static void emitTiltedSpire(Matrix4f pose, VertexConsumer vc, float bx, float by, float bz,
                                        float azimuth, float tiltRad, float height, float baseW,
                                        float r, float g, float b, float a) {
        if (a <= 0.01F || height <= 0.1F) return;
        float ca = Mth.cos(azimuth), sa = Mth.sin(azimuth);
        float tipX = bx + ca * Mth.sin(tiltRad) * height;
        float tipY = by + Mth.cos(tiltRad) * height;
        float tipZ = bz + sa * Mth.sin(tiltRad) * height;
        for (int side = 0; side < 4; side++) {
            float s0 = azimuth + side * Mth.HALF_PI;
            float s1 = azimuth + (side + 1) * Mth.HALF_PI;
            vc.vertex(pose, bx + Mth.cos(s0) * baseW, by, bz + Mth.sin(s0) * baseW).color(r, g, b, a).endVertex();
            vc.vertex(pose, bx + Mth.cos(s1) * baseW, by, bz + Mth.sin(s1) * baseW).color(r, g, b, a).endVertex();
            vc.vertex(pose, tipX, tipY, tipZ).color(r, g, b, a * 0.45F).endVertex();
            vc.vertex(pose, tipX, tipY, tipZ).color(r, g, b, a * 0.45F).endVertex();
        }
    }

    private static void emitPetal(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                  float angle, float length, float halfW, float lift,
                                  float r, float g, float b, float a) {
        if (a <= 0.01F || length <= 0.05F) return;
        float c = Mth.cos(angle), s = Mth.sin(angle);
        float tx = -s * halfW, tz = c * halfW;
        float mx = cx + c * length * 0.55F, mz = cz + s * length * 0.55F;
        float tipX = cx + c * length, tipZ = cz + s * length;
        vc.vertex(pose, cx, cy, cz).color(r, g, b, a).endVertex();
        vc.vertex(pose, mx - tx, cy + lift * 0.65F, mz - tz).color(r, g, b, a * 0.85F).endVertex();
        vc.vertex(pose, tipX, cy + lift, tipZ).color(1.0F, 1.0F, 0.82F, a * 0.25F).endVertex();
        vc.vertex(pose, mx + tx, cy + lift * 0.65F, mz + tz).color(r, g, b, a * 0.85F).endVertex();
    }

    private static void emitBranchingBolt(Matrix4f pose, VertexConsumer vc,
                                          float x0, float y0, float z0, float x1, float y1, float z1,
                                          float halfW, long seed, float r, float g, float b, float a,
                                          boolean withBranches) {
        if (a <= 0.01F) return;
        int segs = 10;
        float px = x0, py = y0, pz = z0;
        for (int i = 1; i <= segs; i++) {
            float t = i / (float) segs;
            float jit = (i == segs) ? 0.0F : 0.95F * (1.0F - Math.abs(t - 0.5F));
            long h = seed * 37L + i * 197L;
            float jx = (((h * 1103515245L + 12345L) & 0x7FF) / 1024.0F - 1.0F) * jit;
            float jz = (((h * 214013L + 2531011L) & 0x7FF) / 1024.0F - 1.0F) * jit;
            float nx = Mth.lerp(t, x0, x1) + jx;
            float ny = Mth.lerp(t, y0, y1);
            float nz = Mth.lerp(t, z0, z1) + jz;
            emitStreak(pose, vc, px, py, pz, nx, ny, nz, halfW, r, g, b, a);
            if (withBranches && (i == 3 || i == 6 || i == 8)) {
                float ba = ((h % 360) * Mth.DEG_TO_RAD);
                emitStreak(pose, vc, nx, ny, nz,
                        nx + Mth.cos(ba) * 3.8F, ny - 3.2F, nz + Mth.sin(ba) * 3.8F,
                        halfW * 0.45F, r, g, b, a * 0.65F);
            }
            px = nx;
            py = ny;
            pz = nz;
        }
    }

    private static void emitJaggedGroundArc(Matrix4f pose, VertexConsumer vc,
                                            float x0, float y0, float z0, float x1, float y1, float z1,
                                            float halfW, long seed, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        float px = x0, pz = z0;
        for (int i = 1; i <= 5; i++) {
            float t = i / 5.0F;
            float jit = (i == 5) ? 0.0F : 0.65F;
            long h = seed * 53L + i * 131L;
            float jx = (((h * 1103515245L + 12345L) & 0x7FF) / 1024.0F - 1.0F) * jit;
            float jz = (((h * 214013L + 2531011L) & 0x7FF) / 1024.0F - 1.0F) * jit;
            float nx = Mth.lerp(t, x0, x1) + jx;
            float nz = Mth.lerp(t, z0, z1) + jz;
            emitGroundLine(pose, vc, px, y0, pz, nx, y1, nz, halfW, r, g, b, a);
            px = nx;
            pz = nz;
        }
    }
}
