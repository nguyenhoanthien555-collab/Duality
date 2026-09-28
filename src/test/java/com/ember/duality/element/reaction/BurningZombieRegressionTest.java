package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.executor.BurningReaction;
import com.ember.duality.element.resistance.ResistanceProfile;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fire + Nature must produce Burning on a zombie, and this is why it did not.
 *
 * <h2>The bug</h2>
 *
 * <p>Applying Fire and Nature to a zombie produced no Burning at all, silently: both auras landed, both
 * showed on the target, and nothing happened. The cause was one line of data. {@code zombie.json} listed
 * {@code duality:nature} under {@code immunities}, and {@code ReactionRules.canReact} refuses any reaction
 * whose primary <em>or</em> secondary element the target is immune to. Burning is Fire + Nature, so the
 * Nature half vetoed the whole reaction.
 *
 * <h2>Why it failed silently rather than loudly</h2>
 *
 * <p>Because immunity is enforced in two places that disagree about what it means.
 * {@code ResistanceManager.calculateMultiplier} treats it as "damage from this element is zero", and
 * {@code canReact} treats it as "no reaction involving this element may occur" — but nothing enforces it at
 * <em>application</em> time. {@code ElementManager} never consults immunity, so the aura lands and renders
 * regardless. The player therefore sees the exact state that should react, and no reaction, with no
 * feedback distinguishing "immune" from "broken".
 *
 * <h2>Why it was data and not code</h2>
 *
 * <p>Everything else in that same file said the opposite of an immunity. A
 * {@code damageOverTimeMultiplier} of 1.2 and a Fire {@code vulnerability} of 1.5 both say a zombie should
 * burn <em>harder</em> than an average mob. The author wanted "plants do little to the undead" and reached
 * for {@code immunities}, which is the one tool in the schema that also silently disables reactions. The
 * fix is the tool that expresses only what was meant: an {@code elementMultipliers} entry, the same idiom
 * {@code warden.json} already uses to keep Darkness at 0.2.
 *
 * <p>Vanilla fire immunity was never involved and is not bypassed by any of this. Duality's Burning hurts
 * with {@code damageSources().magic()}, and a zombie is not fire-immune to begin with.
 *
 * <h2>Intentional final behaviour</h2>
 *
 * <ol>
 *   <li>Fire + Nature produces Burning on a zombie.</li>
 *   <li>Nature damage to a zombie is scaled to 35%, so the undead-versus-plants flavour survives.</li>
 *   <li>Fire damage to a zombie is still amplified to 150%, and damage-over-time to 120%, so a zombie is
 *       still the mob that burns best.</li>
 *   <li>Burning still lands on an ordinary hostile and on a non-hostile living entity, neither of which
 *       carries a resistance profile at all.</li>
 *   <li>An {@code immunities} entry still vetoes reactions. That is deliberate and is what
 *       {@code ender_dragon.json} relies on; it is asserted here so it stays a decision.</li>
 * </ol>
 */
class BurningZombieRegressionTest {

    private static final Path RESISTANCE_DIR =
            Path.of("src", "main", "resources", "data", "duality", "duality", "resistance");
    private static final Path REACTION_DIR =
            Path.of("src", "main", "resources", "data", "duality", "duality", "reactions");

    /** Nature's multiplier against a zombie: weak, but not nothing. */
    private static final float ZOMBIE_NATURE_MULTIPLIER = 0.35f;

    // ------------------------------------------------------------------
    // 1. Zombie
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A zombie no longer vetoes Burning: it is not immune to either half of Fire + Nature")
    void aZombieCanBurn() throws IOException {
        ResistanceProfile zombie = profile("zombie");

        assertFalse(zombie.isImmune(ElementIds.NATURE),
                "zombie.json is immune to Nature again. That single entry is the whole bug: canReact "
                        + "refuses a reaction whose primary or secondary element the target is immune to, "
                        + "and Burning is Fire + Nature. Use elementMultipliers to weaken Nature instead.");
        assertFalse(zombie.isImmune(ElementIds.FIRE),
                "zombie.json is immune to Fire, which would veto Burning from the other side");

        assertFalse(vetoed(zombie, "burning"),
                "Burning is still vetoed on a zombie by something in its profile");
    }

    @Test
    @DisplayName("Fixing Burning on a zombie also un-broke Bloom, Verdance and Blight")
    void theOtherThreeNatureReactionsCameBackToo() throws IOException {
        // The Nature immunity was never specific to Burning. It killed every reaction with a Nature half,
        // on the most common hostile in the game. Naming the other three here is what stops a future
        // author from "fixing Burning" by special-casing Burning.
        ResistanceProfile zombie = profile("zombie");
        for (String reaction : List.of("burning", "bloom", "verdance", "blight")) {
            assertFalse(vetoed(zombie, reaction),
                    reaction + " is vetoed on a zombie. All four Nature reactions died to one immunity "
                            + "entry, so all four are asserted here.");
        }
    }

    @Test
    @DisplayName("A zombie resists Nature at 35% instead of nullifying it")
    void aZombieResistsNatureRatherThanIgnoringIt() throws IOException {
        ResistanceProfile zombie = profile("zombie");

        assertEquals(ZOMBIE_NATURE_MULTIPLIER, zombie.getResistance(ElementIds.NATURE), 0.001f,
                "the undead-versus-plants flavour is expressed by this multiplier now. Zero would be an "
                        + "immunity by another name; one would delete the flavour entirely.");
        assertTrue(zombie.getResistance(ElementIds.NATURE) > 0.0f,
                "a zero multiplier reintroduces the bug's damage half while leaving the reaction enabled, "
                        + "which is a worse state than either: Burning would fire and do nothing");
        assertTrue(zombie.getResistance(ElementIds.NATURE) < 1.0f,
                "Nature is supposed to be weak against the undead; at 1.0 the profile says nothing");
    }

    @Test
    @DisplayName("A zombie is still the mob that burns best")
    void aZombieStillBurnsHarderThanAverage() throws IOException {
        ResistanceProfile zombie = profile("zombie");

        assertEquals(1.5f, zombie.getVulnerability(ElementIds.FIRE), 0.001f,
                "the Fire vulnerability is half the evidence that the Nature immunity was a mistake; "
                        + "losing it in the fix would trade one bug for another");
        assertEquals(1.2f, zombie.getDamageOverTimeMultiplier(), 0.001f,
                "Burning is damage-over-time, so this multiplier is the one that governs its drip");
        assertTrue(zombie.getDamageOverTimeMultiplier() > 1.0f,
                "a zombie must take amplified damage-over-time, which is what makes Burning its "
                        + "signature vulnerability rather than an incidental one");
    }

    // ------------------------------------------------------------------
    // 2. A normal hostile, 3. a non-hostile living entity
    // ------------------------------------------------------------------

    @Test
    @DisplayName("An ordinary hostile with no profile burns on the default profile")
    void anOrdinaryHostileBurns() {
        // A creeper, a spider, a husk: nothing ships a resistance profile for them, so they resolve to
        // DEFAULT. If DEFAULT ever grew an immunity or a zero multiplier, every unprofiled mob in the
        // game would stop reacting at once and no per-mob test would catch it.
        ResistanceProfile fallback = ResistanceProfile.DEFAULT;

        assertFalse(fallback.isImmune(ElementIds.FIRE), "the default profile is immune to Fire");
        assertFalse(fallback.isImmune(ElementIds.NATURE), "the default profile is immune to Nature");
        assertFalse(vetoed(fallback, "burning"), "the default profile vetoes Burning");
        assertEquals(1.0f, fallback.getResistance(ElementIds.NATURE), 0.001f);
        assertEquals(1.0f, fallback.getDamageOverTimeMultiplier(), 0.001f);
    }

    @Test
    @DisplayName("A non-hostile living entity burns too: nothing in the reaction path filters by hostility")
    void aNonHostileLivingEntityBurns() throws IOException {
        // A cow, a villager, an armour stand's living cousins: same DEFAULT profile, and no shipped
        // profile targets a passive mob at all. The assertion that matters is the second one — that the
        // executor itself contains no hostility test, so "only hostiles can be afflicted" cannot creep in
        // as an unwritten rule.
        Set<String> profiledTypes = profiledEntityTypes();
        for (String passive : List.of("minecraft:cow", "minecraft:villager", "minecraft:sheep",
                "minecraft:pig", "minecraft:iron_golem")) {
            assertFalse(profiledTypes.contains(passive),
                    passive + " now ships a resistance profile. That is allowed, but this test asserted "
                            + "it resolves to DEFAULT; add it to the per-profile assertions instead.");
        }

        String src = Files.readString(executorSrc("BurningReaction"), StandardCharsets.UTF_8);
        for (String hostilityTest : List.of("Monster", "Enemy", "isAggressive", "getMobType")) {
            assertFalse(src.contains(hostilityTest),
                    "BurningReaction now tests " + hostilityTest + ". Burning is an affliction, not an "
                            + "attack on a category of mob: it must land on whatever the auras landed on.");
        }
    }

    // ------------------------------------------------------------------
    // 4. Burning application
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Burning is applied as a Duality reaction state, not as vanilla fire")
    void burningAppliesTheDualityState() throws IOException {
        String src = Files.readString(executorSrc("BurningReaction"), StandardCharsets.UTF_8);

        assertTrue(src.contains("ReactionStateManager.startBurning("),
                "Burning no longer starts the centralized Burning state. Its cadence, expiry and "
                        + "catch-up safety all live in ReactionStateManager; a hand-rolled timer here "
                        + "would reintroduce every problem that class exists to prevent.");
        assertFalse(src.contains("setSecondsOnFire"),
                "Burning sets the target on vanilla fire. That is precisely the bypass this reaction must "
                        + "not perform: vanilla fire is refused outright by every fire-immune entity, "
                        + "which is a different and much blunter rule than Duality's resistance layering.");

        Matcher m = Pattern.compile("startBurning\\(target,\\s*(\\d+),\\s*([0-9.]+)f,\\s*(\\d+),")
                .matcher(src);
        assertTrue(m.find(), "the startBurning call no longer passes literal duration, damage and interval");
        assertEquals(100, Integer.parseInt(m.group(1)), "Burning's duration must be 100 ticks (5 seconds)");
        assertEquals(1.5f, Float.parseFloat(m.group(2)), 0.001f, "Burning's drip must be 1.5 per tick period");
        assertEquals(20, Integer.parseInt(m.group(3)),
                "Burning's interval must be 20 ticks. One drip per second is the cadence contract; "
                        + "anything smaller multiplies the DoT's real damage by 20 divided by itself.");
    }

    @Test
    @DisplayName("Burning keeps Nature as fuel and consumes Fire, so it cannot self-perpetuate")
    void burningKeepsNatureAndSpendsFire() throws IOException {
        ReactionResult result = BurningReaction.INSTANCE.execute(context(ElementIds.NATURE, ElementIds.FIRE));

        assertTrue(result.triggered(), "Burning did not trigger on Nature + Fire");
        assertFalse(result.consumePrimary(),
                "Nature is Burning's fuel and must survive the reaction, or the burn ends the instant it starts");
        assertTrue(result.consumeSecondary(),
                "Fire must be spent. If neither element were consumed, Burning would re-fire on every "
                        + "subsequent aura tick and its cooldown would be the only thing standing between "
                        + "the player and unbounded damage-over-time.");
    }

    @Test
    @DisplayName("Burning declares a real cooldown, because it preserves an element")
    void burningHasACooldown() throws IOException {
        JsonObject json = reaction("burning");
        int cooldown = json.get("cooldownTicks").getAsInt();

        assertTrue(cooldown > 0,
                "Burning's cooldown is zero. It preserves Nature, so a single re-application of Fire "
                        + "re-fires it; with no cooldown a multi-hit weapon re-arms the burn every swing.");
        assertEquals(40, cooldown,
                "Burning's cooldown is pinned at 40 ticks (2 seconds) by the reaction balance pass");
        assertFalse(json.get("removePrimary").getAsBoolean(),
                "the JSON must agree with the executor that Nature is preserved");
    }

    // ------------------------------------------------------------------
    // 5. Burning damage
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Burning's direct hit is its balanced 2.5, and its drip is below it")
    void burningDealsItsBalancedDamage() throws IOException {
        float direct = BurningReaction.INSTANCE.execute(context(ElementIds.NATURE, ElementIds.FIRE))
                .effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);

        assertEquals(2.5f, direct, 0.001f,
                "Burning's direct hit disagrees with the balance table in ReactionDamageBalanceTest");

        String src = Files.readString(executorSrc("BurningReaction"), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("startBurning\\(target,\\s*\\d+,\\s*([0-9.]+)f").matcher(src);
        assertTrue(m.find());
        float drip = Float.parseFloat(m.group(1));

        assertTrue(drip < direct,
                "Burning's per-second drip of " + drip + " is not below its " + direct + " direct hit. A "
                        + "DoT that out-damages the hit that applied it is a reason never to stop "
                        + "re-applying it.");
    }

    @Test
    @DisplayName("A zombie's amplified damage-over-time is a real multiplier on a real drip, not a bypass")
    void theZombieAmplificationIsArithmeticNotAnException() throws IOException {
        // 1.5 drip x 1.2 dot multiplier x 0.35 Nature resistance is not how Burning is scaled: Burning is
        // its own reaction id, not the Nature element, so the Nature multiplier does not apply to its
        // drip. This test pins that reading, because getting it backwards is what would make the fix look
        // like it had nerfed Burning on zombies by 65%.
        ResistanceProfile zombie = profile("zombie");

        assertEquals(1.0f, zombie.getResistance(new ResourceLocation("duality", "burning")), 0.001f,
                "zombie.json now carries a multiplier keyed on the Burning reaction id. Burning's drip is "
                        + "scaled by damageOverTimeMultiplier and by whatever element id the effect "
                        + "carries; adding a reaction-id multiplier here changes the arithmetic silently.");
        assertEquals(1.2f, zombie.getDamageOverTimeMultiplier(), 0.001f);
    }

    // ------------------------------------------------------------------
    // 6. Immunity and resistance
    // ------------------------------------------------------------------

    @Test
    @DisplayName("An immunity still vetoes every reaction its element takes part in")
    void immunityStillVetoesReactions() throws IOException {
        // Not a bug, and not bypassed by the fix. The Ender Dragon's identity is that neither polarity
        // touches it, and it declares both immunities to get exactly this veto. If this assertion ever
        // fails, immunity has quietly become damage-only and every boss built on it has lost its identity.
        ResistanceProfile dragon = profile("ender_dragon");

        assertTrue(dragon.isImmune(ElementIds.LIGHT) && dragon.isImmune(ElementIds.DARKNESS),
                "ender_dragon.json no longer declares the polarity immunities this assertion documents");
        assertTrue(vetoed(dragon, "eclipse"),
                "Eclipse is Light + Darkness and the dragon is immune to both, so it must be vetoed");
        assertTrue(vetoed(dragon, "aurora"),
                "Aurora's Light half must still be enough to veto it on a Light-immune target");
    }

    @Test
    @DisplayName("canReact consults exactly three things, so the veto surface stays enumerable")
    void theVetoSurfaceIsExactlyThreeChecks() throws IOException {
        // This test is what makes the assertions above meaningful: they model canReact's decision using
        // ResistanceProfile primitives, and that model is only correct while canReact consults those
        // primitives and nothing else.
        Path src = Path.of("src", "main", "java", "com", "ember", "duality", "element", "resistance",
                "ReactionRules.java");
        String body = Files.readString(src, StandardCharsets.UTF_8);
        int start = body.indexOf("public static boolean canReact");
        assertTrue(start > 0, "ReactionRules.canReact is gone");
        String method = body.substring(start, body.indexOf("\n    }", start));

        assertTrue(method.contains("isReactionBlocked"), "canReact no longer honours blockedReactions");
        assertTrue(method.contains("isPairBlacklisted"), "canReact no longer honours blockedPairs");
        assertTrue(method.contains("hasImmunity"), "canReact no longer honours immunities");
        assertFalse(method.contains("calculateMultiplier"),
                "canReact now consults the damage multiplier. A resistance of zero would then become a "
                        + "reaction veto, which is the immunity semantics this fix moved away from.");
    }

    @Test
    @DisplayName("Every shipped immunity's reaction veto is listed here, so none is accidental")
    void everyShippedImmunityVetoIsDeliberate() throws IOException {
        // The zombie bug was one profile using immunities to mean resistance. This is the assertion that
        // would have caught it: the full consequence table, written out. A new immunity anywhere in the
        // data set fails this test until its author states which reactions it kills.
        Map<String, Set<String>> expected = new LinkedHashMap<>();
        // Immune to both polarities, so every Light or Darkness reaction is off the table, plus the two it
        // names outright. Firestorm is in this list via blockedReactions, not via an element.
        expected.put("ender_dragon", new TreeSet<>(List.of(
                "abyssal_decay", "ashen_blight", "aurora", "blight", "cleanse", "collapse", "eclipse",
                "firestorm", "hoarfrost_curse", "prism", "purify", "radiant_gale", "sanctum",
                "umbral_maw", "verdance", "void_current")));
        // Water immunity. Eight reactions, none of them Water-flavoured by name — which is the point.
        expected.put("skeleton", new TreeSet<>(List.of(
                "abyssal_decay", "bloom", "cleanse", "electro_charged", "frozen", "mudslide", "squall",
                "steam")));
        // Darkness immunity, and a Light vulnerability that says it is meant to be fought with Light.
        expected.put("wither", new TreeSet<>(List.of(
                "abyssal_decay", "ashen_blight", "blight", "collapse", "eclipse", "hoarfrost_curse",
                "umbral_maw", "void_current")));
        // Warden blocks exactly one reaction and says so in blockedReactions — the narrow tool. Its
        // Darkness weakness is an elementMultipliers entry, so it still reacts to Darkness normally.
        expected.put("warden", new TreeSet<>(List.of("collapse")));
        // Zombie vetoes nothing at all now. Before the fix this row held Burning, Bloom, Verdance, Blight.
        expected.put("zombie", new TreeSet<>());

        Map<String, Set<String>> actual = new LinkedHashMap<>();
        for (String name : profileNames()) {
            ResistanceProfile p = profile(name);
            Set<String> blocked = new TreeSet<>();
            for (String reaction : reactionNames()) {
                if (vetoed(p, reaction)) blocked.add(reaction);
            }
            actual.put(name, blocked);
        }

        assertEquals(expected.keySet(), actual.keySet(),
                "the set of shipped resistance profiles changed; extend this table rather than deleting it");
        for (String name : expected.keySet()) {
            assertEquals(expected.get(name), actual.get(name),
                    name + ".json blocks a different set of reactions than this table says. Every entry "
                            + "here is a design decision about what a mob cannot experience; if the "
                            + "change was intended, update the row, and if it was not, the profile is "
                            + "using immunities where it meant elementMultipliers — the zombie bug.");
        }
    }

    @Test
    @DisplayName("No profile expresses a weakness as an immunity")
    void noProfileUsesImmunityToMeanResistance() throws IOException {
        // The tell-tale of the zombie bug: a profile that is immune to an element and also amplifies
        // damage or damage-over-time is describing a target that should be reacting, not one that cannot.
        for (String name : profileNames()) {
            JsonObject json = json(RESISTANCE_DIR.resolve(name + ".json"));
            if (!json.has("immunities")) continue;

            boolean amplifiesDot = json.has("damageOverTimeMultiplier")
                    && json.get("damageOverTimeMultiplier").getAsFloat() > 1.0f;
            assertFalse(amplifiesDot,
                    name + ".json declares an immunity and also amplifies damage-over-time. Those two "
                            + "statements contradict each other: an immunity vetoes the reactions that "
                            + "produce damage-over-time, so the multiplier can never be reached. This is "
                            + "the exact shape of the zombie Burning bug — use elementMultipliers.");
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Models {@code ReactionRules.canReact} on a profile alone.
     *
     * <p>{@code canReact} needs a live {@code LivingEntity}, which a unit test has no way to produce, so
     * the decision is reproduced here from the same three {@link ResistanceProfile} primitives it calls
     * through {@code ResistanceManager}. {@link #theVetoSurfaceIsExactlyThreeChecks()} is what keeps this
     * model honest.
     */
    private static boolean vetoed(ResistanceProfile profile, String reactionName) {
        ResourceLocation reactionId = new ResourceLocation("duality", reactionName);
        if (profile.isReactionBlacklisted(reactionId) || profile.isImmune(reactionId)) return true;

        JsonObject json;
        try {
            json = reaction(reactionName);
        } catch (IOException e) {
            throw new AssertionError("cannot read reaction " + reactionName, e);
        }
        ResourceLocation primary = new ResourceLocation(json.get("primaryElement").getAsString());
        ResourceLocation secondary = new ResourceLocation(json.get("secondaryElement").getAsString());
        boolean reverse = json.get("allowReverseOrder").getAsBoolean();

        if (profile.isPairBlacklisted(primary, secondary, reverse)) return true;
        return profile.isImmune(primary) || profile.isImmune(secondary);
    }

    /** Builds a real profile from a shipped JSON file, using the loader's own key mapping. */
    private static ResistanceProfile profile(String name) throws IOException {
        JsonObject json = json(RESISTANCE_DIR.resolve(name + ".json"));
        ResistanceProfile.Builder builder = new ResistanceProfile.Builder();

        if (json.has("genericDamageMultiplier")) builder.genericDamageMultiplier(json.get("genericDamageMultiplier").getAsFloat());
        if (json.has("reactionMultiplier")) builder.reactionMultiplier(json.get("reactionMultiplier").getAsFloat());
        if (json.has("damageOverTimeMultiplier")) builder.damageOverTimeMultiplier(json.get("damageOverTimeMultiplier").getAsFloat());
        if (json.has("healingMultiplier")) builder.healingMultiplier(json.get("healingMultiplier").getAsFloat());

        if (json.has("elementMultipliers")) {
            for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("elementMultipliers").entrySet()) {
                builder.resistance(new ResourceLocation(e.getKey()), e.getValue().getAsFloat());
            }
        }
        if (json.has("vulnerabilities")) {
            for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("vulnerabilities").entrySet()) {
                builder.vulnerability(new ResourceLocation(e.getKey()), e.getValue().getAsFloat());
            }
        }
        if (json.has("immunities")) {
            json.getAsJsonArray("immunities").forEach(e -> builder.immunity(new ResourceLocation(e.getAsString())));
        }
        if (json.has("blockedReactions")) {
            json.getAsJsonArray("blockedReactions").forEach(e -> builder.blacklistReaction(new ResourceLocation(e.getAsString())));
        }
        if (json.has("blockedPairs")) {
            for (JsonElement e : json.getAsJsonArray("blockedPairs")) {
                JsonObject pair = e.getAsJsonObject();
                builder.blacklistPair(new ResourceLocation(pair.get("primary").getAsString()),
                        new ResourceLocation(pair.get("secondary").getAsString()));
            }
        }
        return builder.build();
    }

    private static JsonObject reaction(String name) throws IOException {
        return json(REACTION_DIR.resolve(name + ".json"));
    }

    private static JsonObject json(Path path) throws IOException {
        assertTrue(Files.exists(path), path + " does not exist");
        return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static List<String> profileNames() throws IOException {
        return names(RESISTANCE_DIR);
    }

    private static List<String> reactionNames() throws IOException {
        return names(REACTION_DIR);
    }

    private static List<String> names(Path dir) throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            List<String> out = new ArrayList<>(files
                    .map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - ".json".length()))
                    .sorted()
                    .toList());
            assertFalse(out.isEmpty(), dir + " is empty");
            return out;
        }
    }

    private static Set<String> profiledEntityTypes() throws IOException {
        Set<String> types = new TreeSet<>();
        for (String name : profileNames()) {
            JsonElement entityType = json(RESISTANCE_DIR.resolve(name + ".json")).get("entityType");
            assertNotNull(entityType, name + ".json has no entityType");
            types.add(entityType.getAsString());
        }
        return types;
    }

    private static Path executorSrc(String simpleName) {
        return Path.of("src", "main", "java", "com", "ember", "duality", "element", "reaction",
                "executor", simpleName + ".java");
    }

    /** Mirrors the no-world, no-entity context helper the reaction balance suite uses. */
    private static ReactionContext context(ResourceLocation existing, ResourceLocation incoming) {
        ElementStorage storage = new ElementStorage();
        ElementAffliction existingAffliction =
                new ElementAffliction(existing, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        storage.setAfflictionDirect(existingAffliction);

        AfflictionSnapshot incomingSnapshot =
                new AfflictionSnapshot(incoming, 100, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());

        return new ReactionContext(null, existingAffliction, incomingSnapshot, storage, 0L, AfflictionSource.unknown());
    }
}
