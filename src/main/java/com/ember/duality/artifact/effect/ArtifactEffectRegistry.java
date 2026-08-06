package com.ember.duality.artifact.effect;

import com.ember.duality.Duality;
import com.ember.duality.alignment.AlignmentWeight;
import com.ember.duality.artifact.*;
import com.ember.duality.equipment.effect.ConditionSpec;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import com.ember.duality.equipment.effect.builtin.BonusDamageEffectType;
import com.ember.duality.equipment.effect.builtin.ChanceCondition;
import com.ember.duality.equipment.effect.builtin.DamageScaleEffectType;
import com.ember.duality.equipment.effect.builtin.ElementDamageEffectType;
import com.ember.duality.equipment.effect.builtin.HealWearerEffectType;
import com.ember.duality.equipment.effect.builtin.HealthBelowCondition;
import com.ember.duality.equipment.effect.builtin.IgniteEffectType;
import com.ember.duality.equipment.effect.builtin.MarkStateEffectType;
import com.ember.duality.equipment.effect.builtin.MobEffectApplyType;
import com.ember.duality.equipment.effect.builtin.MobTypeCondition;
import com.ember.duality.equipment.effect.builtin.StateActiveCondition;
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
        register("defense_bonus", new ArtifactEffect(ArtifactEffectType.DEFENSE_BONUS, 0.10, "neutral"));
        register("defense_bonus_strong", new ArtifactEffect(ArtifactEffectType.DEFENSE_BONUS, 0.15, "neutral"));
        register("experience_bonus", new ArtifactEffect(ArtifactEffectType.EXPERIENCE_BONUS, 0.15, "neutral"));
        register("movement_speed", new ArtifactEffect(ArtifactEffectType.MOVEMENT_SPEED, 0.08, "neutral"));
        register("max_health", new ArtifactEffect(ArtifactEffectType.MAX_HEALTH, 4.0, "neutral"));
        register("knockback_resist", new ArtifactEffect(ArtifactEffectType.KNOCKBACK_RESIST, 0.35, "neutral"));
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
                .curse("-10% Light Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("holy_emblem")).displayName("Holy Emblem")
                .rarity("RARE").elementAffinity("light").description("An emblem blessed with sacred light.")
                .alignmentWeight(AlignmentWeight.light(8))
                .addEffect("light_damage").addEffect("defense_bonus").origin(ArtifactOrigin.CRAFTED)
                .curse("-10% Dark Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("warden_heart")).displayName("Warden Heart")
                .rarity("EPIC").elementAffinity("darkness").description("The still-beating heart of an ancient guardian.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage_epic").addEffect("max_health")
                .origin(ArtifactOrigin.BOSS).source("Boss: Warden").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("elemental_core")).displayName("Elemental Core")
                .rarity("RARE").elementAffinity("neutral").description("A core humming with balanced energy.")
                .alignmentWeight(AlignmentWeight.of(0, 0, 8))
                .addEffect("balanced_damage").addEffect("defense_bonus").addEffect("knockback_resist")
                .origin(ArtifactOrigin.CRAFTED).curse("-5% Light Res, -5% Dark Res").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("ancient_memory")).displayName("Ancient Memory")
                .rarity("UNCOMMON").elementAffinity("neutral").description("Fragment of knowledge from a bygone era.")
                .alignmentWeight(AlignmentWeight.of(0, 0, 5))
                .addEffect("experience_bonus").origin(ArtifactOrigin.DUNGEON).build());

        // Golden Gospel — buffed: +10% Light + 10% Defense + Movement
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("golden_gospel")).displayName("The Golden Gospel")
                .rarity("RARE").elementAffinity("light").description("A holy book radiating divine light.")
                .alignmentWeight(AlignmentWeight.light(8))
                .addEffect("light_damage").addEffect("defense_bonus").addEffect("movement_speed")
                .origin(ArtifactOrigin.CRAFTED).curse("-15% Dark Resistance").build());

        // The Isolation — buffed: +12% Dark + Knockback Resist
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("the_isolation")).displayName("The Isolation")
                .rarity("RARE").elementAffinity("darkness").description("A forbidden grimoire bound in shadow.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage_epic").addEffect("knockback_resist")
                .origin(ArtifactOrigin.CRAFTED).curse("-15% Light Resistance").build());

        // Duality Codex — buffed: +10% Light + 10% Dark + Defense
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("duality_codex")).displayName("Duality Codex")
                .rarity("EPIC").elementAffinity("balanced").description("Light and darkness bound as one.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("light_damage").addEffect("darkness_damage").addEffect("defense_bonus")
                .origin(ArtifactOrigin.CRAFTED).build());

        // Eclipse Fragment — buffed: +10% Light + 10% Dark
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("eclipse_fragment")).displayName("Eclipse Fragment")
                .rarity("EPIC").elementAffinity("balanced").description("Half sun, half moon — eternal twilight.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("light_damage").addEffect("darkness_damage")
                .origin(ArtifactOrigin.DUNGEON).source("End City").build());

        // Abyssal Memory — buffed: +10% Dark + Speed
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("abyssal_memory")).displayName("Abyssal Memory")
                .rarity("RARE").elementAffinity("darkness").description("Ancient crystal humming with void energy.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage").addEffect("knockback_resist")
                .origin(ArtifactOrigin.DUNGEON).source("Bastion").build());

        // Dungeon artifacts — EPIC tier with strong effects
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("abyssal_crown")).displayName("Abyssal Crown")
                .rarity("EPIC").elementAffinity("darkness").description("A crown worn by forgotten kings of the deep.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage_epic").addEffect("max_health").addEffect("armor_toughness")
                .origin(ArtifactOrigin.DUNGEON).source("Dungeon Boss").curse("-10% Healing received").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("saint_halo")).displayName("Saint's Broken Halo")
                .rarity("EPIC").elementAffinity("light").description("A shattered halo that still holds divine power.")
                .alignmentWeight(AlignmentWeight.light(8))
                .addEffect("light_damage_epic").addEffect("defense_bonus_strong").addEffect("movement_speed")
                .addEquipmentEffect(EquipmentEffect.builder(MarkStateEffectType.ID)
                        .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                        .param("key", "light_suppressed")
                        .param("duration", 100)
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
                .rarity("EPIC").elementAffinity("neutral").description("The final vow of a warrior who refused to fall.")
                .alignmentWeight(AlignmentWeight.of(4, 0, 8))
                .addEffect("defense_bonus_strong").addEffect("max_health").addEffect("knockback_resist")
                .addEquipmentEffect(EquipmentEffect.builder(MobEffectApplyType.ID)
                        .trigger(EquipmentTrigger.TICK)
                        .param("effect", "slowness")
                        .param("amplifier", 4)
                        .param("duration", 60)
                        .param("self", true)
                        .condition(ConditionSpec.of(HealthBelowCondition.ID, "fraction", 0.30))
                        .silent()
                        .build())
                .origin(ArtifactOrigin.DUNGEON).source("Dungeon Boss").curse("Cannot retreat below 30% HP").build());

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
                .addEquipmentEffect(onHitHeal(1.5f))
                .origin(ArtifactOrigin.BOSS).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("celestial_charm")).displayName("Celestial Charm")
                .rarity("RARE").elementAffinity("light").description("A charm blessed by the stars.")
                .alignmentWeight(AlignmentWeight.light(8))
                .addEffect("light_damage").addEffect("movement_speed")
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("abyssal_talisman")).displayName("Abyssal Talisman")
                .rarity("RARE").elementAffinity("darkness").description("A talisman pulsing with deep-sea dread.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage").addEffect("knockback_resist")
                .origin(ArtifactOrigin.DUNGEON).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("chrono_pendant")).displayName("Chrono Pendant")
                .rarity("RARE").elementAffinity("neutral").description("A pendant that bends the flow of time.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("movement_speed").addEffect("experience_bonus")
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("aether_ring")).displayName("Aether Ring")
                .rarity("RARE").elementAffinity("light").description("A ring woven from condensed aether.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("light_damage").addEffect("armor_toughness")
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("shadow_band")).displayName("Shadow Band")
                .rarity("RARE").elementAffinity("darkness").description("A band that drinks the surrounding light.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage").addEffect("movement_speed")
                .origin(ArtifactOrigin.CRAFTED).build());

        // Soul Gem and Vial of Twilight below carry no alignment weight. They were absent from the
        // retired ITEM_SCORES table, so contributing nothing is their current behaviour, stated
        // explicitly rather than left to a missing map key.
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("soul_gem")).displayName("Soul Gem")
                .rarity("RARE").elementAffinity("neutral").description("A crystallized soul fragment humming with life.")
                .alignmentWeight(AlignmentWeight.NONE)
                .addEffect("max_health").addEffect("experience_bonus")
                .origin(ArtifactOrigin.DUNGEON).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("holy_crest")).displayName("Holy Crest")
                .rarity("EPIC").elementAffinity("light").description("A crest carried by an order of holy knights.")
                .alignmentWeight(AlignmentWeight.light(8))
                .addEffect("light_damage_epic").addEffect("defense_bonus_strong")
                .origin(ArtifactOrigin.DUNGEON).curse("-10% Dark Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("dark_amulet")).displayName("Dark Amulet")
                .rarity("EPIC").elementAffinity("darkness").description("An amulet steeped in malevolent intent.")
                .alignmentWeight(AlignmentWeight.dark(8))
                .addEffect("darkness_damage_epic").addEffect("knockback_resist")
                .origin(ArtifactOrigin.DUNGEON).curse("-10% Light Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("equinox_crown")).displayName("Equinox Crown")
                .rarity("EPIC").elementAffinity("balanced").description("A crown forged at the moment between day and night.")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEffect("balanced_damage").addEffect("max_health").addEffect("armor_toughness")
                .origin(ArtifactOrigin.BOSS).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("titan_core")).displayName("Titan Core")
                .rarity("EPIC").elementAffinity("neutral").description("The power source of an ancient colossus.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("defense_bonus_strong").addEffect("max_health").addEffect("knockback_resist")
                .origin(ArtifactOrigin.BOSS).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("phantom_mirror")).displayName("Phantom Mirror")
                .rarity("RARE").elementAffinity("darkness").description("A mirror reflecting what was and what will be.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("darkness_damage").addEffect("movement_speed")
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("lightning_orb")).displayName("Lightning Orb")
                .rarity("RARE").elementAffinity("neutral").description("A sphere crackling with captured storm energy.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("balanced_damage").addEffect("movement_speed")
                .addEquipmentEffect(onHitChanceDamage(0.20f, 4.0f, "lightning"))
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("frost_crystal")).displayName("Frost Crystal")
                .rarity("RARE").elementAffinity("neutral").description("An ever-frozen crystal radiating cold authority.")
                .alignmentWeight(AlignmentWeight.balanced(4, 8))
                .addEffect("defense_bonus").addEffect("knockback_resist")
                .addEquipmentEffect(onHitMobEffect("minecraft:slowness", 60, 1))
                .origin(ArtifactOrigin.CRAFTED).build());

        // Vial of Twilight — minimal artifact, kept as registered placeholder
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("vial_of_twilight")).displayName("Vial of Twilight")
                .rarity("UNCOMMON").elementAffinity("balanced").description("A vial containing the last light of dusk.")
                .alignmentWeight(AlignmentWeight.NONE)
                .addEffect("balanced_damage")
                .origin(ArtifactOrigin.CRAFTED).build());

        // ===== Legacy relics =====
        // These previously had behaviour but no profile: their bonuses lived only in the
        // hardcoded RELIC_EFFECTS table. Profiles added so the data is authoritative.

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("darkness_core")).name("Darkness Core")
                .rarity("LEGENDARY").source("Depths").passiveEffect("+15% Darkness Damage")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(relicDamage("darkness", 0.15)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("nether_soul")).name("Nether Soul")
                .rarity("EPIC").source("Nether").passiveEffect("+12% Darkness Damage")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(relicDamage("darkness", 0.12)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("dragon_essence")).name("Dragon Essence")
                .rarity("MYTHIC").source("Ender Dragon").passiveEffect("+18% Universal Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.18)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("void_crystal")).name("Void Crystal")
                .rarity("EPIC").source("The End").passiveEffect("+10% Universal Damage")
                .alignmentWeight(AlignmentWeight.of(0, 6, 6))
                .addEquipmentEffect(relicDamage("universal", 0.10)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("duality_fragment")).name("Duality Fragment")
                .rarity("LEGENDARY").source("Balance Trial").passiveEffect("+12% Balanced Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 8))
                .addEquipmentEffect(relicDamage("balanced", 0.12)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("celestial_core")).name("Celestial Core")
                .rarity("LEGENDARY").source("Celestial Realm").passiveEffect("+15% Light Damage")
                .alignmentWeight(AlignmentWeight.light(12))
                .addEquipmentEffect(relicDamage("light", 0.15)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("origin_fragment")).name("Origin Fragment")
                .rarity("MYTHIC").source("Origin").passiveEffect("+15% Universal Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.15)).build());

        // ===== Content Sprint: 15 New Relics =====

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_sol")).name("Relic of Sol")
                .rarity("LEGENDARY").source("Solar Temple").passiveEffect("+15% Light Damage")
                .alignmentWeight(AlignmentWeight.light(12))
                .addEquipmentEffect(relicDamage("light", 0.15))
                .addEquipmentEffect(onHitBonusVs("undead", 1.25f)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_luna")).name("Relic of Luna")
                .rarity("LEGENDARY").source("Lunar Sanctum").passiveEffect("+15% Dark Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 8))
                .addEquipmentEffect(relicDamage("dark", 0.15)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_aether")).name("Relic of Aether")
                .rarity("LEGENDARY").source("Sky Citadel").passiveEffect("+15% Light Damage")
                .alignmentWeight(AlignmentWeight.light(12))
                .addEquipmentEffect(relicDamage("light", 0.15)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_abyss")).name("Relic of Abyss")
                .rarity("LEGENDARY").source("Abyssal Trench").passiveEffect("+15% Dark Damage")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(relicDamage("dark", 0.15)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_time")).name("Relic of Time")
                .rarity("EPIC").source("Chrono Vault").passiveEffect("+12% Balanced Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("balanced", 0.12)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_war")).name("Relic of War")
                .rarity("EPIC").source("Battlefield Ruins").passiveEffect("+12% Universal Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.12)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_peace")).name("Relic of Peace")
                .rarity("EPIC").source("Sanctuary").passiveEffect("+12% Light Damage")
                .alignmentWeight(AlignmentWeight.light(12))
                .addEquipmentEffect(relicDamage("light", 0.12)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_storms")).name("Relic of Storms")
                .rarity("EPIC").source("Storm Peak").passiveEffect("+12% Universal Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.12)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_frost")).name("Relic of Frost")
                .rarity("EPIC").source("Frozen Depths").passiveEffect("+12% Universal Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.12))
                .addEquipmentEffect(onHitMobEffect("minecraft:slowness", 60, 1)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_flames")).name("Relic of Flames")
                .rarity("EPIC").source("Infernal Core").passiveEffect("+12% Universal Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.12))
                .addEquipmentEffect(onHitIgnite(4)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_blood")).name("Relic of Blood")
                .rarity("EPIC").source("Crimson Altar").passiveEffect("+12% Dark Damage")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(relicDamage("dark", 0.12))
                .addEquipmentEffect(onHitHeal(1.5f)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_lightning")).name("Relic of Lightning")
                .rarity("EPIC").source("Thunder Spire").passiveEffect("+12% Universal Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("universal", 0.12))
                .addEquipmentEffect(onHitChanceDamage(0.20f, 4.0f, "lightning")).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_shadows")).name("Relic of Shadows")
                .rarity("EPIC").source("Shadow Realm").passiveEffect("+12% Dark Damage")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(relicDamage("dark", 0.12)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_harmony")).name("Relic of Harmony")
                .rarity("MYTHIC").source("Unknown").passiveEffect("+15% Balanced Damage")
                .alignmentWeight(AlignmentWeight.balanced(6, 12))
                .addEquipmentEffect(relicDamage("balanced", 0.15)).build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_void")).name("Relic of Void")
                .rarity("MYTHIC").source("The Void").passiveEffect("+15% Universal Damage")
                .alignmentWeight(AlignmentWeight.dark(12))
                .addEquipmentEffect(relicDamage("universal", 0.15)).build());

        Duality.LOGGER.debug("ArtifactEffectRegistry: registered {} effects, {} artifacts, {} relics",
                byId.size(), ArtifactRegistry.size(), RelicRegistry.size());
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

    private static EquipmentEffect onHitHeal(float amount) {
        return EquipmentEffect.builder(HealWearerEffectType.ID)
                .trigger(EquipmentTrigger.ATTACK)
                .param("amount", amount)
                .build();
    }

    private static EquipmentEffect onHitBonusVs(String mobType, float factor) {
        return EquipmentEffect.builder(DamageScaleEffectType.ID)
                .trigger(EquipmentTrigger.ATTACK)
                .param("factor", factor)
                .condition(ConditionSpec.of(MobTypeCondition.ID, "type", mobType))
                .build();
    }
}

