package com.ember.duality.boss;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Bridges the vanilla Warden entity to Duality's Boss Framework.
 *
 * Detects Warden spawn, registers it with BossManager, tracks HP
 * for phase transitions, and drives the full boss lifecycle:
 * SPAWNING → IDLE → ENGAGED → phase transitions → ENRAGED → DEFEATED.
 *
 * Does NOT modify the Warden's AI, behavior, or combat mechanics.
 * Does NOT subclass the Warden. All logic is event-driven observation
 * that translates vanilla entity state into BossManager transitions.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class WardenBossHandler {

    private static final ResourceLocation WARDEN_ID = new ResourceLocation("duality", "warden");
    private static boolean profileRegistered;

    private WardenBossHandler() {}

    // ===== SPAWN DETECTION =====

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof Warden warden)) return;

        ensureProfileMapped();

        BossProfile profile = BossRegistry.get(WARDEN_ID);
        if (profile == null) {
            Duality.LOGGER.warn("Warden spawned but BossProfile '{}' not loaded — skipping boss integration",
                    WARDEN_ID);
            return;
        }

        // Check not already registered (chunk reload guard)
        // Already registered (dimension change / chunk reload) — refresh context
        if (BossManager.active.containsKey(warden.getUUID())) {
            BossManager.setHp(warden.getUUID(), warden.getHealth(), warden.getMaxHealth());
            return;
        }

        BossContext ctx = BossContext.builder()
                .bossUuid(warden.getUUID())
                .profile(profile)
                .state(BossState.SPAWNING)
                .currentHp(warden.getHealth())
                .maxHp(warden.getMaxHealth())
                .threatTier(profile.getThreatTier())
                .dimension(warden.level().dimension().location())
                .position(warden.blockPosition())
                .build();

        BossManager.spawn(ctx);
        BossManager.setState(warden.getUUID(), BossState.IDLE);
        Duality.LOGGER.debug("WardenBossHandler: registered Warden {} with BossManager", warden.getUUID());
    }

    // ===== COMBAT TRACKING =====

    @SubscribeEvent
    public static void onWardenHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof Warden warden)) return;

        BossContext ctx = BossManager.getContext(warden.getUUID());
        if (ctx == null) return;

        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            BossManager.addParticipant(warden.getUUID(), attacker.getUUID());
        } else if (event.getSource().getDirectEntity() instanceof ServerPlayer direct) {
            BossManager.addParticipant(warden.getUUID(), direct.getUUID());
        }

        // Update HP
        float newHp = warden.getHealth() - event.getAmount();
        BossManager.setHp(warden.getUUID(), Math.max(0f, newHp), warden.getMaxHealth());

        // Transition from IDLE to ENGAGED on first hit
        if (ctx.getState() == BossState.IDLE) {
            BossManager.setState(warden.getUUID(), BossState.ENGAGED);
        }

        // Check phase transitions based on HP thresholds
        checkPhaseTransition(warden, ctx, newHp, warden.getMaxHealth());
    }

    private static void checkPhaseTransition(Warden warden, BossContext ctx,
                                              float currentHp, float maxHp) {
        float hpPercent = maxHp > 0 ? currentHp / maxHp : 0f;
        BossProfile profile = ctx.getProfile();

        if (profile.getPhases().isEmpty()) return;

        // Find the current phase and check if we should advance
        ResourceLocation currentPhase = ctx.getPhase();
        int currentIndex = -1;
        for (int i = 0; i < profile.getPhases().size(); i++) {
            if (profile.getPhases().get(i).phaseName().equals(currentPhase.getPath())) {
                currentIndex = i;
                break;
            }
        }
        if (currentIndex < 0) currentIndex = 0; // Default to phase_1 if unrecognized

        // Check if any later phase's trigger HP has been reached
        for (int i = currentIndex + 1; i < profile.getPhases().size(); i++) {
            BossProfile.PhaseData phase = profile.getPhases().get(i);
            if (hpPercent <= phase.triggerHp()) {
                ResourceLocation newPhase = new ResourceLocation("duality", phase.phaseName());
                BossManager.setPhase(warden.getUUID(), newPhase);
                // After transition, set back to ENGAGED (setPhase auto-sets TRANSITION)
                if (i == profile.getPhases().size() - 1) {
                    BossManager.setState(warden.getUUID(), BossState.ENRAGED);
                } else {
                    BossManager.setState(warden.getUUID(), BossState.ENGAGED);
                }
                break;
            }
        }
    }

    // ===== REGISTRATION =====

    /**
     * Ensure the BossProfile is mapped to the Warden EntityType.
     * Called once on first Warden spawn.
     */
    private static void ensureProfileMapped() {
        if (profileRegistered) return;
        profileRegistered = true;

        BossProfile profile = BossRegistry.get(WARDEN_ID);
        if (profile != null) {
            BossRegistry.register(profile, EntityType.WARDEN);
            Duality.LOGGER.debug("WardenBossHandler: registered EntityType.WARDEN → BossProfile '{}'",
                    WARDEN_ID);
        }
    }
}
