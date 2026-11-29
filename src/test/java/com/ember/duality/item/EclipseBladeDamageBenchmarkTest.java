package com.ember.duality.item;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.ember.duality.item.AethernoxBowResourceWiringTest.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Eclipse Blade's numbers, and the two things they have to be at once.
 *
 * <p>The blade had a problem no test could have caught, because nothing was wrong: it declared
 * {@code Tiers.NETHERITE} plus 3, and a vanilla netherite sword declares {@code Tiers.NETHERITE} plus
 * 3, so the Legendary and the commodity both hit for exactly 8.0 and the only difference on the
 * tooltip was 0.2 attack speed. Everything that makes the blade a Legendary — the mark board, the
 * detonation, the forge ladder — is invisible at the moment a player compares the two, so it read as a
 * reskin before it had any chance to prove otherwise. The stat line went to 4, and the burst base to
 * 12 so the mark mechanic's share of the weapon did not shrink as the swing grew.
 *
 * <p>Both halves need a floor and a ceiling, and this suite asserts both:
 *
 * <ul>
 *   <li><b>Floor.</b> The blade must out-damage the sword it is smithed from by a margin a player can
 *       see without reading past the first tooltip line, and its mark mechanic must stay roughly a
 *       third of its output rather than being diluted by the harder, faster swing.</li>
 *   <li><b>Ceiling.</b> 24 is the largest number the blade can produce in one instant, and nothing in
 *       the mod may compound it. That is what keeps a full mark board 12% of the weakest vanilla boss
 *       instead of a deletion, and it is why {@code EclipseBladeEvents} gating Corrupted Edge on the
 *       direct entity is load-bearing rather than incidental.</li>
 * </ul>
 *
 * <p>Read out of the source rather than the class, for the reason {@link AethernoxBowResourceWiringTest}
 * gives: loading the item here throws {@code Not bootstrapped}. The arithmetic is genuinely recomputed
 * from the constants as they stand on disk, so a constant edited without a balance decision fails here
 * rather than silently moving the ceiling.
 */
class EclipseBladeDamageBenchmarkTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path BLADE_SRC = MAIN.resolve(Path.of("item", "EclipseBladeItem.java"));
    private static final Path EVENTS_SRC = MAIN.resolve(Path.of("item", "EclipseBladeEvents.java"));
    private static final Path PROVIDER_SRC =
            MAIN.resolve(Path.of("data", "ModGlobalLootModifierProvider.java"));

    /** {@code Tiers.NETHERITE.getAttackDamageBonus()}, and the point of damage every player has. */
    private static final double NETHERITE_TIER_DAMAGE = 4.0;
    private static final double VANILLA_BASE_ATTACK_DAMAGE = 1.0;
    private static final double VANILLA_BASE_ATTACK_SPEED = 4.0;

    /** What {@code Items.NETHERITE_SWORD} declares: {@code new SwordItem(Tiers.NETHERITE, 3, -2.4F, ...)}. */
    private static final double VANILLA_SWORD_DAMAGE_BONUS = 3.0;
    private static final double VANILLA_SWORD_SPEED_MODIFIER = -2.4;

    /**
     * The lowest maximum health of any vanilla boss — the Ender Dragon's. The Wither has 300 and the
     * Warden 500, so this is the number the blade's instantaneous ceiling has to be measured against if
     * "cannot delete a boss" is to mean anything.
     */
    private static final double WEAKEST_VANILLA_BOSS_HEALTH = 200.0;

    /**
     * The reaction system's own damage ceiling, owned and pinned by {@code ReactionDamageBalanceTest}
     * ({@code CEILING = 6.0f}, kept under its {@code DIAMOND_SWORD = 7.0f}). Restated here so the
     * blade's swing can be ordered against it; that suite is where the value itself is argued.
     */
    private static final double REACTION_CEILING = 6.0;

    /** {@code AethernoxBowChargedCadenceTest} derives and owns this. Restated to order the two weapons. */
    private static final double BOW_MAX_FORGE_DPS = 20.0;

    private static String blade;
    private static String events;
    private static String provider;

    @BeforeAll
    static void readSources() throws IOException {
        blade = Files.readString(BLADE_SRC, StandardCharsets.UTF_8);
        events = Files.readString(EVENTS_SRC, StandardCharsets.UTF_8);
        provider = Files.readString(PROVIDER_SRC, StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------
    // (1) The stat line is no longer the base sword's stat line
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(1) The blade out-hits the netherite sword it is smithed from, visibly")
    void statLineIsDistinctFromTheBaseSword() {
        double[] declared = swordDeclaration();
        assertEquals(4.0, declared[0], 1e-9,
                "The blade's attack damage bonus moved. At 3 it is arithmetically identical to a "
                        + "netherite sword and the weapon reads as a reskin, which is the whole thing "
                        + "this number was changed to fix.");
        assertEquals(-2.2, declared[1], 1e-9,
                "The blade's attack speed modifier moved. Buying the difference in swing rate instead of "
                        + "in damage would push this weapon into an attack-speed niche another item owns.");

        assertEquals(9.0, perHit(declared), 1e-9, "The blade's damage per swing");
        assertEquals(1.8, swingsPerSecond(declared), 1e-9, "The blade's swings per second");
        assertEquals(16.2, meleeDps(declared), 1e-9, "The blade's melee-only sustained output");

        double vanillaHit = NETHERITE_TIER_DAMAGE + VANILLA_SWORD_DAMAGE_BONUS + VANILLA_BASE_ATTACK_DAMAGE;
        double vanillaDps = vanillaHit * (VANILLA_BASE_ATTACK_SPEED + VANILLA_SWORD_SPEED_MODIFIER);
        assertEquals(8.0, vanillaHit, 1e-9, "A netherite sword's damage per swing");
        assertEquals(12.8, vanillaDps, 1e-9, "A netherite sword's sustained output");

        assertTrue(perHit(declared) > vanillaHit,
                "The blade hits for " + perHit(declared) + " and a netherite sword for " + vanillaHit
                        + ". A Legendary that does not beat its own base item on the one line a player "
                        + "reads before deciding to carry it has no way to advertise itself.");
        assertEquals(1.27, meleeDps(declared) / vanillaDps, 0.01,
                "Melee-only, the blade should be worth about 1.27x a netherite sword before a single "
                        + "mark is placed. Much less and the buff is invisible; much more and the mark "
                        + "board stops being the reason to carry it.");
    }

    @Test
    @DisplayName("(2) The identical-to-vanilla declaration cannot come back")
    void theOldIndistinguishableStatLineIsGone() {
        assertFalse(Pattern.compile("super\\(Tiers\\.NETHERITE,\\s*3\\s*,").matcher(blade).find(),
                "The blade declares Tiers.NETHERITE plus 3 again, which is exactly a netherite sword's "
                        + "declaration and the state this suite exists to keep it out of");
    }

    // ------------------------------------------------------------------
    // (3) The mark mechanic keeps its share of the weapon
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(3) The detonation is about a third of the output, and the melee buff did not dilute it")
    void detonationKeepsItsShareOfTheOutput() {
        double[] declared = swordDeclaration();
        double melee = meleeDps(declared);

        // The detonation is paced by whichever is slower: filling the board, or the cooldown. Five marks
        // at 1.8 swings a second is 2.78 seconds against a 1.5 second cooldown, so the board binds and the
        // cooldown is slack. If that ever inverts, the arithmetic below changes shape rather than value.
        double fillSeconds = constInt(blade, "MAX_MARKS") / swingsPerSecond(declared);
        double cooldownSeconds = constInt(blade, "COOLDOWN_TICKS") / 20.0;
        assertTrue(fillSeconds > cooldownSeconds,
                "Filling the board takes " + round(fillSeconds) + "s and the cooldown is "
                        + round(cooldownSeconds) + "s. While that holds the board paces the detonation; "
                        + "if it stops holding, every share below is computed against the wrong divisor.");

        double burstDps = fullAlignBurst() / fillSeconds;
        assertEquals(8.64, burstDps, 0.02, "The detonation's contribution per second at full alignment");
        assertEquals(24.84, melee + burstDps, 0.02,
                "The blade's total sustained output at full alignment. This is the repository's Legendary "
                        + "melee benchmark and other weapons are balanced against it, so moving it is a "
                        + "decision about the whole ladder rather than about one sword.");

        double share = burstDps / (melee + burstDps);
        assertEquals(0.348, share, 0.005,
                "The mark board should be about 35% of what the blade does. Melee carries the rest, which "
                        + "is right for a sword, but a mechanic worth less than a third of the weapon is "
                        + "not worth the five-hit setup it asks for.");

        // The dilution the burst raise exists to prevent: the same melee buff with the burst left at 10.
        double dilutedBurstDps = 10f * constFloat(blade, "BURST_MULT_FULL_ALIGN") / fillSeconds;
        double dilutedShare = dilutedBurstDps / (melee + dilutedBurstDps);
        assertEquals(0.308, dilutedShare, 0.005, "The share the mechanic would have had at the old base");
        assertTrue(share > dilutedShare,
                "Raising the swing to 9.0 while leaving the burst at 10 would have taken the mark board "
                        + "from " + round(share * 100) + "% of the weapon down to " + round(dilutedShare * 100)
                        + "% - the stat line quietly eating the mechanic, which is the opposite of what "
                        + "the buff was for. That is why the burst base moved with it.");
    }

    // ------------------------------------------------------------------
    // (4) The instantaneous ceiling, and that nothing compounds it
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(4) 24 is the most the blade can deal at once, and it cannot delete a boss")
    void instantaneousCeilingIsBossSafe() {
        assertEquals(12.0f, constFloat(blade, "BASE_BURST_DMG"), 1e-6, "The burst base");
        assertEquals(2.0f, constFloat(blade, "BURST_MULT_FULL_ALIGN"), 1e-6, "The full-alignment multiplier");
        assertEquals(1.75f, constFloat(blade, "BURST_MULT_EQUILIBRIUM"), 1e-6, "The equilibrium multiplier");

        double ceiling = fullAlignBurst();
        assertEquals(24.0, ceiling, 1e-6, "The largest instantaneous number the blade can produce");
        assertTrue(constFloat(blade, "BURST_MULT_FULL_ALIGN") > constFloat(blade, "BURST_MULT_EQUILIBRIUM"),
                "Full alignment must remain the larger multiplier, or the ceiling is the equilibrium one "
                        + "and every figure here is measured against the wrong branch");

        double fraction = ceiling / WEAKEST_VANILLA_BOSS_HEALTH;
        assertEquals(0.12, fraction, 1e-9, "A full board as a fraction of the weakest vanilla boss");
        int detonationsToKill = (int) Math.ceil(WEAKEST_VANILLA_BOSS_HEALTH / ceiling);
        assertTrue(detonationsToKill >= 9,
                "A full mark board is " + round(fraction * 100) + "% of the weakest vanilla boss, so a "
                        + "kill by detonation alone takes " + detonationsToKill + " of them. Fewer than "
                        + "nine and the blade is deleting bosses in a handful of right-clicks, which is "
                        + "the failure this ceiling exists to prevent.");

        // Non-target victims take half, which is the only other multiplier inside the blast.
        assertTrue(blade.contains("totalDmg * 0.5f"),
                "The splash falloff is what stops a crowd detonation being the ceiling times the crowd. "
                        + "If it has moved, the number above is no longer the ceiling.");
    }

    @Test
    @DisplayName("(5) Corrupted Edge cannot compound the burst, because the blast is not melee")
    void corruptedEdgeCannotReachTheBurst() {
        assertEquals(0.50f, constFloat(events, "UNHOLY_MAX_BONUS"), 1e-6,
                "Corrupted Edge's ceiling. This is the multiplier that must never reach the burst.");

        // The gate. The blast is dealt with indirectMagic(target, player), so its direct entity is the
        // target and never the player — which is precisely why this early return excludes it. Without the
        // guard the instantaneous ceiling would be 36 at full corruption rather than 24, and the
        // boss-safety arithmetic above would be wrong by nearly half a boss.
        assertTrue(events.contains("if (event.getSource().getDirectEntity() != player) return;"),
                "Corrupted Edge no longer gates on the player being the direct entity, so the detonation "
                        + "is inside its scope and the instantaneous ceiling is now "
                        + round(fullAlignBurst() * 1.5) + " rather than " + round(fullAlignBurst()));
        assertTrue(blade.contains("damageSources().indirectMagic(target, player)"),
                "The blast no longer uses indirectMagic(target, player). If it became a direct player "
                        + "source, Corrupted Edge would start multiplying it and the guard above would "
                        + "stop excluding it.");
    }

    // ------------------------------------------------------------------
    // (6) Where the blade sits against everything else
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(6) The blade out-hits the reaction ceiling, and the bow out-hits its bare swing")
    void orderingAgainstTheRestOfTheLadder() {
        double[] declared = swordDeclaration();

        assertTrue(perHit(declared) > REACTION_CEILING,
                "A single swing is worth " + perHit(declared) + " against the reaction system's "
                        + REACTION_CEILING + " ceiling. A Legendary weapon's ordinary hit has to beat the "
                        + "biggest number an elemental proc can produce, or the reactions are the weapon "
                        + "and the sword is just their delivery mechanism.");

        // The interesting half of the ranged/melee ordering: the bow beats the blade's bare swinging and
        // loses to the blade using its mechanic. That is the shape it should have — the reward for closing
        // to melee range is the mark board, not the stat line.
        double melee = meleeDps(declared);
        double total = melee + fullAlignBurst() / (constInt(blade, "MAX_MARKS") / swingsPerSecond(declared));
        assertTrue(melee < BOW_MAX_FORGE_DPS,
                "The blade's melee-only " + round(melee) + " has overtaken the bow's " + BOW_MAX_FORGE_DPS
                        + ". If swinging alone beats a max-forge bow then the mark board has stopped being "
                        + "the reason to be in melee range, and the blade is simply the better weapon.");
        assertTrue(total > BOW_MAX_FORGE_DPS,
                "The blade with its mechanic is worth " + round(total) + " against the bow's "
                        + BOW_MAX_FORGE_DPS + ". Melee has to out-damage ranged once the mechanic is in "
                        + "use, or there is no premium for the risk of being in reach.");
    }

    // ------------------------------------------------------------------
    // (7) The cost side: the recipe that pays for all of the above
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(7) The Fragment recipe is shaped, three Artifact Cores deep, and keeps the old chain")
    void fragmentRecipeIsTheHardenedOne() throws IOException {
        JsonObject fragment = json("data/duality/recipes/eclipse_fragment.json");
        assertEquals("minecraft:crafting_shaped", fragment.get("type").getAsString(),
                "The Fragment went back to shapeless, which drops the arrangement the guide describes");
        assertEquals(1, fragment.getAsJsonObject("result").get("count").getAsInt(),
                "The Fragment must yield exactly one");

        String keys = fragment.getAsJsonObject("key").toString();
        for (String required : new String[]{"duality:light_piece", "duality:dark_piece",
                "duality:artifact_core", "duality:divine_core", "duality:corrupted_core"}) {
            assertTrue(keys.contains(required),
                    "The Fragment recipe no longer consumes " + required + ". The first three are the "
                            + "chain LegendaryLadderRecipeWiringTest guards; the two cores are what make "
                            + "the recipe worth the buffed weapon.");
        }

        // Both new cores are themselves an Artifact Core plus themed materials, so the Fragment is three
        // Artifact Cores deep — which is the claim the guide and the loot-rate comment both rest on.
        for (String core : new String[]{"divine_core", "corrupted_core"}) {
            JsonObject recipe = json("data/duality/recipes/" + core + ".json");
            assertTrue(recipe.getAsJsonObject("key").toString().contains("duality:artifact_core"),
                    core + " no longer costs an Artifact Core, so the Fragment is not three deep and both "
                            + "the guide's \"three deep\" line and the End City rate cut lose their reason");
        }
    }

    @Test
    @DisplayName("(8) The End City route did not stay cheaper than the hardened recipe")
    void lootRouteWasCutWithTheRecipe() throws IOException {
        JsonObject shipped = json("data/duality/loot_modifiers/eclipse_fragment_end_city.json");
        assertEquals(0.02, shipped.get("chance").getAsDouble(), 1e-9,
                "The Fragment's End City rate moved. At the old 8% on a chest type that recurs once per "
                        + "End City ship, farming the End was strictly cheaper than a three-Artifact-Core "
                        + "craft, which would have made the hardened recipe a recipe nobody used.");

        // The generator has to agree or runData would write the old rate back over the shipped file.
        // LootModifierProviderParityTest owns that comparison in general; this one entry is restated here
        // because its rate is a balance decision rather than an alignment of generator with resource.
        Matcher m = Pattern.compile(
                        "add\\(\"eclipse_fragment_end_city\".*?ECLIPSE_FRAGMENT\\.get\\(\\),\\s*([0-9.]+)F",
                        Pattern.DOTALL)
                .matcher(provider);
        assertTrue(m.find(), "ModGlobalLootModifierProvider no longer declares eclipse_fragment_end_city");
        assertEquals(0.02, Double.parseDouble(m.group(1)), 1e-9,
                "The provider still generates the old rate, so running runData would undo the cut");
    }

    // ------------------------------------------------------------------
    // (9) What the player is told
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(9) The tooltip states the burst base rather than a multiplier of nothing")
    void tooltipStatesTheBurstBase() throws IOException {
        assertTrue(blade.contains("MAX_MARKS, plain(BASE_BURST_DMG), String.format(\"%.1f\", cooldown / 20.0)"),
                "The detonation header no longer passes the burst base. Without it the tooltip announces "
                        + "a x2 with nothing anywhere on it for the 2 to be twice of, so the detonation's "
                        + "size becomes a number the player can only learn by hitting something.");

        JsonObject lang = json("assets/duality/lang/en_us.json");
        String header = lang.get("item.duality.eclipse_blade.tooltip.detonate.header").getAsString();
        assertEquals(3, header.split("%s", -1).length - 1,
                "The detonation header is handed three arguments and its text has a different number of "
                        + "placeholders, so a number is dropped or renders raw: " + header);
        assertTrue(header.contains("damage"),
                "The header no longer labels the burst figure as damage, so it renders as a bare number "
                        + "between the mark count and the cooldown: " + header);
    }

    @Test
    @DisplayName("(10) The guide states the burst the blade deals, and the recipe it actually has")
    void guideMatchesTheWeapon() throws IOException {
        JsonObject entry = json("assets/duality/patchouli_books/duality_guide/en_us/entries/items/"
                + "eclipse_blade.json");
        StringBuilder prose = new StringBuilder();
        for (var page : entry.getAsJsonArray("pages")) {
            JsonObject object = page.getAsJsonObject();
            if (object.has("text")) {
                prose.append(object.get("text").getAsString()).append('\n');
            }
        }
        String text = prose.toString();

        assertTrue(text.contains("Base burst is $(o)12$()"),
                "The guide does not state the burst base the blade has");
        assertFalse(text.contains("Base burst is $(o)10$()"), "The guide still promises the old burst base");
        assertTrue(text.contains("$(o)24$()"),
                "The guide names the multiplier without ever naming the doubled figure, which is the "
                        + "number a player actually wants to know");

        assertFalse(text.contains("in any arrangement"),
                "The guide still tells players the Fragment is shapeless. It is a shaped recipe now, so "
                        + "that line sends them to a crafting table to fail.");
        for (String core : new String[]{"Divine Core", "Corrupted Core"}) {
            assertTrue(text.contains(core),
                    "The guide's Fragment page does not mention the " + core + ", which the recipe "
                            + "requires. PatchouliGuideIntegrityTest only checks quantities for the "
                            + "ingredients the prose names, so an unmentioned one is silently missing.");
        }
        assertFalse(text.contains("$(o)8%$() of End City treasure"),
                "The guide still advertises the old 8% End City rate");
        assertTrue(text.contains("$(o)2%$() of End City treasure"),
                "The guide does not state the End City rate the loot modifier actually rolls");
    }

    // ------------------------------------------------------------------
    // Arithmetic and source helpers
    // ------------------------------------------------------------------

    private static double perHit(double[] declared) {
        return NETHERITE_TIER_DAMAGE + declared[0] + VANILLA_BASE_ATTACK_DAMAGE;
    }

    private static double swingsPerSecond(double[] declared) {
        return VANILLA_BASE_ATTACK_SPEED + declared[1];
    }

    private static double meleeDps(double[] declared) {
        return perHit(declared) * swingsPerSecond(declared);
    }

    private static double fullAlignBurst() {
        return constFloat(blade, "BASE_BURST_DMG") * constFloat(blade, "BURST_MULT_FULL_ALIGN");
    }

    /**
     * The damage and attack-speed modifiers the blade hands {@code SwordItem}, as {@code {damage, speed}}.
     * Both come out of the one {@code super(...)} call, which is the only place either exists.
     */
    private static double[] swordDeclaration() {
        Matcher m = Pattern.compile("super\\(Tiers\\.NETHERITE,\\s*(-?[\\d.]+),\\s*(-?[\\d.]+)[fF]?\\s*,")
                .matcher(blade);
        assertTrue(m.find(),
                "The blade no longer declares its sword damage and speed where this suite reads them, so "
                        + "the melee half of every figure here cannot be computed");
        return new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))};
    }

    private static int constInt(String source, String name) {
        return Integer.parseInt(constant(source, name, "(-?\\d+)"));
    }

    private static float constFloat(String source, String name) {
        return Float.parseFloat(constant(source, name, "(-?[\\d.]+)[fF]?"));
    }

    /**
     * The literal a named constant is initialised to, matched only where the name is immediately
     * assigned — so the javadoc that discusses a constant is never mistaken for its declaration.
     */
    private static String constant(String source, String name, String value) {
        Matcher m = Pattern.compile("\\b" + Pattern.quote(name) + "\\s*=\\s*" + value).matcher(source);
        assertTrue(m.find(), "Missing constant " + name);
        return m.group(1);
    }

    private static String round(double value) {
        return String.format("%.1f", value);
    }
}
