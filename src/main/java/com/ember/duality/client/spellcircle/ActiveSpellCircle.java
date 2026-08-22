package com.ember.duality.client.spellcircle;

import com.ember.duality.element.skill.circle.SpellCircleAnchor;
import com.ember.duality.element.skill.circle.SpellCircleDefinition;
import com.ember.duality.element.skill.circle.SpellCirclePhase;
import com.ember.duality.element.skill.circle.SpellCirclePlane;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * One spell circle the client is currently drawing.
 *
 * <p>Holds no gameplay state and decides nothing: every phase change arrives from the server, and this
 * only interpolates within the phase and window it was told about. The single time source is the level's
 * game time, which the client shares with the server, so a twenty-tick channel and its circle stay in
 * step instead of drifting the way a locally counted timer does.
 */
@OnlyIn(Dist.CLIENT)
final class ActiveSpellCircle {

    /** Ticks a released circle takes to flare and fade. Presentation only; the spell already resolved. */
    static final int RELEASE_FADE_TICKS = 9;
    /** Ticks a cancelled circle takes to collapse. Shorter than a release: this is a failure, not a beat. */
    static final int CANCEL_FADE_TICKS = 6;
    /**
     * Grace after a charge window ends before an un-answered circle is dropped.
     *
     * <p>A release or cancellation always follows a charge, but the packet can be lost to an unloaded
     * chunk or a disconnecting caster. Pruning removes the visual only — it never advances the phase, so
     * the client still cannot show an outcome the server did not report.
     */
    static final int CHARGE_GRACE_TICKS = 20;

    final int casterEntityId;
    final SpellCircleDefinition definition;
    final SpellCirclePlane plane;
    final float radius;

    /**
     * Which rung of the Charm ladder threw this cast, or 1 for every cast that carried no Charm.
     *
     * <p>Presentation only, and read exactly once per frame by the renderer. Held here rather than
     * re-read per layer so a phase update cannot change the look of a circle mid-cast: the rung is a
     * fact about the cast, settled when it began.
     */
    final int charmRung;

    private final Vec3 anchorPosition;
    private final float anchorYaw;
    private final float anchorPitch;

    private SpellCirclePhase phase;
    private long phaseStartTick;
    private long phaseEndTick;

    ActiveSpellCircle(int casterEntityId, SpellCircleDefinition definition, SpellCirclePlane plane,
                      Vec3 anchorPosition, float anchorYaw, float anchorPitch, float radius,
                      int charmRung) {
        this.casterEntityId = casterEntityId;
        this.definition = definition;
        this.plane = plane;
        this.anchorPosition = anchorPosition;
        this.anchorYaw = anchorYaw;
        this.anchorPitch = anchorPitch;
        this.radius = radius;
        this.charmRung = Math.max(1, charmRung);
        this.phase = SpellCirclePhase.CHARGING;
    }

    /** Applies a phase the server reported. The window is the server's, verbatim for a charge. */
    void enterPhase(SpellCirclePhase newPhase, long startTick, long endTick) {
        this.phase = newPhase;
        this.phaseStartTick = startTick;
        this.phaseEndTick = newPhase == SpellCirclePhase.CHARGING
                ? Math.max(startTick + 1L, endTick)
                : startTick + fadeTicks(newPhase);
    }

    SpellCirclePhase phase() {
        return phase;
    }

    private static int fadeTicks(SpellCirclePhase phase) {
        return phase == SpellCirclePhase.CANCELLED ? CANCEL_FADE_TICKS : RELEASE_FADE_TICKS;
    }

    /** Ticks since the current phase began, fractional within the frame. */
    float phaseElapsedTicks(long gameTime, float partialTick) {
        return Math.max(0.0f, (gameTime - phaseStartTick) + partialTick);
    }

    /** Position 0..1 through the current phase's window. */
    float phaseProgress(long gameTime, float partialTick) {
        float span = phaseEndTick - phaseStartTick;
        if (span <= 0.0f) return 1.0f;
        float elapsed = (gameTime - phaseStartTick) + partialTick;
        return Math.max(0.0f, Math.min(1.0f, elapsed / span));
    }

    /**
     * Charge completion 0..1, used to reveal glyphs and tighten the circle.
     *
     * <p>A released or cancelled circle reports a full charge: whatever it had drawn stays drawn while it
     * fades, rather than snapping back to a partial ring on the last frame.
     */
    float chargeProgress(long gameTime, float partialTick) {
        return phase == SpellCirclePhase.CHARGING ? phaseProgress(gameTime, partialTick) : 1.0f;
    }

    /** True once the phase has played out, or once an unanswered charge has outlived its grace. */
    boolean expired(long gameTime) {
        return phase == SpellCirclePhase.CHARGING
                ? gameTime > phaseEndTick + CHARGE_GRACE_TICKS
                : gameTime > phaseEndTick;
    }

    /**
     * Where to draw this frame.
     *
     * <p>Ground circles use the server's anchor verbatim, lifted only to clear the surface: that
     * position is also the area the skill will hit, and a circle that wandered off it would be a lie.
     * Upright circles instead track the live caster's aim, because they are held in front of a caster
     * rather than painted on the world — and because no target resolution reads them, following the
     * caster is presentation and grants the client nothing.
     */
    Vec3 renderPosition(ClientLevel level, float partialTick) {
        if (plane == SpellCirclePlane.VERTICAL_AIM) {
            Entity caster = liveCaster(level);
            if (caster != null) {
                return caster.getEyePosition(partialTick)
                        .add(caster.getViewVector(partialTick).scale(SpellCircleAnchor.VERTICAL_REACH));
            }
            return anchorPosition;
        }
        return anchorPosition.add(0.0, SpellCircleAnchor.GROUND_RENDER_LIFT, 0.0);
    }

    float renderYaw(ClientLevel level, float partialTick) {
        Entity caster = plane == SpellCirclePlane.VERTICAL_AIM ? liveCaster(level) : null;
        return caster != null ? caster.getViewYRot(partialTick) : anchorYaw;
    }

    float renderPitch(ClientLevel level, float partialTick) {
        Entity caster = plane == SpellCirclePlane.VERTICAL_AIM ? liveCaster(level) : null;
        return caster != null ? caster.getViewXRot(partialTick) : anchorPitch;
    }

    private Entity liveCaster(ClientLevel level) {
        if (level == null) return null;
        Entity caster = level.getEntity(casterEntityId);
        return caster != null && caster.isAlive() ? caster : null;
    }
}
