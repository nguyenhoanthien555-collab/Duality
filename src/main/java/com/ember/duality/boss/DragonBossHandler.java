package com.ember.duality.boss;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Bridges the vanilla Ender Dragon entity to Duality's Boss Framework.
 *
 * Detects Dragon spawn (initial and crystal-respawn), registers it with
 * BossManager, tracks HP for phase transitions, and drives the full boss
 * lifecycle: SPAWNING → IDLE → ENGAGED → phase transitions → ENRAGED → DEFEATED.
 *
 * Does NOT modify the Dragon's AI, flight behavior, perching, or breath attacks.
 * Does NOT subclass EnderDragon. Does NOT interfere with DragonFightManager —
 * vanilla death animation, XP drop, portal generation, and crystal respawn
 * mechanics all operate independently of Duality's parallel boss tracking.
 * All logic is event-driven observation.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class DragonBossHandler {

    private static final ResourceLocation DRAGON_ID = new ResourceLocation("duality", "ender_dragon");
    private static boolean profileRegistered;

    private DragonBossHandler() {}

    // ===== SPAWN DETECTION =====

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof EnderDragon dragon)) return;

        ensureProfileMapped();

        BossProfile profile = BossRegistry.get(DRAGON_ID);
        if (profile == null) {
            Duality.LOGGER.warn("Dragon spawned but BossProfile '{}' not loaded — skipping", DRAGON_ID);
            return;
        }

        // Already registered (dimension change / chunk reload) — refresh context
        if (BossManager.active.containsKey(dragon.getUUID())) {
            BossManager.setHp(dragon.getUUID(), dragon.getHealth(), dragon.getMaxHealth());
            return;
        }

        BossContext ctx = BossContext.builder()
                .bossUuid(dragon.getUUID())
                .profile(profile)
                .state(BossState.SPAWNING)
                .currentHp(dragon.getHealth())
                .maxHp(dragon.getMaxHealth())
                .threatTier(profile.getThreatTier())
                .dimension(dragon.level().dimension().location())
                .position(dragon.blockPosition())
                .build();

        BossManager.spawn(ctx);
        BossManager.setState(dragon.getUUID(), BossState.IDLE);
        Duality.LOGGER.debug("DragonBossHandler: registered Dragon {} with BossManager", dragon.getUUID());
    }

    // ===== COMBAT TRACKING =====

    @SubscribeEvent
    public static void onDragonHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof EnderDragon dragon)) return;

        BossContext ctx = BossManager.getContext(dragon.getUUID());
        if (ctx == null) return;

        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            BossManager.addParticipant(dragon.getUUID(), attacker.getUUID());
        } else if (event.getSource().getDirectEntity() instanceof ServerPlayer direct) {
            BossManager.addParticipant(dragon.getUUID(), direct.getUUID());
        }

        float newHp = dragon.getHealth() - event.getAmount();
        BossManager.setHp(dragon.getUUID(), Math.max(0f, newHp), dragon.getMaxHealth());

        if (ctx.getState() == BossState.IDLE) {
            BossManager.setState(dragon.getUUID(), BossState.ENGAGED);
        }

        checkPhaseTransition(dragon, ctx, newHp, dragon.getMaxHealth());
    }

    private static void checkPhaseTransition(EnderDragon dragon, BossContext ctx,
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
                BossManager.setPhase(dragon.getUUID(), newPhase);
                if (i == profile.getPhases().size() - 1) {
                    BossManager.setState(dragon.getUUID(), BossState.ENRAGED);
                } else {
                    BossManager.setState(dragon.getUUID(), BossState.ENGAGED);
                }
                break;
            }
        }
    }

    // ===== REGISTRATION =====

    private static void ensureProfileMapped() {
        if (profileRegistered) return;
        profileRegistered = true;

        BossProfile profile = BossRegistry.get(DRAGON_ID);
        if (profile != null) {
            BossRegistry.register(profile, EntityType.ENDER_DRAGON);
            Duality.LOGGER.debug("DragonBossHandler: registered EntityType.ENDER_DRAGON → '{}'", DRAGON_ID);
        }
    }
}
