package com.ember.duality.registry;

import com.ember.duality.boss.ArbiterRules;
import com.ember.duality.combatfeel.ParryRules;
import com.ember.duality.encounter.HiddenHunterRules;
import com.ember.duality.relic.memory.RelicMemoryRules;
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

    // Perfect parry (CombatFeel) — defaults live in ParryRules, the single authority on the window
    public static ForgeConfigSpec.IntValue parryWindowTicks;
    public static ForgeConfigSpec.IntValue parryCooldownTicks;
    public static ForgeConfigSpec.IntValue parryStaggerTicks;
    public static ForgeConfigSpec.IntValue parryBalancePull;

    // The Arbiter (B3) — defaults live in ArbiterRules, the single authority on the encounter.
    // The section's first entry is the master switch: the encounter is parked (disabled) until
    // its rework lands; everything below keeps its shape so flipping the switch restores it.
    public static ForgeConfigSpec.BooleanValue arbiterEnabled;
    public static ForgeConfigSpec.IntValue arbiterInversionMaxTicks;
    public static ForgeConfigSpec.IntValue arbiterInversionTelegraphTicks;
    public static ForgeConfigSpec.IntValue arbiterInversionCooldownTicks;
    public static ForgeConfigSpec.IntValue arbiterAnnihilationChannelTicks;
    public static ForgeConfigSpec.IntValue arbiterAnnihilationCooldownTicks;
    public static ForgeConfigSpec.DoubleValue arbiterArenaDriftMultiplier;
    public static ForgeConfigSpec.DoubleValue arbiterBreakVulnerability;

    // Hidden hunters (C1) — defaults live in HiddenHunterRules, the single authority on the ambush
    public static ForgeConfigSpec.IntValue hunterMinSpacingTicks;
    public static ForgeConfigSpec.DoubleValue hunterAmbushChance;
    public static ForgeConfigSpec.IntValue hunterAmbushDepthY;

    // Relic memory revelations (C2) — the default lives in RelicMemoryRules, the single authority
    // on the beats
    public static ForgeConfigSpec.IntValue relicMemoryCooldownTicks;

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

    // The Secret Saber — defaults live in SaberRules, the single authority on the weapon's numbers.
    // Unlike the Arbiter section this master switch defaults true: the saber ships live, and only
    // its discovery is secret. creative_tab_visible is the secrecy dial — the weapon is not in the
    // creative tab by default; it is found, not browsed.
    public static ForgeConfigSpec.BooleanValue saberEnabled;
    public static ForgeConfigSpec.BooleanValue saberCreativeTabVisible;
    public static ForgeConfigSpec.DoubleValue saberBonusDamage;
    public static ForgeConfigSpec.BooleanValue saberComboBeamEnabled;
    public static ForgeConfigSpec.BooleanValue saberChargedSlashEnabled;
    public static ForgeConfigSpec.BooleanValue saberPlungeEnabled;

    /**
     * Reads the saber master switch defensively (same contract as {@link #showAlignmentOverlay}):
     * default true, so an unloaded config never silently disarms a found saber.
     */
    public static boolean saberEnabled() {
        return saberEnabled == null || saberEnabled.get();
    }

    /**
     * Reads the saber's bonus damage defensively: the SaberRules default before config load.
     */
    public static double saberBonusDamage() {
        return saberBonusDamage == null ? com.ember.duality.saber.SaberRules.BONUS_DAMAGE : saberBonusDamage.get();
    }

    /**
     * Whether the 5-hit combo beam finisher fires. Defaults true (ships live); reads defensively so an
     * unloaded config never silently disables it. Independent of the master switch — turning this off
     * keeps the melee saber whole, just without the ranged finisher.
     */
    public static boolean saberComboBeamEnabled() {
        return saberComboBeamEnabled == null || saberComboBeamEnabled.get();
    }

    /**
     * Whether the hold-right-click charged heavy slash is enabled. Defaults true; reads defensively.
     * Independent of the master switch — off keeps the normal melee + combo beam, without the charge.
     */
    public static boolean saberChargedSlashEnabled() {
        return saberChargedSlashEnabled == null || saberChargedSlashEnabled.get();
    }

    /**
     * Whether the airborne plunge attack (jump + attack → downward slam) is enabled. Defaults true; reads
     * defensively. Independent of the master switch.
     */
    public static boolean saberPlungeEnabled() {
        return saberPlungeEnabled == null || saberPlungeEnabled.get();
    }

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

        B.push("parry");
        parryWindowTicks = B
                .comment("Ticks after the shield starts rising in which a block counts as a",
                        "Perfect Parry. The skill is when you raise, not what you press.",
                        "Note: a shield cannot block until 5 ticks after it starts rising",
                        "(vanilla rule), so only the ticks past those first 5 are parryable -",
                        "keep this at least ~10 or the parry becomes frame-perfect.")
                .defineInRange("window_ticks", ParryRules.DEFAULT_WINDOW_TICKS, 1, 20);
        parryCooldownTicks = B
                .comment("Ticks after a successful parry before another can land. This is the",
                        "anti-spam bound: without it, flicking the shield re-arms the window on",
                        "every hit, which is button mashing rather than a read of the attack.")
                .defineInRange("cooldown_ticks", ParryRules.DEFAULT_COOLDOWN_TICKS, 0, 400);
        parryStaggerTicks = B
                .comment("Ticks the parried attacker is slowed. Player attackers also lose their",
                        "attack charge. A beat of breathing room, not a stun.")
                .defineInRange("stagger_ticks", ParryRules.DEFAULT_STAGGER_TICKS, 0, 100);
        parryBalancePull = B
                .comment("Balance-gauge points a perfect parry pulls a relic-wearing defender back",
                        "toward center. The pull stops at center and never overshoots. 0 disables.",
                        "Relic holders only — a parry does not steady a gauge that is not there.")
                .defineInRange("parry_balance_pull", ParryRules.DEFAULT_BALANCE_PULL, 0, 100);
        B.pop();

        B.push("arbiter");
        arbiterEnabled = B
                .comment("Master switch for the Arbiter encounter. false parks it: the Threshold",
                        "ritual and the /duality arbiter debug route are refused, the proxy cannot",
                        "join the world (a saved one is removed on load), and its TRANSCENDENT",
                        "remains leave the creative tab. Everything stays registered — flip this",
                        "to true to bring the encounter back unchanged.")
                .define("enabled", false);
        arbiterInversionMaxTicks = B
                .comment("Hard cap on the Balance Inversion, in ticks. The gauge reversal ends",
                        "when this expires — earlier if the player perfect-parries or switches",
                        "state (D7). Keep this well under the point where the player forgets",
                        "the gauge is lying; the default is 10 seconds.")
                .defineInRange("inversion_max_ticks", ArbiterRules.INVERSION_MAX_TICKS, 20, 1200);
        arbiterInversionTelegraphTicks = B
                .comment("The distinct tell before the inversion lands — sound, particles and a",
                        "warning on the gauge. Never shorter than a player needs to register it:",
                        "the default is a full 3 seconds.")
                .defineInRange("inversion_telegraph_ticks", ArbiterRules.INVERSION_TELEGRAPH_TICKS, 20, 200);
        arbiterInversionCooldownTicks = B
                .comment("Ticks after an inversion ends before another may be telegraphed. With the",
                        "never-twice guard this spaces the reversal out across phase 3.")
                .defineInRange("inversion_cooldown_ticks", ArbiterRules.INVERSION_COOLDOWN_TICKS, 100, 2400);
        arbiterAnnihilationChannelTicks = B
                .comment("The Equinox Annihilation's channel: the warning window between the tell",
                        "and the blast. This is a fairness number, not a feel number — the safe",
                        "zone must stay reachable at walk speed from the arena rim. The default",
                        "(100) clears the farthest ring with a third to spare; the minimum (80)",
                        "is just above the walk-speed reachability floor of 75, and the config",
                        "will not go below it.")
                .defineInRange("annihilation_channel_ticks", ArbiterRules.ANNIHILATION_CHANNEL_TICKS, 80, 400);
        arbiterAnnihilationCooldownTicks = B
                .comment("Ticks before the Arbiter may channel a second Equinox Annihilation.",
                        "Roughly once per phase-3 attempt window at the default.")
                .defineInRange("annihilation_cooldown_ticks", ArbiterRules.ANNIHILATION_COOLDOWN_TICKS, 100, 2400);
        arbiterArenaDriftMultiplier = B
                .comment("Gauge-drift multiplier while inside the Threshold (doc 09 §7.1: the",
                        "Arbiter's presence destabilizes the Relic). Applies only inside the",
                        "arena; leaving or ending the fight restores normal drift.")
                .defineInRange("arena_drift_multiplier", ArbiterRules.ARENA_DRIFT_MULTIPLIER, 1.0, 5.0);
        arbiterBreakVulnerability = B
                .comment("Damage multiplier the Arbiter takes while the attacker's Balance Break",
                        "window is open (doc 09 §7.1: Break is the key to victory).")
                .defineInRange("break_vulnerability", ArbiterRules.BREAK_VULNERABILITY_MULTIPLIER, 1.0, 4.0);
        B.pop();

        B.push("hidden_hunters");
        hunterMinSpacingTicks = B
                .comment("Minimum ticks between a player's hidden-hunter ambushes (Lucen the",
                        "Dawnblade, Vesper the Duskbow). Spacing starts at the ambush, not the",
                        "kill, so a lost duel never chains into a second ambush while the player is",
                        "still recovering. The default is one and a half Minecraft days.")
                .defineInRange("min_spacing_ticks",
                        HiddenHunterRules.DEFAULT_MIN_SPACING_TICKS, 6_000, 240_000);
        hunterAmbushChance = B
                .comment("Chance an eligible check window (every 100 ticks past the first-Legendary-kill",
                        "gate, in the exploration condition) actually ambushes. Below 1.0 so the ambush",
                        "reads as an event, not a schedule; 0 is an off switch that still leaves the",
                        "hunters killable where they already exist.")
                .defineInRange("ambush_chance_per_check",
                        HiddenHunterRules.DEFAULT_AMBUSH_CHANCE, 0.0, 1.0);
        hunterAmbushDepthY = B
                .comment("The 'sufficient depth' half of the hunters' exploration condition: standing",
                        "below this Y satisfies it without nightfall. 0 is the deepslate boundary —",
                        "light enough to ask for caves, and a Y the Nether mostly sits under.")
                .defineInRange("ambush_depth_y", HiddenHunterRules.DEFAULT_DEPTH_Y, -64, 320);
        B.pop();

        B.push("relic_memory");
        relicMemoryCooldownTicks = B
                .comment("Minimum ticks between the Relic's memory revelations (C2). The Law",
                        "of Silence made numeric: a revelation is rare or it is nothing. The",
                        "spacing never weakens the other gating — a beat also waits for a quiet",
                        "moment (never mid-combat) and never interrupts a boss, death or",
                        "first-time line. 0 keeps the beats but removes the spacing.")
                .defineInRange("cooldown_ticks",
                        RelicMemoryRules.DEFAULT_MEMORY_COOLDOWN_TICKS, 0, 72_000);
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

        B.push("saber");
        saberEnabled = B
                .comment("Master switch for the Z Saber (ZX Saber once upgraded). false parks the whole",
                        "weapon: the swing engine stops (held sabers are ordinary Netherite swords), the",
                        "slash trail never fires, and the creative tab entry is hidden. The item stays",
                        "registered so existing worlds keep their stacks.")
                .define("enabled", true);
        saberCreativeTabVisible = B
                .comment("Show the Z Saber in the creative tab. Default false — the saber is a",
                        "secret, found through its own acquisition hook, not browsed next to the",
                        "other weapons. Flip this to true to hand it out in creative.")
                .define("creative_tab_visible", false);
        saberBonusDamage = B
                .comment("The saber's bonus slash damage per hit in the active window, before the",
                        "tier multiplier (BLACK deals 1.5x). This is the arc-sweep line only — the",
                        "vanilla sword line the weapon carries is untouched.")
                .defineInRange("bonus_damage", com.ember.duality.saber.SaberRules.BONUS_DAMAGE, 0.0, 100.0);
        saberComboBeamEnabled = B
                .comment("The 5-hit combo beam finisher: five consecutive swings fire a forward energy",
                        "slash for half the base slash damage (green for Z, black-purple for ZX). false",
                        "keeps the melee saber whole but drops the ranged finisher. Independent of the",
                        "master switch above.")
                .define("combo_beam_enabled", true);
        saberChargedSlashEnabled = B
                .comment("The hold-right-click charged heavy slash: hold to charge (~1s), release for a",
                        "wide, heavy lunging slash on a 3s cooldown. false removes the charged slash but",
                        "keeps the normal melee and the combo beam. Independent of the master switch.")
                .define("charged_slash_enabled", true);
        saberPlungeEnabled = B
                .comment("The airborne plunge attack: attack while off the ground to slam straight down,",
                        "dealing an AoE hit on impact scaled by how far you fell. false removes it.",
                        "Independent of the master switch.")
                .define("plunge_enabled", true);
        B.pop();

        com.ember.duality.element.ElementConfig.register(B);

        COMMON_SPEC = B.build();
    }

    public static void register() {
        ModLoadingContext.get().registerConfig(net.minecraftforge.fml.config.ModConfig.Type.COMMON, COMMON_SPEC);
    }
}
