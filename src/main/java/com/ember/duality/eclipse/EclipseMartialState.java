package com.ember.duality.eclipse;

/**
 * Pure, Minecraft-free state and combat math for the v3.1.0 Eclipse Blade:
 * streamlined 2-button Sword-Qi gameplay ("LMB 4-Hit Combo + Hold RMB 3-Tier Sword Qi").
 *
 * <p>Deliberately free of Minecraft/Forge imports so every combo gain, hybrid charge threshold
 * (including self-charging from 0 stacks), stack consumption, cooldown scaling, distance falloff,
 * block-pierce rule, stage stat line, and Warden Dragon Sonic Poise calculation can be verified
 * exhaustively in plain JUnit tests.
 */
public final class EclipseMartialState {

    // ===== Stances (kept only as visual fallback constant for legacy VFX packets) =====
    public static final int STANCE_SOLAR = 0;
    public static final int STANCE_LUNAR = 1;

    // ===== Nội Công (Qi / Stacks: 0..300 -> 0..3 Stacks) =====
    public static final int MAX_QI = 300;
    public static final int QI_PER_TIER = 100;
    public static final int MAX_QI_TIERS = 3;
    public static final int QI_DECAY_DELAY_TICKS = 160;      // 8.0s out of combat
    public static final int QI_DECAY_INTERVAL_TICKS = 60;    // every 3.0s
    public static final int QI_DECAY_AMOUNT = 25;

    // ===== Optional Relic Resonance (The Call of God — bonus only, never required) =====
    public static final float RELIC_QI_GAIN_MULT = 1.15f;    // +15% LMB Qi gain

    // ===== 4-Hit Melee Combo (Khởi -> Thừa -> Chuyển -> Hợp) =====
    public static final int COMBO_STEPS = 4;
    public static final int COMBO_WINDOW_TICKS = 24;         // 1.2s between swings
    private static final float[] COMBO_MULTIPLIERS = {1.00f, 1.10f, 1.22f, 1.45f};
    private static final int[] COMBO_QI_GAINS = {20, 24, 26, 30}; // Full 4-hit cycle = +100 Qi = +1 Stack

    // ===== Hybrid Hold-RMB Charge Timing (Self-charge works even from 0 stacks!) =====
    public static final int EXISTING_STACK_TICKS = 6;        // 0.30s per tier already backed by an LMB stack
    public static final int SELF_CHARGE_STACK_TICKS = 12;    // 0.60s per tier self-charged from empty

    // ===== 3-Tier Horizontal Traveling Sword Qi =====
    public static final int TIER_NONE = 0;
    public static final int TIER_1 = 1;
    public static final int TIER_2 = 2;
    public static final int TIER_3 = 3;

    public static final float TIER1_DMG_MULT = 1.60f;
    public static final float TIER2_DMG_MULT = 2.95f;
    public static final float TIER3_DMG_MULT = 5.30f;

    public static final double TIER1_SPEED = 1.50;
    public static final double TIER2_SPEED = 1.65;
    public static final double TIER3_SPEED = 1.85;

    public static final float TIER1_MAX_RANGE = 16.0f;
    public static final float TIER2_MAX_RANGE = 24.0f;
    public static final float TIER3_MAX_RANGE = 40.0f;

    public static final float TIER1_HALF_WIDTH = 1.65f;      // 3.3b full width
    public static final float TIER2_HALF_WIDTH = 2.65f;      // 5.3b full width
    public static final float TIER3_HALF_WIDTH = 4.40f;      // 8.8b full width

    public static final float TIER1_HALF_HEIGHT = 0.45f;     // 0.9b height
    public static final float TIER2_HALF_HEIGHT = 0.65f;     // 1.3b height
    public static final float TIER3_HALF_HEIGHT = 0.95f;     // 1.9b height

    public static final float TIER1_MIN_FALLOFF = 0.45f;     // 100% -> 45% linear
    public static final float TIER2_MIN_FALLOFF = 0.55f;     // 100% -> 55% linear
    public static final float TIER3_MIN_FALLOFF = 1.00f;     // NO falloff across full 40 blocks!

    public static final int TIER1_COOLDOWN_BASE = 20;        // 1.0s
    public static final int TIER2_COOLDOWN_BASE = 50;        // 2.5s
    public static final int TIER3_COOLDOWN_BASE = 120;       // 6.0s

    public static final int TIER1_COOLDOWN_ABSOLUTE = 16;    // 0.8s
    public static final int TIER2_COOLDOWN_ABSOLUTE = 40;    // 2.0s
    public static final int TIER3_COOLDOWN_ABSOLUTE = 100;   // 5.0s

    public static final float CHARGE_FRONTAL_DR = 0.20f;     // 20% frontal DR while charging

    // ===== Stage II & III Passives =====
    public static final float SOLAR_HEAL_BASE = 4.0f;
    public static final float SOLAR_HEAL_PER_EXTRA_HIT = 1.0f;
    public static final float SOLAR_HEAL_CAP = 8.0f;
    public static final int SOLAR_SCORCH_DURATION_TICKS = 80;      // 4.0s
    public static final float SOLAR_SCORCH_ARMOR_REDUCTION = -0.20f;
    public static final float SOLAR_SCORCH_DOT_PER_SEC = 2.5f;
    public static final float SOLAR_MOVE_SPEED_BONUS = 0.10f;      // +10% move speed

    public static final float LUNAR_MELEE_LIFESTEAL = 0.10f;
    public static final float LUNAR_MELEE_LIFESTEAL_CAP = 4.0f;
    public static final float LUNAR_QI_LIFESTEAL = 0.15f;
    public static final float LUNAR_QI_LIFESTEAL_CAP = 8.0f;
    public static final float LUNAR_EXECUTE_HP_THRESHOLD = 0.40f;
    public static final float LUNAR_EXECUTE_DMG_MULT = 1.35f;      // +35% dmg below 40% HP
    public static final int LUNAR_EXECUTE_SLOW_TICKS = 60;         // 3.0s Slowness II

    public static final float ABSOLUTE_CRIT_CHANCE = 0.20f;        // +20% Crit chance (Stage III)
    public static final float ABSOLUTE_CRIT_MULT = 1.50f;          // 1.5x Crit damage
    public static final int STAGE3_ECHO_DELAY_TICKS = 4;           // 0.20s Song Ảnh follow-up wave
    public static final float STAGE3_ECHO_DMG_MULT = 0.35f;        // +35% damage echo wave
    public static final float STAGE3_ECHO_WIDTH_SCALE = 0.70f;     // 70% width of primary Tier 3 wave

    public static final float AEGIS_TRIGGER_HP_FRACTION = 0.35f;
    public static final float AEGIS_HEAL_FRACTION = 0.30f;
    public static final double AEGIS_KNOCKBACK_RADIUS = 6.0;
    public static final int AEGIS_COOLDOWN_TICKS = 900;            // 45.0s

    // ===== Anti-Warden Dragon Integration =====
    public static final float POISE_TIER1 = 12.0f;
    public static final float POISE_TIER2 = 28.0f;
    public static final float POISE_TIER3 = 55.0f;
    public static final float POISE_ECHO = 15.0f;
    public static final float SONIC_CLEAVE_TIER2_BONUS_POISE = 20.0f;
    public static final float SONIC_CLEAVE_TIER3_BONUS_POISE = 25.0f;
    public static final float SONIC_CLEAVE_TIER3_COUNTER_MULT = 1.80f;
    public static final int SCULK_RESONANCE_QI_GAIN = 100;         // +1 stack
    public static final int DRAGON_SLAYER_DURATION_TICKS = 100;    // 5.0s
    public static final float DRAGON_SLAYER_DMG_MULT = 1.20f;      // +20% vs Warden Dragon & Warden

    // ===== Stage-Scaled Stat Profiles =====
    public record StageStats(
            double attackDamage,
            double attackSpeed,
            double reachBonus,
            float armorPierce,
            int maxDurability,
            float critChance,
            boolean unbreakable) {}

    public static final StageStats STAGE_1_STATS = new StageStats(
            11.5, 1.80, 0.50, 0.15f, 2031, 0.05f, false);
    public static final StageStats STAGE_2_SOLAR_STATS = new StageStats(
            14.0, 1.90, 0.75, 0.20f, 2500, 0.10f, false);
    public static final StageStats STAGE_2_LUNAR_STATS = new StageStats(
            14.0, 1.95, 0.50, 0.30f, 2500, 0.10f, false);
    public static final StageStats STAGE_3_ABSOLUTE_STATS = new StageStats(
            16.5, 2.00, 1.00, 0.35f, 0, ABSOLUTE_CRIT_CHANCE, true);

    // ===== Instance State (for headless simulation & NBT hydration) =====
    private int qi;
    private int comboStep;
    private long comboExpireTick;
    private long lastCombatTick;
    private long lastDecayTick;
    private long dragonSlayerUntilTick;
    private long aegisSaveCooldownUntilTick;
    private long skillCooldownUntilTick;
    private int skillCooldownTotalTicks;

    public EclipseMartialState() {}

    // ===== Static Pure Rules =====

    public static StageStats statsFor(int stage, boolean holyBranch, boolean unholyBranch) {
        if (stage >= 3) return STAGE_3_ABSOLUTE_STATS;
        if (stage == 2) {
            if (unholyBranch && !holyBranch) return STAGE_2_LUNAR_STATS;
            return STAGE_2_SOLAR_STATS;
        }
        return STAGE_1_STATS;
    }

    public static float comboMultiplier(int step) {
        return COMBO_MULTIPLIERS[Math.max(0, Math.min(COMBO_STEPS - 1, step))];
    }

    public static int comboQiGain(int step, boolean hasRelic) {
        int base = COMBO_QI_GAINS[Math.max(0, Math.min(COMBO_STEPS - 1, step))];
        return scaleQiGain(base, hasRelic);
    }

    public static int scaleQiGain(int baseGain, boolean hasRelic) {
        if (baseGain <= 0) return 0;
        return hasRelic ? Math.round(baseGain * RELIC_QI_GAIN_MULT) : baseGain;
    }

    public static int qiTiers(int qi) {
        return Math.max(0, Math.min(MAX_QI_TIERS, qi / QI_PER_TIER));
    }

    public static int clampQi(int qi) {
        return Math.max(0, Math.min(MAX_QI, qi));
    }

    public static int qiCostForTier(int tier) {
        return Math.max(0, Math.min(MAX_QI_TIERS, tier)) * QI_PER_TIER;
    }

    /**
     * Exact ticks needed to unlock {@code targetTier} (1..3) given how many full LMB stacks
     * ({@code initialStacks}, 0..3) the player already held when starting to hold RMB.
     *
     * <ul>
     *   <li>0 stacks: T1 = 12t, T2 = 24t, T3 = 36t</li>
     *   <li>1 stack:  T1 =  6t, T2 = 18t, T3 = 30t</li>
     *   <li>2 stacks: T1 =  6t, T2 = 12t, T3 = 24t</li>
     *   <li>3 stacks: T1 =  6t, T2 = 12t, T3 = 18t</li>
     * </ul>
     */
    public static int chargeThresholdTicks(int targetTier, int initialStacks) {
        int clampedTier = Math.max(0, Math.min(MAX_QI_TIERS, targetTier));
        int clampedStacks = Math.max(0, Math.min(MAX_QI_TIERS, initialStacks));
        int total = 0;
        for (int i = 1; i <= clampedTier; i++) {
            total += (i <= clampedStacks) ? EXISTING_STACK_TICKS : SELF_CHARGE_STACK_TICKS;
        }
        return total;
    }

    /**
     * Resolves which Sword-Qi tier (0..3) is reached after holding RMB for {@code holdTicks}
     * with {@code initialStacks} already stored from melee hits.
     */
    public static int resolveChargeTier(int holdTicks, int initialStacks) {
        if (holdTicks <= 0) return TIER_NONE;
        for (int tier = MAX_QI_TIERS; tier >= TIER_1; tier--) {
            if (holdTicks >= chargeThresholdTicks(tier, initialStacks)) {
                return tier;
            }
        }
        return TIER_NONE;
    }

    /**
     * Returns smooth 0..100 progress toward the next unlockable tier (100 once Tier 3 is full).
     */
    public static int chargeProgressPercent(int holdTicks, int initialStacks) {
        if (holdTicks <= 0) return 0;
        int currentTier = resolveChargeTier(holdTicks, initialStacks);
        if (currentTier >= MAX_QI_TIERS) return 100;
        int prevThreshold = currentTier == 0 ? 0 : chargeThresholdTicks(currentTier, initialStacks);
        int nextThreshold = chargeThresholdTicks(currentTier + 1, initialStacks);
        int span = Math.max(1, nextThreshold - prevThreshold);
        float frac = (holdTicks - prevThreshold) / (float) span;
        return Math.max(0, Math.min(100, Math.round(frac * 100.0f)));
    }

    /**
     * Computes live displayed Qi (0..300) for the 3-pip crosshair HUD while holding RMB,
     * smoothly filling self-charged tiers beyond {@code initialQi}.
     */
    public static int effectiveDisplayedQiWhileCharging(int initialQi, int initialStacks, int holdTicks) {
        int baseQi = clampQi(initialQi);
        if (holdTicks <= 0) return baseQi;
        int reachedTier = resolveChargeTier(holdTicks, initialStacks);
        if (reachedTier >= MAX_QI_TIERS) return MAX_QI;
        int targetFloor = reachedTier * QI_PER_TIER;
        int pct = chargeProgressPercent(holdTicks, initialStacks);
        int chargingQi = targetFloor + pct;
        return clampQi(Math.max(baseQi, chargingQi));
    }

    /**
     * Remaining Qi after releasing a {@code releasedTier} (1..3) Sword Qi slash.
     * Releasing early with surplus stacks preserves leftover stacks cleanly:
     * <ul>
     *   <li>300 (3 stacks), release T1 -> 200 (2 stacks left)</li>
     *   <li>300 (3 stacks), release T2 -> 100 (1 stack left)</li>
     *   <li>300 (3 stacks), release T3 -> 0</li>
     *   <li>0 (0 stacks), self-charge to T1/T2/T3 and release -> 0</li>
     * </ul>
     */
    public static int qiAfterHybridRelease(int initialQi, int releasedTier) {
        int clampedQi = clampQi(initialQi);
        if (releasedTier <= TIER_NONE) return clampedQi;
        return Math.max(0, clampedQi - qiCostForTier(releasedTier));
    }

    public static float swordQiDamageMultiplier(int tier) {
        return switch (tier) {
            case TIER_3 -> TIER3_DMG_MULT;
            case TIER_2 -> TIER2_DMG_MULT;
            case TIER_1 -> TIER1_DMG_MULT;
            default -> 0.0f;
        };
    }

    public static double swordQiSpeed(int tier) {
        return switch (tier) {
            case TIER_3 -> TIER3_SPEED;
            case TIER_2 -> TIER2_SPEED;
            default -> TIER1_SPEED;
        };
    }

    public static float swordQiMaxRange(int tier) {
        return switch (tier) {
            case TIER_3 -> TIER3_MAX_RANGE;
            case TIER_2 -> TIER2_MAX_RANGE;
            default -> TIER1_MAX_RANGE;
        };
    }

    public static float swordQiHalfWidth(int tier) {
        return switch (tier) {
            case TIER_3 -> TIER3_HALF_WIDTH;
            case TIER_2 -> TIER2_HALF_WIDTH;
            default -> TIER1_HALF_WIDTH;
        };
    }

    public static float swordQiHalfHeight(int tier) {
        return switch (tier) {
            case TIER_3 -> TIER3_HALF_HEIGHT;
            case TIER_2 -> TIER2_HALF_HEIGHT;
            default -> TIER1_HALF_HEIGHT;
        };
    }

    public static boolean swordQiPiercesBlocks(int tier) {
        return tier >= TIER_3;
    }

    /**
     * Distance falloff multiplier for traveling Sword Qi:
     * <ul>
     *   <li>Tier 1: linear {@code 1.00 -> 0.45} over {@code maxRange}</li>
     *   <li>Tier 2: linear {@code 1.00 -> 0.55} over {@code maxRange}</li>
     *   <li>Tier 3: constant {@code 1.00} across entire flight (no falloff!)</li>
     * </ul>
     */
    public static float computeSwordQiFalloff(int tier, double distanceTraveled, double maxRange) {
        if (tier >= TIER_3) return TIER3_MIN_FALLOFF;
        if (maxRange <= 0.0) return 1.0f;
        float t = (float) Math.max(0.0, Math.min(1.0, distanceTraveled / maxRange));
        float minScale = (tier == TIER_2) ? TIER2_MIN_FALLOFF : TIER1_MIN_FALLOFF;
        return 1.0f + (minScale - 1.0f) * t;
    }

    public static int swordQiCooldownTicks(int tier, int stage) {
        boolean absolute = stage >= 3;
        return switch (tier) {
            case TIER_3 -> absolute ? TIER3_COOLDOWN_ABSOLUTE : TIER3_COOLDOWN_BASE;
            case TIER_2 -> absolute ? TIER2_COOLDOWN_ABSOLUTE : TIER2_COOLDOWN_BASE;
            case TIER_1 -> absolute ? TIER1_COOLDOWN_ABSOLUTE : TIER1_COOLDOWN_BASE;
            default -> 0;
        };
    }

    public static float swordQiPoise(int tier) {
        return switch (tier) {
            case TIER_3 -> POISE_TIER3;
            case TIER_2 -> POISE_TIER2;
            case TIER_1 -> POISE_TIER1;
            default -> 0.0f;
        };
    }

    public static float computeSwordQiBaseDamage(int stage, boolean holyBranch, boolean unholyBranch, int tier) {
        if (tier < TIER_1 || tier > TIER_3) return 0.0f;
        StageStats stats = statsFor(stage, holyBranch, unholyBranch);
        return (float) (stats.attackDamage() * swordQiDamageMultiplier(tier));
    }

    public static float computeSolarTier3Heal(int targetsHit) {
        if (targetsHit <= 0) return 0.0f;
        return Math.min(SOLAR_HEAL_CAP, SOLAR_HEAL_BASE + (targetsHit - 1) * SOLAR_HEAL_PER_EXTRA_HIT);
    }

    public static float computeLunarLifesteal(float damageDealt, boolean isSwordQi) {
        if (damageDealt <= 0.0f) return 0.0f;
        if (isSwordQi) {
            return Math.min(LUNAR_QI_LIFESTEAL_CAP, damageDealt * LUNAR_QI_LIFESTEAL);
        }
        return Math.min(LUNAR_MELEE_LIFESTEAL_CAP, damageDealt * LUNAR_MELEE_LIFESTEAL);
    }

    public static EclipseVisualState visualStateForStack(int stage, boolean holyBranch, boolean unholyBranch) {
        if (stage >= 3) return EclipseVisualState.BALANCED;
        if (stage == 2) {
            if (unholyBranch && !holyBranch) return EclipseVisualState.LUNAR;
            if (holyBranch && !unholyBranch) return EclipseVisualState.SOLAR;
        }
        return EclipseVisualState.BALANCED;
    }

    public static int branchCodeForStack(int stage, boolean holyBranch, boolean unholyBranch) {
        if (stage >= 3) return 0; // Dual-tone Eclipse Absolute
        if (stage == 2) {
            if (holyBranch && !unholyBranch) return 1; // Solar
            if (unholyBranch && !holyBranch) return 2; // Lunar
        }
        return 0; // Neutral Platinum-Eclipse
    }

    public static boolean triggersAegisSave(int stage, float currentHp, float maxHp,
                                            float incomingDamage, long now, long cooldownUntil) {
        if (stage < 3 || maxHp <= 0.0f || incomingDamage <= 0.0f) return false;
        if (now < cooldownUntil) return false;
        boolean lethal = incomingDamage >= currentHp;
        boolean belowThreshold = (currentHp / maxHp) <= AEGIS_TRIGGER_HP_FRACTION;
        boolean heavy = incomingDamage >= maxHp * 0.25f;
        return lethal || (belowThreshold && heavy);
    }

    // ===== Stateful Operations =====

    /**
     * Advances the 4-hit melee combo and adds Qi (+20 / +24 / +26 / +30, +15% with Relic).
     *
     * @return combo step index executed (0..3)
     */
    public int recordMeleeComboHit(long now, boolean hasRelic) {
        int executed;
        if (now <= this.comboExpireTick && this.comboExpireTick > 0L) {
            executed = this.comboStep;
        } else {
            executed = 0;
        }
        this.comboStep = (executed + 1) % COMBO_STEPS;
        this.comboExpireTick = now + COMBO_WINDOW_TICKS;
        this.lastCombatTick = now;
        this.lastDecayTick = now;
        addQi(comboQiGain(executed, hasRelic));
        return executed;
    }

    public void addQi(int delta) {
        this.qi = clampQi(this.qi + delta);
    }

    public void startCooldown(long now, int tier, int stage) {
        int cd = swordQiCooldownTicks(tier, stage);
        this.skillCooldownTotalTicks = cd;
        this.skillCooldownUntilTick = now + cd;
        this.lastCombatTick = now;
        this.lastDecayTick = now;
    }

    public boolean isOnCooldown(long now) {
        return now < this.skillCooldownUntilTick;
    }

    public int cooldownRemainingTicks(long now) {
        return (int) Math.max(0L, this.skillCooldownUntilTick - now);
    }

    /**
     * Decays Kiếm Ý by -25 every 60 ticks once 160 ticks (8s) have elapsed since last combat.
     *
     * @return true if Qi changed
     */
    public boolean tickQiDecay(long now) {
        if (this.qi <= 0) return false;
        if (now - this.lastCombatTick < QI_DECAY_DELAY_TICKS) return false;
        if (now - this.lastDecayTick < QI_DECAY_INTERVAL_TICKS) return false;
        this.qi = Math.max(0, this.qi - QI_DECAY_AMOUNT);
        this.lastDecayTick = now;
        return true;
    }

    public void grantSculkResonance(long now, boolean hasRelic) {
        this.dragonSlayerUntilTick = now + DRAGON_SLAYER_DURATION_TICKS;
        this.lastCombatTick = now;
        this.lastDecayTick = now;
        addQi(scaleQiGain(SCULK_RESONANCE_QI_GAIN, hasRelic));
    }

    public boolean isDragonSlayerActive(long now) {
        return now <= this.dragonSlayerUntilTick && this.dragonSlayerUntilTick > 0L;
    }

    public void onAegisSaveTriggered(long now) {
        this.aegisSaveCooldownUntilTick = now + AEGIS_COOLDOWN_TICKS;
        this.qi = MAX_QI;
        this.lastCombatTick = now;
        this.lastDecayTick = now;
    }

    // ===== Getters / Setters for NBT Hydration =====

    public int qi() { return this.qi; }
    public void setQi(int qi) { this.qi = clampQi(qi); }

    public int comboStep() { return this.comboStep; }
    public void setComboStep(int comboStep) { this.comboStep = Math.max(0, Math.min(COMBO_STEPS - 1, comboStep)); }

    public long comboExpireTick() { return this.comboExpireTick; }
    public void setComboExpireTick(long tick) { this.comboExpireTick = tick; }

    public long lastCombatTick() { return this.lastCombatTick; }
    public void setLastCombatTick(long tick) { this.lastCombatTick = tick; }

    public long lastDecayTick() { return this.lastDecayTick; }
    public void setLastDecayTick(long tick) { this.lastDecayTick = tick; }

    public long dragonSlayerUntilTick() { return this.dragonSlayerUntilTick; }
    public void setDragonSlayerUntilTick(long tick) { this.dragonSlayerUntilTick = tick; }

    public long aegisSaveCooldownUntilTick() { return this.aegisSaveCooldownUntilTick; }
    public void setAegisSaveCooldownUntilTick(long tick) { this.aegisSaveCooldownUntilTick = tick; }

    public long skillCooldownUntilTick() { return this.skillCooldownUntilTick; }
    public void setSkillCooldownUntilTick(long tick) { this.skillCooldownUntilTick = tick; }

    public int skillCooldownTotalTicks() { return this.skillCooldownTotalTicks; }
    public void setSkillCooldownTotalTicks(int ticks) { this.skillCooldownTotalTicks = Math.max(0, ticks); }
}
