package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.executor.AbyssalDecayReaction;
import com.ember.duality.element.reaction.executor.AshenBlightReaction;
import com.ember.duality.element.reaction.executor.AuroraReaction;
import com.ember.duality.element.reaction.executor.BlightReaction;
import com.ember.duality.element.reaction.executor.BloomReaction;
import com.ember.duality.element.reaction.executor.BurningReaction;
import com.ember.duality.element.reaction.executor.CleanseReaction;
import com.ember.duality.element.reaction.executor.CollapseReaction;
import com.ember.duality.element.reaction.executor.EclipseReaction;
import com.ember.duality.element.reaction.executor.ElectroChargedReaction;
import com.ember.duality.element.reaction.executor.FirestormReaction;
import com.ember.duality.element.reaction.executor.FrozenReaction;
import com.ember.duality.element.reaction.executor.FrostSporeReaction;
import com.ember.duality.element.reaction.executor.GalvanicGrowthReaction;
import com.ember.duality.element.reaction.executor.HoarfrostCurseReaction;
import com.ember.duality.element.reaction.executor.MagmaReaction;
import com.ember.duality.element.reaction.executor.MagnetizeReaction;
import com.ember.duality.element.reaction.executor.MeltReaction;
import com.ember.duality.element.reaction.executor.MudslideReaction;
import com.ember.duality.element.reaction.executor.OverchargeReaction;
import com.ember.duality.element.reaction.executor.OvergrowthReaction;
import com.ember.duality.element.reaction.executor.PollenBurstReaction;
import com.ember.duality.element.reaction.executor.PrismReaction;
import com.ember.duality.element.reaction.executor.PurifyReaction;
import com.ember.duality.element.reaction.executor.RadiantGaleReaction;
import com.ember.duality.element.reaction.executor.RimeGaleReaction;
import com.ember.duality.element.reaction.executor.SanctumReaction;
import com.ember.duality.element.reaction.executor.SandstormReaction;
import com.ember.duality.element.reaction.executor.ShatterReaction;
import com.ember.duality.element.reaction.executor.SquallReaction;
import com.ember.duality.element.reaction.executor.SteamReaction;
import com.ember.duality.element.reaction.executor.StormCellReaction;
import com.ember.duality.element.reaction.executor.SuperconductorReaction;
import com.ember.duality.element.reaction.executor.UmbralMawReaction;
import com.ember.duality.element.reaction.executor.VerdanceReaction;
import com.ember.duality.element.reaction.executor.VoidCurrentReaction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The reaction damage table, as one authoritative list.
 *
 * <p><b>Why the pass happened.</b> Reaction damage was doing the work the player's spell or weapon
 * is supposed to do. A diamond sword swings for 7; Collapse and Eclipse each landed 12 on top of
 * whatever the hit that triggered them already dealt, and half the table sat at or above a sword
 * swing. Combat resolved in bursts decided by which pair of auras happened to collide, and the
 * damage numbers of the actual attack barely mattered. The pass lowers burst so that reactions
 * supplement a rotation rather than replace it - identity, utility and duration are all untouched.
 *
 * <p><b>What is preserved.</b> Relative order. Every reaction that was weaker than another before
 * the pass is still weaker or equal after it, with exactly two documented exceptions, both listed
 * in {@link #theRankingSurvivesExceptWhereItWasDeliberatelyBroken()}.
 *
 * <p><b>The two exceptions.</b> Melt was carved out of the pass by explicit design decision and
 * keeps its 6.0 - so it now outranks the five reactions it used to sit below, and ties the two
 * ultimates. Cleanse dropped to zero because it is supportive and its damage was a bug; see
 * {@code CleanseReactionTest}. Both are asserted here rather than excused in prose, so neither can
 * quietly become something else.
 *
 * <p>This suite is the single place the figures live. The per-reaction suites
 * ({@code DualityReactionSemanticsCompleteTest}, {@code DualityReactionGameplayContractTest}) still
 * assert their own reaction's number, and {@code ReactionAlignmentTaxonomyTest} still asserts the
 * resonance and conflict bands; those are deliberate duplication of a few figures, but the table
 * below is the one that has to be edited to change the balance.
 */
class ReactionDamageBalanceTest {

    /** The hardest single hit any reaction may land, and what it is measured against. */
    private static final float CEILING = 6.0f;
    private static final float DIAMOND_SWORD = 7.0f;

    /**
     * One row of the damage table.
     *
     * @param before the direct damage this reaction dealt before the balance pass
     * @param after  the direct damage it deals now
     */
    record Row(String id, ResourceLocation primary, ResourceLocation secondary,
               ReactionExecutor executor, float before, float after) {}

    /** All 36 reactions, ordered by their pre-pass damage so the ranking reads off the page. */
    private static final List<Row> TABLE = List.of(
            // --- No direct damage before or after -------------------------------
            new Row("frozen", ElementIds.WATER, ElementIds.ICE, FrozenReaction.INSTANCE, 0.0f, 0.0f),
            new Row("bloom", ElementIds.WATER, ElementIds.NATURE, BloomReaction.INSTANCE, 0.0f, 0.0f),

            // --- Wind-row gales: control-shaped, shipped after the pass ---------
            // before == after == 0.0 because they never had a pre-pass figure; they
            // joined the table already shaped as control rather than burst.
            new Row("squall", ElementIds.WATER, ElementIds.WIND, SquallReaction.INSTANCE, 0.0f, 0.0f),
            new Row("rime_gale", ElementIds.ICE, ElementIds.WIND, RimeGaleReaction.INSTANCE, 0.0f, 0.0f),
            new Row("radiant_gale", ElementIds.LIGHT, ElementIds.WIND, RadiantGaleReaction.INSTANCE, 0.0f, 0.0f),
            new Row("umbral_maw", ElementIds.DARKNESS, ElementIds.WIND, UmbralMawReaction.INSTANCE, 0.0f, 0.0f),
            new Row("pollen_burst", ElementIds.NATURE, ElementIds.WIND, PollenBurstReaction.INSTANCE, 0.0f, 0.0f),
            new Row("storm_cell", ElementIds.LIGHTNING, ElementIds.WIND, StormCellReaction.INSTANCE, 0.0f, 0.0f),

            // --- Control quartet: state-shaped, shipped after the pass ----------
            // Same reasoning as the gales: no pre-pass figure, no direct figure. Their
            // payoffs are wither drips, a root, a curse and a mud-slow, pinned by
            // controlQuartetDripsStaySmall below rather than by this table's float column.
            new Row("ashen_blight", ElementIds.DARKNESS, ElementIds.FIRE, AshenBlightReaction.INSTANCE, 0.0f, 0.0f),
            new Row("hoarfrost_curse", ElementIds.DARKNESS, ElementIds.ICE, HoarfrostCurseReaction.INSTANCE, 0.0f, 0.0f),
            new Row("overgrowth", ElementIds.EARTH, ElementIds.NATURE, OvergrowthReaction.INSTANCE, 0.0f, 0.0f),
            new Row("mudslide", ElementIds.EARTH, ElementIds.WATER, MudslideReaction.INSTANCE, 0.0f, 0.0f),

            // --- Matrix-closing quartet: shipped after the pass -----------------
            // Prism and Frost Spore are pure setup/spread (0.0). Superconductor and Galvanic
            // Growth sit at the chip floor - their conditional payoffs (the frozen double, the
            // chain zap) are pinned from source by superconductorDoublesAgainstTheFrozenState
            // below and by MatrixClosingQuartetTest.
            new Row("prism", ElementIds.ICE, ElementIds.LIGHT, PrismReaction.INSTANCE, 0.0f, 0.0f),
            new Row("frost_spore", ElementIds.ICE, ElementIds.NATURE, FrostSporeReaction.INSTANCE, 0.0f, 0.0f),
            new Row("superconductor", ElementIds.ICE, ElementIds.LIGHTNING, SuperconductorReaction.INSTANCE, 2.0f, 2.0f),
            new Row("galvanic_growth", ElementIds.LIGHTNING, ElementIds.NATURE, GalvanicGrowthReaction.INSTANCE, 2.0f, 2.0f),

            // --- Sandstorm: the wind row's one chip, at the floor of the band ---
            new Row("sandstorm", ElementIds.EARTH, ElementIds.WIND, SandstormReaction.INSTANCE, 2.0f, 2.0f),

            // --- Support / sustain tier: 3.0 -> 2.0 -----------------------------
            new Row("sanctum", ElementIds.LIGHT, ElementIds.EARTH, SanctumReaction.INSTANCE, 3.0f, 2.0f),
            new Row("verdance", ElementIds.LIGHT, ElementIds.NATURE, VerdanceReaction.INSTANCE, 3.0f, 2.0f),

            // --- Light tier: 4.0 -> 2.5 ----------------------------------------
            new Row("steam", ElementIds.FIRE, ElementIds.WATER, SteamReaction.INSTANCE, 4.0f, 2.5f),
            new Row("magnetize", ElementIds.LIGHTNING, ElementIds.EARTH, MagnetizeReaction.INSTANCE, 4.0f, 2.5f),
            new Row("burning", ElementIds.FIRE, ElementIds.NATURE, BurningReaction.INSTANCE, 4.0f, 2.5f),

            // --- The supportive exception: was 4.0, now none --------------------
            new Row("cleanse", ElementIds.LIGHT, ElementIds.WATER, CleanseReaction.INSTANCE, 4.0f, 0.0f),

            // --- Standard tier: 5.0 -> 3.0 -------------------------------------
            new Row("aurora", ElementIds.LIGHT, ElementIds.LIGHTNING, AuroraReaction.INSTANCE, 5.0f, 3.0f),
            new Row("electro_charged", ElementIds.WATER, ElementIds.LIGHTNING, ElectroChargedReaction.INSTANCE, 5.0f, 3.0f),
            new Row("firestorm", ElementIds.FIRE, ElementIds.WIND, FirestormReaction.INSTANCE, 5.0f, 3.0f),

            // --- The amplifier exception: carved out of the pass ----------------
            new Row("melt", ElementIds.FIRE, ElementIds.ICE, MeltReaction.INSTANCE, 6.0f, 6.0f),

            // --- Heavy tier: 6.0 -> 3.5 ----------------------------------------
            new Row("purify", ElementIds.LIGHT, ElementIds.FIRE, PurifyReaction.INSTANCE, 6.0f, 3.5f),
            new Row("blight", ElementIds.DARKNESS, ElementIds.NATURE, BlightReaction.INSTANCE, 6.0f, 3.5f),

            // --- Strong tier: 7.0 -> 4.0 ---------------------------------------
            new Row("magma", ElementIds.FIRE, ElementIds.EARTH, MagmaReaction.INSTANCE, 7.0f, 4.0f),
            new Row("abyssal_decay", ElementIds.DARKNESS, ElementIds.WATER, AbyssalDecayReaction.INSTANCE, 7.0f, 4.0f),
            new Row("void_current", ElementIds.DARKNESS, ElementIds.LIGHTNING, VoidCurrentReaction.INSTANCE, 7.0f, 4.0f),

            // --- Signature tier ------------------------------------------------
            new Row("overcharge", ElementIds.LIGHTNING, ElementIds.FIRE, OverchargeReaction.INSTANCE, 8.0f, 4.5f),
            new Row("shatter", ElementIds.ICE, ElementIds.EARTH, ShatterReaction.INSTANCE, 9.0f, 5.0f),

            // --- Ultimate tier: 12.0 -> 6.0 ------------------------------------
            new Row("collapse", ElementIds.DARKNESS, ElementIds.EARTH, CollapseReaction.INSTANCE, 12.0f, 6.0f),
            new Row("eclipse", ElementIds.LIGHT, ElementIds.DARKNESS, EclipseReaction.INSTANCE, 12.0f, 6.0f)
    );

    /**
     * The two reactions whose post-pass rank is deliberately not their pre-pass rank. Naming them
     * here is what keeps {@link #theRankingSurvivesExceptWhereItWasDeliberatelyBroken()} a real
     * assertion: any third reaction that reorders itself fails, because it is not on this list.
     */
    private static final Set<String> RANK_EXCEPTIONS = Set.of("melt", "cleanse");

    // ------------------------------------------------------------------
    // The table itself
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Every reaction deals exactly its balanced damage")
    void everyReactionDealsItsBalancedDamage() {
        for (Row row : TABLE) {
            assertEquals(row.after(), damageOf(row), 0.001f,
                    row.id() + " deals the wrong direct damage. This table is the balance decision: "
                            + "if the change was intended, update the row, and update the per-reaction "
                            + "suite that also pins it.");
        }
    }

    @Test
    @DisplayName("The table covers all 36 reactions, once each")
    void theTableIsComplete() {
        // 36 is the shipped reaction count, also pinned against the JSON directory by
        // ReactionAlignmentTaxonomyTest, whose own copy of the number is private to it.
        assertEquals(36, TABLE.size(),
                "the balance table has drifted from the shipped reaction count, so some reaction's "
                        + "damage is unowned by any assertion");
        assertEquals(TABLE.size(), TABLE.stream().map(Row::id).distinct().count(),
                "a reaction appears twice in the balance table");
    }

    @Test
    @DisplayName("Order of application does not change the damage")
    void reverseOrderDealsTheSameDamage() {
        for (Row row : TABLE) {
            float forward = damageOf(row.executor(), row.primary(), row.secondary());
            float reverse = damageOf(row.executor(), row.secondary(), row.primary());
            assertEquals(forward, reverse, 0.001f,
                    row.id() + " deals different damage depending on which aura landed first. Every "
                            + "shipped reaction declares allowReverseOrder, so both orders reach the "
                            + "same executor and must cost the target the same.");
        }
    }

    // ------------------------------------------------------------------
    // The pass did what it set out to do
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Nothing got stronger: the pass only ever lowers a figure")
    void nothingGotStronger() {
        for (Row row : TABLE) {
            assertTrue(row.after() <= row.before(),
                    row.id() + " deals " + row.after() + ", more than the " + row.before()
                            + " it dealt before the balance pass. This was a nerf pass.");
        }
    }

    @Test
    @DisplayName("No reaction out-damages a diamond sword swing")
    void theCeilingHolds() {
        for (Row row : TABLE) {
            assertTrue(row.after() <= CEILING,
                    row.id() + " deals " + row.after() + ", above the " + CEILING + " ceiling. The "
                            + "ceiling exists so a reaction cannot exceed the weapon swing that "
                            + "triggered it (" + DIAMOND_SWORD + " for a diamond sword).");
        }
        assertTrue(CEILING < DIAMOND_SWORD, "the ceiling must stay under a diamond sword swing");
    }

    @Test
    @DisplayName("The pass is a real cut: total burst is down by at least a third")
    void burstCameDownMeaningfully() {
        double before = 0.0;
        double after = 0.0;
        for (Row row : TABLE) {
            before += row.before();
            after += row.after();
        }

        assertTrue(before > 0.0, "the table records no pre-pass damage at all");
        double cut = 1.0 - after / before;
        assertTrue(cut >= 0.33,
                "total direct damage across the table fell only " + Math.round(cut * 100)
                        + "%, from " + before + " to " + after + ". A pass that trims a couple of "
                        + "outliers does not change how combat feels.");
    }

    @Test
    @DisplayName("Identity survives: every reaction that dealt damage still deals some")
    void identitySurvives() {
        for (Row row : TABLE) {
            if (row.before() <= 0.0f || RANK_EXCEPTIONS.contains(row.id())) continue;
            assertTrue(row.after() > 0.0f,
                    row.id() + " was nerfed to nothing. Lowering burst must not delete a reaction's "
                            + "payoff; only Cleanse deals no damage, and that is because it is "
                            + "supportive rather than because it was nerfed.");
        }
    }

    // ------------------------------------------------------------------
    // Hierarchy
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Stronger reactions stay stronger, except where the ranking was deliberately broken")
    void theRankingSurvivesExceptWhereItWasDeliberatelyBroken() {
        for (Row weaker : TABLE) {
            for (Row stronger : TABLE) {
                if (weaker.before() >= stronger.before()) continue;
                if (RANK_EXCEPTIONS.contains(weaker.id()) || RANK_EXCEPTIONS.contains(stronger.id())) continue;

                assertTrue(weaker.after() <= stronger.after(),
                        stronger.id() + " (" + stronger.before() + " -> " + stronger.after() + ") used "
                                + "to out-damage " + weaker.id() + " (" + weaker.before() + " -> "
                                + weaker.after() + ") and no longer does. The pass must not reorder "
                                + "the table; if this reordering is intended, it belongs in "
                                + "RANK_EXCEPTIONS with a reason.");
            }
        }
    }

    @Test
    @DisplayName("Melt is the carved-out exception: its figure is untouched and its rank rose")
    void meltIsTheDocumentedCarveOut() throws IOException {
        Row melt = row("melt");

        assertEquals(melt.before(), melt.after(), 0.001f,
                "Melt was explicitly excluded from the balance pass and must keep its figure exactly.");
        assertEquals(CEILING, melt.after(), 0.001f,
                "Melt now sits at the ceiling, tied with the two ultimates. If the ceiling moves, "
                        + "this relationship needs re-deciding rather than silently changing.");

        // The consequence of the carve-out, asserted so it cannot be mistaken for an oversight:
        // five reactions that used to out-damage Melt no longer do.
        List<String> overtaken = new ArrayList<>();
        for (Row other : TABLE) {
            if (other.before() > melt.before() && other.after() < melt.after()) overtaken.add(other.id());
        }
        assertEquals(List.of("magma", "abyssal_decay", "void_current", "overcharge", "shatter"), overtaken,
                "the set of reactions Melt now outranks has changed. Melt keeping 6.0 while the rest "
                        + "of the table came down is a deliberate consequence of the carve-out, and "
                        + "this list is the record of it.");

        String src = Files.readString(executorSrc("MeltReaction"), StandardCharsets.UTF_8);
        assertTrue(src.contains("deliberately untouched by the reaction balance pass"),
                "MeltReaction.java must say why its figure is an outlier, or the next balance pass "
                        + "reads 6.0 as a value that was simply missed.");
    }

    @Test
    @DisplayName("Cleanse is the supportive exception: it deals nothing at all")
    void cleanseIsTheSupportiveException() {
        Row cleanse = row("cleanse");

        assertEquals(0.0f, cleanse.after(), 0.001f,
                "Cleanse must deal no damage. See CleanseReactionTest for the bug this fixed.");
        assertTrue(cleanse.before() > 0.0f,
                "the table should record that Cleanse used to deal damage; that is the regression");
    }

    // ------------------------------------------------------------------
    // The figures a unit test cannot reach by executing an executor
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Config defaults match the inline fallbacks, so a fresh config cannot restore old damage")
    void configDefaultsMatchTheInlineFallbacks() throws IOException {
        // The five config-backed reactions read `ElementConfig.x != null ? x.get() : LITERAL`. A unit
        // test never loads a Forge config, so every other assertion in this suite reads the literal
        // and a stale default would sail through. The generated config file is written from
        // ElementConfig's defaults, so a mismatch means the first launch quietly re-raises damage.
        Map<String, Float> defaults = configDefaults();

        Map<String, String> owners = new LinkedHashMap<>();
        owners.put("steam_damage", "SteamReaction");
        owners.put("collapse_damage", "CollapseReaction");
        owners.put("burning_damage", "BurningReaction");
        owners.put("electro_damage", "ElectroChargedReaction");
        owners.put("firestorm_damage", "FirestormReaction");

        for (Map.Entry<String, String> entry : owners.entrySet()) {
            String key = entry.getKey();
            Float configured = defaults.get(key);
            assertNotNull(configured, key + " is no longer defined in ElementConfig");

            float fallback = inlineFallback(entry.getValue());
            assertEquals(fallback, configured, 0.001f,
                    "ElementConfig default for " + key + " is " + configured + " but "
                            + entry.getValue() + " falls back to " + fallback + ". The two must move "
                            + "together or a freshly generated config restores the pre-pass damage.");
        }
    }

    @Test
    @DisplayName("Config-backed reactions fall back to the figure this table pins")
    void inlineFallbacksMatchTheTable() throws IOException {
        Map<String, String> owners = Map.of(
                "steam", "SteamReaction",
                "collapse", "CollapseReaction",
                "burning", "BurningReaction",
                "electro_charged", "ElectroChargedReaction",
                "firestorm", "FirestormReaction");

        for (Map.Entry<String, String> entry : owners.entrySet()) {
            assertEquals(row(entry.getKey()).after(), inlineFallback(entry.getValue()), 0.001f,
                    entry.getValue() + "'s inline fallback disagrees with the balance table");
        }
    }

    @Test
    @DisplayName("Secondary hits stay below the primary hit that spawned them")
    void secondaryHitsStayBelowTheirPrimary() throws IOException {
        // AoE arcs, forks and damage-over-time drips never route through the effect list, so
        // executing an executor cannot see them. They are read from source instead. Each must stay
        // under its own reaction's direct hit: a splash that outweighs the hit itself is how a
        // nerfed reaction stays a burst reaction.
        assertSecondaryBelowPrimary("aurora", "AuroraReaction", "ARC_DAMAGE");
        assertSecondaryBelowPrimary("void_current", "VoidCurrentReaction", "FORK_DAMAGE");
        assertSecondaryBelowPrimary("blight", "BlightReaction", "BLIGHT_TICK_DAMAGE");
    }

    @Test
    @DisplayName("Hazard entities pay out slower than the hit that spawned them")
    void hazardTotalsStayBounded() throws IOException {
        // The magma and steam hazards are additive: their reactions keep the direct figures this
        // table already pins, and the entity adds a pulse cadence on top. The bound is on the
        // whole hazard, not the single pulse - a body that stands in a puddle for its entire life
        // takes the total, and the total must stay near the burst that spawned it, because the
        // counterplay (walk out) has to be worth more than the hazard has to pay.
        float magmaTotal = entityFloat("MagmaPuddle", "TICK_DAMAGE")
                * (entityInt("MagmaPuddle", "LIFETIME_TICKS") / entityInt("MagmaPuddle", "TICK_INTERVAL_TICKS"));
        assertEquals(5.0f, magmaTotal, 0.001f,
                "magma's hazard is five per-second scalds; if this moved, the balance note in doc 17 "
                        + "moved with it");
        assertTrue(magmaTotal <= 1.5f * row("magma").after(),
                "a magma puddle's full-life total (" + magmaTotal + ") may not exceed 1.5x magma's "
                        + "direct hit (" + row("magma").after() + ") - the hazard supplements the burst, "
                        + "it does not replace the rotation");

        float steamTotal = entityFloat("VaporCloud", "TICK_DAMAGE")
                * (entityInt("VaporCloud", "LIFETIME_TICKS") / entityInt("VaporCloud", "TICK_INTERVAL_TICKS"));
        assertEquals(2.0f, steamTotal, 0.001f,
                "steam's hazard is four per-second chips; if this moved, the balance note in doc 17 "
                        + "moved with it");
        assertTrue(steamTotal <= row("steam").after(),
                "a vapor cloud's full-life total (" + steamTotal + ") may not exceed steam's direct "
                        + "hit (" + row("steam").after() + ") - the cloud obscures first and chips second");
    }

    @Test
    @DisplayName("Damage-over-time drips came down with the bursts")
    void dotDripsCameDown() throws IOException {
        assertEquals(1.5f, startArgument("BurningReaction", "startBurning"), 0.001f,
                "Burning's per-second drip must be 1.5");
        assertEquals(2.0f, startArgument("ElectroChargedReaction", "startElectroCharged"), 0.001f,
                "Electro-Charged's per-second drip must be 2.0");
        assertEquals(1.5f, constant("BlightReaction", "BLIGHT_TICK_DAMAGE"), 0.001f,
                "Blight's per-second drip must be 1.5");

        // Verdance drips healing rather than damage, so the pass leaves it alone.
        assertEquals(1.0f, constant("VerdanceReaction", "VERDANCE_TICK_HEAL"), 0.001f,
                "Verdance heals rather than damages and must not have been swept up in the pass");
    }

    @Test
    @DisplayName("The control quartet's drips and windows stay in Blight's weight class")
    void controlQuartetDripsStaySmall() throws IOException {
        // Ashen Blight's payoff is vanilla's Wither at amplifier 1: one armor-ignoring damage a
        // second for four seconds - four total, in Blight's per-second weight class (1.5) and
        // below every burst in the table. The MobEffect owns the cadence, so there is no custom
        // drip loop to pin - only the two figures that decide it.
        assertEquals(1, intConstant("AshenBlightReaction", "WITHER_AMPLIFIER"));
        assertEquals(80, intConstant("AshenBlightReaction", "WITHER_TICKS"));
        // Hoarfrost Curse carries the same wither at amplifier 0: one damage every two seconds,
        // a tease alongside the freeze-lite slow rather than a second Blight.
        assertEquals(0, intConstant("HoarfrostCurseReaction", "WITHER_AMPLIFIER"));
        assertEquals(80, intConstant("HoarfrostCurseReaction", "CURSE_TICKS"));
        // Overgrowth's root is a 1.5 second window: long enough to land an Earth cast into, short
        // enough to be a setup rather than a stun. The 1.25x Earth amp it opens is pinned by
        // ControlQuartetTest against the state manager, not here, because it multiplies skill
        // damage rather than dealing any of its own.
        assertEquals(30, intConstant("OvergrowthReaction", "ROOT_TICKS"));
        // Mudslide steals the jump for three seconds: a slow a player can still fight in.
        assertEquals(60, intConstant("MudslideReaction", "MUD_TICKS"));
    }

    @Test
    @DisplayName("Superconductor's frozen double is decided in the pinned effect, not added on top")
    void superconductorDoublesAgainstTheFrozenState() throws IOException {
        // The combo: freeze with Water + Ice, then superconduct for double. The multiplier must
        // scale the same DIRECT_DAMAGE figure the table pins, so the base and the doubled figure
        // can never drift apart - an extra hurt() on top is how a reaction quietly outgrows the
        // ceiling without any assertion noticing.
        assertEquals(2.0f, constant("SuperconductorReaction", "FROZEN_MULTIPLIER"), 0.001f,
                "the frozen double is a doubling");
        assertEquals(2.0f, row("superconductor").after(), 0.001f,
                "the base figure and the doubled figure must stay in the 2.0 / 4.0 relationship");

        String src = Files.readString(executorSrc("SuperconductorReaction"), StandardCharsets.UTF_8);
        assertTrue(src.contains("ReactionStateManager.isFrozen(target)"),
                "the double must read the Frozen state, not the Ice aura - the aura is being "
                        + "consumed by this very reaction, so only the state remembers the freeze");
        assertTrue(src.contains("damage *= FROZEN_MULTIPLIER"),
                "the double must scale the same damage figure the effects list carries");
        assertFalse(src.contains(".hurt("),
                "Superconductor must not add a second, unpinned hurt on top of the doubled effect");
    }

    @Test
    @DisplayName("The frozen shatter trigger deals the same damage as the Shatter reaction")
    void theShatterTriggerAgreesWithTheShatterReaction() throws IOException {
        // ReactionStateManager hurts a frozen target directly when a player strikes it, bypassing
        // the effect list entirely. It is the same named payoff as ShatterReaction, so one number.
        Path src = Path.of("src", "main", "java", "com", "ember", "duality", "element", "reaction",
                "ReactionStateManager.java");
        String body = Files.readString(src, StandardCharsets.UTF_8);

        // The two payoffs are now a single source of truth: both the effect-list Shatter and the
        // direct frozen-strike hurt use ShatterReaction.SHATTER_DAMAGE, so they cannot drift. The
        // trigger must reference that constant (not a re-introduced literal), and the constant must
        // equal the balance table's shatter payoff.
        Matcher constantUse = Pattern.compile("playerAttack\\(player\\),\\s*[\\w.]*ShatterReaction\\.SHATTER_DAMAGE\\)")
                .matcher(body);
        assertTrue(constantUse.find(), "the frozen shatter trigger must hurt the target with "
                + "ShatterReaction.SHATTER_DAMAGE, the single source of truth for the payoff");

        Matcher literal = Pattern.compile("playerAttack\\(player\\),\\s*([0-9.]+)f\\)").matcher(body);
        assertFalse(literal.find(), "a numeric shatter-damage literal reappeared in the frozen trigger; "
                + "it must reference ShatterReaction.SHATTER_DAMAGE so the payoff stays one number");

        assertEquals(row("shatter").after(), ShatterReaction.SHATTER_DAMAGE, 0.001f,
                "ShatterReaction.SHATTER_DAMAGE and the balance table's shatter payoff disagree, so the "
                        + "same named payoff costs a different amount depending on how it was reached");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static Row row(String id) {
        return TABLE.stream().filter(r -> r.id().equals(id)).findFirst()
                .orElseThrow(() -> new AssertionError("no row for " + id + " in the balance table"));
    }

    private static float damageOf(Row row) {
        return damageOf(row.executor(), row.primary(), row.secondary());
    }

    private static float damageOf(ReactionExecutor executor, ResourceLocation existing, ResourceLocation incoming) {
        return executor.execute(context(existing, incoming)).effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);
    }

    /** Mirrors the context helper in {@link ReactionAlignmentTaxonomyTest}: no world, no entity. */
    private static ReactionContext context(ResourceLocation existing, ResourceLocation incoming) {
        ElementStorage storage = new ElementStorage();
        ElementAffliction existingAffliction =
                new ElementAffliction(existing, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        storage.setAfflictionDirect(existingAffliction);

        AfflictionSnapshot incomingSnapshot =
                new AfflictionSnapshot(incoming, 100, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());

        return new ReactionContext(null, existingAffliction, incomingSnapshot, storage, 0L, AfflictionSource.unknown());
    }

    private static void assertSecondaryBelowPrimary(String id, String executor, String constant) throws IOException {
        float secondary = constant(executor, constant);
        float primary = row(id).after();
        assertTrue(secondary < primary,
                id + "'s " + constant + " is " + secondary + ", which is not below its own " + primary
                        + " direct hit. The splash must stay smaller than the hit.");
    }

    private static Path executorSrc(String simpleName) {
        return Path.of("src", "main", "java", "com", "ember", "duality", "element", "reaction",
                "executor", simpleName + ".java");
    }

    /** Reads a {@code public static final float NAME = N.Nf;} constant out of a hazard entity. */
    private static float entityFloat(String entity, String name) throws IOException {
        String body = Files.readString(entitySrc(entity), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("float\\s+" + Pattern.quote(name) + "\\s*=\\s*([0-9.]+)f").matcher(body);
        assertTrue(m.find(), entity + " no longer declares " + name);
        return Float.parseFloat(m.group(1));
    }

    /** Reads a {@code public static final int NAME = N;} constant out of a hazard entity. */
    private static int entityInt(String entity, String name) throws IOException {
        String body = Files.readString(entitySrc(entity), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("int\\s+" + Pattern.quote(name) + "\\s*=\\s*(-?\\d+)").matcher(body);
        assertTrue(m.find(), entity + " no longer declares " + name);
        return Integer.parseInt(m.group(1));
    }

    private static Path entitySrc(String simpleName) {
        return Path.of("src", "main", "java", "com", "ember", "duality", "element", "reaction",
                "entity", simpleName + ".java");
    }

    /** Reads a {@code private static final float NAME = N.Nf;} constant out of an executor. */
    private static float constant(String executor, String name) throws IOException {
        String body = Files.readString(executorSrc(executor), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("float\\s+" + Pattern.quote(name) + "\\s*=\\s*([0-9.]+)f").matcher(body);
        assertTrue(m.find(), executor + " no longer declares " + name);
        return Float.parseFloat(m.group(1));
    }

    /** Reads a {@code private static final int NAME = N;} constant out of an executor. */
    private static int intConstant(String executor, String name) throws IOException {
        String body = Files.readString(executorSrc(executor), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("int\\s+" + Pattern.quote(name) + "\\s*=\\s*(-?\\d+)").matcher(body);
        assertTrue(m.find(), executor + " no longer declares " + name);
        return Integer.parseInt(m.group(1));
    }

    /** Reads the {@code : N.Nf;} arm of an executor's {@code ElementConfig} null-guard. */
    private static float inlineFallback(String executor) throws IOException {
        String body = Files.readString(executorSrc(executor), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("ElementConfig\\.\\w+\\.get\\(\\)\\.floatValue\\(\\)\\s*:\\s*([0-9.]+)f")
                .matcher(body);
        assertTrue(m.find(), executor + " no longer reads its damage from ElementConfig with a fallback");
        float value = Float.parseFloat(m.group(1));
        assertFalse(m.find(), executor + " has more than one config fallback, so this read is ambiguous");
        return value;
    }

    /** Reads the tick-damage argument out of a {@code ReactionStateManager.startX(...)} call. */
    private static float startArgument(String executor, String method) throws IOException {
        String body = Files.readString(executorSrc(executor), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile(Pattern.quote(method) + "\\(target,\\s*\\d+,\\s*([0-9.]+)f").matcher(body);
        assertTrue(m.find(), executor + " no longer calls " + method + " with a literal tick damage");
        return Float.parseFloat(m.group(1));
    }

    /** Every {@code *_damage} default declared in the reaction_effects config block. */
    private static Map<String, Float> configDefaults() throws IOException {
        Path src = Path.of("src", "main", "java", "com", "ember", "duality", "element", "ElementConfig.java");
        String body = Files.readString(src, StandardCharsets.UTF_8);

        Map<String, Float> defaults = new LinkedHashMap<>();
        Matcher m = Pattern.compile("defineInRange\\(\"(\\w+_damage)\",\\s*([0-9.]+),").matcher(body);
        while (m.find()) {
            defaults.put(m.group(1), Float.parseFloat(m.group(2)));
        }
        assertFalse(defaults.isEmpty(), "ElementConfig declares no *_damage defaults any more");
        return defaults;
    }
}
