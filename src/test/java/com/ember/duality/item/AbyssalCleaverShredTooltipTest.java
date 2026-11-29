package com.ember.duality.item;

import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static com.ember.duality.item.AethernoxBowResourceWiringTest.holes;
import static com.ember.duality.item.AethernoxBowResourceWiringTest.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Abyssal Shred's tooltip, held to what the implementation actually guarantees.
 *
 * <p>The line used to say the opening "cannot be refreshed", and the reason it read as true is that the cooldown
 * and the window are stored in different places. The cooldown is per <em>wielder</em>
 * ({@code WeaponStacks.stamp(player, ...)}); the window is an absolute expiry on the <em>target</em>
 * ({@code target.getPersistentData().putLong(KEY_SHRED, now + SHRED_DURATION)}). In single-player those two are
 * one relationship and the claim holds: one wielder's 240-tick lockout
 * outlasts the 100-tick window it stamped, so they cannot restamp
 * their own. With two Cleavers in a party they are not one relationship: the second wielder's cooldown is their
 * own, and their hit overwrites the target's expiry outright.
 *
 * <p>The mechanics were left alone -- gating the window on the target's whole party would be a redesign, and
 * allies benefiting from an opening one of them made is the point of the weapon. What changed is that the tooltip
 * no longer promises what only one wielder gets. This suite is what stops the shorter, falser wording coming
 * back.
 */
@DisplayName("Abyssal Cleaver - shred tooltip truthfulness")
class AbyssalCleaverShredTooltipTest {

    private static final String LANG = "assets/duality/lang/en_us.json";
    private static final String NOTE = "item.duality.abyssal_cleaver.tooltip.shred.note";
    private static final String ITEM_SOURCE = "com/ember/duality/item/AbyssalCleaverItem.java";

    private static final int DURATION = LegendaryRules.Abyssal.SHRED_DURATION;
    private static final int COOLDOWN = LegendaryRules.Abyssal.SHRED_COOLDOWN;

    // ----------------------------------------------------------------------------------------------------
    // The claim the tooltip may not make again
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the note does not claim the opening cannot be refreshed")
    void noteDoesNotClaimTheWindowCannotBeRefreshed() throws IOException {
        String note = json(LANG).get(NOTE).getAsString();
        String lower = note.toLowerCase(Locale.ROOT);

        assertFalse(lower.contains("refresh"),
                "The shred note is promising something about refreshing again. The window lives on the target "
                        + "and the cooldown lives on the wielder, so a second Cleaver in the party restamps an "
                        + "opening the first one made and no wording about refreshing is safe. The note said: "
                        + note);
        assertFalse(lower.contains("cannot be extended") || lower.contains("can't be extended"),
                "Extension is the same false claim in different words: " + note);
        assertFalse(lower.contains("only you") || lower.contains("yours alone"),
                "The note is claiming the opening is the wielder's alone, which it is not -- every source "
                        + "damaging the target reads the same window: " + note);
    }

    @Test
    @DisplayName("the note still states the two things that are true: no stacking, and the self-cooldown")
    void noteKeepsTheGuaranteesThatDoHold() throws IOException {
        String note = json(LANG).get(NOTE).getAsString();
        String lower = note.toLowerCase(Locale.ROOT);

        assertTrue(lower.contains("never stacks") || lower.contains("does not stack")
                        || lower.contains("doesn't stack"),
                "The note dropped the no-stacking guarantee, which is the one thing about the window that is "
                        + "structurally true: it is an absolute expiry, so a second stamp replaces it rather "
                        + "than compounding the amplification. The note said: " + note);
        assertTrue(lower.contains("cooldown"),
                "The note dropped the reason a single wielder cannot chain the window: their own lockout is "
                        + "longer than what they stamped. The note said: " + note);
        assertTrue(lower.contains("all") || lower.contains("allies") || lower.contains("everyone"),
                "The note no longer tells the player that other people's damage lands in the opening too. "
                        + "That is the multiplayer behaviour the old wording denied: " + note);
    }

    @Test
    @DisplayName("the note takes no arguments, matching what the item passes it")
    void noteArityIsUnchanged() throws IOException {
        String note = json(LANG).get(NOTE).getAsString();

        assertEquals(0, holes(note),
                "The rewritten note introduced a placeholder. The item adds it with no arguments, so a %s in "
                        + "it renders raw in game");
    }

    @Test
    @DisplayName("the header, window and cooldown lines are untouched")
    void theOtherShredLinesAreUnchanged() throws IOException {
        JsonObject lang = json(LANG);

        assertEquals(1, holes(lang.get("item.duality.abyssal_cleaver.tooltip.shred.header").getAsString()),
                "The shred header's arity moved");
        assertEquals(1, holes(lang.get("item.duality.abyssal_cleaver.tooltip.shred.window").getAsString()),
                "The shred window line's arity moved");
        assertEquals(1, holes(lang.get("item.duality.abyssal_cleaver.tooltip.shred.cooldown").getAsString()),
                "The shred cooldown line's arity moved");
    }

    // ----------------------------------------------------------------------------------------------------
    // What the implementation does guarantee, which is what the wording is now measured against
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("one wielder's cooldown does outlast the window they stamped")
    void oneWielderCannotRefreshTheirOwnWindow() {
        assertTrue(COOLDOWN > DURATION,
                "The cooldown no longer outlasts the window, so a single wielder can now hold a target "
                        + "permanently open and even the narrowed tooltip claim is false");

        // Walked: stamp at t, the window closes at t+100, and the wielder is still locked out until t+240.
        long stamped = 3_000L;
        long closes = stamped + DURATION;

        assertFalse(LegendaryRules.Abyssal.active(closes, closes),
                "The window is still open on the tick it expires");
        assertTrue(LegendaryRules.Abyssal.active(closes - 1, closes),
                "The window closed a tick early");

        CompoundTag wielder = new CompoundTag();
        WeaponStacks.stampIn(wielder, "duality_abyssal_shred_cd", stamped);
        assertFalse(WeaponStacks.readyIn(wielder, "duality_abyssal_shred_cd", closes, COOLDOWN),
                "The wielder was off cooldown by the time their own window closed, which is the gap the "
                        + "no-self-refresh claim depends on not existing");
        assertTrue(WeaponStacks.readyIn(wielder, "duality_abyssal_shred_cd", stamped + COOLDOWN, COOLDOWN),
                "The wielder never came off cooldown");
    }

    @Test
    @DisplayName("the window is a single absolute expiry, so a second stamp replaces rather than stacks")
    void windowIsOneExpiryAndCannotCompound() throws Exception {
        String source = javaSource(ITEM_SOURCE);

        assertTrue(source.contains("putLong(KEY_SHRED, now + SHRED_DURATION)"),
                "The window stopped being a single absolute expiry on the target. A counter or a stack list "
                        + "here is what would make the amplification compound, which is the guarantee the "
                        + "tooltip does still make");
        assertEquals(0.75f, LegendaryRules.Abyssal.amplify(0.5f, true, true), 1.0e-4f,
                "One window is +50%, applied once");
        assertEquals(0.5f, LegendaryRules.Abyssal.amplify(0.5f, false, true), 1.0e-4f,
                "A closed window amplified anyway");
    }

    @Test
    @DisplayName("the cooldown is stored on the wielder and the window on the target, which is why the "
            + "old wording was false")
    void theTwoHalvesLiveInDifferentPlaces() throws Exception {
        String source = javaSource(ITEM_SOURCE);

        assertTrue(source.contains("WeaponStacks.stamp(player, KEY_COOLDOWN, now)"),
                "The cooldown is no longer stamped on the wielder");
        assertTrue(source.contains("target.getPersistentData().putLong(KEY_SHRED"),
                "The window is no longer stamped on the target");
        assertFalse(source.contains("No stacking and no refresh, structurally"),
                "The class documentation went back to claiming refresh is structurally impossible. It is "
                        + "impossible for one wielder and nobody else");
    }

    @Test
    @DisplayName("the source documents the per-wielder cooldown against the per-target window")
    void sourceDocumentsTheAsymmetry() throws Exception {
        String rules = javaSource("com/ember/duality/item/LegendaryRules.java");
        String lower = rules.toLowerCase(Locale.ROOT);

        assertFalse(lower.contains("cannot be refreshed"),
                "LegendaryRules is claiming a window cannot be refreshed again. The Cleaver's window can be, "
                        + "by a second Cleaver, and that sentence is where the false tooltip came from");
        assertTrue(lower.contains("the cooldown is per wielder and the window is per target"),
                "The asymmetry between a per-wielder cooldown and a per-target window is no longer written "
                        + "down where the next person to shorten the tooltip would read it");
        assertTrue(lower.contains("second cleaver"),
                "The multiplayer case the tooltip used to deny is no longer named in the rules that own the "
                        + "two constants it turns on");
    }

    private static String javaSource(String relativePath) throws Exception {
        Path file = Path.of("src", "main", "java").resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "Missing source file: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
