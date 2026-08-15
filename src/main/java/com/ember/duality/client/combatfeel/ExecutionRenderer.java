package com.ember.duality.client.combatfeel;

import com.ember.duality.Duality;
import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;

/**
 * Restrained, tick-driven execution finisher renderer.
 * <p>
 * Spawns 1-2 subtle particles per game tick during execution sequences.
 * Zero per-frame render loop particle spawning.
 * Audio-independent: does not trigger or play any SoundEvents.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ExecutionRenderer {

    private static ExecutionState activeExecution = null;
    private static final Random RNG = new Random();

    private ExecutionRenderer() {}

    /** Start a visual execution sequence. */
    public static void start(CombatFeelProfile profile, CombatFeelContext context) {
        LivingEntity target = context.getTargetEntity();
        if (target == null) return;

        int duration = Math.min(10, Math.max(1, profile.getDurationTicks()));
        activeExecution = new ExecutionState(target, duration);
    }

    public static void begin(CombatFeelProfile profile, CombatFeelContext context) {
        start(profile, context);
    }

    /** Clear active execution state. */
    public static void clearAll() {
        activeExecution = null;
    }

    public static void clear() {
        clearAll();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (activeExecution == null) return;

        if (!activeExecution.target.isAlive() || activeExecution.elapsedTicks >= activeExecution.durationTicks) {
            activeExecution = null;
            return;
        }

        activeExecution.elapsedTicks++;

        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        float progress = (float) activeExecution.elapsedTicks / Math.max(1, activeExecution.durationTicks);
        Vec3 pos = activeExecution.target.position().add(0, activeExecution.target.getBbHeight() * 0.5, 0);

        // Stage 1 (0-50%): Target Lock Mote
        if (progress < 0.50f) {
            double angle = RNG.nextDouble() * Math.PI * 2;
            double dist = 0.5 + RNG.nextDouble() * 0.3;
            level.addParticle(ParticleTypes.END_ROD,
                    pos.x + Math.cos(angle) * dist,
                    pos.y + (RNG.nextDouble() - 0.5) * 0.5,
                    pos.z + Math.sin(angle) * dist,
                    0, 0.01, 0);
        } else {
            // Stage 2 (50-100%): Impact Burst (1-2 particles per tick max)
            for (int i = 0; i < 2; i++) {
                double angle = RNG.nextDouble() * Math.PI * 2;
                double dist = RNG.nextDouble() * 0.8;
                level.addParticle(ParticleTypes.CRIT,
                        pos.x + Math.cos(angle) * dist,
                        pos.y + RNG.nextDouble() * 0.5,
                        pos.z + Math.sin(angle) * dist,
                        Math.cos(angle) * 0.05, 0.04, Math.sin(angle) * 0.05);
            }
        }
    }

    private static final class ExecutionState {
        final LivingEntity target;
        final int durationTicks;
        int elapsedTicks;

        ExecutionState(LivingEntity target, int durationTicks) {
            this.target = target;
            this.durationTicks = durationTicks;
            this.elapsedTicks = 0;
        }
    }
}
