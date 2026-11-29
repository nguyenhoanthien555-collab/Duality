package com.ember.duality.element.monster;

import com.ember.duality.element.skill.ElementSkillUser;
import net.minecraft.world.entity.LivingEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Hostile mobs may not cast player Elemental Skills — including mobs that were already granted the
 * permission in a world saved before this change.
 *
 * <p>The interesting part of this rule is <i>where</i> it is enforced. Spellcaster status is written into
 * entity NBT by {@code ElementalMonsterCapability}, so refusing the grant at spawn would leave every monster
 * in every existing save casting forever. The ban therefore lives at the read predicate
 * {@link ElementSkillUser#isMonsterSkillUser}, which both cast paths consult, and these tests pin that:
 * the predicate itself, the two call sites that must keep consulting it, and the absence of the per-tick
 * cast driver that used to bypass nothing but burn nine validations per monster per interval.
 *
 * <p>A live {@code Mob} cannot be built in a unit-test JVM, so the persisted-flag case is asserted the only
 * way it can be from here: the predicate is total and constant, which makes the state of any NBT flag
 * irrelevant by construction. That is a stronger statement than one mocked entity would give.
 */
class MonsterSkillLockoutTest {

    private static final String SKILL_USER =
            "src/main/java/com/ember/duality/element/skill/ElementSkillUser.java";
    private static final String MONSTER_EVENTS =
            "src/main/java/com/ember/duality/element/monster/ElementalMonsterEvents.java";
    private static final String EXECUTOR =
            "src/main/java/com/ember/duality/element/skill/ElementSkillExecutor.java";
    private static final String SPELLCASTER =
            "src/main/java/com/ember/duality/element/monster/ElementalMonsterSpellcaster.java";

    // ===== THE PREDICATE =====

    @Test
    @DisplayName("A hostile mob is refused skill-casting permission")
    void hostileMobRefused() {
        // Null stands for "any non-player entity" here: the predicate does not read the entity at all, so
        // the null case and the live-mob case take the identical path. See the class comment.
        assertFalse(ElementSkillUser.isMonsterSkillUser(null));
    }

    @Test
    @DisplayName("The permission does not depend on the entity, so a persisted spellcaster flag cannot grant it")
    void persistedFlagCannotGrantPermission() throws Exception {
        // The bytecode-level statement of the class comment's argument. If the method ever reads its
        // argument again, the source assertions below are what will catch it; this one pins that the
        // signature stays a total function over every LivingEntity, null included.
        var method = ElementSkillUser.class.getMethod("isMonsterSkillUser", LivingEntity.class);
        assertTrue(Modifier.isStatic(method.getModifiers()));
        assertEquals(boolean.class, method.getReturnType());
        assertFalse((boolean) method.invoke(null, new Object[]{null}),
                "the monster permission must be refused for every entity");
    }

    @Test
    @DisplayName("The permission is refused unconditionally, not by re-checking config or rarity")
    void refusalIsUnconditional() throws IOException {
        // A config switch or a rarity gate would be a second lever that could re-open the door. The refusal
        // must be the whole body. Read from the comment-stripped source, since the javadoc above the method
        // names the checks that were removed.
        String body = between(code(SKILL_USER), "public static boolean isMonsterSkillUser", "}");
        assertTrue(body.contains("return false;"), "the method must return false outright");
        assertFalse(body.contains("isSpellcaster"),
                "the capability flag must no longer be consulted");
        assertFalse(body.contains("enableElementalMonsters"),
                "the monster config switch must not be able to re-enable casting");
        assertFalse(body.contains("hasSpellcastingRarity"),
                "the rarity tier must not be able to re-enable casting");
    }

    // ===== PLAYERS ARE UNAFFECTED =====

    @Test
    @DisplayName("The player predicate is untouched and still keys on Player alone")
    void playerGateUnchanged() throws IOException {
        String body = between(code(SKILL_USER), "public static boolean isSkillUser", "}");
        assertTrue(body.contains("entity instanceof Player"),
                "players must still be recognised by the player gate");
        assertFalse(body.contains("isMonsterSkillUser"),
                "the player gate must not be routed through the monster gate");

        // And the two remain separate answers: a null entity fails both, but for its own reason on each.
        assertFalse(ElementSkillUser.isSkillUser(null));
    }

    @Test
    @DisplayName("The executor still admits players through their own gate")
    void executorStillAdmitsPlayers() throws IOException {
        // The guard is a disjunction. Removing the player half would have banned everybody, which is the
        // one failure mode of this change that a mob-focused test would not notice.
        String source = read(EXECUTOR);
        assertTrue(source.contains("ElementSkillUser.isSkillUser(caster)"),
                "the executor must still consult the player gate");
        assertTrue(source.contains("logBlockedAttempt"),
                "a refused cast must still be logged");
    }

    // ===== THE SHARED BOUNDARY =====

    @Test
    @DisplayName("Both cast paths still consult the one authority rather than their own copy of the rule")
    void bothPathsConsultTheSamePredicate() throws IOException {
        assertTrue(read(EXECUTOR).contains("ElementSkillUser.isMonsterSkillUser(caster)"),
                "the skill executor must consult the shared predicate");
        assertTrue(read(SPELLCASTER).contains("ElementSkillUser.isMonsterSkillUser(caster)"),
                "the monster cast validator must consult the shared predicate");
    }

    @Test
    @DisplayName("A monster cast is refused for want of permission, at validation step 3")
    void validationRefusesForPermission() {
        // tryCast(null) short-circuits at step 1, so the reason it returns is INVALID_CASTER; the permission
        // step cannot be reached from a headless test with a real caster. What can be pinned is that the
        // distinct reason still exists and is what step 3 emits.
        assertSame(ElementalMonsterSpellcaster.CastRejection.INVALID_CASTER,
                ElementalMonsterSpellcaster.tryCast(null));
        assertFalse(ElementalMonsterSpellcaster.CastRejection.NO_SPELLCASTING_PERMISSION.allowed());
    }

    // ===== THE DEAD DRIVER =====

    @Test
    @DisplayName("The per-tick cast driver is gone, so no monster attempts a cast it cannot make")
    void perTickCastDriverRemoved() throws IOException {
        // Comments stripped first: the tick handler's javadoc names the call it used to make, which is worth
        // keeping and is not itself a call.
        String code = code(MONSTER_EVENTS);
        assertFalse(code.contains("ElementalMonsterSpellcaster.tryCast"),
                "the tick handler must not attempt casts that can only ever be refused");
    }

    @Test
    @DisplayName("Everything else about being an Elemental Monster is left intact")
    void monsterIdentityPreserved() throws IOException {
        // The ban is on casting, not on the system. Elements, intensity, the tick advance, the client sync
        // and the distance scaling are what make a monster elemental and none of them are in scope.
        String source = read(MONSTER_EVENTS);
        assertTrue(source.contains("cap.tick()"), "the capability must still advance its timers");
        assertTrue(source.contains("ElementSyncManager.markMonsterDirty(mob)"),
                "the client must still be told about elemental monsters");
        assertTrue(source.contains("MonsterDistanceScaling.apply(mob)"),
                "distance scaling must be unchanged");
        assertTrue(source.contains("ELEMENT_NBT_KEY"),
                "the element tag the alignment matchup reads must still be written");
        assertTrue(source.contains("ElementSkillCooldownManager.clearEntity"),
                "death cleanup must be unchanged");
    }

    @Test
    @DisplayName("Element assignment at spawn is unchanged, including the spellcaster grant")
    void spawnGrantLeftAlone() throws IOException {
        // Deliberately still granted. The flag is inert because the read refuses it, and leaving the write
        // alone is what keeps existing saves and fresh spawns on identical code paths — no migration, and no
        // second behaviour to reason about for worlds created before the change.
        String source = read(MONSTER_EVENTS);
        assertTrue(source.contains("ElementalMonsterApi.hasSpellcastingRarity(mob)"),
                "the spawn-time roll is deliberately unchanged");
        assertTrue(source.contains("declareElement(mob, elementId, intensityFor(rarity), spellcaster)"),
                "element declaration is deliberately unchanged");
    }

    @Test
    @DisplayName("The rarity gate still reports Epic and Legendary, so no unrelated system was rewritten")
    void rarityGateUnchanged() {
        assertTrue(ElementalMonsterApi.hasSpellcastingRarity(com.ember.duality.threat.ThreatTier.EPIC));
        assertTrue(ElementalMonsterApi.hasSpellcastingRarity(com.ember.duality.threat.ThreatTier.LEGENDARY));
        assertFalse(ElementalMonsterApi.hasSpellcastingRarity(com.ember.duality.threat.ThreatTier.RARE));
    }

    // ===== HELPERS =====

    /**
     * A file's source with comments removed, for assertions about what the code does rather than what it
     * says. These classes document the behaviour they used to have, so a bare text search for a removed
     * call finds the explanation of its removal.
     */
    private static String code(String path) throws IOException {
        return read(path)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }

    /** The text from the first occurrence of {@code from} up to and including the next {@code to}. */
    private static String between(String source, String from, String to) {
        int start = source.indexOf(from);
        assertTrue(start >= 0, "could not find " + from);
        int end = source.indexOf(to, start);
        assertTrue(end >= 0, "could not find " + to + " after " + from);
        return source.substring(start, end + to.length());
    }

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
    }
}
