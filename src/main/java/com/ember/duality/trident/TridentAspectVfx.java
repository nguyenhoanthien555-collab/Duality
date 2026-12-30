package com.ember.duality.trident;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * The nine Aspects' shared VFX language: ONE bounded emission vocabulary — the dormant core pulse,
 * the command wake, the detach burst, the flight trail, the impact burst and the reassembly
 * flourish — whose <em>character</em> is the only thing that varies per Aspect. The character is
 * two things and no more: a tinted core mote drawn straight from the Aspect's own
 * {@link TridentAspect#accentColor()} (the same colour the tooltip and the water texture use, so
 * the weapon reads as one object in one colour), and one element-signature vanilla particle
 * ({@link Signature}). There is no per-Aspect gameplay here, no new particle framework, and no
 * per-Aspect class: nine simple configurations, one table.
 *
 * <p><b>The metal stays metal.</b> Glow originates from the core mote, the short-lived element
 * signature and the bounded bursts — never a full-weapon emission. Nothing here is persistent, has
 * an unbounded lifetime, scans the world, or lights the block grid.
 *
 * <p><b>No LightningBolt, ever.</b> Stormcall (Lightning) is {@link ParticleTypes#ELECTRIC_SPARK} —
 * a particle. This class references no entity type at all, so no Aspect's spectacle can ever be a
 * {@code LightningBolt}, which sets fires and breaks blocks.
 *
 * <p><b>Server-authoritative, single emission.</b> Every method is a bounded server-side
 * {@link ServerLevel#sendParticles} call — the mod's dominant, multiplayer-safe particle path,
 * which replicates to tracking clients by itself. There is no client {@code addParticle} here, so
 * the emission is never doubled.
 *
 * <p><b>Bootstrap-free by construction.</b> The per-Aspect table maps an Aspect id path (a String)
 * to a {@link Signature} enum; the enum resolves to a concrete {@link ParticleOptions} only inside
 * the emit methods, which run in-world. Nothing here holds a static {@code ParticleTypes} field, so
 * the table and its colour maths load headless for the Phase 2.7 unit tests.
 */
public final class TridentAspectVfx {

    private TridentAspectVfx() {}

    /**
     * The per-element particle character. Deliberately resolved to a vanilla particle only at emit
     * time (in-world) so this enum, and the whole class, loads without a bootstrapped registry.
     */
    public enum Signature {
        WATER, FIRE, EARTH, LIGHTNING, ICE, NATURE, LIGHT, DARKNESS, WIND;

        /** The element's signature vanilla particle. LIGHTNING is a spark — never a LightningBolt entity. */
        public ParticleOptions particle() {
            return switch (this) {
                case WATER -> ParticleTypes.SPLASH;
                case FIRE -> ParticleTypes.FLAME;
                case EARTH -> ParticleTypes.POOF;
                case LIGHTNING -> ParticleTypes.ELECTRIC_SPARK;
                case ICE -> ParticleTypes.SNOWFLAKE;
                case NATURE -> ParticleTypes.HAPPY_VILLAGER;
                case LIGHT -> ParticleTypes.END_ROD;
                case DARKNESS -> ParticleTypes.PORTAL;
                case WIND -> ParticleTypes.CLOUD;
            };
        }
    }

    // ---- Phase 2.7 performance budget: bounded counts, named so the suite can pin them ----
    // The vision diet (owner feedback: the trail fogged the aim behind the strike): the flight
    // trail is a single mote every third tick - roughly a 66% density cut from the old
    // two-motes-every-two-ticks - and the one-shot bursts dropped by a third (6 -> 4) with the
    // flesh accent halved (4 -> 2) so the impact still reads without a spray. Dormant and command
    // were already minimal and stay untouched.
    /** DORMANT: a single tinted core mote at the held weapon, no more. */
    public static final int DORMANT_PARTICLES = 1;
    /** DORMANT throttle: at most one idle pulse per this many ticks (the spec's idle ceiling). */
    public static final int DORMANT_INTERVAL_TICKS = 60;
    /** COMMAND: one core mote per throttled charge tick. */
    public static final int COMMAND_PARTICLES = 1;
    /** COMMAND throttle: a charge mote at most every this many ticks. */
    public static final int COMMAND_INTERVAL_TICKS = 2;
    /** ACTIVE flight trail: at most this many particles per trail event. */
    public static final int TRAIL_PARTICLES = 1;
    /** Trail cadence: a trail event at most every this many ticks (the spec's trail budget). */
    public static final int TRAIL_INTERVAL_TICKS = 3;
    /** DETACH burst: total particles, bounded. */
    public static final int DETACH_PARTICLES = 4;
    /** IMPACT burst: total particles, bounded. */
    public static final int IMPACT_PARTICLES = 4;
    /** REASSEMBLE flourish: total particles, bounded. */
    public static final int REASSEMBLE_PARTICLES = 4;
    /** IMPACT flesh accent: a tight crit spray on entity hits only, bounded. */
    public static final int IMPACT_FLESH_ACCENT_PARTICLES = 2;

    /** Aspect id path -> element signature. Nine simple configurations, one table. */
    private static final Map<String, Signature> PROFILES = new HashMap<>();
    static {
        PROFILES.put("water", Signature.WATER);
        PROFILES.put("fire", Signature.FIRE);
        PROFILES.put("earth", Signature.EARTH);
        PROFILES.put("lightning", Signature.LIGHTNING);
        PROFILES.put("ice", Signature.ICE);
        PROFILES.put("nature", Signature.NATURE);
        PROFILES.put("light", Signature.LIGHT);
        PROFILES.put("darkness", Signature.DARKNESS);
        PROFILES.put("wind", Signature.WIND);
    }

    /** True iff this Aspect id path has a profile — the test proves every registered Aspect does. */
    public static boolean hasProfile(String path) {
        return PROFILES.containsKey(path);
    }

    /** The Aspect's element signature, or {@link Signature#WATER} as a safe non-null default. Never null. */
    public static Signature signatureFor(TridentAspect aspect) {
        if (aspect == null) {
            return Signature.WATER;
        }
        return PROFILES.getOrDefault(aspect.id().getPath(), Signature.WATER);
    }

    /** accentColor (0xRRGGBB) -> normalized RGB. Pure maths, unit-tested headless. */
    public static float[] rgb(int color) {
        return new float[] {
                ((color >> 16) & 0xFF) / 255.0F,
                ((color >> 8) & 0xFF) / 255.0F,
                (color & 0xFF) / 255.0F
        };
    }

    /** The Aspect's tinted core mote — the universal colour seam, the same colour the tooltip uses. */
    private static DustParticleOptions coreDust(TridentAspect aspect) {
        float[] c = rgb(aspect == null ? 0xFFFFFF : aspect.accentColor());
        return new DustParticleOptions(new Vector3f(c[0], c[1], c[2]), 0.45F);
    }

    // ---- bounded, server-side emissions: the whole per-state vocabulary ----

    /** DORMANT — a single tinted core mote at the held weapon. Caller throttles to the idle interval. */
    public static void emitDormant(ServerLevel level, TridentAspect aspect, double x, double y, double z) {
        level.sendParticles(coreDust(aspect), x, y, z, DORMANT_PARTICLES, 0.03, 0.03, 0.03, 0.0);
    }

    /** COMMAND — the weapon wakes: a core mote gathering at the hand through the charge. */
    public static void emitCommand(ServerLevel level, TridentAspect aspect, double x, double y, double z) {
        level.sendParticles(coreDust(aspect), x, y, z, COMMAND_PARTICLES, 0.08, 0.08, 0.08, 0.01);
    }

    /** DETACH — the prongs snap into flight: a bounded burst of core mote plus element signature. */
    public static void emitDetach(ServerLevel level, TridentAspect aspect, double x, double y, double z) {
        level.sendParticles(coreDust(aspect), x, y, z, DETACH_PARTICLES / 2, 0.15, 0.15, 0.15, 0.02);
        level.sendParticles(signatureFor(aspect).particle(), x, y, z,
                DETACH_PARTICLES / 2, 0.15, 0.15, 0.15, 0.02);
    }

    /**
     * ACTIVE — the flight trail: a single tinted core mote per event. The vision diet removed the
     * element-signature mote the old outbound trail stacked on top of the core — two motes every
     * second tick was the fog the owner aimed through. The core keeps the Aspect's colour on the
     * flight path; the element's character still lands with the detach and impact bursts.
     */
    public static void emitTrail(ServerLevel level, TridentAspect aspect,
                                 double x, double y, double z) {
        level.sendParticles(coreDust(aspect), x, y, z, TRAIL_PARTICLES, 0.02, 0.02, 0.02, 0.0);
    }

    /** IMPACT — the strike lands: a bounded, element-flavoured burst. */
    public static void emitImpact(ServerLevel level, TridentAspect aspect, double x, double y, double z) {
        level.sendParticles(signatureFor(aspect).particle(), x, y, z,
                IMPACT_PARTICLES / 2, 0.3, 0.3, 0.3, 0.05);
        level.sendParticles(coreDust(aspect), x, y, z, IMPACT_PARTICLES / 2, 0.25, 0.25, 0.25, 0.02);
    }

    /**
     * The visceral flesh accent — a tight burst of vanilla {@link ParticleTypes#CRIT} marking the
     * pierce, on entity hits only (a block hit never reaches this call). Element-agnostic on purpose:
     * the Aspect's own colour already rides {@link #emitImpact}, so this is purely the "it bit into
     * something" read. Server-side and bounded to {@link #IMPACT_FLESH_ACCENT_PARTICLES}, so a mob hit
     * is a sharp spray, never a particle storm, and never sight-blocking.
     */
    public static void emitFleshImpactAccent(ServerLevel level, double x, double y, double z) {
        level.sendParticles(ParticleTypes.CRIT, x, y, z,
                IMPACT_FLESH_ACCENT_PARTICLES, 0.15, 0.2, 0.15, 0.08);
    }

    /** REASSEMBLE — the head re-seats on the waiting shaft: a converging core flourish at the hand. */
    public static void emitReassemble(ServerLevel level, TridentAspect aspect, double x, double y, double z) {
        level.sendParticles(coreDust(aspect), x, y, z, REASSEMBLE_PARTICLES, 0.2, 0.2, 0.2, 0.0);
    }
}
