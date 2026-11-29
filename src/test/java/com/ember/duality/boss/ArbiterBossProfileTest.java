package com.ember.duality.boss;

import com.ember.duality.content.ContentLoader;
import com.ember.duality.content.ContentSource;
import com.ember.duality.threat.ThreatTier;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether {@code the_arbiter.json} survives the real content pipeline as the boss the design
 * document describes.
 *
 * <p>This suite drives {@link ContentLoader#load} — the same validate-then-register path the
 * ContentReloadListener runs on every datapack load — and then reads the profile back out of
 * {@link BossRegistry}. Nothing is asserted against the JSON text: the file parsing correctly and
 * the registry holding the right profile are two different statements, and only the second one
 * means the game can see the boss.
 *
 * <p>Headless-safe on purpose: the pipeline touches no game registry, only the mod's own static
 * maps, so the whole route runs in a plain JVM. The entity, renderer and handler classes are
 * deliberately absent from here — they are not.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §6 — Phase Design (awakening/reckoning/shattering, the thresholds)
 * 04_THREAT_FRAMEWORK.md §4.7 — TRANSCENDENT, the summoned-only tier
 */
class ArbiterBossProfileTest {

    private static final String BOSSES_PATH = "data/duality/content/bosses/";

    /** The four boss JSONs the mod ships; the_arbiter plus the three it must not displace. */
    private static final Set<String> SHIPPED_BOSSES = Set.of(
            "warden", "wither", "ender_dragon", "the_arbiter");

    @BeforeEach
    @AfterEach
    void cleanBossRegistry() {
        // Static registry hygiene: the loader registers globally, so each test starts and leaves
        // the registry empty rather than leaking profiles into whichever suite runs next.
        BossRegistry.clear();
    }

    private static JsonObject readBossJson(String name) throws IOException {
        String path = BOSSES_PATH + name + ".json";
        try (InputStream in = ArbiterBossProfileTest.class.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(in, path + " is not on the classpath; the test runtime cannot see main resources");
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    /**
     * Load one shipped boss JSON through the real pipeline under its shipped id
     * ("duality:" + filename, the ContentReloadListener's convention) and return the registered
     * profile.
     */
    private static BossProfile loadThroughPipeline(String name) throws IOException {
        BossRegistry.clear();
        int loaded = ContentLoader.load("duality", ContentSource.ContentType.BOSS,
                Map.of("duality:" + name, readBossJson(name)));
        assertEquals(1, loaded, "the pipeline did not load " + name + " — see ContentRegistry errors");
        BossProfile profile = BossRegistry.get(new net.minecraft.resources.ResourceLocation("duality", name));
        assertNotNull(profile, "the pipeline reported success but the registry holds no " + name);
        return profile;
    }

    // ===== THE ARBITER ITSELF =====

    @Test
    @DisplayName("The Arbiter loads through the real pipeline as a TRANSCENDENT boss")
    void theArbiterLoadsWithTranscendentTier() throws IOException {
        BossProfile profile = loadThroughPipeline("the_arbiter");

        assertEquals("The Arbiter", profile.getDisplayName());
        assertEquals(ThreatTier.TRANSCENDENT, profile.getThreatTier(),
                "doc 09's climax boss claims the summoned-only seventh tier (04 §4.7)");
        assertNull(ThreatTier.TRANSCENDENT.getBackingRarity(),
                "TRANSCENDENT must map to no MobRarity — the Arbiter never enters the spawn system");
    }

    @Test
    @DisplayName("The three phases load in doc order: awakening, reckoning, shattering")
    void threePhasesInDocOrder() throws IOException {
        BossProfile profile = loadThroughPipeline("the_arbiter");

        assertEquals(3, profile.getPhases().size(), "doc 09 §6 defines exactly three phases");
        assertEquals("awakening", profile.getPhases().get(0).phaseName());
        assertEquals("reckoning", profile.getPhases().get(1).phaseName());
        assertEquals("shattering", profile.getPhases().get(2).phaseName());
    }

    @Test
    @DisplayName("Phase thresholds are 1.0 / 0.6 / 0.25 and pressure rises 1.0 → 1.3 → 1.6")
    void phaseThresholdsAndPressurePinned() throws IOException {
        BossProfile profile = loadThroughPipeline("the_arbiter");

        double[] triggers = {1.0, 0.6, 0.25};
        double[] attackModifiers = {1.0, 1.3, 1.6};
        for (int i = 0; i < 3; i++) {
            BossProfile.PhaseData phase = profile.getPhases().get(i);
            assertEquals(triggers[i], phase.triggerHp(), 1e-9,
                    phase.phaseName() + "'s trigger HP moved; the handler transitions on these numbers");
            assertEquals(attackModifiers[i], phase.attackModifier(), 1e-9,
                    phase.phaseName() + "'s attackModifier moved; B3's budget starts from these");
        }
    }

    @Test
    @DisplayName("The encounter contracts are wired: dialogue set, arena, loot table, capabilities")
    void encounterContractsWired() throws IOException {
        BossProfile profile = loadThroughPipeline("the_arbiter");

        assertEquals("arbiter", profile.getDialogueSet(), "the Relic's witness lines key on this set");
        assertEquals(new net.minecraft.resources.ResourceLocation("duality", "threshold"),
                profile.getArenaType(), "the Threshold is a summoned arena (D4), not a worldgen one");
        assertEquals(new net.minecraft.resources.ResourceLocation("duality", "loot.the_arbiter"),
                profile.getLootTableId(), "B4's TRANSCENDENT remains key on this table");
        assertEquals(3, profile.getMaxPhaseCount());

        // The three signature mechanics (doc 09 §6.2/§6.3/§8.2) — the moveset is B3, but the
        // profile must already advertise what the fight will do.
        Set<String> capabilities = profile.getCapabilities();
        assertTrue(capabilities.contains("equinox_annihilation"),
                "the phase-3 unavoidable must be declared: " + capabilities);
        assertTrue(capabilities.contains("balance_inversion"),
                "the inversion mechanic must be declared: " + capabilities);
        assertTrue(capabilities.contains("adaptive_response"),
                "the adaptive counter table must be declared: " + capabilities);
    }

    // ===== THE THREE VANILLA BOSSES STILL LOAD =====

    @Test
    @DisplayName("The vanilla trio still loads alongside the Arbiter")
    void vanillaBossesStillLoad() throws IOException {
        for (String name : SHIPPED_BOSSES) {
            BossProfile profile = loadThroughPipeline(name);
            assertNotNull(profile.getThreatTier(), name + " loaded without a threat tier");
        }
        BossRegistry.clear();
        int all = ContentLoader.load("duality", ContentSource.ContentType.BOSS, Map.of(
                "duality:warden", readBossJson("warden"),
                "duality:wither", readBossJson("wither"),
                "duality:ender_dragon", readBossJson("ender_dragon"),
                "duality:the_arbiter", readBossJson("the_arbiter")));
        assertEquals(4, all, "one batch, four bosses: adding the Arbiter displaced or broke another");
        assertEquals(4, BossRegistry.size(), "the registry holds " + BossRegistry.size() + " bosses, not four");
    }
}
