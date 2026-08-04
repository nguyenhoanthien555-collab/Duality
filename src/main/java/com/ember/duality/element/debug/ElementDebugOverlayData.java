package com.ember.duality.element.debug;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ai.ElementDecision;
import com.ember.duality.element.ai.behavior.ElementBehaviorProfile;
import com.ember.duality.element.resistance.ResistanceProfile;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Server-authoritative debug snapshot containing full entity elemental status for HUD inspection overlays.
 */
public record ElementDebugOverlayData(
        int entityId,
        @Nonnull Collection<ElementAffliction> afflictions,
        @Nonnull ResistanceProfile resistanceProfile,
        @Nonnull List<ResourceLocation> pendingReactions,
        int currentChainDepth,
        @Nullable ElementDecision activeAiDecision,
        @Nonnull ElementBehaviorProfile behaviorProfile,
        boolean isNetworkDirty
) {
    public ElementDebugOverlayData {
        afflictions = afflictions == null ? Collections.emptyList() : Collections.unmodifiableCollection(afflictions);
        resistanceProfile = resistanceProfile == null ? ResistanceProfile.DEFAULT : resistanceProfile;
        pendingReactions = pendingReactions == null ? Collections.emptyList() : Collections.unmodifiableList(pendingReactions);
        behaviorProfile = behaviorProfile == null ? com.ember.duality.element.ai.behavior.BuiltInBehaviorProfiles.BALANCED : behaviorProfile;
    }
}
