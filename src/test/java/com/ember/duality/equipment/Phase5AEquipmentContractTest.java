package com.ember.duality.equipment;

import com.ember.duality.artifact.ArtifactManager;
import com.ember.duality.artifact.ArtifactProfile;
import com.ember.duality.artifact.ArtifactRegistry;
import com.ember.duality.artifact.RelicProfile;
import com.ember.duality.artifact.RelicRegistry;
import com.ember.duality.artifact.effect.ArtifactEffectRegistry;
import com.ember.duality.equipment.effect.ConditionSpec;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import com.ember.duality.equipment.effect.builtin.AmbientSparkleEffectType;
import com.ember.duality.equipment.effect.builtin.ArmorPierceEffectType;
import com.ember.duality.equipment.effect.builtin.AttributeEffectType;
import com.ember.duality.equipment.effect.builtin.BonusDamageEffectType;
import com.ember.duality.equipment.effect.builtin.CooldownReductionEffectType;
import com.ember.duality.equipment.effect.builtin.DamageScaleEffectType;
import com.ember.duality.equipment.effect.builtin.DebuffDurationBonusEffectType;
import com.ember.duality.equipment.effect.builtin.ElementDamageEffectType;
import com.ember.duality.equipment.effect.builtin.ExperienceBonusEffectType;
import com.ember.duality.equipment.effect.builtin.HealWearerEffectType;
import com.ember.duality.equipment.effect.builtin.HostileAttackerCondition;
import com.ember.duality.equipment.effect.builtin.MarkStateEffectType;
import com.ember.duality.equipment.effect.builtin.MaxManaBonusEffectType;
import com.ember.duality.equipment.effect.builtin.MobEffectApplyType;
import com.ember.duality.equipment.effect.builtin.SonicOrBossDamageCondition;
import com.ember.duality.equipment.effect.builtin.StackingProcEffectType;
import com.ember.duality.equipment.effect.builtin.StateActiveCondition;
import com.ember.duality.equipment.effect.builtin.TargetHasEffectCondition;
import com.ember.duality.equipment.effect.builtin.TargetHealthCondition;
import com.ember.duality.equipment.effect.builtin.ThresholdWardEffectType;
import com.ember.duality.resonance.ResonanceManager;
import com.ember.duality.resonance.ResonanceProfile;
import com.ember.duality.resonance.ResonanceRegistry;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies Phase 5A contracts: conditional attribute leak fix, origin_fragment split,
 * MobEffectApplyType icon visibility, lifesteal cooldowns, new Warden Dragon Curios,
 * reworked/differentiated equipment, 12 static Resonance Sets, throttled EffectFeedback,
 * and Curios multi-slot tag assignments.
 */
class Phase5AEquipmentContractTest {

    @BeforeAll
    static void loadProfiles() {
        ArtifactEffectRegistry.onCommonSetup(null);
        // Ensure ResonanceManager static initializer has registered all default sets.
        assertNotNull(ResonanceManager.ATTUNED_FOCUS);
    }

    @Test
    @DisplayName("Conditional effects never leak permanent attribute modifiers")
    void conditionalEffectsDoNotLeakAttributes() {
        EquipmentEffect unconditional = EquipmentEffect.builder(ElementDamageEffectType.ID)
                .trigger(EquipmentTrigger.SKILL_DAMAGE)
                .param("element", "universal")
                .param("value", 0.18)
                .build();
        EquipmentEffect conditional = EquipmentEffect.builder(ElementDamageEffectType.ID)
                .trigger(EquipmentTrigger.SKILL_DAMAGE)
                .param("element", "universal")
                .param("value", 0.12)
                .condition(ConditionSpec.of(StateActiveCondition.ID, "key", "dragon_ascendant"))
                .build();

        assertTrue(EquipmentEffectEngine.shouldCollectAttributes(unconditional));
        assertFalse(EquipmentEffectEngine.shouldCollectAttributes(conditional));

        for (String id : List.of("dragon_essence", "origin_fragment", "relic_of_harmony")) {
            RelicProfile relic = relic(id);
            for (EquipmentEffect effect : relic.getEquipmentEffects()) {
                if (ElementDamageEffectType.ID.equals(effect.typeId()) && !effect.conditions().isEmpty()) {
                    assertFalse(EquipmentEffectEngine.shouldCollectAttributes(effect),
                            id + " conditional element damage must not collect permanent attributes");
                }
            }
        }
    }

    @Test
    @DisplayName("Origin Fragment executes below 35% HP on ATTACK and grants 8s Judgement on KILL")
    void originFragmentExecuteAndJudgement() {
        RelicProfile origin = relic("origin_fragment");
        assertTrue(origin.getEquipmentEffects().stream().anyMatch(e ->
                DamageScaleEffectType.ID.equals(e.typeId())
                        && e.trigger() == EquipmentTrigger.ATTACK
                        && Math.abs(e.params().getFloat("factor", 0f) - 1.20f) < 1.0e-5f
                        && e.conditions().stream().anyMatch(c ->
                                TargetHealthCondition.ID.equals(c.conditionId())
                                        && Math.abs(c.params().getDouble("fraction", 0.0) - 0.35) < 1.0e-6)));

        assertTrue(origin.getEquipmentEffects().stream().anyMatch(e ->
                MarkStateEffectType.ID.equals(e.typeId())
                        && e.trigger() == EquipmentTrigger.KILL
                        && "origin_judgement".equals(e.params().getString("key", ""))
                        && e.params().getInt("duration", 0) == 160));
    }

    @Test
    @DisplayName("MobEffectApplyType defaults to showIcon=true and lifesteal relics have anti-immortality cooldowns")
    void iconsAndLifestealCooldowns() {
        assertTrue(MobEffectApplyType.DEFAULT_SHOW_ICON, "HUD icons must default to visible");

        EquipmentEffect voidHeartHeal = artifact("void_heart").getEquipmentEffects().stream()
                .filter(e -> HealWearerEffectType.ID.equals(e.typeId()))
                .findFirst().orElseThrow();
        assertEquals(35, voidHeartHeal.cooldownTicks(), "void_heart lifesteal cooldown must be 35 ticks");

        EquipmentEffect bloodHeal = relic("relic_of_blood").getEquipmentEffects().stream()
                .filter(e -> HealWearerEffectType.ID.equals(e.typeId()))
                .findFirst().orElseThrow();
        assertEquals(30, bloodHeal.cooldownTicks(), "relic_of_blood lifesteal cooldown must be 30 ticks");

        assertTrue(ArtifactManager.getEquipped(UUID.randomUUID()).isEmpty());
    }

    @Test
    @DisplayName("New Warden Dragon Curios are registered with Mythic stats and no forbidden artifact damage lines")
    void newWardenDragonCuriosRegistered() {
        RelicProfile sovereign = relic("sovereign_resonance_relic");
        assertEquals("MYTHIC", sovereign.getRarity());
        assertTrue(sovereign.getEquipmentEffects().stream().anyMatch(e ->
                ElementDamageEffectType.ID.equals(e.typeId())
                        && Math.abs(e.params().getDouble("value", 0.0) - 0.12) < 1.0e-6));
        assertTrue(sovereign.getEquipmentEffects().stream().anyMatch(e ->
                DamageScaleEffectType.ID.equals(e.typeId())
                        && e.conditions().stream().anyMatch(c -> SonicOrBossDamageCondition.ID.equals(c.conditionId()))
                        && Math.abs(e.params().getFloat("factor", 0f) - 0.75f) < 1.0e-5f));
        assertTrue(sovereign.getEquipmentEffects().stream().anyMatch(e ->
                ThresholdWardEffectType.ID.equals(e.typeId())
                        && e.cooldownTicks() == 700
                        && Math.abs(e.params().getFloat("absorption", 0f) - 8.0f) < 1.0e-5f));

        ArtifactProfile trophy = artifact("warden_dragon_trophy");
        assertEquals("MYTHIC", trophy.getRarity());
        assertTrue(trophy.getEquipmentEffects().stream().anyMatch(e ->
                ExperienceBonusEffectType.ID.equals(e.typeId())
                        && Math.abs(e.params().getDouble("value", 0.0) - 0.05) < 1.0e-6));
        assertTrue(trophy.getEquipmentEffects().stream().anyMatch(e ->
                AmbientSparkleEffectType.ID.equals(e.typeId())));
        assertTrue(trophy.getEquipmentEffects().stream().noneMatch(e ->
                ElementDamageEffectType.ID.equals(e.typeId())));
    }

    @Test
    @DisplayName("Reworked and differentiated items declare their v3.0 mechanics")
    void reworkedAndDifferentiatedItems() {
        assertTrue(artifact("saint_halo").getEquipmentEffects().stream().anyMatch(e ->
                ThresholdWardEffectType.ID.equals(e.typeId()) && e.cooldownTicks() == 500));
        assertTrue(artifact("warrior_oath").getEquipmentEffects().stream().anyMatch(e ->
                HealWearerEffectType.ID.equals(e.typeId())
                        && Math.abs(e.params().getDouble("lifesteal_fraction", 0.0) - 0.15) < 1.0e-6));
        assertTrue(relic("relic_of_aether").getEquipmentEffects().stream().anyMatch(e ->
                MaxManaBonusEffectType.ID.equals(e.typeId())
                        && Math.abs(e.params().getDouble("value", 0.0) - 0.15) < 1.0e-6));
        assertTrue(relic("relic_of_peace").getEquipmentEffects().stream().anyMatch(e ->
                ThresholdWardEffectType.ID.equals(e.typeId()) && e.cooldownTicks() == 300));
        assertTrue(relic("relic_of_harmony").getEquipmentEffects().stream().anyMatch(e ->
                MarkStateEffectType.ID.equals(e.typeId()) && e.params().getBoolean("alternate_poles", false)));

        RelicProfile colossus = relic("colossus");
        assertEquals(2L, colossus.getEquipmentEffects().stream()
                .filter(e -> AttributeEffectType.ID.equals(e.typeId())).count());
        assertTrue(colossus.getEquipmentEffects().stream().anyMatch(e ->
                StackingProcEffectType.ID.equals(e.typeId())
                        && e.params().getInt("max", 0) == 6
                        && e.cooldownTicks() == 120));

        assertTrue(artifact("sextons_file").getEquipmentEffects().stream().anyMatch(e ->
                ArmorPierceEffectType.ID.equals(e.typeId())));
        assertTrue(artifact("abyssal_talisman").getEquipmentEffects().stream().anyMatch(e ->
                DebuffDurationBonusEffectType.ID.equals(e.typeId())));
        assertTrue(artifact("frost_crystal").getEquipmentEffects().stream().anyMatch(e ->
                e.conditions().stream().anyMatch(c -> TargetHasEffectCondition.ID.equals(c.conditionId()))));
        assertTrue(artifact("chrono_pendant").getEquipmentEffects().stream().anyMatch(e ->
                CooldownReductionEffectType.ID.equals(e.typeId())));
        assertTrue(artifact("dark_amulet").getEquipmentEffects().stream().anyMatch(e ->
                e.conditions().stream().anyMatch(c -> HostileAttackerCondition.ID.equals(c.conditionId()))));
        assertTrue(relic("relic_of_sol").getEquipmentEffects().stream().anyMatch(e ->
                BonusDamageEffectType.ID.equals(e.typeId()) && e.cooldownTicks() == 60));
        assertTrue(relic("relic_of_storms").getEquipmentEffects().stream().anyMatch(e ->
                BonusDamageEffectType.ID.equals(e.typeId())
                        && "lightning".equals(e.params().getString("source", ""))));
    }

    @Test
    @DisplayName("Twelve static Resonance Sets are registered and all required items exist")
    void twelveResonanceSetsRegistered() {
        List<ResonanceProfile> staticSets = ResonanceRegistry.getAll().stream()
                .filter(r -> !r.isDynamic())
                .toList();
        assertEquals(12, staticSets.size(), "Expected exactly 12 static Resonance Sets");

        Set<String> requiredNames = Set.of(
                "divine_covenant", "isolation_oath", "twilight_accord", "warden_legacy", "dragon_ascension",
                "solar_vanguard", "stormborn", "frostbound", "blood_pact", "chrono_weaver",
                "sovereigns_echo", "equilibrium_triad");
        for (String name : requiredNames) {
            ResonanceProfile profile = ResonanceRegistry.get(new ResourceLocation("duality", name));
            assertNotNull(profile, "Missing Resonance Set: " + name);
            for (ResourceLocation req : profile.getRequiredItems()) {
                assertTrue(ArtifactRegistry.get(req) != null || RelicRegistry.get(req) != null,
                        "Resonance " + name + " references unknown equipment: " + req);
            }
        }
    }

    @Test
    @DisplayName("Curios slot tags include the 6 multi-slot items and both new Warden Dragon Curios")
    void curiosSlotTagsUpdated() throws IOException {
        assertTrue(tagValues("duality_ring.json").containsAll(Set.of("duality:aether_ring", "duality:shadow_band")));
        assertTrue(tagValues("duality_necklace.json").containsAll(Set.of("duality:chrono_pendant", "duality:dark_amulet")));
        assertTrue(tagValues("duality_charm.json").containsAll(Set.of("duality:celestial_charm", "duality:abyssal_talisman")));
        assertTrue(tagValues("duality_relic.json").contains("duality:sovereign_resonance_relic"));
        assertTrue(tagValues("duality_artifact.json").contains("duality:warden_dragon_trophy"));
    }

    @Test
    @DisplayName("Previously silent effect types and hooks emit throttled feedback and wire Mastery / Warden Dragon drops")
    void feedbackAndHooksWired() throws IOException {
        Path builtin = Path.of("src", "main", "java", "com", "ember", "duality", "equipment", "effect", "builtin");
        for (String file : List.of(
                "BonusDamageEffectType.java",
                "DamageScaleEffectType.java",
                "HealWearerEffectType.java",
                "IgniteEffectType.java",
                "MobEffectApplyType.java",
                "MarkStateEffectType.java",
                "ArmorPierceEffectType.java",
                "CooldownReductionEffectType.java")) {
            String src = Files.readString(builtin.resolve(file), StandardCharsets.UTF_8);
            assertTrue(src.contains("EffectFeedback.subtlePip"),
                    file + " must emit throttled EffectFeedback.subtlePip");
        }

        String sparkle = Files.readString(builtin.resolve("AmbientSparkleEffectType.java"), StandardCharsets.UTF_8);
        assertTrue(sparkle.contains("EffectFeedback.burst"));

        String bridge = Files.readString(
                Path.of("src", "main", "java", "com", "ember", "duality", "equipment", "EquipmentEventBridge.java"),
                StandardCharsets.UTF_8);
        assertTrue(bridge.contains("KEY_MEMORY_MASTERY"));
        assertTrue(bridge.contains("consumeFirstKillRewardEligibility"));
        assertTrue(bridge.contains("SOVEREIGN_RESONANCE_RELIC"));
        assertTrue(bridge.contains("WARDEN_DRAGON_TROPHY"));
        assertTrue(bridge.contains("victim != null && victim != attacker && victim.isAlive()"),
                "onLivingHurt must skip self-damage");
        assertTrue(bridge.contains("boolean isMagic = event.getSource().is(DamageTypes.INDIRECT_MAGIC)"),
                "onLivingHurt must exclude magic/skill hits from melee conditional/mastery scaling");
        assertTrue(bridge.contains("noneMatch(e -> e.getItem().is(ModItems.SOVEREIGN_RESONANCE_RELIC.get()))"),
                "onLivingDrops must avoid duplicate first-kill Sovereign Resonance Relic");

        String engine = Files.readString(
                Path.of("src", "main", "java", "com", "ember", "duality", "equipment", "EquipmentEffectEngine.java"),
                StandardCharsets.UTF_8);
        assertTrue(engine.contains("hasMemoryMastery"));
        assertTrue(engine.contains("shouldCollectAttributes"));
    }

    private static ArtifactProfile artifact(String path) {
        ArtifactProfile p = ArtifactRegistry.get(new ResourceLocation("duality", path));
        assertNotNull(p, "Missing artifact profile: " + path);
        return p;
    }

    private static RelicProfile relic(String path) {
        RelicProfile p = RelicRegistry.get(new ResourceLocation("duality", path));
        assertNotNull(p, "Missing relic profile: " + path);
        return p;
    }

    private static Set<String> tagValues(String fileName) throws IOException {
        Path file = Path.of("src", "main", "resources", "data", "curios", "tags", "items", fileName);
        String json = Files.readString(file, StandardCharsets.UTF_8);
        Set<String> values = new TreeSet<>();
        Matcher m = Pattern.compile("\"(duality:[a-z0-9_]+)\"").matcher(json);
        while (m.find()) {
            values.add(m.group(1));
        }
        return values;
    }
}
