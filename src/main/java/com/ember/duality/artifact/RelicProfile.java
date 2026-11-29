package com.ember.duality.artifact;

import com.ember.duality.alignment.AlignmentWeight;
import com.ember.duality.equipment.EquipmentProfile;
import com.ember.duality.equipment.effect.EquipmentEffect;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.*;

/**
 * Immutable definition of a relic — a powerful Curios-slot item, stronger than artifacts, often
 * sourced from boss rewards.
 *
 * <p>This profile is authoritative. Relic behaviour previously lived in a hardcoded id-to-number
 * map inside the effect manager, which meant this class was unreachable data; behaviour now comes
 * from {@link #getEquipmentEffects()}.
 */
public class RelicProfile implements EquipmentProfile {

    private final ResourceLocation relicId;
    private final String name;
    private final String rarity;
    private final String passiveEffect;
    private final String source;
    private final RelicOrigin origin;
    private final AlignmentWeight alignmentWeight;
    private final List<String> effects;
    private final List<EquipmentEffect> equipmentEffects;

    private RelicProfile(Builder builder) {
        this.relicId = builder.relicId;
        this.name = builder.name;
        this.rarity = builder.rarity;
        this.passiveEffect = builder.passiveEffect;
        this.source = builder.source;
        this.origin = builder.origin;
        this.alignmentWeight = builder.alignmentWeight;
        this.effects = Collections.unmodifiableList(new ArrayList<>(builder.effects));
        this.equipmentEffects = Collections.unmodifiableList(new ArrayList<>(builder.equipmentEffects));
    }

    public ResourceLocation getRelicId() { return relicId; }
    public String getName() { return name; }
    public String getRarity() { return rarity; }
    public String getPassiveEffect() { return passiveEffect; }
    public String getSource() { return source; }
    public RelicOrigin getOrigin() { return origin; }
    public List<String> getEffects() { return effects; }

    @Nonnull
    @Override
    public ResourceLocation getEquipmentId() { return relicId; }

    @Nonnull
    @Override
    public String getDisplayName() { return name; }

    @Nonnull
    @Override
    public List<EquipmentEffect> getEquipmentEffects() { return equipmentEffects; }

    @Nonnull
    @Override
    public String getOriginLabel() {
        if (source != null && !source.isEmpty()) {
            return source;
        }
        return origin == null ? "" : switch (origin) {
            case BOSS -> "Boss Drop";
            case DUNGEON -> "Dungeon Loot";
            case SPECIAL -> "Special";
        };
    }

    /**
     * Relics carry no affinity token of their own — their alignment weight is the whole statement,
     * so the token is read back off it. This used to call into the alignment engine, which owned a
     * hardcoded copy of every relic's scores; now the profile answers from its own data.
     */
    @Nonnull
    @Override
    public String getAffinity() {
        return alignmentWeight().affinityToken();
    }

    @Nonnull
    @Override
    public AlignmentWeight alignmentWeight() {
        return alignmentWeight == null ? AlignmentWeight.NONE : alignmentWeight;
    }

    @Nonnull
    @Override
    public String getPassiveSummary() { return passiveEffect == null ? "" : passiveEffect; }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private ResourceLocation relicId;
        private String name = "Unknown Relic";
        private String rarity = "EPIC";
        private String passiveEffect = "";
        private String source = "";
        private RelicOrigin origin = RelicOrigin.BOSS;
        private AlignmentWeight alignmentWeight = AlignmentWeight.NONE;
        private final List<String> effects = new ArrayList<>();
        private final List<EquipmentEffect> equipmentEffects = new ArrayList<>();

        public Builder relicId(ResourceLocation id) { this.relicId = id; return this; }
        public Builder name(String n) { this.name = n; return this; }
        public Builder rarity(String r) { this.rarity = r; return this; }
        public Builder passiveEffect(String e) { this.passiveEffect = e; return this; }
        public Builder source(String s) { this.source = s; return this; }
        public Builder origin(RelicOrigin o) { this.origin = o; return this; }
        public Builder alignmentWeight(AlignmentWeight w) { this.alignmentWeight = w; return this; }
        public Builder addEffect(String e) { this.effects.add(e); return this; }
        public Builder addEquipmentEffect(EquipmentEffect e) { this.equipmentEffects.add(e); return this; }

        public RelicProfile build() {
            if (relicId == null) throw new IllegalStateException("relicId is required");
            return new RelicProfile(this);
        }
    }
}
