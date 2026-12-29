package com.ember.duality.element.resistance;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.*;

/**
 * Immutable profile defining elemental/reaction resistances, vulnerabilities, immunities,
 * element pairs, and layered generic multipliers for an entity.
 */
public final class ResistanceProfile {

    public static final ResistanceProfile DEFAULT = new Builder().build();

    private final float genericDamageMultiplier;
    private final float reactionMultiplier;
    private final float damageOverTimeMultiplier;
    private final float healingMultiplier;

    private final Map<ResourceLocation, Float> resistances;
    private final Map<ResourceLocation, Float> vulnerabilities;
    private final Set<ResourceLocation> immunities;
    private final Set<ResourceLocation> reactionBlacklist;
    private final Set<ElementPair> blacklistedPairs;
    private final CompoundTag metadata;

    private ResistanceProfile(Builder builder) {
        this.genericDamageMultiplier = builder.genericDamageMultiplier;
        this.reactionMultiplier = builder.reactionMultiplier;
        this.damageOverTimeMultiplier = builder.damageOverTimeMultiplier;
        this.healingMultiplier = builder.healingMultiplier;

        this.resistances = Collections.unmodifiableMap(new HashMap<>(builder.resistances));
        this.vulnerabilities = Collections.unmodifiableMap(new HashMap<>(builder.vulnerabilities));
        this.immunities = Collections.unmodifiableSet(new HashSet<>(builder.immunities));
        this.reactionBlacklist = Collections.unmodifiableSet(new HashSet<>(builder.reactionBlacklist));
        this.blacklistedPairs = Collections.unmodifiableSet(new HashSet<>(builder.blacklistedPairs));
        this.metadata = builder.metadata.copy();
    }

    public float getGenericDamageMultiplier() {
        return genericDamageMultiplier;
    }

    public float getReactionMultiplier() {
        return reactionMultiplier;
    }

    public float getDamageOverTimeMultiplier() {
        return damageOverTimeMultiplier;
    }

    public float getHealingMultiplier() {
        return healingMultiplier;
    }

    public float getResistance(ResourceLocation id) {
        if (id == null) return 1.0f;
        return resistances.getOrDefault(id, 1.0f);
    }

    public float getVulnerability(ResourceLocation id) {
        if (id == null) return 1.0f;
        return vulnerabilities.getOrDefault(id, 1.0f);
    }

    public boolean isImmune(ResourceLocation id) {
        return id != null && immunities.contains(id);
    }

    public boolean isReactionBlacklisted(ResourceLocation reactionId) {
        return reactionId != null && reactionBlacklist.contains(reactionId);
    }

    public boolean isPairBlacklisted(ResourceLocation primary, ResourceLocation secondary, boolean allowReverse) {
        if (primary == null || secondary == null || blacklistedPairs.isEmpty()) return false;
        for (ElementPair pair : blacklistedPairs) {
            if (pair.matches(primary, secondary, allowReverse)) {
                return true;
            }
        }
        return false;
    }

    public Map<ResourceLocation, Float> getResistances() {
        return resistances;
    }

    public Map<ResourceLocation, Float> getVulnerabilities() {
        return vulnerabilities;
    }

    public Set<ResourceLocation> getImmunities() {
        return immunities;
    }

    public Set<ResourceLocation> getReactionBlacklist() {
        return reactionBlacklist;
    }

    public Set<ElementPair> getBlacklistedPairs() {
        return blacklistedPairs;
    }

    public CompoundTag getMetadata() {
        return metadata.copy();
    }

    public CompoundTag toNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putFloat("genericDamageMult", genericDamageMultiplier);
        tag.putFloat("reactionMult", reactionMultiplier);
        tag.putFloat("dotMult", damageOverTimeMultiplier);
        tag.putFloat("healMult", healingMultiplier);

        CompoundTag resTag = new CompoundTag();
        for (Map.Entry<ResourceLocation, Float> entry : resistances.entrySet()) {
            resTag.putFloat(entry.getKey().toString(), entry.getValue());
        }
        tag.put("resistances", resTag);

        CompoundTag vulnTag = new CompoundTag();
        for (Map.Entry<ResourceLocation, Float> entry : vulnerabilities.entrySet()) {
            vulnTag.putFloat(entry.getKey().toString(), entry.getValue());
        }
        tag.put("vulnerabilities", vulnTag);

        ListTag immunitiesList = new ListTag();
        for (ResourceLocation id : immunities) {
            immunitiesList.add(StringTag.valueOf(id.toString()));
        }
        tag.put("immunities", immunitiesList);

        ListTag blacklistList = new ListTag();
        for (ResourceLocation id : reactionBlacklist) {
            blacklistList.add(StringTag.valueOf(id.toString()));
        }
        tag.put("blacklist", blacklistList);

        ListTag pairList = new ListTag();
        for (ElementPair pair : blacklistedPairs) {
            CompoundTag pairTag = new CompoundTag();
            pairTag.putString("primary", pair.primary().toString());
            pairTag.putString("secondary", pair.secondary().toString());
            pairList.add(pairTag);
        }
        tag.put("blacklistedPairs", pairList);

        tag.put("metadata", metadata.copy());
        return tag;
    }

    public static ResistanceProfile fromNBT(CompoundTag tag) {
        if (tag == null) return DEFAULT;
        Builder builder = new Builder();
        if (tag.contains("genericDamageMult")) builder.genericDamageMultiplier(tag.getFloat("genericDamageMult"));
        if (tag.contains("reactionMult")) builder.reactionMultiplier(tag.getFloat("reactionMult"));
        if (tag.contains("dotMult")) builder.damageOverTimeMultiplier(tag.getFloat("dotMult"));
        if (tag.contains("healMult")) builder.healingMultiplier(tag.getFloat("healMult"));

        if (tag.contains("resistances", Tag.TAG_COMPOUND)) {
            CompoundTag resTag = tag.getCompound("resistances");
            for (String key : resTag.getAllKeys()) {
                ResourceLocation id = ResourceLocation.tryParse(key);
                if (id != null) {
                    builder.resistance(id, resTag.getFloat(key));
                }
            }
        }

        if (tag.contains("vulnerabilities", Tag.TAG_COMPOUND)) {
            CompoundTag vulnTag = tag.getCompound("vulnerabilities");
            for (String key : vulnTag.getAllKeys()) {
                ResourceLocation id = ResourceLocation.tryParse(key);
                if (id != null) {
                    builder.vulnerability(id, vulnTag.getFloat(key));
                }
            }
        }

        if (tag.contains("immunities", Tag.TAG_LIST)) {
            ListTag list = tag.getList("immunities", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                ResourceLocation id = ResourceLocation.tryParse(list.getString(i));
                if (id != null) {
                    builder.immunity(id);
                }
            }
        }

        if (tag.contains("blacklist", Tag.TAG_LIST)) {
            ListTag list = tag.getList("blacklist", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                ResourceLocation id = ResourceLocation.tryParse(list.getString(i));
                if (id != null) {
                    builder.blacklistReaction(id);
                }
            }
        }

        if (tag.contains("blacklistedPairs", Tag.TAG_LIST)) {
            ListTag list = tag.getList("blacklistedPairs", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag pairTag = list.getCompound(i);
                ResourceLocation primary = ResourceLocation.tryParse(pairTag.getString("primary"));
                ResourceLocation secondary = ResourceLocation.tryParse(pairTag.getString("secondary"));
                if (primary != null && secondary != null) {
                    builder.blacklistPair(primary, secondary);
                }
            }
        }

        if (tag.contains("metadata", Tag.TAG_COMPOUND)) {
            builder.metadata(tag.getCompound("metadata"));
        }

        return builder.build();
    }

    public static class Builder {
        private float genericDamageMultiplier = 1.0f;
        private float reactionMultiplier = 1.0f;
        private float damageOverTimeMultiplier = 1.0f;
        private float healingMultiplier = 1.0f;

        private final Map<ResourceLocation, Float> resistances = new HashMap<>();
        private final Map<ResourceLocation, Float> vulnerabilities = new HashMap<>();
        private final Set<ResourceLocation> immunities = new HashSet<>();
        private final Set<ResourceLocation> reactionBlacklist = new HashSet<>();
        private final Set<ElementPair> blacklistedPairs = new HashSet<>();
        private CompoundTag metadata = new CompoundTag();

        public Builder() {}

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

        public Builder resistance(@Nonnull ResourceLocation id, float multiplier) {
            if (id != null) {
                this.resistances.put(id, Math.min(10.0f, Math.max(0.0f, multiplier)));
            }
            return this;
        }

        public Builder vulnerability(@Nonnull ResourceLocation id, float multiplier) {
            if (id != null) {
                this.vulnerabilities.put(id, Math.min(10.0f, Math.max(0.0f, multiplier)));
            }
            return this;
        }

        public Builder immunity(@Nonnull ResourceLocation id) {
            if (id != null) {
                this.immunities.add(id);
            }
            return this;
        }

        public Builder blacklistReaction(@Nonnull ResourceLocation reactionId) {
            if (reactionId != null) {
                this.reactionBlacklist.add(reactionId);
            }
            return this;
        }

        public Builder blacklistPair(@Nonnull ResourceLocation primary, @Nonnull ResourceLocation secondary) {
            if (primary != null && secondary != null) {
                this.blacklistedPairs.add(new ElementPair(primary, secondary));
            }
            return this;
        }

        public Builder metadata(@Nonnull CompoundTag metadata) {
            if (metadata != null) {
                this.metadata = metadata.copy();
            }
            return this;
        }

        public ResistanceProfile build() {
            return new ResistanceProfile(this);
        }
    }
}
