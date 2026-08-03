package com.ember.duality.artifact.effect;

import com.ember.duality.Duality;
import com.ember.duality.artifact.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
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
                .addEffect("darkness_damage").addEffect("movement_speed").origin(ArtifactOrigin.CRAFTED)
                .curse("-10% Light Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("holy_emblem")).displayName("Holy Emblem")
                .rarity("RARE").elementAffinity("light").description("An emblem blessed with sacred light.")
                .addEffect("light_damage").addEffect("defense_bonus").origin(ArtifactOrigin.CRAFTED)
                .curse("-10% Dark Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("warden_heart")).displayName("Warden Heart")
                .rarity("EPIC").elementAffinity("darkness").description("The still-beating heart of an ancient guardian.")
                .addEffect("darkness_damage_epic").addEffect("max_health").origin(ArtifactOrigin.BOSS).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("elemental_core")).displayName("Elemental Core")
                .rarity("RARE").elementAffinity("neutral").description("A core humming with balanced energy.")
                .addEffect("balanced_damage").addEffect("defense_bonus").addEffect("knockback_resist")
                .origin(ArtifactOrigin.CRAFTED).curse("-5% Light Res, -5% Dark Res").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("ancient_memory")).displayName("Ancient Memory")
                .rarity("UNCOMMON").elementAffinity("neutral").description("Fragment of knowledge from a bygone era.")
                .addEffect("experience_bonus").origin(ArtifactOrigin.DUNGEON).build());

        // Golden Gospel — buffed: +10% Light + 10% Defense + Movement
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("golden_gospel")).displayName("The Golden Gospel")
                .rarity("RARE").elementAffinity("light").description("A holy book radiating divine light.")
                .addEffect("light_damage").addEffect("defense_bonus").addEffect("movement_speed")
                .origin(ArtifactOrigin.CRAFTED).curse("-15% Dark Resistance").build());

        // The Isolation — buffed: +12% Dark + Knockback Resist
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("the_isolation")).displayName("The Isolation")
                .rarity("RARE").elementAffinity("darkness").description("A forbidden grimoire bound in shadow.")
                .addEffect("darkness_damage_epic").addEffect("knockback_resist")
                .origin(ArtifactOrigin.CRAFTED).curse("-15% Light Resistance").build());

        // Duality Codex — buffed: +10% Light + 10% Dark + Defense
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("duality_codex")).displayName("Duality Codex")
                .rarity("EPIC").elementAffinity("balanced").description("Light and darkness bound as one.")
                .addEffect("light_damage").addEffect("darkness_damage").addEffect("defense_bonus")
                .origin(ArtifactOrigin.CRAFTED).build());

        // Eclipse Fragment — buffed: +10% Light + 10% Dark
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("eclipse_fragment")).displayName("Eclipse Fragment")
                .rarity("EPIC").elementAffinity("balanced").description("Half sun, half moon — eternal twilight.")
                .addEffect("light_damage").addEffect("darkness_damage").build());

        // Abyssal Memory — buffed: +10% Dark + Speed
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("abyssal_memory")).displayName("Abyssal Memory")
                .rarity("RARE").elementAffinity("darkness").description("Ancient crystal humming with void energy.")
                .addEffect("darkness_damage").addEffect("knockback_resist").build());

        // Dungeon artifacts — EPIC tier with strong effects
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("abyssal_crown")).displayName("Abyssal Crown")
                .rarity("EPIC").elementAffinity("darkness").description("A crown worn by forgotten kings of the deep.")
                .addEffect("darkness_damage_epic").addEffect("max_health").addEffect("armor_toughness")
                .origin(ArtifactOrigin.DUNGEON).curse("-10% Healing received").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("saint_halo")).displayName("Saint's Broken Halo")
                .rarity("EPIC").elementAffinity("light").description("A shattered halo that still holds divine power.")
                .addEffect("light_damage_epic").addEffect("defense_bonus_strong").addEffect("movement_speed")
                .origin(ArtifactOrigin.DUNGEON).curse("Taking damage reduces Light power").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("warrior_oath")).displayName("Warrior's Last Oath")
                .rarity("EPIC").elementAffinity("neutral").description("The final vow of a warrior who refused to fall.")
                .addEffect("defense_bonus_strong").addEffect("max_health").addEffect("knockback_resist")
                .origin(ArtifactOrigin.DUNGEON).curse("Cannot retreat below 30% HP").build());

        // ===== Content Sprint: 15 New Artifacts =====

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("sunfire_emblem")).displayName("Sunfire Emblem")
                .rarity("RARE").elementAffinity("light").description("An emblem forged in solar flame.")
                .addEffect("light_damage").addEffect("defense_bonus")
                .origin(ArtifactOrigin.CRAFTED).curse("-10% Dark Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("void_heart")).displayName("Void Heart")
                .rarity("EPIC").elementAffinity("darkness").description("A heart consumed by the abyss.")
                .addEffect("darkness_damage_epic").addEffect("max_health")
                .origin(ArtifactOrigin.BOSS).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("celestial_charm")).displayName("Celestial Charm")
                .rarity("RARE").elementAffinity("light").description("A charm blessed by the stars.")
                .addEffect("light_damage").addEffect("movement_speed")
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("abyssal_talisman")).displayName("Abyssal Talisman")
                .rarity("RARE").elementAffinity("darkness").description("A talisman pulsing with deep-sea dread.")
                .addEffect("darkness_damage").addEffect("knockback_resist")
                .origin(ArtifactOrigin.DUNGEON).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("chrono_pendant")).displayName("Chrono Pendant")
                .rarity("RARE").elementAffinity("neutral").description("A pendant that bends the flow of time.")
                .addEffect("movement_speed").addEffect("experience_bonus")
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("aether_ring")).displayName("Aether Ring")
                .rarity("RARE").elementAffinity("light").description("A ring woven from condensed aether.")
                .addEffect("light_damage").addEffect("armor_toughness")
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("shadow_band")).displayName("Shadow Band")
                .rarity("RARE").elementAffinity("darkness").description("A band that drinks the surrounding light.")
                .addEffect("darkness_damage").addEffect("movement_speed")
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("soul_gem")).displayName("Soul Gem")
                .rarity("RARE").elementAffinity("neutral").description("A crystallized soul fragment humming with life.")
                .addEffect("max_health").addEffect("experience_bonus")
                .origin(ArtifactOrigin.DUNGEON).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("holy_crest")).displayName("Holy Crest")
                .rarity("EPIC").elementAffinity("light").description("A crest carried by an order of holy knights.")
                .addEffect("light_damage_epic").addEffect("defense_bonus_strong")
                .origin(ArtifactOrigin.DUNGEON).curse("-10% Dark Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("dark_amulet")).displayName("Dark Amulet")
                .rarity("EPIC").elementAffinity("darkness").description("An amulet steeped in malevolent intent.")
                .addEffect("darkness_damage_epic").addEffect("knockback_resist")
                .origin(ArtifactOrigin.DUNGEON).curse("-10% Light Resistance").build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("equinox_crown")).displayName("Equinox Crown")
                .rarity("EPIC").elementAffinity("balanced").description("A crown forged at the moment between day and night.")
                .addEffect("balanced_damage").addEffect("max_health").addEffect("armor_toughness")
                .origin(ArtifactOrigin.BOSS).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("titan_core")).displayName("Titan Core")
                .rarity("EPIC").elementAffinity("neutral").description("The power source of an ancient colossus.")
                .addEffect("defense_bonus_strong").addEffect("max_health").addEffect("knockback_resist")
                .origin(ArtifactOrigin.BOSS).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("phantom_mirror")).displayName("Phantom Mirror")
                .rarity("RARE").elementAffinity("darkness").description("A mirror reflecting what was and what will be.")
                .addEffect("darkness_damage").addEffect("movement_speed")
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("lightning_orb")).displayName("Lightning Orb")
                .rarity("RARE").elementAffinity("neutral").description("A sphere crackling with captured storm energy.")
                .addEffect("balanced_damage").addEffect("movement_speed")
                .origin(ArtifactOrigin.CRAFTED).build());

        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("frost_crystal")).displayName("Frost Crystal")
                .rarity("RARE").elementAffinity("neutral").description("An ever-frozen crystal radiating cold authority.")
                .addEffect("defense_bonus").addEffect("knockback_resist")
                .origin(ArtifactOrigin.CRAFTED).build());

        // Vial of Twilight — minimal artifact, kept as registered placeholder
        ArtifactRegistry.register(ArtifactProfile.builder()
                .artifactId(id("vial_of_twilight")).displayName("Vial of Twilight")
                .rarity("UNCOMMON").elementAffinity("balanced").description("A vial containing the last light of dusk.")
                .addEffect("balanced_damage")
                .origin(ArtifactOrigin.CRAFTED).build());

        // ===== Content Sprint: 15 New Relics =====

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_sol")).name("Relic of Sol")
                .rarity("LEGENDARY").source("Solar Temple").passiveEffect("+15% Light Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_luna")).name("Relic of Luna")
                .rarity("LEGENDARY").source("Lunar Sanctum").passiveEffect("+15% Dark Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_aether")).name("Relic of Aether")
                .rarity("LEGENDARY").source("Sky Citadel").passiveEffect("+15% Light Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_abyss")).name("Relic of Abyss")
                .rarity("LEGENDARY").source("Abyssal Trench").passiveEffect("+15% Dark Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_time")).name("Relic of Time")
                .rarity("EPIC").source("Chrono Vault").passiveEffect("+12% Balanced Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_war")).name("Relic of War")
                .rarity("EPIC").source("Battlefield Ruins").passiveEffect("+12% Universal Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_peace")).name("Relic of Peace")
                .rarity("EPIC").source("Sanctuary").passiveEffect("+12% Light Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_storms")).name("Relic of Storms")
                .rarity("EPIC").source("Storm Peak").passiveEffect("+12% Universal Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_frost")).name("Relic of Frost")
                .rarity("EPIC").source("Frozen Depths").passiveEffect("+12% Universal Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_flames")).name("Relic of Flames")
                .rarity("EPIC").source("Infernal Core").passiveEffect("+12% Universal Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_blood")).name("Relic of Blood")
                .rarity("EPIC").source("Crimson Altar").passiveEffect("+12% Dark Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_lightning")).name("Relic of Lightning")
                .rarity("EPIC").source("Thunder Spire").passiveEffect("+12% Universal Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_shadows")).name("Relic of Shadows")
                .rarity("EPIC").source("Shadow Realm").passiveEffect("+12% Dark Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_harmony")).name("Relic of Harmony")
                .rarity("MYTHIC").source("Unknown").passiveEffect("+15% Balanced Damage").build());

        RelicRegistry.register(RelicProfile.builder()
                .relicId(id("relic_of_void")).name("Relic of Void")
                .rarity("MYTHIC").source("The Void").passiveEffect("+15% Universal Damage").build());

        Duality.LOGGER.debug("ArtifactEffectRegistry: registered {} effects, {} artifacts, {} relics",
                byId.size(), ArtifactRegistry.size(), RelicRegistry.size());
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(Duality.MOD_ID, path);
    }
}

