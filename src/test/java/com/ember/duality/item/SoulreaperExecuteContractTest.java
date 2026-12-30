package com.ember.duality.item;

import com.ember.duality.threat.ThreatTier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Soulreaper's execute, its soul economy, and the one notice it sends.
 *
 * <p>Every assertion here calls {@link SoulreaperRules} rather than reading source text, which is the whole
 * reason that class exists: an item class cannot be class-initialised in a plain JUnit run, so the arithmetic
 * that decides whether a boss lives or dies was moved somewhere a test can execute it. The three checks that do
 * read source are at the bottom and are labelled as such -- they guard the shape of the wiring, not its results,
 * and there is a behavioural test beside each of them.
 *
 * <p>The threshold table is asserted row by row rather than by reproducing the formula, because a test that
 * recomputes {@code 0.05 + 0.005 * souls} would reproduce the float error that made the specified table wrong in
 * the first place and would pass against a broken implementation.
 */
class SoulreaperExecuteContractTest {

    // ------------------------------------------------------------------
    // Test doubles
    // ------------------------------------------------------------------

    /** The victim's one-shot flag, as an entity's persistent data would hold it. */
    private static final class Victim implements SoulreaperRules.VictimState {
        private boolean executed;

        @Override
        public boolean isExecuted() {
            return executed;
        }

        @Override
        public void markExecuted() {
            executed = true;
        }
    }

    /** Records what an execute did, in the order it did it. */
    private static final class Sink implements SoulreaperRules.ExecuteSink {
        private final List<String> calls = new ArrayList<>();

        @Override
        public void announce() {
            calls.add("announce");
        }

        @Override
        public void kill() {
            calls.add("kill");
        }

        int announces() {
            return (int) calls.stream().filter("announce"::equals).count();
        }

        int kills() {
            return (int) calls.stream().filter("kill"::equals).count();
        }
    }

    /** A weapon's soul count, standing in for the tag {@code SoulreaperItem} keeps it in. */
    private static final class Blade {
        private int souls;

        /** Exactly what {@code SoulreaperEvents} does on a qualifying death. */
        void onDeath(ThreatTier tier, boolean holdsSoulreaper, Victim corpse) {
            if (!SoulreaperRules.grantsSoul(tier, holdsSoulreaper, corpse.isExecuted())) {
                return;
            }
            corpse.markExecuted();
            souls = SoulreaperRules.gainSoul(souls);
        }
    }

    /** The credited-corpse flag reuses {@link Victim}: one boolean, written before the grant. */
    private static Victim corpse() {
        return new Victim();
    }

    // ------------------------------------------------------------------
    // Cases 1-4: the threshold table
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("The threshold table")
    class Table {

        @Test
        @DisplayName("(1) No souls opens Reap at 5% of the target's health")
        void zeroSouls() {
            assertEquals(50, SoulreaperRules.thresholdPermille(0));
            assertEquals(0.05f, SoulreaperRules.threshold(0), 0.0f);
            assertEquals("5", SoulreaperRules.thresholdPercent(0));
        }

        @Test
        @DisplayName("(2) One soul opens Reap at 5.5%")
        void oneSoul() {
            assertEquals(55, SoulreaperRules.thresholdPermille(1));
            assertEquals(0.055f, SoulreaperRules.threshold(1), 0.0f);
            assertEquals("5.5", SoulreaperRules.thresholdPercent(1));
        }

        @Test
        @DisplayName("(3) Five souls open Reap at 7.5%")
        void fiveSouls() {
            assertEquals(75, SoulreaperRules.thresholdPermille(5));
            assertEquals(0.075f, SoulreaperRules.threshold(5), 0.0f);
            assertEquals("7.5", SoulreaperRules.thresholdPercent(5));
        }

        @Test
        @DisplayName("(4) Ten souls open Reap at 10%, and nothing opens it further")
        void tenSouls() {
            assertEquals(100, SoulreaperRules.thresholdPermille(10));
            assertEquals(0.10f, SoulreaperRules.threshold(10), 0.0f);
            assertEquals("10", SoulreaperRules.thresholdPercent(10));
            assertEquals(SoulreaperRules.MAX_PERMILLE, SoulreaperRules.thresholdPermille(10));
        }

        @Test
        @DisplayName("Every row of the specified table lands exactly, half a point at a time")
        void wholeTableIsExact() {
            int[] expected = {50, 55, 60, 65, 70, 75, 80, 85, 90, 95, 100};
            for (int souls = 0; souls <= SoulreaperRules.MAX_SOULS; souls++) {
                assertEquals(expected[souls], SoulreaperRules.thresholdPermille(souls),
                        souls + " souls should open Reap at " + expected[souls] / 10.0 + "%");
            }
        }

        @Test
        @DisplayName("A target standing on exactly the threshold dies, at every row")
        void everyRowExecutesOnItsOwnBoundary() {
            // The row that a float threshold gets wrong. 0.05f + 0.005f * 5 is 0.074999996, so a target on
            // exactly 7.5% of its health computes as above the threshold and survives an execute it is
            // standing on. Asserted for all eleven rows because the error is not unique to the fifth.
            float maxHealth = 200f;
            for (int souls = 0; souls <= SoulreaperRules.MAX_SOULS; souls++) {
                float onThreshold = maxHealth * SoulreaperRules.thresholdPermille(souls) / 1000f;
                assertTrue(SoulreaperRules.isExecutable(onThreshold, maxHealth, souls),
                        souls + " souls: a target on exactly " + onThreshold + " of " + maxHealth
                                + " must be executable");
            }
        }
    }

    // ------------------------------------------------------------------
    // Case 5: the cap
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("The soul cap")
    class Cap {

        @Test
        @DisplayName("(5) An eleventh soul does not become an eleventh stack")
        void eleventhSoulIsNotBanked() {
            int souls = 0;
            for (int kill = 0; kill < 10; kill++) {
                souls = SoulreaperRules.gainSoul(souls);
            }
            assertEquals(10, souls);

            int eleventh = SoulreaperRules.gainSoul(souls);
            assertEquals(10, eleventh, "An eleventh Legendary kill must not create an eleventh stack");
            assertEquals(100, SoulreaperRules.thresholdPermille(eleventh),
                    "And it must not widen the threshold past 10%");
        }

        @Test
        @DisplayName("Twenty kills in a row still leave ten souls and a 10% threshold")
        void repeatedKillsSaturate() {
            int souls = 0;
            for (int kill = 0; kill < 20; kill++) {
                souls = SoulreaperRules.gainSoul(souls);
            }
            assertEquals(SoulreaperRules.MAX_SOULS, souls);
            assertEquals(SoulreaperRules.MAX_PERMILLE, SoulreaperRules.thresholdPermille(souls));
        }

        @Test
        @DisplayName("A tag edited past the cap reads back at the cap rather than above it")
        void hostileTagIsClamped() {
            assertEquals(10, SoulreaperRules.clampSouls(400));
            assertEquals(0, SoulreaperRules.clampSouls(-7));
            assertEquals(100, SoulreaperRules.thresholdPermille(400),
                    "A hand-edited soul count must not buy a threshold the table does not have");
            assertEquals(50, SoulreaperRules.thresholdPermille(-7));
        }
    }

    // ------------------------------------------------------------------
    // Cases 6-12: who pays a soul
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Soul acquisition")
    class Souls {

        @Test
        @DisplayName("(6) A Legendary boss kill grants exactly one soul")
        void legendaryBossPaysOne() {
            Blade blade = new Blade();
            blade.onDeath(ThreatTier.LEGENDARY, true, corpse());
            assertEquals(1, blade.souls);
        }

        @Test
        @DisplayName("(7) A Godlike boss kill grants exactly one soul")
        void godlikeBossPaysOne() {
            Blade blade = new Blade();
            blade.onDeath(ThreatTier.GODLIKE, true, corpse());
            assertEquals(1, blade.souls);
        }

        @Test
        @DisplayName("(8) An Epic boss grants none")
        void epicBossPaysNothing() {
            Blade blade = new Blade();
            blade.onDeath(ThreatTier.EPIC, true, corpse());
            assertEquals(0, blade.souls, "Epic is below the Legendary floor and must pay nothing");
        }

        @Test
        @DisplayName("(9) An ordinary mob grants none")
        void ordinaryMobPaysNothing() {
            Blade blade = new Blade();
            blade.onDeath(ThreatTier.COMMON, true, corpse());
            assertEquals(0, blade.souls);
        }

        @Test
        @DisplayName("(10) The threat tier is the whole gate: Legendary and Godlike pay, wherever they came from")
        void tierIsTheWholeGate() {
            // This used to assert the opposite, and the assertion was the bug. There was a fourth gate,
            // BossAPI.isBoss, meant to stop an elite that had rolled Legendary rarity from paying. It resolved
            // to BossRegistry.byEntityType, which the two-argument register fills at exactly three call sites --
            // Ender Dragon, Warden, Wither -- so no content-defined boss was ever isBoss, and since
            // ThreatRegistry.PREDEFINED rates those same three Legendary and nothing calls ThreatRegistry.register,
            // GODLIKE could not pay at all. The specified rule is a tier rule, so the tier is the whole of it. If
            // elite rarity ever needs excluding, it belongs in ThreatAPI.getTier -- the thing that decides the
            // tier -- and not in a second registry consulted beside it.
            Blade legendary = new Blade();
            legendary.onDeath(ThreatTier.LEGENDARY, true, corpse());
            assertEquals(1, legendary.souls, "Legendary pays, whatever registry the target came from");

            Blade godlike = new Blade();
            godlike.onDeath(ThreatTier.GODLIKE, true, corpse());
            assertEquals(1, godlike.souls, "and Godlike has to be reachable at all, which it was not");
        }

        @Test
        @DisplayName("(11) A Legendary boss another player finished grants none")
        void someoneElsesKillPaysNothing() {
            Blade blade = new Blade();
            blade.onDeath(ThreatTier.LEGENDARY, false, corpse());
            assertEquals(0, blade.souls,
                    "The soul belongs to the wielder who landed the killing blow, not to a bystander");
        }

        @Test
        @DisplayName("(12) A death hook that fires twice pays once")
        void duplicateDeathEventPaysOnce() {
            Blade blade = new Blade();
            Victim corpse = corpse();

            blade.onDeath(ThreatTier.LEGENDARY, true, corpse);
            blade.onDeath(ThreatTier.LEGENDARY, true, corpse);
            blade.onDeath(ThreatTier.LEGENDARY, true, corpse);

            assertEquals(1, blade.souls, "One death is one soul, however many times the hook fires");
        }

        @Test
        @DisplayName("A second wielder cannot bank a corpse the first already spent")
        void oneCorpsePaysOneWielder() {
            Victim corpse = corpse();
            Blade first = new Blade();
            Blade second = new Blade();

            first.onDeath(ThreatTier.GODLIKE, true, corpse);
            second.onDeath(ThreatTier.GODLIKE, true, corpse);

            assertEquals(1, first.souls);
            assertEquals(0, second.souls, "The flag is on the corpse, so the corpse is what is spent");
        }

        @Test
        @DisplayName("Every tier at or above Legendary pays, and every tier below it does not")
        void tierFloorIsExactlyLegendary() {
            for (ThreatTier tier : ThreatTier.values()) {
                boolean pays = SoulreaperRules.grantsSoul(tier, true, false);
                assertEquals(tier.isAtLeast(ThreatTier.LEGENDARY), pays,
                        tier + " pays " + pays + ", which disagrees with the Legendary floor");
            }
            assertSame(ThreatTier.LEGENDARY, SoulreaperRules.MINIMUM_SOUL_TIER);
        }

        @Test
        @DisplayName("A missing tier pays nothing rather than throwing")
        void nullTierPaysNothing() {
            assertFalse(SoulreaperRules.grantsSoul(null, true, false));
        }
    }

    // ------------------------------------------------------------------
    // Cases 13-17: the execute itself
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("The execute")
    class Execute {

        @Test
        @DisplayName("(13) A target above the threshold survives, and is not touched at all")
        void aboveThresholdSurvives() {
            Victim victim = new Victim();
            Sink sink = new Sink();

            // 20% of 100, against a 5% window.
            boolean executed = SoulreaperRules.tryExecute(victim, true, 20f, 100f, 0, sink);

            assertFalse(executed);
            assertEquals(0, sink.kills(), "A target above the window must not be killed");
            assertEquals(0, sink.announces(), "And must not be announced as executed");
            assertFalse(victim.isExecuted());
        }

        @Test
        @DisplayName("(13b) Ten percent survives a five percent window, and dies to a ten percent one")
        void thresholdIsWhatDecides() {
            assertFalse(SoulreaperRules.isExecutable(10f, 100f, 0),
                    "10% of health is outside a 5% window");
            assertTrue(SoulreaperRules.isExecutable(10f, 100f, SoulreaperRules.MAX_SOULS),
                    "and inside a 10% one, which is what ten souls bought");
        }

        @Test
        @DisplayName("(14) A target exactly on the threshold is executed")
        void onThresholdExecutes() {
            Victim victim = new Victim();
            Sink sink = new Sink();

            // Exactly 7.5 of 100 at five souls: the row a float threshold lets live.
            boolean executed = SoulreaperRules.tryExecute(victim, true, 7.5f, 100f, 5, sink);

            assertTrue(executed);
            assertEquals(1, sink.kills());
            assertTrue(victim.isExecuted());
        }

        @Test
        @DisplayName("(15) A target below the threshold is executed")
        void belowThresholdExecutes() {
            for (float health : new float[]{7.4f, 5f, 1f, 0.5f, 0.01f}) {
                Victim victim = new Victim();
                Sink sink = new Sink();
                assertTrue(SoulreaperRules.tryExecute(victim, true, health, 100f, 5, sink),
                        health + " of 100 is inside a 7.5% window and must be executed");
                assertEquals(1, sink.kills());
            }
        }

        @Test
        @DisplayName("(16) The check reads current health, not maximum health")
        void readsCurrentHealth() {
            // The same target twice: one full, one nearly dead, identical maximum. If the numerator were the
            // maximum, both would read the same and a full-health boss would be executable on the first swing.
            assertFalse(SoulreaperRules.isExecutable(500f, 500f, SoulreaperRules.MAX_SOULS),
                    "A boss at full health must never be executable");
            assertTrue(SoulreaperRules.isExecutable(20f, 500f, 0),
                    "The same boss on 20 of 500 is inside a 5% window");

            // And the fraction is of the target's own pool, so a large pool enters the window at a large
            // absolute number rather than at a fixed one.
            assertTrue(SoulreaperRules.isExecutable(49f, 1000f, 0),
                    "5% of a 1000-health boss is 50, so 49 is inside the window");
            assertFalse(SoulreaperRules.isExecutable(49f, 100f, 0),
                    "and 49 of a 100-health target is nowhere near it");
        }

        @Test
        @DisplayName("(16b) A dead or unhealthed target is not executed a second time")
        void nothingToExecute() {
            Sink sink = new Sink();
            assertFalse(SoulreaperRules.tryExecute(new Victim(), false, 1f, 100f, 10, sink),
                    "A target the swing already killed has no execute left in it");
            assertFalse(SoulreaperRules.tryExecute(new Victim(), true, 0f, 100f, 10, sink),
                    "Zero health is a death, not an execute");
            assertFalse(SoulreaperRules.tryExecute(new Victim(), true, 5f, 0f, 10, sink),
                    "A target with no maximum health has no fraction to read");
            assertEquals(0, sink.kills());
            assertEquals(0, sink.announces());
        }

        @Test
        @DisplayName("(17) Nothing happens to a target above the threshold -- there is no partial effect")
        void noPreThresholdEffect() {
            // The behavioural statement of "no bonus damage below the buff". The sink is the entire channel
            // through which Soulreaper can affect a target -- it has exactly two operations, announce and kill,
            // and neither is a damage instance -- so a swing that touches it zero times is a swing that did
            // nothing but its own base damage.
            for (int souls = 0; souls <= SoulreaperRules.MAX_SOULS; souls++) {
                float justAbove = 100f * (SoulreaperRules.thresholdPermille(souls) + 1) / 1000f;
                Sink sink = new Sink();
                Victim victim = new Victim();

                assertFalse(SoulreaperRules.tryExecute(victim, true, justAbove, 100f, souls, sink),
                        souls + " souls: " + justAbove + " of 100 is outside the window");
                assertEquals(0, sink.announces() + sink.kills(),
                        souls + " souls: a target outside the window must be left entirely alone");
            }
        }

        @Test
        @DisplayName("The outcome names which of the three things happened")
        void outcomeIsExplicit() {
            assertSame(SoulreaperRules.Outcome.EXECUTE,
                    SoulreaperRules.evaluate(true, false, 5f, 100f, 0));
            assertSame(SoulreaperRules.Outcome.ABOVE_THRESHOLD,
                    SoulreaperRules.evaluate(true, false, 50f, 100f, 0));
            assertSame(SoulreaperRules.Outcome.NO_TARGET,
                    SoulreaperRules.evaluate(false, false, 5f, 100f, 0));
            assertSame(SoulreaperRules.Outcome.NO_TARGET,
                    SoulreaperRules.evaluate(true, true, 5f, 100f, 0));
        }
    }

    // ------------------------------------------------------------------
    // The "Executed" notice
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("The Executed notice")
    class Notice {

        @Test
        @DisplayName("One execute sends exactly one notice, and sends it before the kill")
        void announcedOnceInOrder() {
            Victim victim = new Victim();
            Sink sink = new Sink();

            assertTrue(SoulreaperRules.tryExecute(victim, true, 3f, 100f, 0, sink));

            assertEquals(1, sink.announces(), "Exactly one \"Executed\" per execute");
            assertEquals(List.of("announce", "kill"), sink.calls,
                    "The notice goes out before the kill, so it is positioned on a live entity");
        }

        @Test
        @DisplayName("A hook that fires three times on one target still sends one notice")
        void duplicateHitsAnnounceOnce() {
            Victim victim = new Victim();
            Sink sink = new Sink();

            for (int hit = 0; hit < 3; hit++) {
                SoulreaperRules.tryExecute(victim, true, 3f, 100f, 0, sink);
            }

            assertEquals(1, sink.announces(), "\"Executed\" must not stack up on one death");
            assertEquals(1, sink.kills());
        }

        @Test
        @DisplayName("An execute that re-enters from inside the kill still sends one notice")
        void reentrantKillAnnouncesOnce() {
            // Killing an entity fires LivingDeathEvent, which this mod listens to in several places, at least
            // one of which puts damage back out. If the executed flag were written after the sink rather than
            // before it, this is the path that would send a second "Executed" for one death.
            Victim victim = new Victim();
            Sink sink = new Sink();

            SoulreaperRules.ExecuteSink reentrant = new SoulreaperRules.ExecuteSink() {
                @Override
                public void announce() {
                    sink.announce();
                }

                @Override
                public void kill() {
                    sink.kill();
                    SoulreaperRules.tryExecute(victim, true, 3f, 100f, 0, this);
                }
            };

            assertTrue(SoulreaperRules.tryExecute(victim, true, 3f, 100f, 0, reentrant));

            assertEquals(1, sink.announces(), "Re-entry must not produce a second notice");
            assertEquals(1, sink.kills(), "or a second kill");
        }

        @Test
        @DisplayName("A target above the threshold is never announced")
        void survivorIsNotAnnounced() {
            Sink sink = new Sink();
            SoulreaperRules.tryExecute(new Victim(), true, 80f, 100f, 10, sink);
            assertEquals(0, sink.announces(), "\"Executed\" on a survivor would be a lie on screen");
        }
    }

    // ------------------------------------------------------------------
    // Wiring. Shape, not results -- each of these has a behavioural test above it.
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Wiring")
    class Wiring {

        @Test
        @DisplayName("The execute is a kill, not a damage instance")
        void executeIsNotDamage() throws IOException {
            String item = source("item/SoulreaperItem.java");

            // The behavioural half is noPreThresholdEffect above: nothing reaches the target outside the
            // window. This is the other half, and it cannot be reached behaviourally without a server --
            // that inside the window the weapon kills rather than dealing a large amount. A damage instance
            // would be answered by absorption, Resistance or a totem, and an execute anything can survive is
            // not an execute.
            assertTrue(item.contains("target.setHealth(0f);"),
                    "Soulreaper's execute must take the target's health to zero directly");
            assertTrue(item.contains("target.die("),
                    "and then run the ordinary death pipeline, so drops and experience still happen");

            // v3.0.0 totem safety: targets holding a Totem of Undying route through lethal damage
            // so death protection triggers rather than being bypassed by setHealth(0).
            assertTrue(item.contains("if (holdsTotem(target))"),
                    "Soulreaper must guard Totem-holding targets so death protection fires");
            assertTrue(item.contains("DualityDamageTypes.through(target, player.damageSources().playerAttack(player), lethal);"),
                    "Totem-holding targets must route through lethal playerAttack damage");
            assertFalse(item.contains(".hurt("),
                    "and must not route directly through hurt(), which absorption and Resistance both answer");
        }

        @Test
        @DisplayName("The notice is sent from the server, through the combat feedback channel")
        void noticeIsServerAuthoritative() throws IOException {
            String item = source("item/SoulreaperItem.java");

            assertTrue(item.contains("EXECUTED_TEXT = \"Executed\""),
                    "The notice reads \"Executed\"");
            assertTrue(item.contains("CombatFeedbackManager.broadcastCombatPopup("),
                    "and goes out through the existing combat-text channel rather than a new renderer");
            assertTrue(item.contains("CombatFeedbackManager.PopupType.EXECUTE"),
                    "tagged as an execute, so the client draws only this");
            assertTrue(item.contains("instanceof ServerPlayer player"),
                    "and only ever from a server-side wielder");
        }

        @Test
        @DisplayName("EXECUTE is the last popup type, because the ordinal goes on the wire")
        void popupOrdinalIsStable() throws IOException {
            String manager = source("element/combat/CombatFeedbackManager.java");
            int execute = manager.indexOf("EXECUTE");
            int damage = manager.indexOf("DAMAGE");
            int critical = manager.indexOf("CRITICAL");
            int reaction = manager.indexOf("REACTION");

            assertTrue(damage < critical && critical < reaction && reaction < execute,
                    "PopupType is serialised as an ordinal, so EXECUTE has to stay after the three that "
                            + "shipped before it -- inserting it anywhere else renumbers them silently");
        }

        @Test
        @DisplayName("Souls live on the weapon, and the death hook is the only thing that grants them")
        void soulsAreOnTheWeapon() throws IOException {
            String item = source("item/SoulreaperItem.java");
            String events = source("item/SoulreaperEvents.java");

            assertTrue(item.contains("KEY_SOULS = \"duality_soulreaper_souls\""),
                    "Souls are a tag on the stack, so the blade carries its own history");
            assertTrue(item.contains("Mth.clamp(tag.getInt(KEY_SOULS), 0, MAX_SOULS)"),
                    "clamped on read, so a hand-edited tag cannot exceed the cap");
            assertTrue(item.contains("Mth.clamp(souls, 0, MAX_SOULS)"),
                    "and on write");

            assertTrue(events.contains("SoulreaperRules.grantsSoul("),
                    "The three gates are the tested ones, not a fresh chain of ifs");
            assertFalse(events.contains("import com.ember.duality.boss.BossAPI;"),
                    "The boss gate is back: it resolved to BossRegistry.byEntityType, which is populated for "
                            + "three entity types, so it excluded every content-defined boss and left GODLIKE "
                            + "unreachable");
            assertTrue(events.contains("event.getSource().getEntity() instanceof ServerPlayer player"),
                    "Souls follow the killing blow, so they are read off the damage source");
            assertTrue(events.contains("ThreatAPI.getTier(victim)"),
                    "and the tier is resolved by ThreatAPI, which survives the death that BossAPI's live "
                            + "encounter context does not");
            assertTrue(events.indexOf("data.putBoolean(KEY_CREDITED, true)")
                            < events.indexOf("SoulreaperItem.addSoul(weapon)"),
                    "The corpse is marked spent before the soul is banked, not after");
        }

        private String source(String relative) throws IOException {
            Path path = Path.of("src", "main", "java", "com", "ember", "duality").resolve(relative);
            assertTrue(Files.isRegularFile(path), "No such file: " + path.toAbsolutePath());
            return Files.readString(path, StandardCharsets.UTF_8);
        }
    }
}
