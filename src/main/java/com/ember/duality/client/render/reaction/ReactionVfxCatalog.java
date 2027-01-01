package com.ember.duality.client.render.reaction;

import com.ember.duality.Duality;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * Coded-geometry visuals for instant elemental reactions, drawn during
 * {@link RenderLevelStageEvent.Stage#AFTER_PARTICLES} through
 * {@link ReactionRenderTypes#REACTION_DARK_CORE} (pitch-black ink/void silhouettes) and
 * {@link ReactionRenderTypes#REACTION_GLOW} (true alpha-weighted {@code SRC_ALPHA, ONE}).
 *
 * <p><b>Owner aesthetic mandate:</b> instant reactions pop crisply, stay gentle and non-blinding
 * (peak alphas {@code 0.16–0.40}), and vanish cleanly in {@link #FLASH_LIFETIME_TICKS} ticks
 * ({@code 0.40s}) — only the marquee {@code eclipse} reaction holds a slightly longer beat
 * ({@link #ECLIPSE_LIFETIME_TICKS} ticks, {@code 0.55s}). Active flashes are capped at
 * {@link #MAX_ACTIVE} so giant mob farms never lag or blind the screen.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ReactionVfxCatalog {

    /** Instant reaction flash duration: 8 ticks (0.40s) — crisp pop, fast smooth fade. */
    public static final int FLASH_LIFETIME_TICKS = 8;
    /** Marquee Light + Darkness Eclipse duration: 11 ticks (0.55s). */
    public static final int ECLIPSE_LIFETIME_TICKS = 11;
    /** Hard cap on simultaneous flashes so mob farms never stutter or wash out the viewport. */
    public static final int MAX_ACTIVE = 64;
    private static final double MAX_RENDER_DISTANCE_SQR = 48.0 * 48.0;

    private enum Style {
        /** Soft shockwave halo + tight ember flecks. */
        BURST,
        /** Inward-sweeping ring + dark-core pull for gravity/void reactions. */
        CONVERGE,
        /** Marquee pitch-black eclipse sphere + thin gold-white corona + twin crescents. */
        ECLIPSE,
        /** Snapping micro-lightning bolts + tiny diamond spark. */
        SPARK,
        /** Faceted 3D frost/crystal cage emerging and dissolving cleanly. */
        CRYSTAL,
        /** Outward radial faceted ice/slate shard burst + faint shock halo. */
        SHARD,
        /** Soft translucent billowing mist shells, never solid white. */
        STEAM,
        /** Dark ash puff with subtle drifting ember flecks. */
        ASH,
        /** Delicate seed flick + tiny petal flecks (no outer ring — honors bloom mandate). */
        POP,
        /** Sleek rising helix ribbon + faint ground halo. */
        RISING,
        /** Dual shimmering translucent aurora curtain ribbons. */
        AURORA,
        /** Soft protective dome shell + slim equatorial ward halo. */
        SHELL,
        /** Sleek tapered crescent ribbons slicing past. */
        STREAK,
        /** Faceted radial prism refraction rays in soft pastel hues. */
        PRISM
    }

    private record Flash(double x, double y, double z, long bornGameTime, int lifetime,
                         int color, Style style, String path, int seed) {}

    private static final List<Flash> ACTIVE = new java.util.concurrent.CopyOnWriteArrayList<>();

    private ReactionVfxCatalog() {}

    /** Display colour shared between geometry and any labels for each reaction id. */
    public static int colorOf(ResourceLocation reactionId) {
        String path = reactionId == null ? "" : reactionId.getPath();
        return switch (path) {
            case "collapse" -> 0xDD22EE;
            case "melt" -> 0xFF9922;
            case "purify" -> 0xFFEE77;
            case "abyssal_decay" -> 0x9933CC;
            case "steam" -> 0xD8F8FF;
            case "electro", "electro_charged" -> 0xFFE855;
            case "frozen" -> 0x77EEFF;
            case "burning" -> 0xFF5511;
            case "magma" -> 0xFF3300;
            case "firestorm" -> 0xFF6A11;
            case "overcharge" -> 0xFFD033;
            case "magnetize" -> 0xCC7733;
            case "bloom" -> 0x55FF55;
            case "shatter" -> 0xB8E4E0;
            case "cleanse" -> 0x88FFEE;
            case "aurora" -> 0xB8FFEE;
            case "sanctum" -> 0xFFEBAA;
            case "verdance" -> 0x77EE88;
            case "eclipse" -> 0xFFF3D1;
            case "void_current" -> 0x8833DD;
            case "blight" -> 0x6E8B3D;
            case "squall" -> 0x99CCFF;
            case "rime_gale" -> 0xB8E6FF;
            case "sandstorm" -> 0xD6BA8A;
            case "radiant_gale" -> 0xFFF4CC;
            case "umbral_maw" -> 0x7A2299;
            case "pollen_burst" -> 0xDDE855;
            case "storm_cell" -> 0x66CCFF;
            case "ashen_blight" -> 0x8A7A70;
            case "hoarfrost_curse" -> 0x88C4E8;
            case "overgrowth" -> 0x55BB55;
            case "mudslide" -> 0x9B7648;
            case "prism" -> 0xAAFFEE;
            case "superconductor" -> 0x99FFE5;
            case "frost_spore" -> 0xAFFFD0;
            case "galvanic_growth" -> 0xEEFF66;
            default -> 0xFFFFFF;
        };
    }

    /** Clears all queued flashes (called on logout and dimension change). */
    public static void clear() {
        ACTIVE.clear();
    }

    /** Queue one flash at the reaction's world position. Called on the render thread. */
    public static void enqueue(double x, double y, double z, ResourceLocation reactionId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || reactionId == null) return;
        String path = reactionId.getPath();
        Style style = styleOf(path);
        int lifetime = style == Style.ECLIPSE ? ECLIPSE_LIFETIME_TICKS : FLASH_LIFETIME_TICKS;
        long born = mc.level.getGameTime();
        int seed = Double.hashCode(x * 31.0 + y * 17.0 + z * 13.0) ^ (int) (born * 131L);
        if (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        ACTIVE.add(new Flash(x, y, z, born, lifetime, colorOf(reactionId), style, path, seed));
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }

        long now = mc.level.getGameTime();
        ACTIVE.removeIf(flash -> now - flash.bornGameTime() >= flash.lifetime());
        if (ACTIVE.isEmpty()) return;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        Quaternionf camRot = event.getCamera().rotation();
        float partial = event.getPartialTick();

        // Dark-core pass first so obsidian/ink cores anchor their glowing rims cleanly.
        boolean drewDark = false;
        VertexConsumer darkConsumer = null;
        for (Flash flash : ACTIVE) {
            if (!usesDarkCore(flash)) continue;
            if (camera.distanceToSqr(flash.x(), flash.y(), flash.z()) > MAX_RENDER_DISTANCE_SQR) continue;
            if (!drewDark) {
                darkConsumer = buffers.getBuffer(ReactionRenderTypes.REACTION_DARK_CORE);
                drewDark = true;
            }
            float age = (now - flash.bornGameTime()) + partial;
            renderDarkCore(pose, darkConsumer, camera, flash, age);
        }
        if (drewDark) {
            buffers.endBatch(ReactionRenderTypes.REACTION_DARK_CORE);
        }

        // Glow pass (true alpha-weighted additive).
        VertexConsumer glowConsumer = buffers.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        for (Flash flash : ACTIVE) {
            if (camera.distanceToSqr(flash.x(), flash.y(), flash.z()) > MAX_RENDER_DISTANCE_SQR) continue;
            float age = (now - flash.bornGameTime()) + partial;
            renderGlow(pose, glowConsumer, camera, camRot, flash, age);
        }
        buffers.endBatch(ReactionRenderTypes.REACTION_GLOW);
    }

    private static boolean usesDarkCore(Flash flash) {
        return flash.style() == Style.ECLIPSE
                || flash.style() == Style.ASH
                || (flash.style() == Style.CONVERGE && !"magnetize".equals(flash.path()));
    }

    private static void renderDarkCore(PoseStack pose, VertexConsumer consumer, Vec3 camera,
                                       Flash flash, float age) {
        float t = Math.min(1.0f, Math.max(0.0f, age / flash.lifetime()));
        float eased = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
        float fade = (1.0f - t) * (1.0f - t);

        pose.pushPose();
        pose.translate(flash.x() - camera.x, flash.y() - camera.y, flash.z() - camera.z);

        switch (flash.style()) {
            case ECLIPSE -> {
                // Crisp ink-black eclipse sphere that contracts neatly and vanishes.
                float r = t < 0.25f ? (0.16f + 0.22f * (t / 0.25f)) : (0.38f - 0.20f * ((t - 0.25f) / 0.75f));
                ReactionShapes.sphereShellSingle(pose.last(), consumer, 0.0, r, 6, 10,
                        0.02f, 0.01f, 0.04f, 0.86f * fade);
            }
            case ASH -> {
                float r = 0.10f + 0.28f * eased;
                ReactionShapes.sphereShellSingle(pose.last(), consumer, 0.10 + 0.22 * eased, r, 5, 8,
                        0.07f, 0.06f, 0.06f, 0.34f * fade);
            }
            case CONVERGE -> {
                float r = Math.max(0.05f, 0.24f - 0.14f * eased);
                ReactionShapes.sphereShellSingle(pose.last(), consumer, 0.0, r, 5, 8,
                        0.03f, 0.01f, 0.06f, 0.58f * fade);
            }
            default -> {}
        }

        pose.popPose();
    }

    private static void renderGlow(PoseStack pose, VertexConsumer consumer, Vec3 camera,
                                   Quaternionf camRot, Flash flash, float age) {
        float t = Math.min(1.0f, Math.max(0.0f, age / flash.lifetime()));
        int color = flash.color();
        float red = ((color >> 16) & 0xFF) / 255.0f;
        float green = ((color >> 8) & 0xFF) / 255.0f;
        float blue = (color & 0xFF) / 255.0f;

        float eased = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
        float fade = (1.0f - t) * (1.0f - t);
        // Gentle restrained peak alpha (0.16..0.38) — never whites out the viewport.
        float alpha = fade * 0.34f;

        pose.pushPose();
        pose.translate(flash.x() - camera.x, flash.y() - camera.y, flash.z() - camera.z);

        switch (flash.style()) {
            case ECLIPSE -> {
                // Thin gold-white corona around the obsidian eclipse sphere + twin counter-rotating crescents.
                float r = 0.28f + 0.34f * eased;
                ReactionShapes.softHaloRing(pose.last(), consumer, 0.0, r * 0.80, r + 0.16, 24,
                        1.0f, 0.92f, 0.68f, fade * 0.44f);
                ReactionShapes.curvedRibbon(pose.last(), consumer, 0.0, r + 0.04, 0.10,
                        age * 0.55, Math.PI * 0.85, 0.42, 12, 0.95f, 0.86f, 0.55f, fade * 0.40f);
                ReactionShapes.curvedRibbon(pose.last(), consumer, 0.0, r + 0.06, 0.09,
                        -age * 0.65 + Math.PI, Math.PI * 0.85, -0.42, 12, 0.55f, 0.25f, 0.92f, fade * 0.36f);
            }
            case CONVERGE -> {
                // Pull-in verbs sweep INWARD onto the contact point.
                float radius = 0.72f - 0.58f * eased;
                ReactionShapes.softHaloRing(pose.last(), consumer, 0.0, Math.max(0.02, radius - 0.08),
                        radius + 0.14, 22, red, green, blue, alpha);
                ReactionShapes.curvedRibbon(pose.last(), consumer, 0.0, Math.max(0.10, radius), 0.07,
                        age * 0.8, Math.PI * 0.75, 0.30, 10, red, green, blue, alpha * 0.85f);
            }
            case SPARK -> {
                // Crisp snapping micro-lightning bolts + tiny diamond core, never a ring.
                int boltCount = "overcharge".equals(flash.path()) ? 4 : 3;
                double reach = 0.28 + 0.30 * eased;
                int tickSeed = flash.seed() + (int) age * 17;
                for (int i = 0; i < boltCount; i++) {
                    double a = (Math.PI * 2 * i / boltCount) + flash.seed() * 0.1;
                    double el = ((i % 2 == 0) ? 0.28 : -0.22);
                    ReactionShapes.lightningBolt(pose.last(), consumer,
                            0.0, 0.0, 0.0,
                            Math.cos(a) * reach, el * reach, Math.sin(a) * reach,
                            0.045, 4, 0.09, tickSeed + i * 31,
                            red, green, blue, fade * 0.38f);
                }
                ReactionShapes.bipyramid(pose.last(), consumer, 0.0, 0.0, 0.0,
                        0.06, 0.09, 4, age * 0.5, 1.0f, 1.0f, 0.85f, fade * 0.34f);
            }
            case CRYSTAL -> {
                // Faceted frost/crystal cage emerging crisply and dissolving cleanly.
                double dist = 0.10 + 0.18 * eased;
                float size = 0.11f * (1.0f - 0.3f * t);
                for (int i = 0; i < 4; i++) {
                    double a = Math.PI * 0.5 * i + 0.4;
                    ReactionShapes.crystalSpike(pose.last(), consumer,
                            Math.cos(a) * dist, -0.08, Math.sin(a) * dist,
                            Math.cos(a) * 0.35, 0.92, Math.sin(a) * 0.35,
                            0.26 + 0.10 * eased, size * 0.55, 4,
                            red, green, blue, fade * 0.32f);
                }
                ReactionShapes.softHaloRing(pose.last(), consumer, -0.05, 0.06, 0.34 + 0.12 * eased, 18,
                        red, green, blue, fade * 0.18f);
            }
            case SHARD -> {
                // Outward shattering crystal shards + faint brief shock ring.
                ReactionShapes.shardBurst(pose.last(), consumer, 0.0,
                        0.08 + 0.38 * eased, 0.16, 0.032, 8, flash.seed(),
                        red, green, blue, fade * 0.36f);
                ReactionShapes.softHaloRing(pose.last(), consumer, 0.0,
                        0.06 + 0.32 * eased, 0.24 + 0.40 * eased, 20,
                        red, green, blue, fade * 0.22f);
            }
            case STEAM -> {
                // Soft silky translucent mist puffs rising slightly — low alpha, never solid white.
                float puffAlpha = fade * 0.16f;
                ReactionShapes.sphereShellSingle(pose.last(), consumer, 0.06 + 0.26 * eased,
                        0.12 + 0.28 * eased, 6, 10, red, green, blue, puffAlpha);
                ReactionShapes.sphereShellSingle(pose.last(), consumer, 0.18 + 0.32 * eased,
                        0.09 + 0.18 * eased, 5, 8, red, green, blue, puffAlpha * 0.78f);
                ReactionShapes.softHaloRing(pose.last(), consumer, 0.0,
                        0.04 + 0.20 * eased, 0.26 + 0.34 * eased, 18,
                        red, green, blue, fade * 0.14f);
            }
            case ASH -> {
                // Subtle warm cinder flecks swirling around the dark ash puff.
                ReactionShapes.shardBurst(pose.last(), consumer, 0.10 + 0.18 * eased,
                        0.08 + 0.26 * eased, 0.07, 0.018, 5, flash.seed(),
                        0.95f, 0.45f, 0.16f, fade * 0.26f);
            }
            case POP -> {
                // Bloom / pollen: delicate tiny petal flecks, NO outer ring (owner's mandate).
                for (int i = 0; i < 4; i++) {
                    double a = Math.PI * 0.5 * i + flash.seed() * 0.2 + age * 0.25;
                    double r = 0.06 + 0.18 * eased;
                    double y = 0.05 + 0.14 * eased + (i % 2) * 0.04;
                    ReactionShapes.bipyramid(pose.last(), consumer,
                            Math.cos(a) * r, y, Math.sin(a) * r,
                            0.032, 0.042, 4, a, red, green, blue, fade * 0.30f);
                }
            }
            case RISING -> {
                // Delicate climbing helix ribbon + subtle ground halo.
                ReactionShapes.helixRibbon(pose.last(), consumer, -0.05, 0.22 + 0.55 * eased,
                        0.16, 0.24, 1.35, 0.065, age * 0.35, 16,
                        red, green, blue, fade * 0.30f);
                ReactionShapes.softHaloRing(pose.last(), consumer, 0.0,
                        0.04 + 0.20 * eased, 0.18 + 0.30 * eased, 18,
                        red, green, blue, fade * 0.22f);
                if ("galvanic_growth".equals(flash.path())) {
                    ReactionShapes.lightningBolt(pose.last(), consumer,
                            0.0, 0.0, 0.0, 0.18, 0.46 * eased, 0.05,
                            0.03, 3, 0.06, flash.seed() + (int) age * 11,
                            0.95f, 1.0f, 0.45f, fade * 0.32f);
                }
            }
            case AURORA -> {
                // Shimmering translucent dual curtain ribbons drifting gracefully upward.
                ReactionShapes.helixRibbon(pose.last(), consumer, -0.02, 0.42 + 0.46 * eased,
                        0.26, 0.32, 0.9, 0.16, age * 0.22, 16,
                        0.45f, 0.98f, 0.88f, fade * 0.20f);
                ReactionShapes.helixRibbon(pose.last(), consumer, 0.04, 0.46 + 0.42 * eased,
                        0.20, 0.26, 0.9, 0.14, age * 0.22 + Math.PI, 16,
                        0.72f, 0.62f, 1.0f, fade * 0.18f);
            }
            case SHELL -> {
                // Soft warding/cleansing dome + thin equatorial ring.
                float r = 0.12f + 0.34f * eased;
                ReactionShapes.sphereShellSingle(pose.last(), consumer, 0.0, r, 6, 10,
                        red, green, blue, fade * 0.18f);
                ReactionShapes.softHaloRing(pose.last(), consumer, 0.0,
                        r * 0.82, r + 0.12, 22, red, green, blue, fade * 0.28f);
            }
            case STREAK -> {
                // Sleek tapered crescent ribbons slicing past.
                float r = 0.20f + 0.36f * eased;
                ReactionShapes.curvedRibbon(pose.last(), consumer, 0.0, r, 0.10,
                        age * 0.5, Math.PI * 0.82, 0.52, 12, red, green, blue, fade * 0.32f);
                ReactionShapes.curvedRibbon(pose.last(), consumer, 0.05, r * 0.84, 0.075,
                        age * 0.5 + Math.PI, Math.PI * 0.72, -0.38, 10, red, green, blue, fade * 0.24f);
            }
            case PRISM -> {
                // Five thin soft refraction rays fanning cleanly in pastel prism tints.
                float[][] hues = {
                        {0.62f, 1.00f, 0.95f},
                        {1.00f, 0.86f, 0.62f},
                        {0.92f, 0.68f, 1.00f},
                        {0.68f, 0.95f, 0.76f},
                        {1.00f, 0.74f, 0.84f}
                };
                for (int i = 0; i < 5; i++) {
                    double a = Math.PI * 2 * i / 5.0 + age * 0.12;
                    ReactionShapes.crystalSpike(pose.last(), consumer,
                            0.0, 0.0, 0.0,
                            Math.cos(a), 0.18 * (i % 2 == 0 ? 1 : -1), Math.sin(a),
                            0.24 + 0.32 * eased, 0.028, 3,
                            hues[i][0], hues[i][1], hues[i][2], fade * 0.24f);
                }
            }
            case BURST -> {
                // Crisp tight thermal shock halo + subtle flying ember shards.
                float r = 0.08f + 0.50f * eased;
                ReactionShapes.softHaloRing(pose.last(), consumer, 0.0,
                        Math.max(0.02, r - 0.08), r + 0.16, 22, red, green, blue, alpha);
                ReactionShapes.shardBurst(pose.last(), consumer, 0.02,
                        0.06 + 0.28 * eased, 0.10, 0.022, 5, flash.seed(),
                        Math.min(1.0f, red + 0.2f), Math.min(1.0f, green + 0.15f), blue, fade * 0.28f);
            }
        }

        // Brief soft whitened core flick (gone by 38% of lifetime — crisp pop, zero linger).
        if (t < 0.38f) {
            float flashT = t / 0.38f;
            float size = (flash.style() == Style.POP ? 0.22f : 0.18f) * (1.0f - 0.55f * flashT);
            float flashAlpha = (1.0f - flashT) * (flash.style() == Style.ECLIPSE ? 0.24f : 0.26f);
            ReactionShapes.billboard(pose.last(), consumer, camRot, 0.0, size,
                    (red + 2.0f) / 3.0f, (green + 2.0f) / 3.0f, (blue + 2.0f) / 3.0f, flashAlpha);
        }

        pose.popPose();
    }

    private static Style styleOf(String path) {
        return switch (path) {
            case "eclipse" -> Style.ECLIPSE;
            case "collapse", "abyssal_decay", "void_current", "umbral_maw", "magnetize" -> Style.CONVERGE;
            case "electro", "electro_charged", "overcharge", "storm_cell", "superconductor" -> Style.SPARK;
            case "frozen", "hoarfrost_curse", "frost_spore" -> Style.CRYSTAL;
            case "shatter" -> Style.SHARD;
            case "steam" -> Style.STEAM;
            case "ashen_blight" -> Style.ASH;
            case "bloom", "pollen_burst" -> Style.POP;
            case "verdance", "overgrowth", "galvanic_growth" -> Style.RISING;
            case "aurora" -> Style.AURORA;
            case "purify", "cleanse", "sanctum" -> Style.SHELL;
            case "squall", "rime_gale", "radiant_gale", "sandstorm", "mudslide" -> Style.STREAK;
            case "prism" -> Style.PRISM;
            default -> Style.BURST;
        };
    }
}
