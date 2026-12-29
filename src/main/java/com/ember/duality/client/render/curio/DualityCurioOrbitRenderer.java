package com.ember.duality.client.render.curio;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.curios.CuriosSetup;
import com.ember.duality.element.ElementDefinition;
import com.ember.duality.element.ElementRegistry;
import com.ember.duality.element.skill.client.ClientSkillData;
import com.ember.duality.element.skill.controller.S2CPlayerSkillStatePacket;
import com.ember.duality.item.ElementCharmItem;
import com.ember.duality.state.DualityState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Subtle client-only 3D orbiting relic and Element Charm sigils rendered around players'
 * shoulders and upper back during {@link RenderPlayerEvent.Post}.
 *
 * <p>Uses {@link ReactionRenderTypes#REACTION_DARK_CORE} and low-alpha
 * {@link ReactionRenderTypes#REACTION_GLOW} ({@code SRC_ALPHA, ONE}) — zero blinding glare,
 * zero {@code ArmPose.create} modifications, zero per-frame heap churn, and bounded caches
 * cleared on logout, player clone, and entity leave.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class DualityCurioOrbitRenderer {

    private static final double MAX_RENDER_DIST_SQR = 28.0 * 28.0;
    private static final int MAX_CACHED_PLAYERS = 32;
    private static final int REFRESH_INTERVAL_TICKS = 10;

    private static final ResourceLocation DARKNESS_ID =
            ResourceLocation.fromNamespaceAndPath(Duality.MOD_ID, "darkness");

    private static final Map<UUID, CachedCharms> REMOTE_CHARM_CACHE =
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<UUID, CachedCharms> eldest) {
                    return size() > MAX_CACHED_PLAYERS;
                }
            };

    private DualityCurioOrbitRenderer() {}

    /** Clears cached remote charm state (safe to call from central logout/reset hooks). */
    public static void clear() {
        REMOTE_CHARM_CACHE.clear();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onClientClone(ClientPlayerNetworkEvent.Clone event) {
        clear();
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof Player player) {
            REMOTE_CHARM_CACHE.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = event.getEntity();
        if (mc.level == null || player == null || player.isSpectator() || player.isInvisible()) {
            return;
        }
        if (mc.player != null && player.distanceToSqr(mc.player) > MAX_RENDER_DIST_SQR) {
            return;
        }

        // Check equipped relic via capability (zero allocation)
        boolean hasRelic = false;
        DualityState dualityState = DualityState.HOLY;
        var capOpt = player.getCapability(DualityCapability.PLAYER_DUALITY_DATA);
        if (capOpt.isPresent()) {
            var data = capOpt.resolve().orElse(null);
            if (data != null && data.hasRelicEquipped()) {
                hasRelic = true;
                if (data.getActiveState() != null) {
                    dualityState = data.getActiveState();
                }
            }
        }

        // Check equipped Element Charms ([G] slot 0, [H] slot 1)
        ResourceLocation charm0 = resolveCharmElement(mc, player, 0);
        ResourceLocation charm1 = resolveCharmElement(mc, player, 1);

        if (!hasRelic && charm0 == null && charm1 == null) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        float time = player.tickCount + event.getPartialTick();
        boolean crouching = player.isCrouching();
        double shoulderY = crouching ? 1.18 : 1.44;
        float bodyYawRad = (float) Math.toRadians(-Mth.lerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot));

        poseStack.pushPose();
        // Follow player body yaw gently so halo rests cleanly behind the shoulders
        poseStack.mulPose(com.mojang.math.Axis.YP.rotation(bodyYawRad));

        if (hasRelic) {
            renderRelicHalo(poseStack, buffer, shoulderY, time, dualityState == DualityState.UNHOLY);
        }

        if (charm0 != null) {
            renderCharmSigil(poseStack, buffer, shoulderY - 0.14, -0.52, time, 0.0, charm0);
        }
        if (charm1 != null) {
            renderCharmSigil(poseStack, buffer, shoulderY - 0.14, 0.52, time, Math.PI, charm1);
        }

        poseStack.popPose();
    }

    private static void renderRelicHalo(PoseStack poseStack, MultiBufferSource buffer,
                                        double baseY, float time, boolean unholy) {
        double bob = 0.03 * Mth.sin(time * 0.07f);
        double spin = time * 0.035;
        double backZ = -0.34;
        double haloR = 0.42;

        poseStack.pushPose();
        poseStack.translate(0.0, baseY + bob, backZ);
        // Tilt halo slightly upright behind the player's shoulders so it reads cleanly from behind & side
        poseStack.mulPose(com.mojang.math.Axis.XP.rotation((float) Math.toRadians(72.0)));
        PoseStack.Pose pose = poseStack.last();

        float pulse = 0.5f + 0.5f * Mth.sin(time * 0.09f);
        float lightAlpha = (unholy ? 0.16f : 0.28f) + 0.06f * pulse;
        float darkAlpha = (unholy ? 0.28f : 0.16f) + 0.06f * pulse;

        // Pass 1: subtle obsidian core crescent on the dark axis
        VertexConsumer dark = buffer.getBuffer(ReactionRenderTypes.REACTION_DARK_CORE);
        ReactionShapes.curvedRibbon(pose, dark, 0.0, haloR - 0.02, 0.065,
                spin + Math.PI, Math.PI * 0.82, 0.0, 12,
                0.08f, 0.03f, 0.14f, 0.52f);

        // Pass 2: dual orbiting solar gold & arcane violet crescents + polar diamond nodes
        VertexConsumer glow = buffer.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        ReactionShapes.curvedRibbon(pose, glow, 0.0, haloR, 0.055,
                spin, Math.PI * 0.78, 0.0, 14,
                1.00f, 0.84f, 0.36f, lightAlpha);
        ReactionShapes.curvedRibbon(pose, glow, 0.0, haloR, 0.055,
                spin + Math.PI, Math.PI * 0.78, 0.0, 14,
                0.68f, 0.30f, 1.00f, darkAlpha);

        // Twin tiny diamond sigils marking the duality poles
        double lx = Math.cos(spin) * haloR;
        double lz = Math.sin(spin) * haloR;
        ReactionShapes.bipyramid(pose, glow, lx, 0.0, lz, 0.042, 0.068, 4, time * 0.1,
                1.00f, 0.90f, 0.52f, lightAlpha + 0.08f);
        ReactionShapes.bipyramid(pose, glow, -lx, 0.0, -lz, 0.042, 0.068, 4, -time * 0.1,
                0.76f, 0.40f, 1.00f, darkAlpha + 0.08f);

        poseStack.popPose();
    }

    private static void renderCharmSigil(PoseStack poseStack, MultiBufferSource buffer,
                                         double baseY, double sideX, float time,
                                         double phaseOffset, ResourceLocation elementId) {
        int rgb = resolveElementColor(elementId);
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        boolean isDark = DARKNESS_ID.equals(elementId);

        double orbitT = time * 0.055 + phaseOffset;
        double ox = sideX + Math.cos(orbitT) * 0.08;
        double oy = baseY + Math.sin(time * 0.09f + phaseOffset) * 0.055;
        double oz = -0.14 + Math.sin(orbitT) * 0.11;

        PoseStack.Pose pose = poseStack.last();

        if (isDark) {
            VertexConsumer dark = buffer.getBuffer(ReactionRenderTypes.REACTION_DARK_CORE);
            ReactionShapes.bipyramid(pose, dark, ox, oy, oz, 0.052, 0.088, 4, time * 0.08,
                    0.06f, 0.02f, 0.10f, 0.72f);
        }

        VertexConsumer glow = buffer.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        float alpha = 0.24f + 0.07f * Mth.sin(time * 0.12f + (float) phaseOffset);
        ReactionShapes.bipyramid(pose, glow, ox, oy, oz, 0.058, 0.096, 4, time * 0.09 + phaseOffset,
                r, g, b, alpha);

        // Delicate micro-ring cradling the orbiting charm crystal
        poseStack.pushPose();
        poseStack.translate(ox, oy, oz);
        poseStack.mulPose(com.mojang.math.Axis.XP.rotation((float) Math.sin(orbitT * 0.5) * 0.35f));
        ReactionShapes.curvedRibbon(poseStack.last(), glow, 0.0, 0.125, 0.022,
                time * 0.11 + phaseOffset, Math.PI * 1.15, 0.28, 10,
                r, g, b, alpha * 0.75f);
        poseStack.popPose();
    }

    private static ResourceLocation resolveCharmElement(Minecraft mc, Player player, int slotIndex) {
        if (mc.player != null && player.getUUID().equals(mc.player.getUUID())) {
            S2CPlayerSkillStatePacket.SlotSync slot = ClientSkillData.getSlot(slotIndex);
            if (!slot.isEquipped()) return null;
            String elStr = slot.elementId();
            return (elStr == null || elStr.isEmpty()) ? null : ResourceLocation.tryParse(elStr);
        }

        UUID uuid = player.getUUID();
        CachedCharms cached = REMOTE_CHARM_CACHE.get(uuid);
        int tick = player.tickCount;
        if (cached == null || tick - cached.lastTick >= REFRESH_INTERVAL_TICKS || tick < cached.lastTick) {
            ResourceLocation s0 = queryCurioCharmElement(player, 0);
            ResourceLocation s1 = queryCurioCharmElement(player, 1);
            cached = new CachedCharms(s0, s1, tick);
            REMOTE_CHARM_CACHE.put(uuid, cached);
        }
        return slotIndex == 0 ? cached.slot0 : cached.slot1;
    }

    private static ResourceLocation queryCurioCharmElement(Player player, int slotIndex) {
        ItemStack stack = CuriosSetup.getCharmInSlot(player, slotIndex);
        if (!stack.isEmpty() && stack.getItem() instanceof ElementCharmItem charm) {
            return charm.getElementId();
        }
        return null;
    }

    private static int resolveElementColor(ResourceLocation elementId) {
        ElementDefinition def = ElementRegistry.get(elementId);
        return def != null ? def.getColor() : 0x7A9CC8;
    }

    private record CachedCharms(ResourceLocation slot0, ResourceLocation slot1, int lastTick) {}
}
