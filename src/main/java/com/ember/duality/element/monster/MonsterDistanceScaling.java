package com.ember.duality.element.monster;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.resistance.ElementPair;
import com.ember.duality.element.resistance.ResistanceManager;
import com.ember.duality.element.resistance.ResistanceProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;

/**
 * World-distance difficulty scaling for Elemental Monsters.
 *
 * <p>Not a second world-difficulty system. There is no registry, no per-region state and no tick loop here:
 * the multiplier is a pure function of a position and the config, computed on demand, and applied through
 * the two mechanisms the mod already uses for mob strength — attribute modifiers with fixed UUIDs, exactly
 * as {@link com.ember.duality.mob.rarity.MobRarityApplier} does, and a {@link ResistanceProfile} through
 * {@link ResistanceManager}. Rarity, threat tier and elite status are untouched and compose on top.
 *
 * <p>Scaling is bounded. Distance is measured horizontally, in whole steps, and the total is clamped to a
 * configured ceiling, so a monster a million blocks out is exactly as strong as one at the cap.
 */
public final class MonsterDistanceScaling {

    private static final UUID HEALTH_MODIFIER_ID = UUID.fromString("2f0f1a2e-7c53-4d4a-9a6f-1b2c3d4e5f60");
    private static final UUID DAMAGE_MODIFIER_ID = UUID.fromString("2f0f1a2e-7c53-4d4a-9a6f-1b2c3d4e5f61");
    private static final UUID ARMOR_MODIFIER_ID = UUID.fromString("2f0f1a2e-7c53-4d4a-9a6f-1b2c3d4e5f62");

    /**
     * Armor points granted at a multiplier of 2.0.
     *
     * <p>Armor is added rather than multiplied because most mobs have a base armor of 0, and multiplying
     * zero by any difficulty leaves it zero — the dimension the specification asks to scale would silently
     * do nothing.
     */
    public static final double ARMOR_POINTS_PER_MULTIPLIER = 10.0;

    private MonsterDistanceScaling() {}

    /**
     * The difficulty multiplier for a horizontal distance, given the scaling parameters.
     *
     * <p>Pure and total. Only completed steps count, so the multiplier rises in flat plateaus rather than
     * continuously, and the result is clamped to {@code maxMultiplier} and never below 1.0. A step size or
     * per-step amount of zero disables scaling instead of dividing by zero.
     */
    public static double multiplier(double horizontalDistance, int stepBlocks, double amountPerStep,
                                    double maxMultiplier) {
        if (stepBlocks <= 0 || amountPerStep <= 0.0) return 1.0;
        double distance = Math.max(0.0, horizontalDistance);
        long steps = (long) (distance / stepBlocks);
        double raw = 1.0 + steps * amountPerStep;
        double ceiling = Math.max(1.0, maxMultiplier);
        return Math.min(Math.max(1.0, raw), ceiling);
    }

    /** Horizontal distance between two points, ignoring height. */
    public static double horizontalDistance(double x, double z, double originX, double originZ) {
        double dx = x - originX;
        double dz = z - originZ;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** The multiplier at a world position, read from config. Returns 1.0 when scaling is disabled. */
    public static double multiplierAt(double x, double z) {
        if (ElementConfig.enableMonsterDistanceScaling == null
                || !ElementConfig.enableMonsterDistanceScaling.get()) {
            return 1.0;
        }
        double distance = horizontalDistance(x, z,
                ElementConfig.monsterScalingOriginX.get(),
                ElementConfig.monsterScalingOriginZ.get());
        return multiplier(distance,
                ElementConfig.monsterScalingStepBlocks.get(),
                ElementConfig.monsterScalingAmountPerStep.get(),
                ElementConfig.monsterScalingMaxMultiplier.get());
    }

    /** The multiplier at an entity's current position. */
    public static double multiplierFor(@Nullable LivingEntity entity) {
        return entity == null ? 1.0 : multiplierAt(entity.getX(), entity.getZ());
    }

    /**
     * Applies distance scaling to a monster's health, damage, armor and elemental resistance.
     *
     * <p>Idempotent: every modifier is removed before being re-added under the same fixed UUID, so running
     * this again on a chunk reload replaces the previous value instead of stacking on it. The entity's
     * health <i>fraction</i> is preserved across a max-health change, so raising the ceiling neither heals a
     * wounded monster to full nor leaves a fresh one at a sliver of its new maximum.
     *
     * @return the multiplier that was applied
     */
    public static double apply(@Nullable LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return 1.0;

        double multiplier = multiplierFor(entity);

        AttributeInstance health = entity.getAttribute(Attributes.MAX_HEALTH);
        double healthFraction = health != null && entity.getMaxHealth() > 0.0f
                ? entity.getHealth() / entity.getMaxHealth()
                : 1.0;

        applyMultiplyBase(entity, Attributes.MAX_HEALTH, HEALTH_MODIFIER_ID,
                "duality:monster_distance_health", multiplier - 1.0);
        applyMultiplyBase(entity, Attributes.ATTACK_DAMAGE, DAMAGE_MODIFIER_ID,
                "duality:monster_distance_damage", multiplier - 1.0);
        applyAddition(entity, Attributes.ARMOR, ARMOR_MODIFIER_ID,
                "duality:monster_distance_armor", (multiplier - 1.0) * ARMOR_POINTS_PER_MULTIPLIER);

        if (health != null) {
            entity.setHealth((float) Math.max(1.0, entity.getMaxHealth() * healthFraction));
        }

        applyResistance(entity, multiplier);
        return multiplier;
    }

    /** Metadata key remembering the pre-scaling generic multiplier so {@link #applyResistance} is idempotent. */
    private static final String META_BASE_GENERIC_MULT = "duality:distance_base_generic";

    /**
     * Scales the monster's incoming elemental damage by the multiplier.
     *
     * <p>Idempotent: the pre-scaling {@code genericDamageMultiplier} is recorded in profile metadata
     * before dividing, so repeated calls (e.g. chunk reloads) compute {@code base / multiplier}
     * instead of compounding {@code current / multiplier} downward forever.
     */
    public static void applyResistance(@Nonnull LivingEntity entity, double multiplier) {
        ResistanceProfile current = ResistanceManager.getProfile(entity);
        CompoundTag meta = current.getMetadata();
        float baseGeneric = meta.contains(META_BASE_GENERIC_MULT)
                ? meta.getFloat(META_BASE_GENERIC_MULT)
                : current.getGenericDamageMultiplier();

        if (multiplier <= 1.0) {
            if (meta.contains(META_BASE_GENERIC_MULT)) {
                meta.remove(META_BASE_GENERIC_MULT);
                ResistanceManager.setProfile(entity, withGenericMultiplier(current, baseGeneric, meta));
            }
            return;
        }

        meta.putFloat(META_BASE_GENERIC_MULT, baseGeneric);
        float scaled = (float) (baseGeneric / multiplier);
        ResistanceManager.setProfile(entity, withGenericMultiplier(current, scaled, meta));
    }

    /**
     * A copy of {@code source} with a different generic damage multiplier.
     */
    @Nonnull
    public static ResistanceProfile withGenericMultiplier(@Nonnull ResistanceProfile source, float genericMultiplier) {
        return withGenericMultiplier(source, genericMultiplier, source.getMetadata());
    }

    @Nonnull
    private static ResistanceProfile withGenericMultiplier(@Nonnull ResistanceProfile source,
                                                           float genericMultiplier,
                                                           @Nonnull CompoundTag metadata) {
        ResistanceProfile.Builder builder = new ResistanceProfile.Builder()
                .genericDamageMultiplier(genericMultiplier)
                .reactionMultiplier(source.getReactionMultiplier())
                .damageOverTimeMultiplier(source.getDamageOverTimeMultiplier())
                .healingMultiplier(source.getHealingMultiplier())
                .metadata(metadata);

        for (Map.Entry<ResourceLocation, Float> entry : source.getResistances().entrySet()) {
            builder.resistance(entry.getKey(), entry.getValue());
        }
        for (Map.Entry<ResourceLocation, Float> entry : source.getVulnerabilities().entrySet()) {
            builder.vulnerability(entry.getKey(), entry.getValue());
        }
        for (ResourceLocation id : source.getImmunities()) {
            builder.immunity(id);
        }
        for (ResourceLocation id : source.getReactionBlacklist()) {
            builder.blacklistReaction(id);
        }
        for (ElementPair pair : source.getBlacklistedPairs()) {
            builder.blacklistPair(pair.primary(), pair.secondary());
        }
        return builder.build();
    }

    private static void applyMultiplyBase(LivingEntity entity, Attribute attribute, UUID id, String name,
                                          double amount) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(id);
        if (Math.abs(amount) > 0.001) {
            instance.addPermanentModifier(new AttributeModifier(id, name, amount,
                    AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }

    private static void applyAddition(LivingEntity entity, Attribute attribute, UUID id, String name,
                                      double amount) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(id);
        if (Math.abs(amount) > 0.001) {
            instance.addPermanentModifier(new AttributeModifier(id, name, amount,
                    AttributeModifier.Operation.ADDITION));
        }
    }
}
