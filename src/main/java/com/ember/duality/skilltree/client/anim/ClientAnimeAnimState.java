package com.ember.duality.skilltree.client.anim;

import com.ember.duality.Duality;
import com.ember.duality.skilltree.S2CAnimeAnimPacket;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.BranchChoreography;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side registry of active anime skill animations indexed by player entity ID.
 *
 * <p>Automatically expires finished animations, cleans up when entities leave the level, and
 * resets completely on logout or player clone so no stale pose ever persists.</p>
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ClientAnimeAnimState {

    private static final Map<Integer, ActiveAnim> ACTIVE = new ConcurrentHashMap<>();

    /** Safety timeout for a charge-hold animation if a release/cancel packet is ever dropped (10s). */
    private static final float CHARGE_HOLD_SAFETY_MAX_TICKS = 200.0f;

    /**
     * Returns the calm, coiled charge-hold tick for {@code branchId}, strictly before any
     * {@code SNAP_STRIKE} swing/punch transition so holding {@code V} holds one rock-steady
     * charging stance with zero arm flailing or back-and-forth oscillation.
     */
    public static float chargeHoldTick(String branchId, int durationTicks, int climaxTick) {
        float t = switch (branchId != null ? branchId : "") {
            case AnimeAnimationCatalog.BLACK_FLASH -> 0.40f;
            case AnimeAnimationCatalog.HEAVENLY_FLASH -> 0.34f;
            case AnimeAnimationCatalog.HOLLOW_COLLAPSE -> 0.50f;
            case AnimeAnimationCatalog.GETSUGA_ECLIPSE -> 0.42f;
            case AnimeAnimationCatalog.RASENSHURIKEN_SPIRAL -> 0.48f;
            case AnimeAnimationCatalog.CHIDORI_RAIKIRI -> 0.44f;
            case AnimeAnimationCatalog.SOLAR_JUDGMENT -> 0.18f;
            case AnimeAnimationCatalog.CONQUEROR_WRATH -> 0.44f;
            case AnimeAnimationCatalog.EQUINOX_FURY_LOTUS -> 0.48f;
            default -> 0.38f;
        };
        float maxSafe = Math.max(1.0f, climaxTick - 2.0f);
        return Math.max(0.5f, Math.min(maxSafe, durationTicks * t));
    }

    public record ActiveAnim(
            int entityId,
            String branchId,
            BranchChoreography choreography,
            long startGameTime,
            int durationTicks,
            int climaxTick,
            byte animMode,
            float powerScale) {

        /** Returns true when this animation is actively holding inside its windup/charge phase. */
        public boolean isChargeHold() {
            return animMode == S2CAnimeAnimPacket.MODE_CHARGE_HOLD;
        }

        /** Returns elapsed time in fractional ticks including render partialTick. */
        public float elapsedTicks(long currentGameTime, float partialTick) {
            float rawElapsed = Math.max(0.0f, (float) (currentGameTime - startGameTime) + partialTick);
            if (animMode == S2CAnimeAnimPacket.MODE_CHARGE_HOLD) {
                float holdCap = chargeHoldTick(branchId, durationTicks, climaxTick);
                // Smoothly ease into the coiled stance, then hold completely steady until release/cancel
                return Math.min(rawElapsed, holdCap);
            }
            if (AnimeAnimationCatalog.BLACK_FLASH.equals(branchId)) {
                // Keep Black Flash punch & follow-through ultra-snappy
                return Math.min((float) durationTicks, rawElapsed * 1.40f);
            }
            return rawElapsed;
        }

        /** Returns normalized playback progress in {@code [0.0, 1.0]}. */
        public float normalizedProgress(long currentGameTime, float partialTick) {
            float elapsed = elapsedTicks(currentGameTime, partialTick);
            return AnimeAnimKeyframes.clamp01(elapsed / (float) Math.max(1, durationTicks));
        }

        /** Returns true once playback has elapsed past {@code durationTicks} (charge-hold never expires mid-hold). */
        public boolean isExpired(long currentGameTime, float partialTick) {
            float rawElapsed = Math.max(0.0f, (float) (currentGameTime - startGameTime) + partialTick);
            if (animMode == S2CAnimeAnimPacket.MODE_CHARGE_HOLD) {
                return rawElapsed >= CHARGE_HOLD_SAFETY_MAX_TICKS;
            }
            if (AnimeAnimationCatalog.BLACK_FLASH.equals(branchId)) {
                return rawElapsed * 1.40f >= (float) Math.max(1, durationTicks);
            }
            return rawElapsed >= (float) Math.max(1, durationTicks);
        }
    }

    private ClientAnimeAnimState() {}

    /**
     * Starts or restarts a normal choreography on {@code entityId}. Unknown branch IDs are ignored safely.
     */
    public static void start(int entityId, String branchId, int durationTicks, int climaxTick) {
        start(entityId, branchId, durationTicks, climaxTick, S2CAnimeAnimPacket.MODE_NORMAL, 1.0f);
    }

    /**
     * Starts, updates, releases, or cancels a choreography on {@code entityId}.
     */
    public static void start(int entityId, String branchId, int durationTicks, int climaxTick,
                             byte animMode, float powerScale) {
        if (animMode == S2CAnimeAnimPacket.MODE_CANCEL) {
            ACTIVE.remove(entityId);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        BranchChoreography choreography = AnimeAnimationCatalog.get(branchId);
        if (choreography == null) {
            return;
        }
        int effectiveDuration = durationTicks > 0 ? durationTicks : choreography.durationTicks();
        int effectiveClimax = climaxTick > 0 && climaxTick < effectiveDuration
                ? climaxTick
                : Math.min(effectiveDuration - 1, Math.max(1, choreography.climaxTick()));
        float safePower = Float.isFinite(powerScale) ? Math.max(0.5f, Math.min(4.0f, powerScale)) : 1.0f;
        long now = mc.level.getGameTime();

        if (animMode == S2CAnimeAnimPacket.MODE_CHARGE_HOLD) {
            ActiveAnim existing = ACTIVE.get(entityId);
            if (existing != null
                    && existing.animMode() == S2CAnimeAnimPacket.MODE_CHARGE_HOLD
                    && existing.branchId().equals(choreography.branchId())) {
                // Preserve startGameTime so repeated powerScale updates never restart windup from frame 0
                ACTIVE.put(entityId, new ActiveAnim(
                        entityId, choreography.branchId(), choreography,
                        existing.startGameTime(), effectiveDuration, effectiveClimax,
                        animMode, safePower));
                return;
            }
            ACTIVE.put(entityId, new ActiveAnim(
                    entityId, choreography.branchId(), choreography,
                    now, effectiveDuration, effectiveClimax,
                    animMode, safePower));
            return;
        }

        if (animMode == S2CAnimeAnimPacket.MODE_CLIMAX_RELEASE) {
            // Snap cleanly into the climax frame so release plays impact + follow-through immediately
            long releaseStart = now - Math.max(0, effectiveClimax - 1);
            ACTIVE.put(entityId, new ActiveAnim(
                    entityId, choreography.branchId(), choreography,
                    releaseStart, effectiveDuration, effectiveClimax,
                    animMode, safePower));
            return;
        }

        if (AnimeAnimationCatalog.isScytheLmb(choreography.branchId())) {
            // Defer to Better Combat when installed so two-handed scythe combos never collide
            if (net.minecraftforge.fml.ModList.get().isLoaded("bettercombat")) {
                return;
            }
            // Prevent server echo or click spam from cutting off a live local LMB combo hit (< 5 ticks in)
            ActiveAnim existing = ACTIVE.get(entityId);
            if (existing != null
                    && AnimeAnimationCatalog.isScytheLmb(existing.branchId())
                    && (now - existing.startGameTime()) < 5L) {
                return;
            }
        }

        ACTIVE.put(entityId, new ActiveAnim(
                entityId, choreography.branchId(), choreography,
                now, effectiveDuration, effectiveClimax,
                animMode, safePower));
    }

    /**
     * Returns the currently playing animation for {@code entityId}, or {@code null} if idle or expired.
     */
    @Nullable
    public static ActiveAnim getActive(int entityId) {
        ActiveAnim anim = ACTIVE.get(entityId);
        if (anim == null) {
            return null;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.remove(entityId);
            return null;
        }
        if (anim.isExpired(mc.level.getGameTime(), 0.0f)) {
            ACTIVE.remove(entityId, anim);
            return null;
        }
        return anim;
    }

    /** Convenience lookup for the local client player. */
    @Nullable
    public static ActiveAnim getLocalActive() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? null : getActive(mc.player.getId());
    }

    public static boolean isActive(int entityId) {
        return getActive(entityId) != null;
    }

    public static void stop(int entityId) {
        ACTIVE.remove(entityId);
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        long now = mc.level.getGameTime();
        Iterator<Map.Entry<Integer, ActiveAnim>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, ActiveAnim> entry = it.next();
            ActiveAnim anim = entry.getValue();
            Entity entity = mc.level.getEntity(anim.entityId());
            if (entity == null || !entity.isAlive() || anim.isExpired(now, 0.0f)) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() != null) {
            ACTIVE.remove(event.getEntity().getId());
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onClientClone(ClientPlayerNetworkEvent.Clone event) {
        clear();
    }
}
