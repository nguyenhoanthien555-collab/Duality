package com.ember.duality.client.render.reaction;

import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Source- and runtime-pinned contract for Duality's snappy, non-blinding coded-geometry VFX:
 * true alpha-weighted additive blending ({@code SRC_ALPHA, ONE}), translucent dark-core pass
 * ({@code REACTION_DARK_CORE}), {@code NO_CULL}, 8-tick instant reaction flashes, 14 distinct
 * silhouettes, sculpted hazard renderers, 3D elemental auras with zero smoke spam, and bespoke
 * distance-culled projectile bodies/trails.
 */
class ReactionVfxCatalogTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path REACTION_RT_SRC =
            MAIN.resolve(Path.of("client", "render", "reaction", "ReactionRenderTypes.java"));
    private static final Path SPELL_RT_SRC =
            MAIN.resolve(Path.of("client", "spellcircle", "SpellCircleRenderTypes.java"));
    private static final Path CATALOG_SRC =
            MAIN.resolve(Path.of("client", "render", "reaction", "ReactionVfxCatalog.java"));
    private static final Path CACHE_SRC =
            MAIN.resolve(Path.of("element", "network", "ClientElementCache.java"));
    private static final Path RENDERER_DIR =
            MAIN.resolve(Path.of("element", "reaction", "entity", "client"));
    private static final Path ENTITY_DIR =
            MAIN.resolve(Path.of("element", "reaction", "entity"));
    private static final Path AURA_SRC =
            MAIN.resolve(Path.of("element", "client", "ElementAuraRenderer.java"));
    private static final Path PROJ_RENDERER_SRC =
            MAIN.resolve(Path.of("element", "projectile", "client", "ProjectileRenderer.java"));
    private static final Path PROJ_TRAIL_SRC =
            MAIN.resolve(Path.of("element", "projectile", "client", "ProjectileTrailRenderer.java"));

    private static final List<String[]> HAZARDS = List.of(
            new String[]{"BloomCore", "LIFETIME_TICKS"},
            new String[]{"StormCell", "ZAP_RADIUS"},
            new String[]{"MagmaPuddle", "PUDDLE_RADIUS"},
            new String[]{"VaporCloud", "CLOUD_RADIUS"},
            new String[]{"FrostSpore", "SPORE_RADIUS"},
            new String[]{"SporeBattery", "PRIME_TICKS"});

    private static final List<String> PROJECTILES = List.of(
            "fireball", "ice_spear", "chain_bolt", "lightning_orb",
            "water_blade", "wind_blade", "rock_spike", "poison_dart",
            "thorn_whip", "holy_arrow", "radiant_beam", "shadow_bolt",
            "void_orb", "magic_missile");

    @Test
    @DisplayName("Reaction and SpellCircle render types use true SRC_ALPHA, ONE blending and NO_CULL")
    void renderTypesUseTrueAlphaAdditiveAndNoCull() throws IOException {
        String reactionRt = codeOnly(source(REACTION_RT_SRC));
        assertTrue(reactionRt.contains("GlStateManager.SourceFactor.SRC_ALPHA"),
                "ReactionRenderTypes must use SRC_ALPHA so vertex alpha actually controls brightness");
        assertTrue(reactionRt.contains("GlStateManager.DestFactor.ONE"),
                "ReactionRenderTypes must blend into DestFactor.ONE");
        assertFalse(reactionRt.contains("ADDITIVE_TRANSPARENCY"),
                "ADDITIVE_TRANSPARENCY (ONE, ONE) ignores vertex alpha and blinds players");
        assertTrue(reactionRt.contains("NO_CULL"),
                "ReactionRenderTypes must disable culling so single-winding quads stay solid");
        assertTrue(reactionRt.contains("REACTION_DARK_CORE"),
                "ReactionRenderTypes must define REACTION_DARK_CORE for void/eclipse/basalt silhouettes");

        String spellRt = codeOnly(source(SPELL_RT_SRC));
        assertTrue(spellRt.contains("GlStateManager.SourceFactor.SRC_ALPHA"),
                "SpellCircleRenderTypes must use SRC_ALPHA for smooth fade-ins and chord subtlety");
        assertTrue(spellRt.contains("GlStateManager.DestFactor.ONE"),
                "SpellCircleRenderTypes must blend into DestFactor.ONE");
        assertFalse(spellRt.contains("ADDITIVE_TRANSPARENCY"),
                "SpellCircleRenderTypes must not revert to blinding ONE, ONE blending");
        assertTrue(spellRt.contains("NO_CULL"),
                "SpellCircleRenderTypes must keep NO_CULL");
    }

    @Test
    @DisplayName("The instant-reaction visual is capped coded geometry with zero particle types")
    void theCatalogIsGeometryNotParticles() throws IOException {
        String catalog = codeOnly(source(CATALOG_SRC));

        assertTrue(catalog.contains("ReactionRenderTypes.REACTION_GLOW"));
        assertTrue(catalog.contains("ReactionRenderTypes.REACTION_DARK_CORE"));
        assertTrue(catalog.contains("Stage.AFTER_PARTICLES"));
        assertTrue(catalog.contains("buffers.endBatch(ReactionRenderTypes.REACTION_GLOW)"));
        assertTrue(catalog.contains("buffers.endBatch(ReactionRenderTypes.REACTION_DARK_CORE)"));
        assertTrue(catalog.contains("public static void clear()"));
        assertTrue(catalog.contains("MAX_ACTIVE"));
        assertFalse(catalog.contains("ParticleTypes."));
        assertFalse(catalog.contains("addParticle("));
    }

    @Test
    @DisplayName("Fourteen distinct snappy silhouettes pop crisply in 8 ticks (11 for Eclipse)")
    void theCompositionUsesDistinctSnappyMotifs() throws IOException {
        String catalog = codeOnly(source(CATALOG_SRC));

        for (String style : List.of("BURST", "CONVERGE", "ECLIPSE", "SPARK", "CRYSTAL", "SHARD",
                "STEAM", "ASH", "POP", "RISING", "AURORA", "SHELL", "STREAK", "PRISM")) {
            assertTrue(catalog.contains("case " + style + " ->"),
                    "Missing distinct reaction motif: " + style);
        }
        assertTrue(catalog.contains("ReactionShapes.softHaloRing("));
        assertTrue(catalog.contains("ReactionShapes.lightningBolt("));
        assertTrue(catalog.contains("ReactionShapes.curvedRibbon("));
        assertTrue(catalog.contains("ReactionShapes.bipyramid("));
        assertTrue(catalog.contains("ReactionShapes.crystalSpike("));
        assertTrue(catalog.contains("ReactionShapes.helixRibbon("));
        assertTrue(catalog.contains("ReactionShapes.shardBurst("));
        assertTrue(catalog.contains("ReactionShapes.billboard(pose.last(), consumer, camRot"),
                "Core flash billboard must accept camera rotation quaternion");
        assertEquals(8, ReactionVfxCatalog.FLASH_LIFETIME_TICKS,
                "Instant reactions must pop crisply and vanish in 8 ticks (0.40s)");
        assertEquals(11, ReactionVfxCatalog.ECLIPSE_LIFETIME_TICKS,
                "Eclipse marquee reaction must stay snappy at 11 ticks (0.55s)");
        assertEquals(64, ReactionVfxCatalog.MAX_ACTIVE,
                "Active flash cap must remain bounded at 64");
    }

    @Test
    @DisplayName("ClientElementCache dispatches and owns no particle of its own")
    void theCacheIsDispatchOnly() throws IOException {
        String cache = codeOnly(source(CACHE_SRC));

        assertTrue(cache.contains("ReactionVfxCatalog.enqueue("));
        assertFalse(cache.contains("ReactionTextRenderer"));
        assertFalse(cache.contains("addParticle("));
        assertFalse(cache.contains("ParticleTypes."));
    }

    @Test
    @DisplayName("The colour map survives the move from the cache and stays pinned")
    void theColourMapSurvivedTheMove() {
        assertEquals(0xFF3300, ReactionVfxCatalog.colorOf(rl("magma")));
        assertEquals(0x55FF55, ReactionVfxCatalog.colorOf(rl("bloom")));
        assertEquals(0x66CCFF, ReactionVfxCatalog.colorOf(rl("storm_cell")));
        assertEquals(0xAFFFD0, ReactionVfxCatalog.colorOf(rl("frost_spore")));
        assertEquals(0xEEFF66, ReactionVfxCatalog.colorOf(rl("galvanic_growth")));
        assertEquals(0xFFFFFF, ReactionVfxCatalog.colorOf(rl("no_such_reaction")));
        assertEquals(0xFFFFFF, ReactionVfxCatalog.colorOf(null));
    }

    @Test
    @DisplayName("Every hazard renderer draws sculpted geometry and reads its entity constants")
    void everyRendererDrawsGeometryAndReadsConstants() throws IOException {
        for (String[] hazard : HAZARDS) {
            String entity = hazard[0];
            String constant = hazard[1];
            String renderer = codeOnly(source(RENDERER_DIR.resolve(entity + "Renderer.java")));

            assertTrue(renderer.contains("ReactionRenderTypes.REACTION_GLOW"));
            assertTrue(renderer.contains("ReactionShapes."));
            assertTrue(renderer.contains("entity.getRemainingTicks()") || renderer.contains("entity.tickCount"));
            assertTrue(renderer.contains(entity + "." + constant),
                    entity + "Renderer must read " + entity + "." + constant);
        }

        String bloom = codeOnly(source(RENDERER_DIR.resolve("BloomCoreRenderer.java")));
        assertFalse(bloom.contains("BURST_RADIUS"), "BloomCoreRenderer must not draw an outer radius ring");
        String spore = codeOnly(source(RENDERER_DIR.resolve("SporeBatteryRenderer.java")));
        assertFalse(spore.contains("ZAP_RADIUS"), "SporeBatteryRenderer must not draw an outer ground ring");
    }

    @Test
    @DisplayName("Every client accent and every server pulse of every hazard is force-spawned")
    void everyHazardEmissionIsForced() throws IOException {
        for (String[] hazard : HAZARDS) {
            String entity = hazard[0];
            String body = codeOnly(source(ENTITY_DIR.resolve(entity + ".java")));

            int addCalls = count(body, "addParticle(");
            int sendCalls = count(body, "sendParticles(");
            int forced = count(body, ", true,");
            assertTrue(addCalls > 0, entity + " still has its idle accents");
            assertEquals(addCalls + sendCalls, forced,
                    entity + ": every emission must carry a force flag");

            int witnessed = count(body, "sendParticles(witness, ");
            assertEquals(sendCalls, witnessed,
                    entity + ": every server-side sendParticles must ride the per-witness loop");
            assertTrue(body.contains("for (ServerPlayer witness : serverLevel.players())"));
        }
    }

    @Test
    @DisplayName("ElementAuraRenderer draws 3D coded geometry with distance/entity caps and zero smoke spam")
    void elementAuraIs3DGeometryWithoutSmokeSpam() throws IOException {
        String aura = codeOnly(source(AURA_SRC));

        assertTrue(aura.contains("ReactionRenderTypes.REACTION_GLOW"));
        assertTrue(aura.contains("ReactionRenderTypes.REACTION_DARK_CORE"));
        assertTrue(aura.contains("ReactionShapes."));
        assertTrue(aura.contains("Stage.AFTER_PARTICLES"));
        assertTrue(aura.contains("distanceToSqr"));
        assertTrue(aura.contains("MAX_ENTITIES"));
        assertTrue(aura.contains("public static void clear()"));
        assertFalse(aura.contains("ParticleTypes.POOF"), "Earth aura must not spam fat POOF smoke");
        assertFalse(aura.contains("ParticleTypes.CLOUD"), "Wind aura must not spam fat CLOUD sprites");
        assertFalse(aura.contains("ParticleTypes.INSTANT_EFFECT"), "Ice aura must not spam INSTANT_EFFECT");
    }

    @Test
    @DisplayName("All 14 projectiles have bespoke 3D bodies and capped distance-culled ribbon trails")
    void projectilesHaveBespokeGeometryAndCappedTrails() throws IOException {
        String projRenderer = codeOnly(source(PROJ_RENDERER_SRC));
        for (String id : PROJECTILES) {
            assertTrue(projRenderer.contains("\"" + id + "\""),
                    "ProjectileRenderer missing bespoke 3D style for " + id);
        }

        String projTrail = codeOnly(source(PROJ_TRAIL_SRC));
        assertTrue(projTrail.contains("MAX_TRACKED"));
        assertTrue(projTrail.contains("MAX_SAMPLES"));
        assertTrue(projTrail.contains("distanceToSqr"));
        assertTrue(projTrail.contains("EntityLeaveLevelEvent"));
        assertTrue(projTrail.contains("public static void clear()"));
    }

    private static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(ElementIds.WIND.getNamespace(), path);
    }

    private static String source(Path file) throws IOException {
        assertTrue(Files.exists(file), "Missing source: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static String codeOnly(String body) {
        return body.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)//.*$", " ");
    }

    private static int count(String body, String needle) {
        int total = 0;
        for (int i = body.indexOf(needle); i >= 0; i = body.indexOf(needle, i + needle.length())) {
            total++;
        }
        return total;
    }
}
