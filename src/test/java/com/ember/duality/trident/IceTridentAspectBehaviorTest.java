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
 * Phase 2.22 source contract for Frostveil's Ice application and its deterministic
 * setup-and-shatter cadence.
 *
 * <p>Split along the usual bootstrap seam: the behavior cannot run headless (Forge entities throw
 * {@code Not bootstrapped}), so the contract is pinned against the source the behavior compiles
 * from — the technique {@link FireTridentAspectBehaviorTest} established in Phase 2.19 and
 * {@link LightningTridentAspectBehaviorTest} extended in Phase 2.21.
 */
@DisplayName("Frostveil Ice Aspect behavior (Phase 2.22)")
class IceTridentAspectBehaviorTest {

    private static final Path SRC = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path ICE = SRC.resolve("trident/IceTridentAspectBehavior.java");
    private static final Path ITEM = SRC.resolve("trident/PrimordialTridentItem.java");
    private static final Path ENTITY = SRC.resolve("trident/TridentStrikeEntity.java");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    /** The behavior's code with comments stripped — prose may name the systems that own the
     *  effects; the contract is that none of them is *called* here. */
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
    @DisplayName("Ice is a singleton, hit-only behavior with stable application and cadence constants")
    void singletonHitOnlyBehaviorHasStableConstants() throws IOException {
        String src = read(ICE);
        assertTrue(src.contains("public static final IceTridentAspectBehavior INSTANCE"));
        assertTrue(src.contains("private IceTridentAspectBehavior() {}"));
        assertEquals(2, occurrences(src, "void onHit("), "Ice exposes onHit(owner, target) and Awakened overload");
        assertFalse(src.contains("onSoakSecond("), "Ice must not invent timed soak behavior");
        assertFalse(src.contains("soakKey("), "Ice must opt out through the interface default");
        assertTrue(src.contains("public static final int ICE_INTENSITY = 1;"));
        assertTrue(src.contains("public static final int ICE_DURATION_TICKS = 100;"));
        assertTrue(src.contains("\"primordial_trident_ice\""), "ability attribution ID must be stable");
        assertTrue(src.contains("public static final int CHILL_MAX = 3;"));
        assertTrue(src.contains("public static final int CHILL_WINDOW_TICKS = 200;"));
        assertTrue(src.contains("public static final float SHATTER_DAMAGE = 5.0f;"));
    }

    @Test
    @DisplayName("the cadence is deterministic — no roll anywhere in the behavior")
    void cadenceIsDeterministic() throws IOException {
        String src = code(ICE);
        for (String forbidden : new String[] {
                "nextFloat", "nextDouble", "nextInt", "Random", "Math.random", "CHANCE"
        }) {
            assertFalse(src.contains(forbidden),
                    "the shatter must fire on the third hit, never on a roll: " + forbidden);
        }
    }

    @Test
    @DisplayName("each Ice hit makes exactly one attributed canonical Element application")
    void hitMakesOneAttributedIceApplication() throws IOException {
        String src = read(ICE);
        assertEquals(1, occurrences(src, "ElementAPI.apply("),
                "one authoritative mutation request per hit");
        assertEquals(1, occurrences(src, "ElementApplication.fromAbility("),
                "one attributed request per hit");
        assertTrue(Pattern.compile("ElementAPI\\.apply\\(ElementApplication\\.fromAbility\\(\\s*"
                        + "target,\\s*ElementIds\\.ICE,\\s*awakened \\? 2 : ICE_INTENSITY,\\s*"
                        + "awakened \\? 140 : ICE_DURATION_TICKS,\\s*owner,\\s*ICE_TRIDENT_ABILITY_ID\\)\\);")
                .matcher(src).find(), "Ice must flow through ElementApplication and ElementAPI");
    }

    @Test
    @DisplayName("two hits bank rime, the third shatters it and consumes the stacks")
    void thirdHitShattersAndConsumes() throws IOException {
        String src = read(ICE);
        assertTrue(Pattern.compile(
                        "int rime = WeaponStacks\\.stacks\\(target, CHILL_KEY, owner\\.getUUID\\(\\), now\\);\\s*"
                                + "if \\(rime \\+ 1 >= CHILL_MAX\\) \\{\\s*"
                                + "WeaponStacks\\.clear\\(target, CHILL_KEY, owner\\.getUUID\\(\\)\\);\\s*"
                                + "shatter\\(owner, target, awakened\\);\\s*"
                                + "\\} else \\{\\s*"
                                + "WeaponStacks\\.add\\(target, CHILL_KEY, owner\\.getUUID\\(\\), now, CHILL_MAX,"
                                + "\\s*CHILL_WINDOW_TICKS\\);\\s*"
                                + "\\}")
                        .matcher(src).find(),
                "the read must gate the branch: at cap-1 the hit shatters and clears, below it banks "
                        + "one rime stack — reading before adding means the cap is never overshot and "
                        + "clearing is what makes the cadence restart");
        assertEquals(1, occurrences(src, "WeaponStacks.clear("), "exactly one consume, on the shatter");
        assertEquals(1, occurrences(src, "WeaponStacks.add("), "exactly one bank, in the else branch");
        assertEquals(1, occurrences(src, "shatter(owner, target, awakened);"), "exactly one shatter call");
    }

    @Test
    @DisplayName("the shatter is direct server magic with snowflake presentation — never a freeze")
    void shatterNeverFreezesOrSpawnsAnything() throws IOException {
        String src = read(ICE);
        assertTrue(Pattern.compile("float dmg = awakened \\? 8\\.5f : SHATTER_DAMAGE;\\s*"
                        + "DualityDamageTypes\\.through\\(target,\\s*target\\.damageSources\\(\\)\\.indirectMagic\\(owner, owner\\),"
                        + "\\s*dmg\\)")
                .matcher(src).find(),
                "the shatter must be direct indirectMagic damage wrapped in DualityDamageTypes.through attributed to the wielder");
        assertTrue(src.contains("ParticleTypes.SNOWFLAKE"),
                "the shatter's presentation is the snowflake particle, per the VFX contract");
        for (String forbidden : new String[] {
                "EntityTypes.LIGHTNING_BOLT", "LightningBolt(", "addFreshEntity",
                "MOVEMENT_SLOWDOWN", "MobEffects", "AttributeModifier", "Attributes.",
                "setSecondsOnFire", "BLOCK", "level.setBlock"
        }) {
            assertFalse(code(ICE).contains(forbidden) || src.contains(forbidden),
                    "the shatter must not freeze, slow, ignite, or touch the world: " + forbidden);
        }
    }

    @Test
    @DisplayName("Frostveil duplicates no Ice, reaction, timer, or direct-state system")
    void behaviorContainsNoParallelGameplaySystem() throws IOException {
        String src = code(ICE);
        for (String forbidden : new String[] {
                "ElementStorage", "ElementManager", "ReactionManager", "ReactionExecutor",
                "PersistentData", "IceBehavior"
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
