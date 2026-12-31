package com.ember.duality.staffscythe;

/**
 * Pure, server-safe mathematical engine for the v4.5.0 <b>Equinox Staff–Scythe</b>:
 * <ul>
 *   <li><b>Solar Staff:</b> Unlimited-mana RMB laser beam ({@code 50 mana/sec}, interrupt auto-fires!),
 *       Skill Wheel {@code Vạn Kiếm Quy Tông} ({@code 10 mana/sword}, super-high per-sword dmg,
 *       recalling refunds {@code 4 mana/sword} = 40%).</li>
 *   <li><b>Lunar Scythe:</b> Subtle faint LMB crescent melee cleave (+ recalls nearby swords for mana),
 *       unlimited-mana RMB 360° circular slash ({@code 50 mana/sec}, visual sharpness/width/radius/dmg scale
 *       directly with mana consumed, interrupt auto-releases!), Skill Wheel {@code Vạn Kiếm Hộ Thể} ring.</li>
 * </ul>
 */
public final class EquinoxStaffScytheMechanics {

    // ---- Approved v4.5.0 Mana Economics ----
    public static final double MANA_PER_SWORD = 10.0;           // 10 mana per summoned sword
    public static final double AWAKENED_MANA_PER_SWORD = 8.5;   // Awakened discount
    public static final double MANA_REFUND_PER_SWORD = 4.0;     // 40% refund on recall
    public static final double CHARGE_MANA_PER_TICK = 2.5;      // Base 50.0 mana/sec floor (low mana)
    public static final double CHARGE_MAX_MANA_RATIO_PER_TICK = 0.0125; // Scales w/ maxMana (~4.0s full dump)
    public static final float INTERRUPT_DMG_THRESHOLD = 10.0F;  // Damage >= 10 interrupts without stability

    // ---- Safety Bounds (Zero-Lag!) ----
    public static final int MAX_LOGICAL_RAIN_SWORDS = 120;      // Hard TPS cap (1,200+ mana still shows huge storm)
    public static final int MAX_PLANTED_SWORDS = 64;
    public static final int MAX_RING_SWORDS = 64;
    public static final int PLANTED_LIFE_TICKS = 240;           // 12s
    public static final int RING_DURATION_TICKS = 100;          // 5.0s
    public static final int RING_CONTACT_ICD_TICKS = 12;

    // ---- Cooldowns & Ranges ----
    public static final int RAIN_CD_TICKS = 50;                 // 2.5s
    public static final int VOLLEY_CD_TICKS = 16;               // 0.8s
    public static final int RING_CD_TICKS = 40;                 // 2.0s
    public static final int COUNTER_CD_TICKS = 70;              // 3.5s
    public static final int TRANSFORM_CD_TICKS = 10;
    public static final double STAFF_AIM_RANGE = 32.0;
    public static final double RING_HIT_RADIUS = 3.5;
    public static final double RETURN_HIT_WIDTH = 1.75;

    // ---- Base Scaling Constants ----
    public static final float MAX_RING_DR = 0.55F;

    private EquinoxStaffScytheMechanics() {}

    public static double manaPerSword(boolean awakened) {
        return awakened ? AWAKENED_MANA_PER_SWORD : MANA_PER_SWORD;
    }

    /** Number of flying swords affordable from {@code currentMana} (capped for TPS safety). */
    public static int computeAffordableSwords(double currentMana, boolean awakened, int hardCap) {
        double cost = manaPerSword(awakened);
        if (currentMana < cost) return 0;
        int affordable = (int) Math.floor(currentMana / cost);
        return Math.max(0, Math.min(hardCap, affordable));
    }

    /**
     * Super-high per-sword damage for Vạn Kiếm Quy Tông (each sword impacts once individually).
     * {@code D = (8.5 / 11.2) * (1 + 0.05 * brand)}.
     */
    public static float computePerSwordDamage(boolean awakened, int solarBrand, boolean crit) {
        float base = awakened ? 11.2F : 8.5F;
        float brandMult = 1.0F + 0.05F * Math.max(0, Math.min(5, solarBrand));
        return base * brandMult * (crit ? 1.55F : 1.0F);
    }

    /** Damage of a recalled sword slicing backward through enemies. */
    public static float computeReturnSwordDamage(boolean awakened, int solarBrand) {
        return computePerSwordDamage(awakened, solarBrand, false) * 0.55F;
    }

    /**
     * Dynamic RMB channel drain rate scaled by {@code maxMana} so larger endgame mana pools
     * consume faster when held (~4.0s full dump at 200+ maxMana, 50/s floor at 100 maxMana).
     */
    public static double computeChargeDrainPerTick(double maxMana) {
        return Math.max(CHARGE_MANA_PER_TICK, Math.max(0.0, maxMana) * CHARGE_MAX_MANA_RATIO_PER_TICK);
    }

    /**
     * Smooth monotonic mana scaling with soft-cap knee above 250 mana so extreme endgame mana pools
     * (775+ mana) remain rewarding and strictly monotonic without one-shotting bosses in 6 seconds.
     */
    public static double effectiveMana(double manaSpent) {
        double m = Math.max(0.0, manaSpent);
        return m <= 250.0 ? m : 250.0 + Math.sqrt(m - 250.0) * 14.0;
    }

    /** Exact unlimited-mana Staff RMB Beam damage: monotonic with soft-cap above 250 mana. */
    public static float computeStaffBeamDamage(double manaSpent, boolean awakened) {
        double base = awakened ? 14.0 : 10.0;
        double coeff = awakened ? 0.68 : 0.58;
        return (float) (base + coeff * effectiveMana(manaSpent));
    }

    /** Exact visual/hitbox beam width scaled from unlimited mana spent (capped softly for readability). */
    public static float computeStaffBeamWidth(double manaSpent) {
        return (float) Math.min(1.65, 0.14 + Math.sqrt(Math.max(0.0, manaSpent)) * 0.065);
    }

    /** Exact unlimited-mana Scythe RMB 360° circular slash damage: monotonic with soft-cap above 250 mana. */
    public static float computeScytheCircleDamage(double manaSpent, boolean awakened) {
        double base = awakened ? 16.0 : 12.0;
        double coeff = awakened ? 0.78 : 0.68;
        return (float) (base + coeff * effectiveMana(manaSpent));
    }

    /** Exact Scythe 360° circular slash radius scaled from mana spent ({@code 3.5..7.5b}). */
    public static float computeScytheCircleRadius(double manaSpent) {
        return (float) Math.min(7.5, 3.5 + Math.sqrt(Math.max(0.0, manaSpent)) * 0.19);
    }

    /** Visual intensity tier (0=faint low, 1=sharp mid, 2=intense razor high) for Scythe 360° slash. */
    public static float computeScytheCircleIntensity(double manaSpent) {
        return (float) Math.min(1.0, 0.25 + Math.max(0.0, manaSpent) / 220.0);
    }

    /** Orbital protective ring Damage Reduction: {@code min(55%, 12% + 1.2% * orbitingSwords)}. */
    public static float computeRingDamageReduction(int orbitingSwords) {
        if (orbitingSwords <= 0) return 0.0F;
        return Math.min(MAX_RING_DR, 0.12F + 0.012F * orbitingSwords);
    }

    /** Projectile deflect charges granted by an active protective sword ring. */
    public static int computeRingDeflectCharges(int orbitingSwords) {
        return orbitingSwords > 0 ? Math.min(16, orbitingSwords / 2 + 1) : 0;
    }

    /** Minimum blades conjured from void when activating Ring with an empty arena. */
    public static int computeRecallRingCount(int arenaSwords) {
        return Math.min(MAX_RING_SWORDS, Math.max(6, arenaSwords));
    }

    /** Total mana refunded for recalling {@code swordCount} blades ({@code 4 mana/sword}). */
    public static double computeRecallRefund(int swordCount) {
        return Math.max(0, swordCount) * MANA_REFUND_PER_SWORD;
    }

    /** Distance from point {@code P} to segment {@code AB} in 3D for piercing beam / return sword cuts. */
    public static double distancePointToSegment(double px, double py, double pz,
                                                double ax, double ay, double az,
                                                double bx, double by, double bz) {
        double abx = bx - ax, aby = by - ay, abz = bz - az;
        double lenSq = abx * abx + aby * aby + abz * abz;
        if (lenSq < 1e-6) {
            double dx = px - ax, dy = py - ay, dz = pz - az;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        double t = ((px - ax) * abx + (py - ay) * aby + (pz - az) * abz) / lenSq;
        t = Math.max(0.0, Math.min(1.0, t));
        double cx = ax + abx * t, cy = ay + aby * t, cz = az + abz * t;
        double dx = px - cx, dy = py - cy, dz = pz - cz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
