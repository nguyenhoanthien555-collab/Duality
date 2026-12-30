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
 * Phase 2.26 source contract for Verdant's friend/foe separation, canonical Nature application,
 * and wielder-side measured regrowth.
 *
 * <p>Split along the usual bootstrap seam: the behavior cannot run headless (Forge entities throw
 * {@code Not bootstrapped}), so the contract is pinned against the source the behavior compiles
 * from — the technique {@link FireTridentAspectBehaviorTest} established in Phase 2.19 and the
 * later Aspect suites extended.
 */
@DisplayName("Verdant Nature Aspect behavior (Phase 2.26)")
class NatureTridentAspectBehaviorTest {

    private static final Path SRC = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path NATURE = SRC.resolve("trident/NatureTridentAspectBehavior.java");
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
    @DisplayName("Nature is a singleton, hit-only behavior with stable application constants")
    void singletonHitOnlyBehaviorHasStableConstants() throws IOException {
        String src = read(NATURE);
        assertTrue(src.contains("public static final NatureTridentAspectBehavior INSTANCE"));
        assertTrue(src.contains("private NatureTridentAspectBehavior() {}"));
        assertEquals(2, occurrences(src, "void onHit("), "Nature exposes onHit(owner, target) and Awakened overload");
        assertFalse(src.contains("onSoakSecond("), "Nature must not invent timed soak behavior");
        assertFalse(src.contains("soakKey("), "Nature must opt out through the interface default");
        assertTrue(src.contains("public static final int NATURE_INTENSITY = 1;"));
        assertTrue(src.contains("public static final int NATURE_DURATION_TICKS = 100;"));
        assertTrue(src.contains("\"primordial_trident_nature\""), "ability attribution ID must be stable");
        assertTrue(src.contains("public static final float REGROWTH_HEAL = 1.0f;"));
    }

    @Test
    @DisplayName("friend/foe separation: a struck player is healed by nothing, before anything else runs")
    void struckPlayersAreExcludedFirst() throws IOException {
        String src = code(NATURE);
        assertTrue(Pattern.compile("if \\(target instanceof Player\\) \\{\\s*return;\\s*\\}")
                        .matcher(src).find(),
                "the player exclusion must be an explicit early return");
        assertTrue(index(src, "if (target instanceof Player)") < index(src, "ElementAPI.apply("),
                "the exclusion must precede the element application — a struck player would be "
                        + "HEALED by NatureBehavior, the design's named accidental-hostile-healing trap");
        assertTrue(index(src, "if (target instanceof Player)") < index(src, "regrowth(owner, target, awakened);"),
                "no sustain may be drawn from striking a player either");
    }

    @Test
    @DisplayName("each monster hit makes exactly one attributed canonical Element application")
    void hitMakesOneAttributedNatureApplication() throws IOException {
        String src = read(NATURE);
        assertEquals(1, occurrences(src, "ElementAPI.apply("),
                "one authoritative mutation request per hit");
        assertEquals(1, occurrences(src, "ElementApplication.fromAbility("),
                "one attributed request per hit");
        assertTrue(Pattern.compile("ElementAPI\\.apply\\(ElementApplication\\.fromAbility\\(\\s*"
                        + "target,\\s*ElementIds\\.NATURE,\\s*awakened \\? 2 : NATURE_INTENSITY,\\s*"
                        + "awakened \\? 140 : NATURE_DURATION_TICKS,\\s*owner,\\s*NATURE_TRIDENT_ABILITY_ID\\)\\);")
                        .matcher(src).find(), "Nature must flow through ElementApplication and ElementAPI");
    }

    @Test
    @DisplayName("the regrowth heals the WIELDER, only what is missing — never the target")
    void regrowthHealsTheWielderNotTheTarget() throws IOException {
        String src = code(NATURE);
        assertTrue(Pattern.compile("if \\(owner\\.getHealth\\(\\) >= owner\\.getMaxHealth\\(\\)\\) \\{\\s*"
                        + "return;\\s*\\}")
                        .matcher(src).find(),
                "measured sustain: the regrowth must stop at full health — only the wielder's "
                        + "wounds set the limit");
        assertTrue(src.contains("owner.heal(awakened ? 1.8f : REGROWTH_HEAL);"),
                "the payoff lands on the wielder — the only Aspect whose does");
        assertFalse(src.contains("target.heal("),
                "the struck foe is never healed — the entangle belongs to the element, the growth "
                        + "to the wielder");
        assertFalse(src.contains("target.hurt("),
                "Verdant adds no damage instance of its own — not a reskinned verdict, arc or shatter");
    }

    @Test
    @DisplayName("the regrowth presents with the HAPPY_VILLAGER signature")
    void regrowthPresentsWithHappyVillagerSignature() throws IOException {
        String src = read(NATURE);
        assertTrue(src.contains("ParticleTypes.HAPPY_VILLAGER"),
                "the regrowth's presentation is the Nature signature, per the VFX contract");
        assertTrue(src.contains("SoundEvents.AZALEA_LEAVES_PLACE"),
                "one restrained nature sound at the real mechanic event");
    }

    @Test
    @DisplayName("Verdant is stateless and deterministic — no state, no roll, no parallel system")
    void behaviorIsStatelessDeterministicAndNonDuplicating() throws IOException {
        String src = code(NATURE);
        for (String forbidden : new String[] {
                // No state of any kind — the regrowth answers a validated hit, nothing else.
                "WeaponStacks",
                // No roll.
                "nextFloat", "nextDouble", "nextInt", "Random", "Math.random", "CHANCE",
                // No state read either — the gate is the friend/foe split alone, which is what
                // separates Verdant from Dawnpiercer's corruption-read verdict.
                "ElementAPI.hasElement",
                // §14.8 exclusions and §3 elemental authority: NatureBehavior owns the entangle
                // slow and the player heal; none of it is duplicated here.
                "MobEffects", "removeEffect", "setHealth", "setInvulnerable",
                "Attributes.", "AttributeModifier", "MOVEMENT_SPEED",
                "ElementStorage", "ElementManager", "ReactionManager", "ReactionExecutor",
                "PersistentData", "NatureBehavior",
                "EntityTypes.LIGHTNING_BOLT", "LightningBolt(", "addFreshEntity",
                "getEntities(", "AABB", "setBlock"
        }) {
            assertFalse(src.contains(forbidden),
                    "the wild only applies the element and grows the wielder — nothing borrowed "
                            + "or excluded: " + forbidden);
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
