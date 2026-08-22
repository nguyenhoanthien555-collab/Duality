package com.ember.duality.element;

import com.ember.duality.mob.rarity.MobRarity;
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

    // Elemental Monster tunables
    public static ForgeConfigSpec.BooleanValue enableElementalMonsters;
    public static ForgeConfigSpec.DoubleValue elementalMonsterChance;
    public static ForgeConfigSpec.EnumValue<MobRarity> minimumElementalRarity;
    public static ForgeConfigSpec.DoubleValue monsterCooldownMultiplier;
    public static ForgeConfigSpec.IntValue monsterCastIntervalTicks;
    public static ForgeConfigSpec.BooleanValue enableMonsterDistanceScaling;
    public static ForgeConfigSpec.IntValue monsterScalingOriginX;
    public static ForgeConfigSpec.IntValue monsterScalingOriginZ;
    public static ForgeConfigSpec.IntValue monsterScalingStepBlocks;
    public static ForgeConfigSpec.DoubleValue monsterScalingAmountPerStep;
    public static ForgeConfigSpec.DoubleValue monsterScalingMaxMultiplier;

    // ─── Environmental elements ───
    public static ForgeConfigSpec.BooleanValue enableEnvironmentalElements;
    public static ForgeConfigSpec.IntValue environmentalScanInterval;
    public static ForgeConfigSpec.IntValue environmentalAuraDuration;
    public static ForgeConfigSpec.IntValue environmentalTicksPerIntensityLevel;
    public static ForgeConfigSpec.DoubleValue environmentalDecayMultiplier;
    public static ForgeConfigSpec.IntValue environmentalScanRadius;

    // ─── Radial damage falloff ───
    public static ForgeConfigSpec.BooleanValue enableAreaFalloff;
    public static ForgeConfigSpec.DoubleValue areaFalloffEdgeMultiplier;
    public static ForgeConfigSpec.DoubleValue areaFalloffCurve;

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
        steamDamage = builder.defineInRange("steam_damage", 2.5, 0.0, 200.0);
        collapseDamage = builder.defineInRange("collapse_damage", 6.0, 0.0, 500.0);
        burningDamage = builder.defineInRange("burning_damage", 2.5, 0.0, 200.0);
        electroDamage = builder.defineInRange("electro_damage", 3.0, 0.0, 200.0);
        firestormDamage = builder.defineInRange("firestorm_damage", 3.0, 0.0, 300.0);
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

        builder.push("elemental_monsters");
        enableElementalMonsters = builder
                .comment("Master switch. When false no mob is given an element and no monster may cast.")
                .define("enable_elemental_monsters", true);
        elementalMonsterChance = builder
                .comment("Chance an eligible mob is given an element when it spawns.")
                .defineInRange("elemental_monster_chance", 0.25, 0.0, 1.0);
        minimumElementalRarity = builder
                .comment("Lowest MobRarity that may be given an element. Spellcasting is a separate,",
                        "stricter gate: only EPIC and LEGENDARY may ever cast.")
                .defineEnum("minimum_elemental_rarity", MobRarity.UNCOMMON);
        monsterCooldownMultiplier = builder
                .comment("Monster spell cooldown as a multiple of the player cooldown for the same spell.",
                        "Clamped to at least 1.0 in code, so this can never make a monster faster than a player.")
                .defineInRange("spell_cooldown_multiplier", 1.5, 1.0, 10.0);
        monsterCastIntervalTicks = builder
                .comment("Minimum ticks between cast attempts, independent of the spell's own cooldown.")
                .defineInRange("spell_cast_interval_ticks", 20, 1, 600);

        builder.push("distance_scaling");
        enableMonsterDistanceScaling = builder
                .comment("Scale monster difficulty with horizontal distance from the configured origin.")
                .define("enable_distance_scaling", true);
        monsterScalingOriginX = builder.defineInRange("origin_x", 0, -30000000, 30000000);
        monsterScalingOriginZ = builder.defineInRange("origin_z", 0, -30000000, 30000000);
        monsterScalingStepBlocks = builder
                .comment("Horizontal blocks per difficulty step.")
                .defineInRange("step_blocks", 1000, 1, 1000000);
        monsterScalingAmountPerStep = builder
                .comment("Difficulty added per completed step, applied to health, damage, armor and resistance.")
                .defineInRange("amount_per_step", 0.10, 0.0, 10.0);
        monsterScalingMaxMultiplier = builder
                .comment("Hard ceiling on the total multiplier. Prevents unbounded scaling far from origin.")
                .defineInRange("max_multiplier", 3.0, 1.0, 100.0);
        builder.pop();
        builder.pop();

        builder.push("environmental_elements");
        enableEnvironmentalElements = builder
                .comment("Master switch for elements applied by the world itself -- lava, water, rain,",
                        "powder snow, lightning strikes, vegetation. Affects every LivingEntity, not just players.")
                .define("enable_environmental_elements", true);
        environmentalScanInterval = builder
                .comment("Ticks between environmental scans of one entity. Higher is cheaper and coarser.")
                .defineInRange("scan_interval_ticks", 10, 1, 100);
        environmentalAuraDuration = builder
                .comment("Duration applied by an environmental source. Must exceed scan_interval_ticks or an",
                        "aura would lapse between scans and visibly flicker while exposure is unbroken.")
                .defineInRange("aura_duration_ticks", 100, 20, 1200);
        environmentalTicksPerIntensityLevel = builder
                .comment("Continuous exposure needed to earn each intensity level above the first.")
                .defineInRange("ticks_per_intensity_level", 40, 1, 600);
        environmentalDecayMultiplier = builder
                .comment("How fast accumulated exposure unwinds once exposure ends, as a multiple of the rate",
                        "it accumulated. 1.0 cools down as fast as it heated up; 2.0 is twice as fast.")
                .defineInRange("decay_rate_multiplier", 1.0, 0.1, 10.0);
        environmentalScanRadius = builder
                .comment("Blocks around the entity checked for vegetation contact.")
                .defineInRange("vegetation_scan_radius", 1, 0, 4);
        builder.pop();

        builder.push("area_falloff");
        enableAreaFalloff = builder
                .comment("Scale a radial skill's damage down with distance from the point it landed on.",
                        "Applies to the release of an AREA skill -- a ritual, a meteor -- and not to a",
                        "lingering field, which is a volume you stand in and pulses evenly on everything",
                        "inside it. Off restores the flat damage every target inside the radius used to take.")
                .define("enable_area_falloff", true);
        areaFalloffEdgeMultiplier = builder
                .comment("Share of full damage a target keeps at the very edge of the radius. Deliberately",
                        "not zero: the drawn circle promises something happens out there, and a blast that",
                        "does nothing at its own rim reads as a miss.")
                .defineInRange("edge_multiplier", 0.45, 0.0, 1.0);
        areaFalloffCurve = builder
                .comment("Shape of the curve between centre and edge. 1.0 is linear. Above 1 concentrates",
                        "the damage near the centre; below 1 keeps it strong further out then drops sharply.")
                .defineInRange("curve_exponent", 1.0, 0.1, 8.0);
        builder.pop();

        com.ember.duality.element.client.debug.ElementOverlayConfig.register(builder);
        com.ember.duality.element.client.status.ElementStatusHudConfig.register(builder);

        builder.pop();
    }
}
