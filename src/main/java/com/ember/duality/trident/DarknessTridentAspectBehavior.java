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
 * Voidreaver, the sixth Aspect: a mark that deepens, and a tithe that rises with it.
 *
 * <p>THE PASSIVE. Every hit — melee or thrown — applies the canonical Darkness affliction at
 * intensity 1 for the registry's own 100-tick default, through the one pipeline elemental state is
 * allowed to change through. {@code DarknessBehavior} owns the corruption entirely: the corrupt
 * mark, the −15% armor shred on non-players, and the periodic wither damage. Voidreaver shreds no
 * armor, withers nothing and steals no life — it is the mark-and-payoff on top of the rot.
 *
 * <p>THE TITHE. Every hit also deepens the wielder's brand on the target — one stack, per target,
 * per wielder, capped at 5, window 200 ticks — and each strike collects the void's due: 0.5 direct
 * magic damage per brand stack already on the target, rising to 2.5 at a full brand. The brand is
 * never consumed; it endures while the wielder keeps striking and lapses with the window when they
 * stop, so the tithe is a ramp that must be re-earned, not a spike or a permanent tax. Bounded by
 * the cap, paid through ordinary {@code hurt()} invulnerability rules — no execution, no lifesteal,
 * no sustain of any kind: the void only ever collects.
 */
public final class DarknessTridentAspectBehavior implements TridentAspectBehavior {

    public static final DarknessTridentAspectBehavior INSTANCE = new DarknessTridentAspectBehavior();

    public static final int DARKNESS_INTENSITY = 1;
    public static final int DARKNESS_DURATION_TICKS = 100;
    public static final ResourceLocation DARKNESS_TRIDENT_ABILITY_ID =
            new ResourceLocation(com.ember.duality.Duality.MOD_ID, "primordial_trident_darkness");

    // ---- the brand (per target, per wielder, on WeaponStacks; deepens, never consumed) ----
    public static final String BRAND_KEY = "duality_darkness_brand";
    public static final int BRAND_MAX = 5;
    public static final int BRAND_WINDOW_TICKS = 200;
    public static final float EROSION_PER_STACK = 0.5f;

    private DarknessTridentAspectBehavior() {}

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target) {
        long now = owner.serverLevel().getGameTime();

        // Darkness, through the one pipeline elemental state is allowed to change through.
        ElementAPI.apply(ElementApplication.fromAbility(
                target, ElementIds.DARKNESS, DARKNESS_INTENSITY, DARKNESS_DURATION_TICKS,
                owner, DARKNESS_TRIDENT_ABILITY_ID));

        // The tithe reads the brand BEFORE this hit deepens it: the first strike marks, the second
        // begins to collect. The brand is not consumed — it holds at the cap while the wielder
        // keeps striking and lapses whole when they stop, so the ramp must be re-earned.
        int brand = WeaponStacks.stacks(target, BRAND_KEY, owner.getUUID(), now);
        if (brand > 0) {
            erode(owner, target, brand);
        }
        WeaponStacks.add(target, BRAND_KEY, owner.getUUID(), now, BRAND_MAX, BRAND_WINDOW_TICKS);
    }

    // ------------------------------------------------------------------
    // internals
    // ------------------------------------------------------------------

    private static void erode(ServerPlayer owner, LivingEntity target, int brand) {
        ServerLevel level = owner.serverLevel();
        float toll = EROSION_PER_STACK * brand;
        // Wrapped in DualityDamageTypes.through so melee/throw i-frames never swallow the proc.
        DualityDamageTypes.through(target, target.damageSources().indirectMagic(owner, owner), toll);
        level.sendParticles(ParticleTypes.PORTAL,
                target.getX(), target.getBbHeight() * 0.5 + target.getY(), target.getZ(),
                6, 0.25, 0.35, 0.25, 0.05);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.6f, 0.7f);
        TridentImpactVfxPacket.send(level, target.getX(), target.getY() + target.getBbHeight() * 0.5,
                target.getZ(), TridentAspectRegistry.DARKNESS.accentColor(),
                TridentImpactVfxPacket.STYLE_RING,
                PrimordialTridentItem.isAwakened(owner.getMainHandItem()));
    }
}
