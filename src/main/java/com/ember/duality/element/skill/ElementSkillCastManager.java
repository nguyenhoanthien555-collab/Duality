package com.ember.duality.element.skill;

import com.ember.duality.Duality;
import com.ember.duality.element.skill.effect.ParticleEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles ongoing skill cast timers, channeling ticks, interruption on hurt, and cast completion.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ElementSkillCastManager {

    public record ActiveCast(
            @Nonnull LivingEntity caster,
            @Nonnull ElementSkill skill,
            @Nonnull ElementSkillContext context,
            long startTick,
            long endTick
    ) {}

    private static final Map<UUID, ActiveCast> ACTIVE_CASTS = new ConcurrentHashMap<>();

    private ElementSkillCastManager() {}

    public static boolean isCasting(@Nonnull UUID entityUuid) {
        return entityUuid != null && ACTIVE_CASTS.containsKey(entityUuid);
    }

    public static boolean startCast(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        Objects.requireNonNull(skill, "Skill cannot be null");
        Objects.requireNonNull(context, "Context cannot be null");

        LivingEntity caster = context.caster();
        UUID uuid = caster.getUUID();

        if (isCasting(uuid)) {
            return false;
        }

        long now = caster.level().getGameTime();
        long end = now + skill.getCastTimeTicks();
        ActiveCast cast = new ActiveCast(caster, skill, context, now, end);
        ACTIVE_CASTS.put(uuid, cast);
        return true;
    }

    public static void interruptCast(@Nonnull UUID entityUuid, String reason) {
        if (entityUuid == null) return;
        ActiveCast cast = ACTIVE_CASTS.remove(entityUuid);
        if (cast != null) {
            ElementSkillResult result = ElementSkillResult.failure("Interrupted: " + reason);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new ElementSkillEvents.SkillFinishedEvent(cast.skill(), cast.context(), result)
            );
        }
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) return;

        ActiveCast cast = ACTIVE_CASTS.get(entity.getUUID());
        if (cast != null && cast.skill().isInterruptible()) {
            interruptCast(entity.getUUID(), "Damage taken");
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) return;

        UUID uuid = entity.getUUID();
        ActiveCast cast = ACTIVE_CASTS.get(uuid);
        if (cast == null) return;

        long now = entity.level().getGameTime();
        if (now >= cast.endTick()) {
            ACTIVE_CASTS.remove(uuid);
            ElementSkillExecutor.executeCastCompletion(cast.skill(), cast.context());
            return;
        }

        emitChannelTell(cast, entity, now);
    }

    /** Ticks between channel particles. Sparse so a 20-tick channel emits ~5 puffs, not 20. */
    private static final int CHANNEL_TELL_INTERVAL_TICKS = 4;
    /** Radius the gathering ring starts at, in blocks. Contracts toward the caster as the cast completes. */
    private static final double CHANNEL_TELL_START_RADIUS = 1.0;

    /**
     * Charge-up tell emitted while a skill is channeling.
     *
     * <p>Casting previously produced nothing at all until the cast completed, so a 20-tick channel
     * such as Blizzard looked identical to standing still. This emits a single particle per interval
     * on a ring that contracts toward the caster as the cast nears completion — the shrinking radius
     * encodes cast progress, giving both the caster and nearby players a read on timing.
     *
     * <p>One particle per emission, four ticks apart: at most ~5 particles for the longest authored
     * cast. Deliberately below the density of the release flourish so the release still lands as the
     * louder moment.
     */
    private static void emitChannelTell(@Nonnull ActiveCast cast, @Nonnull LivingEntity caster, long now) {
        if (now % CHANNEL_TELL_INTERVAL_TICKS != 0) return;
        if (!(caster.level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) return;

        int total = Math.max(1, cast.skill().getCastTimeTicks());
        double elapsed = now - cast.startTick();
        double progress = Math.min(1.0, Math.max(0.0, elapsed / total));

        // Ring contracts as the cast completes, so the visual resolves inward onto the caster.
        double radius = CHANNEL_TELL_START_RADIUS * (1.0 - progress) + 0.15;
        double angle = progress * Math.PI * 4.0;

        double x = caster.getX() + Math.cos(angle) * radius;
        double y = caster.getY() + caster.getBbHeight() * 0.5;
        double z = caster.getZ() + Math.sin(angle) * radius;

        ParticleEffect.emitBurst(serverLevel, cast.skill().getParticleId(), x, y, z, 1, 0.0, 0.0);
    }

    public static void clearAll() {
        ACTIVE_CASTS.clear();
    }
}
