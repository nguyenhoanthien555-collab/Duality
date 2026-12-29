package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.executor.FrostSporeReaction;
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
 * Lifecycle suite for the Frost Spore patch: the Ice + Nature reaction now plants one stationary
 * ground patch at the victim's feet that chills, slows and re-seeds an Ice aura on whatever stands
 * in it once per second for ~4 seconds. The patch owns the reaction's entire verb - Task 5 shipped
 * an interim instant spread through {@code ReactionSwirl}, and this entity is that spread made
 * spatial: a body that leaves the patch leaves the seeding, which is the counterplay.

 * <p>{@code FrostSpore} cannot be instantiated headlessly - its static initialiser runs through
 * {@code SynchedEntityData.defineId}, which drags in the entity/registry bootstrap a plain JUnit
 * run does not have. The reaction contract is therefore asserted at runtime (with a null entity,
 * exactly as the other reaction suites do, which is also why {@code FrostSpore} never gets
 * class-loaded here), and the entity's lifecycle guarantees are asserted structurally against its
 * source, on the {@code MagmaPuddleLifecycleTest} pattern.

 * <p>Where the puddle's suite pins scald, this one pins seeding: the patch's whole identity is that
 * it is the reaction's spread turned into a zone, so the assertions here require each pulse to
 * re-apply the Ice aura it took over from the interim swirl, on top of the stillness and cadence
 * guarantees the whole hazard family shares.
 */
class FrostSporeLifecycleTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path PATCH_SRC = MAIN.resolve(Path.of("element", "reaction", "entity", "FrostSpore.java"));
    private static final Path REACTION_SRC = MAIN.resolve(Path.of("element", "reaction", "executor", "FrostSporeReaction.java"));
    private static final Path MANAGER_SRC = MAIN.resolve(Path.of("element", "reaction", "ReactionManager.java"));
    /** The pulse delegates its damage here, so the guarantees it inherits are pinned here too. */
    private static final Path SPLASH_SRC = MAIN.resolve(Path.of("element", "reaction", "executor", "ReactionSplash.java"));

    private static String patch;
    private static String reaction;
    private static String manager;
    private static String splash;

    @BeforeAll
    static void readSources() throws IOException {
        patch = read(PATCH_SRC);
        reaction = read(REACTION_SRC);
        manager = read(MANAGER_SRC);
        splash = read(SPLASH_SRC);
    }

    // ------------------------------------------------------------------
    // (1) Exactly one patch per reaction, on the ground
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(1) Exactly one Frost Spore patch is spawned per triggered reaction, at the target's feet")
    void exactlyOnePatchIsSpawned() {
        assertEquals(1, count(reaction, Pattern.quote("new FrostSpore(")),
                "FrostSporeReaction must construct exactly one patch");
        assertEquals(1, count(reaction, Pattern.quote("addFreshEntity(")),
                "FrostSporeReaction must add exactly one entity to the level");
        assertEquals(0, count(reaction, "\\bfor\\s*\\(|\\bwhile\\s*\\("),
                "The spawn must not sit inside a loop");
        // A patch grows on the ground the fight stands on, not at chest height where the contact
        // happened - the battery spawns high because it hangs; this hazard does not.
        assertTrue(reaction.contains("patch.moveTo(target.getX(), target.getY(), target.getZ(), 0.0f, 0.0f);"),
                "The patch must spawn at the target's feet");

        // The executor runs once per triggered match: ReactionManager holds a per-UUID
        // re-entrancy guard and breaks out of the match loop as soon as anything is consumed,
        // and Frost Spore consumes both auras.
        assertTrue(manager.contains("PROCESSING_ENTITIES"),
                "ReactionManager's re-entrancy guard is what keeps the spawn single");
        assertTrue(manager.contains("if (shouldRemovePrimary || shouldRemoveSecondary || result.cancelIncoming()) {"),
                "ReactionManager must still break once a reaction consumes an aura");
    }

    // ------------------------------------------------------------------
    // (2) The reaction's own semantics: no direct damage, the patch owns everything
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(2) Frost Spore still triggers and consumes both, and deals no direct damage")
    void frostSporeSemanticsAreUnchanged() {
        ReactionResult result = FrostSporeReaction.INSTANCE.execute(context());

        assertTrue(result.triggered(), "Frost Spore must trigger");
        assertTrue(result.consumePrimary() && result.consumeSecondary(),
                "Both Ice and Nature are consumed by Frost Spore");
        assertFalse(result.cancelIncoming(),
                "cancelIncoming must stay false so the incoming application survives");
        assertFalse(reaction.contains("setCanceled"), "Frost Spore must not cancel any event");
        assertFalse(reaction.contains("LivingHurtEvent"), "Frost Spore must not touch the damage pipeline");

        // The patch owns the reaction's entire verb: the executor's effect list carries the
        // metadata tag the client VFX routing reads, and nothing else. Task 5's interim spread
        // is gone - the interim statement's deletion was this task's acceptance criterion.
        assertEquals(1, result.effects().size(), "Metadata only, nothing else - the patch owns the payload");
        assertEquals(0, result.effects().stream()
                        .filter(e -> e.getType() == com.ember.duality.element.reaction.effect.ReactionEffect.Type.DIRECT_DAMAGE)
                        .count(),
                "No direct damage may remain in the executor");
        assertTrue(result.metadata().getBoolean("frost_spore"), "The metadata tag must survive");
        assertFalse(reaction.contains("INTERIM SHAPE"),
                "Task 7's acceptance criterion was deleting the interim statement");
    }

    // ------------------------------------------------------------------
    // (3) The patch is stationary
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(3) The patch never moves: it is an area, not a thing")
    void thePatchNeverMoves() {
        assertEquals(0, count(patch, "\\bmove\\s*\\("),
                "The patch must never call move()");
        assertEquals(0, count(patch, "\\bsetPos\\s*\\(|\\bsetPosRaw\\s*\\(|\\bteleportTo\\s*\\("),
                "The patch must never reposition itself after spawn");
        assertTrue(patch.contains("this.setDeltaMovement(Vec3.ZERO);"),
                "Any delta the base tick picked up must be discarded immediately");
        assertTrue(patch.contains("this.noPhysics = true;"), "noPhysics must be set");
        assertTrue(patch.contains("this.setNoGravity(true);"), "gravity must be disabled");
    }

    // ------------------------------------------------------------------
    // (4) The patch follows nothing
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(4) The patch holds no owner, no target, and seeks nothing")
    void thePatchFollowsNothing() {
        assertEquals(0, count(patch, "(?i)private[^;\\n]*\\bowner\\b"),
                "The patch must hold no owner reference");
        assertEquals(0, count(patch, "(?i)private[^;\\n]*\\btarget\\b"),
                "The patch must hold no target reference");
        assertEquals(0, count(reaction, Pattern.quote("setOwner")),
                "FrostSporeReaction must not give the patch an owner");
        assertEquals(0, count(patch, Pattern.quote("getNearestPlayer")) + count(patch, Pattern.quote("lookAt")),
                "The patch must not seek or aim at anything");
        assertEquals(0, count(patch, Pattern.quote("EntitySelector")),
                "The patch must not select entities - it is not a targeting thing");
        // The author exclusion identity (a UUID the pulses must never touch) is owned by
        // SpreadAuthorExclusionTest; what is pinned here is that it is not an ownership link.
    }

    // ------------------------------------------------------------------
    // (5) Lifetime and cadence constants
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(5) The patch lives ~4 seconds and pulses on the one-per-second cadence floor")
    void lifetimeAndCadenceArePinned() {
        assertEquals(80, constInt("LIFETIME_TICKS"), "~4 seconds at 20 tps");
        assertEquals(ReactionStateManager.MIN_PERIODIC_INTERVAL_TICKS, constInt("TICK_INTERVAL_TICKS"),
                "the pulse cadence must sit on the same one-per-second floor the periodic states "
                        + "use - a per-tick patch is the DoT bug ReactionDotCadenceTest exists to block");
        assertTrue(constInt("TICK_INTERVAL_TICKS") < constInt("LIFETIME_TICKS"),
                "The mid-life pulses must happen inside the lifetime, not at spawn");

        // The countdown: expiry is an explicit branch, and the decrement follows it so the last
        // tick pulses instead of underflowing.
        assertTrue(patch.contains("if (remaining <= 0) {"), "Expiry must be an explicit branch");
        assertTrue(patch.contains("setRemainingTicks(remaining - 1);"),
                "The counter must decrement each server tick");
        assertTrue(patch.indexOf("setRemainingTicks(remaining - 1);") > patch.indexOf("if (remaining <= 0) {"),
                "The decrement must follow the expiry check");
    }

    // ------------------------------------------------------------------
    // (6) The pulse is latched at lifetime / interval
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(6) The pulse is latched: four pulses maximum, interval-gated")
    void thePulseIsLatched() {
        assertTrue(patch.contains("private int pulsesFired = 0;"), "A pulse counter must exist");
        assertTrue(patch.contains("if (pulsesFired >= LIFETIME_TICKS / TICK_INTERVAL_TICKS) return;"),
                "pulse() must return early once every pulse of the lifetime has fired");
        assertTrue(patch.indexOf("if (pulsesFired >= LIFETIME_TICKS / TICK_INTERVAL_TICKS) return;")
                        < patch.indexOf("pulsesFired++;"),
                "The latch must be checked before the counter moves");

        // The mid-life arm is cadence-driven, not free-running: it fires when the age reaches the
        // next multiple of the interval, which self-heals a skipped tick without ever firing twice.
        assertTrue(patch.contains("if (age >= TICK_INTERVAL_TICKS * (pulsesFired + 1)) {"),
                "The mid-life pulse must be gated on the interval, not on the raw tick");

        // Expiry is the final pulse: the patch dies blooming, not whimpering.
        assertTrue(patch.contains("pulse();\n            discard();"),
                "The expiry branch must pulse before discarding");
    }

    // ------------------------------------------------------------------
    // (7) The pulse goes through the shared, capped splash path
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(7) Each pulse is one capped Ice splash; no damage exists anywhere else")
    void thePulseUsesTheSharedSplash() {
        assertEquals(1.0f, constFloat("TICK_DAMAGE"), 0.001f, "Per-pulse damage stays small");
        assertEquals(2.5, constDouble("SPORE_RADIUS"), 0.001, "Pulse reach stays small");

        assertEquals(0, count(patch, "\\bhurt\\s*\\("),
                "FrostSpore must not call hurt() itself - the pulse delegates to ReactionSplash");
        assertEquals(1, count(patch, Pattern.quote("ReactionSplash.splash(")),
                "Exactly one damage call may exist");
        assertTrue(patch.contains("public static final int SPORE_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;"),
                "The cap must be the shared reaction cap, not a number of this class's own");
        assertEquals(3, splashConstInt("DEFAULT_MAX_TARGETS"),
                "The shared cap the pulse inherits stays at three bodies");
        assertTrue(patch.contains("ReactionSplash.splash(this, ElementIds.ICE, SPORE_RADIUS, SPORE_TARGETS, TICK_DAMAGE"),
                "The pulse must splash Ice at its own radius, cap and damage");

        for (String rolled : new String[]{
                "getEntitiesOfClass", "invulnerableTime", "AABB", "gather("}) {
            assertFalse(patch.contains(rolled),
                    "FrostSpore must not hand-roll its area damage again (" + rolled + ")");
        }
    }

    // ------------------------------------------------------------------
    // (8) The seeding: the spread this patch took over, made spatial
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(8) Each pulse that damages a victim also slows them and re-seeds the Ice aura")
    void thePulseReseedsTheIceAura() {
        assertEquals(40, constInt("SLOW_TICKS"), "The chill is a tease - two seconds, not a freeze");
        assertEquals(60, constInt("SEED_DURATION_TICKS"), "The seed outlives the pulse that planted it");
        assertTrue(patch.contains("MobEffects.MOVEMENT_SLOWDOWN"),
                "The chill rides the shared splash's onHit, not its own loop");
        assertTrue(patch.contains("ElementManager.applyElement(victim, ElementIds.ICE, SEED_DURATION_TICKS, 1,"),
                "The seeding must re-apply the Ice aura - this is the spread the interim swirl "
                        + "used to do, delivered by the zone instead");
        assertTrue(patch.contains("AfflictionSource.reaction(REACTION_ID)"),
                "The seed must be attributed to the reaction, not to the patch or the author");
        assertTrue(patch.contains("new ResourceLocation(Duality.MOD_ID, \"frost_spore\")"),
                "The patch's reaction id must name the reaction it seeds for");
        assertEquals(1, count(patch, Pattern.quote("ElementManager.applyElement(")),
                "Exactly one seeding call may exist - it rides the pulse, it is not the pulse");
    }

    // ------------------------------------------------------------------
    // (9) The patch removes itself after the final pulse
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(9) The patch discards itself exactly once, at expiry, and never uses kill()")
    void thePatchIsRemovedAtExpiry() {
        assertEquals(1, count(patch, "\\bdiscard\\s*\\(\\s*\\)\\s*;"), "discard() must be called exactly once");
        assertEquals(0, count(patch, Pattern.quote("kill()")), "The patch must not use kill()");

        // A chunk reload must not strand an invisible patch, and must not reset its pulse count.
        assertTrue(patch.contains("tag.putInt(\"remaining_ticks\", getRemainingTicks());"),
                "Lifetime must persist");
        assertTrue(patch.contains("setRemainingTicks(tag.getInt(\"remaining_ticks\"));"),
                "Lifetime must reload");
        assertTrue(patch.contains("tag.putInt(\"pulses_fired\", pulsesFired);"),
                "The pulse count must persist, or a reloaded patch pulses a fifth time");
    }

    // ------------------------------------------------------------------
    // (10) No world edit: the patch is damage and seeding, never terraforming
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(10) Nothing sets frost or edits blocks: no explosion API, no placement")
    void noExplosionAndNoWorldEdit() {
        for (String forbidden : new String[]{
                "explode", "Explosion", "EXPLOSION", "EXPLODE", "TNT", "PrimedTnt",
                "createFireworks", "destroyBlocks", "BlockInteraction", "setBlocksOnFire",
                "setBlock", "BaseFireBlock", "FireBlock", "ignite"}) {
            assertFalse(patch.contains(forbidden),
                    "FrostSpore must not reference " + forbidden + " - the patch chills bodies, "
                            + "it does not edit the world");
            assertFalse(reaction.contains(forbidden),
                    "FrostSporeReaction must not reference " + forbidden);
        }

        // The ice-flower patch is drawn on the nature-spore palette the Design Bible assigns this
        // pairing: snowflakes on the ground ring, spore mist breathing above - vanilla particles,
        // not new assets.
        assertTrue(patch.contains("ParticleTypes.SNOWFLAKE"), "The patch is drawn with snowflakes");
        assertTrue(patch.contains("ParticleTypes.SPORE_BLOSSOM_AIR"),
                "The mist shares the nature-spore palette with its sibling hazards");
        assertTrue(patch.contains("ModSounds.HAZARD_FROST_SPORE.get()"),
                "The pulse is the layered frost-spore event - a snow crunch over an ice chime, "
                        + "both vanilla cues stacked in sounds.json, no new .ogg");
    }

    // ------------------------------------------------------------------
    // Server authority / client split
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Server authority: spawn and pulses are server-only, the client only draws")
    void serverIsAuthoritative() {
        assertTrue(reaction.contains("if (target != null && !target.level().isClientSide())"),
                "The spawn must be guarded to the server, and null-guarded for the unit suites");
        assertTrue(patch.contains("if (level().isClientSide()) {") && patch.contains("clientTick();"),
                "tick() must split on side");
        assertTrue(patch.contains("level() instanceof ServerLevel serverLevel"),
                "Pulse particles must go out through ServerLevel.sendParticles");

        // The client branch mutates nothing.
        int clientStart = patch.indexOf("private void clientTick()");
        int clientEnd = patch.indexOf("private void pulse()");
        assertTrue(clientStart > 0 && clientEnd > clientStart, "clientTick() must precede pulse()");
        String clientBody = patch.substring(clientStart, clientEnd);
        for (String mutation : new String[]{
                "hurt(", "ReactionSplash", "discard(", "setRemainingTicks(", "sendParticles(", "applyElement"}) {
            assertFalse(clientBody.contains(mutation),
                    "clientTick() must not call " + mutation + " - presentation only");
        }
        assertTrue(clientBody.contains("addParticle("), "clientTick() draws the ice-flower patch");

        // Ground-oriented presentation: the same downward-clip idiom BloomCore uses, so the ring
        // draws on the surface under it rather than at the entity's spawn height.
        assertTrue(patch.contains("ClipContext.Block.COLLIDER"),
                "The patch must find its surface with the shared downward-clip idiom");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Ice already on the target, Nature arriving. The entity is null, matching the other reaction
     * suites, which is also why {@code FrostSpore} is never class-loaded here.
     */
    private static ReactionContext context() {
        ElementStorage storage = new ElementStorage();
        ElementAffliction existing =
                new ElementAffliction(ElementIds.ICE, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        storage.setAfflictionDirect(existing);
        assertEquals(1, storage.size(), "Exactly one aura may pre-exist for Frost Spore to be reachable");

        AfflictionSnapshot incoming =
                new AfflictionSnapshot(ElementIds.NATURE, 100, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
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
        Matcher m = Pattern.compile(Pattern.quote(name) + "\\s*=\\s*" + valuePattern).matcher(patch);
        assertTrue(m.find(), "Missing constant " + name + " in FrostSpore");
        return m.group(1);
    }

    private static int splashConstInt(String name) {
        Matcher m = Pattern.compile(Pattern.quote(name) + "\\s*=\\s*(-?\\d+)").matcher(splash);
        assertTrue(m.find(), "Missing constant " + name + " in ReactionSplash");
        return Integer.parseInt(m.group(1));
    }
}
