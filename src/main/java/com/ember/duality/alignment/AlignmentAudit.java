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
 *
 * <p>It also reports the second kind of gap, which is not a content bug at all: items whose authored weight
 * differs from what {@link AlignmentWeight#ledger()} actually pays. Every Balance item is in that set by
 * design — {@code balanced(6, 12)} is authored as {@code (6, 6, 12)} and pays {@code (0, 0, 12)} — and the
 * count is logged so that the normalisation stays visible rather than becoming a silent discrepancy between
 * what a tooltip shows and what the engine sums.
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
        List<Normalisation> normalised = collectNormalisations();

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

        if (!normalised.isEmpty()) {
            Duality.LOGGER.info("Alignment audit: {} items are authored with a weight the engine "
                    + "normalises before summing (expected for every Balance item; each pays one ledger only)",
                    normalised.size());
            for (Normalisation entry : normalised) {
                Duality.LOGGER.debug("  {}", entry.describe());
            }
        }
    }

    /**
     * One item whose authored weight is not what the engine sums.
     *
     * @param id       the item
     * @param authored the triple in the content file
     * @param paid     what {@link AlignmentWeight#ledger()} contributes
     */
    public record Normalisation(@Nonnull ResourceLocation id,
                                @Nonnull AlignmentWeight authored,
                                @Nonnull AlignmentWeight paid) {

        @Nonnull
        public String describe() {
            return id + ": authored " + triple(authored) + " pays " + triple(paid)
                    + " (" + authored.affinity().token() + ")";
        }

        @Nonnull
        private static String triple(@Nonnull AlignmentWeight weight) {
            return weight.light() + "/" + weight.dark() + "/" + weight.balance();
        }
    }

    /**
     * Every managed item whose authored weight differs from what it pays.
     *
     * <p>Not a bug list. It is the visible record of the one calculation-layer normalisation in the alignment
     * engine, kept so that a reader comparing a tooltip against a ledger total can see why they differ
     * without reading {@code AlignmentWeight}. A Light or Dark item never appears here; every Balance item
     * with a non-zero {@code side} figure always does.
     */
    @Nonnull
    public static List<Normalisation> collectNormalisations() {
        List<Normalisation> out = new ArrayList<>();
        for (Map.Entry<ResourceLocation, EquipmentProfile> entry : managed().entrySet()) {
            AlignmentWeight authored = entry.getValue().alignmentWeight();
            AlignmentWeight paid = authored.ledger();
            if (!authored.equals(paid)) {
                out.add(new Normalisation(entry.getKey(), authored, paid));
            }
        }
        return out;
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
