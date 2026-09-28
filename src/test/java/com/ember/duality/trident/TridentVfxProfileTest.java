package com.ember.duality.trident;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 2.7 — the universal trident VFX/SFX contract. The brief: ONE weapon platform, NINE elemental
 * identities, where the <em>only</em> per-Aspect thing is character — a tinted core mote in the
 * Aspect's own {@link TridentAspect#accentColor()} plus one element-signature vanilla particle — never
 * a per-Aspect class, a new particle framework, or a second sound framework.
 *
 * <p>What this suite proves splits along the same bootstrap seam the rest of the trident tests hit.
 * {@link TridentAspectVfx} is bootstrap-free by construction — its per-Aspect table is a
 * {@code String -> Signature} map and its colour maths are pure — so the data and the performance
 * budget are exercised for real, headless. The <em>wiring</em> (which state emits which beat, which
 * sound the throw plays) lives in the item and entity classes, which throw {@code Not bootstrapped}
 * in a plain unit test, so it is pinned against the source those two classes actually compile from —
 * the same technique {@link TridentWholeThrowTest} uses for the throw contract.
 *
 * <p>The {@code LightningBolt} guard is deliberately precise. Both source files name
 * {@code LightningBolt} in prose — precisely to explain that Stormcall is a spark and never the
 * fire-setting, block-breaking entity — so the guard forbids the two things that would actually
 * summon one ({@code new LightningBolt}, {@code LIGHTNING_BOLT}), not the word.
 */
@DisplayName("Primordial Trident VFX/SFX vocabulary (Phase 2.7)")
class TridentVfxProfileTest {

    private static final Path SRC = Path.of("src", "main", "java", "com", "ember", "duality", "trident");
    private static final Path VFX = SRC.resolve("TridentAspectVfx.java");
    private static final Path ITEM = SRC.resolve("PrimordialTridentItem.java");
    private static final Path ENTITY = SRC.resolve("TridentStrikeEntity.java");

    private static String read(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    // ----------------------------------------------------------------------------------------------------
    // The per-Aspect table: every registered Aspect has a character, and the nine are distinct.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("every registered Aspect resolves to a non-null VFX signature")
    void everyRegisteredAspectHasASignature() {
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            assertTrue(TridentAspectVfx.hasProfile(aspect.id().getPath()),
                    "Aspect " + aspect.id() + " has no VFX profile — its trident would fall back to Water");
            assertNotNull(TridentAspectVfx.signatureFor(aspect),
                    "signatureFor(" + aspect.id() + ") must never be null");
        }
    }

    @Test
    @DisplayName("the nine Aspects carry nine distinct element signatures")
    void theNineAspectsHaveDistinctSignatures() {
        Set<TridentAspectVfx.Signature> seen = EnumSet.noneOf(TridentAspectVfx.Signature.class);
        int aspects = 0;
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            seen.add(TridentAspectVfx.signatureFor(aspect));
            aspects++;
        }
        assertEquals(9, aspects, "the registry must carry all nine Aspects");
        assertEquals(9, seen.size(),
                "nine Aspects must map to nine distinct signatures — no two elements share a character");
    }

    @Test
    @DisplayName("an unknown or null Aspect degrades to the Water signature, never to null")
    void unknownAspectDegradesToWater() {
        assertEquals(TridentAspectVfx.Signature.WATER, TridentAspectVfx.signatureFor(null),
                "a null Aspect must fall back to a safe non-null default");
        TridentAspect bogus = new TridentAspect(
                new net.minecraft.resources.ResourceLocation("duality", "not_an_element"),
                new net.minecraft.resources.ResourceLocation("duality", "not_an_element"),
                0x000000, "item.duality.not_an_element_trident", false);
        assertFalse(TridentAspectVfx.hasProfile(bogus.id().getPath()),
                "a path with no profile must report none");
        assertEquals(TridentAspectVfx.Signature.WATER, TridentAspectVfx.signatureFor(bogus),
                "an Aspect with no profile must fall back to Water, not crash or return null");
    }

    // ----------------------------------------------------------------------------------------------------
    // The colour seam: accentColor is the one canonical trident colour, decoded by pure maths.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("rgb() decodes an 0xRRGGBB accent into the three normalized channels")
    void rgbDecodesAccentChannels() {
        float[] water = TridentAspectVfx.rgb(0x3FD8FF);
        assertEquals(0x3F / 255.0F, water[0], 1e-6, "red channel");
        assertEquals(0xD8 / 255.0F, water[1], 1e-6, "green channel");
        assertEquals(0xFF / 255.0F, water[2], 1e-6, "blue channel");

        float[] black = TridentAspectVfx.rgb(0x000000);
        assertArrayEqualsExact(new float[] {0F, 0F, 0F}, black);
        float[] white = TridentAspectVfx.rgb(0xFFFFFF);
        assertArrayEqualsExact(new float[] {1F, 1F, 1F}, white);
    }

    @Test
    @DisplayName("every Aspect's accent decodes to three channels in [0,1] and round-trips")
    void everyAspectAccentRoundTrips() {
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            float[] c = TridentAspectVfx.rgb(aspect.accentColor());
            assertEquals(3, c.length, aspect.id() + ": rgb must be three channels");
            for (float channel : c) {
                assertTrue(channel >= 0F && channel <= 1F,
                        aspect.id() + ": every channel must be normalized into [0,1]");
            }
            int reencoded = (Math.round(c[0] * 255F) << 16)
                    | (Math.round(c[1] * 255F) << 8)
                    | Math.round(c[2] * 255F);
            assertEquals(aspect.accentColor(), reencoded,
                    aspect.id() + ": the colour must survive the decode without drift");
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // The performance contract: every emission count is bounded and every cadence is throttled.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("every emission budget is bounded and every cadence is throttled to the spec")
    void performanceBudgetsAreBounded() {
        // Idle: at most one mote per 60 ticks — the spec's idle ceiling.
        assertEquals(1, TridentAspectVfx.DORMANT_PARTICLES, "dormant is a single mote");
        assertTrue(TridentAspectVfx.DORMANT_INTERVAL_TICKS >= 60,
                "the idle pulse must be throttled to no more than one per 60 ticks");
        // Command: one mote, throttled.
        assertEquals(1, TridentAspectVfx.COMMAND_PARTICLES, "command is a single mote per throttled tick");
        assertTrue(TridentAspectVfx.COMMAND_INTERVAL_TICKS >= 2, "the command mote must be throttled");
        // Trail: the vision diet (owner feedback — the old two-motes-every-two-ticks fogged the aim
        // behind the strike): a single mote, spaced at least every third tick.
        assertEquals(1, TridentAspectVfx.TRAIL_PARTICLES,
                "the flight trail is a single mote - more was the fog over the aim");
        assertTrue(TridentAspectVfx.TRAIL_INTERVAL_TICKS >= 3,
                "the trail must be spaced at least every third tick - every second tick was the fog");
        // Bursts: bounded, one-shot, dieted by a third from the Phase 2.7 numbers.
        assertTrue(TridentAspectVfx.DETACH_PARTICLES <= 4, "the detach burst is bounded");
        assertTrue(TridentAspectVfx.IMPACT_PARTICLES <= 4, "the impact burst is bounded");
        assertTrue(TridentAspectVfx.REASSEMBLE_PARTICLES <= 4, "the reassemble flourish is bounded");
        // The flesh accent is an entity-hit-only extra; halved with the diet so a mob hit is a
        // sharp tick of spray, never a particle storm.
        assertTrue(TridentAspectVfx.IMPACT_FLESH_ACCENT_PARTICLES <= 2,
                "the flesh-impact accent must stay bounded at the dieted count");
        // None may be non-positive — an empty burst is a silent bug, a negative count throws in-world.
        for (int budget : new int[] {
                TridentAspectVfx.DORMANT_PARTICLES, TridentAspectVfx.COMMAND_PARTICLES,
                TridentAspectVfx.TRAIL_PARTICLES, TridentAspectVfx.DETACH_PARTICLES,
                TridentAspectVfx.IMPACT_PARTICLES, TridentAspectVfx.REASSEMBLE_PARTICLES,
                TridentAspectVfx.IMPACT_FLESH_ACCENT_PARTICLES}) {
            assertTrue(budget >= 1, "every emission must spawn at least one particle");
        }
    }

    /**
     * The count argument of a {@code sendParticles} call — the integer that precedes the four
     * spread/speed floats. Written against the call shape every behavior proc uses.
     */
    private static final Pattern PROC_COUNT =
            Pattern.compile("\\b(\\d+),\\s*[0-9.]+,\\s*[0-9.]+,\\s*[0-9.]+,\\s*[0-9.]+\\)");

    @Test
    @DisplayName("every aspect behavior proc emits at most six particles per impact")
    void aspectBehaviorProcsStayUnderTheImpactCap() throws IOException {
        // The vision diet audited the nine behavior classes' own sendParticles calls: each fires
        // once per proc on top of the shared impact vocabulary (impact burst + flesh accent), and
        // any drifting back over six doubles the hit's particle cost behind the thrower's aim -
        // Ice shipped sixteen at the audit. Parsed from source because the behavior classes throw
        // Not bootstrapped headless, the same seam the rest of the wiring pins use.
        List<String> offenders = new ArrayList<>();
        try (var files = Files.list(SRC)) {
            for (Path file : files.sorted().toList()) {
                String name = file.getFileName().toString();
                if (!name.endsWith("TridentAspectBehavior.java")) continue;
                String src = read(file);
                int i = src.indexOf("sendParticles(");
                while (i >= 0) {
                    String tail = src.substring(i, Math.min(src.length(), i + 220));
                    Matcher m = PROC_COUNT.matcher(tail);
                    assertTrue(m.find(), name + " has a sendParticles call whose count could not be "
                            + "parsed - update the pin when the call shape changes: "
                            + tail.split("\\n")[0]);
                    int count = Integer.parseInt(m.group(1));
                    if (count > 6) {
                        offenders.add(name + " emits " + count);
                    }
                    i = src.indexOf("sendParticles(", i + 1);
                }
            }
        }
        assertTrue(offenders.isEmpty(), "Aspect behavior procs over the six-particle impact cap "
                + "(the vision diet's ceiling - the shared impact vocabulary already carries the "
                + "hit's presentation): " + offenders);
    }

    // ----------------------------------------------------------------------------------------------------
    // No LightningBolt, ever — Stormcall is a spark. (The word appears in prose; the entity never does.)
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Stormcall is ELECTRIC_SPARK and no source ever summons a LightningBolt entity")
    void lightningIsASparkNeverABolt() throws IOException {
        assertEquals(TridentAspectVfx.Signature.LIGHTNING,
                TridentAspectVfx.signatureFor(TridentAspectRegistry.LIGHTNING),
                "the Lightning Aspect must resolve to the LIGHTNING signature");
        String vfx = read(VFX);
        assertTrue(vfx.contains("case LIGHTNING -> ParticleTypes.ELECTRIC_SPARK"),
                "the LIGHTNING signature must resolve to a spark particle, not an entity");
        // The word "LightningBolt" is used in prose in both files on purpose; forbid what would
        // actually spawn one, not the explanation of why we never do.
        for (Path source : new Path[] {VFX, ENTITY}) {
            String src = read(source);
            assertFalse(src.contains("new LightningBolt"),
                    source + " must never construct a LightningBolt entity");
            assertFalse(src.contains("LIGHTNING_BOLT"),
                    source + " must never reference the LightningBolt entity type");
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // The state machine wiring: the flying head drives the flight vocabulary, the held weapon the rest.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the strike entity drives detach, trail and impact through the VFX vocabulary")
    void strikeEntityDrivesTheFlightVocabulary() throws IOException {
        String src = read(ENTITY);
        assertTrue(src.contains("TridentAspectVfx.emitDetach("),
                "the detach burst must fire as the whole weapon snaps into flight");
        assertTrue(src.contains("TridentAspectVfx.emitTrail("),
                "the flight trail must ride the FLYING/RETURNING states");
        assertTrue(src.contains("TridentAspectVfx.emitImpact("),
                "the impact burst must fire on a validated hit");
        assertTrue(src.contains("TridentAspectVfx.emitFleshImpactAccent("),
                "a flesh hit must add the visceral crit accent on top of the element burst");
        // Phase 2.9 dropped the REASSEMBLE beat with the head-only model: the whole weapon returns and
        // is caught the vanilla way (the item-pickup pop is the catch sound). emitReassemble is retained
        // in TridentAspectVfx (§22) but must no longer be called from the flight.
        assertFalse(src.contains("TridentAspectVfx.emitReassemble("),
                "the reassemble flourish is gone — the vanilla catch is the homecoming, not a flourish");
    }

    @Test
    @DisplayName("the held item drives dormant on the selected stack and command on the charge")
    void heldItemDrivesDormantAndCommand() throws IOException {
        String src = read(ITEM);
        assertTrue(src.contains("TridentAspectVfx.emitDormant("),
                "the resting weapon must emit the dormant core mote");
        assertTrue(src.contains("TridentAspectVfx.emitCommand("),
                "the charging weapon must emit the command wake mote");
        assertTrue(src.contains("public void onUseTick("),
                "the command beat rides the charge, so it must hook onUseTick");
        // Phase 2.9 removed the deploy flag: the whole weapon leaves the hand when thrown, so there is
        // no held stack to tick while it is airborne and nothing to gate against. Dormant now rides the
        // selected (held) stack, command rides the charge.
        assertFalse(src.contains("isDeployed"),
                "the VFX gate must not consult a deploy flag — that whole layer is gone in Phase 2.9");
        assertTrue(src.contains("selected && entity instanceof Player"),
                "the dormant mote must be gated on the stack being the selected (held) one");
    }

    // ----------------------------------------------------------------------------------------------------
    // Server-authoritative, single emission: sendParticles only, never a client-side addParticle.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the VFX layer is a single server-side emission — sendParticles, never addParticle")
    void vfxIsServerAuthoritativeSingleEmission() throws IOException {
        String vfx = read(VFX);
        assertTrue(vfx.contains("level.sendParticles("),
                "emissions must go through ServerLevel.sendParticles, which replicates to trackers");
        // The word appears in the class javadoc explaining why there is none; forbid the call form.
        assertFalse(vfx.contains("addParticle("),
                "there must be no client addParticle — that would double the emission");
        // Neither driver may spawn the trident VFX client-side either.
        assertFalse(read(ITEM).contains("addParticle("),
                "the item must not spawn VFX client-side");
        assertFalse(read(ENTITY).contains("addParticle("),
                "the strike entity must not spawn VFX client-side");
    }

    // ----------------------------------------------------------------------------------------------------
    // The SFX seam: the throw plays the named ATTACK event, the charge the COMMAND event — no framework.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the command and attack sounds are the named ModSounds events, not raw vanilla throw")
    void commandAndAttackSoundsAreWired() throws IOException {
        String src = read(ITEM);
        assertTrue(src.contains("ModSounds.TRIDENT_ATTACK"),
                "the throw must play the named strike-command sound");
        assertTrue(src.contains("ModSounds.TRIDENT_COMMAND"),
                "the charge must play the named wake sound");
        assertFalse(src.contains("SoundEvents.TRIDENT_THROW"),
                "the launch is now the composed ATTACK event — the raw vanilla throw is gone");
    }

    private static void assertArrayEqualsExact(float[] expected, float[] actual) {
        assertEquals(expected.length, actual.length);
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], actual[i], 0F, "channel " + i);
        }
    }
}
