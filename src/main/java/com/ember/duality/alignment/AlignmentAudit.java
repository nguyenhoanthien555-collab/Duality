package com.ember.duality.alignment;

import com.ember.duality.Duality;
import com.ember.duality.artifact.ArtifactRegistry;
import com.ember.duality.artifact.RelicRegistry;
import com.ember.duality.equipment.EquipmentProfile;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reports equipment whose declared affinity disagrees with its alignment weight.
 *
 * <p>An item states its side twice: once as an authored token ({@code elementAffinity}) and once as
 * the weight the alignment engine actually sums. While those two lived in different files nobody
 * could see them disagree; now that both are on the profile, the disagreements are findable — and
 * several exist in current content.
 *
 * <p>This audit deliberately only reports. Reconciling a mismatch is a balance decision — it changes
 * which items a player can equip and how fast their alignment moves — so it belongs to a gameplay
 * pass, not to startup. What matters architecturally is that the drift is no longer invisible.
 */
public final class AlignmentAudit {

    private AlignmentAudit() {
    }

    /** One item whose declared affinity does not match its weight. */
    public record Drift(@Nonnull ResourceLocation id,
                        @Nonnull String declared,
                        @Nonnull Affinity derived,
                        @Nonnull AlignmentWeight weight) {

        @Nonnull
        public String describe() {
            return id + ": declares '" + declared + "' but weight " + weight.light() + "/"
                    + weight.dark() + "/" + weight.balance() + " reads as " + derived.token();
        }
    }

    /**
     * Runs the audit and logs its findings.
     *
     * <p>Logged at WARN because every entry is a content bug — the item's tooltip and its mechanical
     * behaviour tell the player different things — but not thrown, because existing worlds are
     * already playing with these values and a hard failure would lock players out of them.
     */
    public static void runAndLog() {
        List<Drift> drift = collect();
        int unweighted = countUnweighted();

        if (drift.isEmpty()) {
            Duality.LOGGER.info("Alignment audit: {} items, no affinity/weight drift", managedCount());
        } else {
            Duality.LOGGER.warn("Alignment audit: {} of {} items declare an affinity that disagrees "
                    + "with their alignment weight. Tooltip and mechanics disagree for these items:",
                    drift.size(), managedCount());
            for (Drift entry : drift) {
                Duality.LOGGER.warn("  {}", entry.describe());
            }
        }

        if (unweighted > 0) {
            Duality.LOGGER.info("Alignment audit: {} items carry no alignment weight and do not "
                    + "move alignment", unweighted);
        }
    }

    /** Every managed item whose declared token disagrees with its derived affinity. */
    @Nonnull
    public static List<Drift> collect() {
        List<Drift> drift = new ArrayList<>();
        for (Map.Entry<ResourceLocation, EquipmentProfile> entry : managed().entrySet()) {
            EquipmentProfile profile = entry.getValue();
            AlignmentWeight weight = profile.alignmentWeight();

            // An item that declares nothing and weighs nothing is consistently neutral, not drifted.
            Affinity declared = profile.affinity();
            Affinity derived = weight.affinity();
            if (declared == derived) {
                continue;
            }
            // A declared side with no weight at all is reported as drift too: the item advertises an
            // allegiance it does not mechanically have.
            drift.add(new Drift(entry.getKey(), profile.getAffinity(), derived, weight));
        }
        return drift;
    }

    private static int countUnweighted() {
        int count = 0;
        for (EquipmentProfile profile : managed().values()) {
            if (profile.alignmentWeight().isNone()) {
                count++;
            }
        }
        return count;
    }

    private static int managedCount() {
        return ArtifactRegistry.size() + RelicRegistry.size();
    }

    /** Every managed profile, keyed by id, across both equipment families. */
    @Nonnull
    private static Map<ResourceLocation, EquipmentProfile> managed() {
        Map<ResourceLocation, EquipmentProfile> all = new java.util.LinkedHashMap<>();
        ArtifactRegistry.getAll().forEach(p -> all.put(p.getArtifactId(), p));
        RelicRegistry.getAll().forEach(p -> all.put(p.getRelicId(), p));
        return all;
    }
}
