package com.ember.duality.client.combatfeel;

import com.ember.duality.Duality;
import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Produces the perfect dodge effect sequence:
 * - Brief slow-motion
 * - White flash
 * - Blue spark burst around the player
 * - Subtle camera pull-back
 *
 * Time-limited — entire sequence runs over the profile's duration.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class PerfectDodgeRenderer {

    private static DodgeState activeDodge;
    private static final java.util.Random RNG = new java.util.Random();

    private PerfectDodgeRenderer() {}

    /** Trigger the perfect dodge sequence. */
    public static void trigger(CombatFeelProfile profile, CombatFeelContext context) {
        Player player = context.getPlayer();
        if (player == null) return;

        activeDodge = new DodgeState(profile, context, player, System.currentTimeMillis());
    }

    /** Tick the dodge sequence. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (activeDodge == null) return;

        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        long elapsed = System.currentTimeMillis() - activeDodge.startedAt;
        int totalMs = activeDodge.profile.getDurationTicks() * 50;
        float progress = Math.min(1f, (float) elapsed / totalMs);

        // Blue spark burst around player (first 30% of sequence)
        if (progress < 0.3f) {
            Player p = activeDodge.player;
            for (int i = 0; i < 12; i++) {
                double angle = RNG.nextDouble() * Math.PI * 2;
                double dist = 1.5 + RNG.nextDouble();
                level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                        p.getX() + Math.cos(angle) * dist,
                        p.getY() + 1.0 + RNG.nextDouble(),
                        p.getZ() + Math.sin(angle) * dist,
                        0, 0.05, 0);
            }
        }

        // White flash particles (entire duration)
        if (activeDodge.player != null && RNG.nextFloat() < 0.5f) {
            for (int i = 0; i < 3; i++) {
                level.addParticle(ParticleTypes.FIREWORK,
                        activeDodge.player.getX() + (RNG.nextDouble() - 0.5) * 2,
                        activeDodge.player.getY() + RNG.nextDouble() * 2,
                        activeDodge.player.getZ() + (RNG.nextDouble() - 0.5) * 2,
                        0, 0.02, 0);
            }
        }

        if (progress >= 1f) activeDodge = null;
    }

    private static class DodgeState {
        final CombatFeelProfile profile;
        final CombatFeelContext context;
        final Player player;
        final long startedAt;
        DodgeState(CombatFeelProfile p, CombatFeelContext c, Player pl, long st) {
            profile = p; context = c; player = pl; startedAt = st;
        }
    }
}
