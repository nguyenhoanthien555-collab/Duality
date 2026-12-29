package com.ember.duality.element;

import com.ember.duality.element.behavior.DarknessBehavior;
import com.ember.duality.element.behavior.EarthBehavior;
import com.ember.duality.element.behavior.IceBehavior;
import com.ember.duality.element.behavior.LightBehavior;
import com.ember.duality.element.behavior.NatureBehavior;
import com.ember.duality.element.behavior.WindBehavior;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression pins for the Core Elements audit fixes and Phase 3 gameplay contracts.
 */
class CoreElementsAuditRegressionTest {

    private static final Path ELEMENT_MAIN = Path.of("src", "main", "java", "com", "ember", "duality", "element");

    private static String read(String... parts) {
        Path p = ELEMENT_MAIN;
        for (String part : parts) p = p.resolve(part);
        assertTrue(Files.isRegularFile(p), "Missing file: " + p.toAbsolutePath());
        try {
            return Files.readString(p, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("Failed reading " + p, e);
        }
    }

    @Test
    @DisplayName("ElementRegistry provides canonical alignments without hardcoded lists in ElementMatchupCalculator")
    void registryOwnsAlignments() {
        assertEquals(ElementRegistry.ALIGNMENT_DARK, ElementRegistry.getAlignment(ElementIds.FIRE));
        assertEquals(ElementRegistry.ALIGNMENT_DARK, ElementRegistry.getAlignment(ElementIds.ICE));
        assertEquals(ElementRegistry.ALIGNMENT_DARK, ElementRegistry.getAlignment(ElementIds.DARKNESS));
        assertEquals(ElementRegistry.ALIGNMENT_LIGHT, ElementRegistry.getAlignment(ElementIds.WATER));
        assertEquals(ElementRegistry.ALIGNMENT_LIGHT, ElementRegistry.getAlignment(ElementIds.EARTH));
        assertEquals(ElementRegistry.ALIGNMENT_LIGHT, ElementRegistry.getAlignment(ElementIds.NATURE));
        assertEquals(ElementRegistry.ALIGNMENT_LIGHT, ElementRegistry.getAlignment(ElementIds.LIGHTNING));
        assertEquals(ElementRegistry.ALIGNMENT_LIGHT, ElementRegistry.getAlignment(ElementIds.LIGHT));
        assertEquals(ElementRegistry.ALIGNMENT_NEUTRAL, ElementRegistry.getAlignment(ElementIds.WIND));
        assertEquals(ElementRegistry.ALIGNMENT_NEUTRAL, ElementRegistry.getAlignment(null));

        String calc = read("combat", "ElementMatchupCalculator.java");
        assertTrue(calc.contains("ElementRegistry.getAlignment("));
        assertFalse(calc.contains("LIGHT_ELEMENTS ="));
        assertFalse(calc.contains("DARK_ELEMENTS ="));
    }

    @Test
    @DisplayName("ElementManager checks immunity and posts ElementApplying BEFORE Two-Aura Reset")
    void elementManagerOrderingIsSafe() {
        String mgr = read("ElementManager.java");
        int immunity = mgr.indexOf("ResistanceManager.hasImmunity(");
        int applying = mgr.indexOf("new ElementEvents.ElementApplying(");
        int reset = mgr.indexOf("ReactionStateManager.onAurasReset(");

        assertTrue(immunity > 0 && applying > 0 && reset > 0);
        assertTrue(immunity < reset, "Immunity check must run before Two-Aura Reset");
        assertTrue(applying < reset, "ElementApplying must post before Two-Aura Reset");
    }

    @Test
    @DisplayName("All 6 S2C packets guard client handlers with DistExecutor")
    void allSixS2CPacketsAreDistGuarded() {
        for (String packet : List.of(
                "ElementSnapshotPacket.java",
                "ResistanceSnapshotPacket.java",
                "ReactionTriggeredPacket.java",
                "ElementalMonsterSnapshotPacket.java",
                "S2CSpellCastVFXPacket.java",
                "S2CSpellImpactVFXPacket.java")) {
            String src = read("network", packet);
            assertTrue(src.contains("DistExecutor.unsafeRunWhenOn(Dist.CLIENT"),
                    packet + " must guard client handler invocation with DistExecutor");
        }
    }

    @Test
    @DisplayName("ResistanceManager separates element-hit and reaction-hit multipliers and preserves PROFILES on reload")
    void resistanceManagerSplitAndReloadSafe() {
        String rm = read("resistance", "ResistanceManager.java");
        assertTrue(rm.contains("calculateReactionMultiplier("));
        assertTrue(rm.contains("includeReactionMult ? profile.getReactionMultiplier() : 1.0f"));
        int reloadIdx = rm.indexOf("public static synchronized void reload(");
        int nextMethodIdx = rm.indexOf("public static boolean hasImmunity(");
        assertTrue(reloadIdx > 0 && nextMethodIdx > reloadIdx);
        String reloadBody = rm.substring(reloadIdx, nextMethodIdx);
        assertTrue(reloadBody.contains("ENTITY_TYPE_PROFILES.clear();"),
                "reload() must replace datapack entity-type profiles");
        assertFalse(reloadBody.contains("PROFILES.clear();") && !reloadBody.contains("ENTITY_TYPE_PROFILES.clear();"));
        assertFalse(reloadBody.contains("\n        clear();") || reloadBody.contains("\r\n        clear();"),
                "reload() must not call clear() and wipe live per-entity PROFILES");
        assertTrue(rm.contains("ServerStoppedEvent"));

        String rules = read("resistance", "ReactionRules.java");
        assertTrue(rules.contains("calculateReactionMultiplier("));
    }

    @Test
    @DisplayName("ElementStorageManager fixes clone polarity, death NBT cleanup, Milk sync, and ServerStopped cleanup")
    void storageManagerLifecycleFixes() {
        String esm = read("ElementStorageManager.java");
        assertTrue(esm.contains("if (event.isWasDeath()) return;"));
        assertTrue(esm.contains("event.getOriginal() instanceof ServerPlayer"));
        assertTrue(esm.contains("remove(ElementPersistence.NBT_KEY)"));
        assertTrue(esm.contains("MobEffectEvent.Remove"));
        assertTrue(esm.contains("ServerStoppedEvent"));
    }

    @Test
    @DisplayName("ElementalMonsterEvents invalidates capability listener and excludes bosses including Warden and WardenDragon")
    void monsterEventsLifecycleAndBossExclusion() {
        String eme = read("monster", "ElementalMonsterEvents.java");
        assertTrue(eme.contains("event.addListener(provider::invalidate)"));
        assertTrue(eme.contains("Warden.class"));
        assertTrue(eme.contains("WardenDragonEntity.class"));
        assertTrue(eme.contains("BossAPI.isBoss("));
    }

    @Test
    @DisplayName("ClientElementCache maps steam reaction to ModSounds.REACTION_WATER_STEAM")
    void steamUsesWaterSteamSound() {
        String cache = read("network", "ClientElementCache.java");
        assertTrue(cache.contains("Map.entry(\"steam\", ModSounds.REACTION_WATER_STEAM)"));
    }

    @Test
    @DisplayName("ElementConfig sets Lightning interval to 20 ticks")
    void lightningIntervalIs20Ticks() {
        String cfg = read("ElementConfig.java");
        assertTrue(cfg.contains("\"lightning_tick_interval\", 20,"));
    }

    @Test
    @DisplayName("Phase 3 secondary combat helper curves are bounded")
    void phase3CurvesAreBounded() {
        assertEquals(0.0f, IceBehavior.brittleBonus(0), 1e-6f);
        assertEquals(0.20f, IceBehavior.brittleBonus(5), 1e-6f);
        assertEquals(0.20f, IceBehavior.brittleBonus(99), 1e-6f);

        assertEquals(0.15f, DarknessBehavior.healingReduction(1), 1e-6f);
        assertEquals(0.50f, DarknessBehavior.healingReduction(99), 1e-6f);

        assertTrue(EarthBehavior.knockbackVulnerability(1) > 0.0);
        assertTrue(EarthBehavior.knockbackVulnerability(10) <= 0.50 + 1e-9);

        assertTrue(WindBehavior.knockbackAmplification(1) > 0.0);
        assertTrue(WindBehavior.knockbackAmplification(10) <= 0.65 + 1e-9);

        assertTrue(NatureBehavior.thornSapHeal(1) > 0.0f);
        assertTrue(NatureBehavior.thornSapHeal(10) <= 2.0f + 1e-6f);

        assertEquals(0.08f, LightBehavior.illuminatedVulnerability(1), 1e-6f);
        assertTrue(LightBehavior.illuminatedVulnerability(10) <= 0.15f + 1e-6f);
    }
}
