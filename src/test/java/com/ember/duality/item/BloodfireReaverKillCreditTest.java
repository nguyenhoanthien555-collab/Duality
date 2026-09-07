package com.ember.duality.item;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bloodfire Reaver's kill momentum: who it pays, once, and what a kill is worth.
 *
 * <p>The bug this suite exists for is a disagreement between two gates that were supposed to be the same gate.
 * The ramp's retention check in {@code onPlayerTick} asks {@link BloodfireReaverEvents#held(Player)}, which
 * accepts either hand; the kill grant in {@code onDeath} used to read {@code getMainHandItem()} alone. So an
 * off-hand Reaver kept its Seething board alive between swings and could never add to it -- a state no tooltip
 * describes and no player could diagnose. Both now go through {@code held()}.
 *
 * <p>The main-hand gate had a stated purpose: stopping a player from carrying the Reaver as a battery for
 * whatever they were really swinging. It never achieved it, because the retention check was always either-hand,
 * so the battery kept its ramp regardless and the narrow gate only removed the kill bonus from it. That is why
 * widening it is a correction rather than a balance change, and it is written down in
 * {@link LegendaryRules.Bloodfire#grantsMomentum} so the next reader does not re-narrow it.
 *
 * <p>Driven through {@link LegendaryRules.Bloodfire} and {@link WeaponStacks}'s compound-level entry points.
 * {@code held()} itself needs a {@code Player}, which cannot be constructed headlessly, so the hand rule is
 * asserted against the handler's own source; everything the gate produces afterwards is exercised for real.
 */
@DisplayName("Bloodfire Reaver - kill momentum")
class BloodfireReaverKillCreditTest {

    private static final String EVENTS_SOURCE = "com/ember/duality/item/BloodfireReaverEvents.java";
    private static final String ITEM_SOURCE = "com/ember/duality/item/BloodfireReaverItem.java";

    private static final String KEY_SEETHING = "duality_bloodfire_seething";
    private static final String KEY_PHANTOM = "duality_bloodfire_phantom";
    private static final String KEY_CREDITED = "duality_bloodfire_credited";

    private static final int SEETHING_MAX = LegendaryRules.Bloodfire.SEETHING_MAX;
    private static final int SEETHING_DURATION = LegendaryRules.Bloodfire.SEETHING_DURATION;
    private static final int SEETHING_ON_KILL = LegendaryRules.Bloodfire.SEETHING_ON_KILL;
    private static final int PHANTOM_MAX = LegendaryRules.Bloodfire.PHANTOM_MAX;
    private static final int PHANTOM_ON_KILL = LegendaryRules.Bloodfire.PHANTOM_ON_KILL;
    private static final int PHANTOM_DURATION = LegendaryRules.Bloodfire.PHANTOM_DURATION;

    private final UUID wielder = UUID.fromString("2b2b2b2b-3c3c-4d4d-5e5e-6f6f6f6f6f6f");

    // ----------------------------------------------------------------------------------------------------
    // Which hand
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a kill with the Reaver in the main hand grants momentum")
    void mainHandKillGrantsMomentum() {
        assertTrue(LegendaryRules.Bloodfire.grantsMomentum(true, false, false),
                "A wielder holding the Reaver who killed something was paid nothing");
    }

    @Test
    @DisplayName("a kill with the Reaver in the off hand grants momentum too")
    void offHandKillGrantsMomentum() {
        // Same call, because the gate takes "held the Reaver" and not "held it in a particular hand" -- which
        // is the fix. The hand rule itself is one line of the handler, asserted below.
        assertTrue(LegendaryRules.Bloodfire.grantsMomentum(true, false, false),
                "An off-hand Reaver's kill was not paid");
    }

    @Test
    @DisplayName("the kill grant asks the same either-hand question the ramp's retention check asks")
    void killGateAndRetentionGateAgree() throws Exception {
        String source = javaSource(EVENTS_SOURCE);

        assertTrue(source.contains("boolean holdsReaver = !held(player).isEmpty();"),
                "The kill grant no longer asks held(). If it reads a specific hand again, the ramp and the "
                        + "grant disagree and an off-hand Reaver keeps a board it cannot add to");
        assertFalse(source.contains("player.getMainHandItem().getItem() instanceof BloodfireReaverItem"),
                "The main-hand-only kill gate is back");
        assertTrue(source.contains("if (held(player).isEmpty()) {"),
                "The retention check no longer asks held() either, so there is no longer one hand rule to "
                        + "agree on");

        // One search, main hand first, returning on the first match: two Reavers are one grant.
        assertTrue(source.contains("for (InteractionHand hand : InteractionHand.values())")
                        && source.contains("if (stack.getItem() instanceof BloodfireReaverItem) return stack;"),
                "held() stopped being a first-match search over the hands. A version that collected both "
                        + "hands, or was called once per hand, would pay a player holding two Reavers twice");
    }

    @Test
    @DisplayName("holding no Reaver at all pays nothing")
    void noReaverNoMomentum() {
        assertFalse(LegendaryRules.Bloodfire.grantsMomentum(false, false, false),
                "A kill with something other than the Reaver granted this weapon's momentum. The ramp is "
                        + "supposed to be spent on this blade, which is why landing hits with it is the price");
    }

    @Test
    @DisplayName("a wielder who killed themselves is not paid")
    void selfKillGrantsNothing() {
        assertFalse(LegendaryRules.Bloodfire.grantsMomentum(true, true, false),
                "A wielder who died to their own damage source banked their own death as momentum");
    }

    // ----------------------------------------------------------------------------------------------------
    // Once per corpse
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a credited victim cannot pay a second time")
    void creditedVictimPaysOnce() {
        assertFalse(LegendaryRules.Bloodfire.grantsMomentum(true, false, true),
                "A corpse already flagged as credited paid again. The flag is what makes one death worth one "
                        + "grant however many times the death hook fires");
    }

    @Test
    @DisplayName("the flag is written on the victim, and written before the grant")
    void flagIsWrittenOnTheVictimFirst() throws Exception {
        String source = javaSource(EVENTS_SOURCE);

        int read = source.indexOf("data.getBoolean(KEY_CREDITED)");
        int write = source.indexOf("data.putBoolean(KEY_CREDITED, true)");
        int grant = source.indexOf("int seething = WeaponStacks.stacks(player, BloodfireReaverItem.KEY_SEETHING");

        assertTrue(read > 0, "The credited flag is no longer read");
        assertTrue(write > 0, "The credited flag is no longer written, so one death can pay repeatedly");
        assertTrue(grant > 0, "The Seething grant is gone from onDeath");
        assertTrue(write < grant,
                "The flag is now written after the grant. A hook that fires twice inside one death would find "
                        + "it unset both times, which is the whole failure it exists to prevent");
        assertTrue(source.contains("CompoundTag data = victim.getPersistentData();"),
                "The flag moved off the victim. On the player it would rate-limit kills instead of "
                        + "de-duplicating one kill, and would let two wielders each bank the same corpse");
    }

    @Test
    @DisplayName("the flag on one corpse does not bar the next kill")
    void theFlagIsPerCorpse() {
        CompoundTag first = new CompoundTag();
        CompoundTag second = new CompoundTag();

        first.putBoolean(KEY_CREDITED, true);

        assertFalse(LegendaryRules.Bloodfire.grantsMomentum(true, false, first.getBoolean(KEY_CREDITED)),
                "The corpse that already paid paid again");
        assertTrue(LegendaryRules.Bloodfire.grantsMomentum(true, false, second.getBoolean(KEY_CREDITED)),
                "A fresh corpse was refused because a different one had already paid, which would make the "
                        + "flag a cooldown rather than a de-duplication");
    }

    // ----------------------------------------------------------------------------------------------------
    // What a kill is worth
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a kill is worth two Seething, capped at the board")
    void killIsWorthTwoSeething() {
        assertEquals(2, SEETHING_ON_KILL,
                "The Seething kill bonus moved. Two stacks is 40% of the board for one kill, which is what "
                        + "makes clearing a group feel like it feeds the next fight");

        assertEquals(2, LegendaryRules.Bloodfire.seethingAfterKill(0));
        assertEquals(4, LegendaryRules.Bloodfire.seethingAfterKill(2));
        assertEquals(SEETHING_MAX, LegendaryRules.Bloodfire.seethingAfterKill(4),
                "A kill from four should top the board off rather than reach six");
        assertEquals(SEETHING_MAX, LegendaryRules.Bloodfire.seethingAfterKill(SEETHING_MAX),
                "A kill at a full board banked a sixth stack");
        assertEquals(2, LegendaryRules.Bloodfire.seethingAfterKill(-3),
                "A nonsense board should be treated as empty rather than subtracted from");
    }

    @Test
    @DisplayName("the handler's stack-at-a-time grant lands exactly where the rule says")
    void handlerGrantMatchesTheRule() {
        // The handler adds SEETHING_ON_KILL times through WeaponStacks.add, which caps on every call. Walked
        // here for every starting board, against the closed form the rule states.
        for (int start = 0; start <= SEETHING_MAX; start++) {
            CompoundTag player = new CompoundTag();
            long now = 700L;

            for (int i = 0; i < start; i++) {
                WeaponStacks.addIn(player, KEY_SEETHING, wielder, now, SEETHING_MAX, SEETHING_DURATION);
            }
            int seething = WeaponStacks.stacksIn(player, KEY_SEETHING, wielder, now);
            for (int i = 0; i < SEETHING_ON_KILL; i++) {
                seething = WeaponStacks.addIn(player, KEY_SEETHING, wielder, now,
                        SEETHING_MAX, SEETHING_DURATION);
            }

            assertEquals(LegendaryRules.Bloodfire.seethingAfterKill(start), seething,
                    "A kill from a board of " + start + " left a different board than the rule states");
        }
    }

    @Test
    @DisplayName("a kill is worth one Phantom charge, and only once Seething is full")
    void killIsWorthOnePhantomOnlyAtFullSeething() {
        assertEquals(1, PHANTOM_ON_KILL, "The Phantom kill bonus moved");

        // Mid-ramp: two Seething and nothing else.
        assertEquals(0, LegendaryRules.Bloodfire.phantomAfterKill(0, 2),
                "A kill mid-ramp banked a Phantom charge. Phantom has never existed without full Seething and "
                        + "a kill is not the exception -- a second way into the proc is a second path the "
                        + "recursion audit would have to cover");
        assertEquals(1, LegendaryRules.Bloodfire.phantomAfterKill(1, 4),
                "A kill mid-ramp changed a board it should have left alone");

        // The kill that tops the board off is the first one that also banks a charge.
        assertEquals(1, LegendaryRules.Bloodfire.phantomAfterKill(0, SEETHING_MAX));
        assertEquals(3, LegendaryRules.Bloodfire.phantomAfterKill(2, SEETHING_MAX));
    }

    @Test
    @DisplayName("Phantom charges cap at three")
    void phantomCapsAtThree() {
        assertEquals(3, PHANTOM_MAX,
                "The Phantom ceiling moved. Three is what phantomReady tests against, so the two have to move "
                        + "together or the proc becomes unreachable or free");

        assertEquals(PHANTOM_MAX, LegendaryRules.Bloodfire.phantomAfterKill(PHANTOM_MAX, SEETHING_MAX),
                "A kill at a full Phantom board banked a fourth charge");
        assertEquals(PHANTOM_MAX, LegendaryRules.Bloodfire.phantomAfterKill(9, SEETHING_MAX),
                "A board somehow above the ceiling was not clamped back to it");
        assertEquals(0, LegendaryRules.Bloodfire.phantomAfterKill(-2, 1),
                "A negative board should read as empty");

        // And the store caps too, so the handler's loop cannot exceed it however many times it runs.
        CompoundTag player = new CompoundTag();
        int phantom = 0;
        for (int i = 0; i < PHANTOM_MAX + 4; i++) {
            phantom = WeaponStacks.addIn(player, KEY_PHANTOM, wielder, 0L, PHANTOM_MAX, PHANTOM_DURATION);
        }
        assertEquals(PHANTOM_MAX, phantom, "The Phantom store banked past its own ceiling");
    }

    // ----------------------------------------------------------------------------------------------------
    // The two gates the swing and the kill share
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("seethingFull is the board ceiling, exactly")
    void seethingFullIsExact() {
        for (int board = 0; board < SEETHING_MAX; board++) {
            assertFalse(LegendaryRules.Bloodfire.seethingFull(board),
                    "A board of " + board + " reported itself full");
        }
        assertTrue(LegendaryRules.Bloodfire.seethingFull(SEETHING_MAX));
        assertTrue(LegendaryRules.Bloodfire.seethingFull(SEETHING_MAX + 1),
                "A board above the ceiling should still read as full rather than wrapping");

        assertEquals(0.5f, LegendaryRules.Bloodfire.attackSpeedBonus(SEETHING_MAX), 1.0e-4f,
                "A full board is +50% attack speed, which is the figure the tooltip is generated from");
        assertEquals(0.2f, LegendaryRules.Bloodfire.attackSpeedBonus(2), 1.0e-4f);
        assertEquals(0.5f, LegendaryRules.Bloodfire.attackSpeedBonus(SEETHING_MAX + 3), 1.0e-4f,
                "The speed bonus is not clamped at the ceiling");
        assertEquals(0f, LegendaryRules.Bloodfire.attackSpeedBonus(-1), 1.0e-4f);
    }

    @Test
    @DisplayName("phantomReady is a full charge board, exactly")
    void phantomReadyIsExact() {
        for (int charges = 0; charges < PHANTOM_MAX; charges++) {
            assertFalse(LegendaryRules.Bloodfire.phantomReady(charges),
                    "A board of " + charges + " charges reported itself ready");
        }
        assertTrue(LegendaryRules.Bloodfire.phantomReady(PHANTOM_MAX));
    }

    @Test
    @DisplayName("a full board actually schedules a Phantom Hit, and clears the charges before it does")
    void fullBoardSchedulesThePhantomStrike() throws Exception {
        String source = javaSource(ITEM_SOURCE);

        int gate = source.indexOf("if (phantomReady(phantom)) {");
        int clear = source.indexOf("WeaponStacks.clear(player, KEY_PHANTOM, player.getUUID());");
        int schedule = source.indexOf("BloodfireReaverEvents.schedule(player, target, now);");

        assertTrue(gate > 0, "The Phantom gate is gone from hurtEnemy");
        assertTrue(clear > 0, "The Phantom charges are no longer spent when the proc fires");
        assertTrue(schedule > 0, "A full board no longer schedules anything, so the proc cannot fire at all");
        assertTrue(clear < schedule,
                "The charges are now spent after the schedule. Consumed first is what makes the condition that "
                        + "fired the proc already false, so a re-entrant damage path terminates on its first "
                        + "step rather than on a depth counter");

        assertTrue(source.contains("if (seethingFull(seething)) {"),
                "The Phantom path is no longer behind a full Seething board, which is the single gate both a "
                        + "swing and a kill pass through");
    }

    @Test
    @DisplayName("the kill path schedules nothing itself")
    void killPathDoesNotSchedule() throws Exception {
        String source = javaSource(EVENTS_SOURCE);
        int death = source.indexOf("public static void onDeath(LivingDeathEvent event)");
        int vfx = source.indexOf("private static void spawnKillVfx(");

        assertTrue(death > 0 && vfx > death, "onDeath is gone or has moved below its own vfx helper");
        String body = source.substring(death, vfx);

        assertFalse(body.contains("schedule("),
                "onDeath now schedules a Phantom Hit. A Phantom Hit can kill, so a death that scheduled one "
                        + "would be a loop -- a death adding a charge is safe precisely because only a swing "
                        + "can spend one");
        assertFalse(body.contains("deliver("),
                "onDeath now delivers a Phantom Hit directly");
    }

    private static String javaSource(String relativePath) throws Exception {
        Path file = Path.of("src", "main", "java").resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "Missing source file: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
