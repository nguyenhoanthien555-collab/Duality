package com.ember.duality.equipment.effect;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.util.RandomSource;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Everything an {@link EquipmentEffectType} is allowed to see when it runs.
 *
 * <p>Immutable except for {@link #damage()}, which is the single sanctioned output channel for
 * effects that alter a damage exchange. Construction is via the static factories so each trigger
 * gets a context with exactly the fields that trigger can populate — a {@code TICK} context has no
 * target, and asking for one returns null rather than a stale value from a previous dispatch.
 */
public final class EquipmentEffectContext {

    private final ServerPlayer wearer;
    private final LivingEntity target;
    private final EquipmentTrigger trigger;
    private final ResourceLocation sourceItemId;
    private final DamageInteraction damage;
    private final DamageSource damageSource;
    private final ResourceLocation elementId;

    private EquipmentEffectContext(@Nonnull ServerPlayer wearer,
                                   @Nullable LivingEntity target,
                                   @Nonnull EquipmentTrigger trigger,
                                   @Nonnull ResourceLocation sourceItemId,
                                   @Nullable DamageInteraction damage,
                                   @Nullable DamageSource damageSource,
                                   @Nullable ResourceLocation elementId) {
        this.wearer = wearer;
        this.target = target;
        this.trigger = trigger;
        this.sourceItemId = sourceItemId;
        this.damage = damage;
        this.damageSource = damageSource;
        this.elementId = elementId;
    }

    public static EquipmentEffectContext combat(@Nonnull ServerPlayer wearer,
                                                @Nullable LivingEntity target,
                                                @Nonnull EquipmentTrigger trigger,
                                                @Nonnull ResourceLocation sourceItemId,
                                                @Nonnull DamageInteraction damage) {
        return new EquipmentEffectContext(wearer, target, trigger, sourceItemId, damage, null, null);
    }

    public static EquipmentEffectContext combat(@Nonnull ServerPlayer wearer,
                                                @Nullable LivingEntity target,
                                                @Nonnull EquipmentTrigger trigger,
                                                @Nonnull ResourceLocation sourceItemId,
                                                @Nonnull DamageInteraction damage,
                                                @Nullable DamageSource damageSource) {
        return new EquipmentEffectContext(wearer, target, trigger, sourceItemId, damage, damageSource, null);
    }

    public static EquipmentEffectContext simple(@Nonnull ServerPlayer wearer,
                                                @Nullable LivingEntity target,
                                                @Nonnull EquipmentTrigger trigger,
                                                @Nonnull ResourceLocation sourceItemId) {
        return new EquipmentEffectContext(wearer, target, trigger, sourceItemId, null, null, null);
    }

    public static EquipmentEffectContext skill(@Nonnull ServerPlayer wearer,
                                               @Nullable LivingEntity target,
                                               @Nonnull EquipmentTrigger trigger,
                                               @Nonnull ResourceLocation sourceItemId,
                                               @Nullable ResourceLocation elementId) {
        return new EquipmentEffectContext(wearer, target, trigger, sourceItemId, null, null, elementId);
    }

    /** Returns a copy of this context bound to a different source item, reusing all combat state. */
    public EquipmentEffectContext withSource(@Nonnull ResourceLocation newSourceItemId) {
        return new EquipmentEffectContext(wearer, target, trigger, newSourceItemId, damage, damageSource, elementId);
    }

    @Nonnull
    public ServerPlayer wearer() {
        return wearer;
    }

    /** The other party in this interaction, or null for triggers that have none. */
    @Nullable
    public LivingEntity target() {
        return target;
    }

    @Nonnull
    public EquipmentTrigger trigger() {
        return trigger;
    }

    /** Registry id of the artifact or relic that declared the running effect. */
    @Nonnull
    public ResourceLocation sourceItemId() {
        return sourceItemId;
    }

    /** The mutable damage exchange, or null when this trigger is not damage-related. */
    @Nullable
    public DamageInteraction damage() {
        return damage;
    }

    /** The Forge/vanilla {@link DamageSource} for a combat trigger, or null when unavailable. */
    @Nullable
    public DamageSource damageSource() {
        return damageSource;
    }

    /** The element of the skill being cast or resolved, or null outside skill triggers. */
    @Nullable
    public ResourceLocation elementId() {
        return elementId;
    }

    @Nonnull
    public ServerLevel level() {
        return wearer.serverLevel();
    }

    @Nonnull
    public RandomSource random() {
        return wearer.getRandom();
    }
}
