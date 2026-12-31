package com.ember.duality.worldgen.spire;

/**
 * Parametric architecture &amp; chamber constants for the monumental cruciform Gothic
 * <b>Celestial Cathedral</b> (inspired by {@code WardenDepthsPiece}):
 * Twin Bell Towers, West/East Transepts, Flying Buttresses, Pitched Stair Roofs,
 * Soaring Crossing Spire, Rose Windows, and a 56-block Circular Boss Amphitheater Arena.
 */
public final class CelestialSpireLayout {

    public static final int BASE_ISLAND_Y = 152;
    public static final int FLOOR_Y = 176;
    public static final int COURTYARD_Y = FLOOR_Y;
    public static final int CLOISTER_Y = FLOOR_Y;
    public static final int SANCTUM_Y = FLOOR_Y;

    // Backwards-compatible radii referenced by compass/tests
    public static final int BASE_RADIUS = 12;
    public static final int COURTYARD_RADIUS = 15;
    public static final int CLOISTER_RADIUS = 19;
    public static final int SANCTUM_RADIUS = 28;

    // Z-ranges relative to structure center (cz)
    public static final int NARTHEX_Z_MIN = 54, NARTHEX_Z_MAX = 72, NARTHEX_HALF_W = 11, NARTHEX_H = 16;
    public static final int NAVE_Z_MIN = 26, NAVE_Z_MAX = 54, NAVE_HALF_W = 15, NAVE_H = 20;
    public static final int CLOISTER_Z_MIN = -2, CLOISTER_Z_MAX = 26, CLOISTER_HALF_W = 16, CLOISTER_H = 21;
    public static final int TRANSEPT_HALF_W = 36;
    public static final int TRANSEPT_Z_MIN = 2, TRANSEPT_Z_MAX = 22, TRANSEPT_H = 18;
    public static final int CHOIR_Z_MIN = -30, CHOIR_Z_MAX = -2, CHOIR_HALF_W = 17, CHOIR_H = 20;
    public static final int SANCTUM_Z_MIN = -88, SANCTUM_Z_MAX = -30, SANCTUM_HALF_W = 28, SANCTUM_H = 26;
    public static final int VAULT_Z_MIN = -100, VAULT_Z_MAX = -87, VAULT_HALF_W = 10, VAULT_H = 12;
    public static final int VAULT_GATE_Z = -87;
    public static final int VAULT_CENTER_Z = -94;

    public static final int SANCTUM_CENTER_Z = -59;
    public static final int MIN_PROTECTION_Y = BASE_ISLAND_Y - 4;
    public static final int MAX_PROTECTION_Y = FLOOR_Y + 62; // Includes soaring crossing spire & finials

    // Sealed Golden Gate Z coordinates
    public static final int GATE1_Z = NAVE_Z_MIN;       // +26
    public static final int GATE2_Z = CLOISTER_Z_MIN;   // -2
    public static final int GATE3_Z = CHOIR_Z_MIN;      // -30

    // Bitmask flags in CelestialSpireData
    public static final int ROOM_NAVE = 1;
    public static final int ROOM_CLOISTER = 2;
    public static final int ROOM_CHOIR = 4;

    private CelestialSpireLayout() {}

    /** True when {@code pos} lies within any Cathedral hall, transept, tower, spire, or island shell. */
    public static boolean isInsideAnyHall(int cx, int cz, int x, int y, int z, int pad) {
        if (y < MIN_PROTECTION_Y - pad || y > MAX_PROTECTION_Y + pad) return false;
        int dx = Math.abs(x - cx);
        int dz = z - cz;
        // Floating sky island keel beneath the cathedral
        if (y < FLOOR_Y && dx <= SANCTUM_HALF_W + pad && dz >= VAULT_Z_MIN - pad && dz <= NARTHEX_Z_MAX + 8 + pad) {
            return true;
        }
        // Main halls + pitched roofs/spires
        if (inHall(dx, dz, y, NARTHEX_HALF_W + 8, NARTHEX_Z_MIN, NARTHEX_Z_MAX + 8, 48, pad)) return true;
        if (inHall(dx, dz, y, NAVE_HALF_W + 4, NAVE_Z_MIN, NAVE_Z_MAX, NAVE_H + 10, pad)) return true;
        if (inHall(dx, dz, y, CLOISTER_HALF_W + 2, CLOISTER_Z_MIN, CLOISTER_Z_MAX, 56, pad)) return true;
        if (inHall(dx, dz, y, TRANSEPT_HALF_W + 1, TRANSEPT_Z_MIN, TRANSEPT_Z_MAX, TRANSEPT_H + 10, pad)) return true;
        if (inHall(dx, dz, y, CHOIR_HALF_W + 4, CHOIR_Z_MIN, CHOIR_Z_MAX, CHOIR_H + 10, pad)) return true;
        if (inHall(dx, dz, y, VAULT_HALF_W + 2, VAULT_Z_MIN, VAULT_Z_MAX, VAULT_H + 6, pad)) return true;
        return inHall(dx, dz, y, SANCTUM_HALF_W + 4, SANCTUM_Z_MIN - 2, SANCTUM_Z_MAX, SANCTUM_H + 18, pad);
    }

    private static boolean inHall(int absDx, int dz, int y, int halfW, int zMin, int zMax, int h, int pad) {
        return absDx <= halfW + pad
                && dz >= zMin - pad && dz <= zMax + pad
                && y >= FLOOR_Y - 2 - pad && y <= FLOOR_Y + h + pad;
    }
}
