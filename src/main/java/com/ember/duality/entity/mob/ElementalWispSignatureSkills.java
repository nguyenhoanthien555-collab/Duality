package com.ember.duality.entity.mob;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.registry.ModSounds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Biome-signature elemental skills for all 7 {@link ElementalWispEntity} variants.
 * Zero clunky ground warning decals — readability comes from smooth animated wing-flares,
 * distinct custom 3D elemental VFX, and bespoke element SFX.
 */
public final class ElementalWispSignatureSkills {

    private static final ResourceLocation SIG_ABILITY_ID =
            new ResourceLocation("duality", "elemental_wisp_signature");

    public static final double FIRE_RING_INNER_RADIUS = 1.45;
    public static final double FIRE_RING_OUTER_RADIUS = 3.85;
    public static final double LIGHTNING_CHAIN_RADIUS = 4.6;
    public static final double EARTH_SHOCK_RADIUS = 4.5;
    public static final double NATURE_BLOOM_RADIUS = 3.6;
    public static final double WIND_UPDRAFT_RADIUS = 2.75;

    private ElementalWispSignatureSkills() {}

    /** Canonical signature skill key per Wisp variant (0..6). */
    public static String signatureName(int variant) {
        return switch (Math.floorMod(variant, ElementalWispEntity.VARIANT_COUNT)) {
            case ElementalWispEntity.VARIANT_FIRE -> "cinder_ring";
            case ElementalWispEntity.VARIANT_WATER -> "tidal_bubble_snare";
            case ElementalWispEntity.VARIANT_ICE -> "glacial_spike_line";
            case ElementalWispEntity.VARIANT_LIGHTNING -> "voltaic_chain_arc";
            case ElementalWispEntity.VARIANT_EARTH -> "earthen_bulwark";
            case ElementalWispEntity.VARIANT_NATURE -> "verdant_spore_bloom";
            default -> "tempest_updraft";
        };
    }

    /** Dedicated VFX kind emitted by each Wisp variant's signature skill. */
    public static byte signatureVfxKind(int variant) {
        return switch (Math.floorMod(variant, ElementalWispEntity.VARIANT_COUNT)) {
            case ElementalWispEntity.VARIANT_FIRE -> V4MobVfxPacket.KIND_WISP_FIRE_RING;
            case ElementalWispEntity.VARIANT_WATER -> V4MobVfxPacket.KIND_WISP_WATER_BUBBLE;
            case ElementalWispEntity.VARIANT_ICE -> V4MobVfxPacket.KIND_WISP_ICE_SPIKE;
            case ElementalWispEntity.VARIANT_LIGHTNING -> V4MobVfxPacket.KIND_WISP_LIGHTNING_ARC;
            case ElementalWispEntity.VARIANT_EARTH -> V4MobVfxPacket.KIND_WISP_EARTH_BULWARK;
            case ElementalWispEntity.VARIANT_NATURE -> V4MobVfxPacket.KIND_WISP_NATURE_BLOOM;
            default -> V4MobVfxPacket.KIND_WISP_WIND_UPDRAFT;
        };
    }

    /** True if horizontal distance falls inside the hollow Cinder Ring annulus. */
    public static boolean isInFireRingAnnulus(double horizontalDist) {
        return horizontalDist >= FIRE_RING_INNER_RADIUS && horizontalDist <= FIRE_RING_OUTER_RADIUS;
    }

    public static SoundEvent releaseSoundForVariant(int variant) {
        return switch (Math.floorMod(variant, ElementalWispEntity.VARIANT_COUNT)) {
            case ElementalWispEntity.VARIANT_FIRE -> ModSounds.ELEMENT_FIRE_RELEASE.get();
            case ElementalWispEntity.VARIANT_WATER -> ModSounds.ELEMENT_WATER_RELEASE.get();
            case ElementalWispEntity.VARIANT_ICE -> ModSounds.ELEMENT_ICE_RELEASE.get();
            case ElementalWispEntity.VARIANT_LIGHTNING -> ModSounds.ELEMENT_LIGHTNING_RELEASE.get();
            case ElementalWispEntity.VARIANT_EARTH -> ModSounds.ELEMENT_EARTH_RELEASE.get();
            case ElementalWispEntity.VARIANT_NATURE -> ModSounds.ELEMENT_NATURE_RELEASE.get();
            default -> ModSounds.ELEMENT_WIND_RELEASE.get();
        };
    }

    public static SoundEvent impactSoundForVariant(int variant) {
        return switch (Math.floorMod(variant, ElementalWispEntity.VARIANT_COUNT)) {
            case ElementalWispEntity.VARIANT_FIRE -> ModSounds.ELEMENT_FIRE_IMPACT.get();
            case ElementalWispEntity.VARIANT_WATER -> ModSounds.ELEMENT_WATER_IMPACT.get();
            case ElementalWispEntity.VARIANT_ICE -> ModSounds.ELEMENT_ICE_IMPACT.get();
            case ElementalWispEntity.VARIANT_LIGHTNING -> ModSounds.STORMCHAIN_ARC.get();
            case ElementalWispEntity.VARIANT_EARTH -> ModSounds.ELEMENT_EARTH_IMPACT.get();
            case ElementalWispEntity.VARIANT_NATURE -> ModSounds.HAZARD_BLOOM_CORE.get();
            default -> ModSounds.ELEMENT_WIND_IMPACT.get();
        };
    }

    public static boolean isValidVictim(ElementalWispEntity wisp, LivingEntity candidate) {
        if (candidate == wisp || !candidate.isAlive()) return false;
        if (candidate instanceof Player pl && (pl.isCreative() || pl.isSpectator())) return false;
        return candidate instanceof Player || candidate == wisp.getTarget();
    }

    /** Fire Wisp: Cinder Ring — blazing hollow ember ring centered on target's spot. */
    public static void executeFireRing(ElementalWispEntity wisp, ServerLevel sl, Vec3 center, int argb) {
        wisp.playSound(impactSoundForVariant(ElementalWispEntity.VARIANT_FIRE), 0.65F, 1.05F);
        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_FIRE_RING,
                center.x, center.y + 0.12, center.z,
                FIRE_RING_OUTER_RADIUS, FIRE_RING_INNER_RADIUS, 0.0, argb);
        float dmg = (float) wisp.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.15F;
        AABB box = new AABB(center, center).inflate(FIRE_RING_OUTER_RADIUS + 0.5, 2.2, FIRE_RING_OUTER_RADIUS + 0.5);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box)) {
            if (!isValidVictim(wisp, e)) continue;
            double hd = Math.hypot(e.getX() - center.x, e.getZ() - center.z);
            if (!isInFireRingAnnulus(hd)) continue;
            e.hurt(e.damageSources().indirectMagic(wisp, wisp), dmg);
            e.setSecondsOnFire(3);
            ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.FIRE, 1, 90, wisp, SIG_ABILITY_ID));
        }
    }

    /** Water Wisp: Tidal Bubble Snare impact at bubble arrival point. */
    public static void resolveWaterBubble(ElementalWispEntity wisp, ServerLevel sl, Vec3 pos, int argb) {
        wisp.playSound(impactSoundForVariant(ElementalWispEntity.VARIANT_WATER), 0.68F, 1.08F);
        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_NOVA,
                pos.x, pos.y + 0.25, pos.z, 2.3, 1.0, wisp.getId(), argb);
        float dmg = (float) wisp.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.05F;
        AABB box = new AABB(pos, pos).inflate(2.35, 2.0, 2.35);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box)) {
            if (!isValidVictim(wisp, e)) continue;
            if (e.position().distanceToSqr(pos) > 2.35 * 2.35) continue;
            e.hurt(e.damageSources().indirectMagic(wisp, wisp), dmg);
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 55, 1));
            e.setDeltaMovement(e.getDeltaMovement().x * 0.4, 0.24, e.getDeltaMovement().z * 0.4);
            e.hurtMarked = true;
            ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.WATER, 1, 100, wisp, SIG_ABILITY_ID));
        }
    }

    /** Ice Wisp: Single erupting Glacial Spike in the 3-spike line. */
    public static void eruptIceSpike(ElementalWispEntity wisp, ServerLevel sl, Vec3 pos, double yawRad, int argb) {
        wisp.playSound(impactSoundForVariant(ElementalWispEntity.VARIANT_ICE), 0.58F, 1.12F);
        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_ICE_SPIKE,
                pos.x, pos.y, pos.z, 2.5, yawRad, 0.0, argb);
        float dmg = (float) wisp.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.05F;
        AABB box = new AABB(pos, pos).inflate(1.45, 2.5, 1.45);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box)) {
            if (!isValidVictim(wisp, e)) continue;
            if (Math.hypot(e.getX() - pos.x, e.getZ() - pos.z) > 1.45) continue;
            e.hurt(e.damageSources().indirectMagic(wisp, wisp), dmg);
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0));
            e.push(0.0, 0.22, 0.0);
            e.hurtMarked = true;
            ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.ICE, 1, 90, wisp, SIG_ABILITY_ID));
        }
    }

    /** Lightning Wisp: Voltaic Chain Arc — crisp bolt onto target + 1 chain jump to nearby victim. */
    public static void executeLightningChain(ElementalWispEntity wisp, ServerLevel sl, LivingEntity primary, int argb) {
        wisp.playSound(impactSoundForVariant(ElementalWispEntity.VARIANT_LIGHTNING), 0.72F, 1.05F);
        Vec3 from = new Vec3(wisp.getX(), wisp.getEyeY() + 0.2, wisp.getZ());
        Vec3 to = primary.position().add(0.0, primary.getBbHeight() * 0.55, 0.0);
        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_LIGHTNING_ARC,
                from.x, from.y, from.z, to.x, to.y, to.z, argb);

        boolean wetBonus = ElementAPI.hasElement(primary, ElementIds.WATER) || primary.isInWaterRainOrBubble();
        float dmg = (float) wisp.getAttributeValue(Attributes.ATTACK_DAMAGE) * (wetBonus ? 1.45F : 1.15F);
        if (isValidVictim(wisp, primary)) {
            primary.hurt(primary.damageSources().indirectMagic(wisp, wisp), dmg);
            primary.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 0));
            ElementAPI.apply(ElementApplication.fromAbility(primary, ElementIds.LIGHTNING, 1, 90, wisp, SIG_ABILITY_ID));
        }

        // Chain once to nearest valid second target within LIGHTNING_CHAIN_RADIUS
        LivingEntity secondary = null;
        double bestSq = LIGHTNING_CHAIN_RADIUS * LIGHTNING_CHAIN_RADIUS;
        for (LivingEntity cand : sl.getEntitiesOfClass(LivingEntity.class,
                primary.getBoundingBox().inflate(LIGHTNING_CHAIN_RADIUS))) {
            if (cand == primary || !isValidVictim(wisp, cand)) continue;
            double dSq = cand.distanceToSqr(primary);
            if (dSq < bestSq) {
                bestSq = dSq;
                secondary = cand;
            }
        }
        if (secondary != null) {
            Vec3 secPos = secondary.position().add(0.0, secondary.getBbHeight() * 0.55, 0.0);
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_LIGHTNING_ARC,
                    to.x, to.y, to.z, secPos.x, secPos.y, secPos.z, argb);
            secondary.hurt(secondary.damageSources().indirectMagic(wisp, wisp), dmg * 0.72F);
            ElementAPI.apply(ElementApplication.fromAbility(secondary, ElementIds.LIGHTNING, 1, 70, wisp, SIG_ABILITY_ID));
        }
    }

    /** Earth Wisp: Release tremor shockwave after Earthen Bulwark channels intact. */
    public static void executeEarthTremor(ElementalWispEntity wisp, ServerLevel sl, int argb) {
        wisp.playSound(impactSoundForVariant(ElementalWispEntity.VARIANT_EARTH), 0.72F, 0.92F);
        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_EARTH_BULWARK,
                wisp.getX(), wisp.getY() + 0.35, wisp.getZ(),
                EARTH_SHOCK_RADIUS, 1.0, 0.0, argb);
        float dmg = (float) wisp.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.10F;
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                wisp.getBoundingBox().inflate(EARTH_SHOCK_RADIUS))) {
            if (!isValidVictim(wisp, e)) continue;
            if (wisp.distanceToSqr(e) > EARTH_SHOCK_RADIUS * EARTH_SHOCK_RADIUS) continue;
            e.hurt(e.damageSources().indirectMagic(wisp, wisp), dmg);
            Vec3 push = e.position().subtract(wisp.position()).multiply(1.0, 0.0, 1.0);
            if (push.lengthSqr() > 1e-4) {
                Vec3 n = push.normalize();
                e.push(n.x * 0.65, 0.22, n.z * 0.65);
                e.hurtMarked = true;
            }
            ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.EARTH, 1, 90, wisp, SIG_ABILITY_ID));
        }
    }

    /** Nature Wisp: One pulse of Verdant Spore Bloom (heals nearby allies, poisons enemy players). */
    public static void pulseNatureBloom(ElementalWispEntity wisp, ServerLevel sl, Vec3 center, int argb) {
        AABB box = new AABB(center, center).inflate(NATURE_BLOOM_RADIUS, 2.2, NATURE_BLOOM_RADIUS);
        List<LivingEntity> entities = sl.getEntitiesOfClass(LivingEntity.class, box);
        for (LivingEntity e : entities) {
            if (!e.isAlive()) continue;
            if (Math.hypot(e.getX() - center.x, e.getZ() - center.z) > NATURE_BLOOM_RADIUS) continue;
            if (e instanceof Monster && !(e instanceof Player)) {
                e.heal(1.5F);
            } else if (isValidVictim(wisp, e)) {
                e.hurt(e.damageSources().indirectMagic(wisp, wisp), 2.0F);
                e.addEffect(new MobEffectInstance(MobEffects.POISON, 45, 0));
                ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.NATURE, 1, 70, wisp, SIG_ABILITY_ID));
            }
        }
    }

    /** Wind Wisp: Tempest Updraft — helical cyclone lifting targets + wind arrow-deflection veil. */
    public static void executeWindUpdraft(ElementalWispEntity wisp, ServerLevel sl, @Nullable Vec3 center, int argb) {
        Vec3 pos = center != null ? center : wisp.position();
        wisp.playSound(impactSoundForVariant(ElementalWispEntity.VARIANT_WIND), 0.72F, 1.15F);
        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_WIND_UPDRAFT,
                pos.x, pos.y + 0.08, pos.z,
                WIND_UPDRAFT_RADIUS, 4.2, 0.0, argb);
        float dmg = (float) wisp.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.90F;
        AABB box = new AABB(pos, pos).inflate(WIND_UPDRAFT_RADIUS, 3.0, WIND_UPDRAFT_RADIUS);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box)) {
            if (!isValidVictim(wisp, e)) continue;
            if (Math.hypot(e.getX() - pos.x, e.getZ() - pos.z) > WIND_UPDRAFT_RADIUS) continue;
            e.hurt(e.damageSources().indirectMagic(wisp, wisp), dmg);
            Vec3 away = e.position().subtract(pos).multiply(1.0, 0.0, 1.0);
            Vec3 n = away.lengthSqr() > 1e-4 ? away.normalize() : new Vec3(0, 0, 1);
            e.setDeltaMovement(e.getDeltaMovement().x * 0.5 + n.x * 0.35, 0.56, e.getDeltaMovement().z * 0.5 + n.z * 0.35);
            e.hurtMarked = true;
            ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.WIND, 1, 90, wisp, SIG_ABILITY_ID));
        }
    }
}
