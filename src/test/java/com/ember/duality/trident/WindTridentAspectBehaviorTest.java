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
 * Phase 2.27 source contract for Skydancer's friend/foe separation, canonical Wind application,
 * and grounded-only gale spacing.
 *
 * <p>Split along the usual bootstrap seam: the behavior cannot run headless (Forge entities throw
 * {@code Not bootstrapped}), so the contract is pinned against the source the behavior compiles
 * from — the technique {@link FireTridentAspectBehaviorTest} established in Phase 2.19 and the
 * later Aspect suites extended.
 */
@DisplayName("Skydancer Wind Aspect behavior (Phase 2.27)")
class WindTridentAspectBehaviorTest {

    private static final Path SRC = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path WIND = SRC.resolve("trident/WindTridentAspectBehavior.java");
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

    private static int index(String source, String token) {
        int index = source.indexOf(token);
        assertTrue(index >= 0, "missing source contract token: " + token);
        return index;
    }

    @Test
    @DisplayName("Wind is a singleton, hit-only behavior with stable application constants")
    void singletonHitOnlyBehaviorHasStableConstants() throws IOException {
        String src = read(WIND);
        assertTrue(src.contains("public static final WindTridentAspectBehavior INSTANCE"));
        assertTrue(src.contains("private WindTridentAspectBehavior() {}"));
        assertEquals(1, occurrences(src, "void onHit("), "Wind must expose only one hit callback");
        assertFalse(src.contains("onSoakSecond("), "Wind must not invent timed soak behavior");
        assertFalse(src.contains("soakKey("), "Wind must opt out through the interface default");
        assertTrue(src.contains("public static final int WIND_INTENSITY = 1;"));
        assertTrue(src.contains("public static final int WIND_DURATION_TICKS = 60;"));
        assertTrue(src.contains("\"primordial_trident_wind\""), "ability attribution ID must be stable");
        assertTrue(src.contains("public static final double GALE_STRENGTH = 0.5;"));
    }

    @Test
    @DisplayName("friend/foe separation: a struck player is shoved by nothing, before anything else runs")
    void struckPlayersAreExcludedFirst() throws IOException {
        String src = code(WIND);
        assertTrue(Pattern.compile("if \\(target instanceof Player\\) \\{\\s*return;\\s*\\}")
                        .matcher(src).find(),
                "the player exclusion must be an explicit early return");
        assertTrue(index(src, "if (target instanceof Player)") < index(src, "ElementAPI.apply("),
                "the exclusion must precede the element application — displacement must respect "
                        + "players, who receive only the vanilla knockback every hit already carries");
        assertTrue(index(src, "if (target instanceof Player)") < index(src, "gale(owner, target);"),
                "no extra hidden push may land on a player");
    }

    @Test
    @DisplayName("each monster hit makes exactly one attributed canonical Element application")
    void hitMakesOneAttributedWindApplication() throws IOException {
        String src = read(WIND);
        assertEquals(1, occurrences(src, "ElementAPI.apply("),
                "one authoritative mutation request per hit");
        assertEquals(1, occurrences(src, "ElementApplication.fromAbility("),
                "one attributed request per hit");
        assertTrue(Pattern.compile("ElementAPI\\.apply\\(ElementApplication\\.fromAbility\\(\\s*"
                        + "target,\\s*ElementIds\\.WIND,\\s*WIND_INTENSITY,\\s*"
                        + "WIND_DURATION_TICKS,\\s*owner,\\s*WIND_TRIDENT_ABILITY_ID\\)\\);")
                        .matcher(src).find(), "Wind must flow through ElementApplication and ElementAPI");
    }

    @Test
    @DisplayName("the gale shoves only what stands, through the canonical knockback API, away from the wielder")
    void galeIsGroundedBoundedKnockbackAwayFromTheWielder() throws IOException {
        String src = code(WIND);
        assertTrue(Pattern.compile("if \\(!target\\.onGround\\(\\)\\) \\{\\s*return;\\s*\\}")
                        .matcher(src).find(),
                "the gale must be gated on the ground — nothing airborne, falling, or over a void "
                        + "is ever touched: no juggling, no fall grief");
        assertTrue(Pattern.compile("target\\.knockback\\(GALE_STRENGTH,\\s*"
                        + "owner\\.getX\\(\\) - target\\.getX\\(\\),\\s*"
                        + "owner\\.getZ\\(\\) - target\\.getZ\\(\\)\\)")
                        .matcher(src).find(),
                "the shove must be the canonical LivingEntity.knockback with the owner-relative "
                        + "direction that pushes the foe AWAY — the API subtracts knockback "
                        + "resistance and caps the lift, so bosses and Earth-branded foes are "
                        + "respected by the API itself");
        assertEquals(1, occurrences(src, "knockback("),
                "exactly one shove per validated hit");
        assertFalse(src.contains("setDeltaMovement("),
                "raw motion writing is forbidden — vanilla knockback is the server motion API");
        assertFalse(src.contains("target.hurt("),
                "the gale is MOTION, not damage — the weapon's own strike already resolved");
    }

    @Test
    @DisplayName("the gale presents with the CLOUD signature")
    void galePresentsWithCloudSignature() throws IOException {
        String src = read(WIND);
        assertTrue(src.contains("ParticleTypes.CLOUD"),
                "the gale's presentation is the Wind signature, per the VFX contract");
        assertTrue(src.contains("SoundEvents.PHANTOM_FLAP"),
                "one restrained wind sound at the real mechanic event");
    }

    @Test
    @DisplayName("Skydancer is stateless and deterministic — no state, no roll, no parallel system")
    void behaviorIsStatelessDeterministicAndNonDuplicating() throws IOException {
        String src = code(WIND);
        for (String forbidden : new String[] {
                // No state of any kind — the gale answers a validated hit, nothing else.
                "WeaponStacks",
                // No roll.
                "nextFloat", "nextDouble", "nextInt", "Random", "Math.random", "CHANCE",
                // No state read either — the gate is the friend/foe split and the ground alone.
                "ElementAPI.hasElement",
                // §17.8 exclusions and elemental authority: WindBehavior owns the catalyst slow;
                // no owner movement, no launches, no parallel displacement system.
                "MobEffects", "removeEffect", "heal(", "setHealth", "setInvulnerable",
                "Attributes.", "AttributeModifier", "MOVEMENT_SPEED",
                "ElementStorage", "ElementManager", "ReactionManager", "ReactionExecutor",
                "PersistentData", "WindBehavior",
                "EntityTypes.LIGHTNING_BOLT", "LightningBolt(", "addFreshEntity",
                "getEntities(", "AABB", "setBlock"
        }) {
            assertFalse(src.contains(forbidden),
                    "the wind only applies the element and shoves — nothing borrowed or excluded: "
                            + forbidden);
        }
    }

    @Test
    @DisplayName("the shared callers dispatch one server-owned callback per validated hit")
    void sharedCallersDispatchExactlyOnce() throws IOException {
        String item = read(ITEM);
        String entity = read(ENTITY);
        assertEquals(1, occurrences(item, ".onHit(player, target);"),
                "melee dispatch must occur once");
        assertTrue(Pattern.compile("if \\(!target\\.level\\(\\)\\.isClientSide\\s*"
                        + "&& attacker instanceof ServerPlayer player\\s*"
                        + "&& target\\.isAlive\\(\\)")
                        .matcher(item).find(), "melee dispatch must remain server/player/alive gated");
        assertEquals(1, occurrences(entity, "behavior.onHit(player, living);"),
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
