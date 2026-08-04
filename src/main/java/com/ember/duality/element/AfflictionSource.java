package com.ember.duality.element;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Immutable record representing the exact origin of an elemental affliction application.
 */
public record AfflictionSource(
        SourceType type,
        @Nullable UUID entityId,
        @Nullable ResourceLocation sourceId
) {
    public static final AfflictionSource UNKNOWN_SOURCE = new AfflictionSource(SourceType.UNKNOWN, null, null);

    public static AfflictionSource of(SourceType type, @Nullable UUID entityId, @Nullable ResourceLocation sourceId) {
        return new AfflictionSource(type == null ? SourceType.UNKNOWN : type, entityId, sourceId);
    }

    public static AfflictionSource unknown() {
        return UNKNOWN_SOURCE;
    }

    public static AfflictionSource weapon(@Nullable UUID entityId, @Nullable ResourceLocation itemId) {
        return new AfflictionSource(SourceType.WEAPON, entityId, itemId);
    }

    public static AfflictionSource ability(@Nullable UUID entityId, @Nullable ResourceLocation abilityId) {
        return new AfflictionSource(SourceType.ABILITY, entityId, abilityId);
    }

    public static AfflictionSource passive(@Nullable UUID entityId, @Nullable ResourceLocation passiveId) {
        return new AfflictionSource(SourceType.PASSIVE, entityId, passiveId);
    }

    public static AfflictionSource environment(@Nullable ResourceLocation envId) {
        return new AfflictionSource(SourceType.ENVIRONMENT, null, envId);
    }

    public static AfflictionSource boss(@Nullable UUID bossUuid, @Nullable ResourceLocation mechanicId) {
        return new AfflictionSource(SourceType.BOSS_MECHANIC, bossUuid, mechanicId);
    }

    public static AfflictionSource worldEvent(@Nullable ResourceLocation eventId) {
        return new AfflictionSource(SourceType.WORLD_EVENT, null, eventId);
    }

    public static AfflictionSource itemEffect(@Nullable UUID entityId, @Nullable ResourceLocation itemEffectId) {
        return new AfflictionSource(SourceType.ITEM_EFFECT, entityId, itemEffectId);
    }

    public static AfflictionSource reaction(@Nullable ResourceLocation reactionId) {
        return new AfflictionSource(SourceType.REACTION, null, reactionId);
    }
}
