package com.ember.duality.entity.mob;

/** Server ticks from the start of a cast. Travel times start at release instead. */
public final class MobAttackTiming {
    private MobAttackTiming() {}

    public static final int BOLT_RELEASE = 16;
    public static final int BOLT_FLIGHT = 8;
    public static final int NOVA = 22;
    public static final int SLASH = 6;
    public static final int REND_RELEASE = 12;
    public static final int REND_FLIGHT = 5;
    public static final int SWEEP = 8;
    public static final int BASH = 10;
    public static final int JOUST_RELEASE = 16;
    public static final int JOUST_DASH = 10;
    public static final int CHANT = 23;
    public static final int WARD_PULSE = 9;
    public static final int STARFALL = 20;
    public static final int PILLAR_SPACING = 6;

    public static float progress(float age, int ticks) {
        return Math.min(1f, Math.max(0f, age / ticks));
    }
}
