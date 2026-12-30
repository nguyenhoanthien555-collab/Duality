package com.ember.duality.worldgen.wardendepths.client;

import com.ember.duality.Duality;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Subtle client-only subterranean atmosphere inside the Warden Depths:
 * gentle deep-teal fog tint, slight far-plane softening (never blinding), and sparse drifting
 * sculk spores around the player.
 *
 * <p>Activates smoothly when either a Warden Depths VFX cue has recently anchored the player
 * nearby (via {@link #notifyDepthsCue(BlockPos)}) or the player is underground inside a Deep Dark
 * biome surrounded by sculk blocks. State resets cleanly on logout and clone.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class WardenDepthsAtmosphereHandler {

    private static final ResourceLocation DEEP_DARK_BIOME =
            ResourceLocation.fromNamespaceAndPath("minecraft", "deep_dark");

    private static final int SAMPLE_INTERVAL_TICKS = 20;
    private static final int CUE_LINGER_TICKS = 2400;
    private static final double CUE_RADIUS_SQR = 96.0 * 96.0;
    private static final float MIN_FAR_PLANE = 42.0f;

    /** Subtle abyssal slate-teal target fog RGB. */
    private static final float FOG_R = 0.045f;
    private static final float FOG_G = 0.135f;
    private static final float FOG_B = 0.165f;
    private static final float MAX_FOG_COLOR_BLEND = 0.36f;
    private static final float MAX_FAR_PLANE_PULL = 0.18f;

    private static float intensity = 0.0f;
    private static float targetIntensity = 0.0f;
    private static BlockPos lastCuePos = null;
    private static int cueRemainingTicks = 0;

    private WardenDepthsAtmosphereHandler() {}

    /** Optional anchor hook invoked when a Warden Depths VFX cue arrives on the client. */
    public static void notifyDepthsCue(BlockPos pos) {
        if (pos == null) return;
        lastCuePos = pos.immutable();
        cueRemainingTicks = CUE_LINGER_TICKS;
    }

    /** Clears all cached atmosphere state on logout / dimension reset / clone. */
    public static void clear() {
        intensity = 0.0f;
        targetIntensity = 0.0f;
        lastCuePos = null;
        cueRemainingTicks = 0;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onClone(ClientPlayerNetworkEvent.Clone event) {
        clear();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }

        if (cueRemainingTicks > 0) {
            cueRemainingTicks--;
            if (cueRemainingTicks == 0) {
                lastCuePos = null;
            }
        }

        if (mc.player.tickCount % SAMPLE_INTERVAL_TICKS == 0) {
            targetIntensity = evaluateTargetIntensity(mc);
        }

        // Smooth fade in/out so entering/leaving the Depths feels seamless
        float step = targetIntensity > intensity ? 0.035f : 0.025f;
        if (intensity < targetIntensity) {
            intensity = Math.min(targetIntensity, intensity + step);
        } else if (intensity > targetIntensity) {
            intensity = Math.max(targetIntensity, intensity - step);
        }

        if (intensity > 0.20f) {
            spawnAmbientSpores(mc);
        }
    }

    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        if (intensity <= 0.01f) return;

        float blend = MAX_FOG_COLOR_BLEND * intensity;
        event.setRed(Mth.lerp(blend, event.getRed(), FOG_R));
        event.setGreen(Mth.lerp(blend, event.getGreen(), FOG_G));
        event.setBlue(Mth.lerp(blend, event.getBlue(), FOG_B));
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        if (intensity <= 0.01f) return;

        float currentFar = event.getFarPlaneDistance();
        float scaledFar = currentFar * (1.0f - MAX_FAR_PLANE_PULL * intensity);
        float clampedFar = Math.max(Math.min(currentFar, MIN_FAR_PLANE), scaledFar);
        event.setFarPlaneDistance(clampedFar);
    }

    private static float evaluateTargetIntensity(Minecraft mc) {
        BlockPos playerPos = mc.player.blockPosition();

        // Signal 1: inside an active Warden Depths cue radius
        if (lastCuePos != null && playerPos.distSqr(lastCuePos) <= CUE_RADIUS_SQR) {
            return 1.0f;
        }

        // Signal 2: underground in Deep Dark biome OR deep sculk/brick chamber below Y=48
        if (playerPos.getY() > 48) {
            return 0.0f;
        }

        var biomeHolder = mc.level.getBiome(playerPos);
        boolean isDeepDark = biomeHolder.unwrapKey()
                .map(key -> DEEP_DARK_BIOME.equals(key.location()))
                .orElse(false);
        if (isDeepDark) {
            return hasNearbySculk(mc, playerPos) ? 0.85f : 0.45f;
        }
        return hasNearbySculk(mc, playerPos) ? 0.55f : 0.0f;
    }

    private static boolean hasNearbySculk(Minecraft mc, BlockPos center) {
        int hits = 0;
        for (int dx = -4; dx <= 4; dx += 4) {
            for (int dz = -4; dz <= 4; dz += 4) {
                for (int dy = -2; dy <= 0; dy += 2) {
                    BlockState state = mc.level.getBlockState(center.offset(dx, dy, dz));
                    if (state.is(Blocks.SCULK) || state.is(Blocks.SCULK_VEIN)
                            || state.is(Blocks.SCULK_CATALYST) || state.is(Blocks.SCULK_SHRIEKER)
                            || state.is(Blocks.DEEPSLATE_BRICKS) || state.is(Blocks.DEEPSLATE_TILES)) {
                        if (++hits >= 2) return true;
                    }
                }
            }
        }
        return false;
    }

    private static void spawnAmbientSpores(Minecraft mc) {
        RandomSource random = mc.level.getRandom();
        if (random.nextFloat() > 0.35f * intensity) return;

        double px = mc.player.getX() + (random.nextDouble() - 0.5) * 16.0;
        double py = mc.player.getY() + (random.nextDouble() - 0.2) * 5.0;
        double pz = mc.player.getZ() + (random.nextDouble() - 0.5) * 16.0;

        if (random.nextFloat() < 0.72f) {
            mc.level.addParticle(ParticleTypes.WARPED_SPORE, px, py, pz,
                    (random.nextDouble() - 0.5) * 0.004, 0.008 + random.nextDouble() * 0.008,
                    (random.nextDouble() - 0.5) * 0.004);
        } else {
            mc.level.addParticle(ParticleTypes.SCULK_SOUL, px, py, pz,
                    (random.nextDouble() - 0.5) * 0.006, 0.015 + random.nextDouble() * 0.01,
                    (random.nextDouble() - 0.5) * 0.006);
        }
    }
}
