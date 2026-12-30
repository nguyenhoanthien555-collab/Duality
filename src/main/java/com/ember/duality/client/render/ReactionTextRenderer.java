package com.ember.duality.client.render;

import com.ember.duality.Duality;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Client-only 3D world-space billboard floating combat text renderer.
 * Displays brief, subtle notices above target entities and clears cleanly on logout/dimension change.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ReactionTextRenderer {

    private static final List<FloatingTextEntry> ENTRIES = new CopyOnWriteArrayList<>();

    private ReactionTextRenderer() {}

    public static class FloatingTextEntry {
        public final int entityId;
        public final Component text;
        public final int color;
        public double x, y, z;
        public int ticksRemaining;

        public FloatingTextEntry(int entityId, Component text, int color, Vec3 pos) {
            this.entityId = entityId;
            this.text = text;
            this.color = color;
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
            this.ticksRemaining = 25;
        }
    }

    /** Clears all floating text entries (called on logout and dimension change). */
    public static void clear() {
        ENTRIES.clear();
    }

    public static void addReactionText(int entityId, ResourceLocation reactionId, int color) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity target = mc.level.getEntity(entityId);
        double x = target != null ? target.getX() : 0.0;
        double y = target != null ? target.getY() : 0.0;
        double z = target != null ? target.getZ() : 0.0;
        addReactionText(entityId, x, y, z, reactionId, color);
    }

    public static void addReactionText(int entityId, double x, double y, double z,
                                       ResourceLocation reactionId, int color) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Entity target = mc.level.getEntity(entityId);
        double height = target != null ? target.getBbHeight() : 1.8;
        Vec3 pos = (target != null && target.isAlive())
                ? target.position().add(0, target.getBbHeight() + 0.45, 0)
                : new Vec3(x, y + height + 0.45, z);

        String path = reactionId != null ? reactionId.getPath() : "unknown";
        Component text = Component.translatableWithFallback(
                "reaction.duality." + path, path.replace('_', ' ').toUpperCase(java.util.Locale.ROOT));

        spawn(entityId, pos, text, color);
    }

    public static void addFloatingText(int entityId, double x, double y, double z,
                                       Component text, int color) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || text == null) return;

        Entity target = mc.level.getEntity(entityId);
        double height = target != null ? target.getBbHeight() : 1.8;
        Vec3 pos = (target != null && target.isAlive())
                ? target.position().add(0, target.getBbHeight() + 0.45, 0)
                : new Vec3(x, y + height + 0.45, z);

        spawn(entityId, pos, text, color);
    }

    private static void spawn(int entityId, Vec3 pos, Component text, int color) {
        long activeCount = ENTRIES.stream().filter(e -> e.entityId == entityId).count();
        if (activeCount >= 3) {
            ENTRIES.stream().filter(e -> e.entityId == entityId).findFirst().ifPresent(ENTRIES::remove);
        }
        ENTRIES.add(new FloatingTextEntry(entityId, text, color, pos));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (ENTRIES.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;

        for (FloatingTextEntry entry : ENTRIES) {
            entry.y += 0.012;
            entry.ticksRemaining--;
        }
        ENTRIES.removeIf(e -> e.ticksRemaining <= 0);
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (ENTRIES.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        PoseStack poseStack = event.getPoseStack();
        Font font = mc.font;
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        for (FloatingTextEntry entry : ENTRIES) {
            double dx = entry.x - camPos.x;
            double dy = entry.y - camPos.y;
            double dz = entry.z - camPos.z;
            if (dx * dx + dy * dy + dz * dz > 28.0 * 28.0) continue;
            float alpha = entry.ticksRemaining <= 10 ? (entry.ticksRemaining / 10.0f) : 1.0f;
            int alphaInt = Math.max(8, (int) (alpha * 255)) << 24;
            int renderColor = alphaInt | (entry.color & 0x00FFFFFF);

            poseStack.pushPose();
            poseStack.translate(dx, dy, dz);
            poseStack.mulPose(camera.rotation());
            poseStack.scale(-0.022f, -0.022f, 0.022f);

            float halfWidth = -font.width(entry.text) / 2.0f;
            font.drawInBatch(entry.text, halfWidth, 0, renderColor, false,
                    poseStack.last().pose(), bufferSource, Font.DisplayMode.SEE_THROUGH, 0x40000000, 15728880);

            poseStack.popPose();
        }
        // Flush only the active font sheet instead of blowing away unrelated buffers.
        bufferSource.endLastBatch();
    }
}
