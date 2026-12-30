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
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * AAA coded-geometry 3D additive + dark-core spectacle renderer for all 9 Sigils and 9 Rituals.
 *
 * <p>Rituals split cleanly into two dramatic phases:
 * <ul>
 *   <li><b>Channeling ({@code onCast}):</b> grand ground sanctuary + elevated overhead sky magic
 *       circles pulling vertical converging energy beams down toward the ground array.</li>
 *   <li><b>Cataclysmic Detonation ({@code onImpact}):</b> gentle {@link RitualCameraShake} tremor
 *       plus nine completely distinct sky-high monuments (headlined by Infernal Ritual's Megumin
 *       sky-to-earth crimson-gold pillar, triple overhead arrays, volcanic dark-core blast dome,
 *       mushroom torus, double Mach shockwaves, and spiraling ember ribbons).</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class SigilRitualVfxRenderer {

    private static final int MAX_ACTIVE = 16;

    private static final RenderStateShard.TransparencyStateShard ADDITIVE_ALPHA =
            new RenderStateShard.TransparencyStateShard(
                    "duality_sigil_ritual_add",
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

    private static final RenderStateShard.TransparencyStateShard DARK_ALPHA =
            new RenderStateShard.TransparencyStateShard(
                    "duality_sigil_ritual_dark",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.defaultBlendFunc();
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    });

    private static final RenderType VFX_ADD = VfxState.create("duality_sigil_ritual_vfx_add", ADDITIVE_ALPHA);
    private static final RenderType VFX_DARK = VfxState.create("duality_sigil_ritual_vfx_dark", DARK_ALPHA);

    private static final class VfxState extends RenderType {
        private VfxState(String name, VertexFormat fmt, VertexFormat.Mode mode, int buf,
                         boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, fmt, mode, buf, affectsCrumbling, sortOnUpload, setup, clear);
        }

        static RenderType create(String name, RenderStateShard.TransparencyStateShard transparency) {
            return RenderType.create(
                    name,
                    DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS,
                    1_048_576,
                    false,
                    false,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_SHADER)
                            .setTextureState(NO_TEXTURE)
                            .setTransparencyState(transparency)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setCullState(CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false));
        }
    }

    private record Effect(double x, double y, double z, String element,
                          boolean ritual, boolean channeling, long bornTick, int lifeTicks) {}

    private static final Deque<Effect> ACTIVE = new ArrayDeque<>(MAX_ACTIVE);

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
            RitualCameraShake.trigger(x, y, z, 1.0F, 22);
        }
        enqueue(x, y, z, elementId.getPath(), ritual, false, ritual ? 150 : 24);
    }

    private static void enqueue(double x, double y, double z, String element,
                                boolean ritual, boolean channeling, int lifeTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.pollFirst();
        }
        ACTIVE.addLast(new Effect(x, y, z, element, ritual, channeling, mc.level.getGameTime(), lifeTicks));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (ACTIVE.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }
        long now = mc.level.getGameTime();
        ACTIVE.removeIf(e -> now - e.bornTick() >= e.lifeTicks());
        if (ACTIVE.isEmpty()) return;

        Matrix4f pose = event.getPoseStack().last().pose();
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // Pass 1: dark-core silhouettes for monumental contrast (Fire blast dome, Darkness singularity, Sigil shadows)
        VertexConsumer darkVc = buffers.getBuffer(VFX_DARK);
        boolean emittedDark = false;
        for (Effect e : ACTIVE) {
            float p = Mth.clamp(((now - e.bornTick()) + partial) / e.lifeTicks(), 0.0F, 1.0F);
            float ease = 1.0F - (1.0F - p) * (1.0F - p) * (1.0F - p);
            float env = envelope(p, e.ritual(), e.channeling());
            float cx = (float) (e.x() - cam.x);
            float cy = (float) (e.y() - cam.y);
            float cz = (float) (e.z() - cam.z);

            if (e.ritual() && !e.channeling()) {
                if ("fire".equals(e.element())) {
                    // Grounded hemispherical blast dome (never hangs below ground like a floating sphere)
                    float domeR = 2.0F + 4.4F * ease;
                    emitHemisphereDome(pose, darkVc, cx, cy + 0.05F, cz, domeR, 14, 7,
                            0.18F, 0.03F, 0.01F, env * 0.44F);
                    emittedDark = true;
                } else if ("darkness".equals(e.element())) {
                    float coreR = 2.0F + 1.2F * Mth.sin(p * Mth.PI);
                    emitSphereShell(pose, darkVc, cx, cy + 3.4F, cz, coreR, 14, 10,
                            0.02F, 0.005F, 0.05F, env * 0.78F);
                    emitGroundDisc(pose, darkVc, cx, cy + 0.05F, cz, 8.0F,
                            0.04F, 0.01F, 0.10F, env * 0.46F);
                    emittedDark = true;
                } else if ("lightning".equals(e.element())) {
                    emitGroundDisc(pose, darkVc, cx, cy + 23.8F, cz, 10.0F,
                            0.04F, 0.05F, 0.12F, env * 0.52F);
                    emittedDark = true;
                }
            } else if ("darkness".equals(e.element())) {
                emitGroundDisc(pose, darkVc, cx, cy + 0.04F, cz, 2.2F + p * 1.6F,
                        0.05F, 0.01F, 0.12F, env * 0.54F);
                emittedDark = true;
            }
        }
        if (emittedDark) {
            buffers.endBatch(VFX_DARK);
        }

        // Pass 2: true additive elemental geometry
        VertexConsumer vc = buffers.getBuffer(VFX_ADD);
        for (Effect e : ACTIVE) {
            float p = Mth.clamp(((now - e.bornTick()) + partial) / e.lifeTicks(), 0.0F, 1.0F);
            float ease = 1.0F - (1.0F - p) * (1.0F - p) * (1.0F - p);
            float env = envelope(p, e.ritual(), e.channeling());
            float ageSec = ((now - e.bornTick()) + partial) / 20.0F;
            float cx = (float) (e.x() - cam.x);
            float cy = (float) (e.y() - cam.y);
            float cz = (float) (e.z() - cam.z);
            float[] rgb = TridentAspectVfx.rgb(colorFor(e.element()));
            float r = rgb[0], g = rgb[1], b = rgb[2];

            if (e.ritual()) {
                if (e.channeling()) {
                    drawRitualChannel(pose, vc, cx, cy, cz, e.element(), p, ease, env, ageSec, r, g, b);
                } else {
                    drawRitualCataclysm(pose, vc, cx, cy, cz, e.element(), p, ease, env, ageSec, r, g, b);
                }
            } else {
                drawSigil(pose, vc, cx, cy, cz, e.element(), p, ease, env, ageSec, r, g, b);
            }
        }
        buffers.endBatch(VFX_ADD);
    }

    private static void drawSigil(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                  String element, float p, float ease, float env, float ageSec,
                                  float r, float g, float b) {
        float rad = 1.0F + 3.6F * ease;
        // Crisp inscribed elemental crest wave + counter-rotating inner rune star
        emitPolyRing(pose, vc, cx, cy + 0.12F, cz, sidesFor(element), rad, 0.22F * (1.0F - p * 0.45F),
                r, g, b, env * 0.78F, ageSec * 2.2F);
        emitPolyRing(pose, vc, cx, cy + 0.19F, cz, sidesFor(element) * 2, rad * 0.68F, 0.12F,
                1.0F, 0.98F, 0.92F, env * 0.56F, -ageSec * 2.8F);
        emitRing(pose, vc, cx, cy + 0.28F, cz, rad * 0.36F, 0.14F, r, g, b, env * 0.68F);

        switch (element) {
            case "fire" -> emitSpikes(pose, vc, cx, cy + 0.08F, cz, 8, rad * 0.62F, 3.0F * (1.0F - p * 0.25F),
                    0.28F, 1.0F, 0.50F, 0.10F, env * 0.76F, ageSec * 1.4F);
            case "water" -> {
                emitRing(pose, vc, cx, cy + 0.3F + ease * 1.5F, cz, rad * 0.88F, 0.18F, 0.35F, 0.86F, 1.0F, env * 0.72F);
                emitRing(pose, vc, cx, cy + 0.7F + ease * 0.9F, cz, rad * 0.58F, 0.14F, 0.72F, 0.96F, 1.0F, env * 0.58F);
            }
            case "nature" -> emitSpikes(pose, vc, cx, cy + 0.08F, cz, 8, rad * 0.58F, 2.4F * ease,
                    0.22F, 0.48F, 0.96F, 0.40F, env * 0.70F, ageSec * 1.0F);
            case "lightning" -> {
                emitJaggedPillar(pose, vc, cx, cy + 7.2F, cz, cx, cy + 0.1F, cz,
                        0.18F, (long) (ageSec * 16), 0.78F, 0.95F, 1.0F, env * 0.88F);
                emitJaggedPillar(pose, vc, cx + 1.5F, cy + 5.5F, cz, cx, cy + 0.1F, cz,
                        0.10F, (long) (ageSec * 19 + 5), 1.0F, 0.95F, 0.52F, env * 0.68F);
            }
            case "ice" -> emitSpikes(pose, vc, cx, cy + 0.1F, cz, 6, rad * 0.74F, 2.8F * (1.0F - p * 0.15F),
                    0.22F, 0.78F, 0.96F, 1.0F, env * 0.78F, ageSec * 0.6F);
            case "earth" -> emitSpikes(pose, vc, cx, cy + 0.05F, cz, 6, rad * 0.68F, 2.6F * (1.0F - p * 0.2F),
                    0.38F, 0.88F, 0.66F, 0.34F, env * 0.80F, 0.0F);
            case "wind" -> {
                for (int i = 0; i < 3; i++) {
                    emitRing(pose, vc, cx, cy + 0.35F + i * 0.75F + ease * 0.9F, cz,
                            rad * (0.85F - i * 0.18F), 0.14F, r, g, b, env * 0.66F);
                }
            }
            case "light" -> emitPillar(pose, vc, cx, cy + 0.05F, cz, 0.42F * (1.0F - p * 0.35F), 7.2F,
                    1.0F, 0.95F, 0.68F, env * 0.76F);
            case "darkness" -> {
                emitRing(pose, vc, cx, cy + 0.35F, cz, Math.max(0.35F, 4.2F - 3.4F * ease),
                        0.26F, 0.72F, 0.24F, 1.0F, env * 0.80F);
                emitPillar(pose, vc, cx, cy + 0.1F, cz, 0.28F, 4.5F, 0.56F, 0.18F, 0.92F, env * 0.52F);
            }
            default -> {}
        }
    }

    private static void drawRitualChannel(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                          String element, float p, float ease, float env, float ageSec,
                                          float r, float g, float b) {
        float groundR = 7.5F + 0.45F * Mth.sin(ageSec * 3.0F);
        float skyY = cy + 17.5F;
        // Ground grand sanctuary arrays
        emitPolyRing(pose, vc, cx, cy + 0.14F, cz, 32, groundR, 0.28F, r, g, b, env * 0.58F, ageSec * 0.6F);
        emitPolyRing(pose, vc, cx, cy + 0.22F, cz, sidesFor(element) * 2, groundR * 0.72F, 0.18F,
                1.0F, 0.96F, 0.88F, env * 0.44F, -ageSec * 0.9F);
        // Overhead sky magic array gathering power from the heavens
        emitPolyRing(pose, vc, cx, skyY, cz, 32, 9.5F * (0.65F + 0.35F * ease), 0.38F,
                r, g, b, env * 0.64F, -ageSec * 1.1F);
        emitPolyRing(pose, vc, cx, skyY + 1.4F, cz, sidesFor(element), 6.2F * (0.65F + 0.35F * ease), 0.26F,
                1.0F, 0.95F, 0.82F, env * 0.54F, ageSec * 1.6F);
        // 6 vertical converging tether beams linking sky circle to ground circle
        for (int i = 0; i < 6; i++) {
            float a = ageSec * 0.9F + i * (Mth.TWO_PI / 6.0F);
            float rad = groundR * (0.95F - 0.55F * ease);
            emitPillar(pose, vc, cx + Mth.cos(a) * rad, cy + 0.1F, cz + Mth.sin(a) * rad,
                    0.12F + 0.08F * ease, skyY - cy, r, g, b, env * 0.36F);
        }
    }

    private static void drawRitualCataclysm(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                            String element, float p, float ease, float env, float ageSec,
                                            float r, float g, float b) {
        float impactSnap = Mth.clamp(p / 0.10F, 0.0F, 1.0F);
        float boomEase = 1.0F - (1.0F - Mth.clamp(p / 0.35F, 0.0F, 1.0F)) * (1.0F - Mth.clamp(p / 0.35F, 0.0F, 1.0F));
        float domainR = 9.5F + 1.2F * boomEase;

        // Shared grand perimeter rune array anchoring the cataclysm zone
        emitPolyRing(pose, vc, cx, cy + 0.16F, cz, 36, domainR, 0.32F, r, g, b, env * 0.58F, ageSec * 0.38F);
        emitPolyRing(pose, vc, cx, cy + 0.24F, cz, sidesFor(element) * 2, domainR * 0.74F, 0.18F,
                1.0F, 0.97F, 0.90F, env * 0.42F, -ageSec * 0.55F);

        switch (element) {
            case "fire" -> {
                // MEGUMIN EXPLOSION: triple overhead sky arrays -> colossal crimson-gold pillar slams DOWN!
                float dropY = cy + 34.0F * (1.0F - impactSnap);
                float colH = 34.0F * impactSnap + 2.0F;
                float colR = (2.8F + 1.0F * boomEase) * (1.0F - p * 0.35F);
                // Triple concentric sky magic circles
                emitPolyRing(pose, vc, cx, cy + 16.0F, cz, 32, 9.8F, 0.38F, 1.0F, 0.62F, 0.16F, env * 0.68F, ageSec * 1.4F);
                emitPolyRing(pose, vc, cx, cy + 21.0F, cz, 12, 7.6F, 0.30F, 1.0F, 0.85F, 0.38F, env * 0.60F, -ageSec * 1.9F);
                emitPolyRing(pose, vc, cx, cy + 26.0F, cz, 8, 5.4F, 0.26F, 1.0F, 0.95F, 0.68F, env * 0.56F, ageSec * 2.4F);
                // Colossal sky-to-earth crimson outer pillar + gold mid + restrained white-hot inner core
                emitPillar(pose, vc, cx, dropY, cz, colR, colH, 1.0F, 0.22F, 0.04F, env * 0.42F);
                emitPillar(pose, vc, cx, dropY, cz, colR * 0.62F, colH, 1.0F, 0.62F, 0.12F, env * 0.48F);
                emitPillar(pose, vc, cx, dropY, cz, colR * 0.28F, colH, 1.0F, 0.94F, 0.72F, env * 0.55F);
                // Double fast ground Mach shockwave rings
                float sw1 = 1.2F + 12.5F * boomEase;
                float sw2 = 0.8F + 9.2F * ease;
                emitRing(pose, vc, cx, cy + 0.32F, cz, sw1, 0.85F * (1.0F - p * 0.55F), 1.0F, 0.42F, 0.08F, env * 0.76F);
                emitRing(pose, vc, cx, cy + 0.55F, cz, sw2, 0.48F, 1.0F, 0.90F, 0.52F, env * 0.62F);
                // Rising mushroom-crown torus
                float crownY = cy + 6.5F + 11.5F * ease;
                emitRing(pose, vc, cx, crownY, cz, 4.2F + 4.0F * ease, 1.35F, 1.0F, 0.36F, 0.06F, env * 0.64F);
                emitRing(pose, vc, cx, crownY + 0.8F, cz, 3.0F + 2.8F * ease, 0.75F, 1.0F, 0.82F, 0.34F, env * 0.54F);
                // 8 spiraling ember ribbons
                emitHelixRibbons(pose, vc, cx, cy + 0.2F, cz, 8, 3.8F, 24.0F, 0.28F, ageSec * 3.0F,
                        1.0F, 0.56F, 0.12F, env * 0.62F);
            }
            case "water" -> {
                // Abyssal Maelstrom: 26b swirling hydro-vortex + 3 crashing tsunami waves
                emitPillar(pose, vc, cx, cy + 0.1F, cz, 2.1F, 26.0F * impactSnap + 1.0F, 0.18F, 0.72F, 1.0F, env * 0.62F);
                emitPillar(pose, vc, cx, cy + 0.1F, cz, 0.95F, 26.0F * impactSnap + 1.0F, 0.78F, 0.98F, 1.0F, env * 0.70F);
                for (int i = 0; i < 3; i++) {
                    float wp = (p * 2.2F + i * 0.33F) % 1.0F;
                    emitRing(pose, vc, cx, cy + 0.35F + i * 0.95F + wp * 1.4F, cz,
                            1.5F + wp * 10.5F, 0.55F * (1.0F - wp * 0.5F), 0.24F, 0.82F, 1.0F, env * (1.0F - wp * 0.6F) * 0.72F);
                }
                emitHelixRibbons(pose, vc, cx, cy + 0.2F, cz, 6, 4.2F, 22.0F, 0.34F, ageSec * 2.8F,
                        0.32F, 0.88F, 1.0F, env * 0.60F);
            }
            case "earth" -> {
                // Tectonic Shatter: 8 magma-gold fault rays + 9 towering basalt-gold monolith spires
                for (int i = 0; i < 8; i++) {
                    float a = i * (Mth.TWO_PI / 8.0F);
                    float ex = cx + Mth.cos(a) * 10.2F, ez = cz + Mth.sin(a) * 10.2F;
                    emitGroundLine(pose, vc, cx, cy + 0.18F, cz, ex, cy + 0.18F, ez, 0.26F,
                            1.0F, 0.68F, 0.22F, env * 0.74F);
                }
                emitSpikes(pose, vc, cx, cy + 0.05F, cz, 8, domainR * 0.68F, 9.5F * boomEase + 2.5F,
                        0.85F, 0.88F, 0.64F, 0.30F, env * 0.76F, 0.2F);
                emitSpikes(pose, vc, cx, cy + 0.05F, cz, 1, 0.01F, 14.0F * boomEase + 3.0F,
                        1.35F, 1.0F, 0.78F, 0.38F, env * 0.80F, 0.0F);
                emitRing(pose, vc, cx, cy + 0.30F, cz, 1.2F + 10.5F * boomEase, 0.65F, 0.96F, 0.72F, 0.28F, env * 0.70F);
            }
            case "lightning" -> {
                // Heavenly Rail-Tempest: storm vortex ring + 32b main bolt + 6 forked perimeter bolts
                emitPolyRing(pose, vc, cx, cy + 24.0F, cz, 24, 9.8F, 0.55F, 0.55F, 0.88F, 1.0F, env * 0.72F, ageSec * 2.2F);
                emitPillar(pose, vc, cx, cy + 0.1F, cz, 1.05F, 25.0F, 0.68F, 0.94F, 1.0F, env * 0.76F);
                emitJaggedPillar(pose, vc, cx, cy + 32.0F, cz, cx, cy + 0.1F, cz,
                        0.55F, (long) (ageSec * 14), 1.0F, 0.98F, 0.72F, env * 0.90F);
                for (int i = 0; i < 6; i++) {
                    float a = i * (Mth.TWO_PI / 6.0F) + Mth.sin(ageSec * 2.0F + i) * 0.25F;
                    float tx = cx + Mth.cos(a) * 6.8F, tz = cz + Mth.sin(a) * 6.8F;
                    emitJaggedPillar(pose, vc, tx * 0.6F + cx * 0.4F, cy + 24.0F, tz * 0.6F + cz * 0.4F,
                            tx, cy + 0.1F, tz, 0.26F, (long) (ageSec * 18 + i * 13), 0.72F, 0.95F, 1.0F, env * 0.80F);
                }
                emitRing(pose, vc, cx, cy + 0.30F, cz, 1.0F + 9.5F * boomEase, 0.52F, 1.0F, 0.94F, 0.52F, env * 0.74F);
            }
            case "ice" -> {
                // Glacier Cathedral: 6-pointed mandala + 12 tall crystalline icicle spires + cryo-pillar
                emitPillar(pose, vc, cx, cy + 0.1F, cz, 1.45F, 24.0F * impactSnap + 1.0F, 0.72F, 0.95F, 1.0F, env * 0.62F);
                emitSpikes(pose, vc, cx, cy + 0.08F, cz, 6, domainR * 0.48F, 13.5F * boomEase + 2.5F,
                        0.72F, 0.78F, 0.96F, 1.0F, env * 0.78F, ageSec * 0.15F);
                emitSpikes(pose, vc, cx, cy + 0.08F, cz, 6, domainR * 0.82F, 8.8F * boomEase + 2.0F,
                        0.58F, 0.60F, 0.90F, 1.0F, env * 0.72F, Mth.PI / 6.0F + ageSec * 0.15F);
                emitPolyRing(pose, vc, cx, cy + 1.8F, cz, 6, domainR * 0.85F, 0.28F, 0.86F, 0.98F, 1.0F, env * 0.62F, ageSec * 0.25F);
            }
            case "nature" -> {
                // World-Tree Bloom: 24b emerald-gold trunk + 6 helical vine ribbons + 12-petal lotus mandala
                emitPillar(pose, vc, cx, cy + 0.1F, cz, 1.6F, 24.0F * impactSnap + 1.0F, 0.42F, 0.96F, 0.48F, env * 0.60F);
                emitPillar(pose, vc, cx, cy + 0.1F, cz, 0.65F, 24.0F * impactSnap + 1.0F, 0.96F, 1.0F, 0.72F, env * 0.68F);
                emitHelixRibbons(pose, vc, cx, cy + 0.2F, cz, 6, 3.2F, 20.0F, 0.28F, ageSec * 1.4F,
                        0.55F, 1.0F, 0.42F, env * 0.60F);
                emitSpikes(pose, vc, cx, cy + 0.12F, cz, 12, domainR * 0.58F, 4.6F + 1.4F * Mth.sin(ageSec * 2.0F),
                        0.45F, 0.68F, 1.0F, 0.58F, env * 0.62F, ageSec * 0.45F);
            }
            case "light" -> {
                // Judgment of Dawn: 3 angelic astrolabe halos + blazing 36b orbital solar lance + 12 sunburst rays
                emitPillar(pose, vc, cx, cy + 0.08F, cz, 2.1F, 36.0F * impactSnap + 1.0F, 1.0F, 0.90F, 0.46F, env * 0.72F);
                emitPillar(pose, vc, cx, cy + 0.08F, cz, 0.92F, 36.0F * impactSnap + 1.0F, 1.0F, 1.0F, 0.90F, env * 0.80F);
                for (int i = 0; i < 3; i++) {
                    float hy = cy + 12.0F + i * 6.0F + Mth.sin(ageSec * 2.0F + i) * 0.45F;
                    emitPolyRing(pose, vc, cx, hy, cz, 24, 6.2F - i * 1.1F, 0.28F,
                            1.0F, 0.95F, 0.66F, env * 0.64F, (i % 2 == 0 ? 1 : -1) * ageSec * 1.3F);
                }
                for (int i = 0; i < 12; i++) {
                    float a = ageSec * 0.35F + i * (Mth.TWO_PI / 12.0F);
                    emitGroundLine(pose, vc, cx, cy + 0.22F, cz,
                            cx + Mth.cos(a) * domainR * 1.08F, cy + 0.22F, cz + Mth.sin(a) * domainR * 1.08F,
                            0.24F, 1.0F, 0.96F, 0.68F, env * 0.62F);
                }
            }
            case "darkness" -> {
                // Event Horizon Singularity: tilted accretion disc + twin 28b polar void-jets + collapsing rings
                emitRing(pose, vc, cx, cy + 3.6F, cz, 4.4F + 5.6F * boomEase, 0.85F, 0.72F, 0.22F, 1.0F, env * 0.74F);
                emitRing(pose, vc, cx, cy + 3.6F, cz, 3.2F + 2.6F * boomEase, 0.38F, 0.98F, 0.68F, 1.0F, env * 0.72F);
                emitPillar(pose, vc, cx, cy + 3.6F, cz, 0.85F, 24.0F * impactSnap + 1.0F, 0.68F, 0.24F, 1.0F, env * 0.76F);
                emitPillar(pose, vc, cx, cy + 0.08F, cz, 0.85F, 3.6F, 0.68F, 0.24F, 1.0F, env * 0.76F);
                float collapseR = Math.max(1.2F, 10.2F * (1.0F - (p * 2.0F % 1.0F)));
                emitRing(pose, vc, cx, cy + 0.45F, cz, collapseR, 0.32F, 0.82F, 0.32F, 1.0F, env * 0.68F);
            }
            case "wind" -> {
                // Sky-Splitter Hurricane: 30b inverted funnel of 10 stacked rotating wind ribbons
                for (int i = 0; i < 10; i++) {
                    float f = i / 9.0F;
                    float ry = cy + 0.6F + f * 28.0F;
                    float rr = 1.8F + f * f * 9.8F;
                    emitPolyRing(pose, vc, cx, ry, cz, 16, rr, 0.30F + f * 0.16F,
                            0.62F, 0.98F, 0.92F, env * (0.64F - f * 0.25F), ageSec * (3.6F - f * 1.4F) + i * 0.7F);
                }
                emitHelixRibbons(pose, vc, cx, cy + 0.3F, cz, 4, 4.8F, 24.0F, 0.26F, ageSec * 4.2F,
                        0.78F, 1.0F, 0.96F, env * 0.56F);
            }
            default -> {}
        }
    }

    private static float envelope(float p, boolean ritual, boolean channeling) {
        if (ritual) {
            if (channeling) {
                return Mth.clamp(p / 0.12F, 0.0F, 1.0F) * (1.0F - Mth.clamp((p - 0.85F) / 0.15F, 0.0F, 1.0F));
            }
            if (p < 0.06F) return p / 0.06F;
            if (p > 0.72F) return (1.0F - p) / 0.28F;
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
            case "fire" -> 0xFF5A1A;
            case "water" -> 0x38B6FF;
            case "earth" -> 0xD09848;
            case "lightning" -> 0xFFE66D;
            case "ice" -> 0x9BE8FF;
            case "nature" -> 0x56E06A;
            case "light" -> 0xFFF2A8;
            case "darkness" -> 0x9A4CE8;
            case "wind" -> 0x9AE8DE;
            default -> 0xFFFFFF;
        };
    }

    private static void emitRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                 float radius, float thickness, float r, float g, float b, float a) {
        emitPolyRing(pose, vc, cx, cy, cz, 28, radius, thickness, r, g, b, a, 0.0F);
    }

    private static void emitPolyRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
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
            vc.vertex(pose, cx + c0 * rOut, cy, cz + s0 * rOut).color(r, g, b, a * 0.22F).endVertex();
            vc.vertex(pose, cx + c1 * rOut, cy, cz + s1 * rOut).color(r, g, b, a * 0.22F).endVertex();
            vc.vertex(pose, cx + c1 * rIn, cy, cz + s1 * rIn).color(r, g, b, a).endVertex();
        }
    }

    private static void emitGroundDisc(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                       float radius, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        int segs = 20;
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
        vc.vertex(pose, x1 + px, y1, z1 + pz).color(r, g, b, a * 0.1F).endVertex();
        vc.vertex(pose, x1 - px, y1, z1 - pz).color(r, g, b, a * 0.1F).endVertex();
    }

    private static void emitHemisphereDome(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                           float radius, int slices, int stacks,
                                           float r, float g, float b, float a) {
        if (a <= 0.01F || radius <= 0.05F) return;
        for (int st = 0; st < stacks; st++) {
            float f0 = st / (float) stacks;
            float f1 = (st + 1) / (float) stacks;
            float phi0 = f0 * Mth.HALF_PI;
            float phi1 = f1 * Mth.HALF_PI;
            float y0 = cy + Mth.sin(phi0) * radius, r0 = Mth.cos(phi0) * radius;
            float y1 = cy + Mth.sin(phi1) * radius, r1 = Mth.cos(phi1) * radius;
            float a0 = a * (1.0F - f0 * 0.65F);
            float a1 = a * (1.0F - f1 * 0.65F);
            for (int sl = 0; sl < slices; sl++) {
                float t0 = (sl / (float) slices) * Mth.TWO_PI;
                float t1 = ((sl + 1) / (float) slices) * Mth.TWO_PI;
                vc.vertex(pose, cx + Mth.cos(t0) * r0, y0, cz + Mth.sin(t0) * r0).color(r, g, b, a0).endVertex();
                vc.vertex(pose, cx + Mth.cos(t1) * r0, y0, cz + Mth.sin(t1) * r0).color(r, g, b, a0).endVertex();
                vc.vertex(pose, cx + Mth.cos(t1) * r1, y1, cz + Mth.sin(t1) * r1).color(r, g, b, a1).endVertex();
                vc.vertex(pose, cx + Mth.cos(t0) * r1, y1, cz + Mth.sin(t0) * r1).color(r, g, b, a1).endVertex();
            }
        }
    }

    private static void emitSphereShell(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                        float radius, int slices, int stacks,
                                        float r, float g, float b, float a) {
        if (a <= 0.01F || radius <= 0.05F) return;
        for (int st = 0; st < stacks; st++) {
            float phi0 = -Mth.HALF_PI + (st / (float) stacks) * Mth.PI;
            float phi1 = -Mth.HALF_PI + ((st + 1) / (float) stacks) * Mth.PI;
            float y0 = cy + Mth.sin(phi0) * radius, r0 = Mth.cos(phi0) * radius;
            float y1 = cy + Mth.sin(phi1) * radius, r1 = Mth.cos(phi1) * radius;
            for (int sl = 0; sl < slices; sl++) {
                float t0 = (sl / (float) slices) * Mth.TWO_PI;
                float t1 = ((sl + 1) / (float) slices) * Mth.TWO_PI;
                vc.vertex(pose, cx + Mth.cos(t0) * r0, y0, cz + Mth.sin(t0) * r0).color(r, g, b, a).endVertex();
                vc.vertex(pose, cx + Mth.cos(t1) * r0, y0, cz + Mth.sin(t1) * r0).color(r, g, b, a).endVertex();
                vc.vertex(pose, cx + Mth.cos(t1) * r1, y1, cz + Mth.sin(t1) * r1).color(r, g, b, a).endVertex();
                vc.vertex(pose, cx + Mth.cos(t0) * r1, y1, cz + Mth.sin(t0) * r1).color(r, g, b, a).endVertex();
            }
        }
    }

    private static void emitHelixRibbons(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                         int ribbons, float radius, float height, float halfW, float rotOffset,
                                         float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        int steps = 14;
        for (int k = 0; k < ribbons; k++) {
            float baseAng = rotOffset + (k / (float) ribbons) * Mth.TWO_PI;
            for (int i = 0; i < steps; i++) {
                float f0 = i / (float) steps, f1 = (i + 1) / (float) steps;
                float a0 = baseAng + f0 * Mth.TWO_PI * 1.4F;
                float a1 = baseAng + f1 * Mth.TWO_PI * 1.4F;
                float rr0 = radius * (1.0F + f0 * 0.35F);
                float rr1 = radius * (1.0F + f1 * 0.35F);
                float x0 = cx + Mth.cos(a0) * rr0, y0 = cy + f0 * height, z0 = cz + Mth.sin(a0) * rr0;
                float x1 = cx + Mth.cos(a1) * rr1, y1 = cy + f1 * height, z1 = cz + Mth.sin(a1) * rr1;
                float tx0 = -Mth.sin(a0) * halfW, tz0 = Mth.cos(a0) * halfW;
                float tx1 = -Mth.sin(a1) * halfW, tz1 = Mth.cos(a1) * halfW;
                vc.vertex(pose, x0 - tx0, y0, z0 - tz0).color(r, g, b, a * (1.0F - f0 * 0.5F)).endVertex();
                vc.vertex(pose, x0 + tx0, y0, z0 + tz0).color(r, g, b, a * (1.0F - f0 * 0.5F)).endVertex();
                vc.vertex(pose, x1 + tx1, y1, z1 + tz1).color(r, g, b, a * (1.0F - f1 * 0.5F)).endVertex();
                vc.vertex(pose, x1 - tx1, y1, z1 - tz1).color(r, g, b, a * (1.0F - f1 * 0.5F)).endVertex();
            }
        }
    }

    private static void emitSpikes(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                   int count, float ringRadius, float height, float halfW,
                                   float r, float g, float b, float a, float rotOffset) {
        if (a <= 0.01F) return;
        for (int i = 0; i < count; i++) {
            float ang = rotOffset + (i / (float) count) * Mth.TWO_PI;
            float c = Mth.cos(ang), s = Mth.sin(ang);
            float bx = cx + c * ringRadius, bz = cz + s * ringRadius;
            float tx = -s * halfW, tz = c * halfW;
            vc.vertex(pose, bx - tx, cy, bz - tz).color(r, g, b, a).endVertex();
            vc.vertex(pose, bx + tx, cy, bz + tz).color(r, g, b, a).endVertex();
            vc.vertex(pose, bx, cy + height, bz).color(r, g, b, a * 0.08F).endVertex();
            vc.vertex(pose, bx, cy + height, bz).color(r, g, b, a * 0.08F).endVertex();
        }
    }

    private static void emitPillar(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                   float radius, float height, float r, float g, float b, float a) {
        if (a <= 0.01F || height <= 0.05F) return;
        int segs = 12;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            float x0 = cx + Mth.cos(a0) * radius, z0 = cz + Mth.sin(a0) * radius;
            float x1 = cx + Mth.cos(a1) * radius, z1 = cz + Mth.sin(a1) * radius;
            vc.vertex(pose, x0, cy, z0).color(r, g, b, a).endVertex();
            vc.vertex(pose, x1, cy, z1).color(r, g, b, a).endVertex();
            vc.vertex(pose, x1, cy + height, z1).color(r, g, b, a * 0.14F).endVertex();
            vc.vertex(pose, x0, cy + height, z0).color(r, g, b, a * 0.14F).endVertex();
        }
    }

    private static void emitJaggedPillar(Matrix4f pose, VertexConsumer vc,
                                         float x0, float y0, float z0, float x1, float y1, float z1,
                                         float halfW, long seed, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        int segs = 10;
        float px = x0, py = y0, pz = z0;
        for (int i = 1; i <= segs; i++) {
            float t = i / (float) segs;
            float jit = (i == segs) ? 0.0F : 0.72F * (1.0F - Math.abs(t - 0.5F));
            long h = seed * 37L + i * 197L;
            float jx = (((h * 1103515245L + 12345L) & 0x7FF) / 1024.0F - 1.0F) * jit;
            float jz = (((h * 214013L + 2531011L) & 0x7FF) / 1024.0F - 1.0F) * jit;
            float nx = Mth.lerp(t, x0, x1) + jx;
            float ny = Mth.lerp(t, y0, y1);
            float nz = Mth.lerp(t, z0, z1) + jz;
            vc.vertex(pose, px - halfW, py, pz).color(r, g, b, a).endVertex();
            vc.vertex(pose, px + halfW, py, pz).color(r, g, b, a).endVertex();
            vc.vertex(pose, nx + halfW, ny, nz).color(r, g, b, a).endVertex();
            vc.vertex(pose, nx - halfW, ny, nz).color(r, g, b, a).endVertex();
            px = nx;
            py = ny;
            pz = nz;
        }
    }
}
