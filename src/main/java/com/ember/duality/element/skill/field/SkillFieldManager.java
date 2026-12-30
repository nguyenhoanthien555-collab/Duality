package com.ember.duality.element.skill.field;

import com.ember.duality.Duality;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import com.ember.duality.element.skill.circle.SpellCircleAnchor;
import com.ember.duality.element.skill.effect.ParticleEffect;
import com.ember.duality.element.skill.target.SkillTargetSelector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Ticks the lingering areas skills leave behind, running each pulse through the ordinary effect pipeline.
 *
 * <p>The whole of the sustained-pressure stage of a multi-stage spell, and deliberately the smallest
 * thing that could be: a list of live fields, one server tick subscriber, and a pulse that calls the
 * field's own {@link com.ember.duality.element.skill.effect.SkillEffectPipeline} against targets from the
 * one shared radius selector. It resolves nothing itself — no damage numbers, no elemental application,
 * no reaction — so a field is exactly as authoritative and exactly as reaction-integrated as the release
 * that created it.
 *
 * <p>Not a second cast manager: it holds no cast state, gates no input, spends no resources and touches
 * no cooldowns. A field only exists after a skill has already fully resolved.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class SkillFieldManager {

    /**
     * A field burning down in the world.
     *
     * <p>Pulse timing is derived from {@code startTick} rather than stored, so there is no mutable
     * cursor to drift or double-advance: a tick is a pulse tick when its offset from the start is a
     * whole number of intervals.
     */
    public record ActiveField(
            @Nonnull ServerLevel level,
            @Nonnull LivingEntity caster,
            @Nonnull ElementSkill skill,
            @Nonnull ElementSkillContext context,
            @Nonnull Vec3 center,
            long startTick,
            long endTick
    ) {
        boolean isPulseTick(long now) {
            long elapsed = now - startTick;
            // Strictly after the start: the release pipeline already hit everything inside this radius
            // on tick zero, so pulsing there too would double every number the spell shows.
            return elapsed > 0 && elapsed % skill.getField().intervalTicks() == 0;
        }
    }

    /**
     * Copy-on-write because the tick sweep iterates while a release on the same tick may append. Fields
     * are few — one per active Ritual — so the copy cost is irrelevant next to the alternative of
     * either a lock on the tick path or a concurrent-modification crash.
     */
    private static final List<ActiveField> ACTIVE_FIELDS = new CopyOnWriteArrayList<>();

    /** Ceiling on simultaneous fields, so a debug loop or a crowd of casters cannot grow this without bound. */
    private static final int MAX_ACTIVE_FIELDS = 64;

    private SkillFieldManager() {}

    /**
     * Registers the field a skill just left behind. Call exactly once, at release.
     *
     * <p>The centre is the cast's own spell circle anchor when it has one, which is what keeps the
     * promise the telegraph made: the ring the player watched is the ground the field pulses on. Only
     * when a skill was never anchored does this fall back to the caster's feet.
     */
    public static boolean register(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        if (skill == null || context == null) return false;

        SkillField field = skill.getField();
        if (field == null) return false;

        LivingEntity caster = context.caster();
        if (caster == null) return false;
        if (!(caster.level() instanceof ServerLevel serverLevel)) return false;
        if (ACTIVE_FIELDS.size() >= MAX_ACTIVE_FIELDS) {
            Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=FIELD_REGISTER skill={} result=FAIL failureCode=FIELD_LIMIT active={}",
                    skill.getId(), ACTIVE_FIELDS.size());
            return false;
        }

        SpellCircleAnchor anchor = context.getCircleAnchor();
        Vec3 center = anchor != null ? anchor.position() : caster.position();

        long now = serverLevel.getGameTime();
        ACTIVE_FIELDS.add(new ActiveField(serverLevel, caster, skill, context, center,
                now, now + field.durationTicks()));

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=FIELD_REGISTER skill={} caster={} duration={} interval={} radius={}",
                skill.getId(), caster.getUUID(), field.durationTicks(), field.intervalTicks(), field.radius());
        return true;
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.level instanceof ServerLevel serverLevel)) return;
        if (ACTIVE_FIELDS.isEmpty()) return;

        long now = serverLevel.getGameTime();
        List<ActiveField> expired = null;

        for (ActiveField field : ACTIVE_FIELDS) {
            // Each level ticks its own fields, so a field never pulses twice on a multi-dimension server.
            if (field.level() != serverLevel) continue;

            if (field.caster().isRemoved() || !field.caster().isAlive()) {
                if (expired == null) expired = new ArrayList<>();
                expired.add(field);
                continue;
            }

            if (field.isPulseTick(now)) {
                pulse(field, now);
            }

            if (now >= field.endTick()) {
                if (expired == null) expired = new ArrayList<>();
                expired.add(field);
            }
        }

        if (expired != null) ACTIVE_FIELDS.removeAll(expired);
    }

    /**
     * One pulse: pick targets the way the release picked them, then run the field's authored effects.
     *
     * <p>Nothing here is field-specific. Damage goes through the damage effect and so keeps the
     * equipment and resistance maths; {@code APPLY_ELEMENT} goes through {@code ElementManager} and so
     * feeds the existing reaction rules; a status goes through the vanilla effect instance. That is the
     * point of expressing a field as a pipeline rather than as its own engine — repeated elemental
     * pressure is repeated ordinary application, and the reaction layer needs no knowledge of fields.
     */
    private static void pulse(@Nonnull ActiveField field, long now) {
        SkillField definition = field.skill().getField();
        if (definition == null) return;

        List<LivingEntity> targets = SkillTargetSelector.selectInRadius(
                field.caster(), field.skill(), field.center(), definition.radius());

        emitBoundary(field, definition);
        emitPulseVoice(field, definition, now);
        applySanctuaryAllyEffects(field, definition);

        if (targets.isEmpty()) return;
        definition.pipeline().execute(field.context(), field.skill(), targets);
    }

    /**
     * Ally-only sanctuary blessings for redesigned v3.2.0 Ritual domains.
     * Kept separate from {@link SkillTargetSelector} so hostile targets never receive healing or cleanses.
     */
    private static void applySanctuaryAllyEffects(@Nonnull ActiveField field, @Nonnull SkillField definition) {
        String skillPath = field.skill().getId().getPath();
        boolean isVerdant = "verdant_ritual".equals(skillPath);
        boolean isSolar = "solar_ritual".equals(skillPath);
        if (!isVerdant && !isSolar) return;

        LivingEntity caster = field.caster();
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(
                field.center().x - definition.radius(), field.center().y - 2.5, field.center().z - definition.radius(),
                field.center().x + definition.radius(), field.center().y + 4.0, field.center().z + definition.radius());
        for (LivingEntity e : field.level().getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            boolean isAlly = e == caster
                    || (e instanceof net.minecraft.world.entity.player.Player && e.isAlliedTo(caster))
                    || (e instanceof net.minecraft.world.entity.player.Player && !field.skill().isFriendlyFire())
                    || (e instanceof net.minecraft.world.entity.TamableAnimal t && t.isTame() && caster.equals(t.getOwner()));
            if (!isAlly) continue;
            if (isVerdant) {
                if (e.getHealth() < e.getMaxHealth()) {
                    e.heal(2.0f);
                }
                e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.REGENERATION, 60, 0, true, false, true));
            } else {
                e.removeEffect(net.minecraft.world.effect.MobEffects.DARKNESS);
                e.removeEffect(net.minecraft.world.effect.MobEffects.WITHER);
                e.removeEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
            }
        }
    }

    /**
     * How many pulses pass between audible ones. A Ritual field pulses every ten to twenty ticks for up
     * to ten seconds, and a beat on every one of those is a drum solo rather than a hazard cue.
     */
    private static final int AUDIBLE_PULSE_STRIDE = 2;

    /**
     * The field's own quiet beat, at the centre of the ground it covers.
     *
     * <p>Sounds regardless of whether the pulse found anybody, for the same reason the boundary ring is
     * drawn regardless: the cue exists to tell a player they are standing somewhere they should not be,
     * and it is useless if it only fires once they are already being hit. Skipped entirely for a tier
     * with no authored pulse voice, which is every field below Ritual, so nothing that was quiet before
     * starts making noise now.
     */
    private static void emitPulseVoice(@Nonnull ActiveField field, @Nonnull SkillField definition, long now) {
        long index = (now - field.startTick()) / definition.intervalTicks() - 1;
        if (index < 0 || index % AUDIBLE_PULSE_STRIDE != 0) return;
        com.ember.duality.element.skill.audio.SpellAudio.playPulse(
                field.level(), field.center(), field.skill());
    }

    /** Points traced around the field edge each pulse. Sparse: this marks the ground, it does not fill it. */
    private static final int BOUNDARY_POINTS = 18;

    @SubscribeEvent
    public static void onLevelUnload(net.minecraftforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel unloaded) {
            ACTIVE_FIELDS.removeIf(f -> f.level() == unloaded);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        clearAll();
    }

    /**
     * Draws the field's own footprint on the ground each pulse.
     *
     * <p>Without it a field is invisible between pulses landing on somebody, and a player standing in
     * a hazard they cannot see is a worse experience than the hazard. Ten points on the boundary is a
     * legible ring at a cost of one particle packet per pulse, not per tick — the emit path is the same
     * clamped helper the cast flourish and the channel tell already use.
     */
    private static void emitBoundary(@Nonnull ActiveField field, @Nonnull SkillField definition) {
        if (field.skill().getParticleId() == null) return;

        double radius = definition.radius();
        for (int i = 0; i < BOUNDARY_POINTS; i++) {
            double angle = (Math.PI * 2.0 * i) / BOUNDARY_POINTS;
            ParticleEffect.emitBurst(field.level(), field.skill().getParticleId(),
                    field.center().x + Math.cos(angle) * radius,
                    field.center().y + 0.2,
                    field.center().z + Math.sin(angle) * radius,
                    1, 0.0, 0.0);
        }
    }

    /** Live field count. Exists for the debug command surface and for tests. */
    public static int activeFieldCount() {
        return ACTIVE_FIELDS.size();
    }

    public static void clearAll() {
        ACTIVE_FIELDS.clear();
    }
}
