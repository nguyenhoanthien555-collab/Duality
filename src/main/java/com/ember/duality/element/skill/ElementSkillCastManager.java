package com.ember.duality.element.skill;

import com.ember.duality.Duality;
import com.ember.duality.element.skill.effect.ParticleEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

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
            long endTick,
            @Nonnull AtomicBoolean disturbed
    ) {
        /** A channel that has not been disturbed since it started -- see {@link #isPerfect()}. */
        public ActiveCast(@Nonnull LivingEntity caster, @Nonnull ElementSkill skill,
                          @Nonnull ElementSkillContext context, long startTick, long endTick) {
            this(caster, skill, context, startTick, endTick, new AtomicBoolean(false));
        }

        /**
         * Whether the caster carried this channel from first tick to release untouched.
         *
         * <p>Damage that is too light to interrupt still marks the channel, which is the whole point:
         * an uninterruptible-in-practice hit costs nothing today, so a Perfect Ritual has to be the
         * reward for actually being unharassed rather than for merely surviving.
         */
        public boolean isPerfect() {
            return !disturbed.get();
        }
    }

    private static final Map<UUID, ActiveCast> ACTIVE_CASTS = new ConcurrentHashMap<>();

    private ElementSkillCastManager() {}

    public static boolean isCasting(@Nonnull UUID entityUuid) {
        return entityUuid != null && ACTIVE_CASTS.containsKey(entityUuid);
    }

    /**
     * Whether this entity is currently mid-channel, evicting an entry that can never resolve.
     *
     * <p>Distinct from {@link #isCasting(UUID)} on purpose: with the live caster in hand this can tell
     * a real channel from a stranded one, so a caller using it as a gate cannot lock an entity out of
     * casting forever the way a bare {@code containsKey} would. Every caller that gates on channel
     * state must use this.
     */
    public static boolean isChannelActive(@Nonnull LivingEntity caster) {
        if (caster == null) return false;
        ActiveCast cast = ACTIVE_CASTS.get(caster.getUUID());
        if (cast == null) return false;
        if (!isAbandoned(cast, caster)) return true;
        cancel(caster.getUUID(), "Abandoned channel");
        return false;
    }

    /**
     * Whether this entity's channel, if it has one, may be broken by an outside interrupt.
     *
     * <p>Exists so the player controller can honour {@code isInterruptible} without reaching into the map.
     * The controller's interrupt was dead code until now, and the cast manager's own damage subscriber has
     * always made this check — so waking the controller up without exposing the question would have quietly
     * made every uninterruptible skill interruptible.
     *
     * <p>Deliberately not routed through {@link #isChannelActive}: this answers a question about a skill,
     * and a stranded entry is evicted by the gate the caller uses first. False for an entity with no
     * channel, which reads correctly as "nothing here to interrupt".
     */
    public static boolean isChannelInterruptible(@Nonnull LivingEntity caster) {
        if (caster == null) return false;
        ActiveCast cast = ACTIVE_CASTS.get(caster.getUUID());
        return cast != null && cast.skill().isInterruptible();
    }

    /** Normalized [0..1] progress of the caster's live channel, or 0 when not channeling. */
    public static float getChannelProgress(@Nonnull LivingEntity caster) {
        if (caster == null) return 0.0f;
        ActiveCast cast = ACTIVE_CASTS.get(caster.getUUID());
        if (cast == null || isAbandoned(cast, caster)) return 0.0f;
        long total = Math.max(1L, cast.endTick() - cast.startTick());
        double elapsed = caster.level().getGameTime() - cast.startTick();
        return (float) Math.min(1.0, Math.max(0.0, elapsed / total));
    }

    /** Skill id of the caster's live channel, or null when not channeling. */
    @javax.annotation.Nullable
    public static net.minecraft.resources.ResourceLocation getActiveSkillId(@Nonnull LivingEntity caster) {
        if (caster == null) return null;
        ActiveCast cast = ACTIVE_CASTS.get(caster.getUUID());
        if (cast == null || isAbandoned(cast, caster)) return null;
        return cast.skill().getId();
    }

    public static boolean startCast(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        Objects.requireNonNull(skill, "Skill cannot be null");
        Objects.requireNonNull(context, "Context cannot be null");

        LivingEntity caster = context.caster();
        UUID uuid = caster.getUUID();

        ActiveCast existing = ACTIVE_CASTS.get(uuid);
        if (existing != null) {
            if (!isAbandoned(existing, caster)) {
                return false;
            }
            // Only the tick handler clears a finished cast, so a caster that stops ticking mid-channel
            // -- a player who logs out, an entity that dies or unloads -- leaves an entry nothing will
            // ever remove. The map is keyed by UUID, so that entry survives a relog and keeps
            // isCasting() true for good, refusing this caster every channeled skill for the rest of the
            // server's uptime. Evicting it on the next attempt keeps the repair inside the existing
            // lifecycle rather than adding a logout subscriber. Routed through cancel so the stranded
            // channel's mana comes back with it rather than being silently kept.
            cancel(uuid, "Abandoned channel");
        }

        long now = caster.level().getGameTime();
        // The effective cast time, not the authored one. A Charm above Basic buys its power partly with a
        // wind-up, and it is the only thing that gives most Charm skills any channel at all -- every one of
        // them is authored instant. Asked of the context rather than accepted as a parameter so this and
        // the executor's channel branch cannot answer the question differently and strand a cast that
        // started with a zero-length channel it would never tick out of.
        long end = now + context.scaledCastTimeTicks(skill.getCastTimeTicks(), skill.isInstant());
        ActiveCast cast = new ActiveCast(caster, skill, context, now, end);
        ACTIVE_CASTS.put(uuid, cast);
        return true;
    }

    /**
     * Grace beyond a channel's own end tick before its entry is treated as abandoned rather than
     * in progress. Generous on purpose: a live cast is cleared by the very next tick after
     * {@code endTick}, so anything still present five seconds later is not being ticked at all.
     */
    private static final long ABANDONED_CAST_GRACE_TICKS = 100L;

    /**
     * Whether a recorded cast belongs to a caster that is no longer channeling it.
     *
     * <p>A relog produces a new {@code ServerPlayer} for the same UUID, so an identity mismatch is by
     * itself proof the recorded cast can never complete.
     */
    private static boolean isAbandoned(@Nonnull ActiveCast cast, @Nonnull LivingEntity freshCaster) {
        LivingEntity previous = cast.caster();
        if (previous != freshCaster || previous.isRemoved() || !previous.isAlive()) {
            return true;
        }
        return freshCaster.level().getGameTime() > cast.endTick() + ABANDONED_CAST_GRACE_TICKS;
    }

    /**
     * Tears down a channel because something outside it said so.
     *
     * @return true when a channel was actually removed, so a caller can tell an interrupt that landed from
     *         one aimed at an entity that was not channeling
     */
    public static boolean interruptCast(@Nonnull UUID entityUuid, String reason) {
        return cancel(entityUuid, "Interrupted: " + reason);
    }

    /**
     * The one way a channel ends without resolving: evict it, refund it, and announce the cancellation.
     *
     * <p>Every terminal non-release path funnels through here — damage interruption, caster death or
     * removal, and the lazy eviction of a channel whose caster stopped ticking. Keeping them in one
     * method is what makes the resource policy checkable: the {@code remove} is the single atomic gate,
     * so the refund and the {@code SkillFinishedEvent} that collapses the circle each happen exactly
     * once per channel no matter how many paths fire for it.
     *
     * <p>The failing result is what drives {@code SpellCircleController} to dispatch {@code CANCELLED}
     * rather than {@code RELEASE}, so the circle collapses instead of discharging. No cooldown is
     * touched: cooldown is set by {@code ElementSkillExecutor} at resolution only, and a channel that
     * ends here never resolved, so there is nothing to clear.
     *
     * <p>The caster's own cast state is reconciled last, after the refund, because that reset is also what
     * lets them cast again — releasing the lock before the mana is back would open a window in which the
     * player could be told they cannot afford a skill they have just been refunded for.
     */
    private static boolean cancel(@Nonnull UUID entityUuid, @Nonnull String reason) {
        if (entityUuid == null) return false;
        ActiveCast cast = ACTIVE_CASTS.remove(entityUuid);
        if (cast == null) return false;

        com.ember.duality.element.skill.controller.PlayerSkillController.refundChannelCost(
                cast.caster(), cast.skill(), reason);

        if (cast.skill().getId().getPath().endsWith("_ritual") && reason.startsWith("Interrupted:")) {
            triggerRitualInterruptBacklash(cast);
        }

        ElementSkillResult result = ElementSkillResult.failure(reason);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new ElementSkillEvents.SkillFinishedEvent(cast.skill(), cast.context(), result)
        );
        com.ember.duality.element.skill.controller.PlayerSkillController.onChannelEnded(cast.caster());
        return true;
    }

    /**
     * Damage below this breaks concentration but not the channel.
     *
     * <p>Matches the threshold the player controller has always used for its own interrupt so the two
     * stop contradicting each other: before this, a single point of chip damage silently killed a
     * channel while leaving the player's visible cast state untouched, which made a long Ritual channel
     * impossible to hold anywhere near a mob. Lighter hits still cost the Perfect Ritual bonus.
     */
    private static final float CHANNEL_BREAK_DAMAGE = 4.0f;

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDamage(net.minecraftforge.event.entity.living.LivingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) return;

        ActiveCast cast = ACTIVE_CASTS.get(entity.getUUID());
        if (cast == null) return;

        // Post-armor damage: tiny chip hits through strong armor never shatter a 4s Ritual!
        cast.disturbed().set(true);

        if (cast.skill().isInterruptible() && event.getAmount() > CHANNEL_BREAK_DAMAGE) {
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

        // Checked before completion on purpose: a caster that died on the tick its channel came due
        // must cancel, not release. Without this ordering a dying player still discharges a Ritual.
        if (isAbandoned(cast, entity)) {
            cancel(uuid, "Channel abandoned");
            return;
        }

        long now = entity.level().getGameTime();
        if (now >= cast.endTick()) {
            ACTIVE_CASTS.remove(uuid);
            ElementSkillResult result = ElementSkillExecutor.executeCastCompletion(
                    cast.skill(), completionContext(cast));
            // A release that fails fatally spent mana on nothing, and the executor only sets a cooldown
            // on success, so the channel's cost is refunded here to keep "no resolution, no cost".
            if (result == null || !result.success()) {
                com.ember.duality.element.skill.controller.PlayerSkillController.refundChannelCost(
                        cast.caster(), cast.skill(), "Release failed");
            }
            // Last, and on both outcomes: the caster is no longer channeling either way, and a cast state
            // left on CASTING would refuse them every subsequent cast. Ordered after the refund for the
            // reason given on cancel(), and after the resolution so that nothing the spell itself does can
            // observe the caster as already free.
            com.ember.duality.element.skill.controller.PlayerSkillController.onChannelEnded(cast.caster());
            return;
        }

        if (cast.skill().getId().getPath().endsWith("_ritual") && now % 10 == 0) {
            entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN,
                    14, 0, true, false, false));
        }

        emitChannelTell(cast, entity, now);
    }

    /** Bonus elemental intensity a perfect channel adds on release. */
    private static final int PERFECT_CHANNEL_INTENSITY_BONUS = 1;
    /** Bonus elemental duration a perfect channel adds on release. */
    private static final double PERFECT_CHANNEL_DURATION_MULTIPLIER = 1.25;

    /**
     * The context the release runs with, carrying the perfect-channel reward when one was earned.
     *
     * <p>Deliberately expressed as extra <em>elemental</em> pressure rather than extra damage: a longer,
     * deeper application feeds the existing reaction rules, so a perfect Ritual reads as a better-formed
     * spell instead of a bigger number, and the bonus stays inside the one system that already scales
     * applications. Charms contribute their own bonus through the same two fields, so this reads the
     * current values and adds to them — {@code withElementalApplication} overwrites, and dropping a
     * charm's contribution here would make a perfect cast weaker than an ordinary one.
     */
    @Nonnull
    private static ElementSkillContext completionContext(@Nonnull ActiveCast cast) {
        if (!cast.isPerfect()) return cast.context();
        ElementSkillContext context = cast.context();
        return context.withElementalApplication(
                context.getApplicationIntensityBonus() + PERFECT_CHANNEL_INTENSITY_BONUS,
                context.getApplicationDurationMultiplier() * PERFECT_CHANNEL_DURATION_MULTIPLIER);
    }

    /** Ticks between channel particles. Sparse so a 20-tick channel emits ~5 puffs, not 20. */
    private static final int CHANNEL_TELL_INTERVAL_TICKS = 4;
    /** Radius the gathering ring starts at, in blocks. Contracts toward the caster as the cast completes. */
    private static final double CHANNEL_TELL_START_RADIUS = 1.0;
    /** How far above the ground a ground-anchored tell sits, in blocks: clear of the surface, still on it. */
    private static final double CHANNEL_TELL_GROUND_LIFT = 0.1;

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
     *
     * <p>The ring gathers around the cast's anchor when the circle is on the ground, not around the
     * caster. A Ritual aimed at ground twelve blocks away was gathering its charge particles at the
     * caster's waist while its circle burned on the ground it was actually about to hit, so the one
     * cue that tells a bystander where to step was pointing at the wrong place for the entire channel.
     */
    private static void emitChannelTell(@Nonnull ActiveCast cast, @Nonnull LivingEntity caster, long now) {
        if (now % CHANNEL_TELL_INTERVAL_TICKS != 0) return;
        if (!(caster.level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) return;

        // Measured from the channel's own recorded span, not from the skill's authored cast time. The two
        // diverge the moment a Charm above Basic adds a wind-up: an authored-instant skill channeling for
        // eight ticks would divide its elapsed time by one, so the ring would finish contracting on the
        // first tick and then sit at the centre for the rest of the cast, telegraphing a release that had
        // not happened.
        long total = Math.max(1L, cast.endTick() - cast.startTick());
        double elapsed = now - cast.startTick();
        double progress = Math.min(1.0, Math.max(0.0, elapsed / total));

        com.ember.duality.element.skill.circle.SpellCircleAnchor anchor = cast.context().getCircleAnchor();
        boolean grounded = anchor != null && anchor.plane().isGround();

        // A ground circle's tell contracts from its own rim, so the gathering reads as the whole
        // footprint drawing inward. An upright circle has no footprint, so it keeps the arm's-length ring.
        double startRadius = grounded
                ? Math.max(CHANNEL_TELL_START_RADIUS, anchor.radius())
                : CHANNEL_TELL_START_RADIUS;

        // Ring contracts as the cast completes, so the visual resolves inward onto the centre.
        double radius = startRadius * (1.0 - progress) + 0.15;
        double angle = progress * Math.PI * 4.0;

        double x;
        double y;
        double z;
        if (grounded) {
            net.minecraft.world.phys.Vec3 centre = anchor.position();
            x = centre.x + Math.cos(angle) * radius;
            y = centre.y + CHANNEL_TELL_GROUND_LIFT;
            z = centre.z + Math.sin(angle) * radius;
        } else {
            x = caster.getX() + Math.cos(angle) * radius;
            y = caster.getY() + caster.getBbHeight() * 0.5;
            z = caster.getZ() + Math.sin(angle) * radius;
        }

        ParticleEffect.emitBurst(serverLevel, cast.skill().getParticleId(), x, y, z, 1, 0.0, 0.0);
    }

    /** Non-griefing magic backlash burst when a Ritual channel is broken by damage. */
    private static void triggerRitualInterruptBacklash(@Nonnull ActiveCast cast) {
        LivingEntity caster = cast.caster();
        if (!(caster.level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }
        double cx = caster.getX();
        double cy = caster.getY() + caster.getBbHeight() * 0.5;
        double cz = caster.getZ();

        // Mild non-lethal recoil on caster (never kills).
        if (caster.isAlive() && caster.getHealth() > 2.5F) {
            float recoil = Math.min(2.0F, Math.max(0.0F, caster.getHealth() - 2.0F));
            if (recoil > 0.0F) {
                caster.setHealth(caster.getHealth() - recoil);
            }
        }

        // Non-griefing radial shockwave damaging & pushing back nearby hostile mobs only.
        net.minecraft.world.phys.AABB box = caster.getBoundingBox().inflate(4.5, 2.5, 4.5);
        for (LivingEntity target : serverLevel.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != caster && e.isAlive()
                        && (caster instanceof net.minecraft.world.entity.player.Player p
                            ? com.ember.duality.item.WeaponTargeting.isHostile(p, e)
                            : e instanceof net.minecraft.world.entity.monster.Enemy))) {
            if (target.distanceToSqr(caster) > 4.5 * 4.5) continue;
            net.minecraft.world.damagesource.DamageSource src = serverLevel.damageSources().indirectMagic(null, caster);
            com.ember.duality.item.DualityDamageTypes.through(target, src, 4.0F);
            double dx = target.getX() - cx;
            double dz = target.getZ() - cz;
            double len = Math.max(0.001, Math.hypot(dx, dz));
            target.push((dx / len) * 0.70, 0.25, (dz / len) * 0.70);
            target.hurtMarked = true;
        }

        serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION,
                cx, cy, cz, 2, 0.4, 0.3, 0.4, 0.0);
        serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANTED_HIT,
                cx, cy, cz, 10, 0.9, 0.6, 0.9, 0.18);
        serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME,
                cx, cy, cz, 10, 0.8, 0.4, 0.8, 0.12);
        serverLevel.playSound(null, cx, cy, cz,
                com.ember.duality.registry.ModSounds.ELEMENT_RITUAL_BACKLASH.get(),
                net.minecraft.sounds.SoundSource.PLAYERS, 0.90F, 1.0F);
    }

    public static void clearAll() {
        ACTIVE_CASTS.clear();
    }

    @SubscribeEvent
    public static void onLivingDeath(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if (event.getEntity() == null || event.getEntity().level().isClientSide()) return;
        cancel(event.getEntity().getUUID(), "Caster died");
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(net.minecraftforge.event.entity.EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (event.getEntity() instanceof LivingEntity entity) {
            cancel(entity.getUUID(), "Caster left level");
        }
    }

    @SubscribeEvent
    public static void onServerStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        clearAll();
    }
}
