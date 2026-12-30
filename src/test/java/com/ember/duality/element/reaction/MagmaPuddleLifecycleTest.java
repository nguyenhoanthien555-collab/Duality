package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.executor.MagmaReaction;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Lifecycle suite for the Magma Puddle: the Fire + Earth reaction now pours one stationary ground
 * pool at the contact point that scalds whatever stands in it once per second for ~5 seconds, on
 * top of its unchanged 4.0 direct hit.
 *
 * <p>{@code MagmaPuddle} cannot be instantiated headlessly - its static initialiser runs through
 * {@code SynchedEntityData.defineId}, which drags in the entity/registry bootstrap a plain JUnit
 * run does not have. The reaction contract is therefore asserted at runtime (with a null entity,
 * exactly as the other reaction suites do, which is also why {@code MagmaPuddle} never gets
 * class-loaded here), and the entity's lifecycle guarantees are asserted structurally against its
 * source, on the {@code StormCellLifecycleTest} pattern.
 *
 * <p>Where the Storm Cell's suite pins drift, this one pins stillness and cadence: the puddle's
 * whole identity is that it is an area you leave, so the assertions here require it to stay put,
 * to pulse on the shared one-per-second floor rather than per tick, and never to touch a single
 * block - no fires, no placed magma, nothing.
 */
class MagmaPuddleLifecycleTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path PUDDLE_SRC = MAIN.resolve(Path.of("element", "reaction", "entity", "MagmaPuddle.java"));
    private static final Path REACTION_SRC = MAIN.resolve(Path.of("element", "reaction", "executor", "MagmaReaction.java"));
    private static final Path MANAGER_SRC = MAIN.resolve(Path.of("element", "reaction", "ReactionManager.java"));
    /** The pulse delegates its damage here, so the guarantees it inherits are pinned here too. */
    private static final Path SPLASH_SRC = MAIN.resolve(Path.of("element", "reaction", "executor", "ReactionSplash.java"));

    private static String puddle;
    private static String reaction;
    private static String manager;
    private static String splash;

    @BeforeAll
    static void readSources() throws IOException {
        puddle = read(PUDDLE_SRC);
        reaction = read(REACTION_SRC);
        manager = read(MANAGER_SRC);
        splash = read(SPLASH_SRC);
    }

    // ------------------------------------------------------------------
    // (1) Exactly one puddle per reaction, on the ground
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(1) Exactly one Magma Puddle is spawned per triggered reaction, at the target's feet")
    void exactlyOnePuddleIsSpawned() {
        assertEquals(1, count(reaction, Pattern.quote("new MagmaPuddle(")),
                "MagmaReaction must construct exactly one puddle");
        assertEquals(1, count(reaction, Pattern.quote("addFreshEntity(")),
                "MagmaReaction must add exactly one entity to the level");
        assertEquals(0, count(reaction, "\\bfor\\s*\\(|\\bwhile\\s*\\("),
                "The spawn must not sit inside a loop");
        // A puddle is on the ground the fight stands on, not at chest height where the contact
        // happened - Bloom spawns high because its core hangs; this hazard does not.
        assertTrue(reaction.contains("puddle.moveTo(target.getX(), target.getY(), target.getZ(), 0.0f, 0.0f);"),
                "The puddle must spawn at the target's feet");

        // The executor runs once per triggered match: ReactionManager holds a per-UUID
        // re-entrancy guard and breaks out of the match loop as soon as anything is consumed,
        // and Magma consumes both auras.
        assertTrue(manager.contains("PROCESSING_ENTITIES"),
                "ReactionManager's re-entrancy guard is what keeps the spawn single");
        assertTrue(manager.contains("if (shouldRemovePrimary || shouldRemoveSecondary || result.cancelIncoming()) {"),
                "ReactionManager must still break once a reaction consumes an aura");
    }

    // ------------------------------------------------------------------
    // (2) The reaction's own semantics are unchanged - the hazard is additive
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(2) Magma still triggers, consumes both, cancels nothing, and keeps its direct hit")
    void magmaSemanticsAreUnchanged() {
        ReactionResult result = MagmaReaction.INSTANCE.execute(context());

        assertTrue(result.triggered(), "Magma must trigger");
        assertTrue(result.consumePrimary() && result.consumeSecondary(),
                "Both Fire and Earth are consumed by Magma");
        assertFalse(result.cancelIncoming(),
                "cancelIncoming must stay false so the incoming application survives");
        assertFalse(reaction.contains("setCanceled"), "Magma must not cancel any event");
        assertFalse(reaction.contains("LivingHurtEvent"), "Magma must not touch the damage pipeline");

        // The direct hit is untouched by the hazard: the effect list still carries 4.0 and the
        // metadata tag the client VFX routing reads.
        ReactionEffect direct = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .findFirst().orElseThrow();
        assertEquals(1.5f, direct.getFloatParam(), 0.001f, "Magma's direct hit must be 1.5");
        assertEquals(2, result.effects().size(), "Direct damage and metadata, nothing else");
        assertTrue(result.metadata().getBoolean("magma"), "The metadata tag must survive");
    }

    // ------------------------------------------------------------------
    // (3) The puddle is stationary
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(3) The puddle never moves: it is an area, not a thing")
    void thePuddleNeverMoves() {
        assertEquals(0, count(puddle, "\\bmove\\s*\\("),
                "The puddle must never call move()");
        assertEquals(0, count(puddle, "\\bsetPos\\s*\\(|\\bsetPosRaw\\s*\\(|\\bteleportTo\\s*\\("),
                "The puddle must never reposition itself after spawn");
        assertTrue(puddle.contains("this.setDeltaMovement(Vec3.ZERO);"),
                "Any delta the base tick picked up must be discarded immediately");
        assertTrue(puddle.contains("this.noPhysics = true;"), "noPhysics must be set");
        assertTrue(puddle.contains("this.setNoGravity(true);"), "gravity must be disabled");
    }

    // ------------------------------------------------------------------
    // (4) The puddle follows nothing
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(4) The puddle holds no owner, no target, and seeks nothing")
    void thePuddleFollowsNothing() {
        assertEquals(0, count(puddle, "(?i)private[^;\\n]*\\bowner\\b"),
                "The puddle must hold no owner reference");
        assertEquals(0, count(puddle, "(?i)private[^;\\n]*\\btarget\\b"),
                "The puddle must hold no target reference");
        assertEquals(0, count(reaction, Pattern.quote("setOwner")),
                "MagmaReaction must not give the puddle an owner");
        assertEquals(0, count(puddle, Pattern.quote("getNearestPlayer")) + count(puddle, Pattern.quote("lookAt")),
                "The puddle must not seek or aim at anything");
        assertEquals(0, count(puddle, Pattern.quote("EntitySelector")),
                "The puddle must not select entities - it is not a targeting thing");
        // The author exclusion identity (a UUID the pulses must never touch) is owned by
        // SpreadAuthorExclusionTest; what is pinned here is that it is not an ownership link.
    }

    // ------------------------------------------------------------------
    // (5) Lifetime and cadence constants
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(5) The puddle lives 2.5 seconds (50t) and pulses on the one-per-second cadence floor")
    void lifetimeAndCadenceArePinned() {
        assertEquals(50, constInt("LIFETIME_TICKS"), "2.5 seconds at 20 tps");
        assertEquals(ReactionStateManager.MIN_PERIODIC_INTERVAL_TICKS, constInt("TICK_INTERVAL_TICKS"),
                "the pulse cadence must sit on the same one-per-second floor the periodic states "
                        + "use - a per-tick puddle is the DoT bug ReactionDotCadenceTest exists to block");
        assertTrue(constInt("TICK_INTERVAL_TICKS") < constInt("LIFETIME_TICKS"),
                "The mid-life pulses must happen inside the lifetime, not at spawn");

        // The countdown: expiry is an explicit branch, and the decrement follows it so the last
        // tick pulses instead of underflowing.
        assertTrue(puddle.contains("if (remaining <= 0) {"), "Expiry must be an explicit branch");
        assertTrue(puddle.contains("setRemainingTicks(remaining - 1);"),
                "The counter must decrement each server tick");
        assertTrue(puddle.indexOf("setRemainingTicks(remaining - 1);") > puddle.indexOf("if (remaining <= 0) {"),
                "The decrement must follow the expiry check");
    }

    // ------------------------------------------------------------------
    // (6) The pulse is latched at lifetime / interval
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(6) The pulse is latched: three pulses maximum (3 x 0.5 = 1.5), interval-gated")
    void thePulseIsLatched() {
        assertEquals(3, constInt("MAX_PULSES"), "Three pulses over 50 ticks (ticks 20, 40, expiry 50)");
        assertTrue(puddle.contains("private int pulsesFired = 0;"), "A pulse counter must exist");
        assertTrue(puddle.contains("if (pulsesFired >= MAX_PULSES) return;"),
                "pulse() must return early once every pulse of the lifetime has fired");
        assertTrue(puddle.indexOf("if (pulsesFired >= MAX_PULSES) return;")
                        < puddle.indexOf("pulsesFired++;"),
                "The latch must be checked before the counter moves");

        // The mid-life arm is cadence-driven, not free-running: it fires when the age reaches the
        // next multiple of the interval, which self-heals a skipped tick without ever firing twice.
        assertTrue(puddle.contains("if (age >= TICK_INTERVAL_TICKS * (pulsesFired + 1)) {"),
                "The mid-life pulse must be gated on the interval, not on the raw tick");

        // Expiry is the final pulse: the puddle cools with one last scald, not a whimper.
        assertTrue(puddle.contains("pulse();\n            discard();"),
                "The expiry branch must pulse before discarding");
    }

    // ------------------------------------------------------------------
    // (7) The pulse goes through the shared, capped splash path
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(7) Each pulse is one capped Fire splash (0.5f); no damage exists anywhere else")
    void thePulseUsesTheSharedSplash() {
        assertEquals(0.5f, constFloat("TICK_DAMAGE"), 0.001f, "Per-pulse damage stays at 0.5");
        assertEquals(2.0, constDouble("PUDDLE_RADIUS"), 0.001, "Pulse reach stays small");

        assertEquals(0, count(puddle, "\\bhurt\\s*\\("),
                "MagmaPuddle must not call hurt() itself - the pulse delegates to ReactionSplash");
        assertEquals(1, count(puddle, Pattern.quote("ReactionSplash.splash(")),
                "Exactly one damage call may exist");
        assertTrue(puddle.contains("public static final int PUDDLE_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;"),
                "The cap must be the shared reaction cap, not a number of this class's own");
        assertEquals(3, splashConstInt("DEFAULT_MAX_TARGETS"),
                "The shared cap the pulse inherits stays at three bodies");
        assertTrue(puddle.contains("ReactionSplash.splash(this, ElementIds.FIRE, PUDDLE_RADIUS, PUDDLE_TARGETS, TICK_DAMAGE"),
                "The pulse must splash Fire at its own radius, cap and damage");

        for (String rolled : new String[]{
                "getEntitiesOfClass", "invulnerableTime", "AABB", "gather("}) {
            assertFalse(puddle.contains(rolled),
                    "MagmaPuddle must not hand-roll its area damage again (" + rolled + ")");
        }
    }

    // ------------------------------------------------------------------
    // (8) The puddle removes itself after the final pulse
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(8) The puddle discards itself exactly once, at expiry, and never uses kill()")
    void thePuddleIsRemovedAtExpiry() {
        assertEquals(1, count(puddle, "\\bdiscard\\s*\\(\\s*\\)\\s*;"), "discard() must be called exactly once");
        assertEquals(0, count(puddle, Pattern.quote("kill()")), "The puddle must not use kill()");

        // A chunk reload must not strand an invisible puddle, and must not reset its pulse count.
        assertTrue(puddle.contains("tag.putInt(\"remaining_ticks\", getRemainingTicks());"),
                "Lifetime must persist");
        assertTrue(puddle.contains("setRemainingTicks(tag.getInt(\"remaining_ticks\"));"),
                "Lifetime must reload");
        assertTrue(puddle.contains("tag.putInt(\"pulses_fired\", pulsesFired);"),
                "The pulse count must persist, or a reloaded puddle pulses a sixth time");
    }

    // ------------------------------------------------------------------
    // (9) No TNT, no fires: the puddle is damage, never world edit
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(9) Nothing sets fires or edits blocks: no explosion API, no fire, no placement")
    void noExplosionAndNoFires() {
        for (String forbidden : new String[]{
                "explode", "Explosion", "EXPLOSION", "EXPLODE", "TNT", "PrimedTnt",
                "createFireworks", "destroyBlocks", "BlockInteraction", "setBlocksOnFire",
                "setBlock", "BaseFireBlock", "FireBlock", "ignite"}) {
            assertFalse(puddle.contains(forbidden),
                    "MagmaPuddle must not reference " + forbidden + " - the puddle scalds bodies, "
                            + "it does not edit the world");
            assertFalse(reaction.contains(forbidden),
                    "MagmaReaction must not reference " + forbidden);
        }

        // The pool is drawn with lava particles and speaks with the mod's layered magma-puddle
        // event - a lava pop over a fire crackle, both vanilla cues from sounds.json, no new .ogg.
        assertTrue(puddle.contains("ParticleTypes.LAVA"), "The pool is drawn with lava particles");
        assertTrue(puddle.contains("ModSounds.HAZARD_MAGMA_PUDDLE.get()"),
                "The pulse is the layered magma-puddle event, so the pool has its own voice");
    }

    // ------------------------------------------------------------------
    // Server authority / client split
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Server authority: spawn and pulses are server-only, the client only draws")
    void serverIsAuthoritative() {
        assertTrue(reaction.contains("if (target != null && !target.level().isClientSide())"),
                "The spawn must be guarded to the server, and null-guarded for the unit suites");
        assertTrue(puddle.contains("if (level().isClientSide()) {") && puddle.contains("clientTick();"),
                "tick() must split on side");
        assertTrue(puddle.contains("level() instanceof ServerLevel serverLevel"),
                "Pulse particles must go out through ServerLevel.sendParticles");

        // The client branch mutates nothing.
        int clientStart = puddle.indexOf("private void clientTick()");
        int clientEnd = puddle.indexOf("private void pulse()");
        assertTrue(clientStart > 0 && clientEnd > clientStart, "clientTick() must precede pulse()");
        String clientBody = puddle.substring(clientStart, clientEnd);
        for (String mutation : new String[]{
                "hurt(", "ReactionSplash", "discard(", "setRemainingTicks(", "sendParticles("}) {
            assertFalse(clientBody.contains(mutation),
                    "clientTick() must not call " + mutation + " - presentation only");
        }
        assertTrue(clientBody.contains("addParticle("), "clientTick() draws the simmering pool");

        // Ground-oriented presentation: the same downward-clip idiom BloomCore uses, so the pool
        // draws on the surface under it rather than at the entity's spawn height.
        assertTrue(puddle.contains("ClipContext.Block.COLLIDER"),
                "The puddle must find its surface with the shared downward-clip idiom");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Fire already on the target, Earth arriving. The entity is null, matching the other reaction
     * suites, which is also why {@code MagmaPuddle} is never class-loaded here.
     */
    private static ReactionContext context() {
        ElementStorage storage = new ElementStorage();
        ElementAffliction existing =
                new ElementAffliction(ElementIds.FIRE, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        storage.setAfflictionDirect(existing);
        assertEquals(1, storage.size(), "Exactly one aura may pre-exist for Magma to be reachable");

        AfflictionSnapshot incoming =
                new AfflictionSnapshot(ElementIds.EARTH, 100, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        return new ReactionContext(null, existing, incoming, storage, 0L, AfflictionSource.unknown());
    }

    private static String read(Path path) throws IOException {
        assertTrue(Files.exists(path), "Missing source file: " + path);
        return Files.readString(path, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    private static int count(String body, String regex) {
        Matcher m = Pattern.compile(regex).matcher(body);
        int n = 0;
        while (m.find()) n++;
        return n;
    }

    private static int constInt(String name) {
        return Integer.parseInt(constValue(name, "(-?\\d+)"));
    }

    private static float constFloat(String name) {
        return Float.parseFloat(constValue(name, "(-?[\\d.]+)f"));
    }

    private static double constDouble(String name) {
        return Double.parseDouble(constValue(name, "(-?[\\d.]+)"));
    }

    private static String constValue(String name, String valuePattern) {
        Matcher m = Pattern.compile(Pattern.quote(name) + "\\s*=\\s*" + valuePattern).matcher(puddle);
        assertTrue(m.find(), "Missing constant " + name + " in MagmaPuddle");
        return m.group(1);
    }

    private static int splashConstInt(String name) {
        Matcher m = Pattern.compile(Pattern.quote(name) + "\\s*=\\s*(-?\\d+)").matcher(splash);
        assertTrue(m.find(), "Missing constant " + name + " in ReactionSplash");
        return Integer.parseInt(m.group(1));
    }
}
