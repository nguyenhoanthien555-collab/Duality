package com.ember.duality.saber;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Source-text contracts for the Secret Saber — the house pattern from
 * {@code StaticStateLifecycleTest}: these are things a headless JVM cannot execute (registry
 * wiring, client render hooks, config defaults) but must never silently regress, so the source
 * is pinned by token, comments stripped first so javadoc prose cannot satisfy a contract.
 *
 * <p>The saber is a plain vanilla Netherite sword now: no swing engine, no combo, no charged slash,
 * no plunge and no energy beam. What remains to pin is that it is still a registered item, still a
 * secret (gated out of the creative tab, mystery tooltip), still upgrades GREEN→BLACK, still plays
 * its one idle clip — and that none of the removed combat machinery has crept back.
 */
@DisplayName("Secret Saber source contracts")
class SaberSourceContractTest {

    private static final Path MAIN = Path.of("src", "main", "java");
    private static final Path SABER_PACKAGE = MAIN.resolve(Path.of("com", "ember", "duality", "saber"));

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + path, e);
        }
    }

    /** Source with block and line comments removed, so only code tokens can match. */
    private static String stripComments(String source) {
        String noBlocks = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL).matcher(source).replaceAll("");
        return Pattern.compile("//.*").matcher(noBlocks).replaceAll("");
    }

    private static void assertContains(String haystack, String needle, String because) {
        assertTrue(haystack.contains(needle), because + " — expected to find: " + needle);
    }

    private static List<Path> saberSources() {
        try (Stream<Path> walk = Files.walk(SABER_PACKAGE)) {
            List<Path> files = new ArrayList<>();
            walk.filter(p -> p.toString().endsWith(".java")).forEach(files::add);
            // The vanilla-sword saber: SecretSaberItem, SaberTier, SaberUpgradeRecipe and the two
            // client render classes (renderer + model). The whole combat/beam/packet engine was deleted.
            assertTrue(files.size() >= 5, "the saber package must keep its shape: " + files.size() + " files");
            return files;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot walk saber package", e);
        }
    }

    // ---- Registration and presentation ----

    @Test
    @DisplayName("the saber is a registered item, constructed from its own class")
    void itemRegistration() {
        String modItems = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "ModItems.java")));
        assertContains(modItems, "ITEMS.register(\"secret_saber\", () -> new com.ember.duality.saber.SecretSaberItem",
                "the saber must be registered under duality:secret_saber as its own item class");
    }

    @Test
    @DisplayName("creative tab entry is gated behind both the master switch and the visibility flag")
    void creativeTabIsSecret() {
        String tab = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "ModCreativeTab.java")));
        int gate = tab.indexOf("DualityConfig.saberEnabled() && DualityConfig.saberCreativeTabVisible.get()");
        int entry = tab.indexOf("output.accept(ModItems.SECRET_SABER.get())");
        assertTrue(gate >= 0, "the saber entry must be gated");
        assertTrue(entry > gate, "the gated accept must come after the gate");
    }

    @Test
    @DisplayName("tooltip keeps the mystery: element ??? and alignment ????")
    void tooltipMystery() {
        String item = read(SABER_PACKAGE.resolve("SecretSaberItem.java"));
        String code = stripComments(item);
        assertContains(code, "Component.literal(\"???\")", "element reads as ???");
        assertContains(code, "Component.literal(\"????\")", "alignment reads as ????");
    }

    // ---- System isolation: pure vanilla melee, no elements, no status, no projectiles ----

    @Test
    @DisplayName("no saber source calls into the element or reaction systems")
    void elementSystemIsolation() {
        for (Path path : saberSources()) {
            String code = stripComments(read(path));
            for (String forbidden : new String[]{"ElementAPI", "ElementManager", "ReactionManager", "applyElement"}) {
                assertTrue(!code.contains(forbidden),
                        path.getFileName() + " must not reference " + forbidden
                                + " — the saber's element and alignment stay unresolved");
            }
        }
    }

    @Test
    @DisplayName("the moveset is plain vanilla melee: no status, no lightning, no particle spam, no projectile")
    void pureVanillaMeleeContract() {
        for (Path path : saberSources()) {
            String code = stripComments(read(path));
            // No status / element / particle-spam riders and no projectile of any kind — the saber is
            // exactly as elemental as an iron sword. Left-click is vanilla melee; right-click is nothing.
            for (String forbidden : new String[]{"MobEffect", "LightningBolt", "spawnParticle", "Projectile"}) {
                assertTrue(!code.contains(forbidden),
                        path.getFileName() + " must not reference " + forbidden
                                + " — the saber is a plain vanilla sword, not a status/element/ranged weapon");
            }
        }
    }

    @Test
    @DisplayName("none of the removed combat engine, beam, packets, trail or sounds has crept back")
    void noCombatEngineRemains() {
        // The saber's custom combat was deleted wholesale (2026-09-28): swing engine, combo/charge
        // state, blade arc, energy beam + its renderer, the three packets, the trail/plunge renderers,
        // the held-swing driver and its two sound events. If any token below reappears in the saber
        // package, the vanilla-sword contract has regressed.
        String[] gone = {
                "SaberCombat", "SaberBeamProjectile", "SaberAttackState", "SaberComboState",
                "SaberChargeState", "SaberArc", "SaberRules", "SaberSlashPacket",
                "SaberSwingRequestPacket", "SaberPlungeImpactPacket", "SaberTrailRenderer",
                "SaberPlungeRingRenderer", "SaberHeldAnimation", "SaberClientEvents",
                "SaberRenderTypes", "SaberBeamProjectileRenderer", "SABER_SLASH", "SABER_IMPACT",
                "SABER_BEAM", "triggerableAnim", "slashClip",
        };
        for (Path path : saberSources()) {
            String code = stripComments(read(path));
            for (String token : gone) {
                assertTrue(!code.contains(token),
                        path.getFileName() + " still references removed combat token '" + token
                                + "' — the saber is a plain vanilla sword now");
            }
        }
    }

    // ---- Config wiring ----

    @Test
    @DisplayName("config: saber section ships enabled and hidden from creative by default")
    void configDefaults() {
        String config = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "DualityConfig.java")));
        assertContains(config, "B.push(\"saber\")", "the saber has its own config section");
        assertContains(config, ".define(\"enabled\", true)", "the saber ships live");
        assertContains(config, ".define(\"creative_tab_visible\", false)", "hidden from creative by default");
        assertContains(config, "return saberEnabled == null || saberEnabled.get()",
                "an unloaded config never disarms a found saber");
    }

    // ---- The held idle clip ----

    @Test
    @DisplayName("the held mesh loops one idle clip on a single 'main' controller, per-stack id assigned server-side")
    void heldClipsAreTriggerable() {
        String item = stripComments(read(SABER_PACKAGE.resolve("SecretSaberItem.java")));
        assertContains(item, "new AnimationController<>(this, \"main\", 0,",
                "one controller named \"main\" — the id the renderer resolves — running the idle predicate");
        assertContains(item, "GeoItem.getOrAssignId(stack, serverLevel)",
                "per-stack GeckoLib ids, assigned server-side, so distinct sabers never share a controller");
    }

    // ---- The upgrade recipe ----

    @Test
    @DisplayName("the black upgrade demands the green saber and exact ingredients, and copies the stack")
    void upgradeRecipeContract() {
        String recipe = stripComments(read(SABER_PACKAGE.resolve("SaberUpgradeRecipe.java")));
        assertContains(recipe, "Items.ECHO_SHARD, 1, Items.NETHERITE_INGOT, 1",
                "echo shard + netherite ingot — an endgame act, not progression currency");
        assertContains(recipe, "if (SaberTier.of(weapon) != SaberTier.GREEN) return ItemStack.EMPTY;",
                "only the green saber can upgrade; nothing sits above BLACK");
        assertContains(recipe, "ItemStack upgraded = weapon.copy();", "the upgraded stack keeps its identity");
        assertContains(recipe, "SaberTier.BLACK.applyTo(upgraded);", "the result is the black tier of the same weapon");

        String serializers = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "ModRecipeSerializers.java")));
        assertContains(serializers, "register(\"saber_upgrade\"", "the serializer is registered under duality:saber_upgrade");
    }
}
