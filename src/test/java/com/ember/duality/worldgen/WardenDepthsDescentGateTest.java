package com.ember.duality.worldgen;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether beating the cathedral still opens the descent, or can spend the arena's one defeat mark without it.
 *
 * <p>Read from source rather than exercised, for the reason {@link WardenDepthsCavernFaceTest} documents:
 * {@code WardenDepthsBossController} cannot be loaded in this suite at all — its work needs a
 * {@code ServerLevel}, a structure manager and a live Forge event bus — so what is checked is the ordering the
 * defect turned on. {@link WardenDepthsProgressTest} covers the same lifecycle from the data side, where
 * {@code WardenDepthsData} is plain NBT and can be exercised for real.
 *
 * <p>The defect: {@code onBossDeath} wrote {@code recordBossDefeat} first and then called
 * {@code openDescentGate}, which refuses in two places — a replan that does not contain the arena that asked
 * for it, and a replan with no descent in it. Both are reachable on a save whose pieces predate recorded
 * anchors: {@code CompoundTag.getInt} answers 0 for a key that is not there, so such a piece loads with anchor
 * {@code (0, 0, 0)} and seed {@code 0} and replans a dungeon at the world origin. On either refusal the mark
 * was already spent, and there is nothing left in the mod that can come back for it — {@code descentSeal} has
 * exactly one runtime caller, {@code arm} returns immediately for an arena it reads as beaten, and its one
 * retry is explicitly skipped for the cathedral. The staircase stays walled up and every room below the castle
 * is unreachable for the life of the save.
 *
 * <p>So the consequence goes before the mark on that branch, and the mark's own javadoc invariant —
 * "Unrecorded, the arena simply re-arms on the next visit" — becomes true for it. The final chamber keeps the
 * opposite order on purpose, which is the second half of what is asserted here.
 */
class WardenDepthsDescentGateTest {

    private static final Path SOURCE = Path.of("src", "main", "java", "com", "ember", "duality", "worldgen",
            "WardenDepthsBossController.java");

    /** {@code BoundingBox someName = openDescentGate(...)}, whatever the local is called. */
    private static final Pattern OPENED = Pattern.compile("BoundingBox\\s+(\\w+)\\s*=\\s*openDescentGate\\(");

    @Test
    void theCathedralUnsealsTheDescentBeforeItSpendsTheDefeatMark() throws IOException {
        String body = method("public static void onBossDeath(");

        int opened = body.indexOf("openDescentGate(");
        int marked = body.indexOf("recordBossDefeat(");
        assertTrue(opened >= 0, "onBossDeath no longer calls openDescentGate. Beating the cathedral is the only "
                + "thing that unseals the staircase, so if that call has gone the dungeon has no second half.");
        assertTrue(marked >= 0, "onBossDeath no longer records the boss defeat, so a beaten arena will raise "
                + "another Warden on the next visit and the final chamber can be paid twice.");
        assertTrue(opened < marked, "recordBossDefeat is now written before openDescentGate is called. That is "
                + "the defect: an arena is beaten once, and spending the mark on an unsealing that then refuses "
                + "leaves the descent shut with nothing left in the mod able to open it.");
    }

    /** And the refusal has to be visible to the caller, or ordering alone buys nothing. */
    @Test
    void theCallerActsOnAFailedUnsealing() throws IOException {
        String body = method("public static void onBossDeath(");

        Matcher opened = OPENED.matcher(body);
        assertTrue(opened.find(), "openDescentGate's answer is no longer kept in a BoundingBox local. It reports "
                + "the dungeon it opened, or null when it could not find one, and a call whose result is thrown "
                + "away cannot stop the defeat mark from being written anyway.");

        int refused = body.indexOf(opened.group(1) + " == null");
        int marked = body.indexOf("recordBossDefeat(");
        assertTrue(refused >= 0, "the BoundingBox openDescentGate returned is never tested against null, so a "
                + "cathedral whose descent could not be resolved still reads as beaten.");
        assertTrue(refused < marked, "the null test on openDescentGate's answer now comes after "
                + "recordBossDefeat, which is the same defect one step along: the mark is already spent by the "
                + "time the refusal is noticed.");
    }

    /**
     * The other half, which must not move: the final chamber's mark comes first.
     */
    @Test
    void theFinalChamberStillMarksItselfBeatenBeforePayingOut() throws IOException {
        String body = method("public static void onBossDeath(");

        int marked = body.lastIndexOf("recordBossDefeat(");
        int paid = body.indexOf("payFinalReward(");
        assertTrue(paid >= 0, "onBossDeath no longer pays the final reward, which is what beating the dungeon "
                + "earns.");
        assertTrue(marked < paid, "payFinalReward is now attempted before the arena is marked beaten. Its retry "
                + "in arm() only looks at arenas that already read as beaten, so with the mark unwritten a "
                + "chest that had nowhere to go would never be placed by anything.");
    }

    /** Both of openDescentGate's refusals must still refuse, rather than clearing a seal somewhere else. */
    @Test
    void anUnresolvableDescentIsRefusedRatherThanGuessed() throws IOException {
        String body = method("private static BoundingBox openDescentGate(");

        int seal = body.indexOf("descentSeal(");
        assertTrue(seal >= 0, "openDescentGate no longer derives the volume from descentSeal. That method is "
                + "also what filled the volume at generation, and two copies of the arithmetic would let the "
                + "seal and the opening disagree about which blocks are the gate.");
        assertTrue(body.contains("layout.contains(arena.getBoundingBox())") && body.contains("first("),
                "openDescentGate has stopped checking that the replan holds the arena that asked for it, or "
                        + "stopped looking the descent up in it. Both are what keep a piece with no recorded "
                        + "anchor from clearing blocks at a dungeon it does not belong to.");

        int firstReturn = body.indexOf("return null;");
        int lastReturn = body.lastIndexOf("return null;");
        assertTrue(firstReturn >= 0 && firstReturn != lastReturn && lastReturn < seal,
                "openDescentGate no longer has two null returns ahead of the seal loop. A replan that does not "
                        + "contain this arena, and one with no descent in it, must both leave the world alone "
                        + "and tell the caller so.");
    }

    /**
     * One method's text, comments stripped, so a scan cannot pass on the prose that explains the rule.
     */
    private static String method(String signature) throws IOException {
        assertTrue(Files.isRegularFile(SOURCE), SOURCE + " is missing, so nothing above is checking anything.");
        String source = Files.readString(SOURCE)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");

        int from = source.indexOf(signature);
        assertTrue(from >= 0, "no method matching '" + signature + "' in " + SOURCE + ". It was renamed or "
                + "removed; point this test at whatever replaced it rather than deleting the check.");
        int to = source.indexOf("\n    private ", from + signature.length());
        return to < 0 ? source.substring(from) : source.substring(from, to);
    }
}
