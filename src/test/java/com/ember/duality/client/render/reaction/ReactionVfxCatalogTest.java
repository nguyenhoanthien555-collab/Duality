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
 * The reaction visuals are coded geometry, not particles, and this suite owns that contract.
 *
 * <p><b>Why the pivot happened.</b> The first pass at reaction visuals was a 36-arm particle
 * switch in {@code ClientElementCache}, and it was functionally invisible: the owner's client
 * runs with particles set to Minimal, and {@code LevelRenderer#addParticleInternal} refuses to
 * create any non-forced particle at that setting - the code ran, the damage landed, and nothing
 * rendered. The owner's verdict was "custom visual luôn" - a visual made in code - so the
 * reaction presentation moved to additive geometry, which no setting on the options screen can
 * switch off. It first drew through {@code RenderType.lightning()}; the 2026-09-15 owner report
 * ("nhìn được xuyên blocks") forced the move to {@link ReactionRenderTypes#REACTION_GLOW} - the
 * same vertex path, but depth-tested against the main render target instead of flushing into the
 * weather target's stale depth buffer, so reaction geometry occludes behind terrain in every
 * graphics mode.
 *
 * <p>The suites here pin the three layers of that contract:
 * <ul>
 *   <li>the catalog - the instant reactions draw seven distinct motifs ({@code BURST},
 *       {@code CONVERGE}, {@code SPARK}, {@code POP}, {@code RISING}, {@code SHELL},
 *       {@code STREAK}), assigned by each reaction's verb so no two reactions share a
 *       composition (the 2026-09-15 owner order: "không dùng mô típ giống nhau"), own the shared
 *       colour map, and dispatch from {@code ClientElementCache}, which no longer emits a single
 *       particle itself;</li>
 *   <li>the hazard renderers - all six reaction entities draw their coded visuals through
 *       {@link ReactionShapes}, each a distinct silhouette, each reading its entity's own
 *       gameplay constants (the four area hazards echo their damage radius, the two seeds sync
 *       to their charge clock);</li>
 *   <li>the forced accents - every particle emission the entities still make goes out forced
 *       (client {@code addParticle(type, true, ...)}, server {@code sendParticles(witness, type,
 *       true, ...)} per witnessing player), so the Minimal setting cannot eat the accents the way
 *       it ate the old bursts. The per-player loop is load-bearing: the {@code null} target these
 *       calls used to pass hits the overload's unconditional player dereference - every burst
 *       was a server crash, discovered by the gametest server on 2026-09-13;</li>
 * </ul>
 *
 * <p><b>Why source-pinned.</b> The behaviour under test is a render-path property - "drawn in
 * the render pass, not the particle engine" - which no headless harness can observe. What the
 * source can pin is the wiring that guarantees it: the render type, the subscribe, the forced
 * flag on every emission, and the absence of any particle type from the catalog at all. The
 * colour map is pinned at runtime instead - {@link ReactionVfxCatalog#colorOf} is plain
 * arithmetic over a switch, cheap to execute headless.
 */
class ReactionVfxCatalogTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path CATALOG_SRC =
            MAIN.resolve(Path.of("client", "render", "reaction", "ReactionVfxCatalog.java"));
    private static final Path SHAPES_SRC =
            MAIN.resolve(Path.of("client", "render", "reaction", "ReactionShapes.java"));
    private static final Path CACHE_SRC =
            MAIN.resolve(Path.of("element", "network", "ClientElementCache.java"));
    private static final Path RENDERER_DIR =
            MAIN.resolve(Path.of("element", "reaction", "entity", "client"));
    private static final Path ENTITY_DIR =
            MAIN.resolve(Path.of("element", "reaction", "entity"));
    private static final Path AURA_SRC =
            MAIN.resolve(Path.of("element", "client", "ElementAuraRenderer.java"));

    /**
     * The six hazard entities, with the renderer and the entity constant each visual reads: the
     * four area hazards echo their damage radius (scaled, but derived from the entity's own
     * constant), and the two seeds sync their countdown to the entity's charge clock. The bloom
     * drew a wire ring at {@code BURST_RADIUS} until the 2026-09-15 owner order deleted it ("xóa
     * cái vòng bên ngoài của phản ứng bloom... nó chỉ nên là dạng hạt nhỏ thôi") - its renderer
     * must not grow a radius reference back.
     */
    private static final List<String[]> HAZARDS = List.of(
            new String[]{"BloomCore", "LIFETIME_TICKS"},
            new String[]{"StormCell", "ZAP_RADIUS"},
            new String[]{"MagmaPuddle", "PUDDLE_RADIUS"},
            new String[]{"VaporCloud", "CLOUD_RADIUS"},
            new String[]{"FrostSpore", "SPORE_RADIUS"},
            new String[]{"SporeBattery", "PRIME_TICKS"});

    // ------------------------------------------------------------------
    // The catalog: geometry, not particles
    // ------------------------------------------------------------------

    @Test
    @DisplayName("The instant-reaction visual is additive geometry with zero particle types")
    void theCatalogIsGeometryNotParticles() throws IOException {
        String catalog = codeOnly(source(CATALOG_SRC));

        assertTrue(catalog.contains("ReactionRenderTypes.REACTION_GLOW"),
                "the motifs and the flash must draw through the reaction glow type - additive, "
                        + "untextured, and depth-tested against the main render target. The old "
                        + "lightning type flushed into the weather target's stale depth buffer, "
                        + "which is exactly how reactions came to read through blocks (the "
                        + "owner's 2026-09-15 report)");
        assertTrue(catalog.contains("Stage.AFTER_PARTICLES"),
                "the render hook must gate on the after-particles stage, late enough that the "
                        + "flash blends over the frame rather than under it");
        assertTrue(catalog.contains("buffers.endBatch(ReactionRenderTypes.REACTION_GLOW)"),
                "the world-space draw must flush its own buffer - the level render stage does "
                        + "not end the batch on the mod's behalf");
        assertFalse(catalog.contains("ParticleTypes."),
                "the catalog must not emit a single particle - the whole point of the pivot is a "
                        + "visual the particle setting cannot switch off. This is also the "
                        + "budget pin: zero particles per reaction, far under the twenty cap the "
                        + "task set for the particle pass this replaced");
        assertFalse(catalog.contains("addParticle("),
                "no back door to the particle engine either");
    }

    @Test
    @DisplayName("Seven distinct motifs are the catalog's whole vocabulary - no reaction shares a composition")
    void theCompositionIsSevenDistinctMotifs() throws IOException {
        String catalog = codeOnly(source(CATALOG_SRC));

        assertTrue(catalog.contains("ReactionShapes.ring("),
                "the blast, converge and rising motifs still build on the ring primitive");
        assertTrue(catalog.contains("ReactionShapes.billboard("),
                "the core flick is a camera-facing quad, not a particle sprite");
        assertTrue(catalog.contains("case CONVERGE ->"),
                "the pull-in reactions must sweep inward - their visual says what their verb does");
        assertTrue(catalog.contains("case RISING ->"),
                "the growth reactions must rise - a glow column, not a third blast");
        assertTrue(catalog.contains("case SPARK ->"),
                "the electric verbs must snap as short arcs, never a ring - a ring on overcharge "
                        + "would read as a blast, the opposite verb");
        assertTrue(catalog.contains("case POP ->"),
                "the small-particle reactions (bloom, steam, pollen, ash, frost spore) must be a "
                        + "flick of light only - their own particles carry the moment (owner's "
                        + "2026-09-15 order: bloom 'chỉ nên là dạng hạt nhỏ thôi')");
        assertTrue(catalog.contains("case SHELL ->"),
                "the warding and encasing verbs must bubble a shell - a ward is not a blast");
        assertTrue(catalog.contains("case STREAK ->"),
                "the shear verbs must cross sharp streaks - blades, not rings, so squall and "
                        + "shatter never read as recolours of magma");
        assertTrue(catalog.contains("0.78f - 0.66f * eased"),
                "the converge ring must shrink, not grow - an expanding ring on umbral_maw would "
                        + "read as the opposite verb");
        assertEquals(12, ReactionVfxCatalog.FLASH_LIFETIME_TICKS,
                "the flash is a flicker, not a linger - the 2026-09-15 tone-down cut the life "
                        + "from 16 ticks to 12");
    }

    @Test
    @DisplayName("ClientElementCache dispatches and owns no particle of its own")
    void theCacheIsDispatchOnly() throws IOException {
        String cache = codeOnly(source(CACHE_SRC));

        assertTrue(cache.contains("ReactionVfxCatalog.enqueue("),
                "the reaction packet must hand the visual to the catalog");
        assertFalse(cache.contains("ReactionTextRenderer"),
                "the floating reaction-name text (\"STEAM\"/\"BLOOM\") was removed at the owner's "
                        + "request on 2026-09-14 - a clean screen; the ring and the sound carry "
                        + "the moment alone now");
        assertFalse(cache.contains("addParticle("),
                "the 36-arm particle switch lived here and must not come back");
        assertFalse(cache.contains("ParticleTypes."),
                "no particle types in the cache - the cache stores state, the catalog draws");
    }

    // ------------------------------------------------------------------
    // The colour contract, checked at runtime where it is cheap
    // ------------------------------------------------------------------

    @Test
    @DisplayName("The colour map survives the move from the cache and stays pinned")
    void theColourMapSurvivedTheMove() {
        assertEquals(0xFF3300, ReactionVfxCatalog.colorOf(rl("magma")),
                "magma red - the puddle, the burst and the title all read from this");
        assertEquals(0x55FF55, ReactionVfxCatalog.colorOf(rl("bloom")), "bloom green");
        assertEquals(0x66CCFF, ReactionVfxCatalog.colorOf(rl("storm_cell")), "storm sky");
        assertEquals(0xAFFFD0, ReactionVfxCatalog.colorOf(rl("frost_spore")), "frost spore mint");
        assertEquals(0xEEFF66, ReactionVfxCatalog.colorOf(rl("galvanic_growth")), "galvanic chartreuse");
        assertEquals(0xFFFFFF, ReactionVfxCatalog.colorOf(rl("no_such_reaction")),
                "an unknown reaction still reads white - the map defaults rather than throwing");
        assertEquals(0xFFFFFF, ReactionVfxCatalog.colorOf(null),
                "a null reaction id is the headless and packet-shape case - white, not a crash");
    }

    // ------------------------------------------------------------------
    // The hazard renderers: coded visuals, telegraphing the real radius
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Every hazard renderer draws its coded visual through the shared shapes")
    void everyRendererDrawsGeometry() throws IOException {
        for (String[] hazard : HAZARDS) {
            String entity = hazard[0];
            String renderer = codeOnly(source(RENDERER_DIR.resolve(entity + "Renderer.java")));

            assertTrue(renderer.contains("ReactionRenderTypes.REACTION_GLOW"),
                    entity + "Renderer must draw through the reaction glow type - additive "
                            + "geometry, depth-tested against the main target so it cannot read "
                            + "through blocks, that no particle setting can switch off");
            assertTrue(renderer.contains("ReactionShapes."),
                    entity + "Renderer must compose from the shared shape library, not roll its "
                            + "own vertex math");
            assertTrue(renderer.contains("entity.getRemainingTicks()") || renderer.contains("entity.tickCount"),
                    entity + "Renderer must animate - a static shape is a decal, and these "
                            + "visuals must breathe while they are dangerous");
        }
    }

    @Test
    @DisplayName("Every renderer reads its entity's own constants - area hazards echo their damage radius, seeds sync their charge")
    void theVisualsReadTheEntitysOwnConstants() throws IOException {
        for (String[] hazard : HAZARDS) {
            String entity = hazard[0];
            String constant = hazard[1];
            String renderer = codeOnly(source(RENDERER_DIR.resolve(entity + "Renderer.java")));

            assertTrue(renderer.contains(entity + "." + constant),
                    entity + "Renderer must read the entity's own " + constant + " - a visual "
                            + "driven by hand-picked literals drifts from the gameplay it "
                            + "presents. The four area hazards scale their drawn radius from the "
                            + "damage constant (the 2026-09-15 tone-down shrank the visuals, not "
                            + "the honesty of their derivation); the two seeds read the charge "
                            + "clock because their pip's swell IS the countdown");
        }
    }

    // ------------------------------------------------------------------
    // The forced accents: no emission left for Minimal to eat
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Every client accent and every server pulse of every hazard is force-spawned")
    void everyHazardEmissionIsForced() throws IOException {
        for (String[] hazard : HAZARDS) {
            String entity = hazard[0];
            String body = codeOnly(source(ENTITY_DIR.resolve(entity + ".java")));

            int addCalls = count(body, "addParticle(");
            int sendCalls = count(body, "sendParticles(");
            int forced = count(body, ", true,");
            assertTrue(addCalls > 0, entity + " still has its idle accents - the geometry owns "
                    + "the body, the accents own the texture");
            assertEquals(addCalls + sendCalls, forced,
                    entity + ": every emission of every kind - each client addParticle and each "
                            + "server sendParticles - must carry exactly one force flag, and there "
                            + "must be no stray ones. LevelRenderer.addParticleInternal drops "
                            + "every non-forced particle at the Minimal setting, which is exactly "
                            + "how the first pass's visuals vanished");

            int witnessed = count(body, "sendParticles(witness, ");
            assertEquals(sendCalls, witnessed,
                    entity + ": every server-side sendParticles must ride the per-witness loop "
                            + "(for (ServerPlayer witness : serverLevel.players())) with its force "
                            + "flag set - the flag survives the Minimal particle setting, and the "
                            + "null target that used to sit there crashed the server on every "
                            + "burst (the per-player overload dereferences its target "
                            + "unconditionally; it was never a broadcast)");
            assertTrue(body.contains("for (ServerPlayer witness : serverLevel.players())"),
                    entity + ": the witness loop must be the only road a server particle takes");
        }
    }

    @Test
    @DisplayName("The earth aura's dust puff fires at half the mycelium's cadence")
    void theEarthAuraDustIsHalved() throws IOException {
        String aura = codeOnly(source(AURA_SRC));
        String earth = method(aura, "case \"earth\" -> {");

        assertTrue(earth.contains("tick % 12 == 0") && earth.contains("ParticleTypes.POOF"),
                "the dust puff - the fat sprite that was obstructing the owner's vision - must "
                        + "fire at the quartered cadence");
        assertTrue(earth.contains("tick % 6 == 0") && earth.contains("ParticleTypes.MYCELIUM"),
                "the mycelium keeps its identity cadence relative to the dust - one fires "
                        + "half as often as the other, both halved again in the 2026-09-14 "
                        + "global tone-down");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static ResourceLocation rl(String path) {
        return new ResourceLocation(ElementIds.WIND.getNamespace(), path);
    }

    private static String source(Path file) throws IOException {
        assertTrue(Files.exists(file), "Missing source: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    /** Comments stripped, for the checks that mean "this file does not do X". */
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

    /** The body of the first block whose opening contains {@code opening}. */
    private static String method(String body, String opening) {
        int start = body.indexOf(opening);
        assertTrue(start >= 0, "no block matching \"" + opening + "\"; the shape under test changed");
        int end = body.indexOf("\n            }", start);
        assertTrue(end > start, "no closing brace found for \"" + opening + "\"");
        return body.substring(start, end);
    }
}
