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
 * Verdant, the eighth Aspect: living persistence that answers every strike with measured growth.
 *
 * <p>FRIEND AND FOE. The passive begins with the same separation the design demands of every support
 * element: a struck PLAYER gains nothing. The canonical Nature affliction heals players —
 * {@code NatureBehavior} restores health to any player it touches every interval — and healing the
 * person you just hit is the design's named "accidental hostile healing" trap. No sustain is drawn
 * from striking players either; the growth answers only monsters.
 *
 * <p>THE PASSIVE. Every validated hit on a non-player target applies the canonical Nature
 * affliction at intensity 1 for the registry's own 100-tick default, through the one pipeline
 * elemental state is allowed to change through. {@code NatureBehavior} owns the entangle — the
 * transient movement slow that roots the foe — and {@code ReactionManager} owns any reaction the
 * application publishes. Verdant adds no slow, no periodic damage, and no growth scan of its own:
 * the restraint is the element's, not the weapon's.
 *
 * <p>THE REGROWTH. The Aspect's own pressure is measured sustain — and it lands on the WIELDER, the
 * only Aspect whose payoff does. Each validated monster strike returns 1.0 health to the wielder,
 * and only what is missing: the growth stops at full health, so it can never overflow or fountain.
 * It is a stateless response to a validated hit: Verdant books nothing on anyone, rolls nothing,
 * spawns nothing, and grows nothing in the world.
 */
public final class NatureTridentAspectBehavior implements TridentAspectBehavior {

    public static final NatureTridentAspectBehavior INSTANCE = new NatureTridentAspectBehavior();

    public static final int NATURE_INTENSITY = 1;
    public static final int NATURE_DURATION_TICKS = 100;
    public static final ResourceLocation NATURE_TRIDENT_ABILITY_ID =
            new ResourceLocation(com.ember.duality.Duality.MOD_ID, "primordial_trident_nature");

    // ---- the regrowth (measured, wielder-side, capped by missing health) ----
    public static final float REGROWTH_HEAL = 1.0f;

    private NatureTridentAspectBehavior() {}

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target) {
        // Friend/foe separation first: a struck player is healed by nothing here, and no sustain
        // is drawn from striking one.
        if (target instanceof Player) {
            return;
        }

        // Nature, through the one pipeline elemental state is allowed to change through. The
        // entangle that roots the foe belongs to NatureBehavior, not to this weapon.
        ElementAPI.apply(ElementApplication.fromAbility(
                target, ElementIds.NATURE, NATURE_INTENSITY, NATURE_DURATION_TICKS,
                owner, NATURE_TRIDENT_ABILITY_ID));

        regrowth(owner);
    }

    // ------------------------------------------------------------------
    // internals
    // ------------------------------------------------------------------

    private static void regrowth(ServerPlayer owner) {
        // Measured sustain: only what is missing, never a point more — the growth stops at full
        // health, so it is bounded by the wielder's own wounds and the rate they land hits.
        if (owner.getHealth() >= owner.getMaxHealth()) {
            return;
        }
        owner.heal(REGROWTH_HEAL);
        ServerLevel level = owner.serverLevel();
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                owner.getX(), owner.getBbHeight() * 0.5 + owner.getY(), owner.getZ(),
                6, 0.2, 0.3, 0.2, 0.05);
        level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
                SoundEvents.AZALEA_LEAVES_PLACE, SoundSource.PLAYERS, 0.5f, 1.4f);
    }
}
