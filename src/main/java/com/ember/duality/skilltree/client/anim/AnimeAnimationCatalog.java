package com.ember.duality.skilltree.client.anim;

import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.BonePose;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.BranchChoreography;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.Easing;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.FirstPersonKeyframe;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.HandPose;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.ThirdPersonKeyframe;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Authoritative catalog of 12 bespoke multi-phase anime skill choreographies for both
 * third-person full-body skeletal motion and first-person dual-hand cinematography.
 *
 * <p>Every branch features 7-9 authored keyframes spanning Stance/Wind-Up, Charge/Coil,
 * Compression, Explosive Climax Strike, Hit-Stop Impact Hold, Follow-Through, and Recovery.</p>
 */
public final class AnimeAnimationCatalog {

    public static final String BLACK_FLASH = "black_flash";
    public static final String HEAVENLY_FLASH = "heavenly_flash";
    public static final String HOLLOW_COLLAPSE = "hollow_collapse";
    public static final String GETSUGA_ECLIPSE = "getsuga_eclipse";
    public static final String SENBONZAKURA_BLOOM = "senbonzakura_bloom";
    public static final String RASENSHURIKEN_SPIRAL = "rasenshuriken_spiral";
    public static final String CHIDORI_RAIKIRI = "chidori_raikiri";
    public static final String SOLAR_JUDGMENT = "solar_judgment";
    public static final String CONQUEROR_WRATH = "conqueror_wrath";
    public static final String AZURE_LOTUS_DOMAIN = "azure_lotus_domain";
    public static final String EQUINOX_FURY_LOTUS = "equinox_fury_lotus";
    public static final String SOVEREIGN_ASTRAL_AVATAR = "sovereign_astral_avatar";

    // Equinox Staff-Scythe bespoke weapon choreographies (kept separate from the 12 skill-tree branches)
    public static final String SCYTHE_CIRCLE_SLASH = "scythe_circle_slash";
    public static final String SCYTHE_REAP_LMB = "scythe_reap_lmb";
    public static final String SCYTHE_REAP_LMB_2 = "scythe_reap_lmb_2";
    public static final String SCYTHE_REAP_LMB_3 = "scythe_reap_lmb_3";

    public static boolean isScytheLmb(String branchId) {
        return SCYTHE_REAP_LMB.equals(branchId)
                || SCYTHE_REAP_LMB_2.equals(branchId)
                || SCYTHE_REAP_LMB_3.equals(branchId);
    }

    public static String scytheLmbForStep(int comboStep) {
        return switch (Math.floorMod(comboStep, 3)) {
            case 1 -> SCYTHE_REAP_LMB_2;
            case 2 -> SCYTHE_REAP_LMB_3;
            default -> SCYTHE_REAP_LMB;
        };
    }
    public static final String STAFF_BEAM_CHARGE = "staff_beam_charge";
    public static final String STAFF_BEAM_FIRE = "staff_beam_fire";
    public static final String STAFF_SCYTHE_SHIFT = "staff_scythe_shift";

    public static final List<String> ALL_BRANCH_IDS = List.of(
            BLACK_FLASH,
            HEAVENLY_FLASH,
            HOLLOW_COLLAPSE,
            GETSUGA_ECLIPSE,
            SENBONZAKURA_BLOOM,
            RASENSHURIKEN_SPIRAL,
            CHIDORI_RAIKIRI,
            SOLAR_JUDGMENT,
            CONQUEROR_WRATH,
            AZURE_LOTUS_DOMAIN,
            EQUINOX_FURY_LOTUS,
            SOVEREIGN_ASTRAL_AVATAR);

    public static final List<String> WEAPON_CHOREOGRAPHY_IDS = List.of(
            SCYTHE_CIRCLE_SLASH,
            SCYTHE_REAP_LMB,
            SCYTHE_REAP_LMB_2,
            SCYTHE_REAP_LMB_3,
            STAFF_BEAM_CHARGE,
            STAFF_BEAM_FIRE,
            STAFF_SCYTHE_SHIFT);

    private static final Map<String, BranchChoreography> CATALOG;
    private static final Map<String, BranchChoreography> WEAPON_CATALOG;

    static {
        Map<String, BranchChoreography> map = new LinkedHashMap<>();
        register(map, buildBlackFlash());
        register(map, buildHeavenlyFlash());
        register(map, buildHollowCollapse());
        register(map, buildGetsugaEclipse());
        register(map, buildSenbonzakuraBloom());
        register(map, buildRasenshurikenSpiral());
        register(map, buildChidoriRaikiri());
        register(map, buildSolarJudgment());
        register(map, buildConquerorWrath());
        register(map, buildAzureLotusDomain());
        register(map, buildEquinoxFuryLotus());
        register(map, buildSovereignAstralAvatar());
        CATALOG = Collections.unmodifiableMap(map);

        Map<String, BranchChoreography> weaponMap = new LinkedHashMap<>();
        register(weaponMap, buildScytheCircleSlash());
        register(weaponMap, buildScytheReapLmb());
        register(weaponMap, buildScytheReapLmb2());
        register(weaponMap, buildScytheReapLmb3());
        register(weaponMap, buildStaffBeamCharge());
        register(weaponMap, buildStaffBeamFire());
        register(weaponMap, buildStaffScytheShift());
        WEAPON_CATALOG = Collections.unmodifiableMap(weaponMap);
    }

    private AnimeAnimationCatalog() {}

    private static void register(Map<String, BranchChoreography> map, BranchChoreography choreography) {
        map.put(choreography.branchId(), choreography);
    }

    public static BranchChoreography get(String branchId) {
        if (branchId == null) {
            return null;
        }
        BranchChoreography found = CATALOG.get(branchId);
        return found != null ? found : WEAPON_CATALOG.get(branchId);
    }

    public static boolean contains(String branchId) {
        return branchId != null && (CATALOG.containsKey(branchId) || WEAPON_CATALOG.containsKey(branchId));
    }

    public static Collection<BranchChoreography> all() {
        return CATALOG.values();
    }

    public static int size() {
        return CATALOG.size();
    }

    private static BonePose bp(float rxDeg, float ryDeg, float rzDeg) {
        return BonePose.deg(rxDeg, ryDeg, rzDeg);
    }

    private static BonePose bp(float rxDeg, float ryDeg, float rzDeg, float tx, float ty, float tz) {
        return BonePose.deg(rxDeg, ryDeg, rzDeg, tx, ty, tz);
    }

    private static HandPose hp(float tx, float ty, float tz, float rx, float ry, float rz) {
        return new HandPose(tx, ty, tz, rx, ry, rz);
    }

    // -------------------------------------------------------------------------
    // 1. BLACK FLASH (Yuji Itadori) — 34t, climax 19t
    // Stance + blue cursed flames -> deep coil + violent blue-to-crimson-black shift
    // -> explosive hip-whip straight punch -> hit-stop impact freeze -> heavy recovery
    // -------------------------------------------------------------------------
    private static BranchChoreography buildBlackFlash() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        4.0f, -12.0f, 2.0f, -0.02f, -2.0f, 10.0f,
                        bp(8.0f, 6.0f, 8.0f), bp(-24.0f, -10.0f, 4.0f),
                        bp(6.0f, 0.0f, 3.0f), bp(-8.0f, 0.0f, -3.0f),
                        0.04f, 0.20f),
                new ThirdPersonKeyframe(0.14f, Easing.EASE_OUT_CUBIC,
                        12.0f, -38.0f, 6.0f, -0.09f, -6.0f, 34.0f,
                        bp(36.0f, 24.0f, 22.0f, 0.0f, 0.4f, 1.2f),
                        bp(-78.0f, -34.0f, 18.0f, 0.0f, -0.3f, -1.0f),
                        bp(28.0f, 8.0f, 8.0f), bp(-26.0f, -6.0f, -6.0f),
                        0.22f, 0.65f),
                new ThirdPersonKeyframe(0.28f, Easing.EASE_IN_OUT_CUBIC,
                        16.0f, -50.0f, 10.0f, -0.12f, -8.0f, 46.0f,
                        bp(50.0f, 30.0f, 26.0f, 0.0f, 0.6f, 1.8f),
                        bp(-84.0f, -40.0f, 22.0f, 0.0f, -0.4f, -1.2f),
                        bp(34.0f, 10.0f, 10.0f), bp(-32.0f, -8.0f, -8.0f),
                        0.36f, 0.90f),
                new ThirdPersonKeyframe(0.44f, Easing.EASE_IN_CUBIC,
                        19.0f, -62.0f, 14.0f, -0.14f, -10.0f, 56.0f,
                        bp(60.0f, 36.0f, 30.0f, 0.4f, 0.8f, 2.2f),
                        bp(-88.0f, -44.0f, 24.0f, 0.0f, -0.4f, -1.4f),
                        bp(38.0f, 12.0f, 11.0f), bp(-36.0f, -10.0f, -9.0f),
                        0.48f, 1.12f),
                new ThirdPersonKeyframe(0.50f, Easing.EASE_OUT_CUBIC,
                        21.0f, -58.0f, 12.0f, -0.16f, -11.0f, 52.0f,
                        bp(56.0f, 32.0f, 28.0f, 0.4f, 0.8f, 2.0f),
                        bp(-82.0f, -38.0f, 20.0f),
                        bp(40.0f, 12.0f, 12.0f), bp(-38.0f, -10.0f, -10.0f),
                        0.58f, 1.30f),
                new ThirdPersonKeyframe(0.56f, Easing.SNAP_STRIKE,
                        24.0f, 44.0f, -8.0f, -0.08f, -14.0f, -38.0f,
                        bp(-96.0f, -14.0f, -6.0f, 0.0f, -0.6f, -2.6f),
                        bp(58.0f, -24.0f, -28.0f, 0.0f, 0.6f, 1.8f),
                        bp(-34.0f, -8.0f, 8.0f), bp(36.0f, 8.0f, -10.0f),
                        0.88f, 1.50f),
                new ThirdPersonKeyframe(0.68f, Easing.HIT_STOP,
                        25.0f, 46.0f, -9.0f, -0.09f, -14.0f, -40.0f,
                        bp(-94.0f, -16.0f, -8.0f, 0.0f, -0.6f, -2.4f),
                        bp(62.0f, -26.0f, -30.0f, 0.0f, 0.6f, 1.8f),
                        bp(-36.0f, -8.0f, 8.0f), bp(38.0f, 8.0f, -10.0f),
                        1.00f, 1.35f),
                new ThirdPersonKeyframe(0.84f, Easing.EASE_OUT_CUBIC,
                        10.0f, 20.0f, -3.0f, -0.04f, -4.0f, -16.0f,
                        bp(-46.0f, -8.0f, 4.0f), bp(24.0f, -8.0f, -10.0f),
                        bp(-14.0f, 0.0f, 3.0f), bp(16.0f, 0.0f, -4.0f),
                        0.92f, 0.45f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        hp(0.52f, -0.46f, -0.66f, 0.0f, 0.0f, 0.0f),
                        hp(-0.52f, -0.50f, -0.62f, 4.0f, 8.0f, -6.0f),
                        true, 0.0f, 0.0f, 0.0f, 0.04f, 0.20f),
                new FirstPersonKeyframe(0.14f, Easing.EASE_OUT_CUBIC,
                        hp(0.58f, -0.50f, -0.46f, -18.0f, -22.0f, 14.0f),
                        hp(-0.38f, -0.28f, -0.62f, 18.0f, 28.0f, -24.0f),
                        true, -1.6f, 1.2f, -2.5f, 0.22f, 0.68f),
                new FirstPersonKeyframe(0.28f, Easing.EASE_IN_OUT_CUBIC,
                        hp(0.62f, -0.52f, -0.38f, -26.0f, -30.0f, 20.0f),
                        hp(-0.34f, -0.24f, -0.66f, 22.0f, 34.0f, -28.0f),
                        true, -2.8f, 2.0f, -4.5f, 0.36f, 0.92f),
                new FirstPersonKeyframe(0.44f, Easing.EASE_IN_CUBIC,
                        hp(0.66f, -0.50f, -0.32f, -32.0f, -36.0f, 26.0f),
                        hp(-0.30f, -0.22f, -0.68f, 24.0f, 38.0f, -30.0f),
                        true, -3.5f, 2.6f, -6.0f, 0.48f, 1.15f),
                new FirstPersonKeyframe(0.50f, Easing.EASE_OUT_CUBIC,
                        hp(0.62f, -0.48f, -0.30f, -28.0f, -34.0f, 24.0f),
                        hp(-0.32f, -0.24f, -0.64f, 20.0f, 32.0f, -26.0f),
                        true, -3.2f, 2.2f, -7.0f, 0.58f, 1.32f),
                new FirstPersonKeyframe(0.56f, Easing.SNAP_STRIKE,
                        hp(0.06f, -0.14f, -1.04f, 14.0f, 16.0f, -12.0f),
                        hp(-0.82f, -0.62f, -0.34f, -34.0f, -22.0f, 24.0f),
                        true, 3.4f, -3.5f, 10.0f, 0.88f, 1.50f),
                new FirstPersonKeyframe(0.68f, Easing.HIT_STOP,
                        hp(0.04f, -0.15f, -1.06f, 16.0f, 18.0f, -14.0f),
                        hp(-0.84f, -0.64f, -0.32f, -36.0f, -24.0f, 26.0f),
                        true, 3.0f, -3.0f, 7.5f, 1.00f, 1.35f),
                new FirstPersonKeyframe(0.84f, Easing.EASE_OUT_CUBIC,
                        hp(0.32f, -0.34f, -0.82f, 6.0f, 8.0f, -4.0f),
                        hp(-0.64f, -0.54f, -0.52f, -8.0f, 2.0f, 4.0f),
                        true, 0.8f, -0.8f, 1.8f, 0.92f, 0.42f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(BLACK_FLASH, 34, 19, 0x1E88FF, 0xFF1744, true, tp, fp);
    }

    // -------------------------------------------------------------------------
    // 2. HEAVENLY FLASH (Toji Fushiguro) — 22t, climax 10t
    // Deep predatory crouch, low inverted weapon behind hip -> explosive upward/cross slash
    // -------------------------------------------------------------------------
    private static BranchChoreography buildHeavenlyFlash() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        8.0f, -10.0f, 2.0f, -0.05f, -6.0f, 8.0f,
                        bp(16.0f, 10.0f, 10.0f), bp(-18.0f, 6.0f, -8.0f),
                        bp(14.0f, 0.0f, 4.0f), bp(-12.0f, 0.0f, -4.0f),
                        0.05f, 0.25f),
                new ThirdPersonKeyframe(0.20f, Easing.EASE_IN_CUBIC,
                        28.0f, -44.0f, 12.0f, -0.22f, -22.0f, 38.0f,
                        bp(54.0f, 28.0f, 34.0f, 0.5f, 1.2f, 2.0f),
                        bp(-48.0f, -26.0f, -22.0f, 0.0f, 1.0f, -1.2f),
                        bp(42.0f, 12.0f, 14.0f), bp(-44.0f, -10.0f, -14.0f),
                        0.32f, 0.78f),
                new ThirdPersonKeyframe(0.36f, Easing.EASE_IN_OUT_CUBIC,
                        32.0f, -54.0f, 15.0f, -0.25f, -26.0f, 46.0f,
                        bp(66.0f, 34.0f, 40.0f, 0.6f, 1.4f, 2.4f),
                        bp(-54.0f, -30.0f, -26.0f),
                        bp(48.0f, 14.0f, 16.0f), bp(-48.0f, -12.0f, -16.0f),
                        0.50f, 1.05f),
                new ThirdPersonKeyframe(0.46f, Easing.SNAP_STRIKE,
                        -6.0f, 58.0f, -14.0f, 0.04f, 8.0f, -48.0f,
                        bp(-134.0f, -42.0f, -34.0f, 0.0f, -1.2f, -2.2f),
                        bp(44.0f, -18.0f, -36.0f),
                        bp(-34.0f, -10.0f, 10.0f), bp(38.0f, 10.0f, -12.0f),
                        0.88f, 1.45f),
                new ThirdPersonKeyframe(0.62f, Easing.HIT_STOP,
                        -2.0f, 64.0f, -15.0f, 0.02f, 6.0f, -52.0f,
                        bp(-126.0f, -48.0f, -38.0f, 0.0f, -1.0f, -2.0f),
                        bp(48.0f, -20.0f, -38.0f),
                        bp(-30.0f, -8.0f, 8.0f), bp(34.0f, 8.0f, -10.0f),
                        1.00f, 1.20f),
                new ThirdPersonKeyframe(0.82f, Easing.EASE_OUT_CUBIC,
                        14.0f, 22.0f, -4.0f, -0.10f, -10.0f, -18.0f,
                        bp(-48.0f, -14.0f, -8.0f), bp(16.0f, -6.0f, -12.0f),
                        bp(-12.0f, 0.0f, 4.0f), bp(18.0f, 0.0f, -4.0f),
                        0.72f, 0.40f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.05f, 0.25f),
                new FirstPersonKeyframe(0.20f, Easing.EASE_IN_CUBIC,
                        hp(0.68f, -0.66f, -0.44f, -46.0f, -36.0f, 48.0f),
                        hp(-0.42f, -0.52f, -0.74f, 18.0f, 26.0f, -20.0f),
                        false, -5.2f, 4.0f, -5.5f, 0.32f, 0.80f),
                new FirstPersonKeyframe(0.36f, Easing.EASE_IN_OUT_CUBIC,
                        hp(0.74f, -0.72f, -0.36f, -58.0f, -44.0f, 62.0f),
                        hp(-0.38f, -0.54f, -0.78f, 22.0f, 32.0f, -26.0f),
                        false, -6.5f, 5.2f, -7.0f, 0.50f, 1.08f),
                new FirstPersonKeyframe(0.46f, Easing.SNAP_STRIKE,
                        hp(-0.34f, 0.16f, -0.92f, 44.0f, 52.0f, -68.0f),
                        hp(-0.78f, -0.66f, -0.36f, -28.0f, -18.0f, 18.0f),
                        false, 7.5f, -5.0f, 11.5f, 0.88f, 1.45f),
                new FirstPersonKeyframe(0.62f, Easing.HIT_STOP,
                        hp(-0.38f, 0.18f, -0.90f, 46.0f, 56.0f, -72.0f),
                        hp(-0.80f, -0.68f, -0.34f, -30.0f, -20.0f, 20.0f),
                        false, 6.4f, -4.2f, 8.5f, 1.00f, 1.20f),
                new FirstPersonKeyframe(0.82f, Easing.EASE_OUT_CUBIC,
                        hp(0.18f, -0.26f, -0.78f, 12.0f, 14.0f, -18.0f),
                        hp(-0.62f, -0.58f, -0.54f, -6.0f, 2.0f, 2.0f),
                        false, 1.8f, -1.0f, 2.0f, 0.72f, 0.35f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(HEAVENLY_FLASH, 22, 10, 0x6A1B9A, 0xE040FB, false, tp, fp);
    }

    // -------------------------------------------------------------------------
    // 3. HOLLOW COLLAPSE (Gojo Satoru) — 40t, climax 27t
    // Arms wide (Azure cyan left + Reversal crimson right) -> inward fusion into violet-gold
    // singularity -> poised flick release thrust forward with massive FOV kick
    // -------------------------------------------------------------------------
    private static BranchChoreography buildHollowCollapse() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        -2.0f, 0.0f, 0.0f, 0.02f, 0.0f, 0.0f,
                        bp(-12.0f, 0.0f, 24.0f), bp(-12.0f, 0.0f, -24.0f),
                        bp(4.0f, 0.0f, 4.0f), bp(-4.0f, 0.0f, -4.0f),
                        0.05f, 0.25f),
                new ThirdPersonKeyframe(0.18f, Easing.EASE_OUT_CUBIC,
                        -6.0f, -6.0f, 0.0f, 0.08f, -4.0f, 6.0f,
                        bp(-14.0f, 12.0f, 84.0f, -0.5f, -0.4f, 0.0f),
                        bp(-14.0f, -12.0f, -84.0f, 0.5f, -0.4f, 0.0f),
                        bp(10.0f, 0.0f, 8.0f), bp(-8.0f, 0.0f, -8.0f),
                        0.26f, 0.85f),
                new ThirdPersonKeyframe(0.36f, Easing.EASE_IN_OUT_CUBIC,
                        -8.0f, 0.0f, 0.0f, 0.11f, -4.0f, 0.0f,
                        bp(-42.0f, -12.0f, 52.0f, -0.3f, -0.4f, -0.6f),
                        bp(-42.0f, 12.0f, -52.0f, 0.3f, -0.4f, -0.6f),
                        bp(12.0f, 0.0f, 6.0f), bp(-10.0f, 0.0f, -6.0f),
                        0.44f, 1.05f),
                new ThirdPersonKeyframe(0.52f, Easing.EASE_IN_CUBIC,
                        4.0f, 0.0f, 0.0f, 0.10f, 4.0f, 0.0f,
                        bp(-78.0f, -34.0f, -10.0f, 0.6f, -0.2f, -1.6f),
                        bp(-78.0f, 34.0f, 10.0f, -0.6f, -0.2f, -1.6f),
                        bp(14.0f, 0.0f, 5.0f), bp(-12.0f, 0.0f, -5.0f),
                        0.60f, 1.32f),
                new ThirdPersonKeyframe(0.62f, Easing.EASE_OUT_CUBIC,
                        -4.0f, -24.0f, 5.0f, 0.12f, -2.0f, 22.0f,
                        bp(-94.0f, 12.0f, 12.0f, 0.0f, -0.4f, -0.8f),
                        bp(18.0f, -14.0f, -26.0f),
                        bp(18.0f, 4.0f, 6.0f), bp(-16.0f, -4.0f, -6.0f),
                        0.72f, 1.38f),
                new ThirdPersonKeyframe(0.68f, Easing.SNAP_STRIKE,
                        12.0f, 34.0f, -6.0f, 0.06f, -8.0f, -30.0f,
                        bp(-94.0f, -10.0f, -4.0f, 0.0f, -0.4f, -2.4f),
                        bp(38.0f, -22.0f, -34.0f),
                        bp(-20.0f, -6.0f, 8.0f), bp(24.0f, 6.0f, -8.0f),
                        0.92f, 1.55f),
                new ThirdPersonKeyframe(0.80f, Easing.HIT_STOP,
                        10.0f, 32.0f, -5.0f, 0.04f, -6.0f, -28.0f,
                        bp(-90.0f, -10.0f, -4.0f, 0.0f, -0.4f, -2.2f),
                        bp(36.0f, -20.0f, -30.0f),
                        bp(-16.0f, -4.0f, 6.0f), bp(20.0f, 4.0f, -6.0f),
                        1.00f, 1.25f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.05f, 0.25f),
                new FirstPersonKeyframe(0.18f, Easing.EASE_OUT_CUBIC,
                        hp(0.76f, -0.24f, -0.68f, 12.0f, -28.0f, 24.0f),
                        hp(-0.76f, -0.24f, -0.68f, 12.0f, 28.0f, -24.0f),
                        true, 0.0f, -1.5f, -3.0f, 0.26f, 0.88f),
                new FirstPersonKeyframe(0.36f, Easing.EASE_IN_OUT_CUBIC,
                        hp(0.46f, -0.22f, -0.76f, 16.0f, -12.0f, 12.0f),
                        hp(-0.46f, -0.22f, -0.76f, 16.0f, 12.0f, -12.0f),
                        true, 0.0f, -1.0f, -5.0f, 0.44f, 1.10f),
                new FirstPersonKeyframe(0.52f, Easing.EASE_IN_CUBIC,
                        hp(0.20f, -0.20f, -0.82f, 20.0f, 14.0f, -8.0f),
                        hp(-0.20f, -0.20f, -0.82f, 20.0f, -14.0f, 8.0f),
                        true, 0.0f, 0.6f, -7.5f, 0.60f, 1.35f),
                new FirstPersonKeyframe(0.62f, Easing.EASE_OUT_CUBIC,
                        hp(0.30f, -0.18f, -0.58f, 24.0f, -8.0f, 8.0f),
                        hp(-0.72f, -0.58f, -0.44f, -18.0f, -14.0f, 16.0f),
                        true, -2.0f, -1.5f, -8.0f, 0.72f, 1.40f),
                new FirstPersonKeyframe(0.68f, Easing.SNAP_STRIKE,
                        hp(0.08f, -0.14f, -1.08f, 10.0f, 8.0f, -6.0f),
                        hp(-0.84f, -0.66f, -0.34f, -26.0f, -20.0f, 22.0f),
                        true, 2.5f, -4.0f, 11.5f, 0.92f, 1.55f),
                new FirstPersonKeyframe(0.80f, Easing.HIT_STOP,
                        hp(0.08f, -0.14f, -1.04f, 12.0f, 8.0f, -6.0f),
                        hp(-0.80f, -0.64f, -0.38f, -24.0f, -18.0f, 20.0f),
                        true, 1.8f, -3.2f, 8.0f, 1.00f, 1.20f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(HOLLOW_COLLAPSE, 40, 27, 0x00E5FF, 0xD500F9, true, tp, fp);
    }

    // -------------------------------------------------------------------------
    // 4. GETSUGA ECLIPSE (Ichigo Kurosaki) — 30t, climax 17t
    // Two-handed greatsword hoist high behind right shoulder -> explosive diagonal cleave
    // -------------------------------------------------------------------------
    private static BranchChoreography buildGetsugaEclipse() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        -4.0f, -14.0f, 2.0f, -0.02f, 2.0f, 12.0f,
                        bp(-42.0f, 12.0f, 12.0f), bp(-36.0f, 18.0f, 12.0f),
                        bp(8.0f, 0.0f, 4.0f), bp(-8.0f, 0.0f, -4.0f),
                        0.06f, 0.28f),
                new ThirdPersonKeyframe(0.24f, Easing.EASE_OUT_CUBIC,
                        -12.0f, -42.0f, 8.0f, -0.06f, 10.0f, 36.0f,
                        bp(-138.0f, 20.0f, 22.0f, 0.4f, -1.0f, 0.8f),
                        bp(-112.0f, 42.0f, 30.0f, -1.0f, -0.8f, -0.6f),
                        bp(24.0f, 8.0f, 10.0f), bp(-24.0f, -8.0f, -8.0f),
                        0.32f, 0.82f),
                new ThirdPersonKeyframe(0.46f, Easing.EASE_IN_CUBIC,
                        -16.0f, -54.0f, 12.0f, -0.09f, 14.0f, 48.0f,
                        bp(-160.0f, 24.0f, 26.0f, 0.6f, -1.2f, 1.4f),
                        bp(-126.0f, 48.0f, 36.0f, -1.2f, -1.0f, -0.8f),
                        bp(32.0f, 10.0f, 12.0f), bp(-30.0f, -10.0f, -10.0f),
                        0.55f, 1.18f),
                new ThirdPersonKeyframe(0.57f, Easing.SNAP_STRIKE,
                        28.0f, 56.0f, -12.0f, -0.14f, -18.0f, -46.0f,
                        bp(-22.0f, -48.0f, -30.0f, -0.8f, 0.6f, -2.0f),
                        bp(-16.0f, -34.0f, 22.0f, 0.6f, 0.8f, -1.4f),
                        bp(-36.0f, -10.0f, 10.0f), bp(38.0f, 10.0f, -12.0f),
                        0.90f, 1.50f),
                new ThirdPersonKeyframe(0.70f, Easing.HIT_STOP,
                        30.0f, 60.0f, -13.0f, -0.15f, -20.0f, -50.0f,
                        bp(-18.0f, -52.0f, -34.0f, -0.8f, 0.8f, -1.8f),
                        bp(-12.0f, -38.0f, 24.0f),
                        bp(-38.0f, -10.0f, 10.0f), bp(40.0f, 10.0f, -12.0f),
                        1.00f, 1.25f),
                new ThirdPersonKeyframe(0.86f, Easing.EASE_OUT_CUBIC,
                        12.0f, 22.0f, -4.0f, -0.05f, -6.0f, -18.0f,
                        bp(-34.0f, -16.0f, -10.0f), bp(-22.0f, -8.0f, 6.0f),
                        bp(-14.0f, 0.0f, 4.0f), bp(16.0f, 0.0f, -4.0f),
                        0.76f, 0.42f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.06f, 0.28f),
                new FirstPersonKeyframe(0.24f, Easing.EASE_OUT_CUBIC,
                        hp(0.62f, 0.14f, -0.54f, 46.0f, -24.0f, -34.0f),
                        hp(0.22f, -0.18f, -0.58f, 34.0f, -40.0f, -24.0f),
                        false, -3.5f, -3.8f, -4.0f, 0.32f, 0.85f),
                new FirstPersonKeyframe(0.46f, Easing.EASE_IN_CUBIC,
                        hp(0.70f, 0.24f, -0.46f, 58.0f, -34.0f, -44.0f),
                        hp(0.28f, -0.10f, -0.50f, 44.0f, -48.0f, -30.0f),
                        false, -4.8f, -5.0f, -6.5f, 0.55f, 1.20f),
                new FirstPersonKeyframe(0.57f, Easing.SNAP_STRIKE,
                        hp(-0.36f, -0.54f, -0.92f, -54.0f, 48.0f, 64.0f),
                        hp(-0.56f, -0.62f, -0.76f, -42.0f, 32.0f, 40.0f),
                        false, 6.2f, 5.4f, 10.5f, 0.90f, 1.50f),
                new FirstPersonKeyframe(0.70f, Easing.HIT_STOP,
                        hp(-0.40f, -0.58f, -0.90f, -58.0f, 52.0f, 68.0f),
                        hp(-0.60f, -0.64f, -0.72f, -46.0f, 36.0f, 42.0f),
                        false, 5.2f, 4.6f, 7.8f, 1.00f, 1.25f),
                new FirstPersonKeyframe(0.86f, Easing.EASE_OUT_CUBIC,
                        hp(0.16f, -0.48f, -0.76f, -18.0f, 16.0f, 18.0f),
                        hp(-0.54f, -0.58f, -0.62f, -8.0f, 8.0f, 6.0f),
                        false, 1.4f, 1.2f, 1.8f, 0.76f, 0.38f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(GETSUGA_ECLIPSE, 30, 17, 0xD50000, 0x14060A, false, tp, fp);
    }

    // -------------------------------------------------------------------------
    // 5. SENBONZAKURA BLOOM (Byakuya Kuchiki) — 36t, climax 18t
    // Regal upright posture, blade vertical point-down -> silent release into petal vortex
    // -> graceful conductor sweep of bare palm forward
    // -------------------------------------------------------------------------
    private static BranchChoreography buildSenbonzakuraBloom() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        -2.0f, 0.0f, 0.0f, 0.0f, 2.0f, 0.0f,
                        bp(-34.0f, -10.0f, 4.0f), bp(-10.0f, 8.0f, -4.0f),
                        bp(4.0f, 0.0f, 2.0f), bp(-4.0f, 0.0f, -2.0f),
                        0.06f, 0.25f),
                new ThirdPersonKeyframe(0.22f, Easing.EASE_OUT_CUBIC,
                        -4.0f, -8.0f, 0.0f, 0.02f, 6.0f, 8.0f,
                        bp(-108.0f, -26.0f, 6.0f, 0.4f, -0.4f, -1.2f),
                        bp(-22.0f, 18.0f, -6.0f),
                        bp(6.0f, 0.0f, 3.0f), bp(-6.0f, 0.0f, -3.0f),
                        0.28f, 0.72f),
                new ThirdPersonKeyframe(0.38f, Easing.EASE_IN_OUT_CUBIC,
                        -3.0f, -16.0f, 2.0f, 0.01f, 8.0f, 16.0f,
                        bp(-76.0f, -32.0f, 18.0f, 0.4f, 0.2f, -1.0f),
                        bp(-18.0f, 14.0f, -8.0f),
                        bp(8.0f, 2.0f, 4.0f), bp(-8.0f, -2.0f, -4.0f),
                        0.50f, 1.08f),
                new ThirdPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        4.0f, 36.0f, -4.0f, 0.02f, -2.0f, -32.0f,
                        bp(-82.0f, 42.0f, 52.0f, -0.6f, -0.4f, -1.6f),
                        bp(14.0f, -12.0f, -18.0f),
                        bp(-12.0f, -4.0f, 5.0f), bp(14.0f, 4.0f, -5.0f),
                        0.86f, 1.42f),
                new ThirdPersonKeyframe(0.66f, Easing.HIT_STOP,
                        5.0f, 40.0f, -4.0f, 0.02f, -2.0f, -34.0f,
                        bp(-78.0f, 48.0f, 56.0f, -0.6f, -0.4f, -1.6f),
                        bp(16.0f, -14.0f, -20.0f),
                        bp(-12.0f, -4.0f, 5.0f), bp(14.0f, 4.0f, -5.0f),
                        1.00f, 1.25f),
                new ThirdPersonKeyframe(0.84f, Easing.EASE_OUT_CUBIC,
                        1.0f, 14.0f, -1.0f, 0.0f, 0.0f, -12.0f,
                        bp(-34.0f, 16.0f, 18.0f), bp(4.0f, -4.0f, -6.0f),
                        bp(-4.0f, 0.0f, 2.0f), bp(6.0f, 0.0f, -2.0f),
                        0.84f, 0.50f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.06f, 0.25f),
                new FirstPersonKeyframe(0.22f, Easing.EASE_OUT_CUBIC,
                        hp(0.14f, -0.14f, -0.78f, -86.0f, 8.0f, 14.0f),
                        hp(-0.60f, -0.56f, -0.62f, 4.0f, 10.0f, -8.0f),
                        false, 0.0f, 1.2f, -3.5f, 0.28f, 0.78f),
                new FirstPersonKeyframe(0.38f, Easing.EASE_IN_OUT_CUBIC,
                        hp(0.04f, -0.34f, -0.76f, -28.0f, 26.0f, -16.0f),
                        hp(-0.62f, -0.58f, -0.60f, 4.0f, 8.0f, -8.0f),
                        true, -1.5f, 2.0f, -4.5f, 0.50f, 1.12f),
                new FirstPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        hp(0.68f, -0.14f, -0.88f, 18.0f, -48.0f, -36.0f),
                        hp(-0.72f, -0.60f, -0.52f, -8.0f, -8.0f, 6.0f),
                        true, 3.2f, -2.0f, 7.5f, 0.86f, 1.42f),
                new FirstPersonKeyframe(0.66f, Easing.HIT_STOP,
                        hp(0.72f, -0.12f, -0.86f, 20.0f, -52.0f, -38.0f),
                        hp(-0.74f, -0.62f, -0.50f, -10.0f, -10.0f, 8.0f),
                        true, 2.6f, -1.6f, 5.5f, 1.00f, 1.22f),
                new FirstPersonKeyframe(0.84f, Easing.EASE_OUT_CUBIC,
                        hp(0.58f, -0.34f, -0.74f, 8.0f, -18.0f, -10.0f),
                        hp(-0.62f, -0.58f, -0.60f, 0.0f, 4.0f, -4.0f),
                        true, 0.6f, -0.4f, 1.2f, 0.84f, 0.45f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(SENBONZAKURA_BLOOM, 36, 18, 0xFFB7D5, 0xFF69B4, false, tp, fp);
    }

    // -------------------------------------------------------------------------
    // 6. RASENSHURIKEN SPIRAL (Naruto Uzumaki) — 38t, climax 25t
    // Braced crouch kneading chakra with orbiting left hand -> hoist howling 4-blade
    // shuriken high overhead -> full-body baseball-pitcher whip throw forward
    // -------------------------------------------------------------------------
    private static BranchChoreography buildRasenshurikenSpiral() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        8.0f, -8.0f, 2.0f, -0.05f, -4.0f, 8.0f,
                        bp(-42.0f, -12.0f, 8.0f), bp(-44.0f, 16.0f, -8.0f),
                        bp(12.0f, 0.0f, 6.0f), bp(-12.0f, 0.0f, -6.0f),
                        0.05f, 0.28f),
                new ThirdPersonKeyframe(0.18f, Easing.EASE_OUT_CUBIC,
                        14.0f, -18.0f, 4.0f, -0.13f, -8.0f, 16.0f,
                        bp(-66.0f, -20.0f, 10.0f, 0.4f, 0.2f, -1.2f),
                        bp(-86.0f, 36.0f, 16.0f, -0.8f, -0.6f, -1.4f),
                        bp(24.0f, 6.0f, 10.0f), bp(-24.0f, -6.0f, -10.0f),
                        0.28f, 0.78f),
                new ThirdPersonKeyframe(0.34f, Easing.EASE_IN_OUT_CUBIC,
                        16.0f, -26.0f, 6.0f, -0.15f, -10.0f, 24.0f,
                        bp(-70.0f, -16.0f, 14.0f, 0.4f, 0.2f, -1.2f),
                        bp(-64.0f, 48.0f, 28.0f, -1.0f, 0.4f, -1.6f),
                        bp(28.0f, 8.0f, 12.0f), bp(-26.0f, -8.0f, -12.0f),
                        0.48f, 1.05f),
                new ThirdPersonKeyframe(0.52f, Easing.EASE_OUT_BACK,
                        -14.0f, -48.0f, 10.0f, -0.06f, 6.0f, 44.0f,
                        bp(-172.0f, 18.0f, 24.0f, 0.4f, -1.4f, 0.6f),
                        bp(-86.0f, -22.0f, -18.0f, 0.0f, -0.2f, -1.4f),
                        bp(34.0f, 10.0f, 12.0f), bp(-32.0f, -10.0f, -10.0f),
                        0.72f, 1.35f),
                new ThirdPersonKeyframe(0.66f, Easing.SNAP_STRIKE,
                        26.0f, 50.0f, -10.0f, -0.12f, -16.0f, -42.0f,
                        bp(-78.0f, -26.0f, -14.0f, 0.0f, -0.4f, -2.4f),
                        bp(52.0f, -24.0f, -34.0f),
                        bp(-34.0f, -8.0f, 10.0f), bp(38.0f, 8.0f, -12.0f),
                        0.95f, 1.50f),
                new ThirdPersonKeyframe(0.78f, Easing.HIT_STOP,
                        24.0f, 52.0f, -10.0f, -0.11f, -14.0f, -44.0f,
                        bp(-72.0f, -30.0f, -16.0f, 0.0f, -0.2f, -2.0f),
                        bp(56.0f, -26.0f, -36.0f),
                        bp(-30.0f, -6.0f, 8.0f), bp(34.0f, 6.0f, -10.0f),
                        1.00f, 1.05f),
                new ThirdPersonKeyframe(0.90f, Easing.EASE_OUT_CUBIC,
                        10.0f, 18.0f, -3.0f, -0.04f, -4.0f, -14.0f,
                        bp(-32.0f, -10.0f, -4.0f), bp(18.0f, -8.0f, -12.0f),
                        bp(-12.0f, 0.0f, 3.0f), bp(14.0f, 0.0f, -4.0f),
                        0.60f, 0.30f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.05f, 0.28f),
                new FirstPersonKeyframe(0.18f, Easing.EASE_OUT_CUBIC,
                        hp(0.24f, -0.34f, -0.74f, -24.0f, 18.0f, 14.0f),
                        hp(0.02f, -0.14f, -0.72f, 36.0f, -34.0f, -32.0f),
                        true, -1.2f, 1.4f, -3.0f, 0.28f, 0.82f),
                new FirstPersonKeyframe(0.34f, Easing.EASE_IN_OUT_CUBIC,
                        hp(0.26f, -0.32f, -0.74f, -28.0f, 14.0f, 16.0f),
                        hp(0.10f, -0.44f, -0.78f, -12.0f, -42.0f, 28.0f),
                        true, -2.0f, 1.8f, -4.8f, 0.48f, 1.08f),
                new FirstPersonKeyframe(0.52f, Easing.EASE_OUT_BACK,
                        hp(0.46f, 0.24f, -0.58f, 44.0f, -22.0f, -18.0f),
                        hp(-0.34f, -0.24f, -0.78f, 12.0f, 20.0f, -12.0f),
                        true, -3.6f, -3.8f, -6.5f, 0.72f, 1.38f),
                new FirstPersonKeyframe(0.66f, Easing.SNAP_STRIKE,
                        hp(0.02f, -0.12f, -1.04f, -18.0f, 22.0f, 18.0f),
                        hp(-0.82f, -0.62f, -0.34f, -32.0f, -20.0f, 22.0f),
                        true, 4.0f, 3.6f, 10.0f, 0.95f, 1.50f),
                new FirstPersonKeyframe(0.78f, Easing.HIT_STOP,
                        hp(-0.04f, -0.18f, -1.00f, -22.0f, 26.0f, 20.0f),
                        hp(-0.84f, -0.64f, -0.32f, -34.0f, -22.0f, 24.0f),
                        true, 3.2f, 2.8f, 7.2f, 1.00f, 1.00f),
                new FirstPersonKeyframe(0.90f, Easing.EASE_OUT_CUBIC,
                        hp(0.28f, -0.36f, -0.80f, -6.0f, 8.0f, 6.0f),
                        hp(-0.66f, -0.58f, -0.50f, -10.0f, 2.0f, 4.0f),
                        true, 0.8f, 0.8f, 1.8f, 0.60f, 0.28f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(RASENSHURIKEN_SPIRAL, 38, 25, 0x64F4FF, 0xE0FFFF, true, tp, fp);
    }

    // -------------------------------------------------------------------------
    // 7. CHIDORI / RAIKIRI (Sasuke / Kakashi) — 32t, climax 19t
    // Deep assassin crouch, right arm tucked low screaming with lightning while left hand
    // grips right wrist to stabilize -> violent full-body spear-hand lunge forward
    // -------------------------------------------------------------------------
    private static BranchChoreography buildChidoriRaikiri() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        10.0f, -12.0f, 3.0f, -0.06f, -8.0f, 10.0f,
                        bp(10.0f, 8.0f, 10.0f), bp(-18.0f, 18.0f, 14.0f),
                        bp(16.0f, 0.0f, 6.0f), bp(-16.0f, 0.0f, -6.0f),
                        0.08f, 0.35f),
                new ThirdPersonKeyframe(0.24f, Easing.EASE_OUT_CUBIC,
                        22.0f, -36.0f, 8.0f, -0.20f, -18.0f, 32.0f,
                        bp(20.0f, 14.0f, 18.0f, 0.6f, 0.8f, 1.0f),
                        bp(-40.0f, 44.0f, 38.0f, -1.6f, 1.2f, -0.6f),
                        bp(36.0f, 10.0f, 12.0f), bp(-38.0f, -10.0f, -12.0f),
                        0.38f, 0.96f),
                new ThirdPersonKeyframe(0.48f, Easing.EASE_IN_CUBIC,
                        28.0f, -48.0f, 12.0f, -0.24f, -24.0f, 44.0f,
                        bp(30.0f, 22.0f, 24.0f, 0.8f, 1.0f, 1.6f),
                        bp(-44.0f, 50.0f, 44.0f, -1.8f, 1.4f, -0.4f),
                        bp(44.0f, 12.0f, 14.0f), bp(-46.0f, -12.0f, -14.0f),
                        0.64f, 1.32f),
                new ThirdPersonKeyframe(0.59f, Easing.SNAP_STRIKE,
                        34.0f, 38.0f, -10.0f, -0.14f, -26.0f, -34.0f,
                        bp(-98.0f, -10.0f, -4.0f, 0.0f, -0.4f, -2.8f),
                        bp(58.0f, -26.0f, -28.0f, 0.0f, 0.6f, 1.6f),
                        bp(-40.0f, -10.0f, 10.0f), bp(44.0f, 10.0f, -12.0f),
                        0.95f, 1.55f),
                new ThirdPersonKeyframe(0.72f, Easing.HIT_STOP,
                        34.0f, 40.0f, -10.0f, -0.14f, -26.0f, -36.0f,
                        bp(-96.0f, -12.0f, -4.0f, 0.0f, -0.4f, -2.6f),
                        bp(62.0f, -28.0f, -30.0f),
                        bp(-42.0f, -10.0f, 10.0f), bp(46.0f, 10.0f, -12.0f),
                        1.00f, 1.30f),
                new ThirdPersonKeyframe(0.86f, Easing.EASE_OUT_CUBIC,
                        14.0f, 16.0f, -3.0f, -0.06f, -10.0f, -14.0f,
                        bp(-44.0f, -6.0f, 2.0f), bp(24.0f, -8.0f, -10.0f),
                        bp(-16.0f, 0.0f, 4.0f), bp(20.0f, 0.0f, -4.0f),
                        0.72f, 0.45f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.08f, 0.35f),
                new FirstPersonKeyframe(0.24f, Easing.EASE_OUT_CUBIC,
                        hp(0.50f, -0.58f, -0.52f, -16.0f, -18.0f, 18.0f),
                        hp(0.24f, -0.60f, -0.44f, -10.0f, -42.0f, -24.0f),
                        true, -2.4f, 2.8f, -4.5f, 0.38f, 1.00f),
                new FirstPersonKeyframe(0.48f, Easing.EASE_IN_CUBIC,
                        hp(0.56f, -0.62f, -0.42f, -24.0f, -26.0f, 24.0f),
                        hp(0.30f, -0.64f, -0.36f, -16.0f, -48.0f, -28.0f),
                        true, -3.6f, 3.8f, -7.5f, 0.64f, 1.35f),
                new FirstPersonKeyframe(0.59f, Easing.SNAP_STRIKE,
                        hp(0.04f, -0.10f, -1.08f, 8.0f, 12.0f, -6.0f),
                        hp(-0.84f, -0.66f, -0.32f, -34.0f, -24.0f, 26.0f),
                        true, 3.8f, -3.4f, 11.5f, 0.95f, 1.55f),
                new FirstPersonKeyframe(0.72f, Easing.HIT_STOP,
                        hp(0.02f, -0.12f, -1.10f, 10.0f, 14.0f, -8.0f),
                        hp(-0.86f, -0.68f, -0.30f, -36.0f, -26.0f, 28.0f),
                        true, 3.0f, -2.8f, 8.5f, 1.00f, 1.30f),
                new FirstPersonKeyframe(0.86f, Easing.EASE_OUT_CUBIC,
                        hp(0.30f, -0.32f, -0.82f, 4.0f, 6.0f, -2.0f),
                        hp(-0.66f, -0.58f, -0.50f, -10.0f, 2.0f, 4.0f),
                        true, 0.8f, -0.8f, 2.0f, 0.72f, 0.42f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(CHIDORI_RAIKIRI, 32, 19, 0xE0F7FF, 0x29B6F6, true, tp, fp);
    }

    // -------------------------------------------------------------------------
    // 8. SOLAR JUDGMENT (Yoriichi / Vergil) — 34t, climax 15t
    // Low iaido hip-sheath coil -> blazing 360 -> 720 triple-spin torso yaw with golden
    // solar flame ribbons -> dead-sharp crouch stop & crisp sheath snap
    // -------------------------------------------------------------------------
    private static BranchChoreography buildSolarJudgment() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        10.0f, -14.0f, 2.0f, -0.06f, -8.0f, 12.0f,
                        bp(-24.0f, -24.0f, -12.0f), bp(-20.0f, 16.0f, 8.0f),
                        bp(14.0f, 0.0f, 5.0f), bp(-14.0f, 0.0f, -5.0f),
                        0.06f, 0.28f),
                new ThirdPersonKeyframe(0.18f, Easing.EASE_IN_CUBIC,
                        22.0f, -34.0f, 6.0f, -0.18f, -16.0f, 30.0f,
                        bp(-46.0f, -48.0f, -24.0f, -1.2f, 0.6f, -0.8f),
                        bp(-34.0f, 26.0f, 16.0f, 0.4f, 0.8f, -0.4f),
                        bp(34.0f, 10.0f, 12.0f), bp(-34.0f, -10.0f, -12.0f),
                        0.28f, 0.85f),
                new ThirdPersonKeyframe(0.32f, Easing.EASE_IN_OUT_CUBIC,
                        14.0f, 180.0f, -10.0f, -0.10f, -8.0f, 0.0f,
                        bp(-82.0f, 26.0f, 68.0f, 0.0f, -0.4f, -1.6f),
                        bp(28.0f, -18.0f, -34.0f),
                        bp(-24.0f, 0.0f, 10.0f), bp(24.0f, 0.0f, -10.0f),
                        0.58f, 1.32f),
                new ThirdPersonKeyframe(0.45f, Easing.SNAP_STRIKE,
                        10.0f, 540.0f, -12.0f, -0.06f, -6.0f, 0.0f,
                        bp(-86.0f, 34.0f, 76.0f, 0.0f, -0.4f, -2.0f),
                        bp(36.0f, -22.0f, -42.0f),
                        bp(-28.0f, 0.0f, 12.0f), bp(28.0f, 0.0f, -12.0f),
                        0.90f, 1.55f),
                new ThirdPersonKeyframe(0.58f, Easing.EASE_OUT_CUBIC,
                        22.0f, 720.0f, -4.0f, -0.20f, -16.0f, 0.0f,
                        bp(-68.0f, 44.0f, 54.0f, 0.0f, 0.2f, -1.4f),
                        bp(-32.0f, 24.0f, 14.0f),
                        bp(36.0f, 8.0f, 12.0f), bp(-36.0f, -8.0f, -12.0f),
                        1.00f, 1.25f),
                new ThirdPersonKeyframe(0.72f, Easing.HIT_STOP,
                        22.0f, 720.0f, -4.0f, -0.20f, -16.0f, 0.0f,
                        bp(-64.0f, 46.0f, 56.0f),
                        bp(-34.0f, 26.0f, 16.0f),
                        bp(36.0f, 8.0f, 12.0f), bp(-36.0f, -8.0f, -12.0f),
                        0.88f, 0.90f),
                new ThirdPersonKeyframe(0.86f, Easing.EASE_OUT_BACK,
                        12.0f, 720.0f, 0.0f, -0.10f, -6.0f, 0.0f,
                        bp(-44.0f, -44.0f, -22.0f, -1.0f, 0.4f, -0.6f),
                        bp(-30.0f, 24.0f, 14.0f),
                        bp(16.0f, 4.0f, 6.0f), bp(-16.0f, -4.0f, -6.0f),
                        0.45f, 0.35f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 720.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.06f, 0.28f),
                new FirstPersonKeyframe(0.18f, Easing.EASE_IN_CUBIC,
                        hp(-0.18f, -0.56f, -0.54f, -24.0f, 52.0f, 38.0f),
                        hp(-0.36f, -0.58f, -0.58f, 10.0f, 32.0f, -18.0f),
                        false, -3.5f, 3.0f, -6.0f, 0.28f, 0.88f),
                new FirstPersonKeyframe(0.32f, Easing.EASE_IN_OUT_CUBIC,
                        hp(0.76f, -0.22f, -0.82f, 18.0f, -68.0f, -58.0f),
                        hp(-0.74f, -0.60f, -0.44f, -18.0f, -16.0f, 16.0f),
                        false, 6.8f, -2.5f, 7.0f, 0.58f, 1.32f),
                new FirstPersonKeyframe(0.45f, Easing.SNAP_STRIKE,
                        hp(-0.46f, -0.10f, -0.94f, 26.0f, 68.0f, 64.0f),
                        hp(-0.82f, -0.64f, -0.36f, -24.0f, -22.0f, 22.0f),
                        false, -7.2f, -3.2f, 11.0f, 0.90f, 1.55f),
                new FirstPersonKeyframe(0.58f, Easing.EASE_OUT_CUBIC,
                        hp(0.68f, -0.30f, -0.88f, 10.0f, -48.0f, -44.0f),
                        hp(-0.46f, -0.56f, -0.58f, 6.0f, 22.0f, -12.0f),
                        false, 4.2f, 1.5f, 6.0f, 1.00f, 1.20f),
                new FirstPersonKeyframe(0.72f, Easing.HIT_STOP,
                        hp(0.66f, -0.32f, -0.86f, 10.0f, -46.0f, -42.0f),
                        hp(-0.44f, -0.56f, -0.58f, 6.0f, 24.0f, -14.0f),
                        false, 3.2f, 1.2f, 4.0f, 0.88f, 0.85f),
                new FirstPersonKeyframe(0.86f, Easing.EASE_OUT_BACK,
                        hp(-0.14f, -0.54f, -0.58f, -18.0f, 46.0f, 32.0f),
                        hp(-0.38f, -0.56f, -0.60f, 8.0f, 28.0f, -14.0f),
                        false, -1.2f, 0.8f, -1.5f, 0.45f, 0.35f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(SOLAR_JUDGMENT, 34, 15, 0xFFAB00, 0xFF3D00, false, tp, fp);
    }

    // -------------------------------------------------------------------------
    // 9. CONQUEROR WRATH (Luffy / Shanks) — 34t, climax 21t
    // Dramatic chest swell back with obsidian-Haki fists raised -> downward gaze lock
    // -> sky-splitting overhead hammer slam
    // -------------------------------------------------------------------------
    private static BranchChoreography buildConquerorWrath() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        -6.0f, 0.0f, 0.0f, 0.01f, -4.0f, 0.0f,
                        bp(-48.0f, 6.0f, 12.0f), bp(-44.0f, -6.0f, -12.0f),
                        bp(8.0f, 0.0f, 4.0f), bp(-8.0f, 0.0f, -4.0f),
                        0.06f, 0.30f),
                new ThirdPersonKeyframe(0.28f, Easing.EASE_OUT_CUBIC,
                        -22.0f, -10.0f, 0.0f, 0.06f, -18.0f, 8.0f,
                        bp(-164.0f, 14.0f, 28.0f, 0.0f, -1.2f, 0.6f),
                        bp(-152.0f, -14.0f, -28.0f, 0.0f, -1.2f, 0.6f),
                        bp(22.0f, 6.0f, 10.0f), bp(-20.0f, -6.0f, -10.0f),
                        0.40f, 0.96f),
                new ThirdPersonKeyframe(0.48f, Easing.EASE_IN_CUBIC,
                        -24.0f, -16.0f, 2.0f, 0.09f, 24.0f, 12.0f,
                        bp(-172.0f, 18.0f, 32.0f, 0.0f, -1.4f, 1.0f),
                        bp(-162.0f, -16.0f, -32.0f, 0.0f, -1.4f, 1.0f),
                        bp(26.0f, 8.0f, 12.0f), bp(-24.0f, -8.0f, -12.0f),
                        0.64f, 1.32f),
                new ThirdPersonKeyframe(0.62f, Easing.SNAP_STRIKE,
                        34.0f, 18.0f, -4.0f, -0.15f, -14.0f, -14.0f,
                        bp(-34.0f, -18.0f, -12.0f, 0.0f, 0.6f, -2.4f),
                        bp(-38.0f, 18.0f, 12.0f, 0.0f, 0.6f, -2.2f),
                        bp(-34.0f, -8.0f, 12.0f), bp(38.0f, 8.0f, -12.0f),
                        0.94f, 1.55f),
                new ThirdPersonKeyframe(0.74f, Easing.HIT_STOP,
                        36.0f, 20.0f, -4.0f, -0.17f, -16.0f, -16.0f,
                        bp(-28.0f, -20.0f, -14.0f, 0.0f, 0.8f, -2.4f),
                        bp(-32.0f, 20.0f, 14.0f, 0.0f, 0.8f, -2.2f),
                        bp(-36.0f, -8.0f, 12.0f), bp(40.0f, 8.0f, -12.0f),
                        1.00f, 1.30f),
                new ThirdPersonKeyframe(0.88f, Easing.EASE_OUT_CUBIC,
                        12.0f, 8.0f, -1.0f, -0.06f, -4.0f, -6.0f,
                        bp(-20.0f, -6.0f, -4.0f), bp(-22.0f, 6.0f, 4.0f),
                        bp(-14.0f, 0.0f, 4.0f), bp(16.0f, 0.0f, -4.0f),
                        0.72f, 0.45f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.06f, 0.30f),
                new FirstPersonKeyframe(0.28f, Easing.EASE_OUT_CUBIC,
                        hp(0.46f, 0.20f, -0.58f, 48.0f, -16.0f, -16.0f),
                        hp(-0.46f, 0.16f, -0.60f, 44.0f, 16.0f, 16.0f),
                        true, 0.0f, -5.2f, -4.5f, 0.40f, 0.98f),
                new FirstPersonKeyframe(0.48f, Easing.EASE_IN_CUBIC,
                        hp(0.40f, 0.30f, -0.52f, 58.0f, -12.0f, -14.0f),
                        hp(-0.40f, 0.26f, -0.54f, 54.0f, 12.0f, 14.0f),
                        true, -1.5f, -3.5f, -7.0f, 0.64f, 1.35f),
                new FirstPersonKeyframe(0.62f, Easing.SNAP_STRIKE,
                        hp(0.14f, -0.46f, -1.04f, -42.0f, 14.0f, 18.0f),
                        hp(-0.18f, -0.48f, -1.00f, -40.0f, -14.0f, -18.0f),
                        true, 2.2f, 7.2f, 10.5f, 0.94f, 1.55f),
                new FirstPersonKeyframe(0.74f, Easing.HIT_STOP,
                        hp(0.12f, -0.50f, -1.06f, -46.0f, 16.0f, 20.0f),
                        hp(-0.16f, -0.52f, -1.02f, -44.0f, -16.0f, -20.0f),
                        true, 1.8f, 6.2f, 7.8f, 1.00f, 1.30f),
                new FirstPersonKeyframe(0.88f, Easing.EASE_OUT_CUBIC,
                        hp(0.36f, -0.46f, -0.82f, -14.0f, 6.0f, 6.0f),
                        hp(-0.40f, -0.52f, -0.76f, -12.0f, -4.0f, -4.0f),
                        true, 0.5f, 1.6f, 2.0f, 0.72f, 0.42f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(CONQUEROR_WRATH, 34, 21, 0x1A0810, 0xFF1744, true, tp, fp);
    }

    // -------------------------------------------------------------------------
    // 10. AZURE LOTUS DOMAIN (Han Li / Wang Lin) — 34t, climax 18t
    // Serene Xianxia float, left hand at belly dantian seal, right hand upright Taoist
    // two-finger sword seal -> grand skyward sweep summoning lotus sigil -> command point
    // -------------------------------------------------------------------------
    private static BranchChoreography buildAzureLotusDomain() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        -2.0f, 0.0f, 0.0f, 0.03f, 0.0f, 0.0f,
                        bp(-32.0f, -12.0f, -6.0f), bp(-22.0f, 18.0f, 10.0f),
                        bp(6.0f, 0.0f, 3.0f), bp(-4.0f, 0.0f, -3.0f),
                        0.06f, 0.30f),
                new ThirdPersonKeyframe(0.22f, Easing.EASE_OUT_CUBIC,
                        -5.0f, -12.0f, 0.0f, 0.10f, -4.0f, 12.0f,
                        bp(-74.0f, -26.0f, -14.0f, 0.4f, -0.2f, -1.2f),
                        bp(-48.0f, 36.0f, 22.0f, -0.8f, 0.6f, -0.8f),
                        bp(12.0f, 0.0f, 5.0f), bp(-6.0f, 0.0f, -5.0f),
                        0.32f, 0.85f),
                new ThirdPersonKeyframe(0.40f, Easing.EASE_IN_OUT_CUBIC,
                        -10.0f, -26.0f, 4.0f, 0.13f, -10.0f, 24.0f,
                        bp(-158.0f, 12.0f, 20.0f, 0.2f, -1.2f, -0.2f),
                        bp(-52.0f, 40.0f, 24.0f, -0.8f, 0.6f, -0.8f),
                        bp(14.0f, 2.0f, 6.0f), bp(-8.0f, -2.0f, -6.0f),
                        0.58f, 1.22f),
                new ThirdPersonKeyframe(0.53f, Easing.SNAP_STRIKE,
                        10.0f, 30.0f, -4.0f, 0.11f, -6.0f, -26.0f,
                        bp(-94.0f, -8.0f, -4.0f, 0.0f, -0.4f, -2.2f),
                        bp(-42.0f, 34.0f, 18.0f),
                        bp(-10.0f, -4.0f, 5.0f), bp(16.0f, 4.0f, -5.0f),
                        0.92f, 1.48f),
                new ThirdPersonKeyframe(0.68f, Easing.HIT_STOP,
                        10.0f, 32.0f, -4.0f, 0.10f, -6.0f, -28.0f,
                        bp(-92.0f, -8.0f, -4.0f, 0.0f, -0.4f, -2.0f),
                        bp(-40.0f, 32.0f, 16.0f),
                        bp(-8.0f, -3.0f, 4.0f), bp(14.0f, 3.0f, -4.0f),
                        1.00f, 1.25f),
                new ThirdPersonKeyframe(0.86f, Easing.EASE_OUT_CUBIC,
                        2.0f, 10.0f, -1.0f, 0.04f, -2.0f, -8.0f,
                        bp(-40.0f, -4.0f, 0.0f), bp(-18.0f, 14.0f, 6.0f),
                        bp(-2.0f, 0.0f, 2.0f), bp(6.0f, 0.0f, -2.0f),
                        0.76f, 0.45f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.06f, 0.30f),
                new FirstPersonKeyframe(0.22f, Easing.EASE_OUT_CUBIC,
                        hp(0.16f, -0.22f, -0.74f, 44.0f, 16.0f, -18.0f),
                        hp(-0.26f, -0.54f, -0.68f, -12.0f, 36.0f, 22.0f),
                        true, -1.0f, -1.2f, -3.5f, 0.32f, 0.88f),
                new FirstPersonKeyframe(0.40f, Easing.EASE_IN_OUT_CUBIC,
                        hp(0.32f, 0.22f, -0.66f, 66.0f, -14.0f, -22.0f),
                        hp(-0.28f, -0.56f, -0.66f, -14.0f, 38.0f, 24.0f),
                        true, -2.2f, -3.8f, -5.5f, 0.58f, 1.25f),
                new FirstPersonKeyframe(0.53f, Easing.SNAP_STRIKE,
                        hp(0.08f, -0.14f, -1.06f, 10.0f, 10.0f, -8.0f),
                        hp(-0.42f, -0.54f, -0.62f, -8.0f, 28.0f, 14.0f),
                        true, 2.4f, 1.6f, 8.5f, 0.92f, 1.48f),
                new FirstPersonKeyframe(0.68f, Easing.HIT_STOP,
                        hp(0.06f, -0.14f, -1.04f, 10.0f, 10.0f, -8.0f),
                        hp(-0.44f, -0.56f, -0.60f, -8.0f, 26.0f, 14.0f),
                        true, 1.8f, 1.2f, 6.0f, 1.00f, 1.22f),
                new FirstPersonKeyframe(0.86f, Easing.EASE_OUT_CUBIC,
                        hp(0.32f, -0.34f, -0.82f, 4.0f, 4.0f, -2.0f),
                        hp(-0.50f, -0.56f, -0.62f, 0.0f, 14.0f, 0.0f),
                        true, 0.4f, 0.2f, 1.4f, 0.76f, 0.42f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(AZURE_LOTUS_DOMAIN, 34, 18, 0x00E5A8, 0x80FFE8, true, tp, fp);
    }

    // -------------------------------------------------------------------------
    // 11. EQUINOX FURY LOTUS (Xiao Yan) — 38t, climax 24t
    // Cupped palms (Solar amber left + Umbral violet right) -> orbiting compression into
    // spinning dual-polarity Fire Lotus -> synchronized explosive double-palm forward thrust
    // -------------------------------------------------------------------------
    private static BranchChoreography buildEquinoxFuryLotus() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        6.0f, 0.0f, 0.0f, -0.04f, -2.0f, 0.0f,
                        bp(-42.0f, -8.0f, 14.0f), bp(-42.0f, 8.0f, -14.0f),
                        bp(10.0f, 0.0f, 5.0f), bp(-10.0f, 0.0f, -5.0f),
                        0.06f, 0.30f),
                new ThirdPersonKeyframe(0.18f, Easing.EASE_OUT_CUBIC,
                        12.0f, -8.0f, 2.0f, -0.10f, -6.0f, 8.0f,
                        bp(-68.0f, -16.0f, 28.0f, -0.4f, 0.0f, -1.0f),
                        bp(-68.0f, 16.0f, -28.0f, 0.4f, 0.0f, -1.0f),
                        bp(22.0f, 6.0f, 10.0f), bp(-22.0f, -6.0f, -10.0f),
                        0.26f, 0.85f),
                new ThirdPersonKeyframe(0.36f, Easing.EASE_IN_OUT_CUBIC,
                        14.0f, 8.0f, -2.0f, -0.12f, -6.0f, -8.0f,
                        bp(-78.0f, -28.0f, 8.0f, 0.4f, -0.4f, -1.4f),
                        bp(-72.0f, 28.0f, -8.0f, -0.4f, 0.4f, -1.4f),
                        bp(26.0f, 8.0f, 11.0f), bp(-26.0f, -8.0f, -11.0f),
                        0.48f, 1.12f),
                new ThirdPersonKeyframe(0.52f, Easing.EASE_IN_CUBIC,
                        16.0f, 0.0f, 0.0f, -0.14f, -4.0f, 0.0f,
                        bp(-82.0f, -34.0f, -6.0f, 0.8f, 0.0f, -1.6f),
                        bp(-82.0f, 34.0f, 6.0f, -0.8f, 0.0f, -1.6f),
                        bp(30.0f, 8.0f, 12.0f), bp(-30.0f, -8.0f, -12.0f),
                        0.68f, 1.38f),
                new ThirdPersonKeyframe(0.63f, Easing.SNAP_STRIKE,
                        24.0f, 0.0f, 0.0f, -0.10f, -14.0f, 0.0f,
                        bp(-94.0f, -10.0f, -2.0f, 0.4f, -0.4f, -2.6f),
                        bp(-94.0f, 10.0f, 2.0f, -0.4f, -0.4f, -2.6f),
                        bp(-28.0f, -6.0f, 10.0f), bp(32.0f, 6.0f, -10.0f),
                        0.95f, 1.55f),
                new ThirdPersonKeyframe(0.76f, Easing.HIT_STOP,
                        24.0f, 0.0f, 0.0f, -0.10f, -14.0f, 0.0f,
                        bp(-92.0f, -12.0f, -2.0f, 0.4f, -0.4f, -2.4f),
                        bp(-92.0f, 12.0f, 2.0f, -0.4f, -0.4f, -2.4f),
                        bp(-28.0f, -6.0f, 10.0f), bp(32.0f, 6.0f, -10.0f),
                        1.00f, 1.25f),
                new ThirdPersonKeyframe(0.88f, Easing.EASE_OUT_CUBIC,
                        10.0f, 0.0f, 0.0f, -0.04f, -4.0f, 0.0f,
                        bp(-42.0f, -6.0f, 4.0f), bp(-42.0f, 6.0f, -4.0f),
                        bp(-10.0f, 0.0f, 4.0f), bp(12.0f, 0.0f, -4.0f),
                        0.72f, 0.40f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.06f, 0.30f),
                new FirstPersonKeyframe(0.18f, Easing.EASE_OUT_CUBIC,
                        hp(0.56f, -0.28f, -0.74f, 10.0f, -20.0f, 18.0f),
                        hp(-0.56f, -0.28f, -0.74f, 10.0f, 20.0f, -18.0f),
                        true, 0.0f, 1.2f, -3.0f, 0.26f, 0.88f),
                new FirstPersonKeyframe(0.36f, Easing.EASE_IN_OUT_CUBIC,
                        hp(0.32f, -0.20f, -0.80f, 20.0f, 14.0f, -16.0f),
                        hp(-0.32f, -0.34f, -0.80f, -10.0f, -14.0f, 16.0f),
                        true, -1.6f, 1.6f, -5.0f, 0.48f, 1.15f),
                new FirstPersonKeyframe(0.52f, Easing.EASE_IN_CUBIC,
                        hp(0.22f, -0.26f, -0.72f, 16.0f, 24.0f, -12.0f),
                        hp(-0.22f, -0.26f, -0.72f, 16.0f, -24.0f, 12.0f),
                        true, 0.0f, 2.0f, -7.2f, 0.68f, 1.40f),
                new FirstPersonKeyframe(0.63f, Easing.SNAP_STRIKE,
                        hp(0.18f, -0.14f, -1.08f, 22.0f, 6.0f, -8.0f),
                        hp(-0.18f, -0.14f, -1.08f, 22.0f, -6.0f, 8.0f),
                        true, 0.0f, -3.4f, 11.0f, 0.95f, 1.55f),
                new FirstPersonKeyframe(0.76f, Easing.HIT_STOP,
                        hp(0.18f, -0.16f, -1.06f, 24.0f, 6.0f, -8.0f),
                        hp(-0.18f, -0.16f, -1.06f, 24.0f, -6.0f, 8.0f),
                        true, 0.0f, -2.8f, 8.0f, 1.00f, 1.25f),
                new FirstPersonKeyframe(0.88f, Easing.EASE_OUT_CUBIC,
                        hp(0.38f, -0.34f, -0.82f, 8.0f, 2.0f, -2.0f),
                        hp(-0.40f, -0.40f, -0.78f, 8.0f, -2.0f, 2.0f),
                        true, 0.0f, -0.6f, 1.8f, 0.72f, 0.38f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(EQUINOX_FURY_LOTUS, 38, 24, 0xFF9100, 0x9C27B0, true, tp, fp);
    }

    // -------------------------------------------------------------------------
    // 12. SOVEREIGN ASTRAL AVATAR (Shi Hao / Wukong) — 32t, climax 16t
    // Low braced crouch with forearms crossed tightly in X over chest compressing
    // golden light -> violent sky-shattering roar burst throwing both arms wide skyward
    // -------------------------------------------------------------------------
    private static BranchChoreography buildSovereignAstralAvatar() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        8.0f, 0.0f, 0.0f, -0.05f, 6.0f, 0.0f,
                        bp(-42.0f, -22.0f, -14.0f), bp(-42.0f, 22.0f, 14.0f),
                        bp(12.0f, 0.0f, 6.0f), bp(-12.0f, 0.0f, -6.0f),
                        0.06f, 0.30f),
                new ThirdPersonKeyframe(0.22f, Easing.EASE_OUT_CUBIC,
                        20.0f, 0.0f, 0.0f, -0.17f, 16.0f, 0.0f,
                        bp(-76.0f, -44.0f, -32.0f, 1.2f, 0.4f, -1.2f),
                        bp(-76.0f, 44.0f, 32.0f, -1.2f, 0.4f, -1.2f),
                        bp(30.0f, 8.0f, 12.0f), bp(-30.0f, -8.0f, -12.0f),
                        0.32f, 0.92f),
                new ThirdPersonKeyframe(0.40f, Easing.EASE_IN_CUBIC,
                        26.0f, 0.0f, 0.0f, -0.22f, 22.0f, 0.0f,
                        bp(-82.0f, -50.0f, -38.0f, 1.5f, 0.6f, -1.4f),
                        bp(-82.0f, 50.0f, 38.0f, -1.5f, 0.6f, -1.4f),
                        bp(38.0f, 10.0f, 14.0f), bp(-38.0f, -10.0f, -14.0f),
                        0.52f, 1.30f),
                new ThirdPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        -18.0f, 0.0f, 0.0f, 0.10f, -22.0f, 0.0f,
                        bp(-134.0f, 36.0f, 70.0f, -0.8f, -1.0f, 1.0f),
                        bp(-134.0f, -36.0f, -70.0f, 0.8f, -1.0f, 1.0f),
                        bp(20.0f, 6.0f, 12.0f), bp(-16.0f, -6.0f, -12.0f),
                        0.92f, 1.60f),
                new ThirdPersonKeyframe(0.68f, Easing.HIT_STOP,
                        -20.0f, 0.0f, 0.0f, 0.12f, -24.0f, 0.0f,
                        bp(-138.0f, 40.0f, 76.0f, -0.8f, -1.0f, 1.2f),
                        bp(-138.0f, -40.0f, -76.0f, 0.8f, -1.0f, 1.2f),
                        bp(22.0f, 6.0f, 12.0f), bp(-18.0f, -6.0f, -12.0f),
                        1.00f, 1.35f),
                new ThirdPersonKeyframe(0.85f, Easing.EASE_OUT_CUBIC,
                        -6.0f, 0.0f, 0.0f, 0.04f, -8.0f, 0.0f,
                        bp(-52.0f, 14.0f, 26.0f), bp(-52.0f, -14.0f, -26.0f),
                        bp(8.0f, 0.0f, 4.0f), bp(-6.0f, 0.0f, -4.0f),
                        0.72f, 0.50f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.06f, 0.30f),
                new FirstPersonKeyframe(0.22f, Easing.EASE_OUT_CUBIC,
                        hp(-0.10f, -0.24f, -0.66f, 20.0f, 44.0f, -46.0f),
                        hp(0.10f, -0.28f, -0.60f, 20.0f, -44.0f, 46.0f),
                        true, 0.0f, 3.0f, -5.0f, 0.32f, 0.95f),
                new FirstPersonKeyframe(0.40f, Easing.EASE_IN_CUBIC,
                        hp(-0.14f, -0.20f, -0.58f, 26.0f, 52.0f, -54.0f),
                        hp(0.14f, -0.24f, -0.52f, 26.0f, -52.0f, 54.0f),
                        true, 0.0f, 4.2f, -8.0f, 0.52f, 1.35f),
                new FirstPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        hp(0.84f, 0.14f, -0.64f, 36.0f, -48.0f, -44.0f),
                        hp(-0.84f, 0.14f, -0.64f, 36.0f, 48.0f, 44.0f),
                        true, 0.0f, -6.5f, 12.0f, 0.92f, 1.60f),
                new FirstPersonKeyframe(0.68f, Easing.HIT_STOP,
                        hp(0.88f, 0.18f, -0.60f, 40.0f, -52.0f, -48.0f),
                        hp(-0.88f, 0.18f, -0.60f, 40.0f, 52.0f, 48.0f),
                        true, 0.0f, -5.8f, 9.0f, 1.00f, 1.35f),
                new FirstPersonKeyframe(0.85f, Easing.EASE_OUT_CUBIC,
                        hp(0.68f, -0.22f, -0.66f, 12.0f, -18.0f, -14.0f),
                        hp(-0.68f, -0.26f, -0.64f, 12.0f, 18.0f, 14.0f),
                        true, 0.0f, -1.6f, 2.2f, 0.72f, 0.45f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        true, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(SOVEREIGN_ASTRAL_AVATAR, 32, 16, 0xFFD740, 0xFFF8E1, true, tp, fp);
    }

    // =========================================================================
    // EQUINOX STAFF-SCYTHE BESPOKE CHOREOGRAPHIES
    // Rule: ONLY Scythe spins 360 degrees. Staff aims straight forward and
    //       recoils cleanly (ZERO 360-degree rotation on Staff).
    // =========================================================================

    // -------------------------------------------------------------------------
    // W1. SCYTHE CIRCLE SLASH — 18t, climax 9t
    // 3P: coil body & pull scythe arm far back -> full smooth 360-degree hip/torso
    //     yaw spin with scythe arm extended wide horizontally carving a true circular
    //     reap -> decisive damped stop & follow-through.
    // 1P: draw scythe back off-right -> sweeping horizontal slash across full viewport
    //     + gentle camera roll (+/- 3.8 deg) -> settle back cleanly.
    // -------------------------------------------------------------------------
    private static BranchChoreography buildScytheCircleSlash() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        6.0f, -12.0f, 2.0f, -0.04f, -2.0f, 10.0f,
                        bp(-48.0f, 18.0f, 22.0f), bp(-22.0f, 10.0f, -10.0f),
                        bp(8.0f, 0.0f, 4.0f), bp(-8.0f, 0.0f, -4.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.18f, Easing.EASE_IN_CUBIC,
                        14.0f, -42.0f, 8.0f, -0.14f, -8.0f, 36.0f,
                        bp(-62.0f, 58.0f, 72.0f, 0.4f, 0.0f, -0.8f),
                        bp(-46.0f, -24.0f, -18.0f),
                        bp(24.0f, 8.0f, 10.0f), bp(-24.0f, -8.0f, -10.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.34f, Easing.EASE_IN_OUT_CUBIC,
                        16.0f, 90.0f, -8.0f, -0.16f, -8.0f, -18.0f,
                        bp(-88.0f, 22.0f, 82.0f, 0.0f, -0.2f, -1.6f),
                        bp(26.0f, -18.0f, -32.0f),
                        bp(-20.0f, 0.0f, 9.0f), bp(20.0f, 0.0f, -9.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        14.0f, 180.0f, -10.0f, -0.14f, -6.0f, 0.0f,
                        bp(-90.0f, 28.0f, 86.0f, 0.0f, -0.3f, -1.8f),
                        bp(34.0f, -22.0f, -38.0f),
                        bp(-24.0f, 0.0f, 11.0f), bp(24.0f, 0.0f, -11.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.66f, Easing.EASE_OUT_CUBIC,
                        16.0f, 290.0f, -8.0f, -0.14f, -8.0f, 14.0f,
                        bp(-86.0f, 20.0f, 78.0f, 0.0f, -0.2f, -1.4f),
                        bp(20.0f, -14.0f, -26.0f),
                        bp(-16.0f, 0.0f, 8.0f), bp(16.0f, 0.0f, -8.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.80f, Easing.HIT_STOP,
                        18.0f, 360.0f, -4.0f, -0.16f, -10.0f, 0.0f,
                        bp(-78.0f, 12.0f, 62.0f, 0.0f, 0.0f, -1.0f),
                        bp(-24.0f, 14.0f, -10.0f),
                        bp(20.0f, 6.0f, 8.0f), bp(-20.0f, -6.0f, -8.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.90f, Easing.EASE_OUT_CUBIC,
                        8.0f, 360.0f, -1.0f, -0.05f, -4.0f, 0.0f,
                        bp(-32.0f, 4.0f, 24.0f), bp(-10.0f, 6.0f, -4.0f),
                        bp(8.0f, 2.0f, 3.0f), bp(-8.0f, -2.0f, -3.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 360.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.18f, Easing.EASE_IN_CUBIC,
                        hp(0.84f, -0.34f, -0.44f, -12.0f, -56.0f, -42.0f),
                        hp(-0.62f, -0.58f, -0.58f, 4.0f, 16.0f, -10.0f),
                        false, -3.8f, 1.2f, -2.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.38f, Easing.SNAP_STRIKE,
                        hp(0.18f, -0.26f, -0.94f, 4.0f, 22.0f, 34.0f),
                        hp(-0.78f, -0.62f, -0.44f, -12.0f, -10.0f, 12.0f),
                        false, 2.4f, -0.6f, 4.5f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        hp(-0.68f, -0.24f, -0.82f, 8.0f, 68.0f, 58.0f),
                        hp(-0.84f, -0.66f, -0.36f, -18.0f, -16.0f, 18.0f),
                        false, 3.8f, -1.0f, 5.5f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.66f, Easing.HIT_STOP,
                        hp(-0.74f, -0.28f, -0.76f, 6.0f, 72.0f, 60.0f),
                        hp(-0.82f, -0.64f, -0.38f, -16.0f, -14.0f, 16.0f),
                        false, 3.2f, -0.8f, 3.5f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.84f, Easing.EASE_OUT_CUBIC,
                        hp(0.14f, -0.40f, -0.78f, 2.0f, 10.0f, 12.0f),
                        hp(-0.62f, -0.58f, -0.56f, 0.0f, 4.0f, -2.0f),
                        false, 0.8f, -0.2f, 0.8f, 0.0f, 0.0f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(SCYTHE_CIRCLE_SLASH, 18, 9, 0xB074FF, 0x5E2CA5, false, tp, fp);
    }

    // -------------------------------------------------------------------------
    // W2. SCYTHE REAP LMB — 10t, climax 5t
    // Crisp fast diagonal crescent reap replacing stiff vanilla chop.
    // -------------------------------------------------------------------------
    private static BranchChoreography buildScytheReapLmb() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        3.0f, -8.0f, 1.0f, -0.02f, -1.0f, 6.0f,
                        bp(-34.0f, 8.0f, 10.0f), bp(-14.0f, 6.0f, -6.0f),
                        bp(4.0f, 0.0f, 2.0f), bp(-4.0f, 0.0f, -2.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.22f, Easing.EASE_IN_CUBIC,
                        8.0f, -28.0f, 5.0f, -0.06f, -4.0f, 22.0f,
                        bp(-124.0f, 28.0f, 34.0f, 0.2f, -0.6f, 0.4f),
                        bp(-30.0f, 12.0f, -12.0f),
                        bp(12.0f, 4.0f, 5.0f), bp(-12.0f, -4.0f, -5.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        16.0f, 34.0f, -6.0f, -0.10f, -10.0f, -26.0f,
                        bp(-32.0f, -48.0f, -32.0f, -0.6f, 0.6f, -1.6f),
                        bp(16.0f, -12.0f, -18.0f),
                        bp(-18.0f, -4.0f, 6.0f), bp(18.0f, 4.0f, -6.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.68f, Easing.HIT_STOP,
                        16.0f, 38.0f, -6.0f, -0.10f, -10.0f, -28.0f,
                        bp(-24.0f, -52.0f, -36.0f, -0.6f, 0.7f, -1.4f),
                        bp(20.0f, -14.0f, -20.0f),
                        bp(-18.0f, -4.0f, 6.0f), bp(18.0f, 4.0f, -6.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.86f, Easing.EASE_OUT_CUBIC,
                        6.0f, 12.0f, -2.0f, -0.03f, -4.0f, -8.0f,
                        bp(-22.0f, -16.0f, -10.0f), bp(4.0f, -4.0f, -6.0f),
                        bp(-6.0f, 0.0f, 2.0f), bp(6.0f, 0.0f, -2.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.22f, Easing.EASE_IN_CUBIC,
                        hp(0.66f, -0.26f, -0.58f, 14.0f, -18.0f, -16.0f),
                        HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        hp(0.06f, -0.54f, -0.84f, -22.0f, 34.0f, 26.0f),
                        HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.68f, Easing.HIT_STOP,
                        hp(0.02f, -0.58f, -0.80f, -24.0f, 38.0f, 28.0f),
                        HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.86f, Easing.EASE_OUT_CUBIC,
                        hp(0.34f, -0.50f, -0.70f, -8.0f, 10.0f, 8.0f),
                        HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(SCYTHE_REAP_LMB, 10, 5, 0x9F6BFF, 0x3E1B6E, false, tp, fp);
    }

    // W2b. SCYTHE REAP LMB HIT 2 — 10t, climax 5t (Zero camera shake!)
    // Fluid reverse backhand upward diagonal slash (low-left -> high-right).
    private static BranchChoreography buildScytheReapLmb2() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        4.0f, 10.0f, -1.0f, -0.02f, -1.0f, -8.0f,
                        bp(-26.0f, -28.0f, -18.0f), bp(-12.0f, -6.0f, -8.0f),
                        bp(-4.0f, 0.0f, 2.0f), bp(4.0f, 0.0f, -2.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.22f, Easing.EASE_IN_CUBIC,
                        10.0f, 28.0f, -4.0f, -0.05f, -3.0f, -22.0f,
                        bp(-20.0f, -52.0f, -34.0f, -0.4f, 0.4f, -0.8f),
                        bp(-18.0f, -10.0f, -14.0f),
                        bp(-10.0f, -2.0f, 4.0f), bp(10.0f, 2.0f, -4.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        -4.0f, -32.0f, 5.0f, 0.02f, 6.0f, 24.0f,
                        bp(-118.0f, 24.0f, 28.0f, 0.5f, -0.5f, -1.0f),
                        bp(14.0f, 10.0f, -16.0f),
                        bp(14.0f, 3.0f, -4.0f), bp(-14.0f, -3.0f, 4.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.70f, Easing.HIT_STOP,
                        -4.0f, -36.0f, 5.0f, 0.02f, 6.0f, 26.0f,
                        bp(-124.0f, 28.0f, 32.0f, 0.5f, -0.6f, -0.8f),
                        bp(16.0f, 12.0f, -18.0f),
                        bp(12.0f, 2.0f, -4.0f), bp(-12.0f, -2.0f, 4.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.88f, Easing.EASE_OUT_CUBIC,
                        0.0f, -10.0f, 2.0f, 0.0f, 2.0f, 8.0f,
                        bp(-38.0f, 8.0f, 10.0f), bp(4.0f, 4.0f, -6.0f),
                        bp(4.0f, 0.0f, -2.0f), bp(-4.0f, 0.0f, 2.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.22f, Easing.EASE_IN_CUBIC,
                        hp(0.14f, -0.66f, -0.64f, -28.0f, 36.0f, 30.0f),
                        HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        hp(0.44f, -0.30f, -0.80f, 18.0f, -24.0f, -20.0f),
                        HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.70f, Easing.HIT_STOP,
                        hp(0.48f, -0.28f, -0.78f, 20.0f, -26.0f, -22.0f),
                        HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.88f, Easing.EASE_OUT_CUBIC,
                        hp(0.60f, -0.40f, -0.72f, 6.0f, -8.0f, -6.0f),
                        HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(SCYTHE_REAP_LMB_2, 10, 5, 0xB888FF, 0x45207A, false, tp, fp);
    }

    // W2c. SCYTHE REAP LMB HIT 3 — 12t, climax 6t (Zero camera shake!)
    // Crisp overhead crescent reap plunging cleanly forward into wide horizontal follow-through.
    private static BranchChoreography buildScytheReapLmb3() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        bp(-30.0f, 0.0f, 6.0f), bp(-12.0f, 0.0f, -6.0f),
                        BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.24f, Easing.EASE_IN_CUBIC,
                        -8.0f, -12.0f, 2.0f, 0.04f, 6.0f, 10.0f,
                        bp(-154.0f, 8.0f, 12.0f, 0.0f, -0.8f, 0.6f),
                        bp(-42.0f, 14.0f, -10.0f),
                        bp(10.0f, 0.0f, 3.0f), bp(-10.0f, 0.0f, -3.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        20.0f, 24.0f, -4.0f, -0.10f, -12.0f, -18.0f,
                        bp(-18.0f, -26.0f, -18.0f, -0.4f, 0.8f, -1.8f),
                        bp(22.0f, -12.0f, -16.0f),
                        bp(-16.0f, 0.0f, 4.0f), bp(16.0f, 0.0f, -4.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.68f, Easing.HIT_STOP,
                        18.0f, 32.0f, -4.0f, -0.08f, -10.0f, -22.0f,
                        bp(-14.0f, -36.0f, -24.0f, -0.5f, 0.9f, -1.6f),
                        bp(24.0f, -14.0f, -18.0f),
                        bp(-14.0f, 0.0f, 4.0f), bp(14.0f, 0.0f, -4.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.86f, Easing.EASE_OUT_CUBIC,
                        6.0f, 10.0f, -1.0f, -0.02f, -3.0f, -6.0f,
                        bp(-20.0f, -10.0f, -6.0f), bp(6.0f, -4.0f, -4.0f),
                        bp(-4.0f, 0.0f, 2.0f), bp(4.0f, 0.0f, -2.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.24f, Easing.EASE_IN_CUBIC,
                        hp(0.52f, -0.14f, -0.58f, 34.0f, -6.0f, -10.0f),
                        HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        hp(0.24f, -0.62f, -0.88f, -42.0f, 18.0f, 16.0f),
                        HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.68f, Easing.HIT_STOP,
                        hp(0.14f, -0.64f, -0.84f, -38.0f, 28.0f, 22.0f),
                        HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.86f, Easing.EASE_OUT_CUBIC,
                        hp(0.38f, -0.52f, -0.74f, -12.0f, 8.0f, 6.0f),
                        HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(SCYTHE_REAP_LMB_3, 12, 6, 0xD2A6FF, 0x52258C, false, tp, fp);
    }

    // -------------------------------------------------------------------------
    // W3. STAFF BEAM CHARGE — 24t (charge-hold feel), climax 16t — ZERO 360° yaw!
    // 3P: extend main hand holding staff forward angled cleanly toward crosshair,
    //     offhand cupped near chest/shaft channeling light, subtle forward lean.
    // 1P: hold staff cleanly right-of-center (NOT blocking crosshair!), gentle tension.
    // -------------------------------------------------------------------------
    private static BranchChoreography buildStaffBeamCharge() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        3.0f, -2.0f, 0.0f, -0.01f, -2.0f, 2.0f,
                        bp(-48.0f, -4.0f, 4.0f), bp(-32.0f, 18.0f, -10.0f),
                        bp(4.0f, 0.0f, 2.0f), bp(-4.0f, 0.0f, -2.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.18f, Easing.EASE_OUT_CUBIC,
                        8.0f, -5.0f, 1.0f, -0.04f, -6.0f, 5.0f,
                        bp(-84.0f, -6.0f, 2.0f, 0.0f, -0.1f, -0.7f),
                        bp(-62.0f, 34.0f, -18.0f, -0.5f, 0.1f, -0.6f),
                        bp(10.0f, 2.0f, 4.0f), bp(-10.0f, -2.0f, -4.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.32f, Easing.EASE_IN_OUT_CUBIC,
                        10.0f, -6.0f, 1.0f, -0.06f, -8.0f, 6.0f,
                        bp(-90.0f, -4.0f, 0.0f, 0.0f, -0.2f, -1.0f),
                        bp(-68.0f, 38.0f, -22.0f, -0.6f, 0.2f, -0.8f),
                        bp(12.0f, 2.0f, 5.0f), bp(-12.0f, -2.0f, -5.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.50f, Easing.EASE_IN_OUT_CUBIC,
                        11.0f, -6.0f, 1.0f, -0.07f, -9.0f, 6.0f,
                        bp(-91.0f, -4.0f, 0.0f, 0.0f, -0.2f, -1.1f),
                        bp(-70.0f, 40.0f, -24.0f, -0.7f, 0.2f, -0.9f),
                        bp(14.0f, 2.0f, 5.0f), bp(-14.0f, -2.0f, -5.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.68f, Easing.EASE_IN_OUT_CUBIC,
                        12.0f, -5.0f, 1.0f, -0.07f, -10.0f, 5.0f,
                        bp(-92.0f, -3.0f, 0.0f, 0.0f, -0.2f, -1.2f),
                        bp(-72.0f, 42.0f, -24.0f, -0.8f, 0.2f, -1.0f),
                        bp(14.0f, 2.0f, 5.0f), bp(-14.0f, -2.0f, -5.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.85f, Easing.EASE_OUT_CUBIC,
                        10.0f, -4.0f, 0.0f, -0.05f, -8.0f, 4.0f,
                        bp(-88.0f, -4.0f, 0.0f, 0.0f, -0.1f, -0.8f),
                        bp(-66.0f, 36.0f, -20.0f),
                        bp(10.0f, 2.0f, 4.0f), bp(-10.0f, -2.0f, -4.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.18f, Easing.EASE_OUT_CUBIC,
                        hp(0.46f, -0.34f, -0.78f, 8.0f, -4.0f, 2.0f),
                        hp(-0.34f, -0.44f, -0.70f, 14.0f, 28.0f, -18.0f),
                        false, 0.0f, -0.4f, -1.2f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.32f, Easing.EASE_IN_OUT_CUBIC,
                        hp(0.44f, -0.30f, -0.84f, 12.0f, -5.0f, 3.0f),
                        hp(-0.28f, -0.40f, -0.74f, 16.0f, 32.0f, -20.0f),
                        false, 0.0f, -0.6f, -2.2f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.50f, Easing.EASE_IN_OUT_CUBIC,
                        hp(0.43f, -0.29f, -0.86f, 13.0f, -5.0f, 3.0f),
                        hp(-0.26f, -0.39f, -0.75f, 17.0f, 34.0f, -22.0f),
                        false, 0.0f, -0.8f, -2.6f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.68f, Easing.EASE_IN_OUT_CUBIC,
                        hp(0.43f, -0.28f, -0.87f, 14.0f, -4.0f, 2.0f),
                        hp(-0.25f, -0.38f, -0.76f, 18.0f, 35.0f, -22.0f),
                        false, 0.0f, -0.8f, -3.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.85f, Easing.EASE_OUT_CUBIC,
                        hp(0.44f, -0.30f, -0.84f, 12.0f, -4.0f, 2.0f),
                        hp(-0.28f, -0.40f, -0.74f, 16.0f, 32.0f, -20.0f),
                        false, 0.0f, -0.5f, -2.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(STAFF_BEAM_CHARGE, 24, 16, 0xF4CB73, 0xFFE8A3, false, tp, fp);
    }

    // -------------------------------------------------------------------------
    // W4. STAFF BEAM FIRE — 14t, climax 3t — ZERO 360° yaw!
    // 3P: thrust staff straight toward target -> strong shoulder recoil backward
    //     & slight torso lean back as beam fires from the tip.
    // 1P: forward thrust -> snappy recoil kick + subtle FOV kick (+4.2 deg) -> settle.
    // -------------------------------------------------------------------------
    private static BranchChoreography buildStaffBeamFire() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        10.0f, -5.0f, 0.0f, -0.05f, -8.0f, 5.0f,
                        bp(-90.0f, -4.0f, 0.0f, 0.0f, -0.2f, -1.0f),
                        bp(-68.0f, 38.0f, -22.0f),
                        bp(12.0f, 2.0f, 5.0f), bp(-12.0f, -2.0f, -5.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.12f, Easing.SNAP_STRIKE,
                        16.0f, 4.0f, 0.0f, -0.08f, -12.0f, -4.0f,
                        bp(-96.0f, -2.0f, 0.0f, 0.0f, -0.4f, -2.6f),
                        bp(-56.0f, 30.0f, -18.0f),
                        bp(-12.0f, -2.0f, 5.0f), bp(14.0f, 2.0f, -5.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.21f, Easing.SNAP_STRIKE,
                        -14.0f, -8.0f, 2.0f, -0.04f, 10.0f, 8.0f,
                        bp(-106.0f, -6.0f, 4.0f, 0.0f, 0.2f, 2.0f),
                        bp(-42.0f, 24.0f, -14.0f),
                        bp(14.0f, 4.0f, 6.0f), bp(-10.0f, -4.0f, -6.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.38f, Easing.HIT_STOP,
                        -12.0f, -7.0f, 2.0f, -0.05f, 8.0f, 7.0f,
                        bp(-102.0f, -5.0f, 3.0f, 0.0f, 0.1f, 1.6f),
                        bp(-40.0f, 22.0f, -12.0f),
                        bp(12.0f, 3.0f, 5.0f), bp(-8.0f, -3.0f, -5.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.62f, Easing.EASE_OUT_CUBIC,
                        -3.0f, -2.0f, 0.0f, -0.02f, 2.0f, 2.0f,
                        bp(-62.0f, -2.0f, 2.0f), bp(-24.0f, 12.0f, -6.0f),
                        bp(4.0f, 1.0f, 2.0f), bp(-4.0f, -1.0f, -2.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.82f, Easing.EASE_OUT_CUBIC,
                        2.0f, 0.0f, 0.0f, 0.0f, -1.0f, 0.0f,
                        bp(-22.0f, 0.0f, 0.0f), bp(-8.0f, 4.0f, -2.0f),
                        bp(2.0f, 0.0f, 1.0f), bp(-2.0f, 0.0f, -1.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        hp(0.44f, -0.30f, -0.84f, 12.0f, -4.0f, 2.0f),
                        hp(-0.28f, -0.40f, -0.74f, 16.0f, 32.0f, -20.0f),
                        false, 0.0f, -0.5f, -1.8f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.12f, Easing.SNAP_STRIKE,
                        hp(0.40f, -0.26f, -1.04f, 8.0f, -4.0f, 2.0f),
                        hp(-0.36f, -0.46f, -0.68f, 10.0f, 24.0f, -14.0f),
                        false, 0.0f, 0.6f, 1.6f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.21f, Easing.SNAP_STRIKE,
                        hp(0.48f, -0.30f, -0.58f, 22.0f, -6.0f, 6.0f),
                        hp(-0.46f, -0.52f, -0.58f, -4.0f, 14.0f, -8.0f),
                        false, 0.0f, -2.8f, 4.2f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.38f, Easing.HIT_STOP,
                        hp(0.48f, -0.32f, -0.62f, 18.0f, -5.0f, 4.0f),
                        hp(-0.48f, -0.54f, -0.60f, -2.0f, 12.0f, -8.0f),
                        false, 0.0f, -2.0f, 3.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.62f, Easing.EASE_OUT_CUBIC,
                        hp(0.48f, -0.40f, -0.70f, 6.0f, -2.0f, 1.0f),
                        hp(-0.52f, -0.56f, -0.62f, 2.0f, 10.0f, -8.0f),
                        false, 0.0f, -0.6f, 1.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.82f, Easing.EASE_OUT_CUBIC,
                        hp(0.50f, -0.44f, -0.69f, 2.0f, -1.0f, 0.0f),
                        hp(-0.55f, -0.56f, -0.63f, 4.0f, 10.0f, -8.0f),
                        false, 0.0f, -0.1f, 0.2f, 0.0f, 0.0f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(STAFF_BEAM_FIRE, 14, 3, 0xFFE8A3, 0xF4CB73, false, tp, fp);
    }

    // -------------------------------------------------------------------------
    // W5. STAFF SCYTHE SHIFT — 12t, climax 6t
    // Crisp wrist flip / diagonal shaft spin transforming Staff <-> Scythe cleanly.
    // -------------------------------------------------------------------------
    private static BranchChoreography buildStaffScytheShift() {
        List<ThirdPersonKeyframe> tp = List.of(
                new ThirdPersonKeyframe(0.00f, Easing.LINEAR,
                        2.0f, -6.0f, 0.0f, -0.02f, -1.0f, 4.0f,
                        bp(-32.0f, -6.0f, 6.0f), bp(-14.0f, 8.0f, -4.0f),
                        bp(4.0f, 0.0f, 2.0f), bp(-4.0f, 0.0f, -2.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.25f, Easing.EASE_IN_CUBIC,
                        4.0f, -18.0f, -4.0f, -0.05f, -2.0f, 14.0f,
                        bp(-76.0f, -34.0f, -24.0f, -0.4f, 0.0f, -0.8f),
                        bp(-42.0f, 20.0f, -14.0f),
                        bp(8.0f, 2.0f, 4.0f), bp(-8.0f, -2.0f, -4.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        -4.0f, 18.0f, 4.0f, -0.03f, 2.0f, -14.0f,
                        bp(-102.0f, 42.0f, 36.0f, 0.4f, -0.2f, -1.0f),
                        bp(-52.0f, 26.0f, -18.0f),
                        bp(-10.0f, -2.0f, 4.0f), bp(10.0f, 2.0f, -4.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.72f, Easing.EASE_OUT_CUBIC,
                        4.0f, 10.0f, 2.0f, -0.02f, -2.0f, -8.0f,
                        bp(-58.0f, 18.0f, 18.0f), bp(-28.0f, 12.0f, -8.0f),
                        bp(-4.0f, 0.0f, 2.0f), bp(4.0f, 0.0f, -2.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(0.88f, Easing.EASE_OUT_CUBIC,
                        2.0f, 3.0f, 0.0f, -0.01f, 0.0f, -2.0f,
                        bp(-20.0f, 4.0f, 4.0f), bp(-10.0f, 4.0f, -2.0f),
                        bp(0.0f, 0.0f, 0.0f), bp(0.0f, 0.0f, 0.0f),
                        0.0f, 0.0f),
                new ThirdPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                        BonePose.ZERO, BonePose.ZERO, BonePose.ZERO, BonePose.ZERO,
                        0.0f, 0.0f));

        List<FirstPersonKeyframe> fp = List.of(
                new FirstPersonKeyframe(0.00f, Easing.LINEAR,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.25f, Easing.EASE_IN_CUBIC,
                        hp(0.32f, -0.34f, -0.74f, -28.0f, 36.0f, 48.0f),
                        hp(-0.36f, -0.46f, -0.70f, 12.0f, 26.0f, -16.0f),
                        false, -1.6f, 0.8f, -1.2f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.50f, Easing.SNAP_STRIKE,
                        hp(0.38f, -0.26f, -0.78f, 52.0f, -48.0f, -110.0f),
                        hp(-0.42f, -0.48f, -0.68f, 8.0f, 20.0f, -14.0f),
                        false, 2.0f, -1.0f, 2.2f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.72f, Easing.EASE_OUT_CUBIC,
                        hp(0.56f, -0.38f, -0.72f, 16.0f, -14.0f, -18.0f),
                        hp(-0.52f, -0.54f, -0.64f, 6.0f, 12.0f, -10.0f),
                        false, 0.8f, -0.3f, 0.8f, 0.0f, 0.0f),
                new FirstPersonKeyframe(0.88f, Easing.EASE_OUT_CUBIC,
                        hp(0.54f, -0.44f, -0.69f, 4.0f, -4.0f, -4.0f),
                        hp(-0.55f, -0.56f, -0.64f, 6.0f, 10.0f, -8.0f),
                        false, 0.2f, 0.0f, 0.2f, 0.0f, 0.0f),
                new FirstPersonKeyframe(1.00f, Easing.EASE_IN_OUT_CUBIC,
                        HandPose.NEUTRAL_MAIN, HandPose.NEUTRAL_OFF,
                        false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        return new BranchChoreography(STAFF_SCYTHE_SHIFT, 12, 6, 0xF4CB73, 0xB074FF, false, tp, fp);
    }
}
