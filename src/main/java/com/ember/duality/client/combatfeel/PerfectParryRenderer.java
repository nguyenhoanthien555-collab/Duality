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
 * Produces the perfect parry effect sequence:
 * - Gold flash
 * - Shield ripple particles (expanding ring)
 * - Camera kick
 * - Metal spark burst
 *
 * Shorter and sharper than the dodge — parrying is a split-second action.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class PerfectParryRenderer {

    private static ParryState activeParry;
    private static final java.util.Random RNG = new java.util.Random();

    private PerfectParryRenderer() {}

    /** Trigger the perfect parry sequence. */
    public static void trigger(CombatFeelProfile profile, CombatFeelContext context) {
        Player player = context.getPlayer();
        if (player == null) return;

        activeParry = new ParryState(profile, context, player, System.currentTimeMillis());
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (activeParry == null) return;

        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        long elapsed = System.currentTimeMillis() - activeParry.startedAt;
        int totalMs = activeParry.profile.getDurationTicks() * 50;
        float progress = Math.min(1f, (float) elapsed / totalMs);

        Player p = activeParry.player;
        if (p == null) { activeParry = null; return; }

        // Expanding shield ring (entire duration)
        double ringRadius = 2.0 * progress;
        int ringParticles = 24;
        for (int i = 0; i < ringParticles; i++) {
            double angle = (Math.PI * 2 * i) / ringParticles;
            level.addParticle(ParticleTypes.END_ROD,
                    p.getX() + Math.cos(angle) * ringRadius,
                    p.getY() + 1.0,
                    p.getZ() + Math.sin(angle) * ringRadius,
                    0, 0, 0);
        }

        // Metal spark burst (first 40% of sequence)
        if (progress < 0.4f) {
            for (int i = 0; i < 15; i++) {
                double angle = RNG.nextDouble() * Math.PI * 2;
                double dist = 1.0 + RNG.nextDouble() * 1.5;
                level.addParticle(ParticleTypes.CRIT,
                        p.getX() + Math.cos(angle) * dist,
                        p.getY() + 1.5 + RNG.nextDouble(),
                        p.getZ() + Math.sin(angle) * dist,
                        Math.cos(angle) * 0.2, 0.1, Math.sin(angle) * 0.2);
            }
        }

        if (progress >= 1f) activeParry = null;
    }

    private static class ParryState {
        final CombatFeelProfile profile;
        final CombatFeelContext context;
        final Player player;
        final long startedAt;
        ParryState(CombatFeelProfile p, CombatFeelContext c, Player pl, long st) {
            profile = p; context = c; player = pl; startedAt = st;
        }
    }
}
