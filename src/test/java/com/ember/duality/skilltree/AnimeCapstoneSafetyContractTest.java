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
                "DELAYED_CUTS", "PENDING_AZURE_SPEARS", "PENDING_AZURE_FINALES", "CONQUEROR_WAVES",
                "HOLLOW_COLLAPSES", "GETSUGA_WAVES", "SENBONZAKURAS",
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

    @Test
    @DisplayName("AnimeCameraShake hooks ViewportEvent.ComputeCameraAngles with 24m attenuation and logout cleanup")
    void animeCameraShakeSafetyContract() throws IOException {
        String shakeSrc = readSource("src/main/java/com/ember/duality/skilltree/skill/client/AnimeCameraShake.java");
        String stateSrc = readSource("src/main/java/com/ember/duality/skilltree/skill/client/ClientCapstoneVfxState.java");

        assertTrue(shakeSrc.contains("public static final double MAX_RANGE = 24.0;"),
                "AnimeCameraShake must attenuate tremors within 24 blocks");
        assertTrue(shakeSrc.contains("ViewportEvent.ComputeCameraAngles"),
                "AnimeCameraShake must subscribe to ViewportEvent.ComputeCameraAngles");
        assertTrue(shakeSrc.contains("ClientPlayerNetworkEvent.LoggingOut"),
                "AnimeCameraShake must clear on client logout");
        assertTrue(shakeSrc.contains("ClientPlayerNetworkEvent.Clone"),
                "AnimeCameraShake must clear on client clone");
        assertTrue(shakeSrc.contains("public static void trigger(float intensity, int durationTicks)"),
                "AnimeCameraShake must expose trigger(intensity, durationTicks)");
        assertTrue(shakeSrc.contains("public static void triggerAt(double x, double y, double z, float intensity, int durationTicks)"),
                "AnimeCameraShake must expose distance-attenuated triggerAt(...)");
        assertTrue(stateSrc.contains("AnimeCameraShake.clear();"),
                "ClientCapstoneVfxState.clear() must reset AnimeCameraShake");
        assertTrue(stateSrc.contains("SCHEDULED_CUES.clear();"),
                "ClientCapstoneVfxState.clear() must clear delayed client cues");
    }

    @Test
    @DisplayName("Azure Lotus Domain spear stabs and sky-spear finale sync damage, audio, and tremor to exact tick 6")
    void azureLotusDomainTimingAndFinaleContract() throws IOException {
        String execSrc = readSource("src/main/java/com/ember/duality/skilltree/skill/AnimeCapstoneExecutor.java");
        String stateSrc = readSource("src/main/java/com/ember/duality/skilltree/skill/client/ClientCapstoneVfxState.java");

        assertTrue(execSrc.contains("public static final int TOGGLE_FINALE_MIN_ACTIVE_TICKS = 12;"),
                "Toggle finale guard must require >= 12 active ticks for manual cancel");
        assertTrue(execSrc.contains("public static final int AZURE_SPEAR_IMPACT_DELAY_TICKS = 6;"),
                "Azure Lotus spear damage must land at exact tick +6");
        assertTrue(execSrc.contains("public static final int AZURE_SPEAR_VFX_DURATION_TICKS = 18;"),
                "Azure Lotus spear VFX duration must be 18 ticks");
        assertTrue(execSrc.contains("public static final int AZURE_FINALE_IMPACT_DELAY_TICKS = 6;"),
                "Azure Lotus sky-spear finale damage must land at exact tick +6");
        assertTrue(execSrc.contains("public static final int AZURE_FINALE_VFX_DURATION_TICKS = 28;"),
                "Azure Lotus finale VFX duration must be 28 ticks");
        assertTrue(execSrc.contains("public static final double AZURE_FINALE_SKY_DROP_HEIGHT = 18.0;"),
                "Azure Lotus sky-spear origin height contract must be 18.0 blocks above target feet");

        assertTrue(execSrc.contains("tickPendingAzureSpears(server, now);"),
                "Server tick must process delayed Azure Lotus spear impacts");
        assertTrue(execSrc.contains("tickPendingAzureFinales(server, now);"),
                "Server tick must process delayed Azure Lotus finale impacts");
        assertTrue(execSrc.contains("scheduleAzureLotusFinale("),
                "Azure Lotus finale must route through scheduleAzureLotusFinale");
        assertTrue(execSrc.contains("computeToggleFinaleMult("),
                "Toggle finale damage must use fair totalManaSpent-aware mana scaling on natural expiry");
        assertTrue(execSrc.contains("execBonus"),
                "Azure Lotus finale must apply execution bonus damage to the impaled primary target");

        assertTrue(stateSrc.contains("AnimeCapstoneExecutor.AZURE_SPEAR_IMPACT_DELAY_TICKS"),
                "ClientCapstoneVfxState must sync spear strike audio to AZURE_SPEAR_IMPACT_DELAY_TICKS");
        assertTrue(stateSrc.contains("AnimeCapstoneExecutor.AZURE_FINALE_IMPACT_DELAY_TICKS"),
                "ClientCapstoneVfxState must sync plunge audio and tremor to AZURE_FINALE_IMPACT_DELAY_TICKS");
        assertTrue(stateSrc.contains("0.55f, 14"),
                "Azure Lotus finale must trigger light earthquake camera shake (0.55f, 14 ticks) at impact");
    }

    @Test
    @DisplayName("Projectile, vortex, shockwave, and bell capstones maintain 1:1 server/client timing parity")
    void allCapstoneSyncParityContract() throws IOException {
        String execSrc = readSource("src/main/java/com/ember/duality/skilltree/skill/AnimeCapstoneExecutor.java");
        String stateSrc = readSource("src/main/java/com/ember/duality/skilltree/skill/client/ClientCapstoneVfxState.java");

        assertTrue(execSrc.contains("public static final int HOLLOW_FLIGHT_TICKS = 38;"),
                "Hollow Collapse flight ticks must be unified");
        assertTrue(execSrc.contains("public static final int RASENSHURIKEN_FLIGHT_TICKS = 16;"),
                "Rasenshuriken flight ticks must match 16t visual flight");
        assertTrue(execSrc.contains("public static final int RASENSHURIKEN_VORTEX_TICKS = 48;"),
                "Rasenshuriken vortex server duration must match 48t STAGE_FINALE dome VFX");
        assertTrue(execSrc.contains("public static final int EQUINOX_FLIGHT_TICKS = 15;"),
                "Equinox Fury Lotus flight ticks must match 15t visual flight");
        assertTrue(execSrc.contains("public static final int CONQUEROR_WAVE_PROPAGATION_TICKS = 6;"),
                "Conqueror's Wrath must propagate radially across 6 ticks");
        assertTrue(execSrc.contains("triggerSovereignActivationPulse("),
                "Sovereign Astral Avatar must emit a synced bell activation shockwave pulse");
        assertTrue(stateSrc.contains("cleanupSupersededVfx("),
                "ClientCapstoneVfxState must remove early-detonated projectile VFX on STAGE_FINALE / STAGE_TICK");
    }
}
