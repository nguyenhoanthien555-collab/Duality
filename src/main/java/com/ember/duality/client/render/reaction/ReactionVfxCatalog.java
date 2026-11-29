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

import java.util.ArrayList;
import java.util.List;

/**
 * The coded visual for every instant reaction, drawn as additive geometry through
 * {@link ReactionRenderTypes#REACTION_GLOW} during
 * {@link RenderLevelStageEvent.Stage#AFTER_PARTICLES}.
 *
 * <p><b>Why this replaced the particle bursts.</b> The old 36-arm particle switch in
 * {@code ClientElementCache} was invisible on any client whose particle setting is Minimal,
 * because {@code LevelRenderer#addParticleInternal} refuses to create a non-forced particle at
 * that setting - the burst code ran and nothing rendered. The owner's verdict on that phase was
 * "custom visual luôn" - a visual made in code - and this catalog is exactly that: no particle
 * types, no particle budget, nothing the settings screen can switch off.
 *
 * <p><b>The 2026-09-15 motif split.</b> Until this pass every one of the 36 reactions drew the
 * same composition - one ring plus one billboard, three radius curves between them - which the
 * owner called out as copy-paste ("không dùng mô típ giống nhau"). The vocabulary is now seven
 * distinct motifs ({@link Style}), assigned by what each reaction's <em>verb</em> does: pull-ins
 * collapse onto the point, electric verbs snap as short arcs, growth climbs a slim column,
 * warding verbs bubble a shell, shear verbs cross sharp streaks, the particle reactions pop a
 * flick of light, and only the true blasts carry the shockwave ring. The whole catalog also came
 * down in size and life: every dimension roughly a third to a half of the old ones, the flash
 * gone in 12 ticks instead of 16, per the same order ("cho mọi cường độ của các phản ứng nhỏ
 * lại").
 *
 * <p>{@code ClientElementCache.onReactionVisual} is the only enqueue site: it hands over the
 * reaction's world position and keeps the sound for itself, so sound and geometry both fire from
 * the one packet. Entries age out against the client level's game time and are pruned lazily
 * during render - there is no tick handler and no allocation outside the enqueue.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ReactionVfxCatalog {

    /** Total life of one flash, ~0.6 seconds at 20 tps - a flicker, not a linger. */
    public static final int FLASH_LIFETIME_TICKS = 12;

    /**
     * The motif a reaction draws - the shape vocabulary of the whole catalog. Each is a different
     * silhouette; no two share a composition, so simultaneous reactions of different verbs read
     * apart at a glance.
     */
    private enum Style {
        /** A small expanding shockwave ring: the classic blast. */
        BURST,
        /** Sweeps inward onto the contact point: the pull-in reactions. */
        CONVERGE,
        /** Three short arcs snapping around the point, no ring: the electric verbs. */
        SPARK,
        /** A flick of light only, no geometry stage: the small-particle reactions. */
        POP,
        /** A slim short glow column with a small ring: the growth reactions. */
        RISING,
        /** An expanding bubble shell: the warding and encasing verbs. */
        SHELL,
        /** Two crossed sharp quads, drifting apart: the shear verbs. */
        STREAK
    }

    private record Flash(double x, double y, double z, long bornGameTime, int color, Style style) {}

    private static final List<Flash> ACTIVE = new ArrayList<>();

    private ReactionVfxCatalog() {}

    /**
     * The display colour for a reaction id - the map the floating text and the geometry share, so
     * the title a player reads and the flash they see can never disagree. Moved here from
     * {@code ClientElementCache} when the catalog took over the visuals.
     */
    public static int colorOf(ResourceLocation reactionId) {
        String path = reactionId == null ? "" : reactionId.getPath();
        return switch (path) {
            case "collapse" -> 0xFF00FF; // Deep Magenta
            case "melt" -> 0xFF9900; // Bright Orange
            case "purify" -> 0xFFFF55; // Gold
            case "abyssal_decay" -> 0xAA00AA; // Dark Purple
            case "steam" -> 0xE0FFFF; // Cyan-White
            case "electro", "electro_charged" -> 0xFFFF33; // Yellow
            case "frozen" -> 0x66FFFF; // Ice Blue
            case "burning" -> 0xFF4500; // Orange-Red
            case "magma" -> 0xFF3300; // Magma Red
            case "firestorm" -> 0xFF6600; // Fire Orange
            case "overcharge" -> 0xFFCC00; // Electric Yellow
            case "magnetize" -> 0xAA5500; // Copper Brown
            case "bloom" -> 0x55FF55; // Green
            case "shatter" -> 0xAACCAA; // Frost Slate
            case "cleanse" -> 0x88FFEE; // Radiant Aqua
            case "aurora" -> 0xCCFFFF; // Pale Sky
            case "sanctum" -> 0xFFF0AA; // Warded Gold
            case "verdance" -> 0x88FF88; // Living Green
            case "eclipse" -> 0xEEEEEE; // Polarity White
            case "void_current" -> 0x6600AA; // Void Violet
            case "blight" -> 0x556B2F; // Rot Olive
            case "squall" -> 0x99CCFF; // Gale Blue
            case "rime_gale" -> 0xB0E0FF; // Rime Pale
            case "sandstorm" -> 0xD2B48C; // Grit Tan
            case "radiant_gale" -> 0xFFFFE0; // Radiant Cream
            case "umbral_maw" -> 0x330033; // Maw Ink
            case "pollen_burst" -> 0xDDEE55; // Pollen Chartreuse
            case "storm_cell" -> 0x66CCFF; // Storm Sky
            case "ashen_blight" -> 0x555555; // Ash Gray
            case "hoarfrost_curse" -> 0x88BBDD; // Hoarfrost Blue
            case "overgrowth" -> 0x55AA44; // Root Green
            case "mudslide" -> 0x8B6C42; // Mud Brown
            case "prism" -> 0xAAFFEE; // Prism Sheen
            case "superconductor" -> 0x99FFE5; // Superconduct Pale
            case "frost_spore" -> 0xAFFFD0; // Frost Spore Mint
            case "galvanic_growth" -> 0xEEFF66; // Galvanic Chartreuse
            default -> 0xFFFFFF;
        };
    }

    /** Queue one flash at the reaction's world position. Called on the render thread by the cache. */
    public static void enqueue(double x, double y, double z, ResourceLocation reactionId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || reactionId == null) return;
        ACTIVE.add(new Flash(x, y, z, mc.level.getGameTime(),
                colorOf(reactionId), styleOf(reactionId.getPath())));
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        long now = mc.level.getGameTime();
        ACTIVE.removeIf(flash -> now - flash.bornGameTime() >= FLASH_LIFETIME_TICKS);
        if (ACTIVE.isEmpty()) return;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();

        for (Flash flash : ACTIVE) {
            float age = (now - flash.bornGameTime()) + event.getPartialTick();
            renderFlash(pose, consumer, camera, flash, age);
        }

        buffers.endBatch(ReactionRenderTypes.REACTION_GLOW);
    }

    /**
     * The motif's geometry, then the core flash for its opening. Positioning is camera-relative
     * because the level render stage hands over a pose already carrying the camera rotation but
     * not the camera translation.
     */
    private static void renderFlash(PoseStack pose, VertexConsumer consumer, Vec3 camera,
                                    Flash flash, float age) {
        float t = Math.min(1.0f, age / FLASH_LIFETIME_TICKS);
        int color = flash.color();
        float red = ((color >> 16) & 0xFF) / 255.0f;
        float green = ((color >> 8) & 0xFF) / 255.0f;
        float blue = (color & 0xFF) / 255.0f;

        pose.pushPose();
        pose.translate(flash.x() - camera.x, flash.y() - camera.y, flash.z() - camera.z);

        // The motif. Ease-out cubic so it leaves fast and settles slow. 2026-09-15 global
        // tone-down: every motif sweeps under half the ground the old rings did and glows at
        // three-fifths the strength - readable in a crowd of simultaneous reactions instead of
        // drowning the screen.
        float eased = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
        float alpha = (1.0f - t) * 0.33f;
        switch (flash.style()) {
            case CONVERGE -> {
                // Sweeps INWARD: the crowd is dragged onto the contact point.
                float radius = 0.78f - 0.66f * eased;
                ReactionShapes.ring(pose.last(), consumer, 0.0, radius, radius + 0.10, 24,
                        red, green, blue, alpha);
            }
            case SPARK -> {
                // Three short arcs snapping around the point, spinning as they die - an electric
                // crackle, never a ring.
                for (int i = 0; i < 3; i++) {
                    double start = age * 0.9 + Math.PI * 2 * i / 3.0;
                    ReactionShapes.arc(pose.last(), consumer, 0.0, 0.30, 0.05, start, Math.PI * 0.5, 6,
                            red, green, blue, alpha);
                }
            }
            case POP -> {
                // Nothing but the core flick: the reaction's own particles carry the moment.
            }
            case RISING -> {
                float radius = 0.05f + 0.30f * eased;
                ReactionShapes.ring(pose.last(), consumer, 0.0, radius, radius + 0.08, 24,
                        red, green, blue, alpha);
                // The glow column the growth climbs: slim, short, faint.
                ReactionShapes.cylinderWall(pose.last(), consumer, -0.10, 0.15 + 0.45f * eased, 0.14, 12,
                        red, green, blue, alpha * 0.35f);
            }
            case SHELL -> {
                // A bubble swelling around the target - warding, cleansing, encasing.
                ReactionShapes.sphereShell(pose.last(), consumer, 0.0, 0.06 + 0.34f * eased, 6, 10,
                        red, green, blue, alpha * 0.7f);
            }
            case STREAK -> {
                // Two crossed sharp quads shearing apart - blades, not rings.
                float reach = 0.18f + 0.38f * eased;
                float drift = 0.15f * eased;
                float streakAlpha = alpha * 0.8f;
                ReactionShapes.quad(pose.last(), consumer,
                        -0.025, -0.10, 0.0,   0.025, -0.10, 0.0,
                        0.025 + drift, reach, 0.0,   -0.025 + drift, reach, 0.0,
                        red, green, blue, streakAlpha);
                ReactionShapes.quad(pose.last(), consumer,
                        0.0, -0.10, -0.025,   0.0, -0.10, 0.025,
                        0.0, reach, 0.025 + drift,   0.0, reach, -0.025 + drift,
                        red, green, blue, streakAlpha);
            }
            default -> {
                float radius = 0.06f + 0.62f * eased;
                ReactionShapes.ring(pose.last(), consumer, 0.0, radius, radius + 0.10, 24,
                        red, green, blue, alpha);
            }
        }

        // The core flash - whitened, small for a few ticks, gone by a third of the life. POP leans
        // on this flick alone, so its core runs a little larger.
        if (t < 0.35f) {
            float flashT = t / 0.35f;
            float size = (flash.style() == Style.POP ? 0.34f : 0.26f) - 0.16f * flashT;
            float flashAlpha = (1.0f - flashT) * 0.30f;
            ReactionShapes.billboard(pose.last(), consumer, 0.0, size,
                    (red + 2.0f) / 3.0f, (green + 2.0f) / 3.0f, (blue + 2.0f) / 3.0f, flashAlpha);
        }

        pose.popPose();
    }

    /**
     * Which motif each reaction draws - the assignment follows the reaction's verb, not its
     * element pair, the same rule the sound families follow.
     */
    private static Style styleOf(String path) {
        return switch (path) {
            // The pull-ins: their visual says what their verb does - collapse onto the point.
            case "collapse", "eclipse", "abyssal_decay", "void_current", "umbral_maw", "magnetize" -> Style.CONVERGE;
            // The electric verbs: a snap of arcs, never a ring.
            case "electro", "electro_charged", "overcharge", "storm_cell", "superconductor" -> Style.SPARK;
            // The small-particle reactions: a flick of light; their own particles do the talking.
            case "bloom", "steam", "pollen_burst", "ashen_blight", "frost_spore" -> Style.POP;
            // The growth verbs: light that climbs.
            case "aurora", "verdance", "overgrowth", "galvanic_growth" -> Style.RISING;
            // The warding and encasing verbs: a bubble, not a wave.
            case "purify", "frozen", "cleanse", "sanctum", "hoarfrost_curse" -> Style.SHELL;
            // The shear verbs: crossed streaks, sharp rather than round.
            case "shatter", "squall", "rime_gale", "radiant_gale", "prism" -> Style.STREAK;
            // Everything else is a true blast: the classic small shockwave.
            default -> Style.BURST;
        };
    }
}
