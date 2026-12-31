package com.ember.duality.artifact.effect;

import com.ember.duality.Duality;
import com.ember.duality.alignment.AlignmentWeight;
import com.ember.duality.artifact.*;
import com.ember.duality.element.ElementIds;
import com.ember.duality.equipment.effect.ConditionSpec;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import com.ember.duality.equipment.effect.builtin.AmbientSparkleEffectType;
import com.ember.duality.equipment.effect.builtin.ApplyElementEffectType;
import com.ember.duality.equipment.effect.builtin.ArmorPierceEffectType;
import com.ember.duality.equipment.effect.builtin.AttributeEffectType;
import com.ember.duality.equipment.effect.builtin.BonusDamageEffectType;
import com.ember.duality.equipment.effect.builtin.ChanceCondition;
import com.ember.duality.equipment.effect.builtin.ChannelStabilityEffectType;
import com.ember.duality.equipment.effect.builtin.CooldownReductionEffectType;
import com.ember.duality.equipment.effect.builtin.ElementResistancePenaltyType;
import com.ember.duality.equipment.effect.builtin.FlatMaxManaBonusEffectType;
import com.ember.duality.equipment.effect.builtin.HealingPenaltyEffectType;
import com.ember.duality.equipment.effect.builtin.ManaRegenBonusEffectType;
import com.ember.duality.equipment.effect.builtin.DamageScaleEffectType;
import com.ember.duality.equipment.effect.builtin.DebuffDurationBonusEffectType;
import com.ember.duality.equipment.effect.builtin.ElementDamageEffectType;
import com.ember.duality.equipment.effect.builtin.ExperienceBonusEffectType;
import com.ember.duality.equipment.effect.builtin.HealWearerEffectType;
import com.ember.duality.equipment.effect.builtin.HealthBelowCondition;
import com.ember.duality.equipment.effect.builtin.HostileAttackerCondition;
import com.ember.duality.equipment.effect.builtin.IgniteEffectType;
import com.ember.duality.equipment.effect.builtin.ManaRestoreEffectType;
import com.ember.duality.equipment.effect.builtin.MarkStateEffectType;
import com.ember.duality.equipment.effect.builtin.MaxManaBonusEffectType;
import com.ember.duality.equipment.effect.builtin.MobEffectApplyType;
import com.ember.duality.equipment.effect.builtin.MobTypeCondition;
import com.ember.duality.equipment.effect.builtin.SonicOrBossDamageCondition;
import com.ember.duality.equipment.effect.builtin.StackingProcEffectType;
import com.ember.duality.equipment.effect.builtin.StateActiveCondition;
import com.ember.duality.equipment.effect.builtin.TargetHasEffectCondition;
import com.ember.duality.equipment.effect.builtin.TargetHealthCondition;
import com.ember.duality.equipment.effect.builtin.ThresholdWardEffectType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.*;

/**
 * Maps string-based effect IDs to typed ArtifactEffect objects.
 * Also registers default artifact and relic profiles at mod startup.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ArtifactEffectRegistry {

    private static final Map<String, ArtifactEffect> byId = new LinkedHashMap<>();

    static {
        register("darkness_damage", new ArtifactEffect(ArtifactEffectType.DAMAGE_BONUS, 0.10, "darkness"));
        register("light_damage", new ArtifactEffect(ArtifactEffectType.DAMAGE_BONUS, 0.10, "light"));
        register("darkness_damage_epic", new ArtifactEffect(ArtifactEffectType.DAMAGE_BONUS, 0.12, "darkness"));
        register("light_damage_epic", new ArtifactEffect(ArtifactEffectType.DAMAGE_BONUS, 0.12, "light"));
        register("balanced_damage", new ArtifactEffect(ArtifactEffectType.DAMAGE_BONUS, 0.08, "balanced"));

        // The two rungs below RARE. Every artifact in the registry used to sit at RARE or above, which
        // made the RARE alignment gate in AlignmentManager.validateEquipment unreachable: it wants 8
        // Light or 8 Dark score, alignment score comes only from the weights of equipped items, and
        // there was no sub-RARE Light or Dark item to build that score with. These values are chosen to
        // stay strictly under the tier above them — 0.03 < 0.06 < 0.10 for a side, 0.02 < 0.04 < 0.08
        // for balanced — so a starter artifact can never out-earn the item it is meant to lead to.
        register("light_damage_common", new ArtifactEffect(ArtifactEffectType.DAMAGE_BONUS, 0.03, "light"));
        register("light_damage_uncommon", new ArtifactEffect(ArtifactEffectType.DAMAGE_BONUS, 0.06, "light"));
        register("darkness_damage_common", new ArtifactEffect(ArtifactEffectType.DAMAGE_BONUS, 0.03, "darkness"));
        register("darkness_damage_uncommon", new ArtifactEffect(ArtifactEffectType.DAMAGE_BONUS, 0.06, "darkness"));
        register("balanced_damage_common", new ArtifactEffect(ArtifactEffectType.DAMAGE_BONUS, 0.02, "balanced"));
        register("balanced_damage_uncommon", new ArtifactEffect(ArtifactEffectType.DAMAGE_BONUS, 0.04, "balanced"));
        register("balanced_damage_rare_lite", new ArtifactEffect(ArtifactEffectType.DAMAGE_BONUS, 0.06, "balanced"));

        register("defense_bonus", new ArtifactEffect(ArtifactEffectType.DEFENSE_BONUS, 0.10, "neutral"));
        register("defense_bonus_strong", new ArtifactEffect(ArtifactEffectType.DEFENSE_BONUS, 0.15, "neutral"));
        register("experience_bonus", new ArtifactEffect(ArtifactEffectType.EXPERIENCE_BONUS, 0.15, "neutral"));
        register("movement_speed", new ArtifactEffect(ArtifactEffectType.MOVEMENT_SPEED, 0.08, "neutral"));
        register("max_health", new ArtifactEffect(ArtifactEffectType.MAX_HEALTH, 4.0, "neutral"));
        register("knockback_resist", new ArtifactEffect(ArtifactEffectType.KNOCKBACK_RESIST, 0.35, "neutral"));
        // The sub-RARE share of the same stat, for Equinox Compass. Registered rather than reusing
        // knockback_resist because 0.35 is what the EPIC artifacts carry.
        register("knockback_resist_uncommon", new ArtifactEffect(ArtifactEffectType.KNOCKBACK_RESIST, 0.10, "neutral"));
        register("armor_toughness", new ArtifactEffect(ArtifactEffectType.ARMOR_TOUGHNESS, 2.0, "neutral"));
    }

    private ArtifactEffectRegistry() {}

    public static void register(String effectId, ArtifactEffect effect) {
        byId.put(effectId, effect);
    }

    public static ArtifactEffect get(String effectId) {
        return byId.get(effectId);
    }

    // ===== DEFAULT PROFILE REGISTRATION =====

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        // Artifacts — RARE: 10% damage, EPIC: 12% damage
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("shadow_fragment")).displayName("Shadow Fragment")
                .rarity("RARE").elementAffinity("darkness").description("A shard of pure shadow essence.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage").addEffect("movement_speed").origin(ArtifactOrigin.CRAFTED)
                .addEquipmentEffect(selfEffectOn(EquipmentTrigger.KILL, "minecraft:speed", 60, 1, 60))
                .curse("-10% Light Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("holy_emblem")).displayName("Holy Emblem")
                .rarity("RARE").elementAffinity("light").description("An emblem blessed with sacred light.")
                .alignmentWeight(AlignmentWeight.light(8))
                .addEffect("light_damage").addEffect("defense_bonus").origin(ArtifactOrigin.CRAFTED)
                .addEquipmentEffect(healOn(EquipmentTrigger.DAMAGE_TAKEN, 1.5f, 100))
                .curse("-10% Dark Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("warden_heart")).displayName("Warden Heart")
                .rarity("EPIC").elementAffinity("darkness").description("The still-beating heart of an ancient guardian.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage_epic").addEffect("max_health")
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("factor", 0.85f)
                        .condition(ConditionSpec.of(HealthBelowCondition.ID, "fraction", 0.40))
                        .build())
                .origin(ArtifactOrigin.BOSS).source("Boss: Warden").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("elemental_core")).displayName("Elemental Core")
                .rarity("RARE").elementAffinity("balanced").description("A core humming with balanced energy.")
                .alignmentWeight(AlignmentWeight.of(0, 0, 8))
                .addEffect("balanced_damage").addEffect("defense_bonus").addEffect("knockback_resist")
                .addEquipmentEffect(manaOn(EquipmentTrigger.SKILL_CAST, 4.0, 0.0, 60, "enchant", "chime"))
                .origin(ArtifactOrigin.CRAFTED).curse("-5% Light Res, -5% Dark Res").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("ancient_memory")).displayName("Ancient Memory")
                .rarity("UNCOMMON").elementAffinity("balanced").description("Fragment of knowledge from a bygone era.")
                .alignmentWeight(AlignmentWeight.of(0, 0, 5))
                .addEffect("experience_bonus")
                .addEquipmentEffect(manaOn(EquipmentTrigger.KILL, 4.0, 0.0, 40, "enchant", "chime"))
                .origin(ArtifactOrigin.DUNGEON).build());

        // Golden Gospel — buffed: +10% Light + 10% Defense + Movement + Bonus vs Undead
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("golden_gospel")).displayName("The Golden Gospel")
                .rarity("RARE").elementAffinity("light").description("A holy book radiating divine light.")
                .alignmentWeight(AlignmentWeight.light(8))
                .addEffect("light_damage").addEffect("defense_bonus").addEffect("movement_speed")
                .addEquipmentEffect(onHitBonusVs("undead", 1.20f))
                .origin(ArtifactOrigin.CRAFTED).curse("-15% Dark Resistance").build());

        // The Isolation — buffed: +12% Dark + Knockback Resist + Ambush Strike
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("the_isolation")).displayName("The Isolation")
                .rarity("RARE").elementAffinity("darkness").description("A forbidden grimoire bound in shadow.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage_epic").addEffect("knockback_resist")
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("factor", 1.20f)
                        .condition(new ConditionSpec(TargetHealthCondition.ID, EffectParams.builder()
                                .put("fraction", 0.85)
                                .put("above", true)
                                .build()))
                        .build())
                .origin(ArtifactOrigin.CRAFTED).curse("-15% Light Resistance").build());

        // Duality Codex — buffed: +10% Light + 10% Dark + Defense + Cast Heal
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("duality_codex")).displayName("Duality Codex")
                .rarity("EPIC").elementAffinity("balanced").description("Light and darkness bound as one.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("light_damage").addEffect("darkness_damage").addEffect("defense_bonus")
                .addEquipmentEffect(healOn(EquipmentTrigger.SKILL_CAST, 1.5f, 60))
                .origin(ArtifactOrigin.CRAFTED).build());

        // Eclipse Fragment — buffed: +10% Light + 10% Dark + Twilight Spark
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("eclipse_fragment")).displayName("Eclipse Fragment")
                .rarity("EPIC").elementAffinity("balanced").description("Half sun, half moon — eternal twilight.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("light_damage").addEffect("darkness_damage")
                .addEquipmentEffect(onHitChanceDamage(0.20f, 3.0f, "magic"))
                .origin(ArtifactOrigin.DUNGEON).source("End City").build());

        // Abyssal Memory — buffed: +10% Dark + Speed + Kill Speed
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("abyssal_memory")).displayName("Abyssal Memory")
                .rarity("RARE").elementAffinity("darkness").description("Ancient crystal humming with void energy.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage").addEffect("knockback_resist")
                .addEquipmentEffect(selfEffectOn(EquipmentTrigger.KILL, "minecraft:speed", 80, 0, 40))
                .origin(ArtifactOrigin.DUNGEON).source("Bastion").build());

        // Dungeon artifacts — EPIC tier with strong effects
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("abyssal_crown")).displayName("Abyssal Crown")
                .rarity("EPIC").elementAffinity("darkness").description("A crown worn by forgotten kings of the deep.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage_epic").addEffect("max_health").addEffect("armor_toughness")
                .addEquipmentEffect(EquipmentEffect.builder(BonusDamageEffectType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("amount", 6.0)
                        .param("source", "magic")
                        .condition(ConditionSpec.of(TargetHealthCondition.ID, "fraction", 0.30))
                        .cooldownTicks(60)
                        .build())
                .origin(ArtifactOrigin.DUNGEON).source("Dungeon Boss").curse("-10% Healing received").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("saint_halo")).displayName("Saint's Broken Halo")
                .rarity("EPIC").elementAffinity("light").description("A shattered halo that still holds divine power.")
                .alignmentWeight(AlignmentWeight.light(8))
                .addEffect("light_damage_epic").addEffect("defense_bonus_strong").addEffect("movement_speed")
                .addEquipmentEffect(EquipmentEffect.builder(ThresholdWardEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("min_damage_fraction", 0.25)
                        .param("absorb", 0.50)
                        .param("absorption", 0.0f)
                        .param("duration", 0)
                        .param("resistance", -1)
                        .param("ally_heal", 4.0f)
                        .param("ally_radius", 8.0)
                        .param("particle", "light")
                        .param("sound", "beacon")
                        .cooldownTicks(500)
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(MarkStateEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("key", "light_suppressed")
                        .param("duration", 80)
                        .param("particle", "smoke")
                        .silent()
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(ElementDamageEffectType.ID)
                        .trigger(EquipmentTrigger.SKILL_DAMAGE)
                        .param("element", "light")
                        .param("value", -0.15)
                        .condition(ConditionSpec.of(StateActiveCondition.ID, "key", "light_suppressed"))
                        .silent()
                        .build())
                .origin(ArtifactOrigin.DUNGEON).source("Dungeon Boss").curse("Taking damage reduces Light power").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("warrior_oath")).displayName("Warrior's Last Oath")
                .rarity("EPIC").elementAffinity("balanced").description("The final vow of a warrior who refused to fall.")
                .alignmentWeight(AlignmentWeight.of(4, 0, 8))
                .addEffect("defense_bonus_strong").addEffect("max_health").addEffect("knockback_resist")
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("factor", 1.30f)
                        .condition(ConditionSpec.of(HealthBelowCondition.ID, "fraction", 0.40))
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(HealWearerEffectType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("lifesteal_fraction", 0.15)
                        .param("cap", 8.0f)
                        .condition(ConditionSpec.of(HealthBelowCondition.ID, "fraction", 0.40))
                        .cooldownTicks(20)
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(MobEffectApplyType.ID)
                        .trigger(EquipmentTrigger.TICK)
                        .param("effect", "slowness")
                        .param("amplifier", 1)
                        .param("duration", 60)
                        .param("self", true)
                        .condition(ConditionSpec.of(HealthBelowCondition.ID, "fraction", 0.40))
                        .silent()
                        .build())
                .origin(ArtifactOrigin.DUNGEON).source("Dungeon Boss").curse("Slowed below 40% HP").build());

        // ===== Content Sprint: 15 New Artifacts =====

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("sunfire_emblem")).displayName("Sunfire Emblem")
                .rarity("RARE").elementAffinity("light").description("An emblem forged in solar flame.")
                .alignmentWeight(AlignmentWeight.light(8))
                .addEffect("light_damage").addEffect("defense_bonus")
                .addEquipmentEffect(onHitBonusVs("undead", 1.25f))
                .origin(ArtifactOrigin.CRAFTED).curse("-10% Dark Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("void_heart")).displayName("Void Heart")
                .rarity("EPIC").elementAffinity("darkness").description("A heart consumed by the abyss.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage_epic").addEffect("max_health")
                .addEquipmentEffect(onHitHeal(1.5f, 35))
                .origin(ArtifactOrigin.BOSS).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("celestial_charm")).displayName("Celestial Charm")
                .rarity("RARE").elementAffinity("light").description("A charm blessed by the stars.")
                .alignmentWeight(AlignmentWeight.light(8))
                .addEffect("light_damage").addEffect("movement_speed")
                .addEquipmentEffect(manaOn(EquipmentTrigger.SKILL_CAST, 5.0, 0.0, 80, "enchant", "chime"))
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("abyssal_talisman")).displayName("Abyssal Talisman")
                .rarity("RARE").elementAffinity("darkness").description("A talisman pulsing with deep-sea dread.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage").addEffect("knockback_resist")
                .addEquipmentEffect(EquipmentEffect.builder(DebuffDurationBonusEffectType.ID)
                        .trigger(EquipmentTrigger.PASSIVE)
                        .param("value", 0.25)
                        .build())
                .origin(ArtifactOrigin.DUNGEON).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("chrono_pendant")).displayName("Chrono Pendant")
                .rarity("RARE").elementAffinity("balanced").description("A pendant that bends the flow of time.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("movement_speed").addEffect("experience_bonus")
                .addEquipmentEffect(EquipmentEffect.builder(CooldownReductionEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("fraction", 0.08)
                        .param("particle", "enchant")
                        .param("sound", "chime")
                        .cooldownTicks(40)
                        .build())
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("aether_ring")).displayName("Aether Ring")
                .rarity("RARE").elementAffinity("balanced").description("A ring woven from condensed aether.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("balanced_damage_rare_lite").addEffect("armor_toughness")
                .addEquipmentEffect(manaOn(EquipmentTrigger.SKILL_CAST, 0.0, 0.04, 40, "enchant", "chime"))
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("shadow_band")).displayName("Shadow Band")
                .rarity("RARE").elementAffinity("darkness").description("A band that drinks the surrounding light.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage").addEffect("movement_speed")
                .addEquipmentEffect(onHitMobEffect("minecraft:blindness", 60, 0))
                .origin(ArtifactOrigin.CRAFTED).build());

        // Soul Gem carries no alignment weight. It was absent from the retired ITEM_SCORES table,
        // so contributing nothing is its authentic behaviour, stated explicitly rather than left to a missing key.
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("soul_gem")).displayName("Soul Gem")
                .rarity("RARE").elementAffinity("neutral").description("A crystallized soul fragment humming with life.")
                .alignmentWeight(AlignmentWeight.NONE)
                .addEffect("max_health").addEffect("experience_bonus")
                .addEquipmentEffect(healOn(EquipmentTrigger.KILL, 2.0f, 40))
                .origin(ArtifactOrigin.DUNGEON).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("holy_crest")).displayName("Holy Crest")
                .rarity("EPIC").elementAffinity("light").description("A crest carried by an order of holy knights.")
                .alignmentWeight(AlignmentWeight.light(8))
                .addEffect("light_damage_epic").addEffect("defense_bonus_strong")
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("factor", 0.80f)
                        .condition(ConditionSpec.of(HealthBelowCondition.ID, "fraction", 0.35))
                        .build())
                .origin(ArtifactOrigin.DUNGEON).curse("-10% Dark Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("dark_amulet")).displayName("Dark Amulet")
                .rarity("EPIC").elementAffinity("darkness").description("An amulet steeped in malevolent intent.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage_epic").addEffect("knockback_resist")
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("factor", 0.88f)
                        .condition(ConditionSpec.of(HostileAttackerCondition.ID))
                        .build())
                .origin(ArtifactOrigin.DUNGEON).curse("-10% Light Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("equinox_crown")).displayName("Equinox Crown")
                .rarity("EPIC").elementAffinity("balanced").description("A crown forged at the moment between day and night.")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEffect("balanced_damage").addEffect("max_health").addEffect("armor_toughness")
                .addEquipmentEffect(healOn(EquipmentTrigger.SKILL_CAST, 1.5f, 60))
                .addEquipmentEffect(manaOn(EquipmentTrigger.SKILL_CAST, 4.0, 0.0, 60, "enchant", "chime"))
                .origin(ArtifactOrigin.BOSS).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("titan_core")).displayName("Titan Core")
                .rarity("EPIC").elementAffinity("balanced").description("The power source of an ancient colossus.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("defense_bonus_strong").addEffect("max_health").addEffect("knockback_resist")
                .addEquipmentEffect(selfEffectOn(EquipmentTrigger.DAMAGE_TAKEN, "minecraft:resistance", 60, 1, 160))
                .origin(ArtifactOrigin.BOSS).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("phantom_mirror")).displayName("Phantom Mirror")
                .rarity("RARE").elementAffinity("balanced").description("A mirror reflecting what was and what will be.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("balanced_damage_rare_lite").addEffect("movement_speed")
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("factor", 0.0f)
                        .param("particle", "portal")
                        .param("sound", "shield")
                        .condition(ConditionSpec.of(ChanceCondition.ID, "chance", 0.15))
                        .cooldownTicks(40)
                        .build())
                .addEquipmentEffect(selfEffectOn(EquipmentTrigger.DAMAGE_TAKEN, "minecraft:speed", 60, 1, 80))
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("lightning_orb")).displayName("Lightning Orb")
                .rarity("RARE").elementAffinity("balanced").description("A sphere crackling with captured storm energy.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("balanced_damage").addEffect("movement_speed")
                .addEquipmentEffect(onHitChanceDamage(0.20f, 4.0f, "lightning"))
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("frost_crystal")).displayName("Frost Crystal")
                .rarity("RARE").elementAffinity("balanced").description("An ever-frozen crystal radiating cold authority.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("defense_bonus").addEffect("knockback_resist")
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("factor", 1.12f)
                        .condition(new ConditionSpec(TargetHasEffectCondition.ID, EffectParams.builder()
                                .put("effect", "minecraft:slowness")
                                .put("include_frozen", true)
                                .build()))
                        .build())
                .origin(ArtifactOrigin.CRAFTED).build());

        // ===== Starter artifacts: the rung below RARE =====
        //
        // Nine items, three to a side, at COMMON / UNCOMMON / RARE. They exist because the alignment
        // ladder had no bottom rung. {@code AlignmentManager.validateEquipment} asks a RARE Light
        // artifact for 8 Light score; alignment score is summed only from the weights of equipped items;
        // and every Light and Dark artifact already in this registry is itself RARE or above. A player
        // starting from nothing could therefore never reach the first rung, which also put the Aethernox
        // Bow's Light and Dark states out of reach — the bow reads the same authoritative alignment.
        //
        // The weights are what open it: 3 on a side's Common plus 5 on its Uncommon is exactly the 8 its
        // Rare asks for, so the two starters earn the third rather than anything being granted for free.
        // The six below RARE are each listed in one secondary Curios tag alongside duality_artifact — the
        // same thing holy_emblem already does with duality_necklace — so wearing a pair to build score
        // does not spend the artifact slots the payoff wants. The three RARE ones are artifact-only on
        // purpose: spending the slot is what the payoff costs.
        //
        // Every effect here answers to the item's own name, and the power ordering is strict: the
        // Commons carry one small bonus, the Uncommons add a gated trickle, and only the Rares reach a
        // mechanic worth building around. None of them overtake an existing RARE, let alone an EPIC.

        // --- Light: the sunrise line. Warmth, then pilgrimage, then rite. ---

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("dawn_ember")).displayName("Dawn Ember")
                .rarity("COMMON").elementAffinity("light")
                .description("The first warmth of a sunrise, kept in a clay bead.")
                .alignmentWeight(AlignmentWeight.light(3))
                .addEffect("light_damage_common")
                .origin(ArtifactOrigin.CRAFTED).build());

        // A pilgrim's charm is carried for the road, and a road costs you something: the mend answers
        // being hurt rather than hurting, on a ten-second cooldown, and it is 1 health — two thirds of
        // what RARE Holy Emblem gives on the same trigger at two thirds the cooldown.
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("pilgrims_charm")).displayName("Pilgrim's Charm")
                .rarity("UNCOMMON").elementAffinity("light")
                .description("Worn smooth by a hand that never stopped walking.")
                .alignmentWeight(AlignmentWeight.light(5))
                .addEffect("light_damage_uncommon")
                .addEquipmentEffect(healOn(EquipmentTrigger.DAMAGE_TAKEN, 1.0f, 200))
                .origin(ArtifactOrigin.CRAFTED).build());

        // The rite itself: a lit candle puts real Light on what it touches, which is the first time a
        // starter build can reach the element reaction matrix through melee alone. Consecration is the
        // reward, so the healing is on the kill.
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("reliquary_candle")).displayName("Reliquary Candle")
                .rarity("RARE").elementAffinity("light")
                .description("It has burned in the same reliquary for four hundred years, and has not shortened.")
                .alignmentWeight(AlignmentWeight.light(8))
                .addEffect("light_damage")
                .addEquipmentEffect(applyElementOnHit(ElementIds.LIGHT, 100, 1, 40, "light", "chime"))
                .addEquipmentEffect(healOn(EquipmentTrigger.KILL, 1.5f, 80))
                .origin(ArtifactOrigin.CRAFTED).curse("-5% Dark Resistance").build());

        // --- Dark: the drowned-torch line. Ash, then payment, then rite. ---

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("ashen_cinder")).displayName("Ashen Cinder")
                .rarity("COMMON").elementAffinity("darkness")
                .description("What is left when a torch is drowned.")
                .alignmentWeight(AlignmentWeight.dark(3))
                .addEffect("darkness_damage_common")
                .origin(ArtifactOrigin.CRAFTED).build());

        // A coin left on a grave is paid when something dies, so the token pays out on the kill and not
        // on the swing — the mirror of Pilgrim's Charm, which answers being hurt.
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("grave_token")).displayName("Grave Token")
                .rarity("UNCOMMON").elementAffinity("darkness")
                .description("A coin left on a grave. Someone always collects.")
                .alignmentWeight(AlignmentWeight.dark(5))
                .addEffect("darkness_damage_uncommon")
                .addEquipmentEffect(healOn(EquipmentTrigger.KILL, 1.0f, 60))
                .origin(ArtifactOrigin.CRAFTED).build());

        // The censer swung at a wake: it leaves Darkness on what it passes over, and what it censes
        // goes weak. Weakness rather than damage because a funeral rite diminishes; it does not strike.
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("gravewake_censer")).displayName("Gravewake Censer")
                .rarity("RARE").elementAffinity("darkness")
                .description("Swung over the dead until the smoke forgets which of you it was for.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage")
                .addEquipmentEffect(applyElementOnHit(ElementIds.DARKNESS, 100, 1, 40, "soul", "bell"))
                .addEquipmentEffect(onHitMobEffect("minecraft:weakness", 60, 0))
                .origin(ArtifactOrigin.CRAFTED).curse("-5% Light Resistance").build());

        // --- Balance: the level-needle line. Coin, then compass, then treaty. ---
        //
        // This line needs no 3-plus-5 arithmetic. validateEquipment gates a BALANCED item on
        // {@code getEffectiveDiff() > 15 && getBalanceScore() < required / 2} rather than on an absolute
        // floor, so a player who has not committed hard to one side can reach Concord Seal directly.
        // The weights still climb 3 → 5 → 8 so the line reads as a ladder like the other two.

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("twin_coin")).displayName("Twin Coin")
                .rarity("COMMON").elementAffinity("balanced")
                .description("One face bright, one face dark. It always lands on its edge.")
                .alignmentWeight(AlignmentWeight.balanced(1, 3))
                .addEffect("balanced_damage_common")
                .origin(ArtifactOrigin.CRAFTED).build());

        // Knockback resistance is the compass's own fantasy read literally: a needle that rests level is
        // a needle nothing shoves off true. 0.10 against the 0.35 the EPIC artifacts carry.
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("equinox_compass")).displayName("Equinox Compass")
                .rarity("UNCOMMON").elementAffinity("balanced")
                .description("Its needle rests level, pointing at neither pole.")
                .alignmentWeight(AlignmentWeight.balanced(2, 5))
                .addEffect("balanced_damage_uncommon").addEffect("knockback_resist_uncommon")
                .origin(ArtifactOrigin.CRAFTED).build());

        // A treaty is worth something only under pressure, so the mitigation is conditioned on being
        // pressed rather than running all the time. 0.90 is the gentlest factor of the three artifacts
        // that carry one — Warden Heart is 0.85 and Holy Crest 0.80, both EPIC.
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("concord_seal")).displayName("Concord Seal")
                .rarity("RARE").elementAffinity("balanced")
                .description("A treaty pressed in wax between two powers that hate each other.")
                .alignmentWeight(AlignmentWeight.balanced(3, 8))
                .addEffect("balanced_damage")
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("factor", 0.90f)
                        .condition(ConditionSpec.of(HealthBelowCondition.ID, "fraction", 0.40))
                        .build())
                .origin(ArtifactOrigin.CRAFTED).build());

        // --- Two more UNCOMMON artifacts: the 2/2/2 parity line ---
        //
        // The UNCOMMON artifact row shipped as 1 light / 1 dark / 0 balanced only by omission — the
        // balanced line's UNCOMMON rung is equinox_compass, so the row is 2/0/0 + 0/2/0 + 0/2/0 in
        // the census. These two close the row at one per side without touching the starters: they
        // are both second UNCOMMONs for their sides, so each side keeps a choice at the rung rather
        // than the one item.

        // Sunbead Rosary — the other Light UNCOMMON. Where Pilgrim's Charm answers being hurt, the
        // rosary answers spending: a strand of prayer beads pays out when its wearer casts, so the
        // two UNCOMMONs of the Light line split by build shape rather than by number.
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("sunbead_rosary")).displayName("Sunbead Rosary")
                .rarity("UNCOMMON").elementAffinity("light")
                .description("A strand of beads, one of which catches light it should not have.")
                .alignmentWeight(AlignmentWeight.light(5))
                .addEffect("light_damage_uncommon")
                .addEquipmentEffect(healOn(EquipmentTrigger.SKILL_CAST, 1.0f, 100))
                .origin(ArtifactOrigin.CRAFTED).build());

        // Sexton's File — the other Dark UNCOMMON. The sexton's trade is what is left after the
        // burial: the file rasps and the dust falls, and every stroke the wearer lands leaves a
        // trace of what it worked on. Slow, not damage — the mirror of the rosary's cast-heal.
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("sextons_file")).displayName("Sexton's File")
                .rarity("UNCOMMON").elementAffinity("darkness")
                .description("It rasps on nothing, and the dust that falls is not any dust you know.")
                .alignmentWeight(AlignmentWeight.dark(5))
                .addEffect("darkness_damage_uncommon")
                .addEquipmentEffect(EquipmentEffect.builder(ArmorPierceEffectType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("fraction", 0.10)
                        .param("cap", 6.0f)
                        .build())
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("warden_dragon_trophy")).displayName("Warden Dragon Trophy")
                .rarity("MYTHIC").elementAffinity("balanced")
                .description("A resonating echo-crown carved from the Fallen Sovereign.")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(EquipmentEffect.builder(ExperienceBonusEffectType.ID)
                        .trigger(EquipmentTrigger.XP_GAIN)
                        .param("value", 0.25)
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(AmbientSparkleEffectType.ID)
                        .trigger(EquipmentTrigger.TICK)
                        .param("particle", "shadow")
                        .param("count", 2)
                        .param("label", "Emits Sovereign Sculk Sparkles")
                        .cooldownTicks(12)
                        .build())
                .origin(ArtifactOrigin.BOSS).source("Boss: Warden Dragon").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("dawn_seraph_trophy")).displayName("Dawn Seraph Trophy")
                .rarity("MYTHIC").elementAffinity("light")
                .description("A gilded plume-halo wrested from Solariel, The Gilded Arbiter.")
                .alignmentWeight(AlignmentWeight.light(10))
                .addEquipmentEffect(EquipmentEffect.builder(ExperienceBonusEffectType.ID)
                        .trigger(EquipmentTrigger.XP_GAIN)
                        .param("value", 0.25)
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(AmbientSparkleEffectType.ID)
                        .trigger(EquipmentTrigger.TICK)
                        .param("particle", "light")
                        .param("count", 2)
                        .param("label", "Emits Gilded Dawn Motes")
                        .cooldownTicks(12)
                        .build())
                .origin(ArtifactOrigin.BOSS).source("Boss: Dawn Seraph (Solariel)").build());

        // ===== Low-tier relics: the rung below EPIC =====
        //
        // Every relic in the registry sat at EPIC or above, which made the relic slot a slot you
        // either already deserved or never touched — the same missing-bottom-rung problem the
        // starter artifacts fixed for the artifact slot. Six items, three to a side, at COMMON /
        // UNCOMMON, in the starter-ladder discipline: the Commons are one small damage line and
        // nothing else, the Uncommons add exactly one gated mechanic that answers the item's name,
        // and every number sits strictly under the EPIC tier's (0.10-0.12 on the damage line), so
        // no low-rarity relic can outperform a high-rarity one on the same stat.
        //
        // The weights deliberately mirror the starter artifacts' 3/5 shape rather than the EPIC+
        // relics' 12: a relic slot is earned later than an artifact slot, but the bottom of the
        // ladder has to be climbable by the same arithmetic.

        // ===== v4.5.0 — Mana, Regen & Anti-Interrupt Artifacts (placed strictly above RelicRegistry!) =====
        // Low / Common-Rare Tier (craftable + chest loot) — Artifacts carry NO element-typed damage line.
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("aether_vessel")).displayName("Aether Vessel")
                .rarity("UNCOMMON").elementAffinity("neutral")
                .description("A cracked glass flask holding calm ambient ether.")
                .alignmentWeight(AlignmentWeight.NONE)
                .origin(ArtifactOrigin.CRAFTED).source("Crafted / Dungeon Chests")
                .addEquipmentEffect(flatMana(35.0))
                .addEquipmentEffect(manaRegen(0.8))
                .addEquipmentEffect(EquipmentEffect.builder(AttributeEffectType.ID)
                        .trigger(EquipmentTrigger.PASSIVE)
                        .param("attribute", "minecraft:generic.attack_damage")
                        .param("value", -0.04)
                        .param("operation", "multiply_total")
                        .param("slug", "aether_vessel_ad_penalty")
                        .silent()
                        .build())
                .curse("-4% Attack Damage").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("solar_astrolabe_shard")).displayName("Solar Astrolabe Shard")
                .rarity("RARE").elementAffinity("light")
                .description("A gilded brass arc tuned to dawn starlight.")
                .alignmentWeight(AlignmentWeight.light(6))
                .origin(ArtifactOrigin.CRAFTED).source("Crafted / Spire Chests")
                .addEquipmentEffect(flatMana(65.0))
                .addEquipmentEffect(manaRegen(1.4))
                .curse("-8% Dark Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("umbral_phylactery")).displayName("Umbral Phylactery")
                .rarity("RARE").elementAffinity("darkness")
                .description("A dark iron reliquary that drinks lingering void.")
                .alignmentWeight(AlignmentWeight.dark(6))
                .origin(ArtifactOrigin.CRAFTED).source("Crafted / Depths Chests")
                .addEquipmentEffect(flatMana(70.0))
                .addEquipmentEffect(manaRegen(1.2))
                .curse("-8% Healing Received").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("ironwill_medallion")).displayName("Ironwill Medallion")
                .rarity("EPIC").elementAffinity("neutral")
                .description("An unyielding bronze seal hammered in bossfire.")
                .alignmentWeight(AlignmentWeight.NONE)
                .origin(ArtifactOrigin.BOSS).source("Boss: Wither / Ender Dragon")
                .addEquipmentEffect(flatMana(70.0))
                .addEquipmentEffect(manaRegen(1.5))
                .addEquipmentEffect(channelStability())
                .addEquipmentEffect(EquipmentEffect.builder(AttributeEffectType.ID)
                        .trigger(EquipmentTrigger.PASSIVE)
                        .param("attribute", "minecraft:generic.movement_speed")
                        .param("value", -0.06)
                        .param("operation", "multiply_total")
                        .param("slug", "ironwill_speed_penalty")
                        .silent()
                        .build())
                .curse("-6% Movement Speed").build());

        // --- COMMON: one line each, nothing else. ---

        // Kindled Wick (Light) — the wick that has not gone out yet. One small light line.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("kindled_wick")).name("Kindled Wick")
                .rarity("COMMON").source("Crafted").passiveEffect("+3% Light Damage")
                .alignmentWeight(AlignmentWeight.light(3))
                .addEquipmentEffect(relicDamage("light", 0.03))
                .build());

        // Umbra Mote (Dark) — a speck of shadow that drifts with whoever carries it.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("umbra_mote")).name("Umbra Mote")
                .rarity("COMMON").source("Crafted").passiveEffect("+3% Dark Damage")
                .alignmentWeight(AlignmentWeight.dark(3))
                .addEquipmentEffect(relicDamage("dark", 0.03))
                .build());

        // Level Stone (Balance) — a plumb-bob that hangs true.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("level_stone")).name("Level Stone")
                .rarity("COMMON").source("Crafted").passiveEffect("+3% Balanced Damage")
                .alignmentWeight(AlignmentWeight.balanced(1, 3))
                .addEquipmentEffect(relicDamage("balanced", 0.03))
                .build());

        // --- UNCOMMON: the line plus one gated mechanic, answering the name. ---

        // Morning Censer (Light) — swung at first light, it leaves Light on what it passes. The
        // first time a low-tier relic reaches the element reaction matrix; the LEGENDARY Celestial
        // Core does the same at 120 ticks and full strength, so this is deliberately the weak draft.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("morning_censer")).name("Morning Censer")
                .rarity("UNCOMMON").source("Crafted").passiveEffect("+6% Light Damage; strikes leave a trace of Light")
                .alignmentWeight(AlignmentWeight.light(5))
                .addEquipmentEffect(relicDamage("light", 0.06))
                .addEquipmentEffect(applyElementOnHit(ElementIds.LIGHT, 60, 1, 60, "light", "chime"))
                .build());

        // Dirge Bell (Dark) — the bell tolls for what the wearer strikes, and what it tolls for
        // goes weak. The small sibling of the GRAVEWAKE_CENSER Weakness shape, on a relic.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("dirge_bell")).name("Dirge Bell")
                .rarity("UNCOMMON").source("Crafted").passiveEffect("+6% Dark Damage; strikes weaken their target")
                .alignmentWeight(AlignmentWeight.dark(5))
                .addEquipmentEffect(relicDamage("dark", 0.06))
                .addEquipmentEffect(onHitMobEffect("minecraft:weakness", 40, 0))
                .build());

        // Wayfarer's Knot (Balance) — two cords, one bright and one dark, crossing. The traveller
        // who ties it does not trip: the knot answers being shoved, with a cooldown, the way
        // equinox_compass answers it with a stat.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("wayfarers_knot")).name("Wayfarer's Knot")
                .rarity("UNCOMMON").source("Crafted").passiveEffect("+6% Balanced Damage; recovers footing when knocked back")
                .alignmentWeight(AlignmentWeight.balanced(2, 5))
                .addEquipmentEffect(relicDamage("balanced", 0.06))
                .addEquipmentEffect(selfEffectOn(EquipmentTrigger.DAMAGE_TAKEN, "minecraft:speed", 40, 0, 100))
                .build());

        // ===== Legacy relics =====
        // These previously had behaviour but no profile: their bonuses lived only in the
        // hardcoded RELIC_EFFECTS table. Profiles added so the data is authoritative.
        //
        // Every relic below kept the damage percentage it shipped with — nothing was reduced and
        // nothing was deleted — and gained one mechanic that answers "what does wearing this make me
        // do differently?". A percentage cannot answer that question: it applies whether the player is
        // paying attention or not, so two relics differing only in their number play identically. The
        // added mechanics are each gated by something the player controls (a target commitment, a
        // health threshold, a trigger, a cooldown), which is what keeps the set from becoming a stack
        // of unconditional bonuses.

        // Darkness Core — the mark-and-detonate relic. Commit to one enemy for eight hits and the
        // accumulated marks pay out as an area burst that leaves Darkness behind. Switching targets or
        // letting six seconds pass throws the progress away, so it rewards focus over flailing.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("darkness_core")).name("Darkness Core")
                .rarity("LEGENDARY").source("Depths").passiveEffect("+15% Darkness Damage")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(relicDamage("darkness", 0.15))
                .addEquipmentEffect(EquipmentEffect.builder(StackingProcEffectType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("key", "shadow_mark")
                        .param("max", 8)
                        .param("window", 120)
                        .param("radius", 4.0)
                        .param("damage", 6.0)
                        .param("health_scale", 0.08)
                        .param("element", ElementIds.DARKNESS)
                        .param("element_duration", 120)
                        .param("particle", "shadow")
                        .param("sound", "detonate")
                        .cooldownTicks(160)
                        .build())
                .build());

        // Nether Soul — souls of the slain become fuel. The only relic that converts kills into casting
        // resource, which changes how a caster treats a crowd: minions stop being an obstacle between
        // them and the next heavy spell and become the reason they can afford it.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("nether_soul")).name("Nether Soul")
                .rarity("EPIC").source("Nether").passiveEffect("+12% Darkness Damage")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(relicDamage("darkness", 0.12))
                .addEquipmentEffect(manaOn(EquipmentTrigger.KILL, 14.0, 0.0, 60, "soul_flame", "resonate"))
                .build());

        // Dragon Essence — a kill opens a five-second window in which every element hits harder. The
        // one relic that snowballs, and deliberately the only one: the window is short, it has to be
        // re-earned, and its peak (+30% during) sits at what two ordinary relics grant permanently.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("dragon_essence")).name("Dragon Essence")
                .rarity("MYTHIC").source("Ender Dragon").passiveEffect("+18% Universal Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.18))
                .addEquipmentEffect(EquipmentEffect.builder(MarkStateEffectType.ID)
                        .trigger(EquipmentTrigger.KILL)
                        .param("key", "dragon_ascendant")
                        .param("duration", 100)
                        .silent()
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(ElementDamageEffectType.ID)
                        .trigger(EquipmentTrigger.SKILL_DAMAGE)
                        .param("element", "universal")
                        .param("value", 0.12)
                        .condition(new ConditionSpec(StateActiveCondition.ID, EffectParams.builder()
                                .put("key", "dragon_ascendant")
                                .put("label", "for 5s after a kill")
                                .build()))
                        .build())
                .build());

        // Void Crystal — a single defensive reaction rather than a defensive statistic. The player never
        // learns whether flat mitigation saved them; this fires once, loudly, at the moment a hit would
        // have dropped them low, and then is gone for forty-five seconds.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("void_crystal")).name("Void Crystal")
                .rarity("EPIC").source("The End").passiveEffect("+10% Universal Damage")
                .alignmentWeight(AlignmentWeight.of(0, 6, 6))
                .addEquipmentEffect(relicDamage("universal", 0.10))
                .addEquipmentEffect(EquipmentEffect.builder(ThresholdWardEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("fraction", 0.30)
                        .param("absorb", 0.5)
                        .param("absorption", 6.0)
                        .param("duration", 100)
                        .param("resistance", 1)
                        .param("particle", "portal")
                        .param("sound", "portal")
                        .cooldownTicks(900)
                        .build())
                .build());

        // Duality Fragment — sustain paid for by casting rather than by hitting. Every other lifesteal
        // in the set is on ATTACK, which rewards standing in melee; this one rewards spending mana, so
        // it is the relic that makes a pure caster survivable without a weapon in hand.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("duality_fragment")).name("Duality Fragment")
                .rarity("LEGENDARY").source("Balance Trial").passiveEffect("+12% Balanced Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 8))
                .addEquipmentEffect(relicDamage("balanced", 0.12))
                .addEquipmentEffect(healOn(EquipmentTrigger.SKILL_CAST, 2.0f, 40))
                .build());

        // Celestial Core — puts a real Light affliction on what the wearer strikes. Until now nothing
        // worn could apply an element at all, so the reaction matrix was reachable only by casting and a
        // melee build had no way into it. This is the light half; Relic of Storms covers Wind.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("celestial_core")).name("Celestial Core")
                .rarity("LEGENDARY").source("Celestial Realm").passiveEffect("+15% Light Damage")
                .alignmentWeight(AlignmentWeight.light(12))
                .addEquipmentEffect(relicDamage("light", 0.15))
                .addEquipmentEffect(applyElementOnHit(ElementIds.LIGHT, 120, 1, 30, "light", "chime"))
                .build());

        // Origin Fragment — the finisher, reworked from its shipped shape. What it used to carry was
        // conditional bonus damage below 30% target health — mechanically identical to the EPIC
        // Abyssal Crown's execute effect with a bigger number, which is exactly the "EPIC + more
        // damage" the tier contract forbids at MYTHIC. The finisher identity is kept and made
        // build-defining instead: a kill on a target the wearer personally brought low opens a short
        // Judgement window in which every element they deal hits harder. Closing a fight you
        // started — rather than a kill someone else softened, or any kill at all, which is Dragon
        // Essence's shape — becomes the thing the rest of the build is arranged around: the wearer
        // saves the skill cast for the moment the window opens, exactly like a rhythm weapon's
        // armed strike. The execute bonus is gone; what replaces it is a state, and states are what
        // the rotation plays against.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("origin_fragment")).name("Origin Fragment")
                .rarity("MYTHIC").source("Origin")
                .passiveEffect("Judgement: deals +20% execute damage below 35% target HP; kills open "
                        + "an 8s window granting +15% Universal Damage.")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.15))
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("factor", 1.20f)
                        .condition(ConditionSpec.of(TargetHealthCondition.ID, "fraction", 0.35))
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(MarkStateEffectType.ID)
                        .trigger(EquipmentTrigger.KILL)
                        .param("key", "origin_judgement")
                        .param("duration", 160)
                        .silent()
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(ElementDamageEffectType.ID)
                        .trigger(EquipmentTrigger.SKILL_DAMAGE)
                        .param("element", "universal")
                        .param("value", 0.15)
                        .condition(new ConditionSpec(StateActiveCondition.ID, EffectParams.builder()
                                .put("key", "origin_judgement")
                                .put("label", "for 8s after a kill")
                                .build()))
                        .build())
                .build());

        // ===== Content Sprint: 15 New Relics =====

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_sol")).name("Relic of Sol")
                .rarity("LEGENDARY").source("Solar Temple").passiveEffect("+15% Light Damage")
                .alignmentWeight(AlignmentWeight.light(12))
                .addEquipmentEffect(relicDamage("light", 0.15))
                .addEquipmentEffect(onHitBonusVs("undead", 1.40f))
                .addEquipmentEffect(EquipmentEffect.builder(BonusDamageEffectType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("amount", 4.0f)
                        .param("source", "magic")
                        .param("element", ElementIds.LIGHT)
                        .param("element_duration", 60)
                        .param("particle", "light")
                        .param("sound", "chime")
                        .cooldownTicks(60)
                        .build())
                .build());

        // Luna's weight was AlignmentWeight.balanced(6, 8) — the exact triple Duality Fragment carries
        // three registrations above — while the relic itself grants +15% Dark Damage. That made it the
        // only single-alignment relic in the file not weighted light(12)/dark(12), and it read as
        // BALANCED to both the tooltip and dominance counting: Dark power with none of the Dark
        // dominance cost, which is a progression bypass rather than a design choice. It now mirrors
        // Relic of Sol, its opposite number.
        //
        // Sol amplifies against a mob category; Luna, its counterpart, amplifies against the unhurt —
        // the ambush relic. It needs no cooldown because it disarms itself: one hit drops the target
        // below the threshold, so the bonus applies at most once per enemy per engagement.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_luna")).name("Relic of Luna")
                .rarity("LEGENDARY").source("Lunar Sanctum").passiveEffect("+15% Dark Damage")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(relicDamage("dark", 0.15))
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("factor", 1.30f)
                        .condition(new ConditionSpec(TargetHealthCondition.ID, EffectParams.builder()
                                .put("fraction", 0.85)
                                .put("above", true)
                                .build()))
                        .build())
                .build());

        // Relic of Aether — mana back for casting, where Nether Soul pays for killing. The two answer
        // the same shortage from opposite directions, so which one a player wears depends on whether
        // their fights have adds in them.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_aether")).name("Relic of Aether")
                .rarity("LEGENDARY").source("Sky Citadel").passiveEffect("+15% Light Damage, +15% Max Mana")
                .alignmentWeight(AlignmentWeight.light(12))
                .addEquipmentEffect(relicDamage("light", 0.15))
                .addEquipmentEffect(EquipmentEffect.builder(MaxManaBonusEffectType.ID)
                        .trigger(EquipmentTrigger.PASSIVE)
                        .param("value", 0.15)
                        .build())
                .addEquipmentEffect(manaOn(EquipmentTrigger.SKILL_CAST, 0.0, 0.12, 40, "enchant", "chime"))
                .addEquipmentEffect(EquipmentEffect.builder(CooldownReductionEffectType.ID)
                        .trigger(EquipmentTrigger.SKILL_CAST)
                        .param("fraction", 0.10)
                        .param("particle", "enchant")
                        .param("sound", "chime")
                        .cooldownTicks(40)
                        .build())
                .build());

        // Relic of Abyss — power that only exists where the wearer is in danger of losing it. The
        // inverse of a safety net: it pays for staying in a fight the tooltip is telling you to leave.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_abyss")).name("Relic of Abyss")
                .rarity("LEGENDARY").source("Abyssal Trench").passiveEffect("+15% Dark Damage")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(relicDamage("dark", 0.15))
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("factor", 1.25f)
                        .condition(ConditionSpec.of(HealthBelowCondition.ID, "fraction", 0.35))
                        .build())
                .build());

        // Relic of Time — a kill buys mobility. The chase-and-reposition relic: it turns a finished
        // enemy into the means of reaching the next one, which is what makes it feel like time rather
        // than another damage line.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_time")).name("Relic of Time")
                .rarity("EPIC").source("Chrono Vault").passiveEffect("+12% Balanced Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("balanced", 0.12))
                .addEquipmentEffect(selfEffectOn(EquipmentTrigger.KILL, "minecraft:speed", 100, 1, 20))
                .build());

        // Relic of War — retaliation. The only relic that reads the wearer being hit as an opportunity,
        // so it rewards trading blows where Relic of Peace rewards surviving them.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_war")).name("Relic of War")
                .rarity("EPIC").source("Battlefield Ruins").passiveEffect("+12% Universal Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.12))
                .addEquipmentEffect(selfEffectOn(EquipmentTrigger.DAMAGE_TAKEN, "minecraft:strength", 120, 0, 120))
                .build());

        // Relic of Peace — mitigation that only exists in the half of the health bar where it matters.
        // Distinct from an artifact's flat defence (always on, never noticed) and from Void Crystal's
        // ward (one reaction, long cooldown): this is a sustained floor under a losing fight.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_peace")).name("Relic of Peace")
                .rarity("EPIC").source("Sanctuary").passiveEffect("+12% Light Damage, -12% Damage Taken")
                .alignmentWeight(AlignmentWeight.light(12))
                .addEquipmentEffect(relicDamage("light", 0.12))
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("factor", 0.88f)
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(ThresholdWardEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("fraction", 0.40)
                        .param("absorb", 0.0)
                        .param("absorption", 6.0f)
                        .param("duration", 0)
                        .param("resistance", -1)
                        .param("knockback", 1.0)
                        .param("particle", "light")
                        .param("sound", "shield")
                        .cooldownTicks(300)
                        .build())
                .build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_storms")).name("Relic of Storms")
                .rarity("EPIC").source("Storm Peak").passiveEffect("+12% Universal Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.12))
                .addEquipmentEffect(applyElementOnHit(ElementIds.WIND, 100, 1, 30, "spark", "thunder"))
                .addEquipmentEffect(EquipmentEffect.builder(BonusDamageEffectType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("amount", 2.5f)
                        .param("source", "lightning")
                        .param("element", ElementIds.LIGHTNING)
                        .param("element_duration", 60)
                        .param("particle", "spark")
                        .param("sound", "thunder")
                        .condition(ConditionSpec.of(ChanceCondition.ID, "chance", 0.20))
                        .build())
                .build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_frost")).name("Relic of Frost")
                .rarity("EPIC").source("Frozen Depths").passiveEffect("+12% Universal Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.12))
                .addEquipmentEffect(onHitMobEffect("minecraft:slowness", 60, 1))
                .addEquipmentEffect(applyElementOnHit(ElementIds.ICE, 100, 1, 30, "snowflake", "shatter"))
                .build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_flames")).name("Relic of Flames")
                .rarity("EPIC").source("Infernal Core").passiveEffect("+12% Universal Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.12))
                .addEquipmentEffect(onHitIgnite(4))
                .addEquipmentEffect(applyElementOnHit(ElementIds.FIRE, 100, 1, 30, "flame", "blast"))
                .build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_blood")).name("Relic of Blood")
                .rarity("EPIC").source("Crimson Altar").passiveEffect("+12% Dark Damage")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(relicDamage("dark", 0.12))
                .addEquipmentEffect(onHitHeal(1.5f, 30)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_lightning")).name("Relic of Lightning")
                .rarity("EPIC").source("Thunder Spire").passiveEffect("+12% Universal Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.12))
                .addEquipmentEffect(onHitChanceDamage(0.20f, 4.0f, "lightning"))
                .addEquipmentEffect(applyElementOnHit(ElementIds.LIGHTNING, 80, 1, 30, "spark", "thunder"))
                .build());

        // Relic of Shadows — saps what it strikes. Frost slows an enemy's approach, Shadows blunts its
        // swing: the same trigger, opposite halves of the threat an attacker represents.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_shadows")).name("Relic of Shadows")
                .rarity("EPIC").source("Shadow Realm").passiveEffect("+12% Dark Damage")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(relicDamage("dark", 0.12))
                .addEquipmentEffect(onHitMobEffect("minecraft:weakness", 100, 0))
                .build());

        // Relic of Harmony — casting is normally the moment a player is most exposed: committed,
        // stationary, out of mana. This makes the three seconds after a cast the safest window instead
        // of the most dangerous one, which inverts how the whole casting rhythm is played.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_harmony")).name("Relic of Harmony")
                .rarity("MYTHIC").source("Unknown")
                .passiveEffect("Alternating Harmony: weaving Light and Dark skills maintains +18% Universal Damage and -18% damage taken for 5s.")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("balanced", 0.15))
                .addEquipmentEffect(EquipmentEffect.builder(MarkStateEffectType.ID)
                        .trigger(EquipmentTrigger.SKILL_CAST)
                        .param("key", "harmony")
                        .param("duration", 100)
                        .param("alternate_poles", true)
                        .param("pair_window", 200)
                        .silent()
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(ElementDamageEffectType.ID)
                        .trigger(EquipmentTrigger.SKILL_DAMAGE)
                        .param("element", "universal")
                        .param("value", 0.18)
                        .condition(new ConditionSpec(StateActiveCondition.ID, EffectParams.builder()
                                .put("key", "harmony")
                                .put("label", "for 5s after alternating Light & Dark")
                                .build()))
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("factor", 0.82f)
                        .condition(new ConditionSpec(StateActiveCondition.ID, EffectParams.builder()
                                .put("key", "harmony")
                                .put("label", "for 5s after alternating Light & Dark")
                                .build()))
                        .build())
                .build());

        // Relic of Void — the risk relic, reworked from its shipped shape. What it used to carry was
        // conditional bonus damage and a Darkness proc below half health — two gated procs of kinds
        // the EPIC tier already ships (Abyssal Crown, Warden Heart, Relic of Abyss all gate on
        // health), which is a pile of effects rather than a build decision, and at MYTHIC the tier
        // contract wants the one thing the rest of the build is arranged around. The identity stays
        // — power that only exists where the wearer is in danger of losing it — and becomes a
        // conversion instead: below half health, a share of every hit the wearer takes comes back as
        // healing, and every blow they land drags the Darkness of the void onto the target. The
        // wielder's decision changes: they stop retreating at the threshold and start playing on
        // the dangerous side of it, because that is where the relic pays. Deliberately no damage
        // bonus at all in the risk window — a conversion is worth a MYTHIC slot on its own, and
        // adding a multiplier on top would be the overload the brief warns against.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_void")).name("Relic of Void")
                .rarity("MYTHIC").source("The Void")
                .passiveEffect("+15% Universal Damage. Below half health the Void feeds you: part "
                        + "of the damage you take returns as healing, and your strikes drag the "
                        + "void's Darkness onto their target.")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(relicDamage("universal", 0.15))
                .addEquipmentEffect(EquipmentEffect.builder(HealWearerEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("amount", 3.0f)
                        .condition(ConditionSpec.of(HealthBelowCondition.ID, "fraction", 0.50))
                        .cooldownTicks(40)
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(MobEffectApplyType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("effect", "minecraft:darkness")
                        .param("duration", 80)
                        .param("amplifier", 0)
                        .condition(ConditionSpec.of(HealthBelowCondition.ID, "fraction", 0.50))
                        .cooldownTicks(80)
                        .build())
                .build());

        // Colossus — the dedicated Heartsteel-style heavy impact engine. 6 consecutive strikes on a target detonates Colossus Impact, scaling with maximum health.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("colossus")).name("Colossus")
                .rarity("MYTHIC").source("Ancient Sanctum")
                .passiveEffect("+6 Max Health, +4 Armor. Colossus Impact: 6 consecutive strikes detonate a crushing shockwave (12 + 12% max HP) with knockup.")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(EquipmentEffect.builder(AttributeEffectType.ID)
                        .trigger(EquipmentTrigger.PASSIVE)
                        .param("attribute", "minecraft:generic.max_health")
                        .param("value", 6.0)
                        .param("operation", "ADDITION")
                        .param("slug", "colossus_hp")
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(AttributeEffectType.ID)
                        .trigger(EquipmentTrigger.PASSIVE)
                        .param("attribute", "minecraft:generic.armor")
                        .param("value", 4.0)
                        .param("operation", "ADDITION")
                        .param("slug", "colossus_armor")
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(StackingProcEffectType.ID)
                        .trigger(EquipmentTrigger.ATTACK)
                        .param("key", "colossus_resonance")
                        .param("max", 6)
                        .param("window", 120)
                        .param("bind_target", true)
                        .param("radius", 4.5)
                        .param("damage", 12.0)
                        .param("health_scale", 0.12)
                        .param("knockup", 0.35)
                        .param("particle", "totem")
                        .param("sound", "detonate")
                        .cooldownTicks(120)
                        .build())
                .build());

        // Sovereign Resonance Relic — first-kill reward from the Warden Dragon.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("sovereign_resonance_relic")).name("Sovereign Resonance Relic")
                .rarity("MYTHIC").source("Warden Dragon")
                .passiveEffect("+12% Universal Damage, -25% Sonic & Boss damage taken. Below 40% HP emits a knockback surge and grants +8 Absorption.")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.12))
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("factor", 0.75f)
                        .condition(ConditionSpec.of(SonicOrBossDamageCondition.ID))
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(ThresholdWardEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("fraction", 0.40)
                        .param("absorb", 0.0)
                        .param("absorption", 8.0f)
                        .param("duration", 0)
                        .param("resistance", -1)
                        .param("knockback", 1.1)
                        .param("particle", "shadow")
                        .param("sound", "growl")
                        .cooldownTicks(700)
                        .build())
                .build());

        // Arbiter Halo Relic — Light counterpart first-kill reward from Dawn Seraph (Solariel).
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("arbiter_halo_relic")).name("Arbiter Halo Relic")
                .rarity("MYTHIC").source("Dawn Seraph (Solariel)")
                .passiveEffect("+12% Universal Damage, -25% Sonic & Boss damage taken. Below 40% HP grants +8 Absorption and pushes attackers back.")
                .alignmentWeight(AlignmentWeight.light(14))
                .addEquipmentEffect(relicDamage("universal", 0.12))
                .addEquipmentEffect(EquipmentEffect.builder(DamageScaleEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("factor", 0.75f)
                        .condition(ConditionSpec.of(SonicOrBossDamageCondition.ID))
                        .build())
                .addEquipmentEffect(EquipmentEffect.builder(ThresholdWardEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("fraction", 0.40)
                        .param("absorb", 0.0)
                        .param("absorption", 8.0f)
                        .param("duration", 0)
                        .param("resistance", -1)
                        .param("knockback", 1.1)
                        .param("particle", "light")
                        .param("sound", "chime")
                        .cooldownTicks(700)
                        .build())
                .build());

        // ===== v4.5.0 — High & Apex Tier Mana, Regen & Anti-Interrupt Relics (Boss Drops ONLY) =====
        // Zero curses on Relics; strictly <= 4 effects each; Legendary gated & Mythic build-defining.
        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("seraphic_choir_chalice")).name("Seraphic Choir Chalice")
                .rarity("EPIC").source("Boss: Dawn Seraph (Solariel)")
                .passiveEffect("+95 Max Mana, +2.4/s Mana Regen, Anti-Interrupt while channeling, +12% Light Damage.")
                .alignmentWeight(AlignmentWeight.light(10))
                .addEquipmentEffect(flatMana(95.0))
                .addEquipmentEffect(manaRegen(2.4))
                .addEquipmentEffect(channelStability())
                .addEquipmentEffect(relicDamage("light", 0.12))
                .build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("abyssal_blood_chalice")).name("Abyssal Blood Chalice")
                .rarity("EPIC").source("Boss: Warden Dragon")
                .passiveEffect("+105 Max Mana, +2.0/s Mana Regen, Anti-Interrupt while channeling, +12% Dark Damage.")
                .alignmentWeight(AlignmentWeight.dark(10))
                .addEquipmentEffect(flatMana(105.0))
                .addEquipmentEffect(manaRegen(2.0))
                .addEquipmentEffect(channelStability())
                .addEquipmentEffect(relicDamage("darkness", 0.12))
                .build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("gilded_zenith_signet")).name("Gilded Zenith Signet")
                .rarity("LEGENDARY").source("Boss: Dawn Seraph (Solariel)")
                .passiveEffect("+150 Max Mana, Anti-Interrupt, +12% Light Damage. Kill: restore 18 Mana (3s CD).")
                .alignmentWeight(AlignmentWeight.light(12))
                .addEquipmentEffect(flatMana(150.0))
                .addEquipmentEffect(channelStability())
                .addEquipmentEffect(relicDamage("light", 0.12))
                .addEquipmentEffect(manaOn(EquipmentTrigger.KILL, 18.0, 0.0, 60, "light", "chime"))
                .build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("wardens_sundered_idol")).name("Warden's Sundered Idol")
                .rarity("LEGENDARY").source("Boss: Warden Dragon")
                .passiveEffect("+160 Max Mana, Anti-Interrupt, +14% Dark Damage. Kill: restore 20 Mana (3s CD).")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(flatMana(160.0))
                .addEquipmentEffect(channelStability())
                .addEquipmentEffect(relicDamage("darkness", 0.14))
                .addEquipmentEffect(manaOn(EquipmentTrigger.KILL, 20.0, 0.0, 60, "dark", "chime"))
                .build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("covenant_of_two_skies")).name("Covenant of Two Skies")
                .rarity("MYTHIC").source("Boss: Solariel / Warden Dragon")
                .passiveEffect("+200 Max Mana, +4.5/s Mana Regen, Anti-Interrupt. Kill: restore 22 Mana + 6% Max (2s CD).")
                .alignmentWeight(AlignmentWeight.balanced(8, 14))
                .addEquipmentEffect(flatMana(200.0))
                .addEquipmentEffect(manaRegen(4.5))
                .addEquipmentEffect(channelStability())
                .addEquipmentEffect(manaOn(EquipmentTrigger.KILL, 22.0, 0.06, 40, "light", "chime"))
                .build());

        Duality.LOGGER.debug("ArtifactEffectRegistry: registered {} effects, {} artifacts, {} relics",
                byId.size(), ArtifactRegistry.size(), RelicRegistry.size());
    }

    private static EquipmentEffect flatMana(double value) {
        return EquipmentEffect.builder(FlatMaxManaBonusEffectType.ID)
                .trigger(EquipmentTrigger.PASSIVE).param("value", value).build();
    }

    private static EquipmentEffect manaRegen(double perSec) {
        return EquipmentEffect.builder(ManaRegenBonusEffectType.ID)
                .trigger(EquipmentTrigger.PASSIVE).param("value", perSec).build();
    }

    private static EquipmentEffect channelStability() {
        return EquipmentEffect.builder(ChannelStabilityEffectType.ID)
                .trigger(EquipmentTrigger.PASSIVE).param("value", 1.0).build();
    }

    private static EquipmentEffect resPenalty(String element, double value) {
        return EquipmentEffect.builder(ElementResistancePenaltyType.ID)
                .trigger(EquipmentTrigger.ELEMENT_RESISTANCE)
                .param("element", element).param("value", value).build();
    }

    private static EquipmentEffect healPenalty(double value) {
        return EquipmentEffect.builder(HealingPenaltyEffectType.ID)
                .trigger(EquipmentTrigger.HEALING_RECEIVED).param("value", value).build();
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(Duality.MOD_ID, path);
    }

    // ===== RELIC EFFECT FACTORIES =====
    // Small named factories rather than inline builders: the same shape recurs across many relics,
    // and naming it keeps the registrations readable and the values reviewable in one place.

    /**
     * The element-typed damage bonus every relic carries. Values migrated verbatim from the former
     * hardcoded RELIC_EFFECTS table so no relic's strength changed during this refactor.
     *
     * @param element scope token: an alignment ({@code light}/{@code dark}), {@code balanced} for
     *                universal, or a namespaced element id
     */
    private static EquipmentEffect relicDamage(String element, double value) {
        return EquipmentEffect.builder(ElementDamageEffectType.ID)
                .trigger(EquipmentTrigger.SKILL_DAMAGE)
                .param("element", element)
                .param("value", value)
                .build();
    }

    private static EquipmentEffect onHitIgnite(int seconds) {
        return EquipmentEffect.builder(IgniteEffectType.ID)
                .trigger(EquipmentTrigger.ATTACK)
                .param("seconds", seconds)
                .build();
    }

    private static EquipmentEffect onHitMobEffect(String effectId, int duration, int amplifier) {
        return EquipmentEffect.builder(MobEffectApplyType.ID)
                .trigger(EquipmentTrigger.ATTACK)
                .param("effect", effectId)
                .param("duration", duration)
                .param("amplifier", amplifier)
                .build();
    }

    private static EquipmentEffect onHitChanceDamage(float chance, float amount, String source) {
        return EquipmentEffect.builder(BonusDamageEffectType.ID)
                .trigger(EquipmentTrigger.ATTACK)
                .param("amount", amount)
                .param("source", source)
                .condition(ConditionSpec.of(ChanceCondition.ID, "chance", chance))
                .build();
    }

    private static EquipmentEffect onHitHeal(float amount, int cooldownTicks) {
        return EquipmentEffect.builder(HealWearerEffectType.ID)
                .trigger(EquipmentTrigger.ATTACK)
                .param("amount", amount)
                .cooldownTicks(cooldownTicks)
                .build();
    }

    private static EquipmentEffect onHitBonusVs(String mobType, float factor) {
        return EquipmentEffect.builder(DamageScaleEffectType.ID)
                .trigger(EquipmentTrigger.ATTACK)
                .param("factor", factor)
                .condition(ConditionSpec.of(MobTypeCondition.ID, "type", mobType))
                .build();
    }

    /**
     * Mana returned on some event. Three relics answer the casting shortage from different directions —
     * kills, casts, and harm taken — so the shape is named once and the trigger left to the caller.
     *
     * @param flat     mana restored outright, or 0 to use only the fraction
     * @param fraction mana restored as a share of the maximum, or 0 to use only the flat figure
     */
    private static EquipmentEffect manaOn(EquipmentTrigger trigger, double flat, double fraction,
                                          int cooldown, String particle, String sound) {
        return EquipmentEffect.builder(ManaRestoreEffectType.ID)
                .trigger(trigger)
                .param("amount", flat)
                .param("fraction", fraction)
                .param("particle", particle)
                .param("sound", sound)
                .cooldownTicks(cooldown)
                .build();
    }

    /** Healing on some event other than a hit, which {@link #onHitHeal} already covers. */
    private static EquipmentEffect healOn(EquipmentTrigger trigger, float amount, int cooldown) {
        return EquipmentEffect.builder(HealWearerEffectType.ID)
                .trigger(trigger)
                .param("amount", amount)
                .cooldownTicks(cooldown)
                .build();
    }

    /**
     * Puts a real elemental affliction on what the wearer strikes, which is the only way a melee build
     * reaches the reaction matrix without casting. The cooldown is short by design: the point is a
     * reliable application, not a rare one.
     */
    private static EquipmentEffect applyElementOnHit(ResourceLocation element, int duration,
                                                     int intensity, int cooldown,
                                                     String particle, String sound) {
        return EquipmentEffect.builder(ApplyElementEffectType.ID)
                .trigger(EquipmentTrigger.ATTACK)
                .param("element", element)
                .param("duration", duration)
                .param("intensity", intensity)
                .param("particle", particle)
                .param("sound", sound)
                .cooldownTicks(cooldown)
                .build();
    }

    /** A status effect on the wearer rather than the target — the self-buff half of {@code mob_effect}. */
    private static EquipmentEffect selfEffectOn(EquipmentTrigger trigger, String effectId,
                                                int duration, int amplifier, int cooldown) {
        return EquipmentEffect.builder(MobEffectApplyType.ID)
                .trigger(trigger)
                .param("effect", effectId)
                .param("duration", duration)
                .param("amplifier", amplifier)
                .param("self", true)
                .cooldownTicks(cooldown)
                .build();
    }
}

