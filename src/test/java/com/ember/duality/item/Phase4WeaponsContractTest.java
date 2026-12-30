package com.ember.duality.item;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 4 v3.0.0 contract tests for the 11 Faction Weapons, 4 GeckoLib 3D GeoItems,
 * CombatState relic-free tracking, and multi-owner Aethernox Bow marks.
 */
@DisplayName("Phase 4 — 11 Faction Weapons, 4 3D GeoItems & Aethernox Bow")
class Phase4WeaponsContractTest {

    private static final Path JAVA = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path MODELS = Path.of("src", "main", "resources", "assets", "duality", "models", "item");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("4 Faction weapons are wired as GeckoLib 3D GeoItems with builtin/entity models")
    void fourGeoItemsAndBuiltinEntityModels() throws IOException {
        String[][] weapons = {
                {"GodslayersPrideItem.java", "godslayers_pride"},
                {"VoidforgedAegisItem.java", "voidforged_aegis"},
                {"ThunderheartItem.java", "thunderheart"},
                {"BloodfireReaverItem.java", "bloodfire_reaver"}
        };
        for (String[] pair : weapons) {
            String src = read(JAVA.resolve("item").resolve(pair[0]));
            assertTrue(src.contains("implements GeoItem"), pair[0] + " must implement GeoItem");
            if (pair[0].equals("VoidforgedAegisItem.java")) {
                assertTrue(src.contains("new VoidforgedAegisGeoRenderer()"),
                        pair[0] + " must wire VoidforgedAegisGeoRenderer");
            } else {
                assertTrue(src.contains("new FactionWeaponGeoRenderer<>(\"" + pair[1] + "\")"),
                        pair[0] + " must wire FactionWeaponGeoRenderer");
            }
            assertTrue(src.contains("getAnimatableInstanceCache()"), pair[0] + " must expose animatable cache");
            String model = read(MODELS.resolve(pair[1] + ".json"));
            assertTrue(model.contains("\"parent\": \"builtin/entity\""),
                    pair[1] + ".json must use builtin/entity parent");
        }
    }

    @Test
    @DisplayName("All 11 Faction weapons define RMB active skills and broadcast FactionWeaponVfxPacket")
    void elevenActiveSkillsAndVfx() throws IOException {
        String[][] checks = {
                {"GodslayersPrideItem.java", "KIND_GODSLAYER_CLEAVE", "ModSounds.GODSLAYER_CLEAVE"},
                {"VoidforgedAegisItem.java", "KIND_AEGIS_SLAM", "ModSounds.AEGIS_SLAM"},
                {"ThunderheartItem.java", "KIND_THUNDERHEART_SLAM", "ModSounds.THUNDERHEART_SLAM"},
                {"BloodfireReaverItem.java", "KIND_BLOODFIRE_OVERDRIVE", "ModSounds.BLOODFIRE_OVERDRIVE"},
                {"StormchainItem.java", "KIND_STORMCHAIN_TETHER", "ModSounds.STORMCHAIN_ARC"},
                {"AstralFangItem.java", "KIND_ASTRAL_LUNGE", "ModSounds.ASTRAL_LUNGE"},
                {"LeviathanFangItem.java", "KIND_LEVIATHAN_RIPTIDE", "ModSounds.LEVIATHAN_RIPTIDE"},
                {"UmbralEdgeItem.java", "KIND_UMBRAL_BLINK", "ModSounds.UMBRAL_BLINK"},
                {"SoulreaperItem.java", "KIND_SOULREAPER_ARC", "ModSounds.SOULREAPER_ARC"},
                {"AbyssalCleaverItem.java", "KIND_ABYSSAL_SUNDER", "ModSounds.ABYSSAL_SUNDER"},
                {"EverguardItem.java", "KIND_EVERGUARD_RALLY", "ModSounds.EVERGUARD_RALLY"}
        };
        for (String[] entry : checks) {
            String src = read(JAVA.resolve("item").resolve(entry[0]));
            assertTrue(src.contains("InteractionResultHolder<ItemStack> use("),
                    entry[0] + " must define RMB active skill use()");
            assertTrue(src.contains("FactionWeaponVfxPacket.send("),
                    entry[0] + " must broadcast FactionWeaponVfxPacket");
            assertTrue(src.contains(entry[1]), entry[0] + " must use " + entry[1]);
            assertTrue(src.contains(entry[2]), entry[0] + " must play " + entry[2]);
        }
    }

    @Test
    @DisplayName("Critical v3.0.0 bugfixes: Stormchain i-frame & overload, Godslayer main-hand, Thunderheart tick-0 VFX, Soulreaper totem, Leviathan ID")
    void criticalFactionBugfixes() throws IOException {
        String stormchain = read(JAVA.resolve("item/StormchainItem.java"));
        assertTrue(stormchain.contains("DualityDamageTypes.through(node, bolt,"),
                "Stormchain link 0 must bypass melee i-frames");
        assertTrue(stormchain.contains("public static boolean isOverloaded(ItemStack stack)"),
                "Stormchain must expose isOverloaded for ModClientEvents predicate");
        assertTrue(stormchain.contains("setCharge(stack, CHARGE_FULL);"),
                "Stormchain must hold Overload at 100");
        assertTrue(stormchain.contains("Rarity.EPIC"), "Stormchain must be EPIC");

        String prideEvents = read(JAVA.resolve("item/GodslayersPrideEvents.java"));
        assertTrue(prideEvents.contains("player.getMainHandItem()"),
                "Godslayer's Pride must be main-hand only");
        assertFalse(prideEvents.contains("InteractionHand.values()"),
                "Godslayer's Pride must not grant bonus from off-hand");

        String thunder = read(JAVA.resolve("item/ThunderheartItem.java"));
        assertTrue(thunder.contains("ENERGIZE_PER_HIT = 25"), "Thunderheart must charge in 4 deterministic hits");
        assertTrue(thunder.contains("SKYBREAKER_DAMAGE = 26.0f"), "Skybreaker Slam must deal +26 Lightning");
        String thunderEvents = read(JAVA.resolve("item/ThunderheartEvents.java"));
        assertTrue(thunderEvents.contains("release(level, x, y, z);")
                && thunderEvents.indexOf("release(level, x, y, z);") < thunderEvents.indexOf("onPlayerTick("),
                "Thunderheart VFX must fire at tick 0 inside schedule()");

        String soulreaper = read(JAVA.resolve("item/SoulreaperItem.java"));
        assertTrue(soulreaper.contains("holdsTotem(target)"), "Soulreaper must preserve Totem of Undying safety");

        String leviathan = read(JAVA.resolve("item/LeviathanFangItem.java"));
        assertTrue(leviathan.contains("\"leviathan_fang\""), "Leviathan Fang must use unified ID");
        assertFalse(leviathan.contains("\"duality\", \"leviathans_fang\""),
                "Leviathan Fang must not mix old affliction ID");

        String astral = read(JAVA.resolve("item/AstralFangItem.java"));
        assertTrue(astral.contains("Rarity.EPIC"), "Astral Fang must be EPIC");

        String umbral = read(JAVA.resolve("item/UmbralEdgeItem.java"));
        assertTrue(umbral.contains("ModSounds.UMBRAL_VANISH"), "Umbral Strike must play SFX");

        String aegisEvents = read(JAVA.resolve("item/VoidforgedAegisEvents.java"));
        assertTrue(aegisEvents.contains("CombatState.markCombat(player)"), "Aegis block/parry must refresh CombatState");

        String everguardEvents = read(JAVA.resolve("item/EverguardEvents.java"));
        assertTrue(everguardEvents.contains("CombatState.markDamage(player)"), "Everguard hit must refresh CombatState");
        assertTrue(everguardEvents.contains("EverguardItem.BRACE_COMBAT_WINDOW"), "Everguard must use 200t Brace window");
    }

    @Test
    @DisplayName("CombatState.isElapsedWithin pure helper and Aethernox multi-owner marks")
    void combatStateAndAethernoxMultiOwner() throws IOException {
        assertTrue(CombatState.isElapsedWithin(0L, 100));
        assertTrue(CombatState.isElapsedWithin(99L, 100));
        assertFalse(CombatState.isElapsedWithin(100L, 100));
        assertFalse(CombatState.isElapsedWithin(-1L, 100));

        String bow = read(JAVA.resolve("item/AethernoxBowItem.java"));
        assertTrue(bow.contains("KEY_MARKS_BY_OWNER = \"duality_aethernox_marks_by_owner\""),
                "Aethernox Bow must store marks per owner UUID");
        assertTrue(bow.contains("MobEffects.GLOWING") && bow.contains("MobEffects.DARKNESS"),
                "onEquilibrium must apply GLOWING and DARKNESS");

        String client = read(JAVA.resolve("client/ModClientEvents.java"));
        assertTrue(client.contains("\"stage\"") && client.contains("AETHERNOX_BOW"),
                "ModClientEvents must register duality:stage for Aethernox Bow");
        assertTrue(client.contains("\"overload\"") && client.contains("STORMCHAIN"),
                "ModClientEvents must register duality:overload for Stormchain");
    }
}
