package com.ember.duality.client;

import com.ember.duality.Duality;
import com.ember.duality.combatfeel.*;
import com.ember.duality.sound.*;
import com.ember.duality.ui.*;
import com.ember.duality.vfx.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Auto-registers all built-in default profiles at client startup.
 *
 * Every well-known preset is registered during FMLClientSetupEvent.
 * Content packs and future relics follow the same pattern —
 * call the appropriate Registry.register().
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DefaultProfiles {

    private DefaultProfiles() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        registerAll();
    }

    /** Register all built-in profiles. Safe to call multiple times (idempotent). */
    public static void registerAll() {
        Duality.LOGGER.info("DefaultProfiles: registering built-in presets");
        registerSoundProfiles();
        registerVFXProfiles();
        registerCombatFeelProfiles();
        registerUIProfiles();
        Duality.LOGGER.info("DefaultProfiles: S={} V={} CF={} UI={} total",
                SoundRegistry.size(), VFXRegistry.size(),
                CombatFeelRegistry.size(), UIRegistry.size());
    }

    // ===== SOUND =====

    private static void registerSoundProfiles() {
        SoundRegistry.register(SoundProfile.music(id("music.exploration"), 0.6f));
        SoundRegistry.register(SoundProfile.builder().id(id("music.combat"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.LOW).volume(0.8f)
                .loop(true).fadeInTicks(40).fadeOutTicks(60).addTag("combat").build());
        SoundRegistry.register(SoundProfile.builder().id(id("music.boss"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.LOW).volume(0.9f)
                .loop(true).fadeInTicks(40).fadeOutTicks(60).addTag("boss").build());
        SoundRegistry.register(SoundProfile.builder().id(id("music.boss_phase_2"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.LOW).volume(0.95f)
                .loop(true).fadeInTicks(20).fadeOutTicks(40).addTag("boss_phase_2").build());
        SoundRegistry.register(SoundProfile.builder().id(id("music.boss_phase_3"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.LOW).volume(1.0f)
                .loop(true).fadeInTicks(20).fadeOutTicks(40).addTag("boss_phase_3").build());
        SoundRegistry.register(SoundProfile.builder().id(id("music.enraged"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.NORMAL).volume(1.0f)
                .loop(true).fadeInTicks(10).fadeOutTicks(30).addTag("enraged").build());
        SoundRegistry.register(SoundProfile.builder().id(id("music.victory"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.NORMAL).volume(0.85f)
                .loop(false).fadeInTicks(20).fadeOutTicks(40).addTag("victory").build());
        SoundRegistry.register(SoundProfile.builder().id(id("music.ambient"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.LOW).volume(0.4f)
                .loop(true).fadeInTicks(60).fadeOutTicks(60).addTag("ambient").build());

        // Voice (CRITICAL, never interrupted)
        String[] voices = {"first","curious","ancient","warm","dark","light","break","death","victory","overload"};
        for (String v : voices) {
            SoundRegistry.register(SoundProfile.voice(id("voice.relic_" + v)));
        }

        SoundRegistry.register(SoundProfile.builder().id(id("ambient.presence"))
                .category(SoundCategory.AMBIENT).priority(SoundPriority.LOW).volume(0.3f)
                .loop(true).radius(48.0).addTag("presence").build());

        SoundRegistry.register(SoundProfile.combat(id("combat.melee_hit"), 0.7f));
        SoundRegistry.register(SoundProfile.combat(id("combat.heavy_hit"), 0.85f));
        SoundRegistry.register(SoundProfile.combat(id("combat.crit_hit"), 0.9f));
        SoundRegistry.register(SoundProfile.combat(id("combat.block"), 0.6f));
        SoundRegistry.register(SoundProfile.combat(id("combat.parry"), 0.8f));

        SoundRegistry.register(SoundProfile.ui(id("ui.loot_drop")));
        SoundRegistry.register(SoundProfile.ui(id("ui.codex_discovery")));
        SoundRegistry.register(SoundProfile.ui(id("ui.toast_success")));
        SoundRegistry.register(SoundProfile.ui(id("ui.toast_failure")));

        SoundRegistry.register(SoundProfile.builder().id(id("world.event_storm"))
                .category(SoundCategory.WORLD).priority(SoundPriority.LOW).volume(0.5f)
                .loop(true).radius(64.0).addTag("event").build());
        SoundRegistry.register(SoundProfile.builder().id(id("world.event_echo"))
                .category(SoundCategory.WORLD).priority(SoundPriority.LOW).volume(0.4f)
                .loop(true).radius(64.0).addTag("event").build());
    }

    // ===== VFX =====

    private static void registerVFXProfiles() {
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.aura.boss_spawn"))
                .category(VFXCategory.AURA).priority(VFXPriority.NORMAL)
                .particlePreset("legendary").radius(32.0).loop(true).followEntity(true)
                .addTag("boss").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.aura.godlike"))
                .category(VFXCategory.AURA).priority(VFXPriority.HIGH)
                .particlePreset("godlike").radius(64.0).loop(true).followEntity(true)
                .addTag("boss").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.aura.presence"))
                .category(VFXCategory.AURA).priority(VFXPriority.NORMAL)
                .particlePreset("enchant").radius(20.0).loop(true).followEntity(false)
                .addTag("presence").build());

        VFXRegistry.register(VFXProfile.builder().id(id("vfx.phase.transition"))
                .category(VFXCategory.PARTICLE).priority(VFXPriority.HIGH)
                .particlePreset("firework").radius(24.0).durationTicks(40)
                .addTag("phase_transition").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.phase.phase_2"))
                .category(VFXCategory.AREA).priority(VFXPriority.HIGH)
                .particlePreset("end_rod").radius(32.0).durationTicks(60)
                .addTag("boss_phase_2").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.phase.phase_3"))
                .category(VFXCategory.AREA).priority(VFXPriority.HIGH)
                .particlePreset("soul_fire").radius(40.0).durationTicks(80)
                .addTag("boss_phase_3").build());

        VFXRegistry.register(VFXProfile.particle(id("vfx.combat.holy_hit"), "holy_spark", 2.0));
        VFXRegistry.register(VFXProfile.particle(id("vfx.combat.dark_hit"), "dark_mote", 2.0));
        VFXRegistry.register(VFXProfile.particle(id("vfx.combat.balance_hit"), "balance_spark", 3.0));
        VFXRegistry.register(VFXProfile.particle(id("vfx.combat.default_hit"), "crit", 1.5));

        VFXRegistry.register(VFXProfile.builder().id(id("vfx.screen.balance_break"))
                .category(VFXCategory.SCREEN).priority(VFXPriority.CRITICAL)
                .screenPreset("balance_break").durationTicks(20).build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.screen.enraged"))
                .category(VFXCategory.SCREEN).priority(VFXPriority.HIGH)
                .screenPreset("enraged_red").durationTicks(60).addTag("enraged").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.screen.godlike"))
                .category(VFXCategory.SCREEN).priority(VFXPriority.HIGH)
                .screenPreset("godlike_presence").durationTicks(100).addTag("boss").build());

        VFXRegistry.register(VFXProfile.camera(id("vfx.camera.boss_slam"), "boss_slam", 12));
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.camera.enraged"))
                .category(VFXCategory.CAMERA).priority(VFXPriority.HIGH)
                .cameraPreset("enraged").durationTicks(40).addTag("enraged").build());
        VFXRegistry.register(VFXProfile.camera(id("vfx.camera.light_shake"), "light_shake", 6));

        VFXRegistry.register(VFXProfile.builder().id(id("vfx.world.blood_moon"))
                .category(VFXCategory.WORLD).priority(VFXPriority.LOW)
                .shaderPreset("blood_moon").radius(128.0).loop(true).durationTicks(200)
                .addTag("event").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.world.divine_storm"))
                .category(VFXCategory.WORLD).priority(VFXPriority.LOW)
                .shaderPreset("divine_light").radius(96.0).loop(true).durationTicks(200)
                .addTag("event").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.world.corruption"))
                .category(VFXCategory.WORLD).priority(VFXPriority.LOW)
                .shaderPreset("corruption_spread").radius(80.0).loop(true).durationTicks(200)
                .addTag("event").build());

        VFXRegistry.register(VFXProfile.builder().id(id("vfx.loot.beam"))
                .category(VFXCategory.PARTICLE).priority(VFXPriority.NORMAL)
                .particlePreset("firework").radius(1.5).durationTicks(10)
                .addTag("loot").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.codex.glow"))
                .category(VFXCategory.PARTICLE).priority(VFXPriority.LOW)
                .particlePreset("enchant").radius(1.0).durationTicks(8)
                .addTag("codex_discovery").build());

        // Encounter area
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.area.encounter"))
                .category(VFXCategory.AREA).priority(VFXPriority.NORMAL)
                .particlePreset("arena").radius(24.0).loop(true).durationTicks(100)
                .addTag("encounter").build());
    }

    // ===== COMBAT FEEL =====

    private static void registerCombatFeelProfiles() {
        CombatFeelRegistry.register(CombatFeelProfile.hitStop(id("feel.hitstop.light"), 0.3f, 2));
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.hitstop.default"))
                .category(CombatFeelCategory.HIT_STOP).priority(CombatFeelPriority.NORMAL)
                .durationTicks(3).strength(0.5f).addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.hitStop(id("feel.hitstop.heavy"), 0.7f, 5));
        CombatFeelRegistry.register(CombatFeelProfile.hitStop(id("feel.hitstop.crit"), 1.0f, 8));

        CombatFeelRegistry.register(CombatFeelProfile.camera(id("feel.camera.light"), 0.2f, 4));
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.camera.default"))
                .category(CombatFeelCategory.CAMERA_IMPULSE).priority(CombatFeelPriority.NORMAL)
                .durationTicks(6).strength(0.4f).addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.camera(id("feel.camera.heavy"), 0.7f, 8));

        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.spark.holy"))
                .category(CombatFeelCategory.HIT_SPARK).priority(CombatFeelPriority.NORMAL)
                .durationTicks(4).strength(0.5f).radius(1.5).preset("holy").addTag("holy").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.spark.dark"))
                .category(CombatFeelCategory.HIT_SPARK).priority(CombatFeelPriority.NORMAL)
                .durationTicks(4).strength(0.5f).radius(1.5).preset("dark").addTag("dark").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.spark.default"))
                .category(CombatFeelCategory.HIT_SPARK).priority(CombatFeelPriority.NORMAL)
                .durationTicks(4).strength(0.6f).radius(2.0).preset("metal").addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.spark.boss"))
                .category(CombatFeelCategory.HIT_SPARK).priority(CombatFeelPriority.HIGH)
                .durationTicks(6).strength(0.8f).radius(3.0).preset("boss").addTag("boss").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.spark.godlike"))
                .category(CombatFeelCategory.HIT_SPARK).priority(CombatFeelPriority.CRITICAL)
                .durationTicks(8).strength(1.0f).radius(4.0).preset("godlike").addTag("godlike").build());

        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.trail.default"))
                .category(CombatFeelCategory.WEAPON_TRAIL).priority(CombatFeelPriority.LOW)
                .durationTicks(6).strength(0.5f).followEntity(true).preset("single_slash")
                .addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.trail.greatsword"))
                .category(CombatFeelCategory.WEAPON_TRAIL).priority(CombatFeelPriority.LOW)
                .durationTicks(8).strength(0.8f).followEntity(true).preset("greatsword").build());

        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.impact.default"))
                .category(CombatFeelCategory.GROUND_IMPACT).priority(CombatFeelPriority.HIGH)
                .durationTicks(10).strength(0.6f).radius(3.0).addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.impact.enraged"))
                .category(CombatFeelCategory.GROUND_IMPACT).priority(CombatFeelPriority.CRITICAL)
                .durationTicks(12).strength(0.9f).radius(6.0).addTag("enraged").build());

        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.dodge.default"))
                .category(CombatFeelCategory.PERFECT_DODGE).priority(CombatFeelPriority.HIGH)
                .durationTicks(12).strength(0.8f).addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.parry.default"))
                .category(CombatFeelCategory.PERFECT_PARRY).priority(CombatFeelPriority.HIGH)
                .durationTicks(10).strength(0.7f).addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.kill.default"))
                .category(CombatFeelCategory.KILL_IMPACT).priority(CombatFeelPriority.CRITICAL)
                .durationTicks(20).strength(1.0f).addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.execution.default"))
                .category(CombatFeelCategory.EXECUTION).priority(CombatFeelPriority.EXECUTION)
                .durationTicks(40).strength(1.0f).interruptible(false).addTag("default").build());
    }

    // ===== UI =====

    private static void registerUIProfiles() {
        UIRegistry.register(UIProfile.builder().id(id("ui.boss.health_bar"))
                .category(UICategory.BOSS).priority(UIPriority.NORMAL)
                .anchor("top_center").persistent(true).layer(5).addTag("health_bar").build());
        UIRegistry.register(UIProfile.builder().id(id("ui.boss.phase_banner"))
                .category(UICategory.BOSS).priority(UIPriority.HIGH)
                .anchor("center").durationTicks(60).layer(15).addTag("phase_banner").build());

        UIRegistry.register(UIProfile.builder().id(id("ui.toast.loot"))
                .category(UICategory.TOAST).priority(UIPriority.LOW)
                .durationTicks(60).anchor("top_right").layer(10).addTag("loot").build());
        UIRegistry.register(UIProfile.builder().id(id("ui.toast.codex"))
                .category(UICategory.TOAST).priority(UIPriority.LOW)
                .durationTicks(80).anchor("top_right").layer(10).addTag("codex_discovery").build());
        UIRegistry.register(UIProfile.builder().id(id("ui.toast.world_event"))
                .category(UICategory.TOAST).priority(UIPriority.NORMAL)
                .durationTicks(100).anchor("top_center").layer(10).addTag("world_event").build());
        UIRegistry.register(UIProfile.toast(id("ui.toast.success"), 60));
        UIRegistry.register(UIProfile.toast(id("ui.toast.failure"), 60));

        UIRegistry.register(UIProfile.builder().id(id("ui.overlay.balance_break"))
                .category(UICategory.OVERLAY).priority(UIPriority.CRITICAL)
                .durationTicks(20).fullscreen(true).layer(30).addTag("enraged").build());
        UIRegistry.register(UIProfile.overlay(id("ui.overlay.death"), 40));

        UIRegistry.register(UIProfile.builder().id(id("ui.hud.encounter"))
                .category(UICategory.HUD).priority(UIPriority.LOW)
                .anchor("top_center").persistent(true).layer(0).addTag("encounter").build());
        UIRegistry.register(UIProfile.builder().id(id("ui.hud.presence"))
                .category(UICategory.HUD).priority(UIPriority.LOW)
                .anchor("top_right").persistent(true).layer(0).addTag("presence").build());
        UIRegistry.register(UIProfile.builder().id(id("ui.hud.subtitle"))
                .category(UICategory.HUD).priority(UIPriority.LOW)
                .anchor("bottom_center").persistent(true).layer(0).addTag("subtitle").build());
        UIRegistry.register(UIProfile.builder().id(id("ui.hud.combat_decision"))
                .category(UICategory.COMBAT).priority(UIPriority.NORMAL)
                .anchor("center_right").durationTicks(40).layer(10).addTag("decision").build());
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(Duality.MOD_ID, path);
    }
}
