package com.ember.duality.element.tick;

import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.resistance.ResistanceManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Shared server-side damage helper for elemental tick behaviors and arc/burst hits.
 *
 * <p>Applies the element-hit multiplier from {@link ResistanceManager#calculateMultiplier} (without
 * {@code reactionMultiplier}), optionally applies {@code damageOverTimeMultiplier} for periodic DoTs,
 * and attributes the damage source back to the originating attacker when that entity is alive/loaded.
 */
public final class ElementDamageHelper {

    private ElementDamageHelper() {}

    /**
     * Resolves the living attacker referenced by {@code source}, or {@code null} when absent,
     * client-side, offline, or loaded in another level.
     */
    @Nullable
    public static LivingEntity resolveAttacker(@Nonnull LivingEntity target, @Nullable AfflictionSource source) {
        if (source == null || source.entityId() == null) return null;
        if (!(target.level() instanceof ServerLevel serverLevel)) return null;
        Entity resolved = serverLevel.getEntity(source.entityId());
        return resolved instanceof LivingEntity living ? living : null;
    }

    /**
     * Attaches {@code attacker} to {@code baseSource} while preserving the exact {@code DamageType}
     * holder (and therefore tags like {@code IS_FIRE}).
     */
    @Nonnull
    public static DamageSource withAttacker(@Nonnull DamageSource baseSource, @Nullable LivingEntity attacker) {
        if (attacker == null) return baseSource;
        // Direct entity stays null so indirect elemental DoTs/arcs grant kill credit and loot
        // attribution without falsely proccing direct-hit combat hooks (e.g. Brittle / Thorn Sap).
        return new DamageSource(baseSource.typeHolder(), null, attacker);
    }

    /**
     * Applies periodic elemental DoT damage: scales by {@link ResistanceManager#calculateMultiplier}
     * and {@code damageOverTimeMultiplier}, with attacker attribution.
     */
    public static boolean dealElementDot(@Nonnull LivingEntity target,
                                         @Nonnull ResourceLocation elementId,
                                         float baseDamage,
                                         @Nullable AfflictionSource source,
                                         @Nonnull DamageSource baseDamageSource) {
        return deal(target, elementId, baseDamage, source, baseDamageSource, true);
    }

    /**
     * Applies non-DoT elemental behavior damage (e.g. Lightning arc-jump, Fire 5-stack Ignition burst):
     * scales by {@link ResistanceManager#calculateMultiplier}, with attacker attribution.
     */
    public static boolean dealElementDamage(@Nonnull LivingEntity target,
                                            @Nonnull ResourceLocation elementId,
                                            float baseDamage,
                                            @Nullable AfflictionSource source,
                                            @Nonnull DamageSource baseDamageSource) {
        return deal(target, elementId, baseDamage, source, baseDamageSource, false);
    }

    private static boolean deal(@Nonnull LivingEntity target,
                                @Nonnull ResourceLocation elementId,
                                float baseDamage,
                                @Nullable AfflictionSource source,
                                @Nonnull DamageSource baseDamageSource,
                                boolean includeDotMult) {
        if (target.level().isClientSide() || !target.isAlive() || baseDamage <= 0.0f) {
            return false;
        }
        float mult = ResistanceManager.calculateMultiplier(target, elementId);
        if (includeDotMult) {
            mult *= ResistanceManager.getProfile(target).getDamageOverTimeMultiplier();
        }
        float finalDamage = Math.min(10000.0f, Math.max(0.0f, baseDamage * mult));
        if (finalDamage <= 0.0f) {
            return false;
        }
        LivingEntity attacker = resolveAttacker(target, source);
        DamageSource attributed = withAttacker(baseDamageSource, attacker);
        return target.hurt(attributed, finalDamage);
    }
}
