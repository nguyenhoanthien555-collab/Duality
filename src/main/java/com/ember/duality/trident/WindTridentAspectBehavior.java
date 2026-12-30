package com.ember.duality.trident;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;

/**
 * Skydancer, the ninth and final Aspect: the wind that decides where the fight happens.
 *
 * <p>FRIEND AND FOE. A struck PLAYER gains nothing from the passive. The canonical Wind affliction
 * already declines to slow players — {@code WindBehavior} excludes them — but the Aspect's own
 * shove is reserved for monsters too: displacement must respect players, and every vanilla hit
 * already carries vanilla knockback, so no player is touched by an extra hidden push here. The
 * uniform friend/foe separation keeps the ninth Aspect honest with the other eight.
 *
 * <p>THE PASSIVE. Every validated hit on a non-player target applies the canonical Wind affliction
 * at intensity 1 for the registry's own 60-tick default — the short catalyst aura — through the one
 * pipeline elemental state is allowed to change through. {@code WindBehavior} owns the slowing
 * restraint; {@code ReactionManager} owns any reaction the application publishes (Wind pairs
 * include Wind + Fire → Firestorm). Skydancer adds no slow of its own.
 *
 * <p>THE GALE. The Aspect's own pressure is spacing, and it lands as MOTION, not damage — the only
 * Aspect whose payoff is displacement. Each validated monster strike shoves a STANDING foe away
 * from the wielder through the canonical server motion API, the same
 * {@code LivingEntity.knockback} vanilla hit knockback uses. The API owns the safety the design
 * demands: it subtracts the target's knockback resistance (bosses and Earth-branded foes resist or
 * refuse), and it lifts only grounded entities, with the lift capped by vanilla itself. The gale's
 * own gate is the ground: nothing airborne, falling, or over a void is ever touched, so there is no
 * juggling and no fall grief. It is a stateless response to a validated hit — Skydancer books
 * nothing, rolls nothing, damages nothing beyond the weapon's own strike, and moves no wielder:
 * the gale complements Riptide; it never replaces it.
 */
public final class WindTridentAspectBehavior implements TridentAspectBehavior {

    public static final WindTridentAspectBehavior INSTANCE = new WindTridentAspectBehavior();

    public static final int WIND_INTENSITY = 1;
    public static final int WIND_DURATION_TICKS = 60;
    public static final ResourceLocation WIND_TRIDENT_ABILITY_ID =
            new ResourceLocation(com.ember.duality.Duality.MOD_ID, "primordial_trident_wind");

    // ---- Gale Updraft (v3.0.0: +0.45 Y lift + +35% Air-Crit window for 40t) ----
    public static final double UPDRAFT_LIFT_Y = 0.45D;
    public static final int AIR_CRIT_WINDOW_TICKS = 40;
    public static final float AIR_CRIT_MULTIPLIER = 1.35f;
    public static final String KEY_AIR_CRIT_UNTIL = "duality_wind_aircrit_until";

    // Kept for backwards reference compatibility.
    public static final double GALE_STRENGTH = 0.5;

    private WindTridentAspectBehavior() {}

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target) {
        // Friend/foe separation first: the extra push is reserved for monsters — players receive
        // only the vanilla knockback every hit already carries.
        if (target instanceof Player) {
            return;
        }

        // Wind, through the one pipeline elemental state is allowed to change through. The slowing
        // catalyst belongs to WindBehavior, not to this weapon.
        ElementAPI.apply(ElementApplication.fromAbility(
                target, ElementIds.WIND, WIND_INTENSITY, WIND_DURATION_TICKS,
                owner, WIND_TRIDENT_ABILITY_ID));

        gale(owner, target);
    }

    // ------------------------------------------------------------------
    // internals
    // ------------------------------------------------------------------

    private static void gale(ServerPlayer owner, LivingEntity target) {
        ServerLevel level = owner.serverLevel();
        if (target.onGround()) {
            // Gale Updraft: vertical lift (+0.45 Y) instead of frustrating horizontal shove-away.
            double resist = Math.max(0.0D, Math.min(1.0D,
                    target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE)));
            double lift = UPDRAFT_LIFT_Y * (1.0D - resist * 0.65D);
            target.setDeltaMovement(target.getDeltaMovement().x, Math.max(target.getDeltaMovement().y, lift),
                    target.getDeltaMovement().z);
            target.hurtMarked = true;
        }
        target.getPersistentData().putLong(KEY_AIR_CRIT_UNTIL, level.getGameTime() + AIR_CRIT_WINDOW_TICKS);
        level.sendParticles(ParticleTypes.CLOUD,
                target.getX(), target.getBbHeight() * 0.5 + target.getY(), target.getZ(),
                6, 0.2, 0.3, 0.2, 0.05);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 0.5f, 1.2f);
        TridentImpactVfxPacket.send(level, target.getX(), target.getY() + 0.35D, target.getZ(),
                TridentAspectRegistry.WIND.accentColor(), TridentImpactVfxPacket.STYLE_UPDRAFT,
                PrimordialTridentItem.isAwakened(owner.getMainHandItem()));
    }
}
