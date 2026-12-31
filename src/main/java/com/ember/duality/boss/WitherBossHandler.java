package com.ember.duality.boss;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Bridges the vanilla Wither entity to Duality's Boss Framework.
 *
 * Detects Wither spawn, registers it with BossManager, tracks HP
 * for phase transitions, and drives the full boss lifecycle:
 * SPAWNING → IDLE → ENGAGED → phase transitions → ENRAGED → DEFEATED.
 *
 * Does NOT modify the Wither's AI, armor mechanic, or combat behavior.
 * Does NOT subclass WitherBoss. All logic is event-driven observation.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class WitherBossHandler {

    private static final ResourceLocation WITHER_ID = new ResourceLocation("duality", "wither");
    private static boolean profileRegistered;

    private WitherBossHandler() {}

    // ===== SPAWN DETECTION =====

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof WitherBoss wither)) return;

        ensureProfileMapped();

        BossProfile profile = BossRegistry.get(WITHER_ID);
        if (profile == null) {
            Duality.LOGGER.warn("Wither spawned but BossProfile '{}' not loaded — skipping", WITHER_ID);
            return;
        }

        // Already registered (dimension change / chunk reload) — refresh context
        if (BossManager.active.containsKey(wither.getUUID())) {
            BossManager.setHp(wither.getUUID(), wither.getHealth(), wither.getMaxHealth());
            return;
        }

        BossContext ctx = BossContext.builder()
                .bossUuid(wither.getUUID())
                .profile(profile)
                .state(BossState.SPAWNING)
                .currentHp(wither.getHealth())
                .maxHp(wither.getMaxHealth())
                .threatTier(profile.getThreatTier())
                .dimension(wither.level().dimension().location())
                .position(wither.blockPosition())
                .build();

        BossManager.spawn(ctx);
        BossManager.setState(wither.getUUID(), BossState.IDLE);
        Duality.LOGGER.debug("WitherBossHandler: registered Wither {} with BossManager", wither.getUUID());
    }

    // ===== COMBAT TRACKING =====

    @SubscribeEvent
    public static void onWitherHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof WitherBoss wither)) return;

        BossContext ctx = BossManager.getContext(wither.getUUID());
        if (ctx == null) return;

        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            BossManager.addParticipant(wither.getUUID(), attacker.getUUID());
        } else if (event.getSource().getDirectEntity() instanceof ServerPlayer direct) {
            BossManager.addParticipant(wither.getUUID(), direct.getUUID());
        }

        float newHp = wither.getHealth() - event.getAmount();
        BossManager.setHp(wither.getUUID(), Math.max(0f, newHp), wither.getMaxHealth());

        if (ctx.getState() == BossState.IDLE) {
            BossManager.setState(wither.getUUID(), BossState.ENGAGED);
        }

        checkPhaseTransition(wither, ctx, newHp, wither.getMaxHealth());
    }

    private static void checkPhaseTransition(WitherBoss wither, BossContext ctx,
                                              float currentHp, float maxHp) {
        float hpPercent = maxHp > 0 ? currentHp / maxHp : 0f;
        BossProfile profile = ctx.getProfile();

        if (profile.getPhases().isEmpty()) return;

        ResourceLocation currentPhase = ctx.getPhase();
        int currentIndex = -1;
        for (int i = 0; i < profile.getPhases().size(); i++) {
            if (profile.getPhases().get(i).phaseName().equals(currentPhase.getPath())) {
                currentIndex = i;
                break;
            }
        }
        if (currentIndex < 0) currentIndex = 0;

        for (int i = currentIndex + 1; i < profile.getPhases().size(); i++) {
            BossProfile.PhaseData phase = profile.getPhases().get(i);
            if (hpPercent <= phase.triggerHp()) {
                ResourceLocation newPhase = new ResourceLocation("duality", phase.phaseName());
                BossManager.setPhase(wither.getUUID(), newPhase);
                if (i == profile.getPhases().size() - 1) {
                    BossManager.setState(wither.getUUID(), BossState.ENRAGED);
                } else {
                    BossManager.setState(wither.getUUID(), BossState.ENGAGED);
                }
                break;
            }
        }
    }

    // ===== REGISTRATION =====

    private static void ensureProfileMapped() {
        if (profileRegistered) return;
        profileRegistered = true;

        BossProfile profile = BossRegistry.get(WITHER_ID);
        if (profile != null) {
            BossRegistry.register(profile, EntityType.WITHER);
            Duality.LOGGER.debug("WitherBossHandler: registered EntityType.WITHER → '{}'", WITHER_ID);
        }
    }
}
