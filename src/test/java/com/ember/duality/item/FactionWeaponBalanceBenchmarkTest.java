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
 * Forge's bootstrapped runtime. This suite intentionally reads the production source instead. It still
 * exercises the real declarations: constructor stat lines are converted into damage and DPS, and the
 * bounded mechanics are checked from the constants and source guards that implement them.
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
    private static final Map<String, Integer> EXPECTED_DAMAGE = new LinkedHashMap<>();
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
        WEAPONS.put("Voidforged Aegis", "VoidforgedAegisItem.java");
        WEAPONS.put("Everguard", "EverguardItem.java");
        WEAPONS.put("Bloodfire Reaver", "BloodfireReaverItem.java");

        EXPECTED_DAMAGE.put("Leviathan Fang", 7);
        EXPECTED_DAMAGE.put("Stormchain", 7);
        EXPECTED_DAMAGE.put("Thunderheart", 10);
        EXPECTED_DAMAGE.put("Astral Fang", 6);
        EXPECTED_DAMAGE.put("Umbral Edge", 7);
        EXPECTED_DAMAGE.put("Soulreaper", 8);
        EXPECTED_DAMAGE.put("Abyssal Cleaver", 9);
        EXPECTED_DAMAGE.put("Godslayer's Pride", 8);
        EXPECTED_DAMAGE.put("Voidforged Aegis", 8);
        EXPECTED_DAMAGE.put("Everguard", 8);
        EXPECTED_DAMAGE.put("Bloodfire Reaver", 7);

        EXPECTED_SPEED.put("Leviathan Fang", 2.0);
        EXPECTED_SPEED.put("Stormchain", 1.8);
        EXPECTED_SPEED.put("Thunderheart", 1.4);
        EXPECTED_SPEED.put("Astral Fang", 1.6);
        EXPECTED_SPEED.put("Umbral Edge", 1.9);
        EXPECTED_SPEED.put("Soulreaper", 1.7);
        EXPECTED_SPEED.put("Abyssal Cleaver", 1.4);
        EXPECTED_SPEED.put("Godslayer's Pride", 1.6);
        EXPECTED_SPEED.put("Voidforged Aegis", 1.8);
        EXPECTED_SPEED.put("Everguard", 1.6);
        EXPECTED_SPEED.put("Bloodfire Reaver", 1.5);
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
            SOURCE.put(file, Files.readString(ITEMS.resolve(file), StandardCharsets.UTF_8));
        }
        SOURCE.put("AethernoxBowItem.java", Files.readString(ITEMS.resolve("AethernoxBowItem.java"),
                StandardCharsets.UTF_8));
        SOURCE.put("EclipseBladeItem.java", Files.readString(ITEMS.resolve("EclipseBladeItem.java"),
                StandardCharsets.UTF_8));
        SOURCE.put("EclipseBladeEvents.java", Files.readString(ITEMS.resolve("EclipseBladeEvents.java"),
                StandardCharsets.UTF_8));
        SOURCE.put("BloodfireReaverEvents.java", Files.readString(ITEMS.resolve("BloodfireReaverEvents.java"),
                StandardCharsets.UTF_8));
        SOURCE.put("ThunderheartEvents.java", Files.readString(ITEMS.resolve("ThunderheartEvents.java"),
                StandardCharsets.UTF_8));
        SOURCE.put("FactionWeaponTooltip.java", Files.readString(ITEMS.resolve("FactionWeaponTooltip.java"),
                StandardCharsets.UTF_8));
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

        assertEquals(9.6, minimumDps, 1e-9, "Astral Fang is the intended low end of the faction line");
        assertEquals(14.4, maximumDps, 1e-9, "Voidforged Aegis is the intended raw-melee high end");
        assertTrue(maximumDps / minimumDps < 1.6,
                "A faction weapon has become an accidental raw-stat outlier: " + minimumDps + ".."
                        + maximumDps + " DPS");
    }

    @Test
    @DisplayName("Proc cooldowns and charge windows remain positive and intentionally paced")
    void cooldownContractsRemainPositive() {
        String leviathan = source("LeviathanFangItem.java");
        String stormchain = source("StormchainItem.java");
        String umbral = source("UmbralEdgeItem.java");
        String soulreaper = source("SoulreaperItem.java");
        String eclipse = source("EclipseBladeItem.java");
        String bow = source("AethernoxBowItem.java");

        int leviathanCooldown = intConstant(leviathan, "COOLDOWN_TICKS");
        int stormCooldown = intConstant(stormchain, "COOLDOWN_TICKS");
        int umbralCooldown = intConstant(umbral, "COOLDOWN_TICKS");
        int soulreaperCooldown = intConstant(soulreaper, "COOLDOWN_TICKS");
        int eclipseCooldown = intConstant(eclipse, "COOLDOWN_TICKS");
        int eclipseAbsoluteCooldown = intConstant(eclipse, "COOLDOWN_TICKS_ABSOLUTE");
        int bowCooldown = intConstant(bow, "COOLDOWN_CHARGED");

        for (int cooldown : new int[]{leviathanCooldown, stormCooldown, umbralCooldown,
                soulreaperCooldown, eclipseCooldown, eclipseAbsoluteCooldown, bowCooldown}) {
            assertTrue(cooldown > 0, "A proc cooldown became zero or negative: " + cooldown);
        }
        assertEquals(160, leviathanCooldown);
        assertEquals(100, stormCooldown);
        assertEquals(80, umbralCooldown);
        assertEquals(100, soulreaperCooldown);
        assertEquals(30, eclipseCooldown);
        assertEquals(20, eclipseAbsoluteCooldown);
        assertEquals(25, bowCooldown);

        assertTrue(leviathanCooldown > intConstant(leviathan, "WINDOW_TICKS"),
                "Leviathan's proc cooldown must remain longer than its hit window");
        assertTrue(intConstant(bow, "CHARGE_TICKS") > bowCooldown,
                "Aethernox's charged draw and recharge are consecutive contracts, not one number");
    }

    @Test
    @DisplayName("Every stack, target, and trophy mechanic has a finite explicit cap")
    void stackCapsAreFinite() {
        Map<String, String> caps = new LinkedHashMap<>();
        caps.put("Astral Fang", "MAX_STACKS");
        caps.put("Stormchain targets", "MAX_TARGETS");
        caps.put("Abyssal Cleaver", "MAX_STACKS");
        caps.put("Godslayer trophies", "MAX_TROPHIES");
        caps.put("Voidforged Aegis", "MAX_STACKS");
        caps.put("Everguard", "MAX_STACKS");
        caps.put("Bloodfire Seething", "SEETHING_MAX");
        caps.put("Bloodfire Phantom", "PHANTOM_MAX");
        caps.put("Eclipse marks", "MAX_MARKS");

        for (Map.Entry<String, String> entry : caps.entrySet()) {
            String file = switch (entry.getKey()) {
                case "Astral Fang" -> "AstralFangItem.java";
                case "Stormchain targets" -> "StormchainItem.java";
                case "Abyssal Cleaver" -> "AbyssalCleaverItem.java";
                case "Godslayer trophies" -> "GodslayersPrideItem.java";
                case "Voidforged Aegis" -> "VoidforgedAegisItem.java";
                case "Everguard" -> "EverguardItem.java";
                case "Bloodfire Seething", "Bloodfire Phantom" -> "BloodfireReaverItem.java";
                case "Eclipse marks" -> "EclipseBladeItem.java";
                default -> throw new AssertionError(entry.getKey());
            };
            int cap = intConstant(source(file), entry.getValue());
            assertTrue(cap > 0 && cap <= 15,
                    entry.getKey() + " cap is not a finite intended gameplay bound: " + cap);
        }

        assertEquals(15, intConstant(source("GodslayersPrideItem.java"), "MAX_TROPHIES"),
                "Godslayer's exact kill/trophy cap changed");
        assertContains(source("AstralFangItem.java"), "Math.min(MAX_STACKS",
                "Light equipment stacks are no longer clamped at their declared maximum");
    }

    @Test
    @DisplayName("Percentage bonuses and reductions cannot exceed their intended maxima")
    void percentageBonusesStayWithinCaps() {
        String astral = source("AstralFangItem.java");
        String godslayer = source("GodslayersPrideItem.java");
        String aegis = source("VoidforgedAegisItem.java");
        String everguard = source("EverguardItem.java");
        String bloodfire = source("BloodfireReaverItem.java");
        String eclipseEvents = source("EclipseBladeEvents.java");

        assertTrue(intConstant(astral, "MAX_STACKS") * numberConstant(astral, "SPEED_PER_STACK") <= 1.0);
        assertTrue(intConstant(astral, "MAX_STACKS") * numberConstant(astral, "PHYSICAL_PER_STACK") <= 1.0);
        assertTrue(intConstant(astral, "MAX_STACKS") * numberConstant(astral, "LIGHT_PER_STACK") <= 1.0);

        double godslayerBonus = intConstant(godslayer, "MAX_TROPHIES")
                * numberConstant(godslayer, "BONUS_PER_TROPHY");
        assertEquals(0.375, godslayerBonus, 1e-9);
        assertTrue(godslayerBonus <= 1.0);
        assertTrue(numberConstant(godslayer, "MAX_BONUS_PER_HIT") > 0.0);

        double aegisArmor = intConstant(aegis, "MAX_STACKS") * numberConstant(aegis, "ARMOR_PER_STACK");
        double aegisMagic = intConstant(aegis, "MAX_STACKS") * numberConstant(aegis, "MAGIC_PER_STACK");
        double brace = intConstant(everguard, "MAX_STACKS") * numberConstant(everguard, "PER_STACK");
        double seething = intConstant(bloodfire, "SEETHING_MAX")
                * numberConstant(bloodfire, "SEETHING_PER_STACK");
        assertEquals(0.30, aegisArmor, 1e-9);
        assertEquals(0.30, aegisMagic, 1e-9);
        assertEquals(0.25, brace, 1e-9);
        assertEquals(0.32, seething, 1e-9);
        assertTrue(aegisArmor <= 1.0 && aegisMagic <= 1.0 && brace <= 1.0 && seething <= 1.0);

        assertEquals(0.50, numberConstant(eclipseEvents, "UNHOLY_MAX_BONUS"), 1e-9);
        assertEquals(0.25, numberConstant(eclipseEvents, "HOLY_MAX_PENALTY"), 1e-9);
        assertTrue(numberConstant(eclipseEvents, "UNHOLY_MAX_BONUS") <= 1.0);
        assertTrue(numberConstant(eclipseEvents, "HOLY_MAX_PENALTY") <= 1.0);
    }

    @Test
    @DisplayName("Collector execute and Godslayer progression retain their safety limits")
    void executeAndGodslayerLimitsRemainIntact() {
        String soulreaper = source("SoulreaperItem.java");
        String godslayer = source("GodslayersPrideItem.java");

        double normalThreshold = numberConstant(soulreaper, "NORMAL_THRESHOLD");
        double bossThreshold = numberConstant(soulreaper, "BOSS_THRESHOLD");
        assertEquals(0.05, normalThreshold, 1e-9);
        assertEquals(0.03, bossThreshold, 1e-9);
        assertTrue(normalThreshold <= 0.05 && bossThreshold <= 0.05,
                "Collector execute threshold became looser than its five-percent limit");
        assertTrue(bossThreshold < normalThreshold,
                "Boss execute must remain stricter than the ordinary-target execute");
        assertEquals(20.0, numberConstant(soulreaper, "EXECUTE_CAP"), 1e-9);
        assertTrue(numberConstant(soulreaper, "EXECUTE_CAP") > 0.0);

        assertEquals(15, intConstant(godslayer, "MAX_TROPHIES"));
        assertEquals(6.0, numberConstant(godslayer, "MAX_BONUS_PER_HIT"), 1e-9);
        assertContains(godslayer, "Math.min(MAX_BONUS_PER_HIT",
                "Godslayer's universal bonus no longer has its per-hit cap");
    }

    @Test
    @DisplayName("Phantom Hit is finite, single-slot, and cannot recurse into melee procs")
    void phantomHitIsBoundedAndNonRecursive() {
        String item = source("BloodfireReaverItem.java");
        String events = source("BloodfireReaverEvents.java");

        int seething = intConstant(item, "SEETHING_MAX");
        int phantom = intConstant(item, "PHANTOM_MAX");
        int delay = intConstant(item, "PHANTOM_DELAY");
        int duration = intConstant(item, "PHANTOM_DURATION");
        double damage = numberConstant(item, "PHANTOM_DAMAGE");
        assertTrue(seething > 0 && phantom > 0 && delay > 0 && duration > 0 && damage > 0.0);
        assertTrue(seething <= 4 && phantom <= 2 && duration <= 120,
                "Phantom's accumulation is no longer bounded by its intended finite boards");
        assertEquals(3, delay);
        assertEquals(3.0, damage, 1e-9);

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
    }

    @Test
    @DisplayName("Stormchain Charge and Thunderheart Energize have finite full bars")
    void chargeAndEnergizeCannotAccumulateWithoutBound() {
        String stormchain = source("StormchainItem.java");
        String thunderheart = source("ThunderheartItem.java");

        int chargeFull = intConstant(stormchain, "CHARGE_FULL");
        int chargeMin = intConstant(stormchain, "CHARGE_PER_HIT_MIN");
        int chargeMax = intConstant(stormchain, "CHARGE_PER_HIT_MAX");
        int energizeFull = intConstant(thunderheart, "ENERGIZE_FULL");
        int energizeMin = intConstant(thunderheart, "ENERGIZE_PER_HIT_MIN");
        int energizeMax = intConstant(thunderheart, "ENERGIZE_PER_HIT_MAX");

        assertEquals(100, chargeFull);
        assertEquals(10, chargeMin);
        assertEquals(25, chargeMax);
        assertEquals(100, energizeFull);
        assertEquals(10, energizeMin);
        assertEquals(25, energizeMax);
        assertTrue(chargeMin > 0 && chargeMin <= chargeMax && chargeMax <= chargeFull);
        assertTrue(energizeMin > 0 && energizeMin <= energizeMax && energizeMax <= energizeFull);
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
    @DisplayName("Thunderheart's release VFX remains a finite staged compression")
    void thunderheartReleaseRemainsStagedAndBounded() {
        String item = source("ThunderheartItem.java");
        String events = source("ThunderheartEvents.java");

        assertContains(item, "ThunderheartEvents.schedule(player, target)",
                "Thunderheart no longer routes its energized strike through the staged release presentation");
        assertContains(events, "private static final int RELEASE_TICKS = 10",
                "Thunderheart's visual sequence lost its finite lifetime");
        assertContains(events, "if (elapsed < 8)",
                "Thunderheart's large core/contraction phase is missing");
        assertContains(events, "else if (elapsed == 8)",
                "Thunderheart's compression beat is missing");
        assertContains(events, "else if (elapsed == 9)",
                "Thunderheart's release phase is missing");
        assertContains(events, "ParticleTypes.FLASH",
                "Thunderheart's compressed core has no distinct release impact");
        assertContains(events, "data.remove(KEY_PENDING)",
                "Thunderheart's staged VFX state is not cleaned up");
    }

    @Test
    @DisplayName("Abyssal Cleaver armor shred and Light equipment stacks remain bounded")
    void cleaverShredAndLightStacksHaveExplicitMaximums() {
        String cleaver = source("AbyssalCleaverItem.java");
        String astral = source("AstralFangItem.java");

        int cleaverStacks = intConstant(cleaver, "MAX_STACKS");
        double armorPerStack = numberConstant(cleaver, "ARMOR_PER_STACK");
        double armorMaximum = cleaverStacks * armorPerStack;
        assertEquals(5, cleaverStacks);
        assertEquals(0.06, armorPerStack, 1e-9);
        assertEquals(0.30, armorMaximum, 1e-9);
        assertTrue(armorMaximum > 0.0 && armorMaximum < 1.0,
                "Abyssal Cleaver armor shred lost its bounded maximum");
        assertContains(cleaver, "Math.min(MAX_STACKS, stacks)",
                "Abyssal Cleaver stack calculations are no longer capped");
        assertContains(astral, "public static final int MAX_STACKS = 5",
                "Astral Fang no longer declares the five-slot Light stack ceiling");
        assertContains(astral, "Math.min(MAX_STACKS, Math.max(0, light))",
                "Astral Fang can count unlimited Light equipment");
    }

    @Test
    @DisplayName("Defensive stacking stays finite and applies one branch per damage instance")
    void defensiveBonusesDoNotCompoundWithoutLimit() {
        String aegis = source("VoidforgedAegisItem.java");
        String everguard = source("EverguardItem.java");

        double aegisPhysical = intConstant(aegis, "MAX_STACKS")
                * numberConstant(aegis, "ARMOR_PER_STACK");
        double aegisMagic = intConstant(aegis, "MAX_STACKS")
                * numberConstant(aegis, "MAGIC_PER_STACK");
        double everguardMaximum = intConstant(everguard, "MAX_STACKS")
                * numberConstant(everguard, "PER_STACK");

        assertEquals(0.30, aegisPhysical, 1e-9);
        assertEquals(0.30, aegisMagic, 1e-9);
        assertEquals(0.25, everguardMaximum, 1e-9);
        assertTrue(aegisPhysical < 1.0 && aegisMagic < 1.0 && everguardMaximum < 1.0);
        assertContains(aegis, "Math.min(MAX_STACKS, stacks)",
                "Void Ward can grow beyond its finite stack ceiling");
        assertContains(everguard, "Math.min(MAX_STACKS, stacks)",
                "Everguard Brace can grow beyond its finite stack ceiling");
        assertContains(aegis, "bypassesArmor ? magicReduction(stacks) : physicalReduction(stacks)",
                "Void Ward no longer selects exactly one defensive branch per hit");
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
        double eclipseMeleeDps = eclipseMeleeDps(blade);
        double eclipseTotalDps = eclipseTotalDps(blade);
        assertEquals(20.0, bowDps, 1e-9,
                "Aethernox Eternal's charged cadence no longer produces the pinned 20 DPS benchmark");
        assertEquals(16.2, eclipseMeleeDps, 1e-9);
        assertEquals(24.84, eclipseTotalDps, 1e-9);
        assertTrue(bowDps > eclipseMeleeDps,
                "The ranged bow should beat the blade's bare swing for its range investment");
        assertTrue(bowDps < eclipseTotalDps,
                "The ranged bow must remain below Eclipse Blade's full-mechanic Legendary benchmark");

        assertEquals(12.0, numberConstant(blade, "BASE_BURST_DMG"), 1e-9);
        assertEquals(2.0, numberConstant(blade, "BURST_MULT_FULL_ALIGN"), 1e-9);
        assertEquals(24.0,
                numberConstant(blade, "BASE_BURST_DMG") * numberConstant(blade, "BURST_MULT_FULL_ALIGN"),
                1e-9);
        assertContains(bladeEvents, "if (event.getSource().getDirectEntity() != player) return;",
                "Eclipse Blade's universal bonus would otherwise compound its detonation ceiling");
        assertContains(blade, "damageSources().indirectMagic(target, player)",
                "Eclipse Blade's detonation is no longer isolated from melee-only scaling");
    }

    private static double[] swordStats(String source, String weapon) {
        Matcher matcher = SWORD.matcher(source);
        assertTrue(matcher.find(), weapon + " no longer declares a readable SwordItem stat line");

        double tierDamage = switch (matcher.group(1)) {
            case "DIAMOND" -> DIAMOND_DAMAGE;
            case "NETHERITE" -> NETHERITE_DAMAGE;
            default -> throw new AssertionError(weapon + " uses an unsupported tier in this benchmark: "
                    + matcher.group(1));
        };
        double damage = tierDamage + Double.parseDouble(matcher.group(2)) + BASE_DAMAGE;
        String speedToken = matcher.group(3);
        double speedModifier = speedToken.equals("-SWING_MODIFIER")
                ? -numberConstant(source, "SWING_MODIFIER")
                : Double.parseDouble(speedToken);
        return new double[]{damage, BASE_ATTACK_SPEED + speedModifier};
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
