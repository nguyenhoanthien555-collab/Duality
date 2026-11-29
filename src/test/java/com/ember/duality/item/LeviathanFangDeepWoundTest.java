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
 * Deep Wound: six hits inside the window, then one true-damage strike that scales with the target.
 *
 * <p>The audit that produced this suite found the mechanic correct and its own documentation describing a
 * different weapon -- comments about "eight hits", "the eighth hit" and "the seventh hit's tell" left over from
 * the count before the one that shipped. Comments cannot be tested, but the thing they were describing wrongly
 * can, so the count, the payout curve, the ceiling, the lockout and the window are all pinned here. If the
 * mechanic is ever retuned, this suite is what makes the documentation impossible to leave behind again.
 *
 * <p>Driven through {@link LegendaryRules.Leviathan} and {@link WeaponStacks}'s compound-level entry points,
 * which are the code the item actually runs: {@code LeviathanFangItem.hurtEnemy} is three delegations to
 * {@link LegendaryRules.Leviathan#procs}, {@link LegendaryRules.Leviathan#readyTell} and
 * {@link LegendaryRules.Leviathan#deepWound}, and the counter underneath them is
 * {@link WeaponStacks#addIn}. The item class itself cannot be loaded in a headless run -- touching it drags
 * {@code Registries} in and throws {@code Not bootstrapped} -- but nothing in the branch logic lives there.
 */
@DisplayName("Leviathan Fang - Deep Wound")
class LeviathanFangDeepWoundTest {

    private static final String KEY_HITS = "duality_leviathan_hits";
    private static final String KEY_COOLDOWN = "duality_leviathan_cooldown";

    private static final int HITS = LegendaryRules.Leviathan.HITS_TO_PROC;
    private static final int WINDOW = LegendaryRules.Leviathan.WINDOW_TICKS;
    private static final int COOLDOWN = LegendaryRules.Leviathan.COOLDOWN_TICKS;

    private final UUID wielder = UUID.fromString("11111111-2222-3333-4444-555555555555");

    // ----------------------------------------------------------------------------------------------------
    // The count
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("six hits are required, not eight")
    void sixHitsRequired() {
        assertEquals(6, HITS,
                "Deep Wound's count changed. Every comment in LeviathanFangItem that names the number, and "
                        + "the tooltip line that states it, has to move with it");
    }

    @Test
    @DisplayName("five hits do not proc")
    void fiveHitsDoNotProc() {
        CompoundTag target = new CompoundTag();
        CompoundTag player = new CompoundTag();

        for (int hit = 1; hit <= HITS - 1; hit++) {
            int hits = WeaponStacks.addIn(target, KEY_HITS, wielder, hit, HITS, WINDOW);
            assertFalse(LegendaryRules.Leviathan.procs(hits,
                            WeaponStacks.readyIn(player, KEY_COOLDOWN, hit, COOLDOWN)),
                    "Hit " + hit + " of " + HITS + " procced Deep Wound early");
        }
    }

    @Test
    @DisplayName("the sixth hit is the one that procs")
    void sixthHitProcs() {
        CompoundTag target = new CompoundTag();
        CompoundTag player = new CompoundTag();

        int hits = 0;
        for (int hit = 1; hit <= HITS; hit++) {
            hits = WeaponStacks.addIn(target, KEY_HITS, wielder, hit, HITS, WINDOW);
        }
        assertEquals(HITS, hits, "Six hits inside the window did not leave a full count");
        assertTrue(LegendaryRules.Leviathan.procs(hits,
                        WeaponStacks.readyIn(player, KEY_COOLDOWN, HITS, COOLDOWN)),
                "The sixth hit did not proc Deep Wound");
    }

    @Test
    @DisplayName("the tell fires on the fifth hit, once, and not on the proc")
    void tellFiresOnTheFifthHit() {
        for (int hits = 0; hits <= HITS; hits++) {
            assertEquals(hits == HITS - 1, LegendaryRules.Leviathan.readyTell(hits),
                    "The ready tell fired on the wrong count at " + hits + " hits");
        }
        assertFalse(LegendaryRules.Leviathan.readyTell(HITS),
                "The tell fired on the same swing as the payoff, so the player is told twice about one hit");
    }

    // ----------------------------------------------------------------------------------------------------
    // The payout
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("payout is 18 flat plus 6% of the target's maximum health")
    void payoutIsBasePlusMaxHealthShare() {
        assertEquals(18f, LegendaryRules.Leviathan.TRUE_DAMAGE_BASE, 1.0e-6f);
        assertEquals(0.06f, LegendaryRules.Leviathan.MAX_HEALTH_FRACTION, 1.0e-6f);

        assertEquals(19.2f, LegendaryRules.Leviathan.deepWound(20f), 1.0e-4f,
                "A 20-health mob should take 18 + 1.2");
        assertEquals(24f, LegendaryRules.Leviathan.deepWound(100f), 1.0e-4f,
                "A 100-health target should take 18 + 6");
        assertEquals(30f, LegendaryRules.Leviathan.deepWound(200f), 1.0e-4f,
                "A 200-health target should take 18 + 12");
    }

    @Test
    @DisplayName("a low-maximum-health target gets the calculated value, not the floor and not the cap")
    void lowMaxHealthTargetsGetTheCalculatedValue() {
        float payout = LegendaryRules.Leviathan.deepWound(10f);

        assertEquals(18.6f, payout, 1.0e-4f, "18 + 0.6 is the honest figure against a 10-health mob");
        assertTrue(payout > LegendaryRules.Leviathan.TRUE_DAMAGE_BASE,
                "The health share was dropped on a small target, which is the flat-18 weapon this replaced");
        assertTrue(payout < LegendaryRules.Leviathan.TRUE_DAMAGE_CAP,
                "A 10-health mob reached the ceiling, so the ceiling is not a ceiling");
    }

    @Test
    @DisplayName("payout is capped at 60")
    void payoutIsCapped() {
        assertEquals(60f, LegendaryRules.Leviathan.TRUE_DAMAGE_CAP, 1.0e-6f);

        // 700 is exactly where 18 + 6% arrives at 60, so it is the last uncapped value and the first capped
        // one is anything above it. Both sides of that edge, then something far past it.
        assertEquals(60f, LegendaryRules.Leviathan.deepWound(700f), 1.0e-4f,
                "18 + 42 is 60, which is the cap reached rather than exceeded");
        assertEquals(59.4f, LegendaryRules.Leviathan.deepWound(690f), 1.0e-4f,
                "Just under the cap should still be the calculated value");
    }

    @Test
    @DisplayName("a high-maximum-health target is held at the cap")
    void highMaxHealthTargetsAreCapped() {
        // The Warden's 500 is inside the curve; the mod's own bosses and anything scaled by a difficulty
        // multiplier are what run past it.
        assertEquals(48f, LegendaryRules.Leviathan.deepWound(500f), 1.0e-4f,
                "A 500-health target is still on the curve at 18 + 30");
        assertEquals(60f, LegendaryRules.Leviathan.deepWound(1_000f), 1.0e-4f);
        assertEquals(60f, LegendaryRules.Leviathan.deepWound(10_000f), 1.0e-4f);
        assertEquals(60f, LegendaryRules.Leviathan.deepWound(Float.MAX_VALUE), 1.0e-4f,
                "Nothing may exceed the ceiling, however large the health bar behind it");
    }

    @Test
    @DisplayName("a nonsense maximum health cannot produce a negative or runaway payout")
    void nonsenseMaxHealthIsFloored() {
        assertEquals(18f, LegendaryRules.Leviathan.deepWound(0f), 1.0e-4f);
        assertEquals(18f, LegendaryRules.Leviathan.deepWound(-500f), 1.0e-4f,
                "A negative maximum health should clamp to the flat floor rather than subtract from it");
    }

    // ----------------------------------------------------------------------------------------------------
    // Lockout and window
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the lockout stops a second proc, and the count survives it")
    void cooldownPreventsASecondProc() {
        CompoundTag target = new CompoundTag();
        CompoundTag player = new CompoundTag();

        long now = 1_000L;
        int hits = 0;
        for (int hit = 0; hit < HITS; hit++) {
            hits = WeaponStacks.addIn(target, KEY_HITS, wielder, now + hit, HITS, WINDOW);
        }
        assertTrue(LegendaryRules.Leviathan.procs(hits,
                WeaponStacks.readyIn(player, KEY_COOLDOWN, now, COOLDOWN)));

        // The proc: the count is spent and the lockout stamped, exactly as the item does it.
        WeaponStacks.clearIn(target, KEY_HITS, wielder);
        WeaponStacks.stampIn(player, KEY_COOLDOWN, now);

        // Rebuild a full count immediately. Six more hits are earned, and none of them pays.
        long during = now + 1;
        int refilled = 0;
        for (int hit = 0; hit < HITS; hit++) {
            refilled = WeaponStacks.addIn(target, KEY_HITS, wielder, during + hit, HITS, WINDOW);
            assertFalse(LegendaryRules.Leviathan.procs(refilled,
                            WeaponStacks.readyIn(player, KEY_COOLDOWN, during + hit, COOLDOWN)),
                    "Deep Wound procced again " + (during + hit - now) + " ticks into a " + COOLDOWN
                            + "-tick lockout");
        }

        assertEquals(HITS, refilled,
                "The count did not survive the lockout. A wielder who kept hitting through it has to spend "
                        + "the progress they earned the moment the proc returns");
        assertEquals(HITS, WeaponStacks.stacksIn(target, KEY_HITS, wielder, during + HITS),
                "The count is capped rather than banked, so a second payout cannot be held in reserve");

        // One tick before the lockout ends, still nothing. On the tick it ends, the banked count pays.
        assertFalse(LegendaryRules.Leviathan.procs(refilled,
                        WeaponStacks.readyIn(player, KEY_COOLDOWN, now + COOLDOWN - 1, COOLDOWN)),
                "The lockout ended a tick early");
        assertTrue(LegendaryRules.Leviathan.procs(refilled,
                        WeaponStacks.readyIn(player, KEY_COOLDOWN, now + COOLDOWN, COOLDOWN)),
                "The banked count did not pay out the moment the lockout expired");
    }

    @Test
    @DisplayName("the window lapses, and a lapsed count starts again from one")
    void windowExpires() {
        CompoundTag target = new CompoundTag();
        CompoundTag player = new CompoundTag();

        long start = 500L;
        for (int hit = 0; hit < HITS - 1; hit++) {
            WeaponStacks.addIn(target, KEY_HITS, wielder, start, HITS, WINDOW);
        }
        assertEquals(HITS - 1, WeaponStacks.stacksIn(target, KEY_HITS, wielder, start),
                "Five hits in the same tick should leave five");

        // The window is refreshed by every hit, so it runs from the last one. A tick before it lapses the
        // progress is still there; on the tick it lapses it is gone.
        assertEquals(HITS - 1, WeaponStacks.stacksIn(target, KEY_HITS, wielder, start + WINDOW - 1),
                "The count lapsed a tick early");
        assertEquals(0, WeaponStacks.stacksIn(target, KEY_HITS, wielder, start + WINDOW),
                "The count outlived its " + WINDOW + "-tick window");

        int afterLapse = WeaponStacks.addIn(target, KEY_HITS, wielder, start + WINDOW, HITS, WINDOW);
        assertEquals(1, afterLapse, "A hit after the window lapsed should be the first of a new count");
        assertFalse(LegendaryRules.Leviathan.procs(afterLapse,
                        WeaponStacks.readyIn(player, KEY_COOLDOWN, start + WINDOW, COOLDOWN)),
                "A single hit after a lapse procced, so the count is not being rebuilt");
    }

    @Test
    @DisplayName("a hit inside the window pushes the whole window out")
    void everyHitRefreshesTheWindow() {
        CompoundTag target = new CompoundTag();

        WeaponStacks.addIn(target, KEY_HITS, wielder, 0L, HITS, WINDOW);
        long late = WINDOW - 1;
        WeaponStacks.addIn(target, KEY_HITS, wielder, late, HITS, WINDOW);

        assertEquals(2, WeaponStacks.stacksIn(target, KEY_HITS, wielder, WINDOW),
                "The first hit's expiry lapsed the count even though a second hit had refreshed it");
        assertEquals(0, WeaponStacks.stacksIn(target, KEY_HITS, wielder, late + WINDOW),
                "The refreshed window never lapsed");
    }

    @Test
    @DisplayName("two wielders build separate counts on one target")
    void countsAreKeyedPerWielder() {
        CompoundTag target = new CompoundTag();
        UUID other = UUID.fromString("99999999-8888-7777-6666-555555555555");

        for (int hit = 0; hit < HITS - 1; hit++) {
            WeaponStacks.addIn(target, KEY_HITS, wielder, hit, HITS, WINDOW);
        }
        int theirs = WeaponStacks.addIn(target, KEY_HITS, other, 0L, HITS, WINDOW);

        assertEquals(1, theirs,
                "A second wielder inherited the first one's progress, so two players can proc off one count");
        assertEquals(HITS - 1, WeaponStacks.stacksIn(target, KEY_HITS, wielder, HITS),
                "A second wielder's hit reset the first one's progress");
    }

    // ----------------------------------------------------------------------------------------------------
    // Shape of the payout
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the payout is a separate true-damage strike, not the swing's own damage")
    void payoutIsASeparateTrueStrike() throws Exception {
        String source = Files.readString(
                Path.of("src", "main", "java", "com", "ember", "duality", "item", "LeviathanFangItem.java"),
                StandardCharsets.UTF_8);

        assertTrue(source.contains("DualityDamageTypes.strike(target, player,"),
                "Deep Wound stopped being its own true-damage strike. It is specified as a second instance "
                        + "that armour and resistance do not touch, not a bonus folded into the swing");
        assertTrue(source.contains("LegendaryRules.Leviathan.deepWound(target.getMaxHealth())"),
                "The payout is no longer read off the target at the moment of the strike. A value cached when "
                        + "the count started is wrong for anything whose maximum health changes mid-fight");
    }
}
