package com.ember.duality.registry;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;

public final class DualityConfig {

    public static final ForgeConfigSpec COMMON_SPEC;
    public static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder();

    public static ForgeConfigSpec.IntValue corruptionDecayRate;
    public static ForgeConfigSpec.IntValue corruptionGainRate;
    public static ForgeConfigSpec.DoubleValue corruptionDmgPerPoint;
    public static ForgeConfigSpec.DoubleValue holySmiteBonusDmg;

    // Balance gauge
    public static ForgeConfigSpec.DoubleValue balanceDecayPerSecond;
    public static ForgeConfigSpec.IntValue balanceAttackDelta;
    public static ForgeConfigSpec.IntValue balanceKillDelta;
    public static ForgeConfigSpec.IntValue balanceSwitchDelta;
    public static ForgeConfigSpec.IntValue balanceHurtDelta;
    public static ForgeConfigSpec.IntValue balanceBreakRequiredTicks;
    public static ForgeConfigSpec.IntValue balanceBreakWindowTicks;
    public static ForgeConfigSpec.IntValue equinoxCooldownTicks;
    public static ForgeConfigSpec.DoubleValue equinoxBaseDamage;
    public static ForgeConfigSpec.DoubleValue equinoxDamagePer10Balance;
    public static ForgeConfigSpec.DoubleValue equinoxRadius;
    public static ForgeConfigSpec.DoubleValue overloadDmgMultiplier;
    public static ForgeConfigSpec.DoubleValue overloadDmgPenalty;
    public static ForgeConfigSpec.DoubleValue overloadSpeedPenalty;
    public static ForgeConfigSpec.DoubleValue perfectAtkSpeedBonus;
    public static ForgeConfigSpec.DoubleValue perfectMoveSpeedBonus;
    public static ForgeConfigSpec.DoubleValue perfectDmgBonus;
    public static ForgeConfigSpec.BooleanValue relicVoiceEnabled;

    public static ForgeConfigSpec.DoubleValue relicDungeonChance;
    public static ForgeConfigSpec.DoubleValue relicBastionChance;
    public static ForgeConfigSpec.DoubleValue relicEndCityChance;
    public static ForgeConfigSpec.DoubleValue relicAncientCityChance;

    public static ForgeConfigSpec.DoubleValue rarityCommonWeight;
    public static ForgeConfigSpec.DoubleValue rarityUncommonWeight;
    public static ForgeConfigSpec.DoubleValue rarityRareWeight;
    public static ForgeConfigSpec.DoubleValue rarityEpicWeight;
    public static ForgeConfigSpec.DoubleValue rarityLegendaryWeight;
    public static ForgeConfigSpec.DoubleValue rarityGodlikeWeight;
    public static ForgeConfigSpec.DoubleValue rarityNotifyRange;

    // Renderer tunables
    public static ForgeConfigSpec.DoubleValue bossHpLerpSpeed;
    public static ForgeConfigSpec.IntValue toastDurationTicks;
    public static ForgeConfigSpec.IntValue lootFeedDurationTicks;
    public static ForgeConfigSpec.IntValue maxVisibleToasts;
    public static ForgeConfigSpec.IntValue maxVisibleLoot;
    public static ForgeConfigSpec.IntValue maxSparkParticles;
    public static ForgeConfigSpec.DoubleValue screenOverlayAlpha;
    public static ForgeConfigSpec.DoubleValue cameraShakeStrength;
    public static ForgeConfigSpec.BooleanValue debugProfilingEnabled;
    public static ForgeConfigSpec.BooleanValue syncValidationEnabled;
    public static ForgeConfigSpec.BooleanValue devModeEnabled;

    // Balance-gauge ambience (BalanceParticleHandler)
    public static ForgeConfigSpec.BooleanValue balanceParticlesEnabled;
    public static ForgeConfigSpec.DoubleValue balanceParticleDensity;

    // Client-facing display toggle for the inventory alignment panel. Lives in the COMMON spec
    // (the mod registers no CLIENT-type config); the value only gates rendering.
    public static ForgeConfigSpec.BooleanValue showAlignmentOverlay;

    /**
     * Reads the overlay toggle defensively: before the Forge config system has loaded the spec's
     * values, the {@link ForgeConfigSpec.BooleanValue} holder itself is null, and a client screen
     * can render before config load completes on a fast world join. Default true, so an unloaded
     * config preserves the panel rather than hiding it.
     */
    public static boolean showAlignmentOverlay() {
        return showAlignmentOverlay == null || showAlignmentOverlay.get();
    }

    static {
        B.push("balance");
        balanceDecayPerSecond = B.defineInRange("decay_per_second", 3.0, 0.0, 50.0);
        balanceAttackDelta = B.defineInRange("attack_delta", 1, 0, 25);
        balanceKillDelta = B.defineInRange("kill_delta", 3, 0, 40);
        balanceSwitchDelta = B.defineInRange("switch_delta", 5, 0, 30);
        balanceHurtDelta = B.defineInRange("hurt_delta", 8, 0, 20);
        balanceBreakRequiredTicks = B.defineInRange("break_required_ticks", 160, 40, 600);
        balanceBreakWindowTicks = B.defineInRange("break_window_ticks", 60, 20, 200);
        equinoxCooldownTicks = B.defineInRange("equinox_cooldown_ticks", 900, 200, 3600);
        equinoxBaseDamage = B.defineInRange("equinox_base_damage", 15.0, 1.0, 100.0);
        equinoxDamagePer10Balance = B.defineInRange("equinox_damage_per_10_balance", 2.0, 0.0, 20.0);
        equinoxRadius = B.defineInRange("equinox_radius", 6.0, 2.0, 16.0);
        overloadDmgMultiplier = B.defineInRange("overload_dmg_multiplier", 1.25, 1.0, 3.0);
        overloadDmgPenalty = B.defineInRange("overload_dmg_penalty", 0.75, 0.1, 1.0);
        overloadSpeedPenalty = B.defineInRange("overload_speed_penalty", 0.15, 0.0, 0.5);
        perfectAtkSpeedBonus = B.defineInRange("perfect_atk_speed_bonus", 0.10, 0.0, 0.5);
        perfectMoveSpeedBonus = B.defineInRange("perfect_move_speed_bonus", 0.10, 0.0, 0.5);
        perfectDmgBonus = B.defineInRange("perfect_dmg_bonus", 0.05, 0.0, 0.5);
        relicVoiceEnabled = B.define("relic_voice_enabled", true);
        B.pop();

        B.push("corruption");
        corruptionDecayRate = B.defineInRange("decay_per_tick", 1, 1, 10);
        corruptionGainRate = B.defineInRange("gain_per_5sec", 2, 0, 10);
        corruptionDmgPerPoint = B.defineInRange("damage_per_point", 0.15, 0.0, 1.0);
        holySmiteBonusDmg = B.defineInRange("smite_bonus_damage", 8.0, 1.0, 50.0);
        B.pop();

        B.push("loot");
        relicDungeonChance = B.defineInRange("dungeon_chance", 0.05, 0.0, 1.0);
        relicBastionChance = B.defineInRange("bastion_chance", 0.08, 0.0, 1.0);
        relicEndCityChance = B.defineInRange("end_city_chance", 0.08, 0.0, 1.0);
        relicAncientCityChance = B.defineInRange("ancient_city_chance", 0.08, 0.0, 1.0);
        B.pop();

        B.push("rarity");
        // Sprint 36 rebalance: Legendary down, Godlike down hard, Rare and Epic untouched.
        // rollRarity() normalises by the sum of these weights, so the 1.68 removed from the top
        // two tiers is added to Common. Leaving the sum short would instead inflate Rare and
        // Epic's share of the roll — the opposite of "unchanged".
        rarityCommonWeight = B.defineInRange("common_weight", 59.68, 0.0, 100.0);
        rarityUncommonWeight = B.defineInRange("uncommon_weight", 24.0, 0.0, 100.0);
        rarityRareWeight = B.defineInRange("rare_weight", 10.0, 0.0, 100.0);
        rarityEpicWeight = B.defineInRange("epic_weight", 5.0, 0.0, 100.0);
        rarityLegendaryWeight = B.defineInRange("legendary_weight", 1.2, 0.0, 100.0);
        rarityGodlikeWeight = B.defineInRange("godlike_weight", 0.12, 0.0, 100.0);
        rarityNotifyRange = B.defineInRange("notify_range", 48.0, 8.0, 256.0);
        B.pop();

        B.push("renderer");
        bossHpLerpSpeed = B.defineInRange("boss_hp_lerp_speed", 0.15, 0.01, 1.0);
        toastDurationTicks = B.defineInRange("toast_duration_ticks", 60, 20, 300);
        lootFeedDurationTicks = B.defineInRange("loot_feed_duration_ticks", 120, 40, 600);
        maxVisibleToasts = B.defineInRange("max_visible_toasts", 5, 1, 16);
        maxVisibleLoot = B.defineInRange("max_visible_loot", 8, 1, 24);
        maxSparkParticles = B.defineInRange("max_spark_particles", 80, 10, 200);
        screenOverlayAlpha = B.defineInRange("screen_overlay_alpha", 0.5, 0.05, 1.0);
        cameraShakeStrength = B.defineInRange("camera_shake_strength", 0.5, 0.0, 2.0);
        debugProfilingEnabled = B.define("debug_profiling_enabled", false);
        syncValidationEnabled = B.define("sync_validation_enabled", false);
        devModeEnabled = B.define("dev_mode_enabled", false);
        balanceParticlesEnabled = B
                .comment("Draw the balance-gauge ambience around the wearer of The Call of God.",
                        "Off removes the Light/Dark Overload and Perfect Balance particles entirely; the",
                        "gauge, the sounds and the combat effects are unaffected.")
                .define("balance_particles_enabled", true);
        balanceParticleDensity = B
                .comment("Scales how many balance ambience particles are emitted. 1.0 is the tuned default;",
                        "lower it if the Overload states are still busier than you want. 0.0 is equivalent",
                        "to balance_particles_enabled = false.")
                .defineInRange("balance_particle_density", 1.0, 0.0, 1.0);
        showAlignmentOverlay = B
                .comment("Draw the three-ledger alignment panel beside the inventory screen.",
                        "Off stops rendering the panel only — the ledgers, the stance and the equip",
                        "gate are server-side and are unaffected.")
                .define("alignment_overlay_enabled", true);
        B.pop();

        com.ember.duality.element.ElementConfig.register(B);

        COMMON_SPEC = B.build();
    }

    public static void register() {
        ModLoadingContext.get().registerConfig(net.minecraftforge.fml.config.ModConfig.Type.COMMON, COMMON_SPEC);
    }
}
