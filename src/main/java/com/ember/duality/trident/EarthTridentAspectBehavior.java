package com.ember.duality.trident;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.item.WeaponStacks;

/**
 * Worldshard, the fifth Aspect: weight, patience, and one readable heavy hit.
 *
 * <p>THE PASSIVE. Every hit — melee or thrown — applies the canonical Earth affliction at
 * intensity 1 for the registry's own 100-tick default, through the one pipeline elemental state is
 * allowed to change through. {@code EarthBehavior} owns the afflicted target's semantics entirely:
 * a −15% attack-speed stagger and +0.30 knockback resistance under its own stable UUIDs. That
 * knockback resistance is the design's documented trap — a displacement identity would be fighting
 * the very element it applies — so Worldshard displaces nothing. It is the impact, not the shove.
 *
 * <p>THE HEAVY STRIKE. The trident needs a moment to plant itself: the first validated hit after a
 * 100-tick wielder cooldown lands heavy — 6.0 direct magic damage plus a dust burst and an anvil
 * thunk. The gate is a plain {@code ready/stamp} stamp on the wielder, not per-target state, so the
 * cadence is the same on every foe and never strands anything on a target. It is deterministic —
 * the heaviest single proc of the five Aspects, paid for with the slowest cadence — and it touches
 * only the struck target: no area, no knockback, no block, no second entity.
 */
public final class EarthTridentAspectBehavior implements TridentAspectBehavior {

    public static final EarthTridentAspectBehavior INSTANCE = new EarthTridentAspectBehavior();

    public static final int EARTH_INTENSITY = 1;
    public static final int EARTH_DURATION_TICKS = 100;
    public static final ResourceLocation EARTH_TRIDENT_ABILITY_ID =
            new ResourceLocation(com.ember.duality.Duality.MOD_ID, "primordial_trident_earth");

    // ---- the heavy strike (a wielder-cadence gate, not per-target state) ----
    public static final String HEAVY_COOLDOWN_KEY = "duality_earth_heavy";
    public static final int HEAVY_COOLDOWN_TICKS = 100;
    public static final float HEAVY_DAMAGE = 6.0f;

    private EarthTridentAspectBehavior() {}

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target) {
        onHit(owner, target, false);
    }

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target, boolean awakened) {
        long now = owner.serverLevel().getGameTime();

        ElementAPI.apply(ElementApplication.fromAbility(
                target, ElementIds.EARTH, awakened ? 2 : EARTH_INTENSITY,
                awakened ? 140 : EARTH_DURATION_TICKS,
                owner, EARTH_TRIDENT_ABILITY_ID));

        int cd = awakened ? 75 : HEAVY_COOLDOWN_TICKS;
        if (WeaponStacks.ready(owner, HEAVY_COOLDOWN_KEY, now, cd)) {
            WeaponStacks.stamp(owner, HEAVY_COOLDOWN_KEY, now);
            heavyStrike(owner, target, awakened);
        }
    }

    // ------------------------------------------------------------------
    // internals
    // ------------------------------------------------------------------

    private static void heavyStrike(ServerPlayer owner, LivingEntity target, boolean awakened) {
        ServerLevel level = owner.serverLevel();
        float dmg = awakened ? 9.0f : HEAVY_DAMAGE;
        DualityDamageTypes.through(target, target.damageSources().indirectMagic(owner, owner), dmg);
        level.sendParticles(ParticleTypes.POOF,
                target.getX(), target.getBbHeight() * 0.5 + target.getY(), target.getZ(),
                6, 0.25, 0.35, 0.25, 0.05);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.45f, awakened ? 1.1f : 1.3f);
        TridentImpactVfxPacket.send(level, target.getX(), target.getY() + target.getBbHeight() * 0.5,
                target.getZ(), TridentAspectRegistry.EARTH.accentColor(),
                TridentImpactVfxPacket.STYLE_EARTH, awakened);
    }
}
