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
 * Phase 2.25 source contract for Dawnpiercer's friend/foe separation, canonical Light application,
 * and anti-corruption verdict.
 *
 * <p>Split along the usual bootstrap seam: the behavior cannot run headless (Forge entities throw
 * {@code Not bootstrapped}), so the contract is pinned against the source the behavior compiles
 * from — the technique {@link FireTridentAspectBehaviorTest} established in Phase 2.19 and the
 * later Aspect suites extended.
 */
@DisplayName("Dawnpiercer Light Aspect behavior (Phase 2.25)")
class LightTridentAspectBehaviorTest {

    private static final Path SRC = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path LIGHT = SRC.resolve("trident/LightTridentAspectBehavior.java");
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
    @DisplayName("Light is a singleton, hit-only behavior with stable application constants")
    void singletonHitOnlyBehaviorHasStableConstants() throws IOException {
        String src = read(LIGHT);
        assertTrue(src.contains("public static final LightTridentAspectBehavior INSTANCE"));
        assertTrue(src.contains("private LightTridentAspectBehavior() {}"));
        assertEquals(2, occurrences(src, "void onHit("), "Light exposes onHit(owner, target) and Awakened overload");
        assertFalse(src.contains("onSoakSecond("), "Light must not invent timed soak behavior");
        assertFalse(src.contains("soakKey("), "Light must opt out through the interface default");
        assertTrue(src.contains("public static final int LIGHT_INTENSITY = 1;"));
        assertTrue(src.contains("public static final int LIGHT_DURATION_TICKS = 100;"));
        assertTrue(src.contains("\"primordial_trident_light\""), "ability attribution ID must be stable");
        assertTrue(src.contains("public static final float VERDICT_DAMAGE = 3.0f;"));
    }

    @Test
    @DisplayName("friend/foe separation: a struck player is untouched, before anything else runs")
    void struckPlayersAreExcludedFirst() throws IOException {
        String src = code(LIGHT);
        assertTrue(Pattern.compile("if \\(target instanceof Player\\) \\{\\s*return;\\s*\\}")
                .matcher(src).find(),
                "the player exclusion must be an explicit early return");
        assertTrue(index(src, "if (target instanceof Player)") < index(src, "ElementAPI.hasElement("),
                "the exclusion must precede the corruption read");
        assertTrue(index(src, "if (target instanceof Player)") < index(src, "ElementAPI.apply("),
                "the exclusion must precede the element application — a struck player is cleansed "
                        + "by nothing here, which is the design's named trap avoided");
    }

    @Test
    @DisplayName("each monster hit makes exactly one attributed canonical Element application")
    void hitMakesOneAttributedLightApplication() throws IOException {
        String src = read(LIGHT);
        assertEquals(1, occurrences(src, "ElementAPI.apply("),
                "one authoritative mutation request per hit");
        assertEquals(1, occurrences(src, "ElementApplication.fromAbility("),
                "one attributed request per hit");
        assertTrue(Pattern.compile("ElementAPI\\.apply\\(ElementApplication\\.fromAbility\\(\\s*"
                        + "target,\\s*ElementIds\\.LIGHT,\\s*awakened \\? 2 : LIGHT_INTENSITY,\\s*"
                        + "awakened \\? 140 : LIGHT_DURATION_TICKS,\\s*owner,\\s*LIGHT_TRIDENT_ABILITY_ID\\)\\);")
                .matcher(src).find(), "Light must flow through ElementApplication and ElementAPI");
    }

    @Test
    @DisplayName("the verdict checks LIGHT, DARKNESS, or Undead before applying, then strikes once")
    void verdictReadsCorruptionBeforeApplying() throws IOException {
        String src = code(LIGHT);
        int readIndex = index(src, "boolean verdictTarget =");
        int applyIndex = index(src, "ElementAPI.apply(");
        assertTrue(readIndex < applyIndex,
                "the verdict state read must precede this strike's own Light application");
        assertTrue(src.contains("ElementIds.DARKNESS") && src.contains("ElementIds.LIGHT")
                && src.contains("MobType.UNDEAD"),
                "v3.0.0: Verdict must trigger on DARKNESS, LIGHT, or Undead targets");
        assertTrue(Pattern.compile("if \\(verdictTarget\\) \\{\\s*verdict\\(owner, target, awakened\\);\\s*\\}")
                .matcher(src).find(), "the verdict must be gated on verdictTarget");
        assertEquals(1, occurrences(src, "verdict(owner, target, awakened);"), "exactly one verdict");
    }

    @Test
    @DisplayName("the verdict is indirect magic through i-frames with END_ROD and Light 3D pillar VFX")
    void verdictIsIndirectMagicWithEndRodPresentation() throws IOException {
        String src = read(LIGHT);
        assertTrue(src.contains("DualityDamageTypes.through(target, target.damageSources().indirectMagic(owner, owner), dmg)"),
                "the verdict must bypass i-frames via DualityDamageTypes.through");
        assertTrue(src.contains("ParticleTypes.END_ROD"),
                "the verdict's presentation is the END_ROD signature, per the VFX contract");
        assertTrue(src.contains("TridentImpactVfxPacket.STYLE_LIGHT"),
                "v3.2.0: Verdict must emit a Light 3D pillar");
    }

    @Test
    @DisplayName("Dawnpiercer is stateless and deterministic — no state, no roll, no parallel system")
    void behaviorIsStatelessDeterministicAndNonDuplicating() throws IOException {
        String src = code(LIGHT);
        for (String forbidden : new String[] {
                // No state of any kind — the gate is what the target is and carries, nothing else.
                "WeaponStacks",
                // No roll.
                "nextFloat", "nextDouble", "nextInt", "Random", "Math.random", "CHANCE",
                // §15.8 exclusions and §3 elemental authority: LightBehavior owns the holy mark,
                // the player cleanse and the anti-undead radiance; none of it is duplicated here.
                "MobEffects", "removeEffect", "heal(", "setHealth", "setInvulnerable",
                "Attributes.", "AttributeModifier", "isInvertedHealAndHarm",
                "ElementStorage", "ElementManager", "ReactionManager", "ReactionExecutor",
                "PersistentData", "LightBehavior",
                "EntityTypes.LIGHTNING_BOLT", "LightningBolt(", "addFreshEntity",
                "getEntities(", "AABB", "setBlock"
        }) {
            assertFalse(src.contains(forbidden),
                    "the dawn only applies the element and strikes — nothing borrowed or excluded: "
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
