package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Umbral Edge's takedown concealment: granting it, enforcing it, and ending it.
 *
 * <p>"Untargetable" is not a flag Minecraft has, so it is assembled from the two halves that together mean it.
 * {@link LivingChangeTargetEvent} is cancelled while the player is concealed, which stops anything from
 * acquiring them; and every mob already targeting them has its target cleared at the moment concealment is
 * granted, which is the half that matters most — without it, concealment would do nothing at all in the fight
 * it was earned in, since everything nearby is already locked on.
 *
 * <p>The state is a single expiry stamp on the player rather than a tracked set, so it needs no tick handler to
 * age out and cannot leak a player who logged out concealed.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class UmbralEdgeEvents {

    /**
     * How long concealment lasts, in ticks.
     *
     * <p>1.5 seconds to 2.5. Long enough to break line of sight or reposition, short enough that it is an escape
     * from the moment after a kill rather than a stealth mode. Read by the weapon's tooltip so the two cannot
     * drift.
     *
     * <p>Thirty ticks was under two seconds, and the first thing it had to survive was the wielder's own swing
     * animation finishing and the next mob's targeting tick coming round; players reported vanishing and being
     * re-acquired before they had moved. Fifty is still short enough that it cannot be used to disengage from a
     * boss and heal, because {@link #onAttack} ends it the instant the wielder swings again -- the duration is
     * a window to leave through, not a resource to fight inside.
     */
    public static final int CONCEAL_TICKS = LegendaryRules.Umbral.CONCEAL_TICKS;

    /** How far the takedown reaches for eligible wielders, in blocks. */
    private static final double ASSIST_RANGE = 24.0;

    /** Game time concealment ends at, on the player. */
    private static final String KEY_CONCEAL = "duality_umbral_conceal";

    private UmbralEdgeEvents() {
    }

    /** Whether {@code player} is currently concealed. */
    public static boolean isConcealed(Player player) {
        var data = player.getPersistentData();
        if (!data.contains(KEY_CONCEAL)) {
            return false;
        }
        return player.level().getGameTime() < data.getLong(KEY_CONCEAL);
    }

    // ------------------------------------------------------------------
    // Granting
    // ------------------------------------------------------------------

    /**
     * A takedown on something the wielder had a claim on, or killed outright.
     *
     * <p>Two paths, because {@code SwordItem.hurtEnemy} runs after the swing's own damage has resolved. The
     * claim path is the assist case: the claim list is read from the victim because the victim is the only
     * thing that knows who was hitting it, and scanning for nearby Umbral Edge holders instead would reward a
     * player who happened to be standing close and never swung. The killing-blow path exists because a wielder
     * who one-shot a fresh target never got to stamp a claim — {@link LivingDeathEvent} fires inside
     * {@code hurt}, before the {@code hurtEnemy} that would have written the mark — and a takedown that
     * finishes the target in one blow is the most literal reading of "takedown" there is.
     *
     * <p>The {@code rewarded} set is what keeps the two from paying twice. A wielder who marked the target and
     * then killed it appears on both paths, which is the ordinary case rather than the corner one, and
     * concealing them twice would restamp the window and double the duration.
     */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (!(victim.level() instanceof ServerLevel level)) return;

        long now = level.getGameTime();
        Set<UUID> rewarded = new HashSet<>();

        for (UUID id : WeaponStacks.owners(victim, UmbralEdgeItem.KEY_MARK, now)) {
            Player claimant = level.getPlayerByUUID(id);
            if (!(claimant instanceof ServerPlayer player)) continue;
            if (!LegendaryRules.Umbral.grantsConceal(holdsEdge(player), inRange(player, victim),
                    true, false, rewarded.contains(id))) {
                continue;
            }
            rewarded.add(id);
            conceal(player, level, now);
        }

        if (!(event.getSource().getEntity() instanceof ServerPlayer killer)) return;
        if (!LegendaryRules.Umbral.grantsConceal(holdsEdge(killer), inRange(killer, victim),
                false, true, rewarded.contains(killer.getUUID()))) {
            return;
        }
        conceal(killer, level, now);
    }

    /**
     * Still holding the weapon that earned the claim.
     *
     * <p>A player who stamped a claim and then swapped to something else has stopped being an Umbral Edge
     * wielder, and the reward belongs to the weapon. Main hand only, matching what the passive that writes the
     * mark requires: {@code hurtEnemy} is only called for the stack that swung.
     */
    private static boolean holdsEdge(ServerPlayer player) {
        return player.getMainHandItem().getItem() instanceof UmbralEdgeItem;
    }

    /** Close enough to the corpse for the takedown to have been theirs. */
    private static boolean inRange(ServerPlayer player, LivingEntity victim) {
        return player.distanceToSqr(victim) <= ASSIST_RANGE * ASSIST_RANGE;
    }

    private static void conceal(ServerPlayer player, ServerLevel level, long now) {
        player.getPersistentData().putLong(KEY_CONCEAL, now + CONCEAL_TICKS);

        // The half that makes concealment mean anything in the fight it was earned in. Cancelling future target
        // acquisition alone would leave every mob currently locked on still swinging.
        level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(32.0),
                        mob -> mob.getTarget() == player)
                .forEach(mob -> mob.setTarget(null));

        // Invisibility is the visual, not the mechanic -- it does not stop targeting on its own, which is why
        // the two event handlers below exist. Exactly the concealment duration, so the visible state and the
        // real state end together and the player is never invisible while targetable or the reverse.
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, CONCEAL_TICKS, 0, false, false, false));

        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16.0;
            level.sendParticles(ParticleTypes.SMOKE,
                    player.getX() + Math.cos(a) * 0.7,
                    player.getY() + 0.9,
                    player.getZ() + Math.sin(a) * 0.7,
                    1, 0.0, 0.03, 0.0, 0.01);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.UMBRAL_VANISH.get(), SoundSource.PLAYERS, 0.6f, 1.3f);
    }

    // ------------------------------------------------------------------
    // Enforcing
    // ------------------------------------------------------------------

    /** Nothing acquires a concealed player. */
    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getNewTarget() instanceof Player target && isConcealed(target)) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------
    // Ending
    // ------------------------------------------------------------------

    /**
     * Attacking is the concealment-breaking action.
     *
     * <p>Attacking and not being attacked. Ending concealment on incoming damage would have made it break to
     * the splash of the fight it was granted in the middle of, which is the moment it exists for; ending it on
     * the wielder's own choice to swing makes it a real decision about whether to press or to leave.
     *
     * <p>The stamp is removed rather than set to now, so {@link #isConcealed} reads absence rather than an
     * expiry in the past and there is no window where a stale future stamp could be re-read.
     */
    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) return;
        if (!isConcealed(player)) return;

        player.getPersistentData().remove(KEY_CONCEAL);
        player.removeEffect(MobEffects.INVISIBILITY);
    }
}
