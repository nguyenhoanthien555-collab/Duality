package com.ember.duality.worldgen.shrine;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * The three Overworld Mid-Game Mini-Boss Shrines.
 * Pure Minecraft-free metadata enum so worldgen contract tests can verify ids, HP, names, and loot tables.
 */
public enum OverworldShrineType {
    SUNLIT_OBELISK(
            "sunlit_obelisk",
            "Sunlit Warden",
            200.0,
            13.0,
            10.0,
            "duality:chests/shrines/sunlit_obelisk",
            1
    ),
    UMBRAL_CAIRN(
            "umbral_cairn",
            "Umbral Reaver",
            220.0,
            14.0,
            8.0,
            "duality:chests/shrines/umbral_cairn",
            1
    ),
    EQUINOX_WAYSHRINE(
            "equinox_wayshrine",
            "Equinox Arbiter",
            250.0,
            16.0,
            12.0,
            "duality:chests/shrines/equinox_wayshrine",
            2
    );

    private final String structureId;
    private final String guardianName;
    private final double guardianMaxHealth;
    private final double guardianAttackDamage;
    private final double guardianArmor;
    private final String chestLootTable;
    private final int chestCount;

    OverworldShrineType(String structureId, String guardianName, double guardianMaxHealth,
                        double guardianAttackDamage, double guardianArmor,
                        String chestLootTable, int chestCount) {
        this.structureId = structureId;
        this.guardianName = guardianName;
        this.guardianMaxHealth = guardianMaxHealth;
        this.guardianAttackDamage = guardianAttackDamage;
        this.guardianArmor = guardianArmor;
        this.chestLootTable = chestLootTable;
        this.chestCount = chestCount;
    }

    public String structureId() { return structureId; }
    public String guardianName() { return guardianName; }
    public double guardianMaxHealth() { return guardianMaxHealth; }
    public double guardianAttackDamage() { return guardianAttackDamage; }
    public double guardianArmor() { return guardianArmor; }
    public String chestLootTable() { return chestLootTable; }
    public int chestCount() { return chestCount; }

    @Nullable
    public static OverworldShrineType fromId(@Nullable String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        String norm = id.trim().toLowerCase(Locale.ROOT);
        for (OverworldShrineType t : values()) {
            if (t.structureId.equals(norm)) {
                return t;
            }
        }
        return null;
    }
}
