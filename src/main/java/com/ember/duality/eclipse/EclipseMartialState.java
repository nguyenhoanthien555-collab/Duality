package com.ember.duality.eclipse;

/**
 * Pure, Minecraft-free martial arts state and combat math for the v3.0.0 Eclipse Blade
 * ("Nhật Nguyệt Kiếm Pháp" — Where Winds Meet Martial Arts Rework + Anti-Warden Dragon Weapon).
 *
 * <p>Deliberately free of Minecraft/Forge imports so every combo step, Kiếm Ý gain/decay rule,
 * parry window/reset, charge tier, Perfect Timing window, Hòa Khí synergy, stage-scaled stat line,
 * and Warden Dragon Sonic Poise calculation can be exhaustively verified in plain JUnit tests.
 */
public final class EclipseMartialState {

    // ===== Stances =====
    public static final int STANCE_SOLAR = 0;
    public static final int STANCE_LUNAR = 1;

    // ===== Kiếm Ý (Sword Intent / Qi) =====
    public static final int MAX_QI = 300;
    public static final int QI_PER_TIER = 100;
    public static final int MAX_QI_TIERS = 3;
    public static final int QI_DECAY_DELAY_TICKS = 120;      // 6.0s out of combat
    public static final int QI_DECAY_INTERVAL_TICKS = 60;    // every 3.0s
    public static final int QI_DECAY_AMOUNT = 25;
    public static final int TIER2_EMPOWER_QI_COST = 50;      // 0.5 tier for +40% width & dmg
    public static final float TIER2_EMPOWER_MULT = 1.40f;

    // ===== Relic Resonance Bonuses (The Call of God — optional bonus only) =====
    public static final float RELIC_CHARGE_SPEED_BONUS = 0.15f; // +15% Vận Công speed
    public static final float RELIC_QI_GAIN_MULT = 1.20f;       // +20% Kiếm Ý gain

    // ===== 4-Hit Martial Combo (Khởi -> Thừa -> Chuyển -> Hợp) =====
    public static final int COMBO_STEPS = 4;
    public static final int COMBO_WINDOW_TICKS = 24;         // 1.2s between swings
    private static final float[] COMBO_MULTIPLIERS = {1.00f, 1.10f, 1.20f, 1.45f};
    private static final int[] COMBO_QI_GAINS = {36, 54, 66, 90}; // 12%, 18%, 22%, 30% of 300
    public static final double COMBO4_WAVE_RANGE = 5.0;
    public static final float COMBO4_WAVE_DMG_MULT = 0.75f;

    // ===== Hóa Kình (Soft Parry / Deflect) & Phản Kiếm (Riposte) =====
    public static final int PARRY_TAP_MAX_TICKS = 7;         // < 7t (0.35s) release triggers deflect
    public static final int PARRY_WINDOW_TICKS = 8;          // 0.40s active deflect window
    public static final int PARRY_COOLDOWN_TICKS = 16;       // 0.80s CD; resets to 0 on success!
    public static final float PARRY_DR_BASE = 0.85f;         // 85% negated on Stage I / II
    public static final float PARRY_DR_ABSOLUTE = 1.00f;     // 100% negated on Stage III
    public static final int PARRY_QI_GAIN = 100;             // +1 tier
    public static final int RIPOSTE_WINDOW_TICKS = 30;       // 1.5s Phản Kiếm window
    public static final float RIPOSTE_DAMAGE_MULT = 1.80f;   // x1.8 next attack

    // ===== Vận Công / Tụ Kình (3 Charge Tiers + Perfect Timing) =====
    public static final int TIER_PARRY = 0;
    public static final int TIER_1_DASH = 1;
    public static final int TIER_2_WAVE = 2;
    public static final int TIER_3_FINISHER = 3;

    public static final int TIER1_MIN_TICKS = 8;             // 0.40s (7..16 maps cleanly)
    public static final int TIER1_MAX_TICKS = 16;            // 0.84s
    public static final int TIER2_MIN_TICKS = 17;            // 0.85s
    public static final int TIER2_MAX_TICKS = 26;            // 1.34s (26 enters Perfect Timing!)
    public static final int TIER3_MIN_TICKS = 27;            // 1.35s standard threshold
    public static final int PERFECT_WINDOW_START = 26;       // 1.30s Điểm Hoàn Mỹ start
    public static final int PERFECT_WINDOW_END = 31;         // 1.55s Điểm Hoàn Mỹ end

    public static final int TIER1_COOLDOWN_TICKS = 24;       // 1.2s
    public static final int TIER2_COOLDOWN_TICKS = 40;       // 2.0s
    public static final int TIER3_COOLDOWN_BASE = 70;        // 3.5s
    public static final int TIER3_COOLDOWN_ABSOLUTE = 56;    // 2.8s

    public static final float TIER1_DMG_MULT = 1.80f;
    public static final double TIER1_DASH_DISTANCE = 5.0;
    public static final float TIER2_DMG_MULT = 2.60f;
    public static final double TIER2_WAVE_RANGE = 12.0;
    public static final int TIER2_MAX_TARGETS = 5;

    public static final float TIER3_MULT_STAGE1 = 3.80f;     // Nhật Nguyệt Trảm
    public static final float TIER3_MULT_SOLAR = 4.20f;      // Đại Nhật Phần Thiên
    public static final float TIER3_MULT_LUNAR = 4.50f;      // U Nguyệt Đoạn Hồn
    public static final float TIER3_MULT_ABSOLUTE = 5.20f;   // Nhật Thực Quy Nguyên

    public static final float PERFECT_TIMING_DMG_MULT = 1.35f; // +35% dmg + echo slash
    public static final float CHARGE_FRONTAL_DR = 0.20f;       // 20% frontal DR while charging

    // ===== Thân Pháp Đổi Thế (Stance Swap Dash) & Hòa Khí (Harmony) =====
    public static final double DASH_DISTANCE = 4.5;
    public static final int DASH_IFRAMES_TICKS = 4;          // 0.20s i-frames
    public static final int DASH_COOLDOWN_BASE = 50;         // 2.5s
    public static final int DASH_COOLDOWN_ABSOLUTE = 36;     // 1.8s
    public static final int HARMONY_DURATION_TICKS = 70;     // 3.5s
    public static final float HARMONY_CHARGE_SPEED_BONUS = 0.20f; // +20% charge speed
    public static final int HARMONY_DASH_CD_REDUCTION = 16;  // -0.8s dash CD
    public static final float HARMONY_FINISHER_BONUS_MULT = 1.25f; // +25% Stage III dual-tone Finisher

    // ===== Stage II & III Passives =====
    public static final float SOLAR_HEAL_SELF = 4.0f;
    public static final float SOLAR_HEAL_ALLY = 3.0f;
    public static final double SOLAR_ALLY_RADIUS = 7.0;
    public static final int SOLAR_SCORCH_DURATION_TICKS = 80; // 4.0s
    public static final float SOLAR_SCORCH_ARMOR_REDUCTION = -0.20f; // -20% armor
    public static final float SOLAR_SCORCH_DOT_PER_SEC = 2.5f;
    public static final float SOLAR_MOVE_SPEED_BONUS = 0.10f; // +10% move speed in SOLAR stance

    public static final float LUNAR_MELEE_LIFESTEAL = 0.10f;
    public static final float LUNAR_FINISHER_LIFESTEAL = 0.18f;
    public static final float LUNAR_FINISHER_LIFESTEAL_CAP = 8.0f;
    public static final float LUNAR_EXECUTE_HP_THRESHOLD = 0.40f;
    public static final float LUNAR_EXECUTE_DMG_MULT = 1.35f; // +35% dmg below 40% HP
    public static final int LUNAR_EXECUTE_SLOW_TICKS = 60;    // 3.0s Slowness II
    public static final int LUNAR_DEAGGRO_TICKS = 16;         // 0.8s aggro drop on parry

    public static final float ABSOLUTE_CRIT_CHANCE = 0.15f;   // +15% Crit chance
    public static final float ABSOLUTE_CRIT_MULT = 1.50f;     // 1.5x Crit damage
    public static final int DUAL_ECHO_DELAY_TICKS = 4;        // ~0.20-0.22s delayed echo strike
    public static final float DUAL_ECHO_DMG_MULT = 0.50f;     // 50% dmg opposite-aspect echo
    public static final int SHEATHE_POP_DELAY_TICKS = 6;      // 0.30s quiet sheathe pause
    public static final float AEGIS_TRIGGER_HP_FRACTION = 0.35f;
    public static final float AEGIS_HEAL_FRACTION = 0.30f;
    public static final double AEGIS_KNOCKBACK_RADIUS = 6.0;
    public static final int AEGIS_COOLDOWN_TICKS = 900;       // 45.0s

    // ===== Anti-Warden Dragon Integration =====
    public static final float POISE_COMBO_4 = 18.0f;
    public static final float POISE_TIER2_WAVE = 24.0f;
    public static final float POISE_TIER3_FINISHER = 40.0f;
    public static final float POISE_PERFECT_BONUS = 20.0f;
    public static final float POISE_DUAL_ECHO = 12.0f;
    public static final float POISE_PARRY = 28.0f;
    public static final float POISE_SONIC_BISECT = 45.0f;
    public static final int SONIC_BISECT_QI_GAIN = 150;       // +1.5 tiers
    public static final float SONIC_BISECT_COUNTER_MULT = 2.40f;
    public static final int SCULK_RESONANCE_QI_GAIN = 105;    // +35% of 300
    public static final int DRAGON_SLAYER_DURATION_TICKS = 100; // 5.0s
    public static final float DRAGON_SLAYER_DMG_MULT = 1.20f; // +20% vs Warden Dragon & Warden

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
            10.0, 1.80, 0.50, 0.15f, 2031, 0.0f, false);
    public static final StageStats STAGE_2_SOLAR_STATS = new StageStats(
            12.0, 1.90, 0.75, 0.20f, 2500, 0.0f, false);
    public static final StageStats STAGE_2_LUNAR_STATS = new StageStats(
            12.0, 1.95, 0.50, 0.30f, 2500, 0.0f, false);
    public static final StageStats STAGE_3_ABSOLUTE_STATS = new StageStats(
            14.0, 2.00, 1.00, 0.35f, 0, ABSOLUTE_CRIT_CHANCE, true);

    // ===== Instance State (for headless simulation & NBT hydration) =====
    private int qi;
    private int stance = STANCE_SOLAR;
    private int comboStep;
    private long comboExpireTick;
    private long lastCombatTick;
    private long lastDecayTick;
    private long parryActiveUntilTick;
    private long parryCooldownUntilTick;
    private long riposteUntilTick;
    private long harmonyUntilTick;
    private long dragonSlayerUntilTick;
    private long aegisSaveCooldownUntilTick;
    private long dashCooldownUntilTick;
    private long dashIFramesUntilTick;
    private long skillCooldownUntilTick;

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

    public static int toggleStance(int stance) {
        return stance == STANCE_SOLAR ? STANCE_LUNAR : STANCE_SOLAR;
    }

    public static EclipseVisualState visualStateForStance(int stance, boolean harmonyActive, int stage) {
        if (stage >= 3 && harmonyActive) return EclipseVisualState.BALANCED;
        return stance == STANCE_LUNAR ? EclipseVisualState.LUNAR : EclipseVisualState.SOLAR;
    }

    /**
     * Scales raw hold ticks by Hòa Khí (+20%) and The Call of God (+15%).
     */
    public static int effectiveChargeTicks(int rawTicks, boolean harmonyActive, boolean hasRelic) {
        if (rawTicks <= 0) return 0;
        float mult = 1.0f;
        if (harmonyActive) mult += HARMONY_CHARGE_SPEED_BONUS;
        if (hasRelic) mult += RELIC_CHARGE_SPEED_BONUS;
        return Math.round(rawTicks * mult);
    }

    /**
     * Returns true if {@code effectiveTicks} sits in the exact Perfect Timing window (26..31t).
     */
    public static boolean isPerfectTiming(int effectiveTicks) {
        return effectiveTicks >= PERFECT_WINDOW_START && effectiveTicks <= PERFECT_WINDOW_END;
    }

    /**
     * Classifies a release into Parry tap (< 7 raw ticks), Tier 1, Tier 2, or Tier 3.
     * Reaching {@link #PERFECT_WINDOW_START} (26t) enters Tier 3 so releasing right on the
     * Perfect Timing ping always fires a Perfect Tier 3 Finisher.
     */
    public static int resolveReleaseTier(int rawTicks, int effectiveTicks) {
        if (rawTicks < PARRY_TAP_MAX_TICKS) return TIER_PARRY;
        if (effectiveTicks >= PERFECT_WINDOW_START) return TIER_3_FINISHER;
        if (effectiveTicks >= TIER2_MIN_TICKS) return TIER_2_WAVE;
        return TIER_1_DASH;
    }

    public static float tier3BaseMultiplier(int stage, boolean holyBranch, boolean unholyBranch) {
        if (stage >= 3) return TIER3_MULT_ABSOLUTE;
        if (stage == 2) {
            if (unholyBranch && !holyBranch) return TIER3_MULT_LUNAR;
            return TIER3_MULT_SOLAR;
        }
        return TIER3_MULT_STAGE1;
    }

    public static int tier3Cooldown(int stage) {
        return stage >= 3 ? TIER3_COOLDOWN_ABSOLUTE : TIER3_COOLDOWN_BASE;
    }

    public static int dashCooldown(int stage, boolean harmonyActive) {
        int base = stage >= 3 ? DASH_COOLDOWN_ABSOLUTE : DASH_COOLDOWN_BASE;
        if (harmonyActive) {
            base = Math.max(16, base - HARMONY_DASH_CD_REDUCTION);
        }
        return base;
    }

    public static float parryDamageNegation(int stage) {
        return stage >= 3 ? PARRY_DR_ABSOLUTE : PARRY_DR_BASE;
    }

    public static float computeFinisherDamage(int stage, boolean holyBranch, boolean unholyBranch,
                                              boolean perfectTiming, boolean harmonyActive) {
        StageStats stats = statsFor(stage, holyBranch, unholyBranch);
        float mult = tier3BaseMultiplier(stage, holyBranch, unholyBranch);
        if (perfectTiming) mult *= PERFECT_TIMING_DMG_MULT;
        if (stage >= 3 && harmonyActive) mult *= HARMONY_FINISHER_BONUS_MULT;
        return (float) (stats.attackDamage() * mult);
    }

    public static float computeFinisherPoise(boolean perfectTiming) {
        return POISE_TIER3_FINISHER + (perfectTiming ? POISE_PERFECT_BONUS : 0.0f);
    }

    public static float computeLunarLifesteal(float damageDealt, boolean isFinisher) {
        if (damageDealt <= 0.0f) return 0.0f;
        if (isFinisher) {
            return Math.min(LUNAR_FINISHER_LIFESTEAL_CAP, damageDealt * LUNAR_FINISHER_LIFESTEAL);
        }
        return damageDealt * LUNAR_MELEE_LIFESTEAL;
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
     * Advances the 4-hit combo on a melee strike and returns the step index executed (0..3).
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

    public boolean spendQi(int cost) {
        if (cost <= 0) return true;
        if (this.qi < cost) return false;
        this.qi -= cost;
        return true;
    }

    /**
     * Decays Kiếm Ý by -25 every 60 ticks once 120 ticks have elapsed since last combat.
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

    /**
     * Opens the active Hóa Kình deflect window (8t) and sets parry cooldown (16t).
     *
     * @return true if parry was off cooldown and opened
     */
    public boolean tryOpenParry(long now) {
        if (now < this.parryCooldownUntilTick) return false;
        this.parryActiveUntilTick = now + PARRY_WINDOW_TICKS;
        this.parryCooldownUntilTick = now + PARRY_COOLDOWN_TICKS;
        return true;
    }

    public boolean isParryActive(long now) {
        return now <= this.parryActiveUntilTick && this.parryActiveUntilTick > 0L;
    }

    /**
     * Handles a successful Hóa Kình deflect: resets parry CD to 0 immediately, opens Phản Kiếm
     * (30t riposte window), and grants Kiếm Ý (+100 normal, +150 Sonic Bisect).
     */
    public void onParrySuccess(long now, boolean sonicBisect, boolean hasRelic) {
        this.parryActiveUntilTick = 0L;
        this.parryCooldownUntilTick = 0L; // Immediate CD reset for chaining dragon strikes!
        this.riposteUntilTick = now + RIPOSTE_WINDOW_TICKS;
        this.lastCombatTick = now;
        this.lastDecayTick = now;
        int gain = sonicBisect ? SONIC_BISECT_QI_GAIN : PARRY_QI_GAIN;
        addQi(scaleQiGain(gain, hasRelic));
    }

    public boolean consumeRiposte(long now) {
        if (now <= this.riposteUntilTick && this.riposteUntilTick > 0L) {
            this.riposteUntilTick = 0L;
            return true;
        }
        return false;
    }

    public boolean isRiposteActive(long now) {
        return now <= this.riposteUntilTick && this.riposteUntilTick > 0L;
    }

    /**
     * Executes Thân Pháp Đổi Thế (Shift+RMB): toggles stance, grants Hòa Khí (70t),
     * sets 4t i-frames and stage/harmony-adjusted dash cooldown.
     */
    public boolean tryStanceSwapDash(long now, int stage) {
        if (now < this.dashCooldownUntilTick) return false;
        boolean hadHarmony = isHarmonyActive(now);
        this.stance = toggleStance(this.stance);
        this.dashCooldownUntilTick = now + dashCooldown(stage, hadHarmony);
        this.dashIFramesUntilTick = now + DASH_IFRAMES_TICKS;
        this.harmonyUntilTick = now + HARMONY_DURATION_TICKS;
        this.lastCombatTick = now;
        this.lastDecayTick = now;
        return true;
    }

    public boolean isHarmonyActive(long now) {
        return now <= this.harmonyUntilTick && this.harmonyUntilTick > 0L;
    }

    public boolean isDashIFramesActive(long now) {
        return now <= this.dashIFramesUntilTick && this.dashIFramesUntilTick > 0L;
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

    public int stance() { return this.stance; }
    public void setStance(int stance) { this.stance = (stance == STANCE_LUNAR) ? STANCE_LUNAR : STANCE_SOLAR; }

    public int comboStep() { return this.comboStep; }
    public void setComboStep(int comboStep) { this.comboStep = Math.max(0, Math.min(COMBO_STEPS - 1, comboStep)); }

    public long comboExpireTick() { return this.comboExpireTick; }
    public void setComboExpireTick(long tick) { this.comboExpireTick = tick; }

    public long lastCombatTick() { return this.lastCombatTick; }
    public void setLastCombatTick(long tick) { this.lastCombatTick = tick; }

    public long lastDecayTick() { return this.lastDecayTick; }
    public void setLastDecayTick(long tick) { this.lastDecayTick = tick; }

    public long parryActiveUntilTick() { return this.parryActiveUntilTick; }
    public void setParryActiveUntilTick(long tick) { this.parryActiveUntilTick = tick; }

    public long parryCooldownUntilTick() { return this.parryCooldownUntilTick; }
    public void setParryCooldownUntilTick(long tick) { this.parryCooldownUntilTick = tick; }

    public long riposteUntilTick() { return this.riposteUntilTick; }
    public void setRiposteUntilTick(long tick) { this.riposteUntilTick = tick; }

    public long harmonyUntilTick() { return this.harmonyUntilTick; }
    public void setHarmonyUntilTick(long tick) { this.harmonyUntilTick = tick; }

    public long dragonSlayerUntilTick() { return this.dragonSlayerUntilTick; }
    public void setDragonSlayerUntilTick(long tick) { this.dragonSlayerUntilTick = tick; }

    public long aegisSaveCooldownUntilTick() { return this.aegisSaveCooldownUntilTick; }
    public void setAegisSaveCooldownUntilTick(long tick) { this.aegisSaveCooldownUntilTick = tick; }

    public long dashCooldownUntilTick() { return this.dashCooldownUntilTick; }
    public void setDashCooldownUntilTick(long tick) { this.dashCooldownUntilTick = tick; }

    public long dashIFramesUntilTick() { return this.dashIFramesUntilTick; }
    public void setDashIFramesUntilTick(long tick) { this.dashIFramesUntilTick = tick; }

    public long skillCooldownUntilTick() { return this.skillCooldownUntilTick; }
    public void setSkillCooldownUntilTick(long tick) { this.skillCooldownUntilTick = tick; }
}
