package com.ember.duality.wardendragon;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * A two-clip skill's second half must not outlive the sequence that armed it. Three things can end a
 * wind-up early - a phase transition, a stagger that replaces it, and death - and each must perform
 * the same disarm: clear the brain's armed follow-up and drop the captured anchor.
 *
 * <p>The stagger is the one that was missing. A hit landing while a wind-up was still short of
 * CHARGE replaces the clip, and the stagger then releases into locomotion - exactly the state
 * {@code consumePendingFollowUp()} fires in. The armed dive then began out of a stagger, at a
 * position recorded before it, which the brain's own contract calls "a dive impact waiting to fire
 * out of nowhere".
 *
 * <p>Asserted on source text because the entity is a Minecraft object and the suite is headless -
 * the same convention as {@link WardenDragonDeathTimingTest}.
 */
class WardenDragonStaggerDisarmTest {

    /**
     * The disarm pair, as it must appear at every sequence-ender: clear the armed follow-up, then
     * disarm through the one helper that drops the captured anchor and retracts the published
     * telegraph with it. Whitespace-tolerant because the pair sits at method-body indent in one
     * ender and inside a guard in the others; what must not vary is the pair itself.
     */
    private static final Pattern DISARM = Pattern.compile(
            "this\\.brain\\.clearPendingFollowUp\\(\\);\\s+this\\.clearImpactAnchor\\(\\);");

    private String entitySource() throws IOException {
        return Files.readString(Path.of("src", "main", "java", "com",
                "ember", "duality", "wardendragon", "WardenDragonEntity.java"));
    }

    @Test
    void staggerDisarmsTheFollowUpAndAnchor() throws IOException {
        String source = entitySource();
        assertTrue(source.contains("this.combat.beginHitReaction(CLIP_HIT_LIGHT)"),
                "the stagger entry point must remain where the disarm is anchored");
        assertTrue(DISARM.matcher(source).find(),
                "the stagger must clear the armed follow-up and drop the captured anchor");
    }

    @Test
    void everySequenceEnderPerformsTheSameDisarm() throws IOException {
        String source = entitySource();
        // enterBossPhase, die and hurt each perform the disarm - three sites, one rule. A fourth
        // site would be fine; fewer than three means one ender stopped disarming.
        int disarms = DISARM.split(source, -1).length - 1;
        assertTrue(disarms >= 3,
                "phase transition, stagger and death must each disarm the sequence, found "
                        + disarms);
    }
}
