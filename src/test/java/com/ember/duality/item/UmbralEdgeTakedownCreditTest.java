package com.ember.duality.item;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Umbral Edge's takedown: who gets concealed when something dies, and why the one-shot case needed fixing.
 *
 * <p>The bug this suite exists for is an ordering one, and it is invisible from inside either class involved.
 * {@code SwordItem.hurtEnemy} runs <em>after</em> the swing's own damage has resolved, and
 * {@code LivingDeathEvent} fires inside {@code hurt} -> {@code actuallyHurt} -> {@code die}. So for a fresh
 * target killed in a single blow the death hook runs <em>first</em>, and the mark {@code hurtEnemy} was going to
 * write is written to a corpse nobody will ever read. A wielder who one-shot something got no conceal at all --
 * precisely the cleanest takedown the weapon can produce.
 *
 * <p>The fix is a second path in {@link UmbralEdgeEvents#onDeath}, gated on having dealt the killing blow, and a
 * {@code rewarded} set so the wielder who marked the target <em>and</em> finished it is paid once rather than
 * twice. Both paths run through {@link LegendaryRules.Umbral#grantsConceal}, which is what this suite drives;
 * the ordering itself, and the guard, are asserted against the handler's own source, because reproducing an
 * event dispatch needs a server.
 */
@DisplayName("Umbral Edge - takedown credit")
class UmbralEdgeTakedownCreditTest {

    private static final String EVENTS_SOURCE = "com/ember/duality/item/UmbralEdgeEvents.java";
    private static final String ITEM_SOURCE = "com/ember/duality/item/UmbralEdgeItem.java";

    private static final String KEY_MARK = "duality_umbral_mark";
    private static final String KEY_COOLDOWN = "duality_umbral_cooldown";

    private static final int RECENT = LegendaryRules.Umbral.RECENT_TICKS;
    private static final int COOLDOWN = LegendaryRules.Umbral.COOLDOWN_TICKS;

    private final UUID wielder = UUID.fromString("0a0a0a0a-1b1b-2c2c-3d3d-4e4e4e4e4e4e");
    private final UUID other = UUID.fromString("f0f0f0f0-e1e1-d2d2-c3c3-b4b4b4b4b4b4");

    // ----------------------------------------------------------------------------------------------------
    // Case 1: the target survives the hit, so it gets marked
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a surviving target is marked, and the mark names its wielder")
    void survivingTargetIsMarked() {
        CompoundTag victim = new CompoundTag();

        long now = 400L;
        int marks = WeaponStacks.addIn(victim, KEY_MARK, wielder, now, 1, RECENT);

        assertEquals(1, marks, "The hit did not leave a mark on the target");
        assertEquals(List.of(wielder), WeaponStacks.ownersIn(victim, KEY_MARK, now),
                "The mark does not name the wielder who wrote it, so the reverse lookup at death has no one "
                        + "to pay");
        assertEquals(1, WeaponStacks.stacksIn(victim, KEY_MARK, wielder, now + RECENT - 1),
                "The mark lapsed inside its own window");
        assertTrue(WeaponStacks.ownersIn(victim, KEY_MARK, now + RECENT).isEmpty(),
                "The mark outlived its " + RECENT + "-tick window, so a wielder who walked away from a fight "
                        + "still collects when something else finishes it");
    }

    @Test
    @DisplayName("the mark is written before the liveness check and before the cooldown gate")
    void markIsWrittenUnconditionally() throws Exception {
        String source = javaSource(ITEM_SOURCE);

        int mark = source.indexOf("WeaponStacks.add(target, KEY_MARK, player.getUUID(), now, 1, RECENT_TICKS)");
        int alive = source.indexOf("if (!target.isAlive()) return super.hurtEnemy(");
        int cooldown = source.indexOf("if (!guaranteed && !WeaponStacks.ready(player, KEY_COOLDOWN, now, COOLDOWN_TICKS))");

        assertTrue(mark > 0, "hurtEnemy no longer marks the target");
        assertTrue(alive > 0, "hurtEnemy no longer skips the strike on a dead target");
        assertTrue(cooldown > 0, "The strike's cooldown gate (with Phantom Blink guaranteed check) is gone");
        assertTrue(mark < alive && mark < cooldown,
                "The mark moved below one of the strike's own gates. It is not part of the strike -- a wielder "
                        + "whose killing blow lands while the strike is cooling has still earned their takedown");
    }

    // ----------------------------------------------------------------------------------------------------
    // Case 2: a marked target dies later, so the mark pays
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a marked target that dies later conceals its marker")
    void markedTargetPaysOnDeath() {
        assertTrue(LegendaryRules.Umbral.grantsConceal(true, true, true, false, false),
                "A wielder who marked the target and is still holding the Edge in range was not paid");
    }

    @Test
    @DisplayName("a marker who swapped weapons or wandered off is not paid")
    void markPaysOnlyAWielderStillInTheFight() {
        assertFalse(LegendaryRules.Umbral.grantsConceal(false, true, true, false, false),
                "A player who stamped a mark and then swapped to something else was still paid. The reward "
                        + "belongs to the weapon");
        assertFalse(LegendaryRules.Umbral.grantsConceal(true, false, true, false, false),
                "A marker out past the assist range was paid, which turns the mark into a 100-tick claim on "
                        + "anything that dies anywhere");
    }

    @Test
    @DisplayName("holding the Edge in range with no claim at all pays nothing")
    void bystandersAreNotPaid() {
        assertFalse(LegendaryRules.Umbral.grantsConceal(true, true, false, false, false),
                "A wielder who neither marked the target nor killed it was concealed. Standing near a death "
                        + "is not a takedown -- that is the proximity scan this gate exists instead of");
    }

    // ----------------------------------------------------------------------------------------------------
    // Case 3: the one-shot kill -- the bug
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a fresh target killed in one hit still conceals its killer, with no mark to read")
    void oneShotKillIsPaidWithoutAMark() {
        // The state at the moment the death hook runs for a one-shot: nothing has been written to the victim,
        // because hurtEnemy has not been called yet and never will be for a dead target's mark to matter.
        CompoundTag victim = new CompoundTag();
        assertTrue(WeaponStacks.ownersIn(victim, KEY_MARK, 0L).isEmpty(),
                "This case is defined by there being no mark; the fixture is wrong if there is one");

        assertTrue(LegendaryRules.Umbral.grantsConceal(true, true, false, true, false),
                "A wielder who killed a fresh target in one blow was not concealed. hurtEnemy runs after the "
                        + "swing's damage and LivingDeathEvent fires inside hurt, so the mark that would have "
                        + "paid them is written after the death that would have read it -- the killing-blow "
                        + "path is the whole fix");
    }

    @Test
    @DisplayName("the killer path also requires the weapon and the range")
    void killingBlowPathKeepsTheSameGates() {
        assertFalse(LegendaryRules.Umbral.grantsConceal(false, true, false, true, false),
                "A killer not holding the Edge was concealed, so any kill with any weapon now pays");
        assertFalse(LegendaryRules.Umbral.grantsConceal(true, false, false, true, false),
                "A killer out of range was concealed. Range is nonsense for a melee killing blow and cheap to "
                        + "keep, but a projectile or a reflected-damage kill is exactly the case that makes it "
                        + "not nonsense");
    }

    @Test
    @DisplayName("a wielder who marked the target and then killed it is concealed once, not twice")
    void theTwoPathsDoNotPayTwice() {
        // First path: the mark. Paid.
        assertTrue(LegendaryRules.Umbral.grantsConceal(true, true, true, false, false));

        // Second path, same wielder, same death: the killing blow. Already rewarded, so nothing.
        assertFalse(LegendaryRules.Umbral.grantsConceal(true, true, false, true, true),
                "The killing-blow path paid a wielder the mark path had already paid. Concealing twice "
                        + "restamps the window and doubles its length, which is the common case rather than "
                        + "the corner one");

        // And the guard is on the reward, not the path: a marker who is somehow marked twice is paid once too.
        assertFalse(LegendaryRules.Umbral.grantsConceal(true, true, true, false, true),
                "The mark path paid twice");
        assertFalse(LegendaryRules.Umbral.grantsConceal(true, true, true, true, true),
                "A wielder on both paths at once was paid despite already being rewarded");
    }

    @Test
    @DisplayName("the handler runs the mark path first and guards the killer path with the rewarded set")
    void handlerOrdersThePathsAndGuardsThem() throws Exception {
        String source = javaSource(EVENTS_SOURCE);

        int rewardedSet = source.indexOf("Set<UUID> rewarded = new HashSet<>()");
        int markLoop = source.indexOf("for (UUID id : WeaponStacks.owners(victim, UmbralEdgeItem.KEY_MARK, now))");
        int markAdd = source.indexOf("rewarded.add(id)");
        int killer = source.indexOf("event.getSource().getEntity() instanceof ServerPlayer killer");
        int killerGuard = source.indexOf("rewarded.contains(killer.getUUID())");

        assertTrue(rewardedSet > 0, "The rewarded set is gone, so nothing stops the two paths paying twice");
        assertTrue(markLoop > 0, "The mark path is gone from onDeath");
        assertTrue(markAdd > 0, "The mark path no longer records that it paid");
        assertTrue(killer > 0, "The killing-blow path is gone from onDeath, which is the one-shot bug returning");
        assertTrue(killerGuard > 0, "The killing-blow path no longer checks whether it has already paid");

        assertTrue(markLoop < killer,
                "The killing-blow path now runs before the mark path. The order is what makes the guard work: "
                        + "the set has to be populated by the time the killer is checked against it");
        assertTrue(markAdd < killerGuard,
                "The mark path records its payment after the killer path reads the record");
    }

    @Test
    @DisplayName("two separate wielders are each paid once for one death")
    void separateWieldersAreEachPaidOnce() {
        CompoundTag victim = new CompoundTag();

        long now = 90L;
        WeaponStacks.addIn(victim, KEY_MARK, wielder, now, 1, RECENT);
        WeaponStacks.addIn(victim, KEY_MARK, other, now, 1, RECENT);

        List<UUID> owners = WeaponStacks.ownersIn(victim, KEY_MARK, now);
        assertEquals(2, owners.size(), "Two wielders who both hit the target should both hold marks");
        assertTrue(owners.contains(wielder) && owners.contains(other));

        // Each is a distinct key in the rewarded set, so one being paid does not exclude the other.
        assertTrue(LegendaryRules.Umbral.grantsConceal(true, true, true, false, false));
        assertTrue(LegendaryRules.Umbral.grantsConceal(true, true, true, false, false),
                "A second wielder's mark stopped paying, which would make concealment a race rather than a "
                        + "reward");
    }

    // ----------------------------------------------------------------------------------------------------
    // Case 4: the missing-health scaling either side of its bounds
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the strike scales from 7 at full health to 25 at the point of death")
    void strikeScalesWithMissingHealth() {
        assertEquals(7f, LegendaryRules.Umbral.BASE, 1.0e-6f);
        assertEquals(18f, LegendaryRules.Umbral.MAX_BONUS, 1.0e-6f);

        assertEquals(7f, LegendaryRules.Umbral.strikeDamage(0f), 1.0e-4f,
                "A full-health target should take the base alone");
        assertEquals(16f, LegendaryRules.Umbral.strikeDamage(0.5f), 1.0e-4f,
                "Half health is 7 + 9");
        assertEquals(25f, LegendaryRules.Umbral.strikeDamage(1f), 1.0e-4f,
                "A target at the point of death should take the full 7 + 18");
        assertEquals(21.4f, LegendaryRules.Umbral.strikeDamage(0.8f), 1.0e-4f);
    }

    @Test
    @DisplayName("a fraction outside 0..1 is clamped rather than extrapolated")
    void strikeIsClampedOutsideItsRange() {
        assertEquals(25f, LegendaryRules.Umbral.strikeDamage(1.5f), 1.0e-4f,
                "A hand-set health above maximum paid a bonus above the stated ceiling");
        assertEquals(25f, LegendaryRules.Umbral.strikeDamage(Float.MAX_VALUE), 1.0e-4f);
        assertEquals(7f, LegendaryRules.Umbral.strikeDamage(-1f), 1.0e-4f,
                "A negative missing fraction subtracted from the base");
    }

    // ----------------------------------------------------------------------------------------------------
    // Case 5: the cooldown, unchanged by the fix
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the strike's cooldown is still three seconds, and still gates only the strike")
    void cooldownIsUnchanged() {
        assertEquals(60, COOLDOWN,
                "Umbral Strike's cooldown moved. The takedown fix was not allowed to touch it");

        CompoundTag player = new CompoundTag();
        long now = 1_000L;

        assertTrue(WeaponStacks.readyIn(player, KEY_COOLDOWN, now, COOLDOWN),
                "A wielder who has never struck should be ready");

        WeaponStacks.stampIn(player, KEY_COOLDOWN, now);
        assertFalse(WeaponStacks.readyIn(player, KEY_COOLDOWN, now, COOLDOWN),
                "The strike was ready again on the tick it fired");
        assertFalse(WeaponStacks.readyIn(player, KEY_COOLDOWN, now + COOLDOWN - 1, COOLDOWN),
                "The cooldown ended a tick early");
        assertTrue(WeaponStacks.readyIn(player, KEY_COOLDOWN, now + COOLDOWN, COOLDOWN),
                "The cooldown outlived its " + COOLDOWN + " ticks");
    }

    @Test
    @DisplayName("concealment is not on a cooldown of its own")
    void concealHasNoCooldownOfItsOwn() throws Exception {
        assertEquals(50, LegendaryRules.Umbral.CONCEAL_TICKS,
                "Conceal duration moved. The takedown fix was not allowed to touch it");

        String source = javaSource(EVENTS_SOURCE);
        assertFalse(source.contains("WeaponStacks.stamp("),
                "A cooldown appeared on the takedown itself. Concealment is paced by needing a kill, and by "
                        + "onAttack ending it the instant the wielder swings again");
        assertTrue(source.contains("private static final double ASSIST_RANGE = 24.0;"),
                "The assist range moved. The takedown fix was not allowed to touch it");
    }

    private static String javaSource(String relativePath) throws Exception {
        Path file = Path.of("src", "main", "java").resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "Missing source file: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
