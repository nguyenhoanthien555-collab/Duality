package com.ember.duality.item;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Eclipse Blade's detonation contract: five marks, one right-click, exactly one burst.
 *
 * <p>The reported failure was "right-clicking with five marks does not reliably detonate", and the cause
 * was not the burst maths — it was the interaction result. {@code interactLivingEntity} used to answer
 * {@code sidedSuccess(isClientSide())} for every right-click it did not handle, which is {@code SUCCESS}
 * on the client and {@code CONSUME} on the server. Both of those tell vanilla the item consumed the
 * click, so the client never fell through to {@code useItem}, no use packet was ever sent, and the
 * eight-block look search that decides most detonations never ran at all. Pointing at anything within
 * entity-pick range that the blade declined — a villager, a tamed wolf, an armour stand, or a hostile
 * carrying four marks while the marked one stood behind it — silently ate the input.
 *
 * <p>So the regression this file guards is a contract about what the blade returns and where it returns
 * it, not a number. Each test below pins one way the bug could come back, or one way a second burst
 * could be introduced.
 *
 * <p>Read as source text, for the same reason {@code ArmorTierSource} reads the tier table that way:
 * {@code Class.forName("com.ember.duality.item.EclipseBladeItem")} throws
 * {@code ExceptionInInitializerError} in a unit-test JVM, so there is no instance to right-click and no
 * private method to invoke. {@link LegendaryStage} and {@link EclipseBladeTargeting} both load, and the
 * loadable half of the blade is already covered: {@link EclipseBladeTargetingTest} asserts the geometry
 * that answers "target acquisition works", including the decoy case and the off-centre cone.
 *
 * <p>CODE-PROVEN, not asserted here: that a real right-click on a real server produces one burst. That
 * needs a running game. What is asserted is that there is exactly one place in the file able to fire a
 * burst, that reaching it requires five marks and a tick claim, and that every other path returns a
 * result which lets the click continue to the next handler.
 */
class EclipseBladeBurstAuthorityTest {

    private static final Path BLADE = Path.of("src", "main", "java", "com", "ember", "duality",
            "item", "EclipseBladeItem.java");

    /** The design figure the spec names. Five marks, and the burst is the only thing that spends them. */
    private static final int EXPECTED_MAX_MARKS = 5;

    // ===== the single burst path =====

    @Test
    @DisplayName("Exactly one method can fire a burst, and both right-click paths go through it")
    void exactlyOneCodePathFiresABurst() throws IOException {
        String code = code();

        assertEquals(1, count(code, "triggerEclipse(player"),
                "triggerEclipse is the burst. It must be called from exactly one place, or 'exactly "
                        + "once per click' stops being something any single guard can enforce.");

        String detonate = body(code, "private boolean detonate(ServerPlayer player");
        assertTrue(detonate.contains("triggerEclipse(player, target, marks[1], stack)"),
                "The one call to triggerEclipse is no longer inside detonate. Wherever it moved, that "
                        + "is now the method the mark check, the tick claim and the cooldown have to wrap.");

        // Two dispatch paths reach the blade on one right-click and which one arrives depends only on
        // distance, so both have to end at the same code or the blade behaves differently up close.
        String use = body(code, "public InteractionResultHolder<ItemStack> use(");
        String interact = body(code, "public InteractionResult interactLivingEntity(");
        assertTrue(use.contains("detonate(sp, target, stack)"),
                "use() no longer detonates. Past roughly three blocks there is no entity hit, so this "
                        + "is the path most detonations take.");
        assertTrue(interact.contains("detonate(sp, target, stack)"),
                "interactLivingEntity() no longer detonates. Inside entity-pick range this is the only "
                        + "path that runs.");

        assertEquals(2, count(code, "detonate(sp, target, stack)"),
                "detonate is called from somewhere other than the two right-click entry points. A "
                        + "third caller is a third thing to keep in step with the exactly-once guarantee.");
    }

    @Test
    @DisplayName("The tick is claimed before the burst fires and the cooldown is set after it")
    void theTickIsClaimedBeforeTheBurstAndTheCooldownIsSetAfterIt() throws IOException {
        String code = code();
        String detonate = body(code, "private boolean detonate(ServerPlayer player");

        assertOrder(detonate,
                "readMarks(target)",
                "marks[0] < MAX_MARKS",
                "claimDetonation(player)",
                "clearMarks(target)",
                "triggerEclipse(player",
                "addCooldown(this");

        // A single right-click legitimately produces two server packets in the same tick — an interact
        // packet from the entity hit and a use packet from the fall-through — so both paths can arrive
        // for one player action. Two independent guards stop the second from bursting.
        assertTrue(detonate.contains("if (!claimDetonation(player)) return false;"),
                "The same-tick claim is gone from detonate. The cooldown alone would carry the "
                        + "exactly-once guarantee, and the cooldown is a balance number: a stage tuned to "
                        + "zero would owe the player one burst per click and deliver two.");

        assertEquals(1, count(code, "addCooldown(this"),
                "The cooldown is set in more than one place. It belongs inside detonate, after the "
                        + "burst, so neither entry point can set it twice or forget it.");
        assertTrue(body(code, "public InteractionResultHolder<ItemStack> use(").contains("detonate(")
                        && !body(code, "public InteractionResultHolder<ItemStack> use(")
                        .contains("addCooldown("),
                "use() sets the cooldown itself. That is detonate's job — a caller that sets it has "
                        + "to know whether a burst actually happened, and this one is told by a boolean.");
    }

    // ===== five marks, and five is what it costs =====

    @Test
    @DisplayName("Five marks are required, five is the ceiling, and the burst drops all five at once")
    void fiveMarksAreRequiredAndAllFiveAreDropped() throws IOException {
        String code = code();
        assertEquals(EXPECTED_MAX_MARKS, intConstant(code, "MAX_MARKS"),
                "The blade's mark cap is the headline number in its tooltip and in the not-ready hint, "
                        + "both of which read MAX_MARKS. Changing it is a balance decision, not a typo.");

        String detonate = body(code, "private boolean detonate(ServerPlayer player");
        assertTrue(detonate.contains("if (marks[0] < MAX_MARKS) return false;"),
                "The mark gate changed shape. It has to be a strict 'fewer than the cap refuses', "
                        + "written against MAX_MARKS rather than a literal, so the gate and the advertised "
                        + "figure cannot drift apart.");

        // Spending marks is a full drop, not a subtraction. clearMarks removes the count, the holy count
        // and the expiry stamp together, so a detonation cannot leave a partial set or a stale clock.
        String clear = body(code, "public static void clearMarks(");
        assertEquals(3, count(clear, "data.remove("),
                "clearMarks no longer drops all three mark tags. A leftover expiry stamp is a target "
                        + "that reads as marked to readMarks and as empty to the HUD.");
        assertFalse(detonate.contains("writeMarks("),
                "detonate writes marks back. Consuming exactly five means dropping the set, not "
                        + "rewriting it with a smaller number — a rewrite is a second state to reason about.");

        // The floor is five; so is the ceiling. hurtEnemy refuses to add a sixth, which is what makes
        // "exactly five consumed" true rather than "at least five".
        String hurt = body(code, "public boolean hurtEnemy(");
        assertTrue(hurt.contains("if (marks[0] >= MAX_MARKS) {"),
                "hurtEnemy no longer caps marks at MAX_MARKS. Without the cap a target could carry "
                        + "six, and the burst would silently throw the extra away.");
        assertTrue(hurt.contains("int total = marks[0] + 1;"),
                "A hit adds something other than one mark. Five hits to a detonation is the blade's "
                        + "whole rhythm.");
        assertTrue(hurt.contains("writeMarks(target, marks[0], marks[1], markDuration(stage))"),
                "The capped branch stopped winding the expiry clock. That was a real bug once: a "
                        + "target sitting at five marks could not have its timer refreshed by any amount of "
                        + "further fighting, so a set the wielder was holding lapsed mid-fight.");
    }

    // ===== server authority =====

    @Test
    @DisplayName("Neither entry point can burst on the client, and the type system is what stops it")
    void neitherEntryPointCanBurstOnTheClient() throws IOException {
        String code = code();

        // Marks live in the target's server-side persistent data. A client-side call would read zero no
        // matter what was really there, so the client is never given the decision.
        assertTrue(code.contains("private static int[] readMarks(LivingEntity target) {")
                        && body(code, "private static int[] readMarks(").contains("getPersistentData()"),
                "The mark store moved off entity persistent data. Wherever it went has to stay "
                        + "server-side, or the client can disagree with the server about whether a burst is "
                        + "owed.");

        String interact = body(code, "public InteractionResult interactLivingEntity(");
        assertTrue(interact.trim().startsWith("if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;"),
                "interactLivingEntity no longer rejects the client first. Any work before that check "
                        + "runs twice per click, once per side.");

        String use = body(code, "public InteractionResultHolder<ItemStack> use(");
        assertOrder(use,
                "if (level.isClientSide)",
                "if (!(player instanceof ServerPlayer sp))",
                "findMarkedTarget(sp)",
                "detonate(sp, target, stack)");

        // Every method that can reach a burst takes ServerPlayer, so a client-side caller does not
        // compile. That is a stronger guarantee than a runtime side check, and it is worth pinning.
        for (String signature : new String[]{
                "private boolean detonate(ServerPlayer player",
                "private static boolean claimDetonation(ServerPlayer player",
                "private static boolean detonatedThisTick(ServerPlayer player",
                "private void triggerEclipse(ServerPlayer player"}) {
            assertTrue(code.contains(signature),
                    "Signature changed: " + signature + ". These four take ServerPlayer rather than "
                            + "Player so that the compiler, not a runtime check, is what keeps the burst "
                            + "on the server.");
        }

        // The client is told, never asked: the clear is a packet out to everyone tracking the target.
        assertTrue(body(code, "private static void broadcastMarks(LivingEntity target, List<Boolean> marks)")
                        .contains("PacketDistributor.TRACKING_ENTITY"),
                "The mark sync stopped going to entity trackers. In multiplayer a second player "
                        + "watching the fight has to see the same marks the wielder does.");
        assertTrue(body(code, "private boolean detonate(ServerPlayer player").contains("broadcastMarksClear(target)"),
                "The burst no longer tells clients the marks are gone, so every watching HUD would go "
                        + "on showing five marks on a target that has none.");
    }

    @Test
    @DisplayName("The reported bug: nothing the blade declines is allowed to swallow the right-click")
    void nothingTheBladeDeclinesSwallowsTheRightClick() throws IOException {
        String code = code();
        String interact = body(code, "public InteractionResult interactLivingEntity(");

        assertFalse(interact.contains("sidedSuccess"),
                "interactLivingEntity returns sidedSuccess again. That is exactly the bug: CONSUME on "
                        + "the server and SUCCESS on the client, both of which stop the fall-through to "
                        + "useItem, so the eight-block look search never runs and the blade does nothing.");
        assertFalse(code.contains("InteractionResult.CONSUME"),
                "CONSUME is back in the blade. A declined right-click has to PASS so the next handler "
                        + "and then useItem get their turn.");

        // Four exits, and only the one that actually burst reports success.
        assertEquals(3, count(interact, "return InteractionResult.PASS;"),
                "The number of PASS exits in interactLivingEntity changed. Not a ServerPlayer, on "
                        + "cooldown, and not hostile each have to decline the click rather than eat it.");
        assertTrue(interact.contains("return detonate(sp, target, stack) ? InteractionResult.SUCCESS : InteractionResult.PASS;"),
                "The final exit no longer reports the interaction honestly. An under-marked hostile "
                        + "must PASS, or it shields the marked target standing behind it — a real symptom of "
                        + "the original bug.");

        // use() has one sidedSuccess and it is the client short-circuit, which is the correct use of it:
        // swing the arm, send the packet, decide nothing.
        String use = body(code, "public InteractionResultHolder<ItemStack> use(");
        assertEquals(1, count(use, "sidedSuccess"),
                "use() should use sidedSuccess exactly once, for the client short-circuit.");
        assertTrue(use.contains("if (level.isClientSide) {\n            return InteractionResultHolder.sidedSuccess(stack, true);"),
                "The client short-circuit changed shape. It has to succeed so the use packet is sent, "
                        + "and it must not consult marks, because on the client they read as zero.");
        assertTrue(use.trim().endsWith("return InteractionResultHolder.pass(stack);"),
                "use() no longer ends by passing. A right-click at open air that PASSes lets the "
                        + "player go on using whatever else the click was for.");
    }

    // ===== the once-per-tick guard =====

    @Test
    @DisplayName("The same-tick guard releases on the next tick and survives a game time of zero")
    void theSameTickGuardReleasesOnTheNextTickAndSurvivesGameTimeZero() throws IOException {
        String code = code();
        String guard = body(code, "private static boolean detonatedThisTick(ServerPlayer player");

        assertTrue(guard.contains("data.contains(KEY_LAST_DETONATE)"),
                "The guard no longer checks for the tag's presence before reading it. getLong returns "
                        + "0 for a missing tag, so a bare comparison would read 'already detonated' for "
                        + "every player on the very first tick of a new world — the one tick where game "
                        + "time genuinely is 0.");
        assertTrue(guard.contains("data.getLong(KEY_LAST_DETONATE) == player.level().getGameTime()"),
                "The guard stopped comparing against the current game time. Keyed on anything that "
                        + "does not advance — a boolean, a flag, a count — it would block the second click "
                        + "as well as the second packet, and the blade would fire once per world.");

        String claim = body(code, "private static boolean claimDetonation(ServerPlayer player");
        assertOrder(claim, "detonatedThisTick(player)", "return false", "putLong(KEY_LAST_DETONATE", "return true");

        // Its own key. Sharing the hint throttle's tag would make a suppressed hint suppress a burst.
        assertEquals(1, count(code, "String KEY_LAST_DETONATE ="),
                "KEY_LAST_DETONATE must be declared once, and not shared with KEY_FAIL_HINT or the "
                        + "mark tags — those are written on different schedules for different reasons.");
        for (String other : new String[]{"KEY_FAIL_HINT", "KEY_MARKS", "KEY_MARKS_HOLY", "KEY_MARKS_EXPIRE"}) {
            assertFalse(stringConstant(code, "KEY_LAST_DETONATE").equals(stringConstant(code, other)),
                    "KEY_LAST_DETONATE collides with " + other + " on the same NBT tag.");
        }
    }

    @Test
    @DisplayName("Both paths check the cooldown, and no stage cools down instantly")
    void bothPathsCheckTheCooldownAndNoStageCoolsDownInstantly() throws IOException {
        String code = code();

        assertTrue(body(code, "public InteractionResultHolder<ItemStack> use(").contains("isOnCooldown(this)"),
                "use() stopped checking the cooldown, so a held right-click would burst every tick a "
                        + "target reached five marks.");
        assertTrue(body(code, "public InteractionResult interactLivingEntity(").contains("isOnCooldown(this)"),
                "interactLivingEntity stopped checking the cooldown. Detonate would still refuse the "
                        + "second packet of the same click, but nothing would refuse the next click.");

        int base = intConstant(code, "COOLDOWN_TICKS");
        int absolute = intConstant(code, "COOLDOWN_TICKS_ABSOLUTE");
        assertTrue(base > 0, "The base detonation cooldown is " + base + ". At zero the same-tick claim "
                + "is the only thing left standing between one click and one burst.");
        assertTrue(absolute > 0, "Eclipse Absolute's cooldown is " + absolute + ", which is no cooldown.");
        assertTrue(absolute < base, "Eclipse Absolute is meant to cycle faster than the base blade, but "
                + absolute + " is not shorter than " + base + ".");

        // The faster figure is gated on the real stage constant, not on a literal 3 that would go on
        // meaning stage 3 if the ladder ever grew a rung.
        String picker = body(code, "private int cooldownTicks(ItemStack stack)");
        assertTrue(picker.contains("LegendaryStage.STAGE_ABSOLUTE"),
                "cooldownTicks compares against something other than LegendaryStage.STAGE_ABSOLUTE.");
        assertEquals(3, LegendaryStage.STAGE_ABSOLUTE,
                "LegendaryStage.STAGE_ABSOLUTE moved. cooldownTicks reads it by name so this test can "
                        + "check the real value rather than a copy of it.");
    }

    @Test
    @DisplayName("The not-ready hint is a consolation, never a substitute for the burst")
    void theNotReadyHintIsAConsolationNeverASubstituteForTheBurst() throws IOException {
        String code = code();
        String use = body(code, "public InteractionResultHolder<ItemStack> use(");

        assertOrder(use, "detonate(sp, target, stack)", "hintNotReady(sp)");
        assertEquals(1, count(code, "hintNotReady(sp)"),
                "The hint is shown from more than one place. It exists to explain a right-click that "
                        + "did nothing, and it can only know that after the detonation attempt.");

        // findMarkedTarget filters to marked candidates and findAimedHostile does not. Using the wrong
        // one for the detonation is how an unmarked mob in the way came to answer for the marked one
        // behind it; using the wrong one for the hint would explain a click that was about to succeed.
        assertTrue(use.contains("LivingEntity target = findMarkedTarget(sp);"),
                "use() no longer picks its target with findMarkedTarget. The unfiltered search would "
                        + "hand back whichever hostile is nearest, marked or not.");
        assertTrue(use.contains("if (!detonatedThisTick(sp) && findAimedHostile(sp) != null)"),
                "The hint no longer checks detonatedThisTick. When interactLivingEntity already burst "
                        + "this tick the marks are gone, so the look search finds nothing ready and the "
                        + "wielder gets told they were not ready immediately after a successful burst.");

        String marked = body(code, "private LivingEntity findMarkedTarget(ServerPlayer player)");
        assertTrue(marked.contains("readMarks"),
                "findMarkedTarget stopped filtering on marks, which is the whole difference between it "
                        + "and findAimedHostile.");
        assertFalse(body(code, "private LivingEntity findAimedHostile(ServerPlayer player)").contains("readMarks"),
                "findAimedHostile now filters on marks too, which makes it the same search twice and "
                        + "leaves nothing to explain an unready target with.");
    }

    // ===== source reading =====

    /**
     * The blade's source with every comment and every string-literal body blanked to spaces.
     *
     * <p>Same length as the file, so offsets and brace matching stay honest. Blanking rather than
     * deleting matters twice over: this file's javadoc discusses {@code CONSUME}, {@code sidedSuccess}
     * and {@code triggerEclipse} by name while explaining the bug they caused, so counting occurrences
     * in the raw text would count the explanation as code; and an NBT key string containing a brace
     * would break the body extraction.
     */
    private static String code() throws IOException {
        String source = Files.readString(BLADE).replace("\r\n", "\n");
        char[] out = source.toCharArray();
        int i = 0;
        while (i < out.length) {
            char c = out[i];
            if (c == '/' && i + 1 < out.length && out[i + 1] == '/') {
                while (i < out.length && out[i] != '\n') out[i++] = ' ';
            } else if (c == '/' && i + 1 < out.length && out[i + 1] == '*') {
                int end = source.indexOf("*/", i + 2);
                int stop = end < 0 ? out.length : end + 2;
                while (i < stop) {
                    if (out[i] != '\n') out[i] = ' ';
                    i++;
                }
            } else if (c == '"' || c == '\'') {
                int j = i + 1;
                while (j < out.length && source.charAt(j) != c) {
                    j += source.charAt(j) == '\\' ? 2 : 1;
                }
                for (int k = i + 1; k < Math.min(j, out.length); k++) out[k] = ' ';
                i = Math.min(j + 1, out.length);
            } else {
                i++;
            }
        }
        return new String(out);
    }

    /** The body of the method whose declaration starts with {@code signature}, braces included. */
    private static String body(String code, String signature) {
        int start = code.indexOf(signature);
        assertTrue(start >= 0, "EclipseBladeItem no longer declares " + signature
                + ". This test reads the blade by method, so point it at the new shape rather than "
                + "deleting the check.");
        int open = code.indexOf('{', start);
        assertTrue(open > 0, "No body after " + signature);
        int depth = 0;
        for (int i = open; i < code.length(); i++) {
            if (code.charAt(i) == '{') depth++;
            if (code.charAt(i) == '}' && --depth == 0) {
                return code.substring(open + 1, i);
            }
        }
        throw new IllegalStateException("Unbalanced body for " + signature);
    }

    private static int count(String haystack, String needle) {
        int n = 0;
        for (int i = haystack.indexOf(needle); i >= 0; i = haystack.indexOf(needle, i + needle.length())) {
            n++;
        }
        return n;
    }

    /** Each fragment must appear, and after the one before it. */
    private static void assertOrder(String body, String... fragments) {
        int previous = -1;
        for (String fragment : fragments) {
            int at = body.indexOf(fragment, previous + 1);
            assertTrue(at > previous, "Expected '" + fragment + "' after '"
                    + (previous < 0 ? "the start of the method" : "the fragment before it")
                    + "'. The order of these steps is the guarantee: check the marks, claim the tick, "
                    + "drop the marks, burst, then cool down. Any other order lets a second packet in.");
            previous = at;
        }
    }

    private static int intConstant(String code, String name) {
        Matcher m = Pattern.compile("static final (?:int|float|double) " + name + "\\s*=\\s*(-?[0-9.]+)")
                .matcher(code);
        assertTrue(m.find(), "EclipseBladeItem no longer declares a numeric " + name);
        return (int) Double.parseDouble(m.group(1));
    }

    /**
     * The NBT tag a key constant holds — read from the raw file, since {@link #code()} blanks literals.
     */
    private static String stringConstant(String code, String name) throws IOException {
        Matcher m = Pattern.compile("String " + name + "\\s*=\\s*\"([^\"]+)\"")
                .matcher(Files.readString(BLADE));
        assertTrue(m.find(), "EclipseBladeItem no longer declares a String " + name);
        return m.group(1);
    }
}
