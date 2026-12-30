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
 * Phase 2.21 source contract for Stormcall's Lightning application and its gated discharge.
 *
 * <p>Split along the usual bootstrap seam: the behavior cannot run headless (Forge entities throw
 * {@code Not bootstrapped}), so the contract is pinned against the source the behavior compiles
 * from — the technique {@link FireTridentAspectBehaviorTest} established in Phase 2.19.
 */
@DisplayName("Stormcall Lightning Aspect behavior (Phase 2.21)")
class LightningTridentAspectBehaviorTest {

    private static final Path SRC = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path LIGHTNING = SRC.resolve("trident/LightningTridentAspectBehavior.java");
    private static final Path ITEM = SRC.resolve("trident/PrimordialTridentItem.java");
    private static final Path ENTITY = SRC.resolve("trident/TridentStrikeEntity.java");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static int occurrences(String source, String token) {
        int count = 0;
        for (int offset = 0; (offset = source.indexOf(token, offset)) >= 0; offset += token.length()) {
            count++;
        }
        return count;
    }

    @Test
    @DisplayName("Lightning is a singleton, hit-only behavior with stable application and proc constants")
    void singletonHitOnlyBehaviorHasStableConstants() throws IOException {
        String src = read(LIGHTNING);
        assertTrue(src.contains("public static final LightningTridentAspectBehavior INSTANCE"));
        assertTrue(src.contains("private LightningTridentAspectBehavior() {}"));
        assertEquals(2, occurrences(src, "void onHit("), "Lightning exposes onHit(owner, target) and Awakened overload");
        assertFalse(src.contains("onSoakSecond("), "Lightning must not invent timed soak behavior");
        assertFalse(src.contains("soakKey("), "Lightning must opt out through the interface default");
        assertTrue(src.contains("public static final int LIGHTNING_INTENSITY = 1;"));
        assertTrue(src.contains("public static final int LIGHTNING_DURATION_TICKS = 80;"));
        assertTrue(src.contains("\"primordial_trident_lightning\""),
                "ability attribution ID must be stable");
        assertTrue(src.contains("public static final int DISCHARGE_COOLDOWN_TICKS = 40;"));
        assertTrue(src.contains("public static final float DISCHARGE_CHANCE = 0.25f;"));
        assertTrue(src.contains("public static final float DISCHARGE_DAMAGE = 3.0f;"));
    }

    @Test
    @DisplayName("each Lightning hit makes exactly one attributed canonical Element application")
    void hitMakesOneAttributedLightningApplication() throws IOException {
        String src = read(LIGHTNING);
        assertEquals(1, occurrences(src, "ElementAPI.apply("),
                "one authoritative mutation request per hit");
        assertEquals(1, occurrences(src, "ElementApplication.fromAbility("),
                "one attributed request per hit");
        assertTrue(Pattern.compile("ElementAPI\\.apply\\(ElementApplication\\.fromAbility\\(\\s*"
                        + "target,\\s*ElementIds\\.LIGHTNING,\\s*awakened \\? 2 : LIGHTNING_INTENSITY,\\s*"
                        + "awakened \\? 120 : LIGHTNING_DURATION_TICKS,\\s*owner,\\s*LIGHTNING_TRIDENT_ABILITY_ID\\)\\);")
                .matcher(src).find(), "Lightning must flow through ElementApplication and ElementAPI");
    }

    @Test
    @DisplayName("the discharge is gated by a read-then-add cooldown, exactly like Tideborn's arc")
    void dischargeIsGatedByReadThenAddCooldown() throws IOException {
        String src = read(LIGHTNING);
        assertTrue(Pattern.compile(
                        "float chance = awakened \\? 0\\.35f : DISCHARGE_CHANCE;\\s*"
                                + "int cd = awakened \\? 30 : DISCHARGE_COOLDOWN_TICKS;\\s*"
                                + "if \\(WeaponStacks\\.stacks\\(target, DISCHARGE_COOLDOWN_KEY, owner\\.getUUID\\(\\), now\\) == 0\\s*"
                                + "&& owner\\.getRandom\\(\\)\\.nextFloat\\(\\) < chance\\) \\{\\s*"
                                + "WeaponStacks\\.add\\(target, DISCHARGE_COOLDOWN_KEY, owner\\.getUUID\\(\\), now, 1, cd\\);\\s*"
                                + "staticDischarge\\(owner, target, awakened\\);\\s*\\}")
                        .matcher(src).find(),
                "the gate must read the cooldown marker before rolling, then add it — an add-first "
                        + "gate would REFRESH the window on every hit and the discharge could never "
                        + "fire twice");
        assertEquals(1, occurrences(src, "staticDischarge(owner, target, awakened);"),
                "exactly one discharge per gated roll");
    }

    @Test
    @DisplayName("the discharge is direct server magic with spark presentation — never a LightningBolt")
    void dischargeNeverSpawnsALightningBolt() throws IOException {
        String src = read(LIGHTNING);
        assertTrue(Pattern.compile("float dmg = awakened \\? 5\\.5f : DISCHARGE_DAMAGE;\\s*"
                        + "DualityDamageTypes\\.through\\(target,\\s*target\\.damageSources\\(\\)\\.indirectMagic\\(owner, owner\\),"
                        + "\\s*dmg\\)")
                .matcher(src).find(),
                "the discharge must be direct indirectMagic damage wrapped in DualityDamageTypes.through attributed to the wielder");
        assertTrue(src.contains("ParticleTypes.ELECTRIC_SPARK"),
                "the discharge's presentation is the spark particle, per the VFX contract");
        // Code forms only: the word LightningBolt appears in the explanatory JavaDoc, and may —
        // the invariant is that no LightningBolt ENTITY is ever constructed.
        assertFalse(src.contains("EntityTypes.LIGHTNING_BOLT"), "no LightningBolt entity reference");
        assertFalse(src.contains("LightningBolt("), "no LightningBolt construction");
        assertFalse(src.contains("addFreshEntity"), "the proc spawns nothing into the world");
        for (String forbidden : new String[] {
                "setWeather", "getEntities(", "AABB", "setSecondsOnFire", "ignite"
        }) {
            assertFalse(src.contains(forbidden),
                    "the discharge must not mutate weather, chain, or ignite: " + forbidden);
        }
    }

    @Test
    @DisplayName("Stormcall duplicates no Lightning, reaction, timer, or direct-state system")
    void behaviorContainsNoParallelGameplaySystem() throws IOException {
        // Strip comments first: the JavaDoc names the systems that OWN this behaviour's effects
        // (LightningBehavior, ReactionManager) — the contract is that none of them is *called* here.
        String src = read(LIGHTNING)
                .replaceAll("//.*", "")
                .replaceAll("/\\*[\\s\\S]*?\\*/", "");
        for (String forbidden : new String[] {
                "ElementStorage", "ElementManager", "ReactionManager", "ReactionExecutor",
                "PersistentData", "AttributeModifier", "Attributes."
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
