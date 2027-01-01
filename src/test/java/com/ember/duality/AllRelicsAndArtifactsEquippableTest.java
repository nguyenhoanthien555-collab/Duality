package com.ember.duality;

import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.alignment.AlignmentStance;
import com.ember.duality.capability.PlayerDualityDataImpl;
import com.ember.duality.state.DualityState;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies 100% of registered relics, artifacts, and element focuses are properly wired for Curios
 * equipping with no leftover hard alignment locks, and guards against The Call of God losing
 * state buffs/effects when switching between Holy and Unholy.
 */
class AllRelicsAndArtifactsEquippableTest {

    private static final String MOD_ITEMS = "src/main/java/com/ember/duality/registry/ModItems.java";
    private static final String EFFECT_REGISTRY = "src/main/java/com/ember/duality/artifact/effect/ArtifactEffectRegistry.java";
    private static final String TAG_DIR = "src/main/resources/data/curios/tags/items";
    private static final String LANG_EN = "src/main/resources/assets/duality/lang/en_us.json";
    private static final String MODEL_DIR = "src/main/resources/assets/duality/models/item";
    private static final String TEXTURE_DIR = "src/main/resources/assets/duality/textures/item";

    private static final String DUALITY_CAPABILITY = "src/main/java/com/ember/duality/capability/DualityCapability.java";
    private static final String STATE_SWITCH_PACKET = "src/main/java/com/ember/duality/network/StateSwitchPacket.java";
    private static final String BALANCE_MANAGER = "src/main/java/com/ember/duality/balance/BalanceManager.java";
    private static final String CALL_OF_GOD = "src/main/java/com/ember/duality/item/TheCallOfGodItem.java";
    private static final String RELIC_ITEM = "src/main/java/com/ember/duality/item/RelicItem.java";
    private static final String ARTIFACT_ITEM = "src/main/java/com/ember/duality/item/ArtifactItem.java";
    private static final String MOD_TOOLTIPS = "src/main/java/com/ember/duality/client/tooltip/ModTooltips.java";

    // ===== Task 1: Full Relics, Artifacts & Focuses Audit =====

    @Test
    @DisplayName("100% of registered relics (including covenant_of_two_skies) are tagged in duality_relic with profile, model, texture, and English lang")
    void allRelicsAreEquippableAndComplete() throws IOException {
        Set<String> relics = registeredByCtor("RelicItem::new", "TheCallOfGodItem::new");
        assertTrue(relics.contains("covenant_of_two_skies"), "covenant_of_two_skies must be registered");
        assertTrue(relics.contains("the_call_of_god"), "the_call_of_god must be registered");
        assertEquals(37, relics.size(), "Expected 37 registered relics (36 RelicItem + TheCallOfGodItem)");

        Set<String> relicTag = readTagValues(Path.of(TAG_DIR, "duality_relic.json"));
        String registrySrc = read(EFFECT_REGISTRY);
        JsonObject lang = JsonParser.parseString(read(LANG_EN)).getAsJsonObject();

        List<String> problems = new ArrayList<>();
        for (String id : relics) {
            String fullId = "duality:" + id;
            if (!relicTag.contains(fullId)) problems.add(id + ": missing from duality_relic.json");
            if (!id.equals("the_call_of_god") && !registrySrc.contains("relicId(id(\"" + id + "\"))")) {
                problems.add(id + ": missing RelicProfile in ArtifactEffectRegistry");
            }
            checkCommonAssets(id, lang, problems);
        }
        assertTrue(problems.isEmpty(), "Relic audit failures:\n  " + String.join("\n  ", problems));
    }

    @Test
    @DisplayName("100% of registered artifacts are tagged in duality_artifact with profile, model, texture, and English lang")
    void allArtifactsAreEquippableAndComplete() throws IOException {
        Set<String> artifacts = registeredByCtor("ArtifactItem::new");
        assertEquals(45, artifacts.size(), "Expected 45 registered artifacts");

        Set<String> artifactTag = readTagValues(Path.of(TAG_DIR, "duality_artifact.json"));
        String registrySrc = read(EFFECT_REGISTRY);
        JsonObject lang = JsonParser.parseString(read(LANG_EN)).getAsJsonObject();

        List<String> problems = new ArrayList<>();
        for (String id : artifacts) {
            String fullId = "duality:" + id;
            if (!artifactTag.contains(fullId)) problems.add(id + ": missing from duality_artifact.json");
            if (!registrySrc.contains("artifactId(id(\"" + id + "\"))")) {
                problems.add(id + ": missing ArtifactProfile in ArtifactEffectRegistry");
            }
            checkCommonAssets(id, lang, problems);
        }
        assertTrue(problems.isEmpty(), "Artifact audit failures:\n  " + String.join("\n  ", problems));
    }

    @Test
    @DisplayName("100% of registered Element Charms, Sigils, and Rituals are tagged in duality_element_charm")
    void allElementFocusesAreTagged() throws IOException {
        String modItems = code(MOD_ITEMS);
        Set<String> expected = new LinkedHashSet<>();
        Matcher charms = Pattern.compile("registerCharmVariants\\(\"([a-z0-9_]+)\"").matcher(modItems);
        while (charms.find()) {
            String base = charms.group(1);
            for (String prefix : new String[]{"", "improved_", "advanced_", "superior_", "masterwork_"}) {
                expected.add("duality:" + prefix + base);
            }
        }
        Matcher sigils = Pattern.compile("registerSigil\\(\"([a-z0-9_]+)\"").matcher(modItems);
        while (sigils.find()) {
            expected.add("duality:" + sigils.group(1));
        }

        Set<String> tag = readTagValues(Path.of(TAG_DIR, "duality_element_charm.json"));
        assertEquals(63, expected.size(), "Expected 45 charms + 9 sigils + 9 rituals = 63");
        assertEquals(expected, tag, "duality_element_charm.json must match registered focuses exactly");
    }

    @Test
    @DisplayName("No Curios item tag contains duplicate entries")
    void noDuplicateEntriesInCuriosTags() throws IOException {
        try (Stream<Path> files = Files.list(Path.of(TAG_DIR))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                JsonArray arr = JsonParser.parseString(read(file.toString())).getAsJsonObject().getAsJsonArray("values");
                Set<String> seen = new HashSet<>();
                for (JsonElement el : arr) {
                    String val = el.getAsString();
                    assertTrue(seen.add(val), file.getFileName() + " contains duplicate entry: " + val);
                }
            }
        }
    }

    @Test
    @DisplayName("Stance exclusivity is enforced by default while any rarity tier equips freely without score locks")
    void stanceLocksEnforcedWithoutTierScoreLocks() throws IOException {
        assertTrue(AlignmentManager.enforceStanceLocks, "enforceStanceLocks must default to true");
        assertFalse(AlignmentManager.enforceTierScoreLocks, "enforceTierScoreLocks must default to false");

        com.ember.duality.equipment.EquipmentProfile mythicLight = com.ember.duality.artifact.ArtifactProfile.builder()
                .artifactId(new ResourceLocation("duality", "test_any_tier_light"))
                .displayName("Test Mythic Light")
                .rarity("MYTHIC")
                .elementAffinity("light")
                .alignmentWeight(com.ember.duality.alignment.AlignmentWeight.light(12))
                .build();
        com.ember.duality.equipment.EquipmentProfile mythicDark = com.ember.duality.artifact.ArtifactProfile.builder()
                .artifactId(new ResourceLocation("duality", "test_any_tier_dark"))
                .displayName("Test Mythic Dark")
                .rarity("MYTHIC")
                .elementAffinity("darkness")
                .alignmentWeight(com.ember.duality.alignment.AlignmentWeight.dark(12))
                .build();
        com.ember.duality.equipment.EquipmentProfile mythicBalance = com.ember.duality.artifact.ArtifactProfile.builder()
                .artifactId(new ResourceLocation("duality", "test_any_tier_balance"))
                .displayName("Test Mythic Balance")
                .rarity("MYTHIC")
                .elementAffinity("balanced")
                .alignmentWeight(com.ember.duality.alignment.AlignmentWeight.balanced(8, 14))
                .build();

        // BALANCE with 0 score -> any tier of Light, Dark, or Balance can be equipped immediately
        UUID balancedPid = UUID.randomUUID();
        AlignmentManager.setClientStance(balancedPid, AlignmentStance.BALANCE);
        AlignmentManager.get(balancedPid).setScores(0, 0, 0, 0);
        assertNull(AlignmentManager.checkEquip(balancedPid, mythicLight));
        assertNull(AlignmentManager.checkEquip(balancedPid, mythicDark));
        assertNull(AlignmentManager.checkEquip(balancedPid, mythicBalance));

        // LIGHT with 0 score -> Light & Balance allowed (any tier), Dark strictly blocked
        UUID lightPid = UUID.randomUUID();
        AlignmentManager.setClientStance(lightPid, AlignmentStance.LIGHT);
        AlignmentManager.get(lightPid).setScores(0, 0, 0, 0);
        assertNull(AlignmentManager.checkEquip(lightPid, mythicLight), "LIGHT stance must allow MYTHIC Light");
        assertNull(AlignmentManager.checkEquip(lightPid, mythicBalance), "LIGHT stance must allow MYTHIC Balance");
        var darkRej = AlignmentManager.checkEquip(lightPid, mythicDark);
        assertNotNull(darkRej, "LIGHT stance must block Dark gear");
        assertEquals(com.ember.duality.alignment.EquipRejection.Kind.STANCE, darkRej.kind());

        // DARK with 0 score -> Dark & Balance allowed (any tier), Light strictly blocked
        UUID darkPid = UUID.randomUUID();
        AlignmentManager.setClientStance(darkPid, AlignmentStance.DARK);
        AlignmentManager.get(darkPid).setScores(0, 0, 0, 0);
        assertNull(AlignmentManager.checkEquip(darkPid, mythicDark), "DARK stance must allow MYTHIC Dark");
        assertNull(AlignmentManager.checkEquip(darkPid, mythicBalance), "DARK stance must allow MYTHIC Balance");
        var lightRej = AlignmentManager.checkEquip(darkPid, mythicLight);
        assertNotNull(lightRej, "DARK stance must block Light gear");
        assertEquals(com.ember.duality.alignment.EquipRejection.Kind.STANCE, lightRej.kind());

        String tooltips = code(MOD_TOOLTIPS);
        assertTrue(tooltips.contains("AlignmentManager.enforceStanceLocks && profile.affinity().isSuppressedBy(stance)"),
                "ModTooltips must warn about alignment incompatibility when enforceStanceLocks is true");

        String relicSrc = code(RELIC_ITEM);
        assertTrue(relicSrc.contains("public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack)"),
                "RelicItem must support right-click equip via canEquipFromUse");

        String artifactSrc = code(ARTIFACT_ITEM);
        assertTrue(artifactSrc.contains("public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack)"),
                "ArtifactItem must support right-click equip via canEquipFromUse");
        assertTrue(artifactSrc.contains("ModItems.EQUINOX_COMPASS"),
                "ArtifactItem.canEquipFromUse must exempt EQUINOX_COMPASS so right-click locate keeps working");
    }

    // ===== Task 2: The Call of God Switch-State Effect Integrity =====

    @Test
    @DisplayName("Call of God uses distinct UUIDs for Holy damage, Unholy damage, Speed, and Dark Fragility")
    void callOfGodStateModifierUuidsAreDistinct() throws IOException {
        String src = code(DUALITY_CAPABILITY);
        Map<String, String> uuids = new HashMap<>();
        Matcher m = Pattern.compile(
                "private static final UUID (HOLY_DAMAGE_MOD_ID|DAMAGE_MOD_ID|SPEED_MOD_ID|DARK_FRAGILITY_MOD_ID)\\s*=\\s*UUID\\.fromString\\(\"([^\"]+)\"\\)")
                .matcher(src);
        while (m.find()) {
            uuids.put(m.group(1), m.group(2));
        }
        assertEquals(4, uuids.size(), "All 4 state modifier UUID constants must be declared: " + uuids.keySet());
        assertEquals(4, new HashSet<>(uuids.values()).size(),
                "Holy damage, Unholy damage, Speed, and Dark Fragility must use 4 distinct UUIDs: " + uuids);
        // Validate format
        uuids.values().forEach(UUID::fromString);

        assertTrue(src.contains("applyModifier(sp, Attributes.ATTACK_DAMAGE, HOLY_DAMAGE_MOD_ID"),
                "Holy power must use HOLY_DAMAGE_MOD_ID");
        assertTrue(src.contains("applyModifier(sp, Attributes.ATTACK_DAMAGE, DAMAGE_MOD_ID"),
                "Unholy Corrupted power must use DAMAGE_MOD_ID");
        assertFalse(src.contains("if (state != DualityState.UNHOLY && event.player instanceof ServerPlayer sp)"),
                "Old buggy post-branch cleanup that wiped Holy DAMAGE_MOD_ID every tick must stay removed");
    }

    @Test
    @DisplayName("Switching Call of God state immediately applies new modifiers/buffs and never strips player effects")
    void switchStateAppliesImmediatelyWithoutRemovingEffects() throws IOException {
        String cap = code(DUALITY_CAPABILITY);
        assertFalse(cap.contains("removeEffect("), "DualityCapability must not strip player mob effects");
        assertFalse(cap.contains("removeAllEffects("), "DualityCapability must not clear all player mob effects");
        assertTrue(cap.contains("public static void onStateSwitched(ServerPlayer sp, PlayerDualityData data)"),
                "DualityCapability must expose onStateSwitched for immediate state transition updates");
        assertTrue(cap.contains("public static void clearStateModifiers(ServerPlayer sp, PlayerDualityData data)"),
                "DualityCapability must expose clearStateModifiers for unequip/clone cleanup");
        assertFalse(cap.contains("event.player.tickCount % 30 == 0"),
                "Nested %30/%20 regen check caused 60-tick expiry gaps and must stay removed");
        assertTrue(cap.contains("DIVINE_REGEN_DURATION = 80"),
                "Divine Presence Regeneration duration should outlast the 20-tick refresh cadence");

        String packet = code(STATE_SWITCH_PACKET);
        assertTrue(packet.contains("DualityCapability.onStateSwitched(player, data);"),
                "StateSwitchPacket must immediately apply the new state's modifiers and buffs");
        assertFalse(packet.contains("removeEffect"), "StateSwitchPacket must not strip player effects");

        String balance = code(BALANCE_MANAGER);
        assertTrue(balance.contains("applyBalanceModifiers(player, data.getBalanceZone());"),
                "BalanceManager.onStateSwitch must immediately reconcile balance zone modifiers");
        assertFalse(balance.contains("removeEffect"), "BalanceManager must not strip player effects");

        String callItem = code(CALL_OF_GOD);
        assertTrue(callItem.contains("DualityCapability.clearStateModifiers(player, data);"),
                "TheCallOfGodItem.onUnequip must immediately clear state modifiers");
    }

    @Test
    @DisplayName("PlayerDualityDataImpl.cycleState toggles HOLY/UNHOLY without losing relic state, corruption, or balance")
    void cycleStatePreservesRelicData() {
        PlayerDualityDataImpl data = new PlayerDualityDataImpl();
        data.setRelicEquipped(true);
        data.setSoulCorruption(42);
        data.setBalance(18);
        assertNull(data.getActiveState());

        data.cycleState();
        assertEquals(DualityState.HOLY, data.getActiveState());
        assertTrue(data.hasRelicEquipped());
        assertEquals(42, data.getSoulCorruption());
        assertEquals(18, data.getBalance());

        data.cycleState();
        assertEquals(DualityState.UNHOLY, data.getActiveState());
        assertTrue(data.hasRelicEquipped());
        assertEquals(42, data.getSoulCorruption());
        assertEquals(18, data.getBalance());

        data.cycleState();
        assertEquals(DualityState.HOLY, data.getActiveState());
    }

    // ===== Helpers =====

    private static void checkCommonAssets(String id, JsonObject lang, List<String> problems) {
        String key = "item.duality." + id;
        if (!lang.has(key)) {
            problems.add(id + ": missing en_us.json name key " + key);
        } else {
            String name = lang.get(key).getAsString();
            if (name.isBlank()) problems.add(id + ": blank en_us.json name");
            if (!isAsciiOnly(name)) problems.add(id + ": non-ASCII name in en_us.json: " + name);
        }
        if (lang.has(key + ".desc")) {
            problems.add(id + ": must not author .desc override (hides real effects)");
        }
        if (!Files.exists(Path.of(MODEL_DIR, id + ".json"))) {
            problems.add(id + ": missing item model JSON");
        }
        if (!Files.exists(Path.of(TEXTURE_DIR, id + ".png"))) {
            problems.add(id + ": missing item texture PNG");
        }
    }

    private static boolean isAsciiOnly(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 127) return false;
        }
        return true;
    }

    private static Set<String> registeredByCtor(String... ctors) throws IOException {
        String modItems = code(MOD_ITEMS);
        Set<String> ctorSet = Set.of(ctors);
        Set<String> ids = new LinkedHashSet<>();
        Matcher m = Pattern.compile("ITEMS\\.register\\(\"([a-z0-9_]+)\",\\s*([A-Za-z0-9_]+::new)\\)").matcher(modItems);
        while (m.find()) {
            if (ctorSet.contains(m.group(2))) {
                ids.add(m.group(1));
            }
        }
        return ids;
    }

    private static Set<String> readTagValues(Path tagFile) throws IOException {
        JsonArray values = JsonParser.parseString(read(tagFile.toString())).getAsJsonObject().getAsJsonArray("values");
        Set<String> out = new LinkedHashSet<>();
        for (JsonElement el : values) {
            out.add(el.getAsString());
        }
        return out;
    }

    private static String code(String path) throws IOException {
        return read(path).replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)//.*$", "");
    }

    private static String read(String path) throws IOException {
        return Files.readString(Path.of(path), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
}
