package com.ember.duality.worldmemory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Repeat boss kills must keep paying past the tenth.
 *
 * <p>The reward chain read {@code else if (kills >= 2 && kills <= 9)} then an exclusive
 * {@code else if (kills == 10)}. Two holes fell out of that: the tenth kill swapped its materials for the
 * Master Slayer milestone, and every kill from the eleventh on matched no branch and paid nothing at all.
 * Celestial Ingot and Radiant Crystal have no other renewable source outside elite drops, so the boss a
 * player had mastered became the one boss not worth returning to.
 *
 * <p>This runs on the source text because the branch is inside a {@code LivingDeathEvent} handler that
 * needs a ServerLevel, a victim entity and two saved-data instances to reach — none of which exist in a
 * headless test — and because what regressed was the <em>shape</em> of the branch rather than a value.
 */
class BossRepeatRewardTest {

    private static final Path HANDLER = Path.of("src", "main", "java", "com", "ember", "duality",
            "worldmemory", "LivingWorldGameplayHandler.java");

    private static String source() throws IOException {
        assertTrue(Files.isRegularFile(HANDLER),
                "Cannot read " + HANDLER.toAbsolutePath() + " — tests must run from the project directory");
        return Files.readString(HANDLER, StandardCharsets.UTF_8);
    }

    /**
     * The handler carries a comment explaining the branch this test guards, and that comment quotes the
     * old code. Asserting against raw file text would match the explanation instead of the implementation,
     * so comments come out first.
     */
    private static String code() throws IOException {
        return source()
                .replaceAll("(?s)/\\*.*?\\*/", " ")
                .replaceAll("(?m)//.*$", " ");
    }

    @Test
    @DisplayName("The repeat-kill reward has no upper bound")
    void repeatRewardHasNoCeiling() throws IOException {
        String src = code();

        assertFalse(src.contains("kills <= 9"),
                "an upper bound on the repeat-kill reward means kills 11 and up pay nothing; the "
                        + "milestone at 10 must be an additional branch, not an alternative one");
        assertTrue(src.contains("if (kills >= 2) {"),
                "the reward must still be gated at the second kill — isBossDefeated lives in "
                        + "WorldMemoryData and the count in EnemyMemoryData, so a world where one was "
                        + "reset without the other must not pay a first kill twice");
    }

    @Test
    @DisplayName("The Master Slayer milestone no longer costs the player that kill's materials")
    void milestoneDoesNotReplaceTheReward() throws IOException {
        String src = code();

        int reward = src.indexOf("if (kills >= 2) {");
        int milestone = src.indexOf("if (kills == 10) {");
        assertTrue(reward >= 0 && milestone > reward,
                "the milestone check must sit after the reward inside the same block, so the tenth kill "
                        + "collects both: " + reward + " / " + milestone);
        assertFalse(src.substring(reward, milestone).contains("else"),
                "an else between the two puts them back in competition");
    }

    @Test
    @DisplayName("The unique boss materials stay owned by BossManager alone")
    void uniqueDropsAreNotDuplicatedHere() throws IOException {
        String src = code();

        // BossManager.onBossDeath spawns Withered Heart / Dragon Soul / Echo Core on the same
        // LivingDeathEvent. This handler dropping them too is what once yielded two per boss.
        for (String unique : new String[]{"WITHERED_HEART", "DRAGON_SOUL", "ECHO_CORE"}) {
            assertFalse(src.contains(unique),
                    unique + " is BossManager's to drop; spawning it here as well gives every Wither, "
                            + "Ender Dragon and Warden two of its unique material instead of one");
        }
    }
}
