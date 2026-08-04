package com.ember.duality.element.resistance.loader;

import com.ember.duality.element.resistance.ElementPair;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.*;

/**
 * Immutable DTO representing an entity resistance profile loaded from JSON data.
 */
public record ResistanceJsonDefinition(
        @Nonnull ResourceLocation id,
        @Nonnull ResourceLocation entityType,
        @Nonnull Map<ResourceLocation, Float> elementMultipliers,
        @Nonnull Map<ResourceLocation, Float> vulnerabilities,
        @Nonnull Set<ResourceLocation> immunities,
        @Nonnull Set<ResourceLocation> blockedReactions,
        @Nonnull Set<ElementPair> blockedPairs,
        float genericDamageMultiplier,
        float reactionMultiplier,
        float damageOverTimeMultiplier,
        float healingMultiplier,
        @Nonnull CompoundTag metadata
) {
    public ResistanceJsonDefinition {
        Objects.requireNonNull(id, "ID cannot be null in ResistanceJsonDefinition");
        Objects.requireNonNull(entityType, "EntityType cannot be null in ResistanceJsonDefinition");
        elementMultipliers = Collections.unmodifiableMap(new HashMap<>(elementMultipliers));
        vulnerabilities = Collections.unmodifiableMap(new HashMap<>(vulnerabilities));
        immunities = Collections.unmodifiableSet(new HashSet<>(immunities));
        blockedReactions = Collections.unmodifiableSet(new HashSet<>(blockedReactions));
        blockedPairs = Collections.unmodifiableSet(new HashSet<>(blockedPairs));
        metadata = metadata == null ? new CompoundTag() : metadata.copy();
    }

    @Override
    public CompoundTag metadata() {
        return metadata.copy();
    }

    public static class Builder {
        private final ResourceLocation id;
        private final ResourceLocation entityType;
        private final Map<ResourceLocation, Float> elementMultipliers = new HashMap<>();
        private final Map<ResourceLocation, Float> vulnerabilities = new HashMap<>();
        private final Set<ResourceLocation> immunities = new HashSet<>();
        private final Set<ResourceLocation> blockedReactions = new HashSet<>();
        private final Set<ElementPair> blockedPairs = new HashSet<>();
        private float genericDamageMultiplier = 1.0f;
        private float reactionMultiplier = 1.0f;
        private float damageOverTimeMultiplier = 1.0f;
        private float healingMultiplier = 1.0f;
        private CompoundTag metadata = new CompoundTag();

        public Builder(@Nonnull ResourceLocation id, @Nonnull ResourceLocation entityType) {
            this.id = id;
            this.entityType = entityType;
        }

        public Builder resistance(ResourceLocation elementId, float mult) {
            if (elementId != null) this.elementMultipliers.put(elementId, Math.min(10.0f, Math.max(0.0f, mult)));
            return this;
        }

        public Builder vulnerability(ResourceLocation elementId, float mult) {
            if (elementId != null) this.vulnerabilities.put(elementId, Math.min(10.0f, Math.max(0.0f, mult)));
            return this;
        }

        public Builder immunity(ResourceLocation id) {
            if (id != null) this.immunities.add(id);
            return this;
        }

        public Builder blockedReaction(ResourceLocation reactionId) {
            if (reactionId != null) this.blockedReactions.add(reactionId);
            return this;
        }

        public Builder blockedPair(ResourceLocation primary, ResourceLocation secondary) {
            if (primary != null && secondary != null) this.blockedPairs.add(new ElementPair(primary, secondary));
            return this;
        }

        public Builder genericDamageMultiplier(float mult) {
            this.genericDamageMultiplier = Math.min(10.0f, Math.max(0.0f, mult));
            return this;
        }

        public Builder reactionMultiplier(float mult) {
            this.reactionMultiplier = Math.min(10.0f, Math.max(0.0f, mult));
            return this;
        }

        public Builder damageOverTimeMultiplier(float mult) {
            this.damageOverTimeMultiplier = Math.min(10.0f, Math.max(0.0f, mult));
            return this;
        }

        public Builder healingMultiplier(float mult) {
            this.healingMultiplier = Math.min(10.0f, Math.max(0.0f, mult));
            return this;
        }

        public Builder metadata(CompoundTag metadata) {
            if (metadata != null) this.metadata = metadata.copy();
            return this;
        }

        public ResistanceJsonDefinition build() {
            return new ResistanceJsonDefinition(
                    id, entityType, elementMultipliers, vulnerabilities, immunities,
                    blockedReactions, blockedPairs, genericDamageMultiplier, reactionMultiplier,
                    damageOverTimeMultiplier, healingMultiplier, metadata
            );
        }
    }
}
