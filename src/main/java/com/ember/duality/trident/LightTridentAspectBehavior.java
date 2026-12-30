package com.ember.duality.trident;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.player.Player;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.DualityDamageTypes;

/**
 * Dawnpiercer, the seventh Aspect: clarity that refuses to bargain with the dark.
 *
 * <p>FRIEND AND FOE. The passive begins with a separation the design demands: a struck PLAYER gains
 * nothing. Applying the canonical Light affliction to a player would hand them a boon —
 * {@code LightBehavior} cleanses poison, wither, slowness, blindness and weakness off any player it
 * touches — and cleansing the person you just hit is the design's named trap. The trident still
 * deals its ordinary damage; the dawn simply keeps its gifts for monsters.
 *
 * <p>THE PASSIVE. Every validated hit on a non-player target applies the canonical Light
 * affliction at intensity 1 for the registry's own 100-tick default, through the one pipeline
 * elemental state is allowed to change through. {@code LightBehavior} owns the holy mark and the
 * radiance against the undead; {@code ReactionManager} owns any reaction the application publishes
 * (Light pairs include Light + Fire → Purify). Dawnpiercer adds no radiance of its own against the
 * undead — that pressure already belongs to the element.
 *
 * <p>THE VERDICT. The Aspect's own pressure is anti-corruption: when the struck foe already
 * carries the Darkness affliction — read through the canonical API before this strike's own Light
 * can interact with it — the dawn burns brighter, dealing 3.0 direct magic damage with an
 * END_ROD flare. It is a state read, not state keeping: Dawnpiercer books nothing on anyone, rolls
 * nothing, and spawns nothing. A Voidreaver's brand on the target is the natural setup, and no
 * code is needed to make it so.
 */
public final class LightTridentAspectBehavior implements TridentAspectBehavior {

    public static final LightTridentAspectBehavior INSTANCE = new LightTridentAspectBehavior();

    public static final int LIGHT_INTENSITY = 1;
    public static final int LIGHT_DURATION_TICKS = 100;
    public static final ResourceLocation LIGHT_TRIDENT_ABILITY_ID =
            new ResourceLocation(com.ember.duality.Duality.MOD_ID, "primordial_trident_light");

    // ---- the verdict (a state read, not state keeping) ----
    public static final float VERDICT_DAMAGE = 3.0f;

    private LightTridentAspectBehavior() {}

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target) {
        // Friend/foe separation first: a struck player is cleansed by nothing here.
        if (target instanceof Player) {
            return;
        }

        // v3.0.0: Verdict triggers against LIGHT, DARKNESS, or Undead targets (read before applying).
        boolean verdictTarget = ElementAPI.hasElement(target, ElementIds.DARKNESS)
                || ElementAPI.hasElement(target, ElementIds.LIGHT)
                || target.getMobType() == MobType.UNDEAD;

        // Light, through the one pipeline elemental state is allowed to change through.
        ElementAPI.apply(ElementApplication.fromAbility(
                target, ElementIds.LIGHT, LIGHT_INTENSITY, LIGHT_DURATION_TICKS,
                owner, LIGHT_TRIDENT_ABILITY_ID));

        if (verdictTarget) {
            verdict(owner, target);
        }
    }

    // ------------------------------------------------------------------
    // internals
    // ------------------------------------------------------------------

    private static void verdict(ServerPlayer owner, LivingEntity target) {
        ServerLevel level = owner.serverLevel();
        // Wrapped in DualityDamageTypes.through so melee/throw i-frames never swallow the proc.
        DualityDamageTypes.through(target, target.damageSources().indirectMagic(owner, owner), VERDICT_DAMAGE);
        level.sendParticles(ParticleTypes.END_ROD,
                target.getX(), target.getBbHeight() * 0.75 + target.getY(), target.getZ(),
                6, 0.2, 0.3, 0.2, 0.06);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.5f, 1.5f);
        TridentImpactVfxPacket.send(level, target.getX(), target.getY() + target.getBbHeight() * 0.5,
                target.getZ(), TridentAspectRegistry.LIGHT.accentColor(),
                TridentImpactVfxPacket.STYLE_PILLAR,
                PrimordialTridentItem.isAwakened(owner.getMainHandItem()));
    }
}
