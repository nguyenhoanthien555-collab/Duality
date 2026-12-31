package com.ember.duality.skilltree;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * The 12 committed Anime Skill Tree branches.
 *
 * <p>Once a player unlocks Node 0 of any branch, the other 11 branches are strictly locked until
 * a {@code Reincarnation Seal} is shattered to refund 100% of earned Skill Points.</p>
 *
 * <p>Pure Java (Minecraft-free) so every contract test and client/server layer shares one source
 * of truth.</p>
 */
public enum AnimeBranchId {

    BLACK_FLASH(
            "black_flash",
            "Black Flash",
            "Path of the Black Flash",
            "Itadori Yuji (JJK)",
            0xFFD92646,
            0xFF3FA9F5,
            34,
            19,
            32.0,
            180,
            CastMode.HOLD_CHARGE,
            0.0
    ),
    HEAVENLY_FLASH(
            "heavenly_flash",
            "Heavenly Flash",
            "Path of Heavenly Restriction",
            "Toji Fushiguro (JJK)",
            0xFF9E3DFF,
            0xFF1A0A14,
            22,
            10,
            28.0,
            140,
            CastMode.HOLD_CHARGE,
            0.0
    ),
    HOLLOW_COLLAPSE(
            "hollow_collapse",
            "Hollow Collapse",
            "Path of the Limitless",
            "Gojo Satoru (JJK)",
            0xFFA23BFF,
            0xFF3BE8FF,
            40,
            27,
            70.0,
            320,
            CastMode.HOLD_CHARGE,
            0.0
    ),
    GETSUGA_ECLIPSE(
            "getsuga_eclipse",
            "Getsuga Eclipse",
            "Path of the Moon Fang",
            "Ichigo Kurosaki (Bleach)",
            0xFFE61C3C,
            0xFF11070C,
            30,
            17,
            45.0,
            200,
            CastMode.HOLD_CHARGE,
            0.0
    ),
    SENBONZAKURA_BLOOM(
            "senbonzakura_bloom",
            "Senbonzakura Bloom",
            "Path of Thousand Petals",
            "Byakuya Kuchiki (Bleach)",
            0xFFFF9CC9,
            0xFFFFD9EC,
            36,
            18,
            55.0,
            260,
            CastMode.TOGGLE_DRAIN,
            15.0
    ),
    RASENSHURIKEN_SPIRAL(
            "rasenshuriken_spiral",
            "Rasenshuriken",
            "Path of the Wind Spiral",
            "Naruto Uzumaki (Naruto)",
            0xFF4BE8FF,
            0xFFE8FBFF,
            38,
            25,
            65.0,
            300,
            CastMode.HOLD_CHARGE,
            0.0
    ),
    CHIDORI_RAIKIRI(
            "chidori_raikiri",
            "Chidori Raikiri",
            "Path of the Thousand Birds",
            "Sasuke / Kakashi (Naruto)",
            0xFF66D9FF,
            0xFFFFFFFF,
            32,
            19,
            48.0,
            220,
            CastMode.HOLD_CHARGE,
            0.0
    ),
    SOLAR_JUDGMENT(
            "solar_judgment",
            "Solar Judgment",
            "Path of the Sun Breather",
            "Yoriichi / Vergil",
            0xFFFF8C24,
            0xFFFFE57A,
            34,
            15,
            58.0,
            260,
            CastMode.HOLD_CHARGE,
            0.0
    ),
    CONQUEROR_WRATH(
            "conqueror_wrath",
            "Conqueror's Wrath",
            "Path of the Supreme King",
            "Luffy / Shanks (One Piece)",
            0xFFD91E2A,
            0xFF12080E,
            34,
            21,
            55.0,
            260,
            CastMode.HOLD_CHARGE,
            0.0
    ),
    AZURE_LOTUS_DOMAIN(
            "azure_lotus_domain",
            "Azure Lotus Domain",
            "Path of the Azure Lotus",
            "Han Li / Wang Lin (Xianxia)",
            0xFF2FF0C8,
            0xFFB8FFF0,
            34,
            18,
            65.0,
            320,
            CastMode.TOGGLE_DRAIN,
            16.0
    ),
    EQUINOX_FURY_LOTUS(
            "equinox_fury_lotus",
            "Equinox Fury Lotus",
            "Path of the Heavenly Flame",
            "Xiao Yan (BTTH)",
            0xFFFF5E1A,
            0xFF9E38FF,
            38,
            24,
            65.0,
            300,
            CastMode.HOLD_CHARGE,
            0.0
    ),
    SOVEREIGN_ASTRAL_AVATAR(
            "sovereign_astral_avatar",
            "Sovereign Astral Avatar",
            "Path of the Immortal Body",
            "Shi Hao / Wukong",
            0xFFFFD54F,
            0xFFFFF4C2,
            32,
            16,
            60.0,
            360,
            CastMode.TOGGLE_DRAIN,
            14.0
    );

    /** Casting input mode for the Capstone Ultimate on {@code V}. */
    public enum CastMode {
        /** Hold {@code V} to charge mana and release for a mana-scaled burst. */
        HOLD_CHARGE,
        /** Tap {@code V} to toggle a continuous mana-draining domain/aura on or off. */
        TOGGLE_DRAIN
    }

    private static final AnimeBranchId[] VALUES = values();
    private static final Map<String, AnimeBranchId> BY_ID;

    static {
        Map<String, AnimeBranchId> map = new HashMap<>(VALUES.length * 2);
        for (AnimeBranchId branch : VALUES) {
            map.put(branch.id, branch);
        }
        BY_ID = Collections.unmodifiableMap(map);
    }

    private final String id;
    private final String displayName;
    private final String pathTitle;
    private final String originLabel;
    private final int primaryRgb;
    private final int secondaryRgb;
    private final int animDurationTicks;
    private final int climaxTick;
    private final double manaCost;
    private final int cooldownTicks;
    private final CastMode castMode;
    private final double drainManaPerSec;

    AnimeBranchId(String id,
                  String displayName,
                  String pathTitle,
                  String originLabel,
                  int primaryRgb,
                  int secondaryRgb,
                  int animDurationTicks,
                  int climaxTick,
                  double manaCost,
                  int cooldownTicks,
                  CastMode castMode,
                  double drainManaPerSec) {
        this.id = id;
        this.displayName = displayName;
        this.pathTitle = pathTitle;
        this.originLabel = originLabel;
        this.primaryRgb = primaryRgb;
        this.secondaryRgb = secondaryRgb;
        this.animDurationTicks = animDurationTicks;
        this.climaxTick = climaxTick;
        this.manaCost = manaCost;
        this.cooldownTicks = cooldownTicks;
        this.castMode = castMode;
        this.drainManaPerSec = drainManaPerSec;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String pathTitle() {
        return pathTitle;
    }

    public String originLabel() {
        return originLabel;
    }

    public int primaryRgb() {
        return primaryRgb;
    }

    public int secondaryRgb() {
        return secondaryRgb;
    }

    public int animDurationTicks() {
        return animDurationTicks;
    }

    public int climaxTick() {
        return climaxTick;
    }

    public double manaCost() {
        return manaCost;
    }

    public int cooldownTicks() {
        return cooldownTicks;
    }

    public CastMode castMode() {
        return castMode;
    }

    public double drainManaPerSec() {
        return drainManaPerSec;
    }

    /** Looks up a branch by its exact snake_case ID, or returns {@code null} if unknown/blank. */
    public static AnimeBranchId byId(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        return BY_ID.get(id);
    }

    /** Returns the branch at {@code ord}, or {@code null} when out of range. */
    public static AnimeBranchId byOrdinalSafe(int ord) {
        if (ord < 0 || ord >= VALUES.length) {
            return null;
        }
        return VALUES[ord];
    }
}
