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
 * Frostveil, the fourth Aspect: brittle setup and a precise shatter moment.
 *
 * <p>THE PASSIVE. Every hit — melee or thrown — applies the canonical Ice affliction at intensity 1
 * for the registry's own 100-tick default, through the one pipeline elemental state is allowed to
 * change through. {@code IceBehavior} owns the movement slow (its own stable UUID, so it stacks
 * alongside — never collides with — Tideborn's soak modifiers) and {@code ReactionManager} owns any
 * reaction the application publishes. Frostveil adds no slow of its own: that would just be
 * "Water with a stronger slow", the design's named non-identity.
 *
 * <p>THE SHATTER. Every hit also adds one Rime stack — per target, per wielder, capped at 3, window
 * 200 ticks — and the hit that would complete the third stack shatters the rime instead: the stacks
 * are consumed and the target takes 5.0 direct magic damage with a snowflake burst and breaking
 * glass. The cadence is deterministic — shatter on every third hit in quick succession, no roll —
 * and the setup lapses cleanly when the wielder stops hitting: miss the window and the count is
 * back to zero, with nothing left on the target and no sweep required to clean it up.
 */
public final class IceTridentAspectBehavior implements TridentAspectBehavior {

    public static final IceTridentAspectBehavior INSTANCE = new IceTridentAspectBehavior();

    public static final int ICE_INTENSITY = 1;
    public static final int ICE_DURATION_TICKS = 100;
    public static final ResourceLocation ICE_TRIDENT_ABILITY_ID =
            new ResourceLocation(com.ember.duality.Duality.MOD_ID, "primordial_trident_ice");

    // ---- the rime setup (per target, per wielder, on WeaponStacks) ----
    public static final String CHILL_KEY = "duality_ice_chill";
    public static final int CHILL_MAX = 3;
    public static final int CHILL_WINDOW_TICKS = 200;
    public static final float SHATTER_DAMAGE = 5.0f;

    private IceTridentAspectBehavior() {}

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target) {
        long now = owner.serverLevel().getGameTime();

        // Ice, through the one pipeline elemental state is allowed to change through.
        ElementAPI.apply(ElementApplication.fromAbility(
                target, ElementIds.ICE, ICE_INTENSITY, ICE_DURATION_TICKS,
                owner, ICE_TRIDENT_ABILITY_ID));

        // The setup: two hits bank rime, the third shatters it and the count starts over. Reading
        // before adding means the cap is never overshot, and clearing on the shatter — rather than
        // letting the window lapse — is what makes the cadence deterministic instead of fuzzy.
        int rime = WeaponStacks.stacks(target, CHILL_KEY, owner.getUUID(), now);
        if (rime + 1 >= CHILL_MAX) {
            WeaponStacks.clear(target, CHILL_KEY, owner.getUUID());
            shatter(owner, target);
        } else {
            WeaponStacks.add(target, CHILL_KEY, owner.getUUID(), now, CHILL_MAX, CHILL_WINDOW_TICKS);
        }
    }

    // ------------------------------------------------------------------
    // internals
    // ------------------------------------------------------------------

    private static void shatter(ServerPlayer owner, LivingEntity target) {
        ServerLevel level = owner.serverLevel();
        // Wrapped in DualityDamageTypes.through so melee/throw i-frames never swallow the proc.
        DualityDamageTypes.through(target, target.damageSources().indirectMagic(owner, owner), SHATTER_DAMAGE);
        level.sendParticles(ParticleTypes.SNOWFLAKE,
                target.getX(), target.getBbHeight() * 0.5 + target.getY(), target.getZ(),
                6, 0.3, 0.45, 0.3, 0.05);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.7f, 0.8f);
        TridentImpactVfxPacket.send(level, target.getX(), target.getY() + target.getBbHeight() * 0.5,
                target.getZ(), TridentAspectRegistry.ICE.accentColor(),
                TridentImpactVfxPacket.STYLE_RING,
                PrimordialTridentItem.isAwakened(owner.getMainHandItem()));
    }
}
