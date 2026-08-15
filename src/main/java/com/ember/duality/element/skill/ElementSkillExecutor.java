package com.ember.duality.element.skill;

import com.ember.duality.element.debug.ElementDebugManager;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.circle.SpellCircleController;
import com.ember.duality.element.skill.effect.ParticleEffect;
import com.ember.duality.element.skill.effect.SkillEffect;
import com.ember.duality.element.skill.effect.SkillExecutionReport;
import com.ember.duality.element.skill.effect.SpawnProjectileEffect;
import com.ember.duality.element.skill.field.SkillFieldManager;
import com.ember.duality.element.skill.target.SkillTargetSelector;
import com.ember.duality.element.skill.target.TargetMode;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Objects;

/**
 * Server-authoritative skill execution engine resolving targets via {@link SkillTargetSelector}
 * and running effects through {@link com.ember.duality.element.skill.effect.SkillEffectPipeline}.
 */
public final class ElementSkillExecutor {

    private ElementSkillExecutor() {}

    @Nonnull
    public static ElementSkillResult executeSkill(@Nonnull ResourceLocation skillId, @Nonnull ElementSkillContext context) {
        Objects.requireNonNull(skillId, "Skill ID cannot be null");
        Objects.requireNonNull(context, "ElementSkillContext cannot be null");

        LivingEntity caster = context.caster();
        if (caster == null || !caster.isAlive() || context.level().isClientSide()) {
            return ElementSkillResult.failure("Invalid caster or client-side execution.");
        }

        // Safeguard: Verify caster is permitted to use elemental skills
        if (!ElementSkillUser.isSkillUser(caster)) {
            ElementSkillUser.logBlockedAttempt(caster, "Attempted to execute skill: " + skillId);
            return ElementSkillResult.failure("Entity is not permitted to cast elemental skills: " + caster.getName().getString());
        }

        ElementSkill skill = ElementSkillRegistry.lookup(skillId);
        if (skill == null) {
            return ElementSkillResult.failure("Skill not registered: " + skillId);
        }

        // Validate Cooldown
        if (ElementSkillCooldownManager.isOnCooldown(caster, skillId)) {
            long remainingTicks = ElementSkillCooldownManager.getRemainingCooldownTicks(caster, skillId);
            return ElementSkillResult.failure("Skill on cooldown for " + remainingTicks + " ticks.");
        }

        // One cast at a time. A channel is a commitment, and without this an instant skill fired
        // mid-channel resolved normally while the channel kept running -- two spells from one caster
        // for one cast's worth of commitment. Asking the cast manager rather than reading the map
        // directly is what keeps the Phase 1 stale-entry repair in one place: a channel whose caster
        // stopped ticking is evicted by this call instead of blocking the caster forever.
        if (ElementSkillCastManager.isChannelActive(caster)) {
            return ElementSkillResult.failure("Already channeling another skill.");
        }

        // Pre-Cast Event
        ElementSkillEvents.SkillPreCastEvent preCastEvent = new ElementSkillEvents.SkillPreCastEvent(skill, context);
        if (MinecraftForge.EVENT_BUS.post(preCastEvent)) {
            return ElementSkillResult.failure("Skill cast canceled by event listener.");
        }

        // Lock where this cast's spell circle sits before anything else runs, so the telegraph, the
        // AREA target box and the release visual all refer to one server-resolved position.
        ElementSkillContext castContext = SpellCircleController.anchor(skill, context);

        // Handle Cast Channeling
        if (!skill.isInstant() && skill.getCastTimeTicks() > 0) {
            boolean started = ElementSkillCastManager.startCast(skill, castContext);
            if (started) {
                SpellCircleController.onChargeStarted(skill, castContext);
                emitChargeOpening(skill, castContext);
                return ElementSkillResult.success(0.0, false, List.of(), 0L);
            }
            // A channel that cannot be started is a failed cast, not an instant one. Falling through
            // here would let a caster already mid-channel resolve a second channeled skill with no
            // cast time at all -- reachable as soon as two channeled skills are castable at once,
            // which the two Element Charm slots are. Failing instead lets the caller refund.
            return ElementSkillResult.failure("Already channeling another skill.");
        }

        return executeInstantSkill(skill, castContext);
    }

    @Nonnull
    public static ElementSkillResult executeInstantSkill(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        long startNanos = System.nanoTime();
        LivingEntity caster = context.caster();

        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.SKILL_PIPELINE)) {

            // Fire Cast Event
            ElementSkillEvents.SkillCastEvent castEvent = new ElementSkillEvents.SkillCastEvent(skill, context);
            MinecraftForge.EVENT_BUS.post(castEvent);

            emitCastFlourish(skill, context);

            // PROJECTILE skills cast without a resolved target are launch-phase only:
            // run just the spawn steps here; damage/element effects execute on impact
            // via ProjectileCollisionHandler with the real victim as target.
            if (skill.getTargetMode() == TargetMode.PROJECTILE && context.target() == null) {
                int spawned = 0;
                for (SkillEffect effect : skill.getPipeline().getEffects()) {
                    if (effect instanceof SpawnProjectileEffect spawn && spawn.execute(context, skill, caster)) {
                        spawned++;
                    }
                }

                long launchNanos = System.nanoTime() - startNanos;
                ElementSkillResult launchResult = spawned > 0
                        ? ElementSkillResult.success(0.0, true, List.of(), launchNanos)
                        : ElementSkillResult.failure("No projectile spawned for " + skill.getId());

                if (launchResult.success() && skill.getCooldownTicks() > 0) {
                    ElementSkillCooldownManager.setCooldown(caster, skill, skill.getCooldownTicks());
                }

                ElementSkillEvents.SkillFinishedEvent launchFinished =
                        new ElementSkillEvents.SkillFinishedEvent(skill, context, launchResult);
                MinecraftForge.EVENT_BUS.post(launchFinished);

                ElementDebugManager.recordTraceStage(
                        caster.getUUID(),
                        "Skill Pipeline",
                        "Launched " + spawned + " projectile(s) for skill " + skill.getId(),
                        launchNanos
                );

                return launchResult;
            }

            // Part 5 — Target Selection
            List<LivingEntity> targets = SkillTargetSelector.selectTargets(skill.getTargetMode(), skill, context);

            // Fire Hit Event
            ElementSkillEvents.SkillHitEvent hitEvent = new ElementSkillEvents.SkillHitEvent(skill, context, targets, skill.getBaseDamage());
            MinecraftForge.EVENT_BUS.post(hitEvent);

            // Part 4 — Skill Effect Pipeline Execution
            SkillExecutionReport report = skill.getPipeline().execute(context, skill, targets);

            long durationNanos = System.nanoTime() - startNanos;

            ElementSkillResult result = report.fatalFailure()
                    ? ElementSkillResult.failure("Pipeline failed fatally: " + report.warnings())
                    : ElementSkillResult.success(
                    skill.getBaseDamage(),
                    report.successfulEffects() > 0,
                    report.affectedTargets(),
                    durationNanos
            );

            if (result.success() && skill.getCooldownTicks() > 0) {
                ElementSkillCooldownManager.setCooldown(caster, skill, skill.getCooldownTicks());
            }

            // The sustained stage of a multi-stage skill, registered once per cast and independently of
            // how many targets the release found -- a field is a property of the ground, not of a victim,
            // so it must not sit inside the per-target pipeline loop. Mirrors the projectile-launch
            // branch above, which is the existing precedent for a cast-scoped step out here.
            if (result.success() && skill.hasField()) {
                SkillFieldManager.register(skill, context);
            }

            // Fire Finished Event
            ElementSkillEvents.SkillFinishedEvent finishedEvent = new ElementSkillEvents.SkillFinishedEvent(skill, context, result);
            MinecraftForge.EVENT_BUS.post(finishedEvent);

            ElementDebugManager.recordTraceStage(
                    caster.getUUID(),
                    "Skill Pipeline",
                    "Executed skill " + skill.getId() + " on " + report.affectedTargets().size() + " targets",
                    durationNanos
            );

            return result;
        }
    }

    /**
     * Alias method for cast completion callback from {@link ElementSkillCastManager}.
     */
    public static ElementSkillResult executeCastCompletion(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        return executeInstantSkill(skill, context);
    }

    /**
     * Whether this skill resolves on the same tick it is cast, with no channel in between.
     *
     * <p>Mirrors the channel test in {@link #executeSkill} exactly. A skill flagged instant, and one
     * with no authored cast time, both reach {@code executeInstantSkill} without ever passing through
     * {@code ElementSkillCastManager}, so they are the only casts whose build-up has not already been
     * announced by the time the release flourish runs.
     */
    private static boolean isInstantCast(@Nonnull ElementSkill skill) {
        return skill.isInstant() || skill.getCastTimeTicks() <= 0;
    }

    /**
     * Presentation raised the moment a channel opens, at the place the channel is aimed at.
     *
     * <p>The four-stage client cast animation used to be triggered from the release flourish, which meant
     * a twenty-tick Ritual channel showed nothing at all while it charged and then played its entire
     * build-up after the spell had already gone off. Started here it covers the channel it describes.
     *
     * <p>A cast anchored on distant ground gets no entity-anchored animation: for those the circle
     * itself, painted on the ground by {@code SpellCircleController}, is the telegraph, and stacking a
     * caster-follows animation on top would put the same spell's build-up in two places at once.
     * Self-centred ground casts keep it, because for them the caster is where the circle is.
     */
    private static void emitChargeOpening(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        if (!(context.level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) return;

        LivingEntity caster = context.caster();
        if (caster == null) return;

        com.ember.duality.element.skill.circle.SpellCircleAnchor anchor = context.getCircleAnchor();
        boolean distantGround = anchor != null
                && anchor.plane() == com.ember.duality.element.skill.circle.SpellCirclePlane.GROUND_AIM;

        if (!distantGround) {
            com.ember.duality.element.network.ElementNetwork.sendTrackingAndSelf(
                    caster,
                    new com.ember.duality.element.network.S2CSpellCastVFXPacket(
                            caster.getId(),
                            skill.getElementId(),
                            skill.getId()
                    )
            );
        }

        // No authored fallback here on purpose: a skill's single sound_id is its release, and playing it
        // at charge time as well would double every Basic Charm's voice. A tier without a charge chord
        // simply opens quietly, exactly as it always has.
        Vec3 chargeOrigin = anchor != null && anchor.plane().isGround()
                ? anchor.position()
                : caster.getEyePosition();
        com.ember.duality.element.skill.audio.SpellAudio.playCharge(serverLevel, chargeOrigin, skill);
    }

    /** Particles in the release flourish. Small: this reads as a gesture, not a smoke screen. */
    private static final int CAST_FLOURISH_PARTICLES = 7;
    /** Radius of the flourish ring, in blocks. Sits at arm's length so it never covers the crosshair. */
    private static final double CAST_FLOURISH_RADIUS = 0.55;
    /** Cast audio stays below vanilla combat so repeated casting does not fatigue. */
    private static final float CAST_SOUND_VOLUME = 0.5f;
    /** Points in a ground circle's release ring. Enough to read as a circle, few enough to see through. */
    private static final int GROUND_FLOURISH_PARTICLES = 12;
    /** How far above the ground the release ring sits, in blocks. Matches the circle's own render lift. */
    private static final double GROUND_FLOURISH_LIFT = 0.1;

    /**
     * Presentation raised at the moment a skill resolves, before any effect runs.
     *
     * <p>This is the only place the skill's authored {@code particle_id} and {@code sound_id} reach
     * the world on cast. The effect pipeline emits particles at <em>targets</em>, and the projectile
     * launch branch below runs spawn steps only — so without this, every projectile skill launched
     * with no visual and no audio at the caster, which is what made casting feel inert.
     *
     * <p>Where it happens is decided by the anchor, not by the caster. A ground-anchored cast — every
     * Ritual, and the area Sigils — used to ring the caster's chest and play its sound at the caster's
     * feet while its damage landed at a circle up to sixteen blocks away: the telegraph said one place
     * and the spell happened in another. Ground casts now flourish and sound at {@code anchor.position()}
     * and send the positional impact packet there. Upright casts keep the chest gesture and the
     * entity-anchored cast packet, because an upright circle telegraphs the caster, not a place.
     */
    private static void emitCastFlourish(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        if (!(context.level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) return;

        LivingEntity caster = context.caster();
        if (caster == null) return;

        com.ember.duality.element.skill.circle.SpellCircleAnchor anchor = context.getCircleAnchor();
        boolean grounded = anchor != null && anchor.plane().isGround();
        Vec3 soundOrigin;

        if (grounded) {
            Vec3 centre = anchor.position();
            soundOrigin = centre;

            // The existing positional impact packet, not a new one: it already carries a world point plus
            // the element and skill, and the client already renders a layered impact from it.
            com.ember.duality.element.network.ElementNetwork.sendTrackingAndSelf(
                    caster,
                    new com.ember.duality.element.network.S2CSpellImpactVFXPacket(
                            centre.x, centre.y, centre.z, skill.getElementId(), skill.getId()
                    )
            );

            emitGroundFlourish(serverLevel, skill, centre, anchor.radius());
        } else {
            soundOrigin = caster.position();

            // Dispatch element-specific Spell VFX packet to tracking clients + self. Only for a cast that
            // resolves the instant it is made: a channelled skill had this sent at charge time, where the
            // four-stage build-up belongs, and sending it again here would replay the whole build-up
            // after the spell had already landed.
            if (isInstantCast(skill)) {
                com.ember.duality.element.network.ElementNetwork.sendTrackingAndSelf(
                        caster,
                        new com.ember.duality.element.network.S2CSpellCastVFXPacket(
                                caster.getId(),
                                skill.getElementId(),
                                skill.getId()
                        )
                );
            }

            emitGestureFlourish(serverLevel, skill, caster);
        }

        // The layered elemental chord first; the authored single sound only when this tier has no voice,
        // which is every Basic Charm. Either way it plays at the anchor rather than at the caster.
        if (!com.ember.duality.element.skill.audio.SpellAudio.playRelease(serverLevel, soundOrigin, skill)
                && skill.getSoundId() != null) {
            SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(skill.getSoundId());
            if (sound != null) {
                serverLevel.playSound(null, soundOrigin.x, soundOrigin.y, soundOrigin.z, sound,
                        SoundSource.PLAYERS, CAST_SOUND_VOLUME, 1.0f);
            }
        }
    }

    /**
     * A flat ring on the ground at the circle's rim, marking the footprint the spell just hit.
     *
     * <p>Drawn at the anchor's own radius rather than the authored one for the same reason AREA
     * targeting reads it there: the anchor is the clamped, drawn, hit-defining size, so the ring lands
     * exactly on the edge of the area that took damage.
     */
    private static void emitGroundFlourish(@Nonnull net.minecraft.server.level.ServerLevel serverLevel,
                                           @Nonnull ElementSkill skill, @Nonnull Vec3 centre, double radius) {
        double r = radius > 0.0 ? radius : CAST_FLOURISH_RADIUS;
        for (int i = 0; i < GROUND_FLOURISH_PARTICLES; i++) {
            double angle = (Math.PI * 2.0 * i) / GROUND_FLOURISH_PARTICLES;
            ParticleEffect.emitBurst(serverLevel, skill.getParticleId(),
                    centre.x + Math.cos(angle) * r,
                    centre.y + GROUND_FLOURISH_LIFT,
                    centre.z + Math.sin(angle) * r,
                    1, 0.0, 0.0);
        }
    }

    /**
     * A ring in front of the caster's chest for casts whose circle stands upright in front of them.
     *
     * <p>Emitted as a ring rather than a centred blob: a ring reads as a deliberate cast gesture at a
     * glance and leaves the sightline down the crosshair clear.
     */
    private static void emitGestureFlourish(@Nonnull net.minecraft.server.level.ServerLevel serverLevel,
                                            @Nonnull ElementSkill skill, @Nonnull LivingEntity caster) {
        Vec3 look = caster.getLookAngle();
        Vec3 origin = caster.position()
                .add(0.0, caster.getBbHeight() * 0.6, 0.0)
                .add(look.scale(0.6));

        // Ring lies in the plane facing the caster's aim, so it is legible from behind the player.
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() < 1.0e-4) right = new Vec3(1.0, 0.0, 0.0);
        right = right.normalize();
        Vec3 up = right.cross(look).normalize();

        for (int i = 0; i < CAST_FLOURISH_PARTICLES; i++) {
            double angle = (Math.PI * 2.0 * i) / CAST_FLOURISH_PARTICLES;
            Vec3 offset = right.scale(Math.cos(angle) * CAST_FLOURISH_RADIUS)
                    .add(up.scale(Math.sin(angle) * CAST_FLOURISH_RADIUS));
            ParticleEffect.emitBurst(serverLevel, skill.getParticleId(),
                    origin.x + offset.x, origin.y + offset.y, origin.z + offset.z,
                    1, 0.0, 0.0);
        }
    }
}
