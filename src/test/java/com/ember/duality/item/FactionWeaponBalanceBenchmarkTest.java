package com.ember.duality.item;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Headless balance benchmarks for the faction weapons.
 *
 * <p>These classes extend Minecraft item types, so loading them in an ordinary JVM test would require
 * Forge's bootstrapped runtime. Stat lines are therefore read out of the production source: constructor
 * arguments are converted into damage and DPS, and the source guards that implement a bounded mechanic are
 * asserted to still be there.
 *
 * <p>The tuning itself is not read that way any more. Every Legendary passive now keeps its numbers and its
 * rules in {@link LegendaryRules} or {@link SoulreaperRules}, which are deliberately Minecraft-free and can be
 * called from a plain JUnit run -- so a cap is proved by driving a board past it, a window by probing its
 * boundary tick, and a gate by exercising both sides of it. That is a stricter contract than a regex over a
 * constant declaration, which passes just as happily when a clamp is wired to the wrong bound.
 *
 * <p>There is no Heartsteel item or balance constant in this repository, so no compatibility assertion is
 * invented for it. A future implementation can add a source-backed check here when a real contract exists.
 */
class FactionWeaponBalanceBenchmarkTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path ITEMS = MAIN.resolve("item");

    private static final double NETHERITE_DAMAGE = 4.0;
    private static final double DIAMOND_DAMAGE = 3.0;
    private static final double BASE_DAMAGE = 1.0;
    private static final double BASE_ATTACK_SPEED = 4.0;

    private static final Map<String, String> WEAPONS = new LinkedHashMap<>();
    private static final Map<String, Double> EXPECTED_DAMAGE = new LinkedHashMap<>();
    private static final Map<String, Double> EXPECTED_SPEED = new LinkedHashMap<>();

    static {
        WEAPONS.put("Leviathan Fang", "LeviathanFangItem.java");
        WEAPONS.put("Stormchain", "StormchainItem.java");
        WEAPONS.put("Thunderheart", "ThunderheartItem.java");
        WEAPONS.put("Astral Fang", "AstralFangItem.java");
        WEAPONS.put("Umbral Edge", "UmbralEdgeItem.java");
        WEAPONS.put("Soulreaper", "SoulreaperItem.java");
        WEAPONS.put("Abyssal Cleaver", "AbyssalCleaverItem.java");
        WEAPONS.put("Godslayer's Pride", "GodslayersPrideItem.java");
        WEAPONS.put("Everguard", "EverguardItem.java");
        WEAPONS.put("Bloodfire Reaver", "BloodfireReaverItem.java");

        EXPECTED_DAMAGE.put("Leviathan Fang", 9.5);
        EXPECTED_DAMAGE.put("Stormchain", 8.5);
        EXPECTED_DAMAGE.put("Thunderheart", 11.5);
        EXPECTED_DAMAGE.put("Astral Fang", 7.5);
        EXPECTED_DAMAGE.put("Umbral Edge", 8.5);
        EXPECTED_DAMAGE.put("Soulreaper", 9.5);
        EXPECTED_DAMAGE.put("Abyssal Cleaver", 10.5);
        EXPECTED_DAMAGE.put("Godslayer's Pride", 12.0);
        EXPECTED_DAMAGE.put("Everguard", 9.0);
        EXPECTED_DAMAGE.put("Bloodfire Reaver", 8.5);

        EXPECTED_SPEED.put("Leviathan Fang", 2.0);
        EXPECTED_SPEED.put("Stormchain", 1.85);
        EXPECTED_SPEED.put("Thunderheart", 1.45);
        EXPECTED_SPEED.put("Astral Fang", 1.9);
        EXPECTED_SPEED.put("Umbral Edge", 2.0);
        EXPECTED_SPEED.put("Soulreaper", 1.75);
        EXPECTED_SPEED.put("Abyssal Cleaver", 1.45);
        EXPECTED_SPEED.put("Godslayer's Pride", 1.7);
        EXPECTED_SPEED.put("Everguard", 1.75);
        EXPECTED_SPEED.put("Bloodfire Reaver", 1.7);
    }

    private static final Pattern INT_CONSTANT = Pattern.compile(
            "(?:public\\s+|private\\s+|protected\\s+)?static\\s+final\\s+int\\s+(\\w+)\\s*=\\s*(-?\\d+)");
    private static final Pattern NUMBER_CONSTANT = Pattern.compile(
            "(?:public\\s+|private\\s+|protected\\s+)?static\\s+final\\s+(?:float|double)\\s+(\\w+)\\s*=\\s*(-?(?:\\d+(?:\\.\\d*)?|\\.\\d+))(?:[fFdD])?");
    private static final Pattern SWORD = Pattern.compile(
            "super\\s*\\(\\s*Tiers\\.(\\w+)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)\\s*,\\s*([^,\\s)]+)\\s*,");

    private static final Map<String, String> SOURCE = new LinkedHashMap<>();

    @BeforeAll
    static void readSources() throws IOException {
        for (String file : WEAPONS.values()) {
            SOURCE.put(file, Files.readString(ITEMS.resolve(file), StandardCharsets.UTF_8).replace("\r\n", "\n"));
        }
        SOURCE.put("VoidforgedAegisItem.java", Files.readString(ITEMS.resolve("VoidforgedAegisItem.java"),
                StandardCharsets.UTF_8).replace("\r\n", "\n"));
        SOURCE.put("AethernoxBowItem.java", Files.readString(ITEMS.resolve("AethernoxBowItem.java"),
                StandardCharsets.UTF_8).replace("\r\n", "\n"));
        SOURCE.put("EclipseBladeItem.java", Files.readString(ITEMS.resolve("EclipseBladeItem.java"),
                StandardCharsets.UTF_8).replace("\r\n", "\n"));
        SOURCE.put("EclipseBladeEvents.java", Files.readString(ITEMS.resolve("EclipseBladeEvents.java"),
                StandardCharsets.UTF_8).replace("\r\n", "\n"));
        SOURCE.put("BloodfireReaverEvents.java", Files.readString(ITEMS.resolve("BloodfireReaverEvents.java"),
                StandardCharsets.UTF_8).replace("\r\n", "\n"));
        SOURCE.put("AbyssalCleaverEvents.java", Files.readString(ITEMS.resolve("AbyssalCleaverEvents.java"),
                StandardCharsets.UTF_8).replace("\r\n", "\n"));
        SOURCE.put("ThunderheartEvents.java", Files.readString(ITEMS.resolve("ThunderheartEvents.java"),
                StandardCharsets.UTF_8).replace("\r\n", "\n"));
        SOURCE.put("FactionWeaponTooltip.java", Files.readString(ITEMS.resolve("FactionWeaponTooltip.java"),
                StandardCharsets.UTF_8).replace("\r\n", "\n"));
        // The Pride's arithmetic lives here since the GodslayerRules extraction, same as the eight
        // Legendaries live in LegendaryRules.
        SOURCE.put("GodslayerRules.java", Files.readString(ITEMS.resolve("GodslayerRules.java"),
                StandardCharsets.UTF_8).replace("\r\n", "\n"));
    }

    @Test
    @DisplayName("Faction weapons expose a consistent cosmetic identity without alignment gating")
    void factionWeaponIdentityIsExplicitAndCosmeticOnly() {
        Map<String, String> identity = new LinkedHashMap<>();
        identity.put("LeviathanFangItem.java", "Affinity.LIGHT, EquipmentRarity.LEGENDARY");
        identity.put("StormchainItem.java", "Affinity.LIGHT, EquipmentRarity.LEGENDARY");
        identity.put("ThunderheartItem.java", "Affinity.LIGHT, EquipmentRarity.LEGENDARY");
        identity.put("AstralFangItem.java", "Affinity.LIGHT, EquipmentRarity.LEGENDARY");
        identity.put("UmbralEdgeItem.java", "Affinity.DARK, EquipmentRarity.LEGENDARY");
        identity.put("SoulreaperItem.java", "Affinity.DARK, EquipmentRarity.LEGENDARY");
        identity.put("AbyssalCleaverItem.java", "Affinity.DARK, EquipmentRarity.LEGENDARY");
        identity.put("GodslayersPrideItem.java", "Affinity.DARK, EquipmentRarity.MYTHIC");
        // The Aegis is the one entry that also pins a category. It is a SwordItem with sword damage, so
        // nothing about the code would stop the shared block from calling it a Weapon, and its whole payout
        // is gated on holding a block -- the label has to say Shielding or the tooltip argues against the
        // item. Pinned here rather than trusted to the default so a later refactor cannot quietly drop the
        // fourth argument and take the category back to Weapon without a red test.
        identity.put("VoidforgedAegisItem.java", "Affinity.BALANCED, EquipmentRarity.LEGENDARY,\n"
                + "                FactionWeaponTooltip.ItemType.SHIELDING");
        identity.put("EverguardItem.java", "Affinity.BALANCED, EquipmentRarity.LEGENDARY");
        identity.put("BloodfireReaverItem.java", "Affinity.BALANCED, EquipmentRarity.LEGENDARY");

        for (Map.Entry<String, String> entry : identity.entrySet()) {
            String source = source(entry.getKey());
            assertContains(source, "FactionWeaponTooltip.appendIdentity(tooltip, " + entry.getValue() + ");",
                    entry.getKey() + " lost its faction/tier identity block");
            assertFalse(source.contains("canEquip") || source.contains("isBlockedBy")
                            || source.contains("isSuppressedBy"),
                    entry.getKey() + " must not turn its cosmetic affinity into an alignment restriction");
        }

        assertContains(source("EclipseBladeItem.java"),
                "FactionWeaponTooltip.appendDualIdentity(tooltip, EquipmentRarity.LEGENDARY);",
                "Eclipse Blade lost its dual-faction identity");
        assertContains(source("AethernoxBowItem.java"),
                "FactionWeaponTooltip.appendDualIdentity(tooltip, EquipmentRarity.LEGENDARY);",
                "Aethernox Bow lost its dual-faction identity");

        String tooltip = source("FactionWeaponTooltip.java");
        assertContains(tooltip, "Type: ", "Weapon category is not presented");
        assertContains(tooltip, "type.label()",
                "The Type line must render the item's own category instead of a hardcoded label");
        assertContains(tooltip, "WEAPON(\"Weapon\")",
                "Weapon must stay the category every other faction weapon gets by default");
        assertContains(tooltip, "SHIELDING(\"Shielding\")", "The Shielding category label is missing");
        assertContains(tooltip, "rarity.label()", "Duality rarity is not presented");
        assertContains(tooltip, "Cosmetic affinity", "Alignment presentation must remain explicitly cosmetic");
    }

    @Test
    @DisplayName("Faction weapon stat lines stay inside their intended progression")
    void factionDamageProgressionHasNoExtremeOutliers() {
        double minimumDps = Double.POSITIVE_INFINITY;
        double maximumDps = Double.NEGATIVE_INFINITY;

        for (Map.Entry<String, String> entry : WEAPONS.entrySet()) {
            double[] stats = swordStats(SOURCE.get(entry.getValue()), entry.getKey());
            assertEquals(EXPECTED_DAMAGE.get(entry.getKey()), stats[0], 1e-9,
                    entry.getKey() + " damage moved outside its specified progression point");
            assertEquals(EXPECTED_SPEED.get(entry.getKey()), stats[1], 1e-9,
                    entry.getKey() + " attack speed moved outside its specified progression point");

            double dps = stats[0] * stats[1];
            minimumDps = Math.min(minimumDps, dps);
            maximumDps = Math.max(maximumDps, dps);
        }

        assertEquals(14.25, minimumDps, 1e-9, "Astral Fang is the intended low end of the v3.0.0 faction line");
        assertEquals(20.4, maximumDps, 1e-9, "Godslayer's Pride base is the intended raw-melee high end in v3.0.0");
        assertTrue(maximumDps / minimumDps < 1.6,
                "A faction weapon has become an accidental raw-stat outlier: " + minimumDps + ".."
                        + maximumDps + " DPS");

        String aegis = source("VoidforgedAegisItem.java");
        assertTrue(aegis.contains("extends ShieldItem"), "v3.2.0 Voidforged Aegis must be a pure ShieldItem");
        assertFalse(aegis.contains("Attributes.ATTACK_DAMAGE"), "v3.2.0 Voidforged Aegis must grant zero ATTACK_DAMAGE");
    }

    @Test
    @DisplayName("Proc cooldowns and charge windows remain positive and intentionally paced")
    void cooldownContractsRemainPositive() {
        String eclipse = source("EclipseBladeItem.java");
        String bow = source("AethernoxBowItem.java");

        int leviathanCooldown = LegendaryRules.Leviathan.COOLDOWN_TICKS;
        int stormCooldown = LegendaryRules.Stormchain.COOLDOWN_TICKS;
        int umbralCooldown = LegendaryRules.Umbral.COOLDOWN_TICKS;
        int cleaverCooldown = LegendaryRules.Abyssal.SHRED_COOLDOWN;
        int eclipseCooldown = com.ember.duality.eclipse.EclipseMartialState.TIER3_COOLDOWN_BASE;
        int eclipseAbsoluteCooldown = com.ember.duality.eclipse.EclipseMartialState.TIER3_COOLDOWN_ABSOLUTE;
        int bowCooldown = intConstant(bow, "COOLDOWN_CHARGED");

        for (int cooldown : new int[]{leviathanCooldown, stormCooldown, umbralCooldown,
                cleaverCooldown, eclipseCooldown, eclipseAbsoluteCooldown, bowCooldown}) {
            assertTrue(cooldown > 0, "A proc cooldown became zero or negative: " + cooldown);
        }
        assertEquals(120, leviathanCooldown);
        assertEquals(80, stormCooldown);
        assertEquals(60, umbralCooldown);
        assertEquals(240, cleaverCooldown);
        assertEquals(120, eclipseCooldown);
        assertEquals(100, eclipseAbsoluteCooldown);
        assertEquals(25, bowCooldown);

        assertTrue(leviathanCooldown > LegendaryRules.Leviathan.WINDOW_TICKS,
                "Leviathan's proc cooldown must remain longer than its hit window");
        assertTrue(cleaverCooldown > LegendaryRules.Abyssal.SHRED_DURATION,
                "Abyssal Shred's lockout must outlast the window it opens, or the window can be refreshed");
        assertTrue(intConstant(bow, "CHARGE_TICKS") > bowCooldown,
                "Aethernox's charged draw and recharge are consecutive contracts, not one number");

        // Passive execute remains purely threshold-gated (no cooldown). Only the v3.0.0 RMB active skill
        // Soul Harvest Arc uses HARVEST_COOLDOWN_TICKS.
        String srSource = source("SoulreaperItem.java");
        int execStart = srSource.indexOf("public static boolean tryExecute(");
        assertTrue(execStart >= 0, "SoulreaperItem.tryExecute must exist");
        String execBody = srSource.substring(execStart, Math.min(srSource.length(), execStart + 1200));
        assertFalse(execBody.contains("COOLDOWN"),
                "Soulreaper's passive execute is threshold-gated, not cooldown-gated");
    }

    @Test
    @DisplayName("Every stack, target, and trophy mechanic has a finite explicit cap")
    void stackCapsAreFinite() {
        Map<String, Integer> caps = new LinkedHashMap<>();
        caps.put("Astral Fang Light stacks", LegendaryRules.AstralFang.MAX_STACKS);
        caps.put("Stormchain chain targets", LegendaryRules.Stormchain.MAX_TARGETS);
        caps.put("Voidforged Aegis Void Ward", LegendaryRules.Aegis.MAX_STACKS);
        caps.put("Everguard Brace", LegendaryRules.Everguard.MAX_STACKS);
        caps.put("Bloodfire Seething", LegendaryRules.Bloodfire.SEETHING_MAX);
        caps.put("Bloodfire Phantom", LegendaryRules.Bloodfire.PHANTOM_MAX);
        caps.put("Soulreaper souls", SoulreaperRules.MAX_SOULS);
        caps.put("Godslayer trophies", intConstant(source("GodslayerRules.java"), "MAX_TROPHIES"));
        caps.put("Eclipse Ki tiers", com.ember.duality.eclipse.EclipseMartialState.MAX_QI_TIERS);

        for (Map.Entry<String, Integer> entry : caps.entrySet()) {
            int cap = entry.getValue();
            assertTrue(cap > 0 && cap <= 15,
                    entry.getKey() + " cap is not a finite intended gameplay bound: " + cap);
        }

        assertEquals(15, intConstant(source("GodslayerRules.java"), "MAX_TROPHIES"),
                "Godslayer's exact kill/trophy cap changed");

        // Each ceiling is driven past, and each floor driven under. A clamp wired to the wrong bound satisfies
        // a string search for "Math.min(MAX_STACKS" and still lets a board grow; only a call with an over-cap
        // argument can tell the difference.
        assertEquals(LegendaryRules.AstralFang.MAX_STACKS, LegendaryRules.AstralFang.clampStacks(999),
                "Astral Fang can count unlimited Light equipment");
        assertEquals(0, LegendaryRules.AstralFang.clampStacks(-7));
        assertEquals(LegendaryRules.Aegis.MAX_STACKS, LegendaryRules.Aegis.clampStacks(999),
                "Void Ward can grow beyond its finite stack ceiling");
        assertEquals(0, LegendaryRules.Aegis.clampStacks(-7));
        assertEquals(SoulreaperRules.MAX_SOULS, SoulreaperRules.clampSouls(999),
                "Soul Reaped can grow beyond its ten-stack ceiling");
        assertEquals(0, SoulreaperRules.clampSouls(-7));
        assertEquals(SoulreaperRules.MAX_SOULS, SoulreaperRules.gainSoul(SoulreaperRules.MAX_SOULS),
                "An eleventh soul must not create an eleventh stack");
        assertEquals(LegendaryRules.Bloodfire.SEETHING_MAX,
                LegendaryRules.Bloodfire.seethingAfterKill(999),
                "A kill can push Seething beyond its ceiling");
        assertEquals(LegendaryRules.Bloodfire.PHANTOM_MAX,
                LegendaryRules.Bloodfire.phantomAfterKill(999, LegendaryRules.Bloodfire.SEETHING_MAX),
                "A kill can push Phantom beyond its ceiling");

        assertFalse(source("AbyssalCleaverItem.java").contains("MAX_STACKS"),
                "Abyssal Shred must stay a single bounded window, not a stack board");
    }

    @Test
    @DisplayName("Percentage bonuses and reductions cannot exceed their intended maxima")
    void percentageBonusesStayWithinCaps() {
        String eclipseEvents = source("EclipseBladeEvents.java");

        double astralSpeed = LegendaryRules.AstralFang.speedBonus(LegendaryRules.AstralFang.MAX_STACKS);
        double astralPhysical = LegendaryRules.AstralFang.physicalBonus(LegendaryRules.AstralFang.MAX_STACKS);
        double astralLight = LegendaryRules.AstralFang.lightOnHit(LegendaryRules.AstralFang.MAX_STACKS);
        assertEquals(0.40, astralSpeed, 1e-6);
        assertEquals(0.25, astralPhysical, 1e-6);
        assertEquals(3.25, astralLight, 1e-6);
        assertTrue(astralSpeed <= 1.0 && astralPhysical <= 1.0);

        double aegisArmor = LegendaryRules.Aegis.physicalReduction(LegendaryRules.Aegis.MAX_STACKS);
        double aegisMagic = LegendaryRules.Aegis.magicReduction(LegendaryRules.Aegis.MAX_STACKS);
        double brace = LegendaryRules.Everguard.bonusFraction(LegendaryRules.Everguard.MAX_STACKS);
        double seething = LegendaryRules.Bloodfire.attackSpeedBonus(LegendaryRules.Bloodfire.SEETHING_MAX);
        assertEquals(0.42, aegisArmor, 1e-6);
        assertEquals(0.42, aegisMagic, 1e-6);
        assertEquals(0.48, brace, 1e-6);
        assertEquals(0.50, seething, 1e-6);
        assertEquals(0.50, LegendaryRules.Abyssal.SHRED_AMPLIFY, 1e-6);
        assertTrue(aegisArmor <= 1.0 && aegisMagic <= 1.0 && brace <= 1.0 && seething <= 1.0);

        // Called past the ceiling, which is the specific abuse this method is named for: a bonus that keeps
        // growing once the board is full is exactly what "cannot exceed their intended maxima" forbids, and a
        // constant declaration cannot say either way.
        assertEquals(aegisArmor, LegendaryRules.Aegis.physicalReduction(500), 1e-9);
        assertEquals(aegisMagic, LegendaryRules.Aegis.magicReduction(500), 1e-9);
        assertEquals(brace, LegendaryRules.Everguard.bonusFraction(500), 1e-9);
        assertEquals(seething, LegendaryRules.Bloodfire.attackSpeedBonus(500), 1e-9);
        assertEquals(astralSpeed, LegendaryRules.AstralFang.speedBonus(500), 1e-9);
        assertEquals(astralPhysical, LegendaryRules.AstralFang.physicalBonus(500), 1e-9);
        assertEquals(astralLight, LegendaryRules.AstralFang.lightOnHit(500), 1e-9);

        // GodslayerRules, not GodslayersPrideItem: the arithmetic moved to the Minecraft-free rules
        // class in the same extraction the eight Legendaries already had, so the numbers are read
        // from their single home. bonusFor is driven directly below in the tier-contract suite.
        double godslayerBonus = GodslayerRules.bonusFraction(GodslayerRules.MAX_TROPHIES);
        assertEquals(0.375, godslayerBonus, 1e-9);
        assertTrue(godslayerBonus <= 1.0);
        assertEquals(6.0, GodslayerRules.MAX_BONUS_PER_HIT, 1e-9);

        assertEquals(0.50, numberConstant(eclipseEvents, "UNHOLY_MAX_BONUS"), 1e-9);
        assertEquals(0.10, numberConstant(eclipseEvents, "HOLY_MAX_PENALTY"), 1e-9);
        assertTrue(numberConstant(eclipseEvents, "UNHOLY_MAX_BONUS") <= 1.0);
        assertTrue(numberConstant(eclipseEvents, "HOLY_MAX_PENALTY") <= 1.0);
    }

    @Test
    @DisplayName("Soulreaper execute and Godslayer progression retain their safety limits")
    void executeAndGodslayerLimitsRemainIntact() {
        String soulreaper = source("SoulreaperItem.java");

        // The old contract was two fixed thresholds and a twenty-point damage cap. It is obsolete because the
        // mechanic is no longer a damage event at all: the threshold scales with Soul Reaped stacks and the
        // effect is a kill. The replacement is the whole table, both ends of it, and the absence of any damage
        // number for a true execute to be capped by.
        assertEquals(0.05, SoulreaperRules.threshold(0), 1e-6,
                "The execute floor is a stated five percent of current health");
        assertEquals(0.10, SoulreaperRules.threshold(SoulreaperRules.MAX_SOULS), 1e-6,
                "The execute ceiling is a stated ten percent of current health");
        assertEquals(100, SoulreaperRules.MAX_PERMILLE,
                "The stated ceiling and the derived one must be the same number");
        assertTrue(SoulreaperRules.threshold(SoulreaperRules.MAX_SOULS + 50)
                        <= SoulreaperRules.threshold(SoulreaperRules.MAX_SOULS),
                "Souls past the cap must not loosen the execute threshold");
        for (int souls = 0; souls < SoulreaperRules.MAX_SOULS; souls++) {
            assertTrue(SoulreaperRules.threshold(souls) < SoulreaperRules.threshold(souls + 1),
                    "The execute threshold must rise strictly with each soul: " + souls);
            assertTrue(SoulreaperRules.threshold(souls) <= 0.10,
                    "No point on the table may exceed the stated ceiling: " + souls);
        }

        assertFalse(soulreaper.contains("EXECUTE_CAP"),
                "A true execute has no maximum damage, so it must not carry a damage cap constant");
        assertFalse(soulreaper.contains(".hurt("),
                "The execute must not be implemented as a damage event");
        assertContains(soulreaper, "SoulreaperRules.tryExecute(",
                "Soulreaper no longer routes its execute through the tested rule");
        assertContains(soulreaper,
                "SoulreaperRules.isExecutable(target.getHealth(), target.getMaxHealth(), souls(stack))",
                "The execute must be evaluated against the target's current health at the moment of the check");

        // The Pride's numbers live in GodslayerRules now; the cap call itself is driven as arithmetic
        // (bonusFor(24) == 6.0) in the tier-contract suite rather than grepped as a source string.
        String godslayerRules = source("GodslayerRules.java");
        assertEquals(15, intConstant(godslayerRules, "MAX_TROPHIES"));
        assertEquals(6.0, numberConstant(godslayerRules, "MAX_BONUS_PER_HIT"), 1e-9);
        assertContains(godslayerRules, "Math.min(MAX_BONUS_PER_HIT",
                "Godslayer's universal bonus no longer has its per-hit cap");
        assertEquals(6.0, GodslayerRules.bonusFor(24.0f, GodslayerRules.MAX_TROPHIES), 1e-6,
                "the cap must actually bind on a large damage instance, not merely be declared");
        assertEquals(3.0, GodslayerRules.bonusFor(8.0f, GodslayerRules.MAX_TROPHIES), 1e-6,
                "the weapon's own full-strength swing must pay in full under the cap");
    }

    @Test
    @DisplayName("Phantom Hit is finite, single-slot, and cannot recurse into melee procs")
    void phantomHitIsBoundedAndNonRecursive() {
        String item = source("BloodfireReaverItem.java");
        String events = source("BloodfireReaverEvents.java");

        int seething = LegendaryRules.Bloodfire.SEETHING_MAX;
        int phantom = LegendaryRules.Bloodfire.PHANTOM_MAX;
        int delay = LegendaryRules.Bloodfire.PHANTOM_DELAY;
        int duration = LegendaryRules.Bloodfire.PHANTOM_DURATION;
        double damage = LegendaryRules.Bloodfire.PHANTOM_DAMAGE;
        assertTrue(seething > 0 && phantom > 0 && delay > 0 && duration > 0 && damage > 0.0);
        assertTrue(seething <= 5 && phantom <= 3 && duration <= 160,
                "Phantom's accumulation is no longer bounded by its intended finite boards");
        assertEquals(3, delay);
        assertEquals(7.0, damage, 1e-6);
        assertTrue(duration > LegendaryRules.Bloodfire.SEETHING_DURATION,
                "Phantom can only be built while Seething is full, so its window must outlast Seething's");

        assertContains(item, "WeaponStacks.clear(player, KEY_PHANTOM, player.getUUID())",
                "Phantom stacks are not consumed before a Phantom Hit is scheduled");
        assertContains(events, "pending.putLong(PENDING_AT, now + BloodfireReaverItem.PHANTOM_DELAY)",
                "Phantom Hit no longer has a finite delayed delivery");
        assertContains(events, "player.getPersistentData().put(BloodfireReaverItem.KEY_PENDING, pending)",
                "Phantom Hit lost its single pending-slot mechanism");
        assertContains(events, "data.remove(BloodfireReaverItem.KEY_PENDING)",
                "Pending Phantom state is not cleared before delivery");
        assertContains(events, "DualityDamageTypes.strike(target, player, BloodfireReaverItem.PHANTOM_DAMAGE)",
                "Phantom Hit no longer uses its fixed bounded damage instance");
        assertFalse(events.contains("hurtEnemy("),
                "Phantom delivery must not call item hurtEnemy and recursively trigger melee mechanics");

        // Kill momentum is the second way onto both boards, and a Phantom Hit can kill -- so the grant is
        // genuinely reachable from inside a Phantom Hit. It still cannot loop, because it writes counters and
        // nothing else: no schedule, no delivery, and the per-corpse flag goes in before the grant so one death
        // pays once however many times the hook fires.
        assertContains(events, "public static void onDeath(LivingDeathEvent event)",
                "Kill momentum is no longer driven off the death itself");
        assertContains(events, "data.putBoolean(KEY_CREDITED, true)",
                "A death can be banked more than once without its per-corpse credit flag");
        assertTrue(events.indexOf("data.putBoolean(KEY_CREDITED, true)")
                        < events.indexOf("WeaponStacks.add(player, BloodfireReaverItem.KEY_SEETHING"),
                "The per-corpse credit flag must be written before the grant, not after");
        assertTrue(LegendaryRules.Bloodfire.grantsMomentum(true, false, false),
                "A first kill with the Reaver in the main hand must pay momentum");
        assertFalse(LegendaryRules.Bloodfire.grantsMomentum(true, false, true),
                "An already-credited death must not pay a second time");
        assertFalse(LegendaryRules.Bloodfire.grantsMomentum(false, false, false),
                "A kill made without the Reaver in the main hand must not pay momentum");
        assertFalse(LegendaryRules.Bloodfire.grantsMomentum(true, true, false),
                "A wielder who killed themselves must not pay themselves momentum");
        assertEquals(phantom, LegendaryRules.Bloodfire.phantomAfterKill(phantom, seething),
                "A kill at a full Phantom board must not push it past its ceiling");
        assertEquals(0, LegendaryRules.Bloodfire.phantomAfterKill(0, seething - 1),
                "A kill that leaves Seething short of full must not bank a Phantom charge");
    }

    @Test
    @DisplayName("Stormchain Charge and Thunderheart Energize have finite full bars")
    void chargeAndEnergizeCannotAccumulateWithoutBound() {
        String stormchain = source("StormchainItem.java");
        String thunderheart = source("ThunderheartItem.java");

        int chargeFull = LegendaryRules.Stormchain.CHARGE_FULL;
        int chargeMin = LegendaryRules.Stormchain.CHARGE_PER_HIT_MIN;
        int chargeMax = LegendaryRules.Stormchain.CHARGE_PER_HIT_MAX;
        int energizeFull = LegendaryRules.Thunderheart.ENERGIZE_FULL;
        int energizeMin = LegendaryRules.Thunderheart.ENERGIZE_PER_HIT_MIN;
        int energizeMax = LegendaryRules.Thunderheart.ENERGIZE_PER_HIT_MAX;

        assertEquals(100, chargeFull);
        assertEquals(10, chargeMin);
        assertEquals(25, chargeMax);
        assertEquals(100, energizeFull);
        assertEquals(10, energizeMin);
        assertEquals(25, energizeMax);
        assertTrue(chargeMin > 0 && chargeMin <= chargeMax && chargeMax <= chargeFull);
        assertTrue(energizeMin > 0 && energizeMin <= energizeMax && energizeMax <= energizeFull);

        // Thunderheart's charge staging is explicitly out of scope for the balance pass, so it is pinned rather
        // than merely bounded: four hits at the top of the gain range, ten at the bottom, unchanged.
        assertEquals(4, LegendaryRules.Thunderheart.fastestHitsToFull(),
                "Thunderheart's fastest ramp to a full bar moved");
        assertEquals(10, LegendaryRules.Thunderheart.slowestHitsToFull(),
                "Thunderheart's slowest ramp to a full bar moved");

        assertContains(stormchain, "Mth.clamp(tag.getInt(KEY_CHARGE), 0, CHARGE_FULL)",
                "Stormchain Charge is no longer clamped when read");
        assertContains(stormchain, "Mth.clamp(value, 0, CHARGE_FULL)",
                "Stormchain Charge is no longer clamped when stored");
        assertContains(thunderheart, "Mth.clamp(tag.getInt(KEY_ENERGIZE), 0, ENERGIZE_FULL)",
                "Thunderheart Energize is no longer clamped when read");
        assertContains(thunderheart, "Mth.clamp(value, 0, ENERGIZE_FULL)",
                "Thunderheart Energize is no longer clamped when stored");
    }

    @Test
    @DisplayName("Thunderheart's release VFX is synchronized at tick 0 with a bounded trailing echo")
    void thunderheartReleaseRemainsStagedAndBounded() {
        String item = source("ThunderheartItem.java");
        String events = source("ThunderheartEvents.java");

        assertContains(item, "ThunderheartEvents.schedule(player, target)",
                "Thunderheart no longer routes its energized strike through the synchronized release presentation");
        assertContains(events, "private static final int RELEASE_TICKS = 4",
                "Thunderheart's trailing echo lost its v3.0.0 bounded lifetime");
        assertContains(events, "release(level, x, y, z);",
                "Thunderheart must fire its synchronized tick-0 release immediately on schedule");
        assertContains(events, "FactionWeaponVfxPacket.KIND_THUNDERHEART_SLAM",
                "Thunderheart must broadcast the synchronized lightning pillar VFX packet");
        assertContains(events, "ParticleTypes.FLASH",
                "Thunderheart's release has no distinct flash impact");
        assertContains(events, "data.remove(KEY_PENDING)",
                "Thunderheart's trailing VFX state is not cleaned up");
    }

    @Test
    @DisplayName("Abyssal Shred stays one bounded window and Light equipment stacks remain capped")
    void cleaverShredAndLightStacksHaveExplicitMaximums() {
        String cleaver = source("AbyssalCleaverItem.java");
        String cleaverEvents = source("AbyssalCleaverEvents.java");
        String astral = source("AstralFangItem.java");

        // The old contract was five armour-shred stacks worth 6% each, and it is obsolete because the mechanic
        // is gone: Abyssal Shred is now a single vulnerability window. The stricter replacement is that the
        // window is finite, that its lockout outlasts it -- so it cannot be refreshed into permanence -- and
        // that its two source gates work on both sides.
        int duration = LegendaryRules.Abyssal.SHRED_DURATION;
        int cooldown = LegendaryRules.Abyssal.SHRED_COOLDOWN;
        assertEquals(100, duration, "Abyssal Shred is a five-second window");
        assertEquals(240, cooldown, "Abyssal Shred is on a twelve-second lockout");
        assertEquals(0.50, LegendaryRules.Abyssal.SHRED_AMPLIFY, 1e-6);
        assertTrue(cooldown > duration,
                "A lockout no longer than the window it opens is a permanent vulnerability");

        assertTrue(LegendaryRules.Abyssal.active(0L, duration),
                "The window must be open while it lasts");
        assertTrue(LegendaryRules.Abyssal.active(duration - 1, duration),
                "The window must still be open on its final tick");
        assertFalse(LegendaryRules.Abyssal.active(duration, duration),
                "The window must close at its expiry rather than one tick late");
        assertFalse(LegendaryRules.Abyssal.active(duration + 1000L, duration),
                "An expired window must stay closed");

        assertTrue(LegendaryRules.Abyssal.amplifies(true, false),
                "An ordinary hit from a living attacker inside the window must be amplified");
        assertFalse(LegendaryRules.Abyssal.amplifies(false, false),
                "Damage with no living attacker must not be amplified");
        assertFalse(LegendaryRules.Abyssal.amplifies(true, true),
                "A kill command or the void must not be amplified");
        assertEquals(15.0, LegendaryRules.Abyssal.amplify(10f, true, true), 1e-6,
                "A hit inside an open window must be amplified by exactly the stated fraction");
        assertEquals(10.0, LegendaryRules.Abyssal.amplify(10f, true, false), 1e-6,
                "A hit that fails the source gate must be left alone");
        assertEquals(10.0, LegendaryRules.Abyssal.amplify(10f, false, true), 1e-6,
                "A hit outside the window must be left alone");

        assertFalse(cleaver.contains("MAX_STACKS"),
                "Abyssal Shred must not reintroduce a stack board");
        assertContains(cleaver, "target.getPersistentData().putLong(KEY_SHRED, now + SHRED_DURATION)",
                "Abyssal Shred no longer stamps a fixed-length window on the target");
        assertContains(cleaver, "WeaponStacks.ready(player, KEY_COOLDOWN, now, SHRED_COOLDOWN)",
                "Abyssal Shred can be reapplied without waiting out its lockout");
        assertContains(cleaverEvents, "KEY_SHRED_MULT",
                "Abyssal Shred no longer supports Sunder Wave's per-target shred multiplier override");
        assertContains(cleaverEvents, "LegendaryRules.Abyssal.amplify(event.getAmount(), true, true)",
                "Abyssal Shred no longer pays out through the tested rule");

        assertEquals(5, LegendaryRules.AstralFang.MAX_STACKS,
                "Astral Fang no longer declares the five-slot Light stack ceiling");
        assertEquals(5, LegendaryRules.AstralFang.clampStacks(9),
                "Astral Fang can count unlimited Light equipment");
        assertEquals(0, LegendaryRules.AstralFang.clampStacks(-1),
                "A negative Light count must floor at zero rather than subtract");
        assertContains(astral, "LegendaryRules.AstralFang.clampStacks(light)",
                "Astral Fang no longer clamps its Light count through the tested rule");
    }

    @Test
    @DisplayName("Defensive stacking stays finite and applies one branch per damage instance")
    void defensiveBonusesDoNotCompoundWithoutLimit() {
        String aegis = source("VoidforgedAegisItem.java");
        String everguard = source("EverguardItem.java");

        int aegisCap = LegendaryRules.Aegis.MAX_STACKS;
        double aegisPhysical = LegendaryRules.Aegis.physicalReduction(aegisCap);
        double aegisMagic = LegendaryRules.Aegis.magicReduction(aegisCap);
        double everguardMaximum = LegendaryRules.Everguard.bonusFraction(
                LegendaryRules.Everguard.MAX_STACKS);

        assertEquals(0.42, aegisPhysical, 1e-6);
        assertEquals(0.42, aegisMagic, 1e-6);
        assertEquals(0.48, everguardMaximum, 1e-6);
        assertTrue(aegisPhysical < 1.0 && aegisMagic < 1.0 && everguardMaximum < 1.0);

        // Both boards driven past their ceiling and under their floor, rather than grepped for a clamp. This is
        // the assertion that actually forbids compounding: a board that keeps counting is a board that keeps
        // reducing.
        assertEquals(aegisPhysical, LegendaryRules.Aegis.physicalReduction(9999), 1e-9);
        assertEquals(aegisMagic, LegendaryRules.Aegis.magicReduction(9999), 1e-9);
        assertEquals(everguardMaximum, LegendaryRules.Everguard.bonusFraction(9999), 1e-9);
        assertEquals(0.0, LegendaryRules.Aegis.physicalReduction(-5), 1e-9);
        assertEquals(0.0, LegendaryRules.Everguard.bonusFraction(-5), 1e-9);

        // One branch per damage instance, exercised as behaviour. A full board is 42% off either kind of hit
        // and never 84% off one hit, because there is no call shape that returns both terms.
        assertEquals(aegisMagic, LegendaryRules.Aegis.reductionFor(true, aegisCap), 1e-9);
        assertEquals(aegisPhysical, LegendaryRules.Aegis.reductionFor(false, aegisCap), 1e-9);
        assertEquals(58.0, LegendaryRules.Aegis.reduce(100f, true, aegisCap), 1e-4);
        assertEquals(58.0, LegendaryRules.Aegis.reduce(100f, false, aegisCap), 1e-4);
        assertEquals(100.0, LegendaryRules.Aegis.reduce(100f, true, 0), 1e-6,
                "An empty board must not reduce anything");
        assertEquals(-3.0, LegendaryRules.Aegis.reduce(-3f, true, aegisCap), 1e-6,
                "Healing and zero-damage instances must pass through untouched");

        // The shipped code and the tested code have to be the same code, so the delegation is pinned too.
        assertContains(aegis, "bypassesArmor ? magicReduction(stacks) : physicalReduction(stacks)",
                "Void Ward no longer selects exactly one defensive branch per hit");
        assertContains(aegis, "LegendaryRules.Aegis.physicalReduction(stacks)",
                "Void Ward's physical branch no longer reads the tested rule");
        assertContains(aegis, "LegendaryRules.Aegis.magicReduction(stacks)",
                "Void Ward's magic branch no longer reads the tested rule");
        assertContains(aegis, "LegendaryRules.Aegis.reduce(amount, bypassesArmor, stacks)",
                "Void Ward's payout no longer reads the tested rule");
        assertContains(everguard, "LegendaryRules.Everguard.bonusFraction(stacks)",
                "Everguard Brace no longer reads the tested rule");
    }

    @Test
    @DisplayName("Aethernox Bow remains below the Eclipse Blade benchmark at the new cadence")
    void aethernoxAndEclipseBenchmarksRemainCompatible() {
        String bow = source("AethernoxBowItem.java");
        String blade = source("EclipseBladeItem.java");
        String bladeEvents = source("EclipseBladeEvents.java");

        assertEquals(27, intConstant(bow, "CHARGE_TICKS"));
        assertEquals(22, intConstant(bow, "CHARGE_TICKS_RESONANT"));
        assertEquals(25, intConstant(bow, "COOLDOWN_CHARGED"));
        assertEquals(3.5, numberConstant(bow, "CHARGED_VELOCITY"), 1e-9);
        assertEquals(0.6, numberConstant(bow, "STAGE_DAMAGE_STEP"), 1e-9);

        double bowDps = aethernoxHolyDps(bow, 3);
        var stage1 = com.ember.duality.eclipse.EclipseMartialState.STAGE_1_STATS;
        var stage3 = com.ember.duality.eclipse.EclipseMartialState.STAGE_3_ABSOLUTE_STATS;
        double eclipseStage1Dps = stage1.attackDamage() * stage1.attackSpeed();
        double eclipseStage3Dps = stage3.attackDamage() * stage3.attackSpeed();
        assertEquals(20.0, bowDps, 1e-9,
                "Aethernox Eternal's charged cadence no longer produces the pinned 20 DPS benchmark");
        assertEquals(20.7, eclipseStage1Dps, 1e-9);
        assertEquals(33.0, eclipseStage3Dps, 1e-9);
        assertTrue(bowDps < eclipseStage1Dps,
                "The Wave 2 rebalanced Stage I melee blade should edge out the ranged bow at close quarters");
        assertTrue(bowDps < eclipseStage3Dps,
                "The ranged bow must remain below Eclipse Blade's Wave 2 Stage III melee benchmark");

        assertContains(bladeEvents, "if (event.getSource().getDirectEntity() != player) return;",
                "Eclipse Blade's universal bonus would otherwise compound its detonation ceiling");
    }

    private static double[] swordStats(String source, String weapon) {
        if (weapon.equals("Godslayer's Pride")) {
            return new double[]{
                    numberConstant(source, "BASE_ATTACK_DAMAGE"),
                    numberConstant(source, "BASE_ATTACK_SPEED")
            };
        }
        return new double[]{
                numberConstant(source, "ATTACK_DAMAGE"),
                numberConstant(source, "ATTACK_SPEED")
        };
    }

    private static double eclipseMeleeDps(String source) {
        double[] stats = swordStats(source, "Eclipse Blade");
        return stats[0] * stats[1];
    }

    private static double eclipseTotalDps(String source) {
        double[] stats = swordStats(source, "Eclipse Blade");
        double marks = intConstant(source, "MAX_MARKS");
        double fillSeconds = marks / stats[1];
        double cooldownSeconds = intConstant(source, "COOLDOWN_TICKS") / 20.0;
        double burst = numberConstant(source, "BASE_BURST_DMG")
                * numberConstant(source, "BURST_MULT_FULL_ALIGN");
        return stats[0] * stats[1] + burst / Math.max(fillSeconds, cooldownSeconds);
    }

    private static double aethernoxHolyDps(String source, int stage) {
        double velocity = numberConstant(source, "CHARGED_VELOCITY");
        double base = numberConstant(source, "LANCE_BASE_DAMAGE")
                + (stage - 1) * numberConstant(source, "STAGE_DAMAGE_STEP");
        int cycle = intConstant(source, "COOLDOWN_CHARGED") + intConstant(source, "CHARGE_TICKS_RESONANT");
        double perCycle = chargedShot(velocity, base);
        if (stage >= 3) {
            perCycle += chargedShot(velocity, base * numberConstant(source, "SECOND_DISCHARGE_MULT"));
            perCycle += Math.min(intConstant(source, "FIELD_PULSES"),
                    cycle / intConstant(source, "FIELD_PULSE_INTERVAL"))
                    * numberConstant(source, "FIELD_PULSE_DAMAGE");
        }
        return perCycle / (cycle / 20.0);
    }

    private static double chargedShot(double velocity, double base) {
        int hit = (int) Math.ceil(velocity * base);
        double meanCrit = (hit / 2 + 1) / 2.0;
        return hit + meanCrit;
    }

    private static int intConstant(String source, String name) {
        Matcher matcher = INT_CONSTANT.matcher(source);
        while (matcher.find()) {
            if (matcher.group(1).equals(name)) {
                return Integer.parseInt(matcher.group(2));
            }
        }
        throw new AssertionError("Missing integer balance constant " + name);
    }

    private static double numberConstant(String source, String name) {
        Matcher matcher = NUMBER_CONSTANT.matcher(source);
        while (matcher.find()) {
            if (matcher.group(1).equals(name)) {
                return Double.parseDouble(matcher.group(2));
            }
        }
        throw new AssertionError("Missing numeric balance constant " + name);
    }

    private static String source(String file) {
        String text = SOURCE.get(file);
        if (text == null) {
            throw new AssertionError("Source was not loaded: " + file);
        }
        return text;
    }

    private static void assertContains(String source, String fragment, String message) {
        assertTrue(source.contains(fragment), message + " (missing: " + fragment + ")");
    }
}
