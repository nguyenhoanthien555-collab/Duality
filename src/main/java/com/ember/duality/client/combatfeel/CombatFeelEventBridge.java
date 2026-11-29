package com.ember.duality.client.combatfeel;

import com.ember.duality.Duality;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Event-driven visual feedback bridge.
 * <p>
 * Architecture Rules:
 * 1. Target Entity Damage -> EnemyReactionRenderer (subtle flinch/stagger/knock on target entity only)
 * 2. Hit Confirmation -> Discrete 1-2 impact particle burst (NO continuous particles)
 * 3. Player Swing -> Short 3-4 tick subtle weapon trail
 * 4. ZERO camera shake. ZERO camera manipulation.
 * 5. ZERO SoundEvents, playSound, or audio triggers.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class CombatFeelEventBridge {

    private CombatFeelEventBridge() {}

    /**
     * Fired when an entity takes damage.
     * Applies subtle hit reaction to the target entity that was hit.
     * Spawns 1-2 impact particles.
     * NO camera shake. NO audio calls.
     */
    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.isClientSide() || mc.player == null) return;

        LivingEntity target = event.getEntity();
        if (target == null || target == mc.player) return;

        float damage = event.getAmount();

        // Target Entity Hit Reaction (Applied strictly to the target entity that was hit)
        if (damage >= 18.0f) {
            EnemyReactionRenderer.triggerDirect(target, "knock_reaction", 5, 0.5f);
            spawnImpactSparks(target, 2);
        } else if (damage >= 8.0f) {
            EnemyReactionRenderer.triggerDirect(target, "stagger", 4, 0.4f);
            spawnImpactSparks(target, 2);
        } else {
            EnemyReactionRenderer.triggerDirect(target, "flinch", 3, 0.3f);
            spawnImpactSparks(target, 1);
        }
    }

    /** Trigger short subtle weapon trail window (4 ticks max) when player attacks an entity. NO camera shake. */
    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        Minecraft mc = Minecraft.getInstance();
        if (player == null || mc.player == null || !player.getUUID().equals(mc.player.getUUID())) return;

        WeaponTrailRenderer.triggerDirect(player, ParticleTypes.CRIT, 4);
    }

    /** Trigger short subtle weapon trail window (3 ticks max) when player swings weapon in air. NO camera shake. */
    @SubscribeEvent
    public static void onLeftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        Player player = event.getEntity();
        Minecraft mc = Minecraft.getInstance();
        if (player == null || mc.player == null || !player.getUUID().equals(mc.player.getUUID())) return;

        WeaponTrailRenderer.triggerDirect(player, ParticleTypes.CRIT, 3);
    }

    private static void spawnImpactSparks(LivingEntity target, int count) {
        if (target.level() == null) return;
        Vec3 pos = target.position().add(0, target.getBbHeight() * 0.5, 0);

        int numParticles = Math.min(count, 2);
        for (int i = 0; i < numParticles; i++) {
            double vx = (target.level().random.nextDouble() - 0.5) * 0.1;
            double vy = target.level().random.nextDouble() * 0.1 + 0.02;
            double vz = (target.level().random.nextDouble() - 0.5) * 0.1;
            target.level().addParticle(ParticleTypes.CRIT, pos.x, pos.y, pos.z, vx, vy, vz);
        }
    }
}
