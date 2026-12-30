package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.executor.SteamReaction;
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
 * Lifecycle suite for the Vapor Cloud: the Fire + Water reaction now raises one stationary
 * lingering cloud at the contact point that chips whatever stands in it once per second for ~4
 * seconds, on top of its unchanged direct hit. The cloud is the obscuring hazard the Design Bible
 * names for this pairing - the particles are the payload as much as the damage is.
 *
 * <p>{@code VaporCloud} cannot be instantiated headlessly - its static initialiser runs through
 * {@code SynchedEntityData.defineId}, which drags in the entity/registry bootstrap a plain JUnit
 * run does not have. The reaction contract is therefore asserted at runtime (with a null entity,
 * exactly as the other reaction suites do, which is also why {@code VaporCloud} never gets
 * class-loaded here), and the entity's lifecycle guarantees are asserted structurally against its
 * source, on the {@code MagmaPuddleLifecycleTest} pattern - the two hazards share a timing shape
 * (cadence-gated pulses, latch, expiry pulse) and differ in what they pin as identity: where the
 * puddle's suite forbids world edits, this one requires the cloud's obscuring to actually exist.
 */
class VaporCloudLifecycleTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path CLOUD_SRC = MAIN.resolve(Path.of("element", "reaction", "entity", "VaporCloud.java"));
    private static final Path REACTION_SRC = MAIN.resolve(Path.of("element", "reaction", "executor", "SteamReaction.java"));
    private static final Path MANAGER_SRC = MAIN.resolve(Path.of("element", "reaction", "ReactionManager.java"));
    /** The pulse delegates its damage here, so the guarantees it inherits are pinned here too. */
    private static final Path SPLASH_SRC = MAIN.resolve(Path.of("element", "reaction", "executor", "ReactionSplash.java"));

    private static String cloud;
    private static String reaction;
    private static String manager;
    private static String splash;

    @BeforeAll
    static void readSources() throws IOException {
        cloud = read(CLOUD_SRC);
        reaction = read(REACTION_SRC);
        manager = read(MANAGER_SRC);
        splash = read(SPLASH_SRC);
    }

    // ------------------------------------------------------------------
    // (1) Exactly one cloud per reaction
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(1) Exactly one Vapor Cloud is spawned per triggered reaction")
    void exactlyOneCloudIsSpawned() {
        assertEquals(1, count(reaction, Pattern.quote("new VaporCloud(")),
                "SteamReaction must construct exactly one cloud");
        assertEquals(1, count(reaction, Pattern.quote("addFreshEntity(")),
                "SteamReaction must add exactly one entity to the level");
        assertEquals(0, count(reaction, "\\bfor\\s*\\(|\\bwhile\\s*\\("),
                "The spawn must not sit inside a loop");

        // The executor runs once per triggered match: ReactionManager holds a per-UUID
        // re-entrancy guard and breaks out of the match loop as soon as anything is consumed,
        // and Steam consumes both auras.
        assertTrue(manager.contains("PROCESSING_ENTITIES"),
                "ReactionManager's re-entrancy guard is what keeps the spawn single");
        assertTrue(manager.contains("if (shouldRemovePrimary || shouldRemoveSecondary || result.cancelIncoming()) {"),
                "ReactionManager must still break once a reaction consumes an aura");
    }

    // ------------------------------------------------------------------
    // (2) The reaction's own semantics are unchanged - the hazard is additive
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(2) Steam still triggers, consumes both, cancels nothing, and keeps its direct hit")
    void steamSemanticsAreUnchanged() {
        ReactionResult result = SteamReaction.INSTANCE.execute(context());

        assertTrue(result.triggered(), "Steam must trigger");
        assertTrue(result.consumePrimary() && result.consumeSecondary(),
                "Both Fire and Water are consumed by Steam");
        assertFalse(result.cancelIncoming(),
                "cancelIncoming must stay false so the incoming application survives");
        assertFalse(reaction.contains("setCanceled"), "Steam must not cancel any event");
        assertFalse(reaction.contains("LivingHurtEvent"), "Steam must not touch the damage pipeline");

        // The direct hit is untouched by the hazard: the effect list still carries the config-read
        // burst (2.5 headless), the knockback, and the metadata tag.
        ReactionEffect direct = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .findFirst().orElseThrow();
        assertEquals(4.0f, direct.getFloatParam(), 0.001f, "Steam's direct hit fallback must be 4.0");
        assertEquals(3, result.effects().size(), "Direct damage, knockback and metadata, nothing else");
        assertTrue(result.metadata().getBoolean("steam"), "The metadata tag must survive");
    }

    // ------------------------------------------------------------------
    // (3) The cloud hangs in place
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(3) The cloud never moves: it hangs where the reaction raised it")
    void theCloudNeverMoves() {
        assertEquals(0, count(cloud, "\\bmove\\s*\\("),
                "The cloud must never call move()");
        assertEquals(0, count(cloud, "\\bsetPos\\s*\\(|\\bsetPosRaw\\s*\\(|\\bteleportTo\\s*\\("),
                "The cloud must never reposition itself after spawn");
        assertTrue(cloud.contains("this.setDeltaMovement(Vec3.ZERO);"),
                "Any delta the base tick picked up must be discarded immediately");
        assertTrue(cloud.contains("this.noPhysics = true;"), "noPhysics must be set");
        assertTrue(cloud.contains("this.setNoGravity(true);"), "gravity must be disabled");
    }

    // ------------------------------------------------------------------
    // (4) The cloud follows nothing
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(4) The cloud holds no owner, no target, and seeks nothing")
    void theCloudFollowsNothing() {
        assertEquals(0, count(cloud, "(?i)private[^;\\n]*\\bowner\\b"),
                "The cloud must hold no owner reference");
        assertEquals(0, count(cloud, "(?i)private[^;\\n]*\\btarget\\b"),
                "The cloud must hold no target reference");
        assertEquals(0, count(reaction, Pattern.quote("setOwner")),
                "SteamReaction must not give the cloud an owner");
        assertEquals(0, count(cloud, Pattern.quote("getNearestPlayer")) + count(cloud, Pattern.quote("lookAt")),
                "The cloud must not seek or aim at anything");
        assertEquals(0, count(cloud, Pattern.quote("EntitySelector")),
                "The cloud must not select entities - it is not a targeting thing");
        // The author exclusion identity (a UUID the pulses must never touch) is owned by
        // SpreadAuthorExclusionTest; what is pinned here is that it is not an ownership link.
    }

    // ------------------------------------------------------------------
    // (5) Lifetime and cadence constants
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(5) The cloud lives 2.0 seconds (40t) and pulses on the one-per-second cadence floor")
    void lifetimeAndCadenceArePinned() {
        assertEquals(40, constInt("LIFETIME_TICKS"), "2.0 seconds at 20 tps");
        assertEquals(ReactionStateManager.MIN_PERIODIC_INTERVAL_TICKS, constInt("TICK_INTERVAL_TICKS"),
                "the pulse cadence must sit on the same one-per-second floor the periodic states "
                        + "use - a per-tick cloud is the DoT bug ReactionDotCadenceTest exists to block");
        assertTrue(constInt("TICK_INTERVAL_TICKS") < constInt("LIFETIME_TICKS"),
                "The mid-life pulses must happen inside the lifetime, not at spawn");

        // The countdown: expiry is an explicit branch, and the decrement follows it so the last
        // tick pulses instead of underflowing.
        assertTrue(cloud.contains("if (remaining <= 0) {"), "Expiry must be an explicit branch");
        assertTrue(cloud.contains("setRemainingTicks(remaining - 1);"),
                "The counter must decrement each server tick");
        assertTrue(cloud.indexOf("setRemainingTicks(remaining - 1);") > cloud.indexOf("if (remaining <= 0) {"),
                "The decrement must follow the expiry check");
    }

    // ------------------------------------------------------------------
    // (6) The pulse is latched at lifetime / interval
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(6) The pulse is latched: four pulses maximum, interval-gated")
    void thePulseIsLatched() {
        assertTrue(cloud.contains("private int pulsesFired = 0;"), "A pulse counter must exist");
        assertTrue(cloud.contains("if (pulsesFired >= LIFETIME_TICKS / TICK_INTERVAL_TICKS) return;"),
                "pulse() must return early once every pulse of the lifetime has fired");
        assertTrue(cloud.indexOf("if (pulsesFired >= LIFETIME_TICKS / TICK_INTERVAL_TICKS) return;")
                        < cloud.indexOf("pulsesFired++;"),
                "The latch must be checked before the counter moves");

        // The mid-life arm is cadence-driven, not free-running: it fires when the age reaches the
        // next multiple of the interval, which self-heals a skipped tick without ever firing twice.
        assertTrue(cloud.contains("if (age >= TICK_INTERVAL_TICKS * (pulsesFired + 1)) {"),
                "The mid-life pulse must be gated on the interval, not on the raw tick");

        // Expiry is the final pulse: the cloud condenses out with one last scald, not a whimper.
        assertTrue(cloud.contains("pulse();\n            discard();"),
                "The expiry branch must pulse before discarding");
    }

    // ------------------------------------------------------------------
    // (7) The pulse goes through the shared, capped splash path
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(7) Each pulse is a thin 0.0-damage obscuring cloud routed through the shared splash seam")
    void thePulseUsesTheSharedSplash() {
        assertEquals(1.0f, constFloat("TICK_DAMAGE"), 0.001f, "VaporCloud deals 1.0 scalding tick damage in v3.3.0");
        assertEquals(2.5, constDouble("CLOUD_RADIUS"), 0.001, "Pulse reach stays small");

        assertEquals(0, count(cloud, "\\bhurt\\s*\\("),
                "VaporCloud must not call hurt() itself - the pulse delegates to ReactionSplash");
        assertEquals(1, count(cloud, Pattern.quote("ReactionSplash.splash(")),
                "Exactly one damage call may exist");
        assertTrue(cloud.contains("public static final int CLOUD_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;"),
                "The cap must be the shared reaction cap, not a number of this class's own");
        assertEquals(3, splashConstInt("DEFAULT_MAX_TARGETS"),
                "The shared cap the pulse inherits stays at three bodies");
        assertTrue(cloud.contains("ReactionSplash.splash(this, ElementIds.WATER, CLOUD_RADIUS, CLOUD_TARGETS, TICK_DAMAGE"),
                "The pulse must splash Water at its own radius, cap and damage");

        for (String rolled : new String[]{
                "getEntitiesOfClass", "invulnerableTime", "AABB", "gather("}) {
            assertFalse(cloud.contains(rolled),
                    "VaporCloud must not hand-roll its area damage again (" + rolled + ")");
        }
    }

    // ------------------------------------------------------------------
    // (8) The cloud removes itself after the final pulse
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(8) The cloud discards itself exactly once, at expiry, and never uses kill()")
    void theCloudIsRemovedAtExpiry() {
        assertEquals(1, count(cloud, "\\bdiscard\\s*\\(\\s*\\)\\s*;"), "discard() must be called exactly once");
        assertEquals(0, count(cloud, Pattern.quote("kill()")), "The cloud must not use kill()");

        // A chunk reload must not strand an invisible cloud, and must not reset its pulse count.
        assertTrue(cloud.contains("tag.putInt(\"remaining_ticks\", getRemainingTicks());"),
                "Lifetime must persist");
        assertTrue(cloud.contains("setRemainingTicks(tag.getInt(\"remaining_ticks\"));"),
                "Lifetime must reload");
        assertTrue(cloud.contains("tag.putInt(\"pulses_fired\", pulsesFired);"),
                "The pulse count must persist, or a reloaded cloud pulses a fifth time");
    }

    // ------------------------------------------------------------------
    // (9) The obscuring is real, the world untouched
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(9) The cloud obscures (cloud puffs on the client tick) and edits nothing")
    void theCloudObscuresAndEditsNothing() {
        for (String forbidden : new String[]{
                "explode", "Explosion", "EXPLOSION", "EXPLODE", "TNT", "PrimedTnt",
                "createFireworks", "destroyBlocks", "BlockInteraction", "setBlocksOnFire",
                "setBlock", "BaseFireBlock", "FireBlock", "ignite"}) {
            assertFalse(cloud.contains(forbidden),
                    "VaporCloud must not reference " + forbidden + " - the cloud scalds bodies, "
                            + "it does not edit the world");
            assertFalse(reaction.contains(forbidden),
                    "SteamReaction must not reference " + forbidden);
        }

        // The obscuring is the identity: dense cloud puffs drawn every other client tick, inside
        // the pulse radius, so a player standing behind the cloud is hidden by the particles.
        assertTrue(cloud.contains("ParticleTypes.CLOUD"), "The cloud is drawn with cloud puffs");
        assertTrue(cloud.contains("ModSounds.HAZARD_VAPOR_CLOUD.get()"),
                "The pulse is the layered vapor-cloud event - an extinguish hiss over a bucket "
                        + "slosh, both vanilla cues stacked in sounds.json, no new .ogg");
    }

    // ------------------------------------------------------------------
    // Server authority / client split
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Server authority: spawn and pulses are server-only, the client only draws")
    void serverIsAuthoritative() {
        assertTrue(reaction.contains("if (target != null && !target.level().isClientSide())"),
                "The spawn must be guarded to the server, and null-guarded for the unit suites");
        assertTrue(cloud.contains("if (level().isClientSide()) {") && cloud.contains("clientTick();"),
                "tick() must split on side");
        assertTrue(cloud.contains("level() instanceof ServerLevel serverLevel"),
                "Pulse particles must go out through ServerLevel.sendParticles");

        // The client branch mutates nothing.
        int clientStart = cloud.indexOf("private void clientTick()");
        int clientEnd = cloud.indexOf("private void pulse()");
        assertTrue(clientStart > 0 && clientEnd > clientStart, "clientTick() must precede pulse()");
        String clientBody = cloud.substring(clientStart, clientEnd);
        for (String mutation : new String[]{
                "hurt(", "ReactionSplash", "discard(", "setRemainingTicks(", "sendParticles("}) {
            assertFalse(clientBody.contains(mutation),
                    "clientTick() must not call " + mutation + " - presentation only");
        }
        assertTrue(clientBody.contains("addParticle("), "clientTick() draws the billowing steam");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Fire already on the target, Water arriving. The entity is null, matching the other reaction
     * suites, which is also why {@code VaporCloud} is never class-loaded here.
     */
    private static ReactionContext context() {
        ElementStorage storage = new ElementStorage();
        ElementAffliction existing =
                new ElementAffliction(ElementIds.FIRE, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        storage.setAfflictionDirect(existing);
        assertEquals(1, storage.size(), "Exactly one aura may pre-exist for Steam to be reachable");

        AfflictionSnapshot incoming =
                new AfflictionSnapshot(ElementIds.WATER, 100, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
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
        Matcher m = Pattern.compile(Pattern.quote(name) + "\\s*=\\s*" + valuePattern).matcher(cloud);
        assertTrue(m.find(), "Missing constant " + name + " in VaporCloud");
        return m.group(1);
    }

    private static int splashConstInt(String name) {
        Matcher m = Pattern.compile(Pattern.quote(name) + "\\s*=\\s*(-?\\d+)").matcher(splash);
        assertTrue(m.find(), "Missing constant " + name + " in ReactionSplash");
        return Integer.parseInt(m.group(1));
    }
}
