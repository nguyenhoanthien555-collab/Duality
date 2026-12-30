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
 * Phase 2.23 source contract for Worldshard's Earth application and its wielder-cadence heavy
 * strike.
 *
 * <p>Split along the usual bootstrap seam: the behavior cannot run headless (Forge entities throw
 * {@code Not bootstrapped}), so the contract is pinned against the source the behavior compiles
 * from — the technique {@link FireTridentAspectBehaviorTest} established in Phase 2.19 and the
 * later Aspect suites extended.
 */
@DisplayName("Worldshard Earth Aspect behavior (Phase 2.23)")
class EarthTridentAspectBehaviorTest {

    private static final Path SRC = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path EARTH = SRC.resolve("trident/EarthTridentAspectBehavior.java");
    private static final Path ITEM = SRC.resolve("trident/PrimordialTridentItem.java");
    private static final Path ENTITY = SRC.resolve("trident/TridentStrikeEntity.java");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    /** The behavior's code with comments stripped — prose names the systems that own the effects
     *  (and the exclusions); the contract is about what the code calls. */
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
    @DisplayName("Earth is a singleton, hit-only behavior with stable application and cadence constants")
    void singletonHitOnlyBehaviorHasStableConstants() throws IOException {
        String src = read(EARTH);
        assertTrue(src.contains("public static final EarthTridentAspectBehavior INSTANCE"));
        assertTrue(src.contains("private EarthTridentAspectBehavior() {}"));
        assertEquals(2, occurrences(src, "void onHit("), "Earth exposes onHit(owner, target) and Awakened overload");
        assertFalse(src.contains("onSoakSecond("), "Earth must not invent timed soak behavior");
        assertFalse(src.contains("soakKey("), "Earth must opt out through the interface default");
        assertTrue(src.contains("public static final int EARTH_INTENSITY = 1;"));
        assertTrue(src.contains("public static final int EARTH_DURATION_TICKS = 100;"));
        assertTrue(src.contains("\"primordial_trident_earth\""), "ability attribution ID must be stable");
        assertTrue(src.contains("public static final int HEAVY_COOLDOWN_TICKS = 100;"));
        assertTrue(src.contains("public static final float HEAVY_DAMAGE = 6.0f;"));
    }

    @Test
    @DisplayName("each Earth hit makes exactly one attributed canonical Element application")
    void hitMakesOneAttributedEarthApplication() throws IOException {
        String src = read(EARTH);
        assertEquals(1, occurrences(src, "ElementAPI.apply("),
                "one authoritative mutation request per hit");
        assertEquals(1, occurrences(src, "ElementApplication.fromAbility("),
                "one attributed request per hit");
        assertTrue(Pattern.compile("ElementAPI\\.apply\\(ElementApplication\\.fromAbility\\(\\s*"
                        + "target,\\s*ElementIds\\.EARTH,\\s*awakened \\? 2 : EARTH_INTENSITY,\\s*"
                        + "awakened \\? 140 : EARTH_DURATION_TICKS,\\s*owner,\\s*EARTH_TRIDENT_ABILITY_ID\\)\\);")
                .matcher(src).find(), "Earth must flow through ElementApplication and ElementAPI");
    }

    @Test
    @DisplayName("the heavy strike is gated by a wielder-side ready/stamp cadence — never per-target state")
    void heavyStrikeIsWielderCadenceNotTargetState() throws IOException {
        String src = read(EARTH);
        assertTrue(Pattern.compile(
                        "int cd = awakened \\? 75 : HEAVY_COOLDOWN_TICKS;\\s*"
                                + "if \\(WeaponStacks\\.ready\\(owner, HEAVY_COOLDOWN_KEY, now, cd\\)\\) \\{\\s*"
                                + "WeaponStacks\\.stamp\\(owner, HEAVY_COOLDOWN_KEY, now\\);\\s*"
                                + "heavyStrike\\(owner, target, awakened\\);\\s*\\}")
                        .matcher(src).find(),
                "the gate must be ready-then-stamp on the WIELDER — the first hit after the "
                        + "grounding lands heavy on whatever it meets");
        assertEquals(1, occurrences(src, "WeaponStacks.ready("), "exactly one readiness check");
        assertEquals(1, occurrences(src, "WeaponStacks.stamp("), "exactly one stamp, before the strike");
        assertEquals(1, occurrences(src, "heavyStrike(owner, target, awakened);"), "exactly one heavy strike");
        // Differentiation: the other proc Aspects keep their gates on the TARGET. Worldshard's
        // identity is that it books nothing on the target — the cadence is the wielder's own.
        String stripped = code(EARTH);
        for (String targetSide : new String[] {
                "WeaponStacks.stacks(", "WeaponStacks.add(", "WeaponStacks.clear("
        }) {
            assertFalse(stripped.contains(targetSide),
                    "Worldshard must not keep per-target state (that is Tideborn/Stormcall/"
                            + "Frostveil territory): " + targetSide);
        }
    }

    @Test
    @DisplayName("the cadence is deterministic — no roll anywhere in the behavior")
    void cadenceIsDeterministic() throws IOException {
        String src = code(EARTH);
        for (String forbidden : new String[] {
                "nextFloat", "nextDouble", "nextInt", "Random", "Math.random", "CHANCE"
        }) {
            assertFalse(src.contains(forbidden),
                    "the heavy strike must fire on the wielder's cadence, never on a roll: "
                            + forbidden);
        }
    }

    @Test
    @DisplayName("the heavy strike is one-body force — no knockback, no area, no block, no entity")
    void heavyStrikeDisplacesNothingAndTouchesOneBody() throws IOException {
        String src = read(EARTH);
        assertTrue(Pattern.compile("float dmg = awakened \\? 9\\.0f : HEAVY_DAMAGE;\\s*"
                        + "DualityDamageTypes\\.through\\(target,\\s*target\\.damageSources\\(\\)\\.indirectMagic\\(owner, owner\\),"
                        + "\\s*dmg\\)")
                .matcher(src).find(),
                "the heavy strike must be direct indirectMagic damage wrapped in DualityDamageTypes.through attributed to the wielder");
        assertTrue(src.contains("ParticleTypes.POOF"),
                "the heavy strike's presentation is the POOF signature, per the VFX contract");
        // §11 exclusions, enforced on code (prose discusses the knockback trap it avoids):
        for (String forbidden : new String[] {
                "knockback", "push(", "setDeltaMovement", "Explosion", "GENERIC_EXPLODE",
                "getEntities(", "AABB", "setBlock", "EntityTypes.LIGHTNING_BOLT",
                "LightningBolt(", "addFreshEntity", "MobEffects", "AttributeModifier",
                "Attributes.", "KNOCKBACK"
        }) {
            assertFalse(code(EARTH).contains(forbidden),
                    "the heavy strike must not displace, explode, chain, or alter attributes: "
                            + forbidden);
        }
    }

    @Test
    @DisplayName("Worldshard duplicates no Earth, reaction, timer, or direct-state system")
    void behaviorContainsNoParallelGameplaySystem() throws IOException {
        String src = code(EARTH);
        for (String forbidden : new String[] {
                "ElementStorage", "ElementManager", "ReactionManager", "ReactionExecutor",
                "PersistentData", "EarthBehavior"
        }) {
            assertFalse(src.contains(forbidden),
                    "canonical systems must retain ownership; found " + forbidden);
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
