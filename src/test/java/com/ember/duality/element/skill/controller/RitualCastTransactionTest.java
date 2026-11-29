package com.ember.duality.element.skill.controller;

import com.ember.duality.element.skill.ElementSkillContext;
import com.ember.duality.element.skill.cast.CastState;
import com.ember.duality.item.ElementCharmTier;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The reported casting defect, pinned: a Ritual that is interrupted must leave the player's mana describing
 * exactly what they still have, so that the next skill's affordability check cannot be walked past.
 *
 * <p>Three things went wrong together and each one is covered here. Nothing in the mod ever wrote CASTING,
 * so the one-cast-at-a-time guard could never fire; a second cast attempt made mid-channel therefore reached
 * the mana deduction and overwrote the live channel's single charge record, then cleared it outright when the
 * executor rejected it; and the refund left behind fell through to the skill's list price, a figure unrelated
 * to what had been taken. The pool afterwards was a number nobody had computed, which is why a player could
 * cast a skill they could not pay for.
 *
 * <p>{@link PlayerSkillState} is a plain state object and {@link ElementSkillContext#scaleManaCost} is pure,
 * so the transaction's arithmetic runs here for real, on the same types production uses, against the real
 * authored cost of {@code abyssal_ritual}. What cannot run headlessly is the ordering that surrounds it:
 * {@code handleCastInput} needs a {@code ServerPlayer}. So the two halves of the transaction are modelled in
 * {@link #startCast} and {@link #interruptChannel} below, and
 * {@link #theControllerPerformsTheTransactionModelledHere()} asserts against the controller's own source that
 * it still performs those steps, in that order. A model that drifts from production is worse than no test, and
 * an ordering invariant — the channel gate standing <em>before</em> the deduction — is exactly the kind of
 * property no headless runtime assertion can reach.
 */
class RitualCastTransactionTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");

    /** The heaviest authored skill, and the one the reported defect was observed on. */
    private static final ResourceLocation RITUAL = new ResourceLocation("duality", "abyssal_ritual");
    /** {@code abyssal_ritual.json}: {@code "mana_cost": 82.0}, {@code "interruptible": true}. */
    private static final double RITUAL_LIST_COST = 82.0;
    /** A cheap instant skill to attempt after an interrupt. {@code lightning_strike.json} is 40. */
    private static final ResourceLocation CHEAP_SKILL = new ResourceLocation("duality", "lightning_strike");
    private static final double CHEAP_LIST_COST = 40.0;

    private PlayerSkillState state;

    @BeforeEach
    void freshState() {
        state = new PlayerSkillState();
    }

    /** What a rung actually charges: the list price with that tier's surcharge applied. */
    private static double price(double listCost, ElementCharmTier tier) {
        return ElementSkillContext.scaleManaCost(listCost, tier.getManaCostMultiplier());
    }

    /**
     * {@code handleCastInput}'s resource transaction: refuse while a channel is live, check the surcharged
     * price against the authoritative pool, then deduct and record in that order.
     *
     * @param channelActive what {@code ElementSkillCastManager.isChannelActive(player)} would answer
     * @return whether the cast was allowed to start
     */
    private boolean startCast(ResourceLocation skillId, double price, boolean channelActive) {
        if (channelActive) {
            return false;
        }
        if (state.getCurrentMana() < price) {
            return false;
        }
        state.setCurrentMana(state.getCurrentMana() - price);
        state.recordManaCharge(skillId, price);
        state.setCastState(CastState.CASTING);
        return true;
    }

    /**
     * {@code refundChannelCost} followed by {@code onChannelEnded}: pay back what was recorded and only that,
     * then return the player to a state they can cast from.
     */
    private void interruptChannel(ResourceLocation skillId) {
        double recorded = state.consumeManaCharge(skillId);
        if (recorded > 0.0) {
            state.setCurrentMana(state.getCurrentMana() + recorded);
        }
        state.setCastState(CastState.IDLE);
        state.clearManaCharge();
    }

    @Test
    @DisplayName("With enough mana the Ritual starts, and the pool drops by the surcharged price")
    void enoughManaStartsTheRitual() {
        double cost = price(RITUAL_LIST_COST, ElementCharmTier.MASTERWORK);
        assertTrue(state.getCurrentMana() >= cost,
                "A Masterwork Ritual costs " + cost + " and the pool holds " + state.getCurrentMana()
                        + " — the top rung of the ladder is not castable from full");

        assertTrue(startCast(RITUAL, cost, false), "A ritual the player can afford was refused");
        assertEquals(160.0 - cost, state.getCurrentMana(), 1e-9,
                "The pool did not drop by exactly the surcharged price");
        assertEquals(CastState.CASTING, state.getCastState(),
                "The cast state machine is inert again, which is the root of the reported defect");
    }

    @Test
    @DisplayName("Without enough mana the Ritual cannot start, and nothing at all is charged")
    void insufficientManaCannotStartTheRitual() {
        double cost = price(RITUAL_LIST_COST, ElementCharmTier.MASTERWORK);
        state.setCurrentMana(cost - 20.0);

        assertFalse(startCast(RITUAL, cost, false), "A ritual the player cannot afford was allowed to start");
        assertEquals(cost - 20.0, state.getCurrentMana(), 1e-9,
                "A refused cast moved mana, so the failure path is not free");
        assertEquals(CastState.IDLE, state.getCastState(), "A refused cast left the player mid-cast");
        assertEquals(-1.0, state.consumeManaCharge(RITUAL), 1e-9,
                "A refused cast recorded a charge, which a later refund would pay out");
    }

    @Test
    @DisplayName("Mana exactly at the cost casts; one below it does not")
    void theBoundaryOfAffordabilityIsExact() {
        // Every rung, because the surcharge is what makes the boundary move at all: checking only Basic
        // would pass while an upgraded Charm was priced against a figure the check never saw.
        for (ElementCharmTier tier : ElementCharmTier.values()) {
            double cost = price(RITUAL_LIST_COST, tier);

            state = new PlayerSkillState();
            state.setCurrentMana(cost);
            assertTrue(startCast(RITUAL, cost, false),
                    tier + ": exactly enough mana was refused, so the check is > rather than >=");
            assertEquals(0.0, state.getCurrentMana(), 1e-9,
                    tier + ": paying the exact cost did not empty the pool");

            state = new PlayerSkillState();
            state.setCurrentMana(cost - 1.0);
            assertFalse(startCast(RITUAL, cost, false),
                    tier + ": one mana below the cost was allowed to cast");
            assertEquals(cost - 1.0, state.getCurrentMana(), 1e-9,
                    tier + ": a cast refused for cost still moved mana");
        }
    }

    @Test
    @DisplayName("An interrupted Ritual returns the surcharged price, not the list price")
    void anInterruptedRitualRefundsWhatItActuallyTook() {
        double cost = price(RITUAL_LIST_COST, ElementCharmTier.MASTERWORK);
        assertTrue(cost > RITUAL_LIST_COST,
                "The top rung no longer surcharges mana, so this test cannot tell the two figures apart");

        assertTrue(startCast(RITUAL, cost, false));
        interruptChannel(RITUAL);

        assertEquals(160.0, state.getCurrentMana(), 1e-9,
                "An interrupted ritual did not return the player to where they started; refunding the list"
                        + " price would have left them " + (cost - RITUAL_LIST_COST) + " short");
        assertEquals(CastState.IDLE, state.getCastState(),
                "An interrupted ritual left a cast state above IDLE, which locks the player out of casting");
    }

    @Test
    @DisplayName("After an interrupt the next skill is checked against real mana, so an unaffordable cast is refused")
    void afterAnInterruptTheNextSkillIsCheckedAgainstRealMana() {
        double ritualCost = price(RITUAL_LIST_COST, ElementCharmTier.MASTERWORK);
        double cheapCost = price(CHEAP_LIST_COST, ElementCharmTier.MASTERWORK);

        // The reported symptom: a Ritual is interrupted, mana is spent, and the next skill goes off anyway.
        // Start from a pool that can pay for the Ritual but has nothing left over.
        state.setCurrentMana(ritualCost);
        assertTrue(startCast(RITUAL, ritualCost, false));
        assertEquals(0.0, state.getCurrentMana(), 1e-9);

        // Mid-channel the next cast is refused by the gate, before it can look at mana at all — which is
        // what stops it from overwriting the live channel's charge record.
        assertFalse(startCast(CHEAP_SKILL, cheapCost, true),
                "A second cast was allowed while a channel was in flight");
        assertEquals(0.0, state.getCurrentMana(), 1e-9, "A refused mid-channel cast moved mana");

        // The interrupt lands. Mana comes back, and it comes back to exactly what was taken.
        interruptChannel(RITUAL);
        assertEquals(ritualCost, state.getCurrentMana(), 1e-9);

        // Now the same skill is checked against that authoritative figure. It is affordable here, and the
        // point is that the answer is computed rather than assumed.
        assertTrue(startCast(CHEAP_SKILL, cheapCost, false));
        assertEquals(ritualCost - cheapCost, state.getCurrentMana(), 1e-9);

        // And the case that used to slip through: interrupted, refunded, and still genuinely too poor.
        state = new PlayerSkillState();
        state.setCurrentMana(cheapCost - 0.5);
        assertFalse(startCast(RITUAL, ritualCost, false), "An unaffordable ritual started");
        interruptChannel(RITUAL); // nothing was charged, so nothing may be paid out
        assertEquals(cheapCost - 0.5, state.getCurrentMana(), 1e-9,
                "An interrupt for a cast that never started paid out mana, which is how the pool comes to"
                        + " hold more than the player earned");
        assertFalse(startCast(CHEAP_SKILL, cheapCost, false),
                "A skill was cast for less than its cost after an interrupted ritual — the reported defect");
    }

    @Test
    @DisplayName("Repeated interrupt and cast attempts never drift the pool and never refund twice")
    void repeatedInterruptAndCastAttemptsNeverDrift() {
        double cost = price(RITUAL_LIST_COST, ElementCharmTier.SUPERIOR);

        for (int round = 0; round < 25; round++) {
            assertTrue(startCast(RITUAL, cost, false), "Round " + round + ": an affordable ritual was refused");
            // Every terminal path funnels through the same single-shot record, so an interrupt arriving
            // twice for one channel refunds once. Called four times to make the point.
            interruptChannel(RITUAL);
            interruptChannel(RITUAL);
            interruptChannel(RITUAL);
            interruptChannel(RITUAL);
            assertEquals(160.0, state.getCurrentMana(), 1e-9,
                    "Round " + round + ": the pool drifted. Repeated interrupts either double-refunded or"
                            + " under-refunded, and 25 rounds of either turns mana into a fiction");
            assertEquals(CastState.IDLE, state.getCastState(), "Round " + round + ": stuck cast state");
        }

        // A pool that is clamped rather than merely arithmetic: a refund arriving after regen has topped
        // the player up cannot overfill it, so drift cannot accumulate upward either.
        assertTrue(startCast(RITUAL, cost, false));
        for (int tick = 0; tick < 600; tick++) {
            state.tickManaRegen();
        }
        assertEquals(160.0, state.getCurrentMana(), 1e-9, "Regen overfilled the pool");
        interruptChannel(RITUAL);
        assertEquals(160.0, state.getCurrentMana(), 1e-9,
                "A refund on a full pool pushed it over maximum");
    }

    @Test
    @DisplayName("A charge record is single-shot: the second read of it pays out nothing")
    void theChargeRecordIsSingleShot() {
        double cost = price(RITUAL_LIST_COST, ElementCharmTier.ADVANCED);
        state.recordManaCharge(RITUAL, cost);

        assertEquals(cost, state.consumeManaCharge(RITUAL), 1e-9, "The recorded charge was not returned");
        assertEquals(-1.0, state.consumeManaCharge(RITUAL), 1e-9,
                "The record survived being read, so two racing terminal paths would both refund");

        // A refund aimed at a different skill than the one recorded pays nothing rather than paying the
        // wrong cast's price.
        state.recordManaCharge(RITUAL, cost);
        assertEquals(-1.0, state.consumeManaCharge(CHEAP_SKILL), 1e-9,
                "A refund for one skill paid out another skill's charge");
        assertEquals(cost, state.consumeManaCharge(RITUAL), 1e-9,
                "A mismatched refund consumed the record it did not pay out");
    }

    @Test
    @DisplayName("The controller performs the transaction modelled here, in that order")
    void theControllerPerformsTheTransactionModelledHere() {
        String controller = source("element", "skill", "controller", "PlayerSkillController.java");

        int gate = controller.indexOf("if (ElementSkillCastManager.isChannelActive(player)) {");
        int check = controller.indexOf("if (state.getCurrentMana() < manaCost) {");
        int deduct = controller.indexOf("state.setCurrentMana(state.getCurrentMana() - manaCost)");
        int record = controller.indexOf("state.recordManaCharge(skillId, manaCost)");

        assertTrue(gate >= 0, "handleCastInput no longer refuses a cast while a channel is in flight");
        assertTrue(check >= 0, "The insufficient-mana check is gone");
        assertTrue(deduct >= 0, "The mana deduction is gone");
        assertTrue(record >= 0, "The charge is no longer recorded, so a refund can only guess at it");

        assertTrue(gate < check,
                "The channel gate now stands after the mana check. It has to come first: a mid-channel"
                        + " attempt that reaches the deduction overwrites the live channel's charge record,"
                        + " which is the reported defect");
        assertTrue(check < deduct, "Mana is deducted before it is checked");
        assertTrue(deduct < record, "The charge is recorded before it is taken");

        // The checked figure and the charged figure must be the one surcharged number. A check against the
        // list price would let a cast through that the player cannot pay for.
        assertTrue(controller.contains(
                        "double manaCost = ElementSkillContext.scaleManaCost(skill.getManaCost(), charm.getManaCostMultiplier())"),
                "The cost is no longer derived from the Charm's surcharge, so the check, the deduction and"
                        + " every refund can disagree about the price");
        assertEquals(1, occurrences(controller, "double manaCost = "),
                "There is more than one mana cost in scope in the cast path");

        // The state write that brings the machine to life, gated on the system that owns channel state
        // rather than inferred from a result that cannot tell a channel start from an instant resolve.
        assertTrue(controller.contains("state.setCastState(CastState.CASTING)"),
                "Nothing writes CASTING again, so the one-cast-at-a-time guard is inert and the whole"
                        + " defect returns");
        assertEquals(0, occurrences(controller, "setCastState(CastState.INTERRUPTED)"),
                "A player is parked on INTERRUPTED again. handleCastInput only forgives a non-IDLE state on"
                        + " a release, which the only sender never sets, so that state is a permanent lockout");
    }

    @Test
    @DisplayName("No refund path pays out a figure it has no record of taking")
    void noRefundPathInventsAnAmount() {
        String controller = source("element", "skill", "controller", "PlayerSkillController.java");

        assertTrue(controller.contains("double recorded = state.consumeManaCharge(skill.getId())"),
                "The channel refund no longer reads the recorded charge");
        assertTrue(controller.contains("if (recorded <= 0.0) {"),
                "The refund no longer guards on having a record");
        assertEquals(0, occurrences(controller, "recorded = skill.getManaCost()"),
                "The refund falls back to the list price, a figure unrelated to what was charged");
        assertEquals(0, occurrences(controller,
                        "state.setCurrentMana(state.getCurrentMana() + skill.getManaCost())"),
                "A refund path pays out the list price");

        // Both of the cast manager's terminal paths must hand the player back a castable state, or the
        // live machine locks them out where the dead one merely misreported.
        String castManager = source("element", "skill", "ElementSkillCastManager.java");
        assertEquals(2, occurrences(castManager, "PlayerSkillController.onChannelEnded("),
                "A terminal channel path no longer reconciles the caster's cast state; the cancel funnel and"
                        + " the release branch must both do it");

        // And an outside interrupt must still respect a skill that says it cannot be interrupted.
        assertTrue(controller.contains("if (!ElementSkillCastManager.isChannelInterruptible(player)) {"),
                "The controller's interrupt no longer honours isInterruptible, so waking it up has made"
                        + " every uninterruptible skill interruptible");
    }

    @Test
    @DisplayName("The pool is sized for the ladder it prices: every rung of the heaviest skill is castable")
    void everyRungOfTheHeaviestSkillIsCastableFromFull() {
        double pool = new PlayerSkillState().getMaxMana();
        assertTrue(pool > 100.0,
                "Maximum mana was not raised. The old 100 cannot hold a Masterwork Ritual at "
                        + price(RITUAL_LIST_COST, ElementCharmTier.MASTERWORK));

        for (ElementCharmTier tier : ElementCharmTier.values()) {
            double cost = price(RITUAL_LIST_COST, tier);
            assertTrue(cost <= pool,
                    tier + " prices the heaviest authored skill at " + cost + ", above the " + pool
                            + " pool — progression has made a rung unusable");
        }

        // But not so large that the top rung stops being a commitment: two Masterwork Rituals must not fit,
        // or the surcharge costs the player nothing they can feel.
        double masterwork = price(RITUAL_LIST_COST, ElementCharmTier.MASTERWORK);
        assertTrue(masterwork * 2 > pool,
                "The pool holds two Masterwork Rituals back to back, so the mana dimension of the ladder is"
                        + " decorative");
    }

    private static String source(String... parts) {
        Path path = MAIN;
        for (String part : parts) path = path.resolve(part);
        assertTrue(Files.isRegularFile(path),
                "Cannot read " + path.toAbsolutePath() + " — tests must run from the project directory");
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("Could not read " + path, e);
        }
    }

    private static int occurrences(String haystack, String needle) {
        int count = 0;
        for (int i = haystack.indexOf(needle); i >= 0; i = haystack.indexOf(needle, i + needle.length())) {
            count++;
        }
        return count;
    }
}
