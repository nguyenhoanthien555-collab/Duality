package com.ember.duality.skilltree;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression contract protecting the three critical live-play fixes:
 * <ol>
 *   <li>No {@code ConcurrentModificationException} or {@code UnsupportedOperationException}
 *       from mutating tick lists during iteration (e.g. Senbonzakura M2 bleed + Capstone ticks).</li>
 *   <li>Dash-based Capstones ({@code heavenly_flash}, {@code black_flash}) sweep the entire
 *       {@code origin -> end} dash corridor UNION forward cone so they never dash past targets.</li>
 *   <li>Zone 120% eye-level crimson lightning bolts are hidden in local first-person view so
 *       they never spike across the player's crosshair after Black Flash.</li>
 * </ol>
 */
class AnimeCapstoneSafetyContractTest {

    private static String readSource(String relPath) throws IOException {
        return Files.readString(Path.of(relPath));
    }

    @Test
    @DisplayName("AnimeCapstoneExecutor uses CopyOnWriteArrayList without Iterator.remove() on tick lists")
    void executorTickListsAreSafe() throws IOException {
        String src = readSource("src/main/java/com/ember/duality/skilltree/skill/AnimeCapstoneExecutor.java");
        String[] cowLists = {
                "DELAYED_CUTS", "HOLLOW_COLLAPSES", "GETSUGA_WAVES", "SENBONZAKURAS",
                "RASENSHURIKENS", "SOLAR_JUDGMENTS", "AZURE_LOTUSES", "EQUINOX_LOTUSES"
        };
        for (String listName : cowLists) {
            assertTrue(src.contains("private static final List<" ) && src.contains(listName + " = new CopyOnWriteArrayList<>()"),
                    listName + " must use CopyOnWriteArrayList");
        }
        // Only ConcurrentHashMap entry iterators may call it.remove() (4 total: toggles, pending casts, zone120, sovereign)
        long itRemoveCount = src.lines().filter(l -> l.contains("it.remove()")).count();
        assertTrue(itRemoveCount <= 5,
                "Expected only ConcurrentHashMap entrySet iterators to use it.remove(), found " + itRemoveCount);
    }

    @Test
    @DisplayName("SkillTreeMilestoneProcs drains DELAYED_POPS and BLEED_DOTS safely via CopyOnWriteArrayList")
    void milestoneProcsAreCmeSafe() throws IOException {
        String src = readSource("src/main/java/com/ember/duality/skilltree/SkillTreeMilestoneProcs.java");
        assertTrue(src.contains("DELAYED_POPS = new CopyOnWriteArrayList<>()"),
                "DELAYED_POPS must be CopyOnWriteArrayList");
        assertTrue(src.contains("BLEED_DOTS = new CopyOnWriteArrayList<>()"),
                "BLEED_DOTS must be CopyOnWriteArrayList");
        assertFalse(src.contains("it.remove()"),
                "SkillTreeMilestoneProcs must never call Iterator.remove() on tick lists");
        assertTrue(src.contains("DELAYED_POPS.removeIf("), "DELAYED_POPS should drain via removeIf");
        assertTrue(src.contains("BLEED_DOTS.removeIf("), "BLEED_DOTS should drain via removeIf");
    }

    @Test
    @DisplayName("Black Flash and Heavenly Flash sweep dash corridor + cone so they never teleport past targets")
    void dashCapstonesSweepCorridor() throws IOException {
        String src = readSource("src/main/java/com/ember/duality/skilltree/skill/AnimeCapstoneExecutor.java");
        assertTrue(src.contains("private static List<LivingEntity> findDashCorridorAndConeTargets("),
                "Helper findDashCorridorAndConeTargets must exist");
        long usages = src.lines().filter(l -> l.contains("findDashCorridorAndConeTargets(")).count();
        assertTrue(usages >= 3,
                "Expected declaration + Black Flash + Heavenly Flash usages (>= 3), found " + usages);
    }

    @Test
    @DisplayName("Zone 120% eye-level lightning bolts are hidden in local first-person camera")
    void zone120DoesNotBlockFirstPersonCrosshair() throws IOException {
        String src = readSource("src/main/java/com/ember/duality/skilltree/skill/client/AnimeCapstoneVfxRenderer.java");
        int idx = src.indexOf("if (now < aura.zone120ExpireTick)");
        assertTrue(idx > 0, "zone120ExpireTick block must exist");
        String block = src.substring(idx, Math.min(src.length(), idx + 900));
        assertTrue(block.contains("isLocalFirstPerson") && block.contains("if (!isLocalFirstPerson)"),
                "Zone 120% eye-level bolts must be guarded by if (!isLocalFirstPerson)");
    }

    @Test
    @DisplayName("ClientCapstoneVfxState throttles domain open & Senbonzakura loop audio so VFX refreshes never stack")
    void domainAudioIsThrottled() throws IOException {
        String src = readSource("src/main/java/com/ember/duality/skilltree/skill/client/ClientCapstoneVfxState.java");
        assertTrue(src.contains("LAST_DOMAIN_OPEN_TICK"), "LAST_DOMAIN_OPEN_TICK map must exist");
        assertTrue(src.contains("LAST_SENBON_LOOP_TICK"), "LAST_SENBON_LOOP_TICK map must exist");
        assertTrue(src.contains("LAST_DOMAIN_OPEN_TICK.clear()"), "clear() must clear LAST_DOMAIN_OPEN_TICK");
        assertTrue(src.contains("LAST_SENBON_LOOP_TICK.clear()"), "clear() must clear LAST_SENBON_LOOP_TICK");
    }
}
