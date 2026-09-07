package com.ember.duality.item;

import com.ember.duality.threat.ThreatTier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which hand a soul is earned in, and that widening it changed nothing else.
 *
 * <p>{@link SoulreaperExecuteContractTest} owns the execute, the threshold table, the cap and the tier floor, and
 * this suite deliberately does not restate any of them. It covers the one thing that suite could not see: the
 * gate it exercises takes {@code killerHoldsSoulreaper} as a boolean, and the handler that supplies that boolean
 * used to compute it from the main hand alone while the weapon's passive accepted either hand. So an off-hand
 * Soulreaper could execute a boss and earn nothing for it -- the widest threshold in the mod, gated on a hand the
 * rest of the weapon does not care about.
 *
 * <p>The fix is {@code SoulreaperItem.held(Player)}, one first-match search over the hands, whose <em>stack</em>
 * is then what the soul is banked into. That last part is what makes two Soulreapers one grant rather than two,
 * and what stops a grant passing on one blade and filling another. Both are asserted against the handler's own
 * source, because {@code held()} needs a {@code Player} and {@code addSoul} needs an {@code ItemStack}, neither
 * of which constructs in a headless run.
 */
@DisplayName("Soulreaper - soul credit by hand")
class SoulreaperSoulCreditTest {

    private static final String EVENTS_SOURCE = "com/ember/duality/item/SoulreaperEvents.java";
    private static final String ITEM_SOURCE = "com/ember/duality/item/SoulreaperItem.java";

    // ----------------------------------------------------------------------------------------------------
    // Which hand
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a Soulreaper in the main hand earns its soul")
    void mainHandEarnsASoul() {
        assertTrue(SoulreaperRules.grantsSoul(ThreatTier.LEGENDARY, true, false),
                "A wielder holding the Soulreaper who finished a Legendary boss earned nothing");
    }

    @Test
    @DisplayName("a Soulreaper in the off hand earns its soul too")
    void offHandEarnsASoul() {
        // The gate takes "held the Soulreaper", so both hands reach it by the same call. What used to differ is
        // the handler that answers it, which is what the source assertions below pin.
        assertTrue(SoulreaperRules.grantsSoul(ThreatTier.GODLIKE, true, false),
                "An off-hand Soulreaper's boss kill earned nothing");
    }

    @Test
    @DisplayName("no Soulreaper in either hand earns nothing")
    void noSoulreaperEarnsNothing() {
        assertFalse(SoulreaperRules.grantsSoul(ThreatTier.LEGENDARY, false, false),
                "A Legendary boss killed with something else paid a soul. Holding the weapon when the boss "
                        + "dies is the price, and it is the only reason the threshold ever widens");
        assertFalse(SoulreaperRules.grantsSoul(ThreatTier.GODLIKE, false, false),
                "A Godlike boss killed without the weapon paid a soul");
    }

    @Test
    @DisplayName("the handler resolves the hand through held(), not through the main hand")
    void handlerUsesEitherHand() throws Exception {
        String source = javaSource(EVENTS_SOURCE);

        assertTrue(source.contains("ItemStack weapon = SoulreaperItem.held(player);"),
                "The soul grant no longer resolves the weapon through held(). Reading a specific hand again is "
                        + "the bug: the passive accepts either hand, so an off-hand Soulreaper would execute a "
                        + "boss and earn nothing for it");
        assertTrue(source.contains("boolean holdsSoulreaper = !weapon.isEmpty();"),
                "The gate's boolean is no longer derived from the stack that was found");
        assertFalse(source.contains("getMainHandItem"),
                "The main-hand-only soul gate is back in SoulreaperEvents");
    }

    @Test
    @DisplayName("held() is a first-match search over the hands, so two Soulreapers are one grant")
    void heldIsAFirstMatchSearch() throws Exception {
        String source = javaSource(ITEM_SOURCE);

        assertTrue(source.contains("public static ItemStack held(Player player)"),
                "SoulreaperItem.held is gone, and with it the one place the hand rule is written down");
        assertTrue(source.contains("for (InteractionHand hand : InteractionHand.values())"),
                "held() no longer walks the hands, so it is answering a narrower question than it claims to");
        assertTrue(source.contains("if (stack.getItem() instanceof SoulreaperItem) {"),
                "held() no longer tests for a Soulreaper");
        assertTrue(source.contains("return ItemStack.EMPTY;"),
                "held() no longer has an empty answer, so a player holding no Soulreaper cannot be refused");

        // InteractionHand.values() is MAIN_HAND then OFF_HAND, and the loop returns on the first match, so a
        // player with a Soulreaper in each hand is found exactly once.
        int loop = source.indexOf("for (InteractionHand hand : InteractionHand.values())");
        int firstReturn = source.indexOf("return stack;", loop);
        int emptyReturn = source.indexOf("return ItemStack.EMPTY;", loop);
        assertTrue(firstReturn > loop && firstReturn < emptyReturn,
                "held() stopped returning from inside the loop. A version that collected both hands, or ran "
                        + "the grant once per hand, would pay a two-Soulreaper wielder twice for one boss");
    }

    // ----------------------------------------------------------------------------------------------------
    // The soul is banked into the stack the gate was answered from
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the soul is banked into the same stack held() found, and announced from it")
    void soulIsBankedIntoTheStackThatPassedTheGate() throws Exception {
        // Scoped to onDeath. The execute hooks resolve held() and read souls() too, and they sit earlier in the
        // file, so an unscoped indexOf would answer about the wrong method entirely.
        String source = method(javaSource(EVENTS_SOURCE), "public static void onDeath(");

        int resolve = source.indexOf("ItemStack weapon = SoulreaperItem.held(player);");
        int bank = source.indexOf("SoulreaperItem.addSoul(weapon)");
        int announce = source.indexOf("SoulreaperItem.souls(weapon)");

        assertTrue(resolve > 0, "The weapon is no longer resolved before the grant");
        assertTrue(bank > resolve,
                "The soul is no longer banked into the stack held() found. Resolving the hand for the gate and "
                        + "then writing to a different stack would let a grant pass on one Soulreaper and fill "
                        + "another");
        assertTrue(announce > bank,
                "The notice no longer reads its count back off the stack the soul went into, so the number the "
                        + "player is told can drift from the number the blade holds");
    }

    @Test
    @DisplayName("the corpse flag is still written before the grant, and still on the corpse")
    void oneDeathStillPaysOnce() throws Exception {
        assertFalse(SoulreaperRules.grantsSoul(ThreatTier.LEGENDARY, true, true),
                "A corpse already credited paid a second soul");

        String source = javaSource(EVENTS_SOURCE);
        int write = source.indexOf("data.putBoolean(KEY_CREDITED, true)");
        int bank = source.indexOf("SoulreaperItem.addSoul(weapon)");

        assertTrue(source.contains("CompoundTag data = victim.getPersistentData();"),
                "The credited flag moved off the victim. The thing being spent is the death, so the death is "
                        + "what has to remember -- on the player it would rate-limit kills instead, and two "
                        + "wielders could each bank the same corpse");
        assertTrue(write > 0 && bank > write,
                "The credited flag is written after the soul is banked. A hook that fires twice inside one "
                        + "death would find it unset both times");
    }

    @Test
    @DisplayName("a full board still spends the corpse without announcing anything")
    void aFullBoardStillSpendsTheCorpse() throws Exception {
        String source = javaSource(EVENTS_SOURCE);

        int write = source.indexOf("data.putBoolean(KEY_CREDITED, true)");
        int guard = source.indexOf("if (!SoulreaperItem.addSoul(weapon)) return;");

        assertTrue(guard > write,
                "The early return on a full board now runs before the corpse is flagged, so a wielder at ten "
                        + "souls leaves the boss creditable and a second wielder could bank it");
        assertEquals(10, SoulreaperRules.MAX_SOULS,
                "The soul cap moved. SoulreaperExecuteContractTest owns the cap's behaviour; this is only "
                        + "here so the two suites fail together rather than one silently");
    }

    // ----------------------------------------------------------------------------------------------------
    // What widening the hand was not allowed to touch
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the tier gate is unchanged by the wider hand rule")
    void tierGateSurvives() {
        // Held in either hand is still not enough on its own, and the tier is what decides the rest. The former
        // fourth gate, BossAPI.isBoss, is gone on purpose: it answered from BossRegistry.byEntityType, which is
        // populated for exactly three entity types, so it excluded every content-defined boss and made GODLIKE
        // unreachable. SoulreaperExecuteContractTest owns that reasoning; this only pins the tier floor.
        assertFalse(SoulreaperRules.grantsSoul(ThreatTier.EPIC, true, false),
                "An Epic target paid a soul");
        assertFalse(SoulreaperRules.grantsSoul(null, true, false),
                "A target with no resolvable tier paid a soul");
        assertEquals(ThreatTier.LEGENDARY, SoulreaperRules.MINIMUM_SOUL_TIER,
                "The tier floor moved");
    }

    @Test
    @DisplayName("the execute is still a true execute and the hand fix did not go near it")
    void executeIsUntouched() throws Exception {
        String source = javaSource(ITEM_SOURCE);

        assertTrue(source.contains("EXECUTED_TEXT"),
                "The Executed notice is gone from the weapon");
        assertFalse(source.contains("executeDamage") || source.contains("EXECUTE_DAMAGE"),
                "An execute damage value appeared. The execute is a kill, not a damage instance -- there is no "
                        + "amount to cap because no amount is dealt");
        assertFalse(source.contains("MAX_EXECUTE"),
                "An execute damage cap appeared");

        // SoulreaperEvents does now execute, from three hooks -- that is the fix for "execute only sometimes",
        // because the old single check in hurtEnemy was unreachable on every swing vanilla's hurt() rejected. What
        // must stay true is the boundary this test was written to defend: the DEATH hook is not one of them. A
        // death hook that also executed would be a second entry into the kill path from inside a kill.
        String onDeath = method(javaSource(EVENTS_SOURCE), "public static void onDeath(");
        assertFalse(onDeath.contains("tryExecute("),
                "onDeath started executing. Souls are kill credit and the execute is a threshold; neither is a "
                        + "condition of the other, and executing from inside LivingDeathEvent would re-enter the "
                        + "kill path");
        assertFalse(onDeath.contains("setHealth(0f)") || onDeath.contains(".die("),
                "onDeath started killing things directly");
        assertFalse(onDeath.contains("isExecuted") || onDeath.contains("KEY_EXECUTED"),
                "The soul grant started reading the executed flag. The specification is explicit that a soul "
                        + "must not require the target to have been executed");
    }

    /** The body of {@code signature}, from the signature to the first closing brace at method indentation. */
    private static String method(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue(start > 0, "No such method: " + signature);
        int end = source.indexOf("\n    }", start);
        assertTrue(end > start, "Unterminated method: " + signature);
        return source.substring(start, end);
    }

    private static String javaSource(String relativePath) throws Exception {
        Path file = Path.of("src", "main", "java").resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "Missing source file: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
