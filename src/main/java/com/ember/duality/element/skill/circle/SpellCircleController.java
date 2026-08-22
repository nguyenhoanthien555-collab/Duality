package com.ember.duality.element.skill.circle;

import com.ember.duality.Duality;
import com.ember.duality.element.network.ElementNetwork;
import com.ember.duality.element.network.S2CSpellCirclePacket;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import com.ember.duality.element.skill.ElementSkillEvents;
import com.ember.duality.element.skill.ElementSkillResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;

/**
 * Server-side owner of spell circle lifetime: anchors a cast, then announces each phase to clients.
 *
 * <p>Deliberately thin. It resolves no targets, deals no damage, applies no elements and touches no
 * cooldowns or resources — the existing skill pipeline already does all of that, and a circle is a
 * telegraph of that work rather than a second copy of it. Its only gameplay-visible act is locking the
 * anchor, which exists so the area a circle promises is the area the skill hits.
 *
 * <p>Release and cancellation both arrive through {@link ElementSkillEvents.SkillFinishedEvent}, the
 * single event the executor and {@code ElementSkillCastManager} already post on every terminal
 * outcome. Hooking it avoids sprinkling circle calls through the execution paths.
 *
 * <p>The one thing it forwards beyond placement is the casting Charm's rung, taken from the context the
 * cast already carries. See {@link SpellCircleRung}: it changes how the inscription is drawn and never
 * how large it is, because the radius here is the area the skill will actually hit.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class SpellCircleController {

    private SpellCircleController() {}

    /**
     * Resolves and stamps this cast's anchor, returning the context the rest of the cast should use.
     *
     * <p>Idempotent: a context that already carries an anchor is returned untouched, so a re-entrant
     * or forwarded cast keeps the position it was originally telegraphed at.
     */
    @Nonnull
    public static ElementSkillContext anchor(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        LivingEntity caster = context.caster();
        if (caster == null || context.level().isClientSide()) return context;
        if (context.getCircleAnchor() != null) return context;
        return context.withCircleAnchor(SpellCircleAnchor.resolve(caster, skill, context.target()));
    }

    /** Announces the start of a channel, with the server's authored cast window. */
    public static void onChargeStarted(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        dispatch(skill, context, SpellCirclePhase.CHARGING);
    }

    @SubscribeEvent
    public static void onSkillFinished(ElementSkillEvents.SkillFinishedEvent event) {
        ElementSkillContext context = event.getContext();
        if (context == null) return;

        ElementSkillResult result = event.getSkillResult();
        boolean resolved = result != null && result.success();
        dispatch(event.getSkill(), context, resolved ? SpellCirclePhase.RELEASE : SpellCirclePhase.CANCELLED);
    }

    private static void dispatch(ElementSkill skill, ElementSkillContext context, SpellCirclePhase phase) {
        if (skill == null || context == null) return;

        LivingEntity caster = context.caster();
        if (caster == null || caster.level().isClientSide()) return;

        SpellCircleDefinition definition = SpellCircleRegistry.resolve(skill.getElementId(), skill.getId());
        if (definition == null) return;

        SpellCircleAnchor anchor = context.getCircleAnchor();
        if (anchor == null) anchor = SpellCircleAnchor.resolve(caster, skill, context.target());

        // Release and cancellation are instantaneous facts; their fade length is presentation and is
        // owned by the client. Only a charge has a real server-side window to report.
        //
        // The window is this cast's effective one, not the skill's authored one. A Charm above Basic gives
        // an authored-instant skill a real wind-up, and quoting the authored zero here would paint a
        // one-tick circle that finished charging before the channel it describes had started.
        long now = caster.level().getGameTime();
        long end = phase == SpellCirclePhase.CHARGING
                ? now + Math.max(1, context.scaledCastTimeTicks(skill.getCastTimeTicks(), skill.isInstant()))
                : now;

        ElementNetwork.sendTrackingAndSelf(caster, S2CSpellCirclePacket.of(
                caster.getId(), definition.id(), phase, anchor, now, end, context.getCharmRung()));
    }
}
