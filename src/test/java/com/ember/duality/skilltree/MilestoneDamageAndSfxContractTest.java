package com.ember.duality.skilltree;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit contract test verifying:
 * <ul>
 *   <li>{@link SkillTreeMilestoneProcs} fixes melee i-frame suppression, splits armor-piercing
 *       true damage, enforces the {@code IN_PROC} re-entrancy guard, and uses the balanced tier
 *       parameters across Milestones 5/10/15.</li>
 *   <li>{@code ClientCapstoneVfxState} immediately exits on {@code STAGE_MILESTONE} in
 *       {@code maybeTriggerImpactOverlay} (zero impact frames for passives).</li>
 *   <li>{@code AnimeCapstoneVfxRenderer} delegates {@code STAGE_MILESTONE} to the dedicated
 *       {@code SkillTreeMilestoneVfxRenderer} covering all 12 branches.</li>
 *   <li>All 12 milestone {@code .ogg} files exist in {@code sounds/milestone/} and are registered
 *       in both {@code sounds.json} and {@code ModSounds.java}.</li>
 * </ul>
 */
class MilestoneDamageAndSfxContractTest {

    private static final List<String> MILESTONE_SOUND_STEMS = List.of(
            "cursed_snap",
            "phantom_graze",
            "gravity_tug",
            "crescent_nick",
            "petal_chime",
            "wind_puff",
            "arc_crackle",
            "solar_zing",
            "haki_thud",
            "jade_dart",
            "ember_pop",
            "bell_ripple"
    );

    @Test
    @DisplayName("SkillTreeMilestoneProcs clears invulnerableTime, guards re-entrancy, and applies armorPierce")
    void milestoneProcsDamageHelperFixesIframesAndAppliesPierce() throws Exception {
        String src = Files.readString(Path.of(
                "src/main/java/com/ember/duality/skilltree/SkillTreeMilestoneProcs.java"), StandardCharsets.UTF_8);

        assertFalse(src.contains("dealLowProcDamage("),
                "Legacy dealLowProcDamage must be fully replaced by dealMilestoneDamage");
        assertTrue(src.contains("dealMilestoneDamage("),
                "SkillTreeMilestoneProcs must define dealMilestoneDamage");

        int helperStart = src.indexOf("static void dealMilestoneDamage(");
        assertTrue(helperStart > 0, "dealMilestoneDamage method signature must exist");
        String helperBody = src.substring(helperStart, Math.min(src.length(), helperStart + 1400));

        assertTrue(helperBody.contains("int savedIframes = target.invulnerableTime;"),
                "Must save target.invulnerableTime before clearing");
        assertTrue(helperBody.contains("target.invulnerableTime = 0;"),
                "Must clear target.invulnerableTime to avoid melee i-frame suppression");
        assertTrue(helperBody.contains("Math.max(savedIframes, 2)"),
                "Must restore Math.max(savedIframes, 2) in finally");
        assertTrue(helperBody.contains("IN_PROC.set(Boolean.TRUE);") && helperBody.contains("IN_PROC.set(prev);"),
                "Must guard re-entrancy with IN_PROC in try/finally");
        assertTrue(helperBody.contains("DualityDamageTypes.strike("),
                "Must deal armor-piercing true part via DualityDamageTypes.strike");
        assertTrue(helperBody.contains("float pierce = Mth.clamp(armorPierce, 0.0f, 1.0f);"),
                "Must clamp and apply armorPierce split");
        assertTrue(helperBody.contains("isBoss(target)"),
                "Must enforce boss damage cap");

        // Verify balanced Tier 1 / Tier 2 / Tier 3 constants
        assertTrue(src.contains("0.18f, 2.5f, 0.25f, 14.0f"), "Tier 1 (M5) balanced constants missing");
        assertTrue(src.contains("0.28f, 4.0f, 0.32f, 22.0f"), "Tier 2 (M10) balanced constants missing");
        assertTrue(src.contains("0.40f, 5.5f, 0.40f, 32.0f"), "Tier 3 (M15) balanced constants missing");
    }

    @Test
    @DisplayName("ClientCapstoneVfxState never triggers impact frames for STAGE_MILESTONE")
    void clientCapstoneVfxStateBlocksMilestoneImpactFrames() throws Exception {
        String src = Files.readString(Path.of(
                "src/main/java/com/ember/duality/skilltree/skill/client/ClientCapstoneVfxState.java"),
                StandardCharsets.UTF_8);

        int methodStart = src.indexOf("private static void maybeTriggerImpactOverlay(");
        assertTrue(methodStart > 0, "maybeTriggerImpactOverlay method must exist");
        String body = src.substring(methodStart, Math.min(src.length(), methodStart + 400));

        assertTrue(body.contains("if (msg.stage == AnimeCapstoneVfxPacket.STAGE_MILESTONE) return;"),
                "maybeTriggerImpactOverlay must immediately return on STAGE_MILESTONE");
    }

    @Test
    @DisplayName("AnimeCapstoneVfxRenderer delegates STAGE_MILESTONE to SkillTreeMilestoneVfxRenderer covering all 12 branches")
    void rendererDelegatesMilestoneVfxCleanly() throws Exception {
        String mainRenderer = Files.readString(Path.of(
                "src/main/java/com/ember/duality/skilltree/skill/client/AnimeCapstoneVfxRenderer.java"),
                StandardCharsets.UTF_8);
        String msRenderer = Files.readString(Path.of(
                "src/main/java/com/ember/duality/skilltree/skill/client/SkillTreeMilestoneVfxRenderer.java"),
                StandardCharsets.UTF_8);

        assertFalse(mainRenderer.contains("private static void renderMilestoneDarkPass("),
                "Inline renderMilestoneDarkPass should be removed from AnimeCapstoneVfxRenderer");
        assertFalse(mainRenderer.contains("private static void renderMilestoneAdditivePass("),
                "Inline renderMilestoneAdditivePass should be removed from AnimeCapstoneVfxRenderer");
        assertTrue(mainRenderer.contains("SkillTreeMilestoneVfxRenderer.renderDarkPass("),
                "Must delegate dark pass to SkillTreeMilestoneVfxRenderer");
        assertTrue(mainRenderer.contains("SkillTreeMilestoneVfxRenderer.renderAdditivePass("),
                "Must delegate additive pass to SkillTreeMilestoneVfxRenderer");

        for (AnimeBranchId branch : AnimeBranchId.values()) {
            assertTrue(msRenderer.contains("case \"" + branch.id() + "\""),
                    "SkillTreeMilestoneVfxRenderer must handle branch " + branch.id());
        }
    }

    @Test
    @DisplayName("All 12 milestone .ogg files exist and are registered in sounds.json and ModSounds.java")
    void allTwelveMilestoneSoundsExistAndAreRegistered() throws Exception {
        File soundsJsonFile = new File("src/main/resources/assets/duality/sounds.json");
        assertTrue(soundsJsonFile.exists(), "sounds.json must exist");
        JsonObject soundsJson;
        try (FileReader reader = new FileReader(soundsJsonFile, StandardCharsets.UTF_8)) {
            soundsJson = JsonParser.parseReader(reader).getAsJsonObject();
        }

        String modSoundsSrc = Files.readString(Path.of(
                "src/main/java/com/ember/duality/registry/ModSounds.java"), StandardCharsets.UTF_8);

        for (String stem : MILESTONE_SOUND_STEMS) {
            String fileName = "ms_" + stem + ".ogg";
            String eventKey = "milestone." + stem;
            File ogg = new File("src/main/resources/assets/duality/sounds/milestone/" + fileName);
            assertTrue(ogg.exists() && ogg.length() > 0,
                    "Milestone sound asset must exist and be non-empty: " + ogg.getPath());
            assertTrue(soundsJson.has(eventKey),
                    "sounds.json must register milestone sound key: " + eventKey);
            String soundEntryName = soundsJson.getAsJsonObject(eventKey)
                    .getAsJsonArray("sounds").get(0).getAsJsonObject().get("name").getAsString();
            assertEquals("duality:milestone/ms_" + stem, soundEntryName,
                    "sounds.json entry must point to duality:milestone/ms_" + stem);
            assertTrue(modSoundsSrc.contains("\"" + eventKey + "\""),
                    "ModSounds.java must register milestone sound key: " + eventKey);
        }
    }
}
