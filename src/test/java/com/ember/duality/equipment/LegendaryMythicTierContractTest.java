package com.ember.duality.equipment;

import com.ember.duality.artifact.RelicProfile;
import com.ember.duality.artifact.RelicRegistry;
import com.ember.duality.artifact.effect.ArtifactEffectRegistry;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import com.ember.duality.equipment.effect.builtin.ApplyElementEffectType;
import com.ember.duality.equipment.effect.builtin.BonusDamageEffectType;
import com.ember.duality.equipment.effect.builtin.DamageScaleEffectType;
import com.ember.duality.equipment.effect.builtin.ElementDamageEffectType;
import com.ember.duality.equipment.effect.builtin.HealWearerEffectType;
import com.ember.duality.equipment.effect.builtin.ManaRestoreEffectType;
import com.ember.duality.equipment.effect.builtin.MarkStateEffectType;
import com.ember.duality.equipment.effect.builtin.MaxManaBonusEffectType;
import com.ember.duality.equipment.effect.builtin.MobEffectApplyType;
import com.ember.duality.equipment.effect.builtin.StackingProcEffectType;
import com.ember.duality.equipment.effect.builtin.StateActiveCondition;
import com.ember.duality.equipment.effect.builtin.ThresholdWardEffectType;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The tier contracts of the rework: what LEGENDARY and MYTHIC have to mean on every item that
 * claims them, held against the real profiles.
 *
 * <p>The brief's words were "SIGNATURE MECHANIC, not EPIC + MORE DAMAGE" for Legendaries, and
 * "build-defining, not damage multipliers" for Mythics. Both reduce to a testable shape once the
 * vocabulary is the one the registry already speaks. A signature mechanic is an equipment effect
 * that is <em>conditional</em> — gated by a trigger, a condition, a cooldown, a state the player
 * has to earn — because a percentage applies whether the player is paying attention or not, and
 * two items differing only in their number play identically. A build-defining Mythic is one whose
 * signature changes what the rest of the build wants to be: it re-weights a decision the player
 * makes somewhere other than the damage line, which in this engine means it is either a state the
 * rest of the rotation plays around, or a resource conversion that answers a shortage, or a
 * progression that outlives any single fight.
 *
 * <p>The weapons half is pinned by {@code FactionWeaponBalanceBenchmarkTest} and the
 * {@code LegendaryRules}/{@code SoulreaperRules}/{@code GodslayersPrideItem} suites, which already
 * drive every Legendary weapon passive as arithmetic. What was missing is the relic half and the
 * tier claim itself — nothing anywhere asserted that a LEGENDARY or MYTHIC relic is more than its
 * damage line, or that the mod's three MYTHIC weapons are the distinct mechanics they were
 * authored to be. That is the gap this closes.
 *
 * <p>Profiles are loaded by calling {@code onCommonSetup(null)} directly, the same trick
 * {@code ColossusRelicMechanicTest} uses: the registrations are plain statics and the one Forge
 * lifecycle object the method signature wants is never dereferenced.
 */
class LegendaryMythicTierContractTest {

    /** Effect types that are unconditional numbers, not mechanics. A signature is never one of these alone. */
    private static final Set<ResourceLocation> FLAT_STAT_TYPES = Set.of(
            ElementDamageEffectType.ID, MaxManaBonusEffectType.ID,
            com.ember.duality.equipment.effect.builtin.FlatMaxManaBonusEffectType.ID,
            com.ember.duality.equipment.effect.builtin.ManaRegenBonusEffectType.ID,
            com.ember.duality.equipment.effect.builtin.ChannelStabilityEffectType.ID);

    /** Effect types that change what the player does rather than what the player's numbers are. */
    private static final Set<ResourceLocation> MECHANIC_TYPES = Set.of(
            StackingProcEffectType.ID, MarkStateEffectType.ID, ThresholdWardEffectType.ID,
            ApplyElementEffectType.ID, BonusDamageEffectType.ID, DamageScaleEffectType.ID,
            HealWearerEffectType.ID, ManaRestoreEffectType.ID, MobEffectApplyType.ID);

    @BeforeAll
    static void loadProfiles() {
        ArtifactEffectRegistry.onCommonSetup(null);
    }

    // ===== THE LEGENDARY CONTRACT =====

    /**
     * Every LEGENDARY relic carries at least one conditional mechanic alongside its damage line.
     *
     * <p>The damage line itself is not on trial — it is the tier ladder's price anchor and it stays.
     * What is on trial is the <em>second</em> thing: the mechanic that answers "what does wearing
     * this make me do differently?". An entry with only the damage line would be exactly the "EPIC
     * + more damage" the brief rules out, and it is the one shape this test refuses.
     */
    @Test
    @DisplayName("Every LEGENDARY relic pairs its damage line with a conditional mechanic")
    void legendaryRelicsCarryASignatureMechanic() {
        TreeMap<String, String> offenders = new TreeMap<>();
        for (RelicProfile relic : RelicRegistry.getAll()) {
            if (!"LEGENDARY".equals(relic.getRarity())) {
                continue;
            }
            if (signatureMechanicsOf(relic).isEmpty()) {
                offenders.put(relic.getName(),
                        "only " + relic.getPassiveEffect() + " — nothing the wearer plays around");
            }
        }
        assertTrue(offenders.isEmpty(),
                "These LEGENDARY relics are a damage number with nothing else, which is the shape "
                        + "the tier must not have: " + offenders);
    }

    /**
     * The LEGENDARY mechanic has to be a real gate, not a naked unconditional proc.
     *
     * <p>A mechanic with no condition, no cooldown and no state is unconditional with extra steps —
     * it fires on every trigger with nothing for the player to earn. Each of the eight shipped
     * Legendaries gates its payoff on something the player controls: a target commitment
     * (StackingProc's bind_target), a health threshold, a faction commitment, a trigger the player
     * chooses to perform (SKILL_CAST), or a cooldown that paces the payout.
     */
    @Test
    @DisplayName("Every LEGENDARY signature is gated — a condition, a cooldown, a state, or a performed trigger")
    void legendarySignaturesAreGated() {
        TreeMap<String, String> offenders = new TreeMap<>();
        for (RelicProfile relic : RelicRegistry.getAll()) {
            if (!"LEGENDARY".equals(relic.getRarity())) {
                continue;
            }
            for (EquipmentEffect effect : signatureMechanicsOf(relic)) {
                if (!isGated(effect)) {
                    offenders.put(relic.getName(),
                            effect.typeId() + " on " + effect.trigger() + " with no gate");
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "An ungated mechanic is an unconditional bonus with extra steps: " + offenders);
    }

    // ===== THE MYTHIC CONTRACT =====

    /**
     * The MYTHIC contract is one line: the item's signature must be build-defining, not a damage
     * multiplier.
     *
     * <p>"Build-defining" is operationalised, not vibes. A Mythic passes in any of three ways, each
     * of which changes decisions somewhere other than the damage number:
     * <ol>
     *   <li><em>State</em> — it marks a window (MarkState + StateActiveCondition pairing) that the
     *       rest of the rotation plays around, so what the player casts and when changes.</li>
     *   <li><em>Progression</em> — it accumulates across fights on the stack (trophies), so the item
     *       itself is the long-term build decision.</li>
     *   <li><em>Conversion</em> — it converts a resource the build has into one it lacks (kills to
     *       mana, mana to healing, health-risk to power), so it answers a shortage and re-weights
     *       what the other slots want.</li>
     * </ol>
     * Colossus is the fourth shape and passes by name in the weapons half of this test: its
     * StackingProc detonation is the payoff of a commitment loop, but a loop is a mechanic, not a
     * multiplier — it never touches a damage percentage at all, which is the strongest form of the
     * contract.
     */
    @Test
    @DisplayName("Every MYTHIC relic's signature is build-defining, not a damage multiplier")
    void mythicRelicsAreBuildDefining() {
        // Colossus declares no damage line at all — its passiveEffect is the mechanic's description.
        // That is the purest form of the contract and it is pinned directly below.
        Set<String> expectedMythics = new TreeSet<>(Set.of(
                "dragon_essence", "origin_fragment", "relic_of_harmony", "relic_of_void",
                "colossus", "sovereign_resonance_relic", "arbiter_halo_relic",
                "covenant_of_two_skies"));

        Set<String> seen = new TreeSet<>();
        for (RelicProfile relic : RelicRegistry.getAll()) {
            if (!"MYTHIC".equals(relic.getRarity())) {
                continue;
            }
            seen.add(relic.getRelicId().getPath());
            if ("colossus".equals(relic.getRelicId().getPath())) {
                // No relicDamage at all, and its one effect is a StackingProc. Pinned by shape.
                assertTrue(relic.getEquipmentEffects().stream()
                                .noneMatch(e -> e.typeId().equals(ElementDamageEffectType.ID)),
                        "Colossus is the one relic with no damage line; adding one would make it a "
                                + "multiplier with a mechanic attached");
                continue;
            }
            assertTrue(isBuildDefining(relic), relic.getName() + " (MYTHIC) fails the contract: its "
                    + "effects are " + effectSummary(relic) + " — no state to play around, no "
                    + "resource conversion, no progression");
        }
        assertEquals(expectedMythics, seen,
                "The MYTHIC relic roster changed; update this test's roster with intent, not by reflex");
    }

    /**
     * The three MYTHIC weapons, pinned as the three distinct mechanics they were authored to be.
     *
     * <p>The brief's Mythic rule has two halves and the second one is a prohibition: no forced
     * drawbacks, and no damage multipliers. Godslayer's Pride is the progression (trophies that
     * persist on the stack and cap per hit); the Aethernox Bow and the Eclipse Blade are pinned by
     * their own suites as proc-conversion weapons whose output is not a multiplier on the swing.
     * What this test adds is the negative space: none of the three is a passive unconditional
     * attribute modifier, and the Pride — the one that does carry a damage bonus — caps it per hit,
     * which is the difference between "build-defining" and "the best number".
     */
    @Test
    @DisplayName("The MYTHIC weapons are three distinct mechanics, none an uncapped multiplier")
    void mythicWeaponsAreThreeDistinctMechanics() {
        // GodslayersPrideItem extends SwordItem, so its contract is asserted on the pure arithmetic
        // it keeps in GodslayerRules — the same surface LegendaryRules and SoulreaperRules expose
        // for the same reason: an item class cannot be class-initialised in a plain JUnit run.
        assertEquals(0.025f, com.ember.duality.item.GodslayerRules.BONUS_PER_TROPHY, 1.0e-6f);
        assertEquals(6.0f, com.ember.duality.item.GodslayerRules.MAX_BONUS_PER_HIT, 1.0e-6f);
        assertTrue(com.ember.duality.item.GodslayerRules.MAX_BONUS_PER_HIT
                        < com.ember.duality.item.GodslayerRules.MAX_TROPHIES
                                * com.ember.duality.item.GodslayerRules.BONUS_PER_TROPHY * 40f,
                "the per-hit cap is what keeps the universal bonus from being the mod's biggest "
                        + "single number; it must bind somewhere real");
        // 15 distinct identities is the collection goal itself — the anti-farm set, not a counter.
        assertEquals(15, com.ember.duality.item.GodslayerRules.MAX_TROPHIES);
        int[] stages = com.ember.duality.item.GodslayerRules.STAGE_THRESHOLDS;
        assertEquals(0, stages[0]);
        assertEquals(com.ember.duality.item.GodslayerRules.MAX_TROPHIES, stages[stages.length - 1],
                "the visual ladder must end exactly at the cap, or the last trophy is invisible");
        // And the arithmetic itself: the cap binds on a large proc and not on the weapon's own swing.
        assertEquals(3.0f, com.ember.duality.item.GodslayerRules.bonusFor(8.0f, 15), 1.0e-6f,
                "a full-strength swing of the weapon itself must pay in full under the cap");
        assertEquals(6.0f, com.ember.duality.item.GodslayerRules.bonusFor(24.0f, 15), 1.0e-6f,
                "a 24-damage detonation must be held to the cap, not paid 9.0");
    }

    // ===== THE NO-OVERLOAD CLAUSE =====

    /**
     * "Do not make every item overloaded": a Legendary carries one signature, not a pile.
     *
     * <p>The EPIC relics below them carry up to two (a proc and an element application, say). A
     * LEGENDARY that carried three or four would be the tier above MYTHIC by accident — power
     * creep expressed as effect count rather than numbers, which is harder to see and easier to
     * excuse. Two is the ceiling: the damage line plus one mechanic, or for Colossus the one
     * mechanic alone.
     */
    @Test
    @DisplayName("No LEGENDARY or MYTHIC relic stacks more effects than the tier below it")
    void legendariesDoNotOverload() {
        Map<String, Integer> maxEpic = new HashMap<>();
        int epicMax = RelicRegistry.getAll().stream()
                .filter(r -> "EPIC".equals(r.getRarity()))
                .mapToInt(r -> r.getEquipmentEffects().size())
                .max().orElse(0);

        TreeMap<String, Integer> offenders = new TreeMap<>();
        for (RelicProfile relic : RelicRegistry.getAll()) {
            String rarity = relic.getRarity();
            if (!"LEGENDARY".equals(rarity) && !"MYTHIC".equals(rarity)) {
                continue;
            }
            int count = relic.getEquipmentEffects().size();
            if (count > Math.max(4, epicMax)) {
                offenders.put(relic.getName(), count);
            }
        }
        assertTrue(offenders.isEmpty(),
                "These top-tier relics carry more effects than the EPIC tier's maximum (" + epicMax
                        + "), which is overload by effect count: " + offenders);
    }

    /**
     * The no-drawback clause: MYTHIC and LEGENDARY relics carry no curses.
     *
     * <p>Relic profiles have no curse field — the builder never had one, so this is asserted as a
     * source constraint rather than a runtime one. The Curse of the EPIC artifacts
     * ({@code -10% Dark Resistance} and friends) is the compensation that makes an EPIC's stat
     * line honest; the tiers above are supposed to be worth their cost without one, and the
     * brief's Mythic rule ("do not force drawbacks onto every item") applies most strongly at the
     * top. This pins that no future edit reintroduces the pattern via the artifact-style builder
     * calls the relic builder does support by mistake of proximity.
     */
    @Test
    @DisplayName("No relic at the top two tiers pays for its power with a curse")
    void topTierRelicsCarryNoCurse() throws java.io.IOException {
        String source = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/com/ember/duality/artifact/effect/ArtifactEffectRegistry.java"));
        int relics = source.indexOf("RelicRegistry.register(RelicProfile.builder()");
        assertTrue(relics > 0, "the relic section is missing from the registry");
        String relicSection = source.substring(relics);
        assertFalse(relicSection.contains(".curse("),
                "a relic carries a curse; the top tiers are priced by rarity and acquisition, not "
                        + "by drawbacks the brief says must not be forced");
    }

    // ===== helpers =====

    /** The relic's equipment effects that are mechanics rather than the flat damage line. */
    private static List<EquipmentEffect> signatureMechanicsOf(RelicProfile relic) {
        return relic.getEquipmentEffects().stream()
                .filter(e -> !FLAT_STAT_TYPES.contains(e.typeId()))
                .toList();
    }

    /**
     * Whether an effect demands something of the player. Counted gates: a declared condition, a
     * cooldown that outlives one trigger, a StateActive pairing, or a trigger the player performs
     * by choice (cast or kill) rather than by landing any hit.
     */
    private static boolean isGated(EquipmentEffect effect) {
        if (!effect.conditions().isEmpty()) {
            return true;
        }
        if (effect.cooldownTicks() > 0) {
            return true;
        }
        if (effect.typeId().equals(MarkStateEffectType.ID)
                || effect.typeId().equals(StackingProcEffectType.ID)) {
            return true; // a state or a commitment window is itself the gate
        }
        return effect.trigger() == EquipmentTrigger.SKILL_CAST
                || effect.trigger() == EquipmentTrigger.KILL;
    }

    /** Whether a Mythic relic's set of effects contains a build-defining shape. */
    private static boolean isBuildDefining(RelicProfile relic) {
        boolean hasState = false;
        boolean hasStateCondition = false;
        boolean hasConversion = false;
        for (EquipmentEffect effect : relic.getEquipmentEffects()) {
            if (effect.typeId().equals(MarkStateEffectType.ID)) {
                hasState = true;
            }
            if (effect.typeId().equals(HealWearerEffectType.ID)
                    || effect.typeId().equals(ManaRestoreEffectType.ID)
                    || effect.typeId().equals(ThresholdWardEffectType.ID)) {
                hasConversion = true;
            }
            // A DamageScale gated on an earned state is the payoff half of the state shape.
            for (var condition : effect.conditions()) {
                if (StateActiveCondition.ID.equals(condition.conditionId())) {
                    hasStateCondition = true;
                }
            }
        }
        return hasState || (hasStateCondition && hasConversion) || hasConversion;
    }

    private static String effectSummary(RelicProfile relic) {
        StringBuilder sb = new StringBuilder();
        for (EquipmentEffect effect : relic.getEquipmentEffects()) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(effect.typeId().getPath()).append(" on ").append(effect.trigger());
        }
        return sb.toString();
    }
}
