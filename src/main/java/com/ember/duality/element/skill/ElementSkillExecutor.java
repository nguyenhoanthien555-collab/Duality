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

        // Safeguard: Verify caster is permitted to use elemental skills.
        // Two permissions, checked as alternatives: the player gate, unchanged, and the Elemental Monster
        // gate, which only an Epic or Legendary monster carrying the spellcaster flag can pass. Anything
        // that is neither still lands in logBlockedAttempt exactly as before.
        if (!ElementSkillUser.isSkillUser(caster) && !ElementSkillUser.isMonsterSkillUser(caster)) {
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
        //
        // The test is the effective cast time, not the authored one. A Charm above Basic adds a wind-up to
        // a skill the datapack flagged instant, and reading the authored flag here would send that cast
        // straight to instant resolution -- the tier would charge more mana for a wind-up that never
        // happened. ElementSkillContext.scaledCastTimeTicks is the single authority on the question, and
        // ElementSkillCastManager.startCast asks it again for the same answer rather than being handed a
        // number that could disagree with this branch.
        if (castContext.scaledCastTimeTicks(skill.getCastTimeTicks(), skill.isInstant()) > 0) {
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
                    ElementSkillCooldownManager.setCooldown(caster, skill,
                            context.scaledCooldownTicks(skill.getCooldownTicks()));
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
            //
            // A radial release also records the footprint it resolved as, so DamageEffect can fall off
            // across it instead of dealing full damage to everything inside the disc. Stamped from the
            // selector's own helpers rather than from the skill's authored radius: the anchor clamps what a
            // datapack asked for, and the two must agree or a victim at the rim measures past the rim.
            //
            // The stamp lives on this local and not on `context`, which is what SkillFieldManager is
            // registered with below. That is what keeps a lingering field pulsing evenly: a field is a
            // volume you are standing in, where a blast is one thing propagating out from a point.
            ElementSkillContext resolved = skill.getTargetMode() == TargetMode.AREA
                    ? context.withRadialFalloff(
                            SkillTargetSelector.resolveAreaOrigin(skill, context),
                            SkillTargetSelector.resolveAreaRadius(skill, context))
                    : context;

            List<LivingEntity> targets = SkillTargetSelector.selectTargets(skill.getTargetMode(), skill, resolved);

            // Fire Hit Event
            ElementSkillEvents.SkillHitEvent hitEvent = new ElementSkillEvents.SkillHitEvent(skill, context, targets, skill.getBaseDamage());
            MinecraftForge.EVENT_BUS.post(hitEvent);

            // Part 4 — Skill Effect Pipeline Execution
            SkillExecutionReport report = skill.getPipeline().execute(resolved, skill, targets);

            long durationNanos = System.nanoTime() - startNanos;

            ElementSkillResult result = report.fatalFailure()
                    ? ElementSkillResult.failure("Pipeline failed fatally: " + report.warnings())
                    : ElementSkillResult.success(
                    skill.getBaseDamage(),
                    report.successfulEffects() > 0,
                    report.affectedTargets(),
                    durationNanos
            );

            // Charm-scaled, and scaled here rather than at the cast input because this is the one place
            // both cast shapes converge: executeCastCompletion delegates straight to this method, so a
            // channelled Ritual's cooldown is discounted on the tick it resolves and an interrupted
            // channel never reaches a cooldown to discount.
            if (result.success() && skill.getCooldownTicks() > 0) {
                ElementSkillCooldownManager.setCooldown(caster, skill,
                        context.scaledCooldownTicks(skill.getCooldownTicks()));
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
     * <p>Mirrors the channel test in {@link #executeSkill} exactly, which is why it takes the context and
     * not the skill alone: the question is about this <em>cast</em>, not about the authoring. A fireball is
     * instant off a Basic Charm and channels for eight ticks off an Advanced one, and answering from
     * {@code skill.isInstant()} would tell the release flourish that the Advanced cast never had a
     * build-up — replaying the whole four-stage animation after the spell had already landed.
     *
     * <p>Correct on the completion path for free: {@code executeCastCompletion} resolves with the very
     * context the channel was opened on, so the stamp that routed the cast into a channel is still there to
     * say the build-up has been shown.
     */
    private static boolean isInstantCast(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        return context.scaledCastTimeTicks(skill.getCastTimeTicks(), skill.isInstant()) <= 0;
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

    /** Particles in the release flourish at the bottom rung. Small: this reads as a gesture, not a smoke screen. */
    private static final int CAST_FLOURISH_PARTICLES = 7;
    /** Radius of the flourish ring, in blocks. Sits at arm's length so it never covers the crosshair. */
    private static final double CAST_FLOURISH_RADIUS = 0.55;
    /** Cast audio stays below vanilla combat so repeated casting does not fatigue. */
    private static final float CAST_SOUND_VOLUME = 0.5f;
    /** Points in a ground circle's release ring at the bottom rung. Reads as a circle, still see-through. */
    private static final int GROUND_FLOURISH_PARTICLES = 12;
    /** How far above the ground the release ring sits, in blocks. Matches the circle's own render lift. */
    private static final double GROUND_FLOURISH_LIFT = 0.1;

    // How a Charm's rung reads and sounds. Every constant above is the BASIC figure and every step below
    // is per rung above it, so a Masterwork cast is the same gesture performed harder rather than a
    // different gesture: four dimensions the player can feel without a tooltip.
    //
    // Presentation only. None of this touches damage, cooldown, mana or application -- those move on
    // ElementCharmTier, and duplicating them here would let a retune of the look silently retune the
    // balance. The steps are small on purpose: five rungs have to stay distinguishable from each other
    // while the top rung stays inside the budget the constants above were chosen for. That budget is why
    // the ground ring's radius is not scaled -- it is drawn on the edge of the area that actually took
    // damage, so widening it for a higher rung would draw a lie.

    /** Extra gesture-ring particles per rung: 7 at BASIC through 15 at MASTERWORK. */
    private static final int FLOURISH_PARTICLES_PER_RUNG = 2;
    /** Extra ground-ring points per rung: 12 at BASIC through 24 at MASTERWORK. */
    private static final int GROUND_PARTICLES_PER_RUNG = 3;
    /** Gesture ring growth per rung, in blocks: 0.55 through 0.75, still short of the crosshair. */
    private static final double FLOURISH_RADIUS_PER_RUNG = 0.05;
    /** Volume growth per rung: 0.50 through 0.74, still under vanilla combat's 1.0. */
    private static final float CAST_VOLUME_PER_RUNG = 0.06f;
    /** Pitch drop per rung: 1.00 through 0.84. Down, not up -- a deeper voice reads as a heavier cast. */
    private static final float CAST_PITCH_PER_RUNG = 0.04f;
    /** Floor on the scaled pitch, so a future sixth rung cannot drop the chord into a growl. */
    private static final float MIN_CAST_PITCH = 0.7f;

    /** Rungs above BASIC for this cast: 0 for a Basic Charm and for every cast carrying no Charm at all. */
    private static int rungsAboveBasic(@Nonnull ElementSkillContext context) {
        return Math.max(0, context.getCharmRung() - 1);
    }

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

            emitGroundFlourish(serverLevel, skill, centre, anchor.radius(), rungsAboveBasic(context));
        } else {
            soundOrigin = caster.position();

            // Dispatch element-specific Spell VFX packet to tracking clients + self. Only for a cast that
            // resolves the instant it is made: a channelled skill had this sent at charge time, where the
            // four-stage build-up belongs, and sending it again here would replay the whole build-up
            // after the spell had already landed.
            if (isInstantCast(skill, context)) {
                com.ember.duality.element.network.ElementNetwork.sendTrackingAndSelf(
                        caster,
                        new com.ember.duality.element.network.S2CSpellCastVFXPacket(
                                caster.getId(),
                                skill.getElementId(),
                                skill.getId()
                        )
                );
            }

            emitGestureFlourish(serverLevel, skill, caster, rungsAboveBasic(context));
        }

        // The layered elemental chord first; the authored single sound only when this tier has no voice,
        // which is every Basic Charm. Either way it plays at the anchor rather than at the caster.
        //
        // The rung reaches audio only on this fallback branch, and that is where it belongs rather than a
        // coincidence: SpellAudio composes chords for the SIGIL and RITUAL tiers and returns false for
        // CHARM, so every Charm cast of every rung arrives here. Scaling the chord branch instead would
        // change how Sigils and Rituals sound, which no Charm upgrade should be able to do.
        if (!com.ember.duality.element.skill.audio.SpellAudio.playRelease(serverLevel, soundOrigin, skill)
                && skill.getSoundId() != null) {
            SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(skill.getSoundId());
            if (sound != null) {
                int rungs = rungsAboveBasic(context);
                float volume = Math.min(1.0f, CAST_SOUND_VOLUME + CAST_VOLUME_PER_RUNG * rungs);
                float pitch = Math.max(MIN_CAST_PITCH, 1.0f - CAST_PITCH_PER_RUNG * rungs);
                serverLevel.playSound(null, soundOrigin.x, soundOrigin.y, soundOrigin.z, sound,
                        SoundSource.PLAYERS, volume, pitch);
            }
        }
    }

    /**
     * A flat ring on the ground at the circle's rim, marking the footprint the spell just hit.
     *
     * <p>Drawn at the anchor's own radius rather than the authored one for the same reason AREA
     * targeting reads it there: the anchor is the clamped, drawn, hit-defining size, so the ring lands
     * exactly on the edge of the area that took damage.
     *
     * <p>{@code rungsAboveBasic} adds points to the ring, never radius, for exactly that reason: a denser
     * rim still marks the true footprint, a wider one would mark a footprint the spell did not have.
     */
    private static void emitGroundFlourish(@Nonnull net.minecraft.server.level.ServerLevel serverLevel,
                                           @Nonnull ElementSkill skill, @Nonnull Vec3 centre, double radius,
                                           int rungsAboveBasic) {
        double r = radius > 0.0 ? radius : CAST_FLOURISH_RADIUS;
        int points = GROUND_FLOURISH_PARTICLES + GROUND_PARTICLES_PER_RUNG * Math.max(0, rungsAboveBasic);
        for (int i = 0; i < points; i++) {
            double angle = (Math.PI * 2.0 * i) / points;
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
     *
     * <p>This ring does grow with the rung, unlike the ground one — it marks nothing but the caster's own
     * gesture, so there is no footprint for a wider ring to misreport. It grows by 0.05 per rung, which
     * keeps the top rung at 0.75 blocks and so still short of the crosshair.
     */
    private static void emitGestureFlourish(@Nonnull net.minecraft.server.level.ServerLevel serverLevel,
                                            @Nonnull ElementSkill skill, @Nonnull LivingEntity caster,
                                            int rungsAboveBasic) {
        Vec3 look = caster.getLookAngle();
        Vec3 origin = caster.position()
                .add(0.0, caster.getBbHeight() * 0.6, 0.0)
                .add(look.scale(0.6));

        // Ring lies in the plane facing the caster's aim, so it is legible from behind the player.
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() < 1.0e-4) right = new Vec3(1.0, 0.0, 0.0);
        right = right.normalize();
        Vec3 up = right.cross(look).normalize();

        int rungs = Math.max(0, rungsAboveBasic);
        int points = CAST_FLOURISH_PARTICLES + FLOURISH_PARTICLES_PER_RUNG * rungs;
        double ringRadius = CAST_FLOURISH_RADIUS + FLOURISH_RADIUS_PER_RUNG * rungs;
        for (int i = 0; i < points; i++) {
            double angle = (Math.PI * 2.0 * i) / points;
            Vec3 offset = right.scale(Math.cos(angle) * ringRadius)
                    .add(up.scale(Math.sin(angle) * ringRadius));
            ParticleEffect.emitBurst(serverLevel, skill.getParticleId(),
                    origin.x + offset.x, origin.y + offset.y, origin.z + offset.z,
                    1, 0.0, 0.0);
        }
    }
}
