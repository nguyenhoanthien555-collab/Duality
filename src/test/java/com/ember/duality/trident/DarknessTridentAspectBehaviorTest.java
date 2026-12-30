package com.ember.duality.trident;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 2.24 source contract for Voidreaver's Darkness application and its deepening
 * brand-and-tithe ramp.
 *
 * <p>Split along the usual bootstrap seam: the behavior cannot run headless (Forge entities throw
 * {@code Not bootstrapped}), so the contract is pinned against the source the behavior compiles
 * from — the technique {@link FireTridentAspectBehaviorTest} established in Phase 2.19 and the
 * later Aspect suites extended.
 */
@DisplayName("Voidreaver Darkness Aspect behavior (Phase 2.24)")
class DarknessTridentAspectBehaviorTest {

    private static final Path SRC = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path DARKNESS = SRC.resolve("trident/DarknessTridentAspectBehavior.java");
    private static final Path ITEM = SRC.resolve("trident/PrimordialTridentItem.java");
    private static final Path ENTITY = SRC.resolve("trident/TridentStrikeEntity.java");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    /** The behavior's code with comments stripped — prose names the systems that own the effects;
     *  the contract is about what the code calls. */
    private static String code(Path path) throws IOException {
        return read(path)
                .replaceAll("//.*", "")
                .replaceAll("/\\*[\\s\\S]*?\\*/", "");
    }

    private static int occurrences(String source, String token) {
        int count = 0;
        for (int offset = 0; (offset = source.indexOf(token, offset)) >= 0; offset += token.length()) {
            count++;
        }
        return count;
    }

    @Test
    @DisplayName("Darkness is a singleton, hit-only behavior with stable application and brand constants")
    void singletonHitOnlyBehaviorHasStableConstants() throws IOException {
        String src = read(DARKNESS);
        assertTrue(src.contains("public static final DarknessTridentAspectBehavior INSTANCE"));
        assertTrue(src.contains("private DarknessTridentAspectBehavior() {}"));
        assertEquals(2, occurrences(src, "void onHit("), "Darkness exposes onHit(owner, target) and Awakened overload");
        assertFalse(src.contains("onSoakSecond("), "Darkness must not invent timed soak behavior");
        assertFalse(src.contains("soakKey("), "Darkness must opt out through the interface default");
        assertTrue(src.contains("public static final int DARKNESS_INTENSITY = 1;"));
        assertTrue(src.contains("public static final int DARKNESS_DURATION_TICKS = 100;"));
        assertTrue(src.contains("\"primordial_trident_darkness\""),
                "ability attribution ID must be stable");
        assertTrue(src.contains("public static final int BRAND_MAX = 5;"));
        assertTrue(src.contains("public static final int BRAND_WINDOW_TICKS = 200;"));
        assertTrue(src.contains("public static final float EROSION_PER_STACK = 0.5f;"));
    }

    @Test
    @DisplayName("each Darkness hit makes exactly one attributed canonical Element application")
    void hitMakesOneAttributedDarknessApplication() throws IOException {
        String src = read(DARKNESS);
        assertEquals(1, occurrences(src, "ElementAPI.apply("),
                "one authoritative mutation request per hit");
        assertEquals(1, occurrences(src, "ElementApplication.fromAbility("),
                "one attributed request per hit");
        assertTrue(Pattern.compile("ElementAPI\\.apply\\(ElementApplication\\.fromAbility\\(\\s*"
                        + "target,\\s*ElementIds\\.DARKNESS,\\s*awakened \\? 2 : DARKNESS_INTENSITY,\\s*"
                        + "awakened \\? 140 : DARKNESS_DURATION_TICKS,\\s*owner,\\s*DARKNESS_TRIDENT_ABILITY_ID\\)\\);")
                .matcher(src).find(),
                "Darkness must flow through ElementApplication and ElementAPI");
    }

    @Test
    @DisplayName("the tithe reads the brand before deepening it, and never consumes it")
    void titheReadsBeforeDeepeningAndNeverConsumes() throws IOException {
        String src = read(DARKNESS);
        assertTrue(Pattern.compile(
                        "int brand = WeaponStacks\\.stacks\\(target, BRAND_KEY, owner\\.getUUID\\(\\), now\\);\\s*"
                                + "if \\(brand > 0\\) \\{\\s*"
                                + "erode\\(owner, target, brand, awakened\\);\\s*"
                                + "\\}\\s*"
                                + "WeaponStacks\\.add\\(target, BRAND_KEY, owner\\.getUUID\\(\\), now, BRAND_MAX,"
                                + "\\s*BRAND_WINDOW_TICKS\\);")
                        .matcher(src).find(),
                "the first strike marks and collects nothing; every later strike collects for the "
                        + "brand already there, then deepens it — read, toll, add, in that order");
        assertEquals(1, occurrences(src, "WeaponStacks.stacks("), "exactly one brand read");
        assertEquals(1, occurrences(src, "WeaponStacks.add("), "exactly one brand deepening per hit");
        assertEquals(1, occurrences(src, "erode(owner, target, brand, awakened);"), "exactly one toll");
        // Differentiation: the brand is NEVER consumed — that is Frostveil's shatter shape, and
        // the tithe's ramp identity depends on the brand enduring while strikes continue.
        assertFalse(code(DARKNESS).contains("WeaponStacks.clear("),
                "the brand must not be consumed; it lapses with the window, nothing else");
        assertFalse(Pattern.compile("if \\(brand \\+ 1|>= BRAND_MAX\\)").matcher(code(DARKNESS)).find(),
                "there is no threshold branch — the ramp has no spike moment to share with Frostveil");
    }

    @Test
    @DisplayName("the toll is direct magic scaled by brand stacks with portal presentation")
    void tollIsScaledIndirectMagicWithPortalPresentation() throws IOException {
        String src = read(DARKNESS);
        assertTrue(Pattern.compile("float toll = \\(awakened \\? 0\\.85f : EROSION_PER_STACK\\) \\* brand;").matcher(src).find(),
                "the toll must scale with the brand stacks already on the target");
        assertTrue(Pattern.compile("DualityDamageTypes\\.through\\(target,\\s*target\\.damageSources\\(\\)\\.indirectMagic\\(owner, owner\\),"
                        + "\\s*toll\\)")
                .matcher(src).find(),
                "the toll must be direct indirectMagic damage wrapped in DualityDamageTypes.through attributed to the wielder");
        assertTrue(src.contains("ParticleTypes.PORTAL"),
                "the toll's presentation is the portal signature, per the VFX contract");
    }

    @Test
    @DisplayName("the tithe is deterministic — no roll anywhere in the behavior")
    void titheIsDeterministic() throws IOException {
        String src = code(DARKNESS);
        for (String forbidden : new String[] {
                "nextFloat", "nextDouble", "nextInt", "Random", "Math.random", "CHANCE"
        }) {
            assertFalse(src.contains(forbidden),
                    "the tithe must rise with the brand, never on a roll: " + forbidden);
        }
    }

    @Test
    @DisplayName("Voidreaver duplicates no wither, armor, lifesteal, or execution system")
    void behaviorContainsNoParallelOrExcludedGameplay() throws IOException {
        // §16.8 exclusions and §3 elemental authority, enforced on code:
        for (String forbidden : new String[] {
                "MobEffects", "WITHER", "withers", "Attributes.", "AttributeModifier",
                "ElementStorage", "ElementManager", "ReactionManager", "ReactionExecutor",
                "PersistentData", "DarknessBehavior", "heal(", "kill(", "setHealth",
                "EntityTypes.LIGHTNING_BOLT", "LightningBolt(", "addFreshEntity",
                "getEntities(", "AABB", "setBlock"
        }) {
            assertFalse(code(DARKNESS).contains(forbidden),
                    "DarknessBehavior owns wither/armor/corruption; the void only collects — "
                            + forbidden);
        }
    }

    @Test
    @DisplayName("the shared callers dispatch one server-owned callback per validated hit")
    void sharedCallersDispatchExactlyOnce() throws IOException {
        String item = read(ITEM);
        String entity = read(ENTITY);
        assertEquals(1, occurrences(item, ".onHit(player, target, awakened);"),
                "melee dispatch must occur once");
        assertTrue(Pattern.compile("if \\(!target\\.level\\(\\)\\.isClientSide\\s*"
                        + "&& attacker instanceof ServerPlayer player\\s*"
                        + "&& target\\.isAlive\\(\\)")
                .matcher(item).find(), "melee dispatch must remain server/player/alive gated");
        assertEquals(1, occurrences(entity, "behavior.onHit(player, living, awakened);"),
                "projectile dispatch must occur once");
        assertTrue(Pattern.compile("if \\(target\\.hurt\\(source, damage\\)\\) \\{([\\s\\S]*?)"
                        + "setDeltaMovement\\(")
                        .matcher(entity).find(),
                "projectile success branch must be present");
    }

    @Test
    @DisplayName("returning tridents cannot deal another Aspect hit")
    void returningCollisionRemainsDisabled() throws IOException {
        String src = read(ENTITY);
        assertTrue(Pattern.compile("protected EntityHitResult findHitEntity\\(Vec3 from, Vec3 to\\) \\{\\s*"
                        + "return getState\\(\\) == State\\.FLYING \\? "
                        + "super\\.findHitEntity\\(from, to\\) : null;")
                .matcher(src).find(), "only outbound FLYING state may acquire an entity hit");
    }
}
