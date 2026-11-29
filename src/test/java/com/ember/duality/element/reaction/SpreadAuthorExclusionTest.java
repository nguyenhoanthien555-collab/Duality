package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.executor.AuroraReaction;
import com.ember.duality.element.reaction.executor.BloomReaction;
import com.ember.duality.element.reaction.executor.EclipseReaction;
import com.ember.duality.element.reaction.executor.FirestormReaction;
import com.ember.duality.element.reaction.executor.FrostSporeReaction;
import com.ember.duality.element.reaction.executor.GalvanicGrowthReaction;
import com.ember.duality.element.reaction.executor.OverchargeReaction;
import com.ember.duality.element.reaction.executor.PollenBurstReaction;
import com.ember.duality.element.reaction.executor.RadiantGaleReaction;
import com.ember.duality.element.reaction.executor.ReactionSplash;
import com.ember.duality.element.reaction.executor.RimeGaleReaction;
import com.ember.duality.element.reaction.executor.SquallReaction;
import com.ember.duality.element.reaction.executor.StormCellReaction;
import com.ember.duality.element.reaction.executor.UmbralMawReaction;
import com.ember.duality.element.reaction.executor.VoidCurrentReaction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A reaction must never punish its author. The owner's rule, stated over the storm cell smoke test:
 * a spread fires off the body the reaction landed on — a zombie — and the gather's alliance check is
 * origin-relative, so the player standing next to that zombie, the very player whose Wind triggered
 * the reaction, is a foe of the origin and therefore a legal spread target. That is backwards.
 *
 * <p>The fix is one seam: every spread verb takes the reaction's <em>author</em> — the applier of the
 * triggering element, resolved from the {@code AfflictionSource} in the {@code ReactionContext} — as
 * its last argument, and the shared gather excludes the author and the author's allies on top of the
 * origin-relative rules. This suite owns that rule end to end:
 *
 * <ul>
 *   <li>the seam — the author-aware gather predicate, and the four verbs that thread it;</li>
 *   <li>the callers — every reaction-driven spread call site resolves the author from its context
 *       and passes it through, none silently dropping it;</li>
 *   <li>the entities — every reaction hazard (Storm Cell, Bloom Core, Magma Puddle, Vapor Cloud,
 *       Frost Spore, Spore Battery) carries the author's UUID in NBT, outliving the context that
 *       spawned it, and excludes them at discharge;</li>
 *   <li>the distinction — exclusion is not attribution: the author is removed from the victim list
 *       and nothing else. The spread aura still carries the reaction's name.</li>
 * </ul>
 *
 * <p><b>Why source-pinned.</b> The interesting behaviour needs a living author standing in a real
 * crowd, which this source set cannot construct. What is pinned headless is the wiring: the
 * predicate text, the call shapes, and the fact that no call site lost its author on the way. The
 * headless-execute checks (null entity, null author id) pin the guards' runtime behaviour instead.
 */
class SpreadAuthorExclusionTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path EXECUTOR_DIR = MAIN.resolve(Path.of("element", "reaction", "executor"));
    private static final Path ENTITY_DIR = MAIN.resolve(Path.of("element", "reaction", "entity"));
    private static final Path SPLASH_SRC = EXECUTOR_DIR.resolve("ReactionSplash.java");
    private static final Path SWIRL_SRC = EXECUTOR_DIR.resolve("ReactionSwirl.java");

    /**
     * Every executor that spreads: one author resolution, one author-threaded verb call each. The
     * spawner executors (Frost Spore, Galvanic Growth, Storm Cell, Bloom, Magma, Steam) are absent
     * because their spread verb lives in the entity they spawn, not in themselves - the entities
     * list below owns those.
     */
    private static final List<String> SPREAD_EXECUTORS = List.of(
            "RimeGaleReaction", "PollenBurstReaction",
            "SquallReaction", "UmbralMawReaction", "RadiantGaleReaction",
            "EclipseReaction", "AuroraReaction", "FirestormReaction",
            "OverchargeReaction", "VoidCurrentReaction");

    // ------------------------------------------------------------------
    // The seam: the author-aware gather
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Gather excludes the author and the author's allies, on top of the origin rules")
    void gatherExcludesTheAuthor() throws IOException {
        String body = codeOnly(source(SPLASH_SRC));

        assertTrue(body.contains("e != origin && e.isAlive() && !e.isAlliedTo(origin)"),
                "the origin-relative rules must stay untouched - the author clause is added on top, "
                        + "not instead");
        assertTrue(body.contains("(author == null || (e != author && !e.isAlliedTo(author)))"),
                "the author clause: a null author excludes nobody, a present author excludes "
                        + "themselves and their allies. The author's ally case is what stops a spread "
                        + "from clipping the player's tamed wolf while sparing the player.");
    }

    @Test
    @DisplayName("All four spread verbs thread the author; the no-author shapes delegate, not duplicate")
    void theVerbsThreadTheAuthor() throws IOException {
        String body = codeOnly(source(SPLASH_SRC));

        // Each author-aware overload hands its author to the shared gather - splash and touch each
        // once; swirl threads it from its own file.
        assertEquals(2, count(body, "gather(origin, radius, maxTargets, author)"),
                "the author-aware splash and touch must both thread the author into the shared "
                        + "gather");
        // The compatibility shapes delegate with a null author rather than keeping private copies
        // of the query - one implementation, two call shapes.
        assertTrue(body.contains("gather(origin, radius, maxTargets, null)"),
                "the no-author gather must delegate with null, not re-implement the query");
        assertTrue(body.contains("return splash(origin, elementId, radius, maxTargets, baseDamage, onHit, null);"),
                "the 6-arg splash must delegate to the author-aware one");
        assertTrue(body.contains("return touch(origin, radius, maxTargets, onTouch, null);"),
                "the 4-arg touch must delegate to the author-aware one");
        assertTrue(body.contains("return knockbackRadially(origin, radius, maxTargets, strength, pullInward, onMoved, null);")
                        && body.contains("return knockbackRadially(origin, radius, maxTargets, strength, pullInward, null, null);"),
                "the knockback chain must end in one author-aware terminal, with the shorter shapes "
                        + "delegating to it");

        String swirl = codeOnly(source(SWIRL_SRC));
        assertTrue(swirl.contains("ReactionSplash.gather(origin, radius, maxTargets, author)"),
                "the swirl must thread the author into the shared gather");
        assertTrue(swirl.contains("onAfflicted, null);"),
                "the 8-arg swirl must delegate to the author-aware one");
    }

    @Test
    @DisplayName("The author is resolved through the seam helpers, never re-implemented")
    void theAuthorIsResolvedThroughTheSeam() throws IOException {
        String body = codeOnly(source(SPLASH_SRC));

        assertTrue(body.contains("serverLevel.getEntity(authorId) instanceof LivingEntity author"),
                "resolution must go through the level's own id lookup and refuse anything that is "
                        + "not alive - a dead or logged-out author protects nobody further");
        assertTrue(body.contains("context.source() == null ? null : context.source().entityId()")
                        || body.contains("context.source().entityId()"),
                "the context overload must read the author out of the incoming AfflictionSource");
        assertFalse(body.contains("AfflictionSource.reaction"),
                "exclusion is not attribution: ReactionSplash must not mint sources - attribution "
                        + "belongs to the verbs that apply auras");
    }

    // ------------------------------------------------------------------
    // The callers: every reaction-driven spread resolves and threads the author
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Every spread executor resolves the author from its context and passes it to the verb")
    void everySpreadExecutorThreadsTheAuthor() throws IOException {
        for (String executor : SPREAD_EXECUTORS) {
            String body = codeOnly(executorSrc(executor));
            assertTrue(body.contains("LivingEntity author = ReactionSplash.resolveAuthor(context, target.level());"),
                    executor + " must resolve the author once, inside its server-side guard, through "
                            + "the shared helper");
            assertEquals(1, count(body, "author);"),
                    executor + " must pass the author into exactly one spread call - the resolution "
                            + "line must not exist only to be dropped");
        }
    }

    @Test
    @DisplayName("The headless shape is unchanged: a null entity still short-circuits before resolution")
    void theHeadlessShapeIsUnchanged() {
        for (SpreadReaction reaction : spreadReactions()) {
            ReactionContext context = context(reaction.existing(), reaction.incoming());
            ReactionResult result = reaction.executor().execute(context);
            assertTrue(result.triggered(), reaction.name() + " must still trigger headless");
        }
    }

    // ------------------------------------------------------------------
    // The entities: the author outlives the context
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Every hazard entity stores the author's UUID, persists it, and excludes it at discharge")
    void entitiesStoreAndExcludeTheAuthor() throws IOException {
        for (String entity : List.of("StormCell", "BloomCore", "MagmaPuddle", "VaporCloud", "FrostSpore", "SporeBattery")) {
            String body = codeOnly(entitySrc(entity));
            assertTrue(body.contains("private UUID authorId;"),
                    entity + " must store the author as a UUID, not a reference - the author may die "
                            + "or log out during the entity's lifetime, and a stale reference would "
                            + "keep them loaded");
            assertTrue(body.contains("tag.putUUID(\"author_id\"") && body.contains("tag.hasUUID(\"author_id\")"),
                    entity + " must persist the author id - a cell surviving a save/load may still "
                            + "discharge");
            assertTrue(body.contains("ReactionSplash.resolveAuthor(authorId, level())"),
                    entity + " must resolve the author fresh at discharge time, not cache a reference "
                            + "from spawn");
            assertEquals(1, count(body, "author);"),
                    entity + " must pass the author into exactly one discharge call");
        }
    }

    @Test
    @DisplayName("The spawners hand the triggering source's author to their entity")
    void spawnersHandOverTheAuthor() throws IOException {
        for (String spawner : List.of("StormCellReaction", "BloomReaction", "MagmaReaction", "SteamReaction", "FrostSporeReaction", "GalvanicGrowthReaction")) {
            String body = codeOnly(executorSrc(spawner));
            assertTrue(body.contains("setAuthorId(context.source() == null ? null : context.source().entityId())"),
                    spawner + " must hand the triggering element's applier to the entity at spawn; a "
                            + "null source means no author to protect, not a crash");
        }
    }

    // ------------------------------------------------------------------
    // Runtime guards: the null-author paths
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A null context, a null id and a null level all resolve to no author")
    void nullAuthorInputsResolveToNothing() {
        assertNull(ReactionSplash.resolveAuthor((ReactionContext) null, null),
                "a null context has no author - headless and chained-reaction shape");
        assertNull(ReactionSplash.resolveAuthor((UUID) null, null),
                "a null id has no author - the entity default before a spawner speaks");
        assertNull(ReactionSplash.resolveAuthor(UUID.randomUUID(), null),
                "a null level cannot resolve anyone, and must say so rather than throw");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /** The twelve spread-or-spawning reactions with their headless trigger pairs. */
    private record SpreadReaction(String name, ReactionExecutor executor,
                                  ResourceLocation existing, ResourceLocation incoming) {}

    private static List<SpreadReaction> spreadReactions() {
        return List.of(
                new SpreadReaction("squall", SquallReaction.INSTANCE, ElementIds.WIND, ElementIds.WATER),
                new SpreadReaction("rime_gale", RimeGaleReaction.INSTANCE, ElementIds.ICE, ElementIds.WIND),
                new SpreadReaction("pollen_burst", PollenBurstReaction.INSTANCE, ElementIds.NATURE, ElementIds.WIND),
                new SpreadReaction("frost_spore", FrostSporeReaction.INSTANCE, ElementIds.ICE, ElementIds.NATURE),
                new SpreadReaction("radiant_gale", RadiantGaleReaction.INSTANCE, ElementIds.LIGHT, ElementIds.WIND),
                new SpreadReaction("umbral_maw", UmbralMawReaction.INSTANCE, ElementIds.DARKNESS, ElementIds.WIND),
                new SpreadReaction("eclipse", EclipseReaction.INSTANCE, ElementIds.LIGHT, ElementIds.DARKNESS),
                new SpreadReaction("aurora", AuroraReaction.INSTANCE, ElementIds.LIGHT, ElementIds.LIGHTNING),
                new SpreadReaction("firestorm", FirestormReaction.INSTANCE, ElementIds.FIRE, ElementIds.WIND),
                new SpreadReaction("overcharge", OverchargeReaction.INSTANCE, ElementIds.LIGHTNING, ElementIds.FIRE),
                new SpreadReaction("void_current", VoidCurrentReaction.INSTANCE, ElementIds.DARKNESS, ElementIds.LIGHTNING),
                new SpreadReaction("galvanic_growth", GalvanicGrowthReaction.INSTANCE, ElementIds.LIGHTNING, ElementIds.NATURE));
    }

    /** Mirrors the context helper in {@code MatrixClosingQuartetTest}: no world, no entity. */
    private static ReactionContext context(ResourceLocation existing, ResourceLocation incoming) {
        ElementStorage storage = new ElementStorage();
        ElementAffliction existingAffliction =
                new ElementAffliction(existing, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        storage.setAfflictionDirect(existingAffliction);

        AfflictionSnapshot incomingSnapshot =
                new AfflictionSnapshot(incoming, 100, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());

        return new ReactionContext(null, existingAffliction, incomingSnapshot, storage, 0L, AfflictionSource.unknown());
    }

    private static String source(Path file) throws IOException {
        assertTrue(Files.exists(file), "Missing source: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static String executorSrc(String simpleName) throws IOException {
        return source(EXECUTOR_DIR.resolve(simpleName + ".java"));
    }

    private static String entitySrc(String simpleName) throws IOException {
        return source(ENTITY_DIR.resolve(simpleName + ".java"));
    }

    /** Comments stripped, for the checks that mean "this file does not do X". */
    private static String codeOnly(String body) {
        return body.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)//.*$", " ");
    }

    private static int count(String body, String needle) {
        int count = 0;
        for (int i = body.indexOf(needle); i >= 0; i = body.indexOf(needle, i + needle.length())) {
            count++;
        }
        return count;
    }
}
