package com.ember.duality.element;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Config section registration for the Elemental System Foundation under DualityConfig.
 */
public final class ElementConfig {

    public static ForgeConfigSpec.IntValue maxAfflictionsPerEntity;
    public static ForgeConfigSpec.IntValue defaultDurationTicks;
    public static ForgeConfigSpec.IntValue tickRate;
    public static ForgeConfigSpec.IntValue syncRateTicks;
    public static ForgeConfigSpec.BooleanValue debugModeEnabled;

    // Built-in behavior tunables
    public static ForgeConfigSpec.IntValue fireTickInterval;
    public static ForgeConfigSpec.DoubleValue fireDamage;

    public static ForgeConfigSpec.IntValue lightningTickInterval;
    public static ForgeConfigSpec.DoubleValue lightningDamage;

    public static ForgeConfigSpec.IntValue natureTickInterval;
    public static ForgeConfigSpec.DoubleValue natureHealAmount;

    public static ForgeConfigSpec.DoubleValue iceSlowAmount;
    public static ForgeConfigSpec.DoubleValue earthKnockbackResistance;
    public static ForgeConfigSpec.DoubleValue windSpeedBonus;

    // Reaction effect tunables
    public static ForgeConfigSpec.DoubleValue steamDamage;
    public static ForgeConfigSpec.DoubleValue collapseDamage;
    public static ForgeConfigSpec.DoubleValue burningDamage;
    public static ForgeConfigSpec.DoubleValue electroDamage;
    public static ForgeConfigSpec.DoubleValue firestormDamage;
    public static ForgeConfigSpec.IntValue freezeDuration;
    public static ForgeConfigSpec.DoubleValue slowAmount;
    public static ForgeConfigSpec.DoubleValue knockbackStrength;

    // Chain reaction engine tunables
    public static ForgeConfigSpec.IntValue maxChainDepth;
    public static ForgeConfigSpec.IntValue maxChainActivations;

    // Network synchronization tunables
    public static ForgeConfigSpec.IntValue networkSyncInterval;
    public static ForgeConfigSpec.IntValue maxEntitiesPerSync;
    public static ForgeConfigSpec.BooleanValue enableReactionPackets;
    public static ForgeConfigSpec.BooleanValue enableResistanceSync;
    public static ForgeConfigSpec.BooleanValue compressSnapshots;

    // Element AI tunables
    public static ForgeConfigSpec.BooleanValue enableElementAI;
    public static ForgeConfigSpec.IntValue decisionInterval;
    public static ForgeConfigSpec.IntValue maxDecisionHistory;
    public static ForgeConfigSpec.DoubleValue reactionBias;
    public static ForgeConfigSpec.DoubleValue resistanceBias;
    public static ForgeConfigSpec.DoubleValue randomnessBias;

    // AI Behavior Integration tunables
    public static ForgeConfigSpec.BooleanValue enableBehaviorProfiles;
    public static ForgeConfigSpec.BooleanValue enableLearning;
    public static ForgeConfigSpec.IntValue behaviorCooldown;
    public static ForgeConfigSpec.IntValue maxFailureStreak;
    public static ForgeConfigSpec.DoubleValue comboBias;
    public static ForgeConfigSpec.DoubleValue fallbackBias;

    // Debugging & Profiling tunables
    public static ForgeConfigSpec.BooleanValue enableProfiling;
    public static ForgeConfigSpec.BooleanValue enableTracing;
    public static ForgeConfigSpec.IntValue maxTraceEntries;
    public static ForgeConfigSpec.IntValue profilingWindow;

    private ElementConfig() {}

    public static void register(ForgeConfigSpec.Builder builder) {
        builder.push("elemental_framework");
        maxAfflictionsPerEntity = builder.defineInRange("max_afflictions_per_entity", 9, 1, 32);
        defaultDurationTicks = builder.defineInRange("default_duration_ticks", 200, 20, 1200);
        tickRate = builder.defineInRange("tick_rate", 1, 1, 20);
        syncRateTicks = builder.defineInRange("sync_rate_ticks", 10, 1, 100);
        debugModeEnabled = builder.define("debug_mode_enabled", false);

        builder.push("behaviors");
        fireTickInterval = builder.defineInRange("fire_tick_interval", 20, 1, 200);
        fireDamage = builder.defineInRange("fire_damage", 1.5, 0.0, 100.0);

        lightningTickInterval = builder.defineInRange("lightning_tick_interval", 30, 1, 200);
        lightningDamage = builder.defineInRange("lightning_damage", 2.5, 0.0, 100.0);

        natureTickInterval = builder.defineInRange("nature_tick_interval", 40, 1, 200);
        natureHealAmount = builder.defineInRange("nature_heal_amount", 1.0, 0.0, 100.0);

        iceSlowAmount = builder.defineInRange("ice_slow_amount", -0.20, -0.90, 0.0);
        earthKnockbackResistance = builder.defineInRange("earth_knockback_resistance", 0.30, 0.0, 1.0);
        windSpeedBonus = builder.defineInRange("wind_speed_bonus", 0.20, 0.0, 2.0);
        builder.pop();

        builder.push("reaction_effects");
        steamDamage = builder.defineInRange("steam_damage", 4.0, 0.0, 200.0);
        collapseDamage = builder.defineInRange("collapse_damage", 12.0, 0.0, 500.0);
        burningDamage = builder.defineInRange("burning_damage", 4.0, 0.0, 200.0);
        electroDamage = builder.defineInRange("electro_damage", 5.0, 0.0, 200.0);
        firestormDamage = builder.defineInRange("firestorm_damage", 5.0, 0.0, 300.0);
        freezeDuration = builder.defineInRange("freeze_duration_ticks", 60, 1, 1200);
        slowAmount = builder.defineInRange("slow_amount", -0.30, -0.90, 0.0);
        knockbackStrength = builder.defineInRange("knockback_strength", 0.5, 0.0, 5.0);
        builder.pop();

        builder.push("chain_reactions");
        maxChainDepth = builder.defineInRange("max_chain_depth", 8, 1, 32);
        maxChainActivations = builder.defineInRange("max_chain_activations", 32, 1, 256);
        builder.pop();

        builder.push("networking");
        networkSyncInterval = builder.defineInRange("network_sync_interval", 5, 1, 100);
        maxEntitiesPerSync = builder.defineInRange("max_entities_per_sync", 64, 1, 500);
        enableReactionPackets = builder.define("enable_reaction_packets", true);
        enableResistanceSync = builder.define("enable_resistance_sync", true);
        compressSnapshots = builder.define("compress_snapshots", false);
        builder.pop();

        builder.push("element_ai");
        enableElementAI = builder.define("enable_element_ai", true);
        decisionInterval = builder.defineInRange("decision_interval", 10, 1, 100);
        maxDecisionHistory = builder.defineInRange("max_decision_history", 16, 1, 64);
        reactionBias = builder.defineInRange("reaction_bias", 2.0, 0.0, 10.0);
        resistanceBias = builder.defineInRange("resistance_bias", 1.5, 0.0, 10.0);
        randomnessBias = builder.defineInRange("randomness_bias", 0.2, 0.0, 5.0);

        enableBehaviorProfiles = builder.define("enable_behavior_profiles", true);
        enableLearning = builder.define("enable_learning", true);
        behaviorCooldown = builder.defineInRange("behavior_cooldown", 20, 1, 200);
        maxFailureStreak = builder.defineInRange("max_failure_streak", 3, 1, 10);
        comboBias = builder.defineInRange("combo_bias", 1.5, 0.0, 5.0);
        fallbackBias = builder.defineInRange("fallback_bias", 0.5, 0.0, 5.0);
        builder.pop();

        builder.push("debug");
        enableProfiling = builder.define("enable_profiling", false);
        enableTracing = builder.define("enable_tracing", false);
        maxTraceEntries = builder.defineInRange("max_trace_entries", 256, 16, 2048);
        profilingWindow = builder.defineInRange("profiling_window", 100, 10, 1000);
        builder.pop();

        com.ember.duality.element.client.debug.ElementOverlayConfig.register(builder);

        builder.pop();
    }
}
