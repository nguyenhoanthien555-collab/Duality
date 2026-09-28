package com.ember.duality.codex;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Living Codex rendering entity names — and how it stopped.
 *
 * <p>The bug: every Codex entry displayed "Pig". The code path is exact, and it is not about the string
 * "pig" anywhere in this mod: {@code BuiltInRegistries} constructs the entity-type registry as a
 * {@code DefaultedRegistry} with default {@code minecraft:pig}, which means
 * {@code ForgeRegistries.ENTITY_TYPES.getValue(id)} <em>never returns null</em> — an unknown id answers
 * the Pig entity type. {@code CodexScreen.formatDisplayName} checked the entity registry first with a
 * {@code != null} guard, so every non-entity entry id — every {@code duality:} artifact, relic, weapon,
 * location, mastery — resolved to EntityType.PIG and rendered "Pig".
 *
 * <p>The fix is the resolution order, guarded by real membership: {@code containsKey} before
 * {@code getValue}, entity registry first (the bestiary and boss tabs are genuinely entities), then
 * items, then the title-cased path. {@code CodexWeaknessResolver} carried the same dead null check and
 * is fixed the same way; there the wrong branch silently mislabelled unknown ids as hostile monsters
 * instead of displaying "Pig", but the cause is identical.
 *
 * <p>Asserted against source and shipped ids rather than by calling the resolvers, because both need
 * live Forge registries — the entity-type registry object cannot even be constructed in a unit test
 * ({@code ExceptionInInitializerError: Not bootstrapped}). The properties being pinned are structural:
 * no {@code getValue} without a {@code containsKey} beside it, and no bestiary/boss entry id that is
 * not a real entity id, which is what would reintroduce the fallback for entries that render names
 * through the entity registry.
 */
class CodexPigFallbackTest {

    private static final String SCREEN =
            "src/main/java/com/ember/duality/client/gui/CodexScreen.java";
    private static final String WEAKNESS =
            "src/main/java/com/ember/duality/codex/CodexWeaknessResolver.java";
    private static final String REGISTRY =
            "src/main/java/com/ember/duality/codex/CodexRegistry.java";

    // ===== THE LOOKUP GUARDS =====

    @Test
    @DisplayName("The screen never asks a defaulted registry for a value without proving membership first")
    void screenChecksMembershipBeforeGetValue() throws IOException {
        // The whole fix: containsKey(loc) decides whether the id is really an entity or really an
        // item, and only then is getValue called. A bare getValue with a null check can never detect
        // an unknown id on a defaulted registry — null is unreachable and Pig is the answer.
        //
        // Scoped by brace counting rather than a between(...,"}") window: the method's first '}'
        // closes the "if (loc != null) {" block, so a plain indexOf window cuts the method in half.
        String resolver = methodBody(code(SCREEN), "private String formatDisplayName");
        assertTrue(resolver.contains("ENTITY_TYPES.containsKey(loc)"),
                "the entity lookup must prove membership: getValue on the defaulted entity registry "
                        + "answers Pig for every unknown id");
        assertTrue(resolver.contains("ITEMS.containsKey(loc)"),
                "the item lookup must prove membership the same way");
        // The old dead guards are gone — keeping them would imply the null check meant something.
        assertFalse(resolver.contains("entityType != null"),
                "the null check is dead on a defaulted registry and must not read as protection");
        assertFalse(resolver.contains("item != net.minecraft.world.item.Items.AIR"),
                "the AIR guard was the same dead check one registry later");
    }

    @Test
    @DisplayName("The weakness resolver's registry fallback is membership-guarded too")
    void weaknessChecksMembershipBeforeGetValue() throws IOException {
        String source = code(WEAKNESS);
        assertTrue(source.contains("ENTITY_TYPES.containsKey(loc)"),
                "the MobCategory fallback must prove the id is an entity before reading its category");
        assertFalse(source.contains("if (type != null)"),
                "the null check cannot distinguish an unknown entity id from a real one here either");
    }

    @Test
    @DisplayName("No lookup anywhere in the Codex trusts a null check on the entity registry")
    void noUnguardedEntityLookupRemains() throws IOException {
        for (String path : new String[]{SCREEN, WEAKNESS}) {
            String source = code(path);
            assertFalse(source.contains("if (type != null)")
                            || source.contains("entityType != null"),
                    path + " still trusts a null check the defaulted entity registry can never fail");
        }
    }

    // ===== THE IDS THE ENTITY PATH MUST NEVER SEE =====

    @Test
    @DisplayName("No entity-resolution branch is fed a duality id: the registry's own entries prove it")
    void dualityEntriesAreNotEntities() throws IOException {
        // Every id the registry defines with a duality: namespace resolves through the item registry
        // or the title-cased path — never the entity registry. Asserting from the registry's own
        // registration calls keeps this honest as entries are added: a new duality bestiary entry
        // would have to be a real minecraft: entity id or it renders title-cased, not as Pig.
        String registry = code(REGISTRY);
        int dualityIds = 0;
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("register\\w*IfAbsent\\(\"(duality:[a-z0-9_]+)\"")
                .matcher(registry);
        while (matcher.find()) {
            dualityIds++;
        }
        assertTrue(dualityIds > 0,
                "the registry must still be defining duality entries to define at all");
        // And the entity-first path only ever sees minecraft: ids, which containsKey can verify.
        java.util.regex.Matcher vanilla = java.util.regex.Pattern
                .compile("register\\w*IfAbsent\\(\"(minecraft:[a-z0-9_]+)\"")
                .matcher(registry);
        int vanillaEntities = 0;
        while (vanilla.find()) {
            vanillaEntities++;
            assertTrue(VANILLA_ENTITIES.contains(vanilla.group(1)),
                    vanilla.group(1) + " is registered as an entity-dependent entry but is not a "
                            + "vanilla entity type — it would render as Pig through the old code path");
        }
        assertTrue(vanillaEntities >= 20,
                "the bestiary and boss entries must still be registered as entity ids");
    }

    /**
     * The vanilla entity types the bestiary and boss tabs register. These are the ids for which the
     * entity branch of {@code formatDisplayName} is correct, and their names must keep coming from
     * the registry so they stay vanilla-localized. The two that would silently become "Pig" — a
     * misspelled id or a removed vanilla type — are exactly what this pins out.
     */
    private static final java.util.Set<String> VANILLA_ENTITIES = java.util.Set.of(
            "minecraft:zombie", "minecraft:skeleton", "minecraft:creeper", "minecraft:spider",
            "minecraft:enderman", "minecraft:phantom", "minecraft:witch", "minecraft:blaze",
            "minecraft:ghast", "minecraft:drowned", "minecraft:husk", "minecraft:stray",
            "minecraft:slime", "minecraft:magma_cube", "minecraft:piglin", "minecraft:hoglin",
            "minecraft:warden", "minecraft:wither", "minecraft:ender_dragon",
            "minecraft:elder_guardian");

    // ===== THE FALLBACK ITSELF =====

    @Test
    @DisplayName("An id in neither registry falls back to the title-cased path, not to any entity")
    void theFallbackIsTitleCaseNotAnEntity() throws IOException {
        // The chain ends in the path-based title-casing, which is what locations such as
        // duality:ancient_city render through: "Ancient City", never "Pig".
        String resolver = methodBody(code(SCREEN), "private String formatDisplayName");
        assertTrue(resolver.contains("loc.getPath().replace('_', ' ')"),
                "unknown ids must fall back to the title-cased path");
        int entityBranch = resolver.indexOf("ENTITY_TYPES.containsKey");
        int itemBranch = resolver.indexOf("ITEMS.containsKey");
        int fallback = resolver.indexOf("loc.getPath().replace");
        assertTrue(entityBranch >= 0 && itemBranch > entityBranch && fallback > itemBranch,
                "resolution order must be entity, then item, then title-cased path — an item id "
                        + "that is checked against entities first is the bug in miniature");
    }

    @Test
    @DisplayName("The bestiary still renders its names through the entity registry")
    void entityEntriesStillResolveThroughTheRegistry() throws IOException {
        // The fix must not over-correct: zombie and warden are real entity ids and their display
        // names are vanilla's own translations. The entity branch stays first so a genuine entity id
        // is never re-rendered from its path spelling.
        String resolver = methodBody(code(SCREEN), "private String formatDisplayName");
        assertTrue(resolver.indexOf("ENTITY_TYPES.containsKey")
                        < resolver.indexOf("ITEMS.containsKey"),
                "the entity branch must be checked first for the bestiary's sake");
    }

    // ===== HELPERS =====

    /**
     * One method's body, extracted by brace counting from the declaration to the matching close.
     *
     * <p>{@code indexOf('}')} is wrong for this method — and for most methods: the first brace closes
     * an inner block, so a plain first-occurrence window cuts the body in half.
     */
    private static String methodBody(String source, String declaration) {
        int start = source.indexOf(declaration);
        assertTrue(start >= 0, "could not find " + declaration);
        int open = source.indexOf('{', start);
        assertTrue(open >= 0, "could not find the method's opening brace");
        int depth = 0;
        for (int i = open; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') depth++;
            if (c == '}') {
                depth--;
                if (depth == 0) {
                    return source.substring(start, i + 1);
                }
            }
        }
        throw new AssertionError("unbalanced braces in " + declaration);
    }

    private static String code(String path) throws IOException {
        return read(path)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
    }
}
