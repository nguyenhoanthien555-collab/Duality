package com.ember.duality.client.particle;

import com.ember.duality.Duality;
import com.ember.duality.balance.BalanceZone;
import com.ember.duality.client.hud.BalanceClientData;
import com.ember.duality.client.vfx.EntityParticleEmitter;
import com.ember.duality.registry.DualityConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;

/**
 * Balance-gauge ambience for the wearer of The Call of God.
 *
 * <p>These are the Light Overload and Dark Overload visuals — the relic's balance gauge is what puts a player
 * into {@link BalanceZone#LIGHT_OVERLOAD} or {@link BalanceZone#DARK_OVERLOAD}, and this is the only sustained
 * emitter either zone has. It was unreadable, for four compounding reasons:
 *
 * <ul>
 *   <li><b>It spawned inside the camera.</b> Positions were drawn from a box centred on the player and up to
 *       2.4 blocks tall, so a large fraction of every particle landed at or above eye height, a few centimetres
 *       from a first-person camera. Dark Overload's {@code SMOKE} is a wide, near-opaque puff; several of them
 *       across the viewport is a grey screen, in the state where the player is taking +40% damage and most needs
 *       to see what is hitting them.</li>
 *   <li><b>Nothing expired.</b> Vanilla picks generous default lifetimes — an end rod lives about sixty ticks,
 *       soul and smoke similar. Emitting every third tick against a sixty-tick lifetime settles at twenty-odd
 *       live particles for Light and around seventy for Dark, all inside one player-sized volume.</li>
 *   <li><b>It smeared.</b> World-anchored particles with no inherited motion trail behind anything that moves;
 *       see {@link EntityParticleEmitter}. On the local player that reads as running through your own exhaust.</li>
 *   <li><b>Two visuals ran at once.</b> The "near centre" firework test was {@code abs(balance) <= 20}, which is
 *       a superset of Perfect Balance's {@code abs(balance) <= 10}, so in combat at perfect balance the pair
 *       sparkle and the firework both fired.</li>
 * </ul>
 *
 * <p>The zone identities are unchanged — same particle types, same zones, same cadences. What changed is where
 * the particles go and how long they last: they now ride a ring at {@link #RING_RADIUS} around the player instead
 * of filling the player's own volume, in first person they stay below the eye band entirely so nothing can cover
 * the crosshair, they inherit the player's movement, and they expire on
 * {@link EntityParticleEmitter#DEFAULT_LIFETIME}. Base counts are halved, and
 * {@code renderer.balance_particle_density} scales them further for anyone who wants less still.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class BalanceParticleHandler {

    /**
     * Horizontal distance from the player's centre at which the ambience orbits, in blocks.
     *
     * <p>Wide enough to sit outside a first-person camera rather than on top of it, narrow enough to still read
     * as the player's own aura rather than a ring on the floor.
     *
     * <p>Package-private, along with the three constants below, so the geometry that keeps the crosshair clear
     * can be asserted without a client, a world, or a player.
     */
    static final double RING_RADIUS = 0.95;

    /** Height above the player's feet at which the band starts, so particles are not buried in the ground. */
    static final double BAND_BOTTOM = 0.15;

    /**
     * Vertical clearance left below eye level in first person, in blocks.
     *
     * <p>The camera sits at eye height, so the band has to stop short of it by more than a particle's own size
     * or a single puff still fills the viewport.
     */
    static final double EYE_CLEARANCE = 0.45;

    /** Shortest band worth emitting into, in blocks — guards against a crouched or tiny-hitbox player. */
    static final double MIN_BAND = 0.2;

    private static int tickCounter = 0;

    private BalanceParticleHandler() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null) return;

        // ClientTickEvent keeps firing on the pause screen. Advancing the balance-break fade or the cadence
        // counter there would drain the screen flash while the game is frozen, so both stop with the world.
        if (mc.isPaused()) return;

        BalanceClientData.tickBreakEffect();
        tickCounter++;

        // The fade above is HUD state and has to tick regardless; only the particles answer to the particle
        // setting, so the full suppression check comes after it.
        if (EntityParticleEmitter.suppressed(mc) || !enabled()) return;

        int balance = BalanceClientData.getBalance();
        BalanceZone zone = BalanceZone.fromValue(balance);

        // Resolved once for the whole tick: every emission below belongs to the same entity.
        Vec3 carry = EntityParticleEmitter.inheritedMotion(player);
        double bandTop = bandTop(mc, player);
        double phase = tickCounter * 0.11;

        switch (zone) {
            case LIGHT_OVERLOAD -> {
                // Golden bloom.
                if (tickCounter % 3 == 0) {
                    ring(mc, player, carry, ParticleTypes.END_ROD, count(2), 0.02, phase, bandTop);
                }
            }
            case DARK_OVERLOAD -> {
                // Purple smoke and souls. Smoke is the widest sprite in play here, which is why the ring and
                // the eye clearance matter most in this zone.
                if (tickCounter % 3 == 0) {
                    ring(mc, player, carry, ParticleTypes.SMOKE, count(2), 0.01, phase, bandTop);
                    ring(mc, player, carry, ParticleTypes.SOUL, count(2), 0.01, phase + Math.PI, bandTop);
                }
            }
            case PERFECT_BALANCE -> {
                // Dual sparkles, in combat only — the reward state, and already the thinnest of the three.
                if (BalanceClientData.isInCombat() && tickCounter % 6 == 0) {
                    ring(mc, player, carry, ParticleTypes.END_ROD, count(2), 0.03, phase, bandTop);
                    ring(mc, player, carry, ParticleTypes.SOUL_FIRE_FLAME, count(2), 0.03,
                            phase + Math.PI, bandTop);
                }
            }
            case LIGHT_LEANING, DARK_LEANING -> {
                // Approaching an overload. Restricted to the leaning bands proper: the old test was
                // abs(balance) <= 20, which also covered Perfect Balance and ran on top of its sparkle.
                if (tickCounter % 5 == 0) {
                    ring(mc, player, carry, ParticleTypes.FIREWORK, count(1), 0.01, phase, bandTop);
                }
            }
        }
    }

    /**
     * Emits {@code count} particles evenly spaced around the ring.
     *
     * <p>Positions are derived from {@code phase} rather than sampled randomly so the ambience rotates smoothly
     * instead of flickering, and so two zones sharing a tick can be offset by half a turn and not overlap.
     */
    private static void ring(@Nonnull Minecraft mc, @Nonnull Player player, @Nonnull Vec3 carry,
                             @Nonnull ParticleOptions type, int count, double rise,
                             double phase, double bandTop) {
        for (int i = 0; i < count; i++) {
            double angle = phase + (Math.PI * 2 * i) / Math.max(1, count);
            double height = 0.5 + 0.5 * Math.sin(phase * 0.7 + i * 1.7);
            EntityParticleEmitter.emit(mc, carry, type,
                    player.getX() + Math.cos(angle) * RING_RADIUS,
                    player.getY() + BAND_BOTTOM + height * bandTop,
                    player.getZ() + Math.sin(angle) * RING_RADIUS,
                    0.0, rise, 0.0,
                    EntityParticleEmitter.DEFAULT_LIFETIME);
        }
    }

    /**
     * Height of the band the ambience may occupy, measured up from {@link #BAND_BOTTOM}.
     *
     * <p>In first person the band stops {@link #EYE_CLEARANCE} short of the camera, so no particle can be drawn
     * over the crosshair. In third person the camera is outside the player and the full silhouette is fair game.
     */
    private static double bandTop(@Nonnull Minecraft mc, @Nonnull Player player) {
        return bandTop(mc.options.getCameraType().isFirstPerson(),
                player.getBbHeight(), player.getEyeHeight());
    }

    /**
     * The band geometry itself, split out from the client lookups so it can be asserted directly.
     *
     * @param firstPerson whether the camera is inside the player's head
     * @param bbHeight    the player's bounding-box height, in blocks
     * @param eyeHeight   the player's eye height above its feet, in blocks
     * @return how far above {@link #BAND_BOTTOM} the ambience may reach, in blocks
     */
    static double bandTop(boolean firstPerson, double bbHeight, double eyeHeight) {
        if (!firstPerson) {
            return Math.max(MIN_BAND, bbHeight * 1.05 - BAND_BOTTOM);
        }
        return Math.max(MIN_BAND, eyeHeight - EYE_CLEARANCE - BAND_BOTTOM);
    }

    /** Scales a base count by the configured density. Zero density means no ambience at all. */
    private static int count(int base) {
        double density = density();
        if (density <= 0.0) return 0;
        return Math.max(1, (int) Math.round(base * density));
    }

    private static boolean enabled() {
        return DualityConfig.balanceParticlesEnabled == null
                || DualityConfig.balanceParticlesEnabled.get();
    }

    private static double density() {
        return DualityConfig.balanceParticleDensity != null
                ? DualityConfig.balanceParticleDensity.get() : 1.0;
    }
}
